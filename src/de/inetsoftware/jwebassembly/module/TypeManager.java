/*
   Copyright 2018 - 2026 Volker Berlin (i-net software)

   Licensed under the Apache License, Version 2.0 (the "License");
   you may not use this file except in compliance with the License.
   You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.

*/
package de.inetsoftware.jwebassembly.module;

import static de.inetsoftware.jwebassembly.module.WasmCodeBuilder.CONSTRUCTOR;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.function.ToIntFunction;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import de.inetsoftware.classparser.ClassFile;
import de.inetsoftware.classparser.ClassFile.Type;
import de.inetsoftware.classparser.ConstantClass;
import de.inetsoftware.classparser.ConstantRef;
import de.inetsoftware.classparser.FieldInfo;
import de.inetsoftware.classparser.LambdaMetaFactoryBootstrap;
import de.inetsoftware.classparser.MethodInfo;
import de.inetsoftware.jwebassembly.JWebAssembly;
import de.inetsoftware.jwebassembly.WasmException;
import de.inetsoftware.jwebassembly.wasm.AnyType;
import de.inetsoftware.jwebassembly.wasm.ArrayType;
import de.inetsoftware.jwebassembly.wasm.LittleEndianOutputStream;
import de.inetsoftware.jwebassembly.wasm.NamedStorageType;
import de.inetsoftware.jwebassembly.wasm.StructOperator;
import de.inetsoftware.jwebassembly.wasm.ValueType;
import de.inetsoftware.jwebassembly.wasm.ValueTypeParser;
import de.inetsoftware.jwebassembly.wasm.WasmBlockOperator;
import de.inetsoftware.jwebassembly.watparser.WatParser;

/**
 * Manage the written and to write types (classes)
 * 
 * @author Volker Berlin
 */
public class TypeManager {

    /** name of virtual function table, start with a point for an invalid Java identifier */
    static final String                     FIELD_VTABLE                       = ".vtable";

    /**
     * Name of field with system hash code, start with a point for an invalid Java identifier.
     */
    static final String                     FIELD_HASHCODE                     = ".hashcode";

    /**
     * Name of field with array value.
     */
    public static final String              FIELD_VALUE                        = ".array";

    /** the marker interface for native JavaScript values, see {@link StructTypeKind#js} */
    public static final String              JS_VALUE                           = "de/inetsoftware/jwebassembly/web/JSValue";

    /**
     * Byte position in the type description that contains the offset to the interfaces. Length 4 bytes.
     */
    public static final int                 TYPE_DESCRIPTION_INTERFACE_OFFSET  = 0;

    /**
     * Byte position in the type description that contains the offset to the instanceof list. Length 4 bytes.
     */
    public static final int                 TYPE_DESCRIPTION_INSTANCEOF_OFFSET = 4;

    /**
     * Byte position in the type description that contains the offset to class name idx in the string constant table.
     * Length 4 bytes.
     */
    public static final int                 TYPE_DESCRIPTION_TYPE_NAME         = 8;

    /**
     * Byte position in the type description that contains the type of the array (component type). Length 4 bytes.
     */
    public static final int                 TYPE_DESCRIPTION_ARRAY_TYPE        = 12;

    /**
     * Byte position in the type description that contains the offset to the fields. Length 4 bytes.
     */
    public static final int                 TYPE_DESCRIPTION_FIELDS_OFFSET     = 16;

    /**
     * Byte position in the type description that contains the function index of the copy function for Object.clone()
     * with GC or -1 if the type is not cloneable. Length 4 bytes.
     *
     * @see CloneTypeFunctionName
     */
    public static final int                 TYPE_DESCRIPTION_CLONE_FUNCTION    = 20;

    /**
     * The reserved index position of the first function in the vtable. For performance reasons the first function does not have the index 0 but this index.
     * For the byte offset you have to multiply it by 4.
     * <li>offset of interface call table (itable)
     * <li>offset of instanceof list
     * <li>offset of class name idx in the string constant table
     * <li>array component type
     * <li>offset of fields description
     * <li>function index of the copy function for clone
     */
    private static final int                VTABLE_FIRST_FUNCTION_INDEX        = 6;

    private static final FunctionName       CLASS_CONSTANT_FUNCTION            = new FunctionName( "java/lang/Class.classConstant(I)Ljava/lang/Class;" );

    /**
     * Type id of primitive class
     */
    public static final int                 BOOLEAN                            = 0;

    /**
     * Type id of primitive class
     */
    public static final int                 BYTE                               = 1;

    /**
     * Type id of primitive class
     */
    public static final int                 CHAR                               = 2;

    /**
     * Type id of primitive class
     */
    public static final int                 DOUBLE                             = 3;

    /**
     * Type id of primitive class
     */
    public static final int                 FLOAT                              = 4;

    /**
     * Type id of primitive class
     */
    public static final int                 INT                                = 5;

    /**
     * Type id of primitive class
     */
    public static final int                 LONG                               = 6;

    /**
     * Type id of primitive class
     */
    public static final int                 SHORT                              = 7;

    /**
     * Type id of primitive class
     */
    public static final int                 VOID                               = 8;

    /**
     * the list of primitive types. The order is important and must correlate with getPrimitiveClass.
     * 
     * @see ReplacementForClass#getPrimitiveClass(String)
     */
    private static final String[]           PRIMITIVE_CLASSES                  =
                    { "boolean", "byte", "char", "double", "float", "int", "long", "short", "void" };

    private final Map<Object, StructType>   structTypes                        = new LinkedHashMap<>( 1000 );

    private final Map<BlockType, BlockType> blockTypes                         = new LinkedHashMap<>( 1000 );

    private int                             typeIndexCounter;

    private boolean                         isFinish;

    @Nonnull
    final WasmOptions                       options;

    private int                             typeTableOffset;

    private ClassFileLoader                 classFileLoader;

    private ModuleWriter                    moduleWriter;

    /**
     * Initialize the type manager.
     * 
     * @param options
     *            compiler properties
     */
    TypeManager( @Nonnull WasmOptions options ) {
        this.options = options;
    }

    /**
     * Initialize the type manager
     * 
     * @param classFileLoader
     *            for loading the class files
     * @param moduleWriter
     *            the module writer
     */
    void init( @Nonnull ClassFileLoader classFileLoader, @Nonnull ModuleWriter moduleWriter ) {
        this.classFileLoader = classFileLoader;
        this.moduleWriter = moduleWriter;
    }

    /**
     * Count of used types
     * 
     * @return the count
     */
    public int size() {
        return structTypes.size();
    }

    /**
     * If the scan phase is finish
     * 
     * @return true, if scan phase is finish
     */
    boolean isFinish() {
        return isFinish;
    }

    /**
     * Get a snapshot of all registered types.
     *
     * @return the types
     */
    @Nonnull
    List<StructType> getStructTypes() {
        return new ArrayList<>( structTypes.values() );
    }

    /**
     * If the class of the type implements java/lang/Cloneable directly or via a super class or a super interface. An
     * abstract class is never cloneable because there can be no instance with exactly this type.
     *
     * @param type
     *            the type of a class
     * @return true, if cloneable
     */
    boolean isCloneable( @Nonnull StructType type ) {
        try {
            ClassFile classFile = classFileLoader.get( type.getName() );
            if( classFile != null && classFile.isAbstract() ) {
                return false;
            }
            while( classFile != null ) {
                if( implementsInterface( classFile, "java/lang/Cloneable" ) ) {
                    return true;
                }
                ConstantClass superClass = classFile.getSuperClass();
                classFile = superClass == null ? null : classFileLoader.get( superClass.getName() );
            }
            return false;
        } catch( IOException ex ) {
            throw new UncheckedIOException( ex );
        }
    }

    /**
     * If the class or interface implements the interface directly or via a super interface.
     *
     * @param classFile
     *            the class or interface
     * @param interfaceName
     *            the name of the searched interface
     * @return true, if implemented
     * @throws IOException
     *             if any I/O error occur
     */
    private boolean implementsInterface( @Nonnull ClassFile classFile, @Nonnull String interfaceName ) throws IOException {
        for( ConstantClass iface : classFile.getInterfaces() ) {
            if( iface.getName().equals( interfaceName ) ) {
                return true;
            }
            ClassFile ifaceFile = classFileLoader.get( iface.getName() );
            if( ifaceFile != null && implementsInterface( ifaceFile, interfaceName ) ) {
                return true;
            }
        }
        return false;
    }

    /**
     * Scan the hierarchy of the types.
     * 
     * @throws IOException
     *             if any I/O error occur on loading or writing
     */
    void scanTypeHierarchy() throws IOException {
        // A field of a super class can be used via a reference to a sub class. It must be also part of the struct of
        // the super class, else the struct of the sub class is not a valid sub type of the super class struct.
        for( StructType type : structTypes.values() ) {
            if( type.neededFields.isEmpty() ) {
                continue;
            }
            for( StructType parent = type.getParent(); parent != null; parent = parent.getParent() ) {
                parent.neededFields.addAll( type.neededFields );
            }
        }
        for( StructType type : new ArrayList<>( structTypes.values() ) ) {
            type.scanTypeHierarchy( options.functions, this, classFileLoader );
        }
    }

    /**
     * Finish the prepare and write the types. Now no new types and functions should be added.
     * 
     * @param writer
     *            the targets for the types
     * @throws IOException
     *             if any I/O error occur on loading or writing
     */
    void prepareFinish( ModuleWriter writer ) throws IOException {
        isFinish = true;
        boolean useGC = options.useGC();
        int id = 0;
        ArrayList<StructType> types = new ArrayList<>( structTypes.values() );
        ArrayList<StructType> interfaces = new ArrayList<>( types.size() );
        for( int t = 0; t < types.size(); t++ ) {
            StructType type = types.get( t );
            switch( type.getKind() ) {
                case primitive:
                    type.code = -9; // Should never use
                    break;
                case js:
                    // a native JavaScript value is ever an externref and not a struct
                    type.code = ValueType.externref.getCode();
                    //$FALL-THROUGH$
                case Interface:
                    // exclude it from resort
                    interfaces.add( type );
                    types.remove( t );
                    t--;
                    break;
                default:
                    type.code = useGC ? id++ : ValueType.externref.getCode();
            }
        }


        if( useGC ) {
            resortTypes( types );
        }
        types.addAll( interfaces );
        // with GC an interface reference is a reference to java/lang/Object. A module without any object (only static
        // code with primitive types) has no struct types.
        AnyType interfaceType = useGC ? structTypes.get( "java/lang/Object" ) : ValueType.externref;
        int interfaceCode = interfaceType != null ? interfaceType.getCode() : ValueType.eqref.getCode();

        for( StructType type : types ) {
            JWebAssembly.LOGGER.fine( "write type: " + type.name );
            if( type.getKind() == StructTypeKind.Interface ) {
                type.code = interfaceCode;
            }
            writer.writeStructType( type );
        }

        for( BlockType type : blockTypes.values() ) {
            writer.writeBlockType( type );
            type.code = id++;
        }

        // write type table
        @SuppressWarnings( "resource" )
        LittleEndianOutputStream dataStream = new LittleEndianOutputStream( writer.dataStream );
        typeTableOffset = writer.dataStream.size();
        // the table is indexed by the classIndex. The native array types with GC have no classIndex and must be skipped.
        int[] vtableOffsets = new int[typeIndexCounter];
        for( StructType type : structTypes.values() ) {
            if( type.classIndex >= 0 ) {
                vtableOffsets[type.classIndex] = type.vtableOffset;
            }
        }
        for( int vtableOffset : vtableOffsets ) {
            dataStream.writeInt32( vtableOffset );
        }
    }

    /**
     * WebAssembly 3.0 required that a StructType referenced only already declared types. Sorts the types so that all
     * referenced types have already been declared. If this is not possible due to recursive dependencies, the first and
     * last elements of a recursive group are marked. Since the types are already in the correct order for the most
     * part, a type of bubble sort is used.
     * 
     * @param types
     *            the registered types with its fields and parents
     */
    private void resortTypes( @Nonnull ArrayList<StructType> types ) {
        int lastCode = 0;
        int lastMaxSubcode = 0;
        int repeatCount = 0;
        for( int t = PRIMITIVE_CLASSES.length; t < types.size(); t++ ) {
            StructType type = types.get( t );
            int code = type.code;
            int maxSubcode = maxSubcode( type );
            int diff = maxSubcode - code;
            if( diff > 0 ) {
                int t2 = t + diff;
                if( code == lastCode && maxSubcode == lastMaxSubcode ) {
                    // no more reduce possible
                    if( diff < ++repeatCount ) {
                        resortParentHierachy( types.subList( t, t2 + 1 ) );
                        types.get( t ).startRecursive = true;
                        types.get( t2 ).endRecursive = true;
                        t += diff;
                        continue;
                    }
                } else {
                    repeatCount = 1;
                }
                // try to reduce the recursive group through rotate
                lastCode = code;
                lastMaxSubcode = maxSubcode;
                List<StructType> subList = types.subList( t, t2 + 1 );
                Collections.rotate( subList, -1 );
                for( StructType movedType : subList ) {
                    movedType.code = code++;
                }
                t--;
            }
        }
    }

    /**
     * Maximum sub type code
     * 
     * @param type
     *            the starting type
     * @return the code or -1 if subtype was found with a higher/later code
     */
    private int maxSubcode( StructType type ) {
        int code = type.getCode();
        int maxSubcode = -1;
        //f=0 for StructTypeKind.array_native
        for( int f = 0; f < type.fields.size(); f++ ) {
            AnyType subtype = type.fields.get( f ).getType();
            int subcode = subtype.getCode();
            if( subcode >= code ) {
                maxSubcode = Math.max( maxSubcode, subcode );
                if( subcode > code ) {
                    maxSubcode = Math.max( maxSubcode, maxSubcode( (StructType)subtype ) );
                }
            }
        }
        if( type.parent != null && type.parent.code > code ) {
            maxSubcode = Math.max( maxSubcode, type.parent.code );
        }
        return maxSubcode;
    }

    /**
     * Within a recursive group the parent types must define before the extended types. Through the reducing of group it
     * can occur that a parent move to bottom.
     * 
     * @param recursiveTypes
     *            the recursive group
     */
    void resortParentHierachy( @Nonnull List<StructType> recursiveTypes ) {
        for( int t = 0; t < recursiveTypes.size(); t++ ) {
            StructType type = recursiveTypes.get( t );
            int code = type.code;
            StructType parent = type.parent;
            if( parent != null && parent.code > code ) {
                Collections.swap( recursiveTypes, t, t + parent.code - code );
                type.code = parent.code;
                parent.code = code;
            }
        }
    }

    /**
     * Create an accessor for typeTableOffset and mark it.
     * 
     * @return the function name
     */
    WatCodeSyntheticFunctionName getTypeTableMemoryOffsetFunctionName() {
        WatCodeSyntheticFunctionName offsetFunction =
                        new WatCodeSyntheticFunctionName( "java/lang/Class", "typeTableMemoryOffset", "()I", "", null, ValueType.i32 ) {
                            protected String getCode() {
                                return "i32.const " + typeTableOffset;
                            }
                        };
        options.functions.addReplacement( offsetFunction, null );
        return offsetFunction;
    }

    /**
     * Create an accessor for the count of entries in the type table and mark it.
     * 
     * @return the function name
     */
    WatCodeSyntheticFunctionName getTypeCountFunctionName() {
        WatCodeSyntheticFunctionName countFunction =
                        new WatCodeSyntheticFunctionName( "java/lang/Class", "typeCount", "()I", "", null, ValueType.i32 ) {
                            protected String getCode() {
                                return "i32.const " + typeIndexCounter;
                            }
                        };
        options.functions.addReplacement( countFunction, null );
        return countFunction;
    }

    /**
     * Get the function name to get a constant class.
     * 
     * @return the function
     */
    @Nonnull
    FunctionName getClassConstantFunction() {
        return CLASS_CONSTANT_FUNCTION;
    }

    /**
     * Check the internal state of the manager and create initial classes.
     * 
     * @param newType
     *            the requested type for debug output
     */
    private void checkStructTypesState( Object newType ) {
        JWebAssembly.LOGGER.fine( "\t\ttype: " + newType );
        if( isFinish ) {
            throw new WasmException( "Register needed type after scanning: " + newType, -1 );
        }

        if( structTypes.size() == 0 ) {
            for( String primitiveTypeName : PRIMITIVE_CLASSES ) {
                structTypes.put( primitiveTypeName, new StructType( primitiveTypeName, StructTypeKind.primitive, this, null ) );
            }
        }
    }

    /**
     * Get the StructType if it exists. No instance is created.
     * 
     * @param name
     *            the type name like java/lang/Object
     * @return the struct type or null
     */
    @Nullable
    StructType getIfExists( @Nonnull String name ) {
        return structTypes.get( classFileLoader.getTargetClassName( name ) );
    }

    /**
     * Get the StructType. If needed an instance is created.
     * 
     * @param name
     *            the type name like java/lang/Object
     * @return the struct type
     */
    @Nonnull
    public StructType valueOf( @Nonnull String name ) {
        name = classFileLoader.getTargetClassName( name );
        StructType type = structTypes.get( name );
        if( type == null ) {
            if( name.startsWith( "[" ) ) {
                return (StructType)new ValueTypeParser( name, options.types ).next();
            } else {
                checkStructTypesState( name );
                ClassFile classFile;
                try {
                    classFile = classFileLoader.getClassFile( name );
                } catch( IOException ex ) {
                    throw new UncheckedIOException( ex );
                }
                StructType parent = null;
                ConstantClass superClass = classFile.getSuperClass();
                if( superClass != null ) {
                    parent = valueOf( superClass.getName() );
                }
                StructTypeKind kind;
                if( classFile.getType() == Type.Interface ) {
                    kind = isJSValue( classFile ) ? StructTypeKind.js : StructTypeKind.Interface;
                } else {
                    kind = StructTypeKind.normal;
                }
                type = new StructType( name, kind, this, parent );
            }

            structTypes.put( name, type );
        }
        return type;
    }

    /**
     * If the interface is the marker interface for native JavaScript values or a sub interface of it. Such values are
     * an externref in WebAssembly. They can not be cast to java/lang/Object with GC.
     *
     * @param classFile
     *            the class file of an interface
     * @return true, if a JavaScript value
     */
    private boolean isJSValue( @Nonnull ClassFile classFile ) {
        if( JS_VALUE.equals( classFile.getThisClass().getName() ) ) {
            return true;
        }
        try {
            for( ConstantClass iface : classFile.getInterfaces() ) {
                ClassFile ifaceFile = classFileLoader.getClassFile( iface.getName() );
                if( ifaceFile != null && isJSValue( ifaceFile ) ) {
                    return true;
                }
            }
        } catch( IOException ex ) {
            throw new UncheckedIOException( ex );
        }
        return false;
    }

    /**
     * Get the array type for the given component type.
     *
     * @param arrayType
     *            the component type of the array
     * @return the array type
     */
    @Nonnull
    public ArrayType arrayType( AnyType arrayType ) {
        ArrayType type = (ArrayType)structTypes.get( arrayType );
        if( type == null ) {
            checkStructTypesState( arrayType );

            int componentClassIndex;
            if( !arrayType.isRefType() ) {
                // see ReplacementForClass.getPrimitiveClass(String)
                switch( (ValueType)arrayType ) {
                    case bool:
                        componentClassIndex = 0;
                        break;
                    case i8:
                        componentClassIndex = 1;
                        break;
                    case u16:
                        componentClassIndex = 2;
                        break;
                    case f64:
                        componentClassIndex = 3;
                        break;
                    case f32:
                        componentClassIndex = 4;
                        break;
                    case i32:
                        componentClassIndex = 5;
                        break;
                    case i64:
                        componentClassIndex = 6;
                        break;
                    case i16:
                        componentClassIndex = 7;
                        break;
                    case eqref:
                    case externref:
                        componentClassIndex = valueOf( "java/lang/Object" ).classIndex;
                        break;
                    default:
                        throw new WasmException( "Not supported array type: " + arrayType, -1 );
                }
            } else {
                componentClassIndex = ((StructType)arrayType).classIndex;
            }

            type = new ArrayType( arrayType, this, componentClassIndex, options );
            structTypes.put( arrayType, type );
        }
        return type;
    }

    /**
     * Get the native array type for the given component type. Only one instance can exist for each
     * component type, because the native wasm GC array type is shared for all object arrays.
     * 
     * @param name
     *            the native type name
     * @param componentType
     *            the component type of the native array
     * @return the native array type
     */
    @Nonnull
    public ArrayType nativeArrayType( @Nonnull String name, @Nonnull AnyType componentType ) {
        ArrayType type = (ArrayType)structTypes.get( name );
        if( type == null ) {
            checkStructTypesState( name );
            type = new ArrayType( name, StructTypeKind.array_native, this, componentType );
            structTypes.put( name, type );
        }
        return type;
    }

    /**
     * Create a lambda type
     * 
     * @param method
     *            the BootstrapMethod from the parsed class file
     * @param factorySignature
     *            Get the signature of the factory method. For example "()Ljava.lang.Runnable;" for the lambda expression
     *            <code>Runnable run = () -&gt; foo();</code>
     * @param interfaceMethodName
     *            the name of the implemented method in the interface
     * @param lineNumber
     *            the line number in the Java source code
     * @return the type
     */
    LambdaType lambdaType( @Nonnull LambdaMetaFactoryBootstrap method, String factorySignature, String interfaceMethodName, int lineNumber ) {
        ConstantRef implMethod = method.getImplMethod();
        FunctionName syntheticLambdaFunctionName = new FunctionName( implMethod );

        Iterator<AnyType> parser = new ValueTypeParser( factorySignature, this );
        ArrayList<AnyType> params = new ArrayList<>();
        do {
            AnyType param = parser.next();
            if( param == null ) {
                break;
            }
            params.add( param );
        } while( true );
        StructType interfaceType = (StructType)parser.next();

        // a method reference can be used with different interfaces or captured values, that the key must include all
        String key = implMethod.getName() + implMethod.getType() + method.getImplMethodKind() + factorySignature + method.getSamMethodType() + method.getInstantiatedMethodType();
        String typeName = implMethod.getClassName() + "$$" + implMethod.getName() + "/" + Math.abs( key.hashCode() );

        LambdaType type = (LambdaType)structTypes.get( typeName );
        if( type == null ) {
            type = new LambdaType( typeName, method, params, interfaceType, syntheticLambdaFunctionName, interfaceMethodName, this, lineNumber );

            structTypes.put( typeName, type );
        }
        return type;
    }

    /**
     * Create block type
     * 
     * @param params
     *            the parameters
     * @param results
     *            the results
     * @return the type
     */
    @Nonnull
    public BlockType blockType( List<AnyType> params, List<AnyType> results ) {
        BlockType blockType = new BlockType( params, results );
        BlockType type = blockTypes.get( blockType );
        if( type != null ) {
            return type;
        }
        blockTypes.put( blockType, blockType );
        return blockType;
    }

    /**
     * Create the FunctionName for a virtual call. The function has 2 parameters (THIS, virtualfunctionIndex) and
     * returns the index of the function.
     * 
     * @return the name
     */
    @Nonnull
    WatCodeSyntheticFunctionName createCallVirtual() {
        return new WatCodeSyntheticFunctionName( //
                        "callVirtual", "local.get 0 " // THIS
                                        + "struct.get java/lang/Object .vtable " // vtable is on index 0
                                        + "local.get 1 " // virtualFunctionIndex
                                        + "i32.add " //
                                        + "i32.load offset=0 align=4 " //
                                        + "return " //
                        , valueOf( "java/lang/Object" ), ValueType.i32, null, ValueType.i32 ); // THIS, virtualfunctionIndex, returns functionIndex
    }

    /**
     * Create the FunctionName for a interface call. The function has 3 parameters (THIS,classIndex,
     * virtualfunctionIndex) and returns the index of the function.
     * 
     * @return the name
     */
    @Nonnull
    WatCodeSyntheticFunctionName createCallInterface() {
        /*
        static int callInterface( OBJECT THIS, int classIndex, int virtualfunctionIndex ) {
            int table = THIS.vtable;
            table += i32_load[table];
        
            do {
                int nextClass = i32_load[table];
                if( nextClass == classIndex ) {
                    return i32_load[table + virtualfunctionIndex];
                }
                if( nextClass == 0 ) {
                    return -1;//throw new NoSuchMethodError();
                }
                table += i32_load[table + 4];
            } while( true );
        }
         */
        return new WatCodeSyntheticFunctionName( //
                        "callInterface", "local.get 0 " // $THIS
                                        + "struct.get java/lang/Object .vtable " // vtable is on index 0
                                        + "local.tee 3 " // save $table
                                        + "i32.load offset=" + TYPE_DESCRIPTION_INTERFACE_OFFSET + " align=4 " // get offset of itable (int position 0, byte position 0)
                                        + "local.get 3 " // save $table
                                        + "i32.add " // $table += i32_load[$table]
                                        + "local.set 3 " // save $table, the itable start location
                                        + "loop" //
                                        + "  local.get 3" // get $table
                                        + "  i32.load offset=0 align=4" + "  local.tee 4" // save $nextClass
                                        + "  local.get 1" // get $classIndex
                                        + "  i32.eq" //
                                        + "  if" // $nextClass == $classIndex
                                        + "    local.get 3" // get $table
                                        + "    local.get 2" // get $virtualfunctionIndex
                                        + "    i32.add" // $table + $virtualfunctionIndex
                                        + "    i32.load offset=0 align=4" // get the functionIndex
                                        + "    return" //
                                        + "  end" //
                                        + "  local.get 4" // save $nextClass
                                        + "  i32.eqz" //
                                        + "  if" // current offset == end offset
                                        + "    unreachable" // TODO throw a ClassCastException if exception handling is supported
                                        + "  end" //
                                        + "  local.get 3" // get $table
                                        + "  i32.const 4" //
                                        + "  i32.add" // $table + 4
                                        + "  i32.load offset=0 align=4" // get the functionIndex
                                        + "  local.get 3" // $table
                                        + "  i32.add" // $table += i32_load[table + 4];
                                        + "  local.set 3" // set $table
                                        + "  br 0 " //
                                        + "end " //
                                        + "unreachable" // should never reach
                        , valueOf( "java/lang/Object" ), ValueType.i32, ValueType.i32, null, ValueType.i32 ); // THIS, classIndex, virtualfunctionIndex, returns functionIndex
    }

    /**
     * Create the FunctionName for the INSTANCEOF operation and mark it as used. The function has 2 parameters (THIS,
     * classIndex) and returns true if there is a match.
     * 
     * @return the name
     */
    WatCodeSyntheticFunctionName createInstanceOf() {
        return new WatCodeSyntheticFunctionName( //
                        "instanceof", "local.get 0 " // THIS
                                        + "ref.is_null if i32.const 0 return end " // NULL check
                                        + "local.get 0 " // THIS
                                        + "struct.get java/lang/Object .vtable " // vtable is on index 0
                                        + "local.tee 2 " // save the vtable location
                                        + "i32.load offset=" + TYPE_DESCRIPTION_INSTANCEOF_OFFSET + " align=4 " // get offset of instanceof inside vtable (int position 1, byte position 4)
                                        + "local.get 2 " // get the vtable location
                                        + "i32.add " //
                                        + "local.tee 2 " // save the instanceof location
                                        + "i32.load offset=0 align=4 " // count of instanceof entries
                                        + "i32.const 4 " //
                                        + "i32.mul " //
                                        + "local.get 2 " // get the instanceof location
                                        + "i32.add " //
                                        + "local.set 3 " // save end position
                                        + "loop" //
                                        + "  local.get 2 " // get the instanceof location pointer
                                        + "  local.get 3 " // get the end location
                                        + "  i32.eq" //
                                        + "  if" // current offset == end offset
                                        + "    i32.const 0" // not found
                                        + "    return" //
                                        + "  end" //
                                        + "  local.get 2" // get the instanceof location pointer
                                        + "  i32.const 4" //
                                        + "  i32.add" // increment offset
                                        + "  local.tee 2" // save the instanceof location pointer
                                        + "  i32.load offset=0 align=4" //
                                        + "  local.get 1" // the class index that we search
                                        + "  i32.ne" //
                                        + "  br_if 0 " //
                                        + "end " //
                                        + "i32.const 1 " // class/interface found
                                        + "return " //
                        , valueOf( "java/lang/Object" ), ValueType.i32, null, ValueType.i32 ); // THIS, classIndex, returns boolean
    }

    /**
     * Create the FunctionName for the CAST operation and mark it as used. The function has 2 parameters (THIS,
     * classIndex) and returns this if the type match else it throw an exception.
     *
     * @param useEH
     *            true, if exception handling is enabled. Without it a failed cast traps.
     * @return the name
     */
    WatCodeSyntheticFunctionName createCast( boolean useEH ) {
        return new WatCodeSyntheticFunctionName( //
                        "cast", "local.get 0 " // THIS
                                        + "ref.is_null if local.get 0 return end " // NULL check
                                        + "local.get 0 " // THIS
                                        + "local.get 1 " // the class index that we search
                                        + "call $.instanceof()V " // the synthetic signature of ArraySyntheticFunctionName
                                        + "if " //
                                        + "  local.get 0 " // THIS
                                        + "  return " //
                                        + "end " //
                                        + (useEH ? "local.get 0 local.get 1 call $java/lang/Class.classCastException(Ljava/lang/Object;I)V " : "") // throw a ClassCastException
                                        + "unreachable " //
                        , valueOf( "java/lang/Object" ), ValueType.i32, null, valueOf( "java/lang/Object" ) );
    }

    /**
     * The kind of type
     * 
     * @author Volker Berlin
     */
    public static enum StructTypeKind {
        primitive, normal, array, array_native, lambda, Interface,
        /** a native JavaScript value (interface JSValue and its sub interfaces), an externref in WebAssembly */
        js;
    }

    /**
     * A reference to a type.
     * 
     * @author Volker Berlin
     */
    public static class StructType implements AnyType {

        private final String                        name;

        private final StructTypeKind                kind;

        private final TypeManager                   manager;

        private final int                           classIndex;

        private int                                 code;

        private HashSet<String>                     neededFields = new HashSet<>();

        private List<NamedStorageType>              fields;

        private List<FunctionName>                  vtable;

        private Set<StructType>                     instanceOFs;

        private Map<StructType, List<FunctionName>> interfaceMethods;

        /**
         * The offset to the vtable in the data section.
         */
        private int                                 vtableOffset;

        /**
         * The copy function for Object.clone() with GC or null.
         */
        private FunctionName                        cloneFunction;

        private StructType                          parent;

        private boolean                             startRecursive;
        private boolean                             endRecursive;

        /**
         * Create a reference to type
         * 
         * @param name
         *            the Java class name like "java/lang/String"
         * @param kind
         *            the type kind
         * @param manager
         *            the manager which hold all StructTypes
         * @param parent the parent type (extends from) 
         */
        protected StructType( @Nonnull String name, @Nonnull StructTypeKind kind, @Nonnull TypeManager manager, @Nullable StructType parent ) {
            this.name = name;
            this.kind = kind;
            this.manager = manager;
            this.parent = parent;
            switch( kind ) {
                case array_native:
                    this.classIndex = -1;
                    break;
                default:
                    this.classIndex = manager.typeIndexCounter++;
            }
        }

        /**
         * Get the copy function for Object.clone() with GC.
         *
         * @return the function or null if not set
         */
        @Nullable
        FunctionName getCloneFunction() {
            return cloneFunction;
        }

        /**
         * Set the copy function for Object.clone() with GC.
         *
         * @param cloneFunction
         *            the function
         */
        void setCloneFunction( @Nonnull FunctionName cloneFunction ) {
            this.cloneFunction = cloneFunction;
        }

        /**
         * Mark that the field was used in any getter or setter.
         * 
         * @param fieldName
         *            the name of the field
         */
        void useFieldName( NamedStorageType fieldName ) {
            neededFields.add( fieldName.getName() );
        }

        /**
         * Write this struct type and initialize internal structures
         * 
         * @param functions
         *            the used functions for the vtables of the types
         * @param types
         *            for types of fields
         * @param classFileLoader
         *            for loading the class files
         * @throws IOException
         *             if any I/O error occur on loading or writing
         */
        private void scanTypeHierarchy( FunctionManager functions, TypeManager types, ClassFileLoader classFileLoader ) throws IOException {
            JWebAssembly.LOGGER.fine( "scan type hierachy: " + name );
            fields = new ArrayList<>();
            vtable = new ArrayList<>();
            instanceOFs = new LinkedHashSet<>(); // remembers the order from bottom to top class.
            instanceOFs.add( this );
            interfaceMethods = new LinkedHashMap<>();
            switch( kind ) {
                case primitive:
                case js: // native JavaScript value, no fields and no vtable
                    // nothing
                    break;
                case array:
                    // arrays of reference types are covariant: Foo[][] instanceof Bar[][], Object[][], Object[] and Object if Foo extends Bar
                    for( StructType parent = getParent(); parent != null; parent = parent.getParent() ) {
                        instanceOFs.add( parent );
                    }
                    // the interfaces Cloneable and Serializable and the arrays of the interfaces of the component
                    for( StructType type : types.structTypes.values() ) {
                        if( (type.kind == StructTypeKind.Interface || type.kind == StructTypeKind.array) && isSubTypeOf( type ) ) {
                            instanceOFs.add( type );
                        }
                    }
                    HashSet<String> allNeededFields = new HashSet<>();
                    listStructFields( "java/lang/Object", functions, types, classFileLoader, allNeededFields );
                    fields.add( ((ArrayType)this).getNativeFieldName() );
                    break;
                case array_native:
                    fields.add( new NamedStorageType( ((ArrayType)this).getArrayType(), null, null ) );
                    break;
                case lambda:
                    allNeededFields = new HashSet<>();
                    listStructFields( "java/lang/Object", functions, types, classFileLoader, allNeededFields );
                    LambdaType lambda = (LambdaType)this;
                    fields.addAll( lambda.getParamFields() );
                    listLambdaInterfaces( lambda, functions, types, classFileLoader );
                    break;
                default:
                    // add all interfaces to the instanceof set
                    listInterfaces( functions, types, classFileLoader );

                    allNeededFields = new HashSet<>();
                    listStructFields( name, functions, types, classFileLoader, allNeededFields );
            }
        }

        /**
         * Add a type to the instanceof list if the type is used in the module.
         * 
         * @param className
         *            the class name of the type
         * @param types
         *            the type manager
         */
        private void addInstanceOf( String className, TypeManager types ) {
            StructType type = types.structTypes.get( className );
            if( type != null ) {
                instanceOFs.add( type );
            }
        }

        /**
         * List the non static fields of the class and its super classes.
         * 
         * @param className
         *            the className to list. because the recursion this must not the name of this class
         * @param functions
         *            the used functions for the vtables of the types
         * @param types
         *            for types of fields
         * @param classFileLoader
         *            for loading the class files
         * @param allNeededFields
         *            for recursive call list this all used fields
         * @throws IOException
         *             if any I/O error occur on loading or writing
         */
        private void listStructFields( String className, FunctionManager functions, TypeManager types, ClassFileLoader classFileLoader, HashSet<String> allNeededFields ) throws IOException {
            ClassFile classFile = classFileLoader.get( className );
            if( classFile == null ) {
                throw new WasmException( "Missing class: " + className, -1 );
            }

            // interface does not need to resolve
            if( classFile.getType() == Type.Interface ) {
                // to make it possible to cast an interface to java/lang/Object it must have the same fileds also if we never create an instance
                fields.add( new NamedStorageType( ValueType.i32, className, FIELD_VTABLE ) );
                fields.add( new NamedStorageType( ValueType.i32, className, FIELD_HASHCODE ) );
                addInstanceOf( "java/lang/Object", types ); // for Class.isAssignableFrom()
                return;
            }

            {
                // list all used fields
                StructType type = types.structTypes.get( className );
                if( type != null ) {
                    allNeededFields.addAll( type.neededFields );
                    instanceOFs.add( type );
                }
            }

            // List stuff of super class
            ConstantClass superClass = classFile.getSuperClass();
            if( superClass != null ) {
                String superClassName = superClass.getName();
                listStructFields( superClassName, functions, types, classFileLoader, allNeededFields );
            } else {
                fields.add( new NamedStorageType( ValueType.i32, className, FIELD_VTABLE ) );
                fields.add( new NamedStorageType( ValueType.i32, className, FIELD_HASHCODE ) );
            }

            // list all fields
            for( FieldInfo field : classFile.getFields() ) {
                if( field.isStatic() ) {
                    continue;
                }
                if( !allNeededFields.contains( field.getName() ) ) {
                    continue;
                }
                fields.add( new NamedStorageType( className, field, types ) );
            }

            // calculate the vtable (the function indexes of the virtual methods)
            for( MethodInfo method : classFile.getMethods() ) {
                if( method.isStatic() || CONSTRUCTOR.equals( method.getName() ) ) {
                    continue;
                }
                FunctionName funcName = new FunctionName( method );

                addOrUpdateVTable( functions, funcName, false );
            }

            // search if there is a default implementation in an interface
            for( ConstantClass interClass : classFile.getInterfaces() ) {
                String interName = interClass.getName();
                ClassFile interClassFile = classFileLoader.get( interName );
                for( MethodInfo interMethod : interClassFile.getMethods() ) {
                    FunctionName funcName = new FunctionName( interMethod );
                    if( functions.isUsed( funcName ) ) {
                        addOrUpdateVTable( functions, funcName, true );
                    }
                }
            }
        }

        /**
         * Add the function to the vtable or replace if already exists
         * 
         * @param functions
         *            the function manager
         * @param funcName
         *            the function to added
         * @param isDefault
         *            true, if the function is a default implementation of a interface
         */
        private void addOrUpdateVTable( FunctionManager functions, FunctionName funcName, boolean isDefault ) {
            int idx = 0;
            // search if the method is already in our list
            for( ; idx < vtable.size(); idx++ ) {
                FunctionName func = vtable.get( idx );
                if( func.methodName.equals( funcName.methodName ) && func.signature.equals( funcName.signature ) ) {
                    if( UnsafeManager.isReplacedMethod( funcName ) ) {
                        // methods of classes like MethodHandles$Lookup are never compiled, there are no instances at runtime
                        break;
                    }
                    if( !isDefault || functions.getITableIndex( func ) >= 0 ) {
                        vtable.set( idx, funcName ); // use the override method
                        functions.markAsNeeded( funcName, true ); // mark all overridden methods also as needed if the super method is used
                    }
                    break;
                }
            }
            if( idx == vtable.size() && functions.isUsed( funcName ) ) {
                // if a new needed method then add it
                vtable.add( funcName );
            }
            if( idx < vtable.size() ) {
                functions.setVTableIndex( funcName, idx + VTABLE_FIRST_FUNCTION_INDEX );
            }
        }

        /**
         * List all interfaces of this StructType and and mark all instance methods of used interface methods.
         * 
         * <li>Add all used interfaces to the instanceOf set.</li>
         * <li>Create the itable for every interface. A list of real functions that should be called if the interface
         * method is called for this type.</li>
         * <li>mark all implementations of used interface method in this type as used. For example if
         * "java/util/List.size()I" is used anywhere and this StructType implements "java/util/List" then the "size()I"
         * method of this StrucType must also compiled.</li>
         * 
         * @param functions
         *            the used functions for the vtables of the types
         * @param types
         *            for types of fields
         * @param classFileLoader
         *            for loading the class files
         * @throws IOException
         *             if any I/O error occur on loading or writing
         */
        private void listInterfaces( FunctionManager functions, TypeManager types, ClassFileLoader classFileLoader ) throws IOException {
            // all implemented interfaces in the hierarchy
            Set<StructType> interfaceTypes = new LinkedHashSet<>();
            // all classes in the hierarchy
            ArrayList<ClassFile> classFiles = new ArrayList<>();

            // list classes of the hierarchy and its interfaces
            Set<String> interfaceNames = new LinkedHashSet<>();
            for( ClassFile classFile = classFileLoader.getClassFile( name );; ) {
                classFiles.add( classFile );
                listInterfaceTypes( classFile, types, classFileLoader, interfaceTypes, interfaceNames );

                ConstantClass superClass = classFile.getSuperClass();
                if( superClass == null ) {
                    break;
                }
                classFile = classFileLoader.getClassFile( superClass.getName() );
            }

            // if the top most class abstract then there can be no instance. A itable we need only for an instance
            if( classFiles.get( 0 ).isAbstract() ) {
                return;
            }

            // create the itables for all interfaces of this type
            for( StructType type : interfaceTypes ) {
                String interName = type.name;
                ClassFile interClassFile = classFileLoader.getClassFile( interName );
                List<FunctionName> iMethods = null;

                for( MethodInfo interMethod : interClassFile.getMethods() ) {
                    FunctionName iName = new FunctionName( interMethod );
                    if( functions.isUsed( iName ) ) {
                        MethodInfo method = null;
                        for( ClassFile classFile : classFiles ) {
                            method = classFile.getMethod( iName.methodName, iName.signature );
                            if( method != null ) {
                                break;
                            }
                        }

                        if( method == null ) {
                            // search if there is a default implementation in an interface
                            for( String iClassName : interfaceNames ) {
                                ClassFile iClassFile = classFileLoader.getClassFile( iClassName );
                                method = iClassFile.getMethod( iName.methodName, iName.signature );
                                if( method != null ) {
                                    break;
                                }
                            }
                        }

                        if( method != null ) {
                            FunctionName methodName = new FunctionName( method );
                            functions.markAsNeeded( methodName, !method.isStatic() );
                            if( iMethods == null ) {
                                interfaceMethods.put( type, iMethods = new ArrayList<>() );
                            }
                            iMethods.add( methodName );
                            functions.setITableIndex( iName, iMethods.size() + 1 ); // on the first two place the classIndex and the next position is saved
                        } else {
                            throw new WasmException( "No implementation of used interface method " + iName.signatureName + " for type " + name, -1 );
                        }
                    }
                }
            }
        }

        /**
         * Create the itables of a lambda type for its interface and the super interfaces. The functional interface
         * method is implemented by the lambda method. Other used methods are the default methods of the interfaces
         * (for example CharPredicate.union() in java.util.regex.Pattern of Java 11). The itable index of every
         * interface method is calculated like in {@link #listInterfaces(FunctionManager, TypeManager, ClassFileLoader)}
         * that it is equals for lambdas and classes.
         *
         * @param lambda
         *            this lambda type
         * @param functions
         *            the used functions for the vtables of the types
         * @param types
         *            for types of fields
         * @param classFileLoader
         *            for loading the class files
         * @throws IOException
         *             if any I/O error occur on loading or writing
         */
        private void listLambdaInterfaces( LambdaType lambda, FunctionManager functions, TypeManager types, ClassFileLoader classFileLoader ) throws IOException {
            FunctionName lambdaMethod = lambda.getLambdaMethod();
            String samName = lambda.getInterfaceMethodName();
            String samSignature = lambdaMethod.signature;

            // the interface of the lambda and all super interfaces, the most specific first
            StructType interfaceType = lambda.getInterfaceType();
            Set<StructType> interfaceTypes = new LinkedHashSet<>();
            Set<String> interfaceNames = new LinkedHashSet<>();
            interfaceTypes.add( interfaceType );
            interfaceNames.add( interfaceType.name );
            instanceOFs.add( interfaceType );
            listInterfaceTypes( classFileLoader.getClassFile( interfaceType.name ), types, classFileLoader, interfaceTypes, interfaceNames );

            // the additional interfaces from LambdaMetafactory.altMetafactory, for example of an intersection type
            for( String marker : lambda.getMarkerInterfaces() ) {
                if( interfaceNames.add( marker ) ) {
                    StructType type = types.structTypes.get( marker );
                    if( type != null ) {
                        interfaceTypes.add( type );
                        instanceOFs.add( type );
                    }
                    listInterfaceTypes( classFileLoader.getClassFile( marker ), types, classFileLoader, interfaceTypes, interfaceNames );
                }
            }

            for( StructType type : interfaceTypes ) {
                ClassFile interClassFile = classFileLoader.getClassFile( type.name );
                List<FunctionName> iMethods = null;

                for( MethodInfo interMethod : interClassFile.getMethods() ) {
                    FunctionName iName = new FunctionName( interMethod );
                    if( !functions.isUsed( iName ) ) {
                        continue;
                    }
                    FunctionName methodName = null;
                    if( samName.equals( iName.methodName ) && samSignature.equals( iName.signature ) ) {
                        methodName = lambdaMethod;
                    } else {
                        // search for an implementation in the interfaces, for example a default method
                        MethodInfo method = null;
                        for( String iClassName : interfaceNames ) {
                            method = classFileLoader.getClassFile( iClassName ).getMethod( iName.methodName, iName.signature );
                            if( method != null && !method.isAbstract() ) {
                                break;
                            }
                            method = null;
                        }
                        if( method == null ) {
                            // methods of java.lang.Object like equals() can also be declared in an interface
                            method = classFileLoader.getClassFile( "java/lang/Object" ).getMethod( iName.methodName, iName.signature );
                        }
                        if( method != null ) {
                            methodName = new FunctionName( method );
                            functions.markAsNeeded( methodName, !method.isStatic() );
                        }
                    }
                    if( methodName == null ) {
                        if( !samName.equals( iName.methodName ) ) {
                            throw new WasmException( "No implementation of used interface method " + iName.signatureName + " for lambda " + name, -1 );
                        }
                        // a redeclaration of the functional method with another signature without a bridge method in
                        // the interface, the LambdaMetafactory creates a bridge (FLAG_BRIDGES)
                        methodName = lambda.getBridgeMethod( iName.signature );
                        functions.markAsNeeded( methodName, true );
                    }
                    if( iMethods == null ) {
                        interfaceMethods.put( type, iMethods = new ArrayList<>() );
                    }
                    iMethods.add( methodName );
                    functions.setITableIndex( iName, iMethods.size() + 1 ); // on the first two place the classIndex and the next position is saved
                }
            }
        }

        /**
         * List all interface StrucTypes recursively.
         * 
         * @param classFile
         *            The class from which the interfaces should listed
         * @param types
         *            the type manager with references to the types
         * @param classFileLoader
         *            for loading the class files
         * @param interfaceTypes
         *            the target
         * @param interfaceNames
         *            already listed interfaces to prevent a endless loop
         * @throws IOException
         *             if any I/O error occur on loading or writing
         */
        private void listInterfaceTypes( ClassFile classFile, TypeManager types, ClassFileLoader classFileLoader, Set<StructType> interfaceTypes, Set<String> interfaceNames ) throws IOException {
            // first list the direct interfaces
            ArrayList<ClassFile> later = null;
            for( ConstantClass interClass : classFile.getInterfaces() ) {
                String interName = interClass.getName();
                if( interfaceNames.add( interName ) ) {
                    StructType type = types.structTypes.get( interName );
                    if( type != null ) {
                        interfaceTypes.add( type );
                        // add all used interfaces to the instanceof set
                        instanceOFs.add( type );
                    }
                    ClassFile interClassFile = classFileLoader.get( interName );
                    if( interClassFile != null ) {
                        if( later == null ) {
                            later = new ArrayList<>();
                        }
                        later.add( interClassFile );
                    }
                }
            }
            // then possible super interfaces, the order is important for default methods
            if( later != null ) {
                for( ClassFile interClassFile : later ) {
                    listInterfaceTypes( interClassFile, types, classFileLoader, interfaceTypes, interfaceNames );
                }
            }
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public int getCode() {
            return code;
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public boolean isRefType() {
            return true;
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public boolean isSubTypeOf( AnyType type ) {
            if( type == this || type == ValueType.externref || type == ValueType.anyref || type == ValueType.eqref ) {
                return true;
            }
            if( !(type instanceof StructType) ) {
                return false;
            }
            StructType structType = (StructType)type;
            if( kind != structType.kind && 
                !((kind == StructTypeKind.normal || kind == StructTypeKind.Interface) &&
                (structType.kind == StructTypeKind.normal || structType.kind == StructTypeKind.Interface)) ) {
                return false;
            }

            try {
                ClassFile classFile = manager.classFileLoader.get( name );
                String otherTypeName = structType.name;
                while( classFile != null ) {
                    if( isSubTypeOf( classFile, otherTypeName )) {
                        return true;
                    }

                    ConstantClass superClass = classFile.getSuperClass();
                    if( superClass == null ) {
                        break;
                    }
                    String superName = superClass.getName();
                    if( superName.equals( otherTypeName ) ) {
                        return true;
                    }
                    classFile = manager.classFileLoader.get( superName );
                }
            } catch( IOException ex ) {
                throw new UncheckedIOException( ex );
            }

            return false;
        }

        /**
         * Check for sub interface recursively.
         * 
         * @param classFile
         *            the class file to check
         * @param otherTypeName
         *            the searching interface name
         * @return true, if a sub interface
         * @throws IOException
         *             If any I/O error occur
         */
        private boolean isSubTypeOf( ClassFile classFile, String otherTypeName ) throws IOException {
            for( ConstantClass iface : classFile.getInterfaces() ) {
                if( iface.getName().equals( otherTypeName ) ) {
                    return true;
                }
                ClassFile iClassFile = manager.classFileLoader.get( iface.getName() );
                if( iClassFile != null && isSubTypeOf( iClassFile, otherTypeName ) ) {
                    return true;
                }
            }
            return false;
        }

        /**
         * Get the parent type if any
         * 
         * @return the parent
         */
        public StructType getParent() {
            return parent;
        }

        /**
         * Get kind of the StructType
         * 
         * @return the type kind
         */
        public StructTypeKind getKind() {
            return kind;
        }

        /**
         * Get the name of the Java type
         * 
         * @return the name
         */
        public String getName() {
            return name;
        }

        /**
         * The running index of the class/type for class meta data, instanceof and interface calls.
         * 
         * @return the unique index
         */
        public int getClassIndex() {
            return classIndex;
        }

        /**
         * The running index of the component/array class/type for class meta data, instanceof and interface calls.
         * 
         * @return the unique index or -1 id not an array
         */
        protected int getComponentClassIndex() {
            return -1;
        }

        /**
         * Get the fields of this struct
         * 
         * @return the fields
         */
        public List<NamedStorageType> getFields() {
            return fields;
        }

        /**
         * Write the struct/class meta data to the datastream and set the offset position.
         * 
         * @param dataStream
         *            the target stream
         * @param getFunctionsID
         *            source for function IDs
         * @param options
         *            the compiler options
         * @throws IOException
         *             should never occur
         * @see TypeManager#TYPE_DESCRIPTION_INTERFACE_OFFSET
         * @see TypeManager#TYPE_DESCRIPTION_INSTANCEOF_OFFSET
         * @see TypeManager#TYPE_DESCRIPTION_TYPE_NAME
         */
        public void writeToStream( ByteArrayOutputStream dataStream, ToIntFunction<FunctionName> getFunctionsID, WasmOptions options ) throws IOException {
            /*
                 ┌───────────────────────────────────────┐
                 | Offset to the interfaces    [4 bytes] |
                 ├───────────────────────────────────────┤
                 | Offset to the instanceof    [4 bytes] |
                 ├───────────────────────────────────────┤
                 | String id of the class name [4 bytes] |
                 ├───────────────────────────────────────┤
                 | array component type        [4 bytes] |
                 ├───────────────────────────────────────┤
                 | Offset to field descript.   [4 bytes] |
                 ├───────────────────────────────────────┤
                 | clone function index or -1  [4 bytes] |
                 ├───────────────────────────────────────┤
                 | first vtable entry          [4 bytes] |
                 ├───────────────────────────────────────┤
                 |     .....                             |
                 ├───────────────────────────────────────┤
                 | interface calls (itable)              |
                 ├───────────────────────────────────────┤
                 | list of instanceof    [4*(n+1) bytes] |
                 ├───────────────────────────────────────┤
                 |     count of entries        [4 bytes] |
                 ├───────────────────────────────────────┤
                 |     own class id            [4 bytes] |
                 ├───────────────────────────────────────┤
                 |     .....             [4*(n-1) bytes] |
                 └───────────────────────────────────────┘
             */
            this.vtableOffset = dataStream.size();

            LittleEndianOutputStream header = new LittleEndianOutputStream( dataStream );
            LittleEndianOutputStream data = new LittleEndianOutputStream();
            for( FunctionName funcName : vtable ) {
                int functIdx = getFunctionsID.applyAsInt( funcName );
                data.writeInt32( functIdx );
            }

            // header position TYPE_DESCRIPTION_INTERFACE_OFFSET
            header.writeInt32( data.size() + VTABLE_FIRST_FUNCTION_INDEX * 4 ); // offset of interface calls
            for( Entry<StructType, List<FunctionName>> entry : interfaceMethods.entrySet() ) {
                data.writeInt32( entry.getKey().getClassIndex() );
                List<FunctionName> iMethods = entry.getValue();
                int nextClassPosition = 4 * (2 + iMethods.size());
                data.writeInt32( nextClassPosition );
                for( FunctionName funcName : iMethods ) {
                    int functIdx = getFunctionsID.applyAsInt( funcName );
                    data.writeInt32( functIdx );
                }
            }
            data.writeInt32( 0 ); // no more interface in itable

            // header position TYPE_DESCRIPTION_INSTANCEOF_OFFSET
            header.writeInt32( data.size() + VTABLE_FIRST_FUNCTION_INDEX * 4 ); // offset of instanceeof list
            data.writeInt32( instanceOFs.size() );
            for( StructType type : instanceOFs ) {
                data.writeInt32( type.getClassIndex() );
            }

            int nameIdx = options.strings.get( getName().replace( '/', '.' ) );
            // header position TYPE_DESCRIPTION_TYPE_NAME
            header.writeInt32( nameIdx ); // string id of the className

            // header position TYPE_DESCRIPTION_ARRAY_TYPE
            header.writeInt32( getComponentClassIndex() );

            // header position TYPE_DESCRIPTION_FIELDS_OFFSET
            header.writeInt32( data.size() + VTABLE_FIRST_FUNCTION_INDEX * 4 );
            if( kind == StructTypeKind.normal ) {
                for( NamedStorageType field : fields ) {
                    nameIdx = options.strings.get( field.getName() );
                    //TODO adapt this format for the reflection API
                    data.writeInt32( nameIdx );
                    data.writeInt32( field.getType().getCode() );
                }
            }

            // header position TYPE_DESCRIPTION_CLONE_FUNCTION
            header.writeInt32( cloneFunction == null ? -1 : getFunctionsID.applyAsInt( cloneFunction ) );

            data.writeTo( dataStream );
        }

        /**
         * Get the vtable offset.
         * 
         * @return the offset
         */
        public int getVTable() {
            return this.vtableOffset;
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public String toString() {
            return "$" + name;
        }

        /**
         * If a recursive group start.
         * @return true, if this type is the first type of a recursive group
         */
        public boolean isStartRecursive() {
            return startRecursive;
        }

        /**
         * If a recursive group end.
         * @return true, if this type the last type of a recursive group
         */
        public boolean isEndRecursive() {
            return endRecursive;
        }
    }

    /**
     * A generated type that represent a lambda expression
     */
    class LambdaType extends StructType {

        private ArrayList<NamedStorageType> paramFields;

        private StructType                  interfaceType;

        private FunctionName                methodName;

        private String                      interfaceMethodName;

        private List<String>                markerInterfaces;

        private LambdaMetaFactoryBootstrap  bootstrap;

        private FunctionName                implMethod;

        private int                         lineNumber;

        /** the bridge functions by signature */
        private final Map<String, FunctionName> bridges = new HashMap<>();

        /**
         * Create a lambda type
         * 
         * @param name
         *            the Lambda Java class name
         * @param method
         *            the name BootstrapMethod from the parsed class file
         * @param params
         *            the parameters of the constructor and type fields
         * @param interfaceType
         *            the implemented interface type
         * @param syntheticLambdaFunctionName
         *            the real method in the parent class that implements the lambda expression
         * @param interfaceMethodName
         *            the name of the implemented method in the interface
         * @param manager
         *            the manager which hold all StructTypes
         * @param lineNumber
         *            the line number in the Java source code
         */
        LambdaType( @Nonnull String name, @Nonnull LambdaMetaFactoryBootstrap method, ArrayList<AnyType> params, StructType interfaceType, FunctionName syntheticLambdaFunctionName, String interfaceMethodName, @Nonnull TypeManager manager, int lineNumber ) {
            super( name, StructTypeKind.lambda, manager, manager.valueOf( "java/lang/Object" ) );
            this.paramFields = new ArrayList<>( params.size() );
            for( int i = 0; i < params.size(); i++ ) {
                paramFields.add( new NamedStorageType( params.get( i ), "", "arg$" + (i + 1) ) );
            }
            this.interfaceType = interfaceType;
            this.interfaceMethodName = interfaceMethodName;
            this.markerInterfaces = method.getMarkerInterfaces();
            this.bootstrap = method;
            this.implMethod = syntheticLambdaFunctionName;
            this.lineNumber = lineNumber;

            methodName = createLambdaMethod( method.getSamMethodType() );
        }

        /**
         * Create a function of the lambda class for the functional method with the given signature.
         *
         * @param signature
         *            the signature of the functional method or of a bridge
         * @return the function
         */
        @Nonnull
        private FunctionName createLambdaMethod( String signature ) {
            TypeManager manager = TypeManager.this;
            return new SyntheticFunctionName( getName(), interfaceMethodName, signature ) {
                @Override
                protected boolean hasWasmCode() {
                    return true;
                }

                @Override
                protected boolean istStatic() {
                    return false;
                }

                @Override
                protected WasmCodeBuilder getCodeBuilder( WatParser watParser ) {
                    ArrayList<AnyType> sig = new ArrayList<>();
                    sig.add( LambdaType.this );
                    for( Iterator<AnyType> it = getSignature( manager ); it.hasNext(); ) {
                        sig.add( it.next() );
                    }
                    watParser.reset( null, null, sig.iterator() );
                    buildLambdaCode( watParser, bootstrap, implMethod, signature, lineNumber );
                    return watParser;
                }
            };
        }

        /**
         * Get the bridge function for a redeclaration of the functional method with another signature, for example
         * from a super interface with a more general type. With GC the function in an itable slot must have the exact
         * function type of the interface method, else call_indirect traps. Like the LambdaMetafactory (FLAG_BRIDGES)
         * the bridge adapts the values and calls the implementation method.
         *
         * @param signature
         *            the signature of the interface method
         * @return the function
         */
        @Nonnull
        FunctionName getBridgeMethod( String signature ) {
            if( signature.equals( methodName.signature ) ) {
                return methodName;
            }
            return bridges.computeIfAbsent( signature, this::createLambdaMethod );
        }

        /**
         * Create the code of the lambda function like the LambdaMetafactory. The captured values from the fields and
         * the parameters of the interface method are adapted (cast, unboxing, widening) to the parameters of the
         * implementation method. The implementation method is called according to the reference kind of the method
         * handle (static, special, virtual, interface or constructor). The return value is adapted (boxing) or dropped.
         *
         * @param codebuilder
         *            the target for the instructions
         * @param method
         *            the bootstrap method
         * @param implMethod
         *            the implementation method
         * @param samType
         *            the signature of the created function, the functional method or a bridge
         * @param lineNumber
         *            the line number in the Java source code
         */
        private void buildLambdaCode( WasmCodeBuilder codebuilder, LambdaMetaFactoryBootstrap method, FunctionName implMethod, String samType, int lineNumber ) {
            TypeManager types = TypeManager.this;
            int kind = method.getImplMethodKind();
            String instantiatedType = method.getInstantiatedMethodType();
            if( instantiatedType == null ) {
                instantiatedType = samType;
            }
            if( kind == 0 ) {
                // should not occur, the reference kind of the method handle is unknown
                kind = isStaticMethod( implMethod, lineNumber ) ? LambdaMetaFactoryBootstrap.REF_invokeStatic : LambdaMetaFactoryBootstrap.REF_invokeSpecial;
            }

            // the parameters of the implementation method, an instance method has the receiver as first parameter
            ArrayList<AnyType> implParams = new ArrayList<>();
            ArrayList<String> implDescriptors = new ArrayList<>();
            boolean hasReceiver = kind != LambdaMetaFactoryBootstrap.REF_invokeStatic && kind != LambdaMetaFactoryBootstrap.REF_newInvokeSpecial;
            if( hasReceiver ) {
                implParams.add( types.valueOf( implMethod.className ) );
                implDescriptors.add( 'L' + implMethod.className + ';' );
            }
            String implReturnDescriptor = parseDescriptors( implMethod.signature, implDescriptors );
            for( int i = implParams.size(); i < implDescriptors.size(); i++ ) {
                implParams.add( descriptorType( implDescriptors.get( i ) ) );
            }

            ArrayList<String> samDescriptors = new ArrayList<>();
            String samReturnDescriptor = parseDescriptors( samType, samDescriptors );
            ArrayList<String> instDescriptors = new ArrayList<>();
            String instReturnDescriptor = parseDescriptors( instantiatedType, instDescriptors );

            int captured = paramFields.size();
            if( captured + samDescriptors.size() != implParams.size() ) {
                throw new WasmException( "Lambda parameter count does not match: " + implMethod.signatureName + " for " + samType, lineNumber );
            }

            if( kind == LambdaMetaFactoryBootstrap.REF_newInvokeSpecial ) {
                // new + dup like the Java byte code
                codebuilder.addStructInstruction( StructOperator.NEW_DEFAULT, implMethod.className, null, 0, lineNumber );
                codebuilder.addDupInstruction( false, 0, lineNumber );
            }

            // first add the values from the Lambda constructor which is saved in the synthetic class
            for( int i = 0; i < captured; i++ ) {
                NamedStorageType field = paramFields.get( i );
                codebuilder.addLoadStoreInstruction( LambdaType.this, true, 0, 0, lineNumber );
                codebuilder.addStructInstruction( StructOperator.GET, getName(), field, 0, lineNumber );
                if( i > 0 || !hasReceiver ) {
                    adaptValue( codebuilder, field.getType(), null, implParams.get( i ), implDescriptors.get( i ), lineNumber );
                }
            }

            // forward the parameter from the current call without the THIS parameter of the lambda function
            for( int i = 0; i < samDescriptors.size(); i++ ) {
                AnyType samParam = descriptorType( samDescriptors.get( i ) );
                // without Java code every parameter use one slot, also long and double
                codebuilder.addLoadStoreInstruction( samParam, true, i + 1, 0, lineNumber );
                int implIdx = captured + i;
                // also the receiver must be checked, for example String::length as Function<Object,Integer>
                String fromDescriptor = i < instDescriptors.size() ? instDescriptors.get( i ) : samDescriptors.get( i );
                adaptValue( codebuilder, samParam, fromDescriptor, implParams.get( implIdx ), implDescriptors.get( implIdx ), lineNumber );
            }

            // call the implementation method
            AnyType implReturn;
            switch( kind ) {
                case LambdaMetaFactoryBootstrap.REF_invokeStatic:
                    codebuilder.addCallInstruction( implMethod, false, 0, lineNumber );
                    implReturn = descriptorType( implReturnDescriptor );
                    break;
                case LambdaMetaFactoryBootstrap.REF_newInvokeSpecial:
                    codebuilder.addCallInstruction( implMethod, true, 0, lineNumber );
                    implReturn = types.valueOf( implMethod.className );
                    implReturnDescriptor = 'L' + implMethod.className + ';';
                    break;
                case LambdaMetaFactoryBootstrap.REF_invokeInterface:
                    codebuilder.addCallInterfaceInstruction( implMethod, 0, lineNumber );
                    implReturn = descriptorType( implReturnDescriptor );
                    break;
                case LambdaMetaFactoryBootstrap.REF_invokeVirtual:
                    if( !isPrivateMethod( implMethod ) ) {
                        codebuilder.addCallVirtualInstruction( implMethod, 0, lineNumber );
                        implReturn = descriptorType( implReturnDescriptor );
                        break;
                    }
                    // private methods are not in the vtable, newer compilers use REF_invokeVirtual for private methods of the nest
                    //$FALL-THROUGH$
                default: // REF_invokeSpecial
                    codebuilder.addCallInstruction( implMethod, true, 0, lineNumber );
                    implReturn = descriptorType( implReturnDescriptor );
            }

            // adapt the return value
            AnyType samReturn = descriptorType( samReturnDescriptor );
            if( implReturn != null ) {
                if( samReturn == null ) {
                    // for example List::add as BiConsumer
                    codebuilder.addBlockInstruction( WasmBlockOperator.DROP, null, 0, lineNumber );
                } else {
                    adaptValue( codebuilder, implReturn, implReturnDescriptor, samReturn, instReturnDescriptor, lineNumber );
                }
            }
        }

        /**
         * Adapt a value on the stack to the required type like the LambdaMetafactory.
         *
         * @param codebuilder
         *            the target for the instructions
         * @param from
         *            the type of the value on the stack
         * @param fromDescriptor
         *            the Java descriptor of the value or null if unknown
         * @param to
         *            the required type
         * @param toDescriptor
         *            the Java descriptor of the required type
         * @param lineNumber
         *            the line number in the Java source code
         */
        private void adaptValue( WasmCodeBuilder codebuilder, AnyType from, @Nullable String fromDescriptor, AnyType to, String toDescriptor, int lineNumber ) {
            boolean fromRef = from.isRefType();
            boolean toRef = to.isRefType();
            if( fromRef && toRef ) {
                if( to instanceof StructType && from != to && !from.isSubTypeOf( to ) ) {
                    StructType toType = (StructType)to;
                    switch( toType.getKind() ) {
                        case normal:
                        case array:
                        case Interface:
                            // a Java cast with ClassCastException like the LambdaMetafactory
                            codebuilder.addStructInstruction( StructOperator.CAST, toType.getName(), null, 0, lineNumber );
                            break;
                        default:
                            // JavaScript values have no vtable
                    }
                }
            } else if( fromRef ) {
                // unboxing, use the wrapper of the instantiated type if possible, for example Integer to long
                char primitive = toDescriptor.charAt( 0 );
                String wrapper = fromDescriptor == null ? null : fromDescriptor.substring( 1, fromDescriptor.length() - 1 );
                char unboxed = unboxedType( wrapper );
                if( unboxed == 0 ) {
                    unboxed = primitive;
                    wrapper = wrapperClass( primitive );
                }
                String methodName = primitiveName( unboxed ) + "Value";
                codebuilder.addCallInstruction( new FunctionName( wrapper, methodName, "()" + unboxed ), true, 0, lineNumber );
                widen( codebuilder, descriptorType( String.valueOf( unboxed ) ), to, lineNumber );
            } else if( toRef ) {
                // boxing
                char primitive = fromDescriptor != null ? fromDescriptor.charAt( 0 ) : descriptorChar( from );
                String wrapper = wrapperClass( primitive );
                codebuilder.addCallInstruction( new FunctionName( wrapper, "valueOf", "(" + primitive + ")L" + wrapper + ';' ), false, 0, lineNumber );
            } else {
                widen( codebuilder, from, to, lineNumber );
            }
        }

        /**
         * Add a widening primitive conversion if needed.
         *
         * @param codebuilder
         *            the target for the instructions
         * @param from
         *            the type on the stack
         * @param to
         *            the required type
         * @param lineNumber
         *            the line number in the Java source code
         */
        private void widen( WasmCodeBuilder codebuilder, AnyType from, AnyType to, int lineNumber ) {
            ValueTypeConvertion conversion = null;
            if( from == ValueType.i32 ) {
                conversion = to == ValueType.i64 ? ValueTypeConvertion.i2l : to == ValueType.f32 ? ValueTypeConvertion.i2f : to == ValueType.f64 ? ValueTypeConvertion.i2d : null;
            } else if( from == ValueType.i64 ) {
                conversion = to == ValueType.f32 ? ValueTypeConvertion.l2f : to == ValueType.f64 ? ValueTypeConvertion.l2d : null;
            } else if( from == ValueType.f32 ) {
                conversion = to == ValueType.f64 ? ValueTypeConvertion.f2d : null;
            }
            if( conversion != null ) {
                codebuilder.addConvertInstruction( conversion, 0, lineNumber );
            }
        }

        /**
         * Split a method signature into the descriptors of the parameters.
         *
         * @param signature
         *            the method signature like "(ILjava/lang/String;)V"
         * @param params
         *            target for the parameter descriptors
         * @return the descriptor of the return type
         */
        private String parseDescriptors( String signature, ArrayList<String> params ) {
            int idx = 1; // skip '('
            while( signature.charAt( idx ) != ')' ) {
                int start = idx;
                while( signature.charAt( idx ) == '[' ) {
                    idx++;
                }
                if( signature.charAt( idx ) == 'L' ) {
                    idx = signature.indexOf( ';', idx );
                }
                idx++;
                params.add( signature.substring( start, idx ) );
            }
            return signature.substring( idx + 1 );
        }

        /**
         * Get the type of a Java descriptor.
         *
         * @param descriptor
         *            the descriptor like "I" or "Ljava/lang/String;"
         * @return the type or null for void
         */
        @Nullable
        private AnyType descriptorType( String descriptor ) {
            if( "V".equals( descriptor ) ) {
                return null;
            }
            return new ValueTypeParser( descriptor, TypeManager.this ).next();
        }

        /**
         * Get the primitive descriptor of a WebAssembly type
         *
         * @param type
         *            the type
         * @return the descriptor character
         */
        private char descriptorChar( AnyType type ) {
            if( type == ValueType.i64 ) {
                return 'J';
            }
            if( type == ValueType.f32 ) {
                return 'F';
            }
            if( type == ValueType.f64 ) {
                return 'D';
            }
            return 'I';
        }

        /**
         * Get the wrapper class of a primitive type.
         *
         * @param primitive
         *            the primitive descriptor
         * @return the class name
         */
        private String wrapperClass( char primitive ) {
            switch( primitive ) {
                case 'Z':
                    return "java/lang/Boolean";
                case 'B':
                    return "java/lang/Byte";
                case 'C':
                    return "java/lang/Character";
                case 'S':
                    return "java/lang/Short";
                case 'J':
                    return "java/lang/Long";
                case 'F':
                    return "java/lang/Float";
                case 'D':
                    return "java/lang/Double";
                default:
                    return "java/lang/Integer";
            }
        }

        /**
         * Get the primitive type of a wrapper class.
         *
         * @param wrapper
         *            the class name or null
         * @return the primitive descriptor or 0 if it is not a wrapper class
         */
        private char unboxedType( @Nullable String wrapper ) {
            if( wrapper == null ) {
                return 0;
            }
            switch( wrapper ) {
                case "java/lang/Boolean":
                    return 'Z';
                case "java/lang/Byte":
                    return 'B';
                case "java/lang/Character":
                    return 'C';
                case "java/lang/Short":
                    return 'S';
                case "java/lang/Integer":
                    return 'I';
                case "java/lang/Long":
                    return 'J';
                case "java/lang/Float":
                    return 'F';
                case "java/lang/Double":
                    return 'D';
                default:
                    return 0;
            }
        }

        /**
         * Get the Java name of a primitive type.
         *
         * @param primitive
         *            the primitive descriptor
         * @return the name like "int"
         */
        private String primitiveName( char primitive ) {
            switch( primitive ) {
                case 'Z':
                    return "boolean";
                case 'B':
                    return "byte";
                case 'C':
                    return "char";
                case 'S':
                    return "short";
                case 'J':
                    return "long";
                case 'F':
                    return "float";
                case 'D':
                    return "double";
                default:
                    return "int";
            }
        }

        /**
         * If the method is static.
         *
         * @param name
         *            the method
         * @param lineNumber
         *            the line number in the Java source code
         * @return true, if static
         */
        private boolean isStaticMethod( FunctionName name, int lineNumber ) {
            try {
                ClassFile classFile = classFileLoader.get( name.className );
                MethodInfo methodInfo = classFile.getMethod( name.methodName, name.signature );
                return methodInfo.isStatic();
            } catch( Exception ex ) {
                throw WasmException.create( ex, null, name.className, name.methodName, lineNumber );
            }
        }

        /**
         * If the method is private. Private methods are not in the vtable and must be called directly.
         *
         * @param name
         *            the method
         * @return true, if private
         */
        private boolean isPrivateMethod( FunctionName name ) {
            try {
                ClassFile classFile = classFileLoader.get( name.className );
                MethodInfo methodInfo = classFile == null ? null : classFile.getMethod( name.methodName, name.signature );
                return methodInfo != null && methodInfo.isPrivate();
            } catch( Exception ex ) {
                return false;
            }
        }

        /**
         * The parameters of the constructor
         * 
         * @return the parameters
         */
        ArrayList<NamedStorageType> getParamFields() {
            return paramFields;
        }

        /**
         * The implemented interface type
         * 
         * @return the interface type
         */
        StructType getInterfaceType() {
            return interfaceType;
        }

        /**
         * The additional interfaces from LambdaMetafactory.altMetafactory.
         *
         * @return the class names, can be empty
         */
        @Nonnull
        List<String> getMarkerInterfaces() {
            return markerInterfaces;
        }

        /**
         * The real method in the parent class that implements the lambda expression
         * 
         * @return the function name
         */
        @Nonnull
        FunctionName getLambdaMethod() {
            return methodName;
        }

        /**
         * The name of the implemented method in the interface
         * 
         * @return the name
         */
        String getInterfaceMethodName() {
            return interfaceMethodName;
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public boolean isSubTypeOf( AnyType type ) {
            if( type == this || type == ValueType.externref || type == ValueType.anyref || type == ValueType.eqref ) {
                return true;
            }
            return type == interfaceType;
        }
    }

    /**
     * A type that can use for a block
     */
    public static class BlockType implements AnyType {

        @Nonnull
        private final List<AnyType> params;

        @Nonnull
        private final List<AnyType> results;

        private int                 code;

        private String              name;

        public BlockType( List<AnyType> params, List<AnyType> results ) {
            this.params = params;
            this.results = results;
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public int getCode() {
            return code;
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public boolean isRefType() {
            return false;
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public boolean isSubTypeOf( AnyType type ) {
            return type == this;
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public int hashCode() {
            return params.hashCode() + results.hashCode();
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public boolean equals( Object obj ) {
            if( this == obj ) {
                return true;
            }
            if( obj == null ) {
                return false;
            }
            if( getClass() != obj.getClass() ) {
                return false;
            }
            BlockType other = (BlockType)obj;
            return params.equals( other.params ) && results.equals( other.results );
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public String toString() {
            if( name != null ) {
                return name;
            }
            return super.toString();
        }

        public List<AnyType> getParams() {
            return params;
        }

        public List<AnyType> getResults() {
            return results;
        }

        public void setName( String name ) {
            this.name = name;
        }
    }

}
