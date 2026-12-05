/*
   Copyright 2026 Volker Berlin (i-net software)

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

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import de.inetsoftware.classparser.ClassFile;
import de.inetsoftware.classparser.ConstantClass;
import de.inetsoftware.classparser.FieldInfo;
import de.inetsoftware.jwebassembly.WasmException;
import de.inetsoftware.jwebassembly.module.TypeManager.StructType;
import de.inetsoftware.jwebassembly.module.TypeManager.StructTypeKind;
import de.inetsoftware.jwebassembly.wasm.AnyType;
import de.inetsoftware.jwebassembly.wasm.NumericOperator;
import de.inetsoftware.jwebassembly.wasm.StructOperator;
import de.inetsoftware.jwebassembly.wasm.ValueType;
import de.inetsoftware.jwebassembly.wasm.ValueTypeParser;
import de.inetsoftware.jwebassembly.wasm.WasmBlockOperator;
import de.inetsoftware.jwebassembly.watparser.WatParser;

/**
 * Implementation of the placeholder Class.enumConstants(int classIdx) which is used from the replacement of
 * Class.getEnumConstantsShared(). It returns the array of the synthetic static field $VALUES of the enum class with the
 * given class index. The static field is read with a call of the static constructor of the enum before, like any other
 * access to a static field. The code is created after the scan phase if all types are known.
 * <p>
 * If the class is not an enum or the enum is not used in the module then null is returned.
 *
 * @author Volker Berlin
 */
class EnumConstantsFunctionName extends SyntheticFunctionName {

    static final String           SIGNATURE_NAME = "java/lang/Class.enumConstants(I)Ljava/lang/Object;";

    @Nonnull
    private final TypeManager     types;

    @Nonnull
    private final ClassFileLoader classFileLoader;

    @Nonnull
    private final FunctionManager functions;

    /**
     * Create a new instance.
     *
     * @param types
     *            the type manager
     * @param classFileLoader
     *            the class file loader
     * @param functions
     *            the function manager
     */
    EnumConstantsFunctionName( @Nonnull TypeManager types, @Nonnull ClassFileLoader classFileLoader, @Nonnull FunctionManager functions ) {
        super( "java/lang/Class", "enumConstants", "(I)Ljava/lang/Object;" );
        this.types = types;
        this.classFileLoader = classFileLoader;
        this.functions = functions;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected boolean hasWasmCode() {
        return true;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected WasmCodeBuilder getCodeBuilder( WatParser watParser ) {
        WasmCodeBuilder codeBuilder = watParser;
        StructType objectType = types.valueOf( "java/lang/Object" );
        List<AnyType> sig = new ArrayList<>();
        sig.add( ValueType.i32 ); // the class index
        sig.add( null );
        sig.add( objectType ); // return value
        watParser.reset( null, null, sig.iterator() );

        if( !types.isFinish() ) {
            // scan phase, the types are not complete.
            codeBuilder.addBlockInstruction( WasmBlockOperator.UNREACHABLE, null, 0, -1 );
            return codeBuilder;
        }

        int pos = 0;
        try {
            for( StructType type : types.getStructTypes() ) {
                if( type.getKind() != StructTypeKind.normal ) {
                    continue;
                }
                String className = type.getName();
                FunctionName clinit = new FunctionName( className, WasmCodeBuilder.CLASS_INIT, "()V" );
                if( !functions.isUsed( clinit ) ) {
                    continue; // the enum constants are never created
                }
                FieldInfo values = getValuesField( classFileLoader.get( className ) );
                if( values == null ) {
                    continue;
                }
                pos += 10;

                // if( classIdx == type.classIndex ) return $VALUES;
                codeBuilder.addLoadStoreInstruction( ValueType.i32, true, 0, pos, -1 );
                codeBuilder.addConstInstruction( type.getClassIndex(), ValueType.i32, pos, -1 );
                codeBuilder.addNumericInstruction( NumericOperator.eq, ValueType.i32, pos, -1 );
                codeBuilder.addBlockInstruction( WasmBlockOperator.IF, ValueType.empty, pos, -1 );
                FunctionName fieldName = new FunctionName( className, values.getName(), values.getType() );
                AnyType fieldType = new ValueTypeParser( values.getType(), types ).next();
                codeBuilder.addGlobalInstruction( true, fieldName, fieldType, clinit, pos, -1 );
                codeBuilder.addBlockInstruction( WasmBlockOperator.RETURN, null, pos, -1 );
                codeBuilder.addBlockInstruction( WasmBlockOperator.END, null, pos, -1 );
            }
        } catch( IOException ex ) {
            throw WasmException.create( ex, -1 );
        }
        // not an enum
        codeBuilder.addStructInstruction( StructOperator.NULL, "java/lang/Object", null, pos + 10, -1 );
        return codeBuilder;
    }

    /**
     * Get the synthetic static field with the enum constants if the class is an enum.
     *
     * @param classFile
     *            the class
     * @return the field or null
     */
    @Nullable
    private static FieldInfo getValuesField( @Nullable ClassFile classFile ) {
        if( classFile == null || !classFile.isEnum() ) {
            return null;
        }
        // the classes of enum constants with a body have also the enum flag
        ConstantClass superClass = classFile.getSuperClass();
        if( superClass == null || !"java/lang/Enum".equals( superClass.getName() ) ) {
            return null;
        }
        String arrayType = "[L" + classFile.getThisClass().getName() + ';';
        FieldInfo found = null;
        for( FieldInfo field : classFile.getFields() ) {
            if( field.isStatic() && arrayType.equals( field.getType() ) ) {
                if( (field.getAccessFlags() & 0x1000) != 0 ) {
                    return field; // synthetic $VALUES (javac) or ENUM$VALUES (Eclipse)
                }
                found = field;
            }
        }
        return found;
    }
}
