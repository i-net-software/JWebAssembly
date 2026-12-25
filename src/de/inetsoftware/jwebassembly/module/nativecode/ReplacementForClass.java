/*
   Copyright 2020 - 2026 Volker Berlin (i-net software)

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
package de.inetsoftware.jwebassembly.module.nativecode;

import static de.inetsoftware.jwebassembly.module.TypeManager.BOOLEAN;
import static de.inetsoftware.jwebassembly.module.TypeManager.BYTE;
import static de.inetsoftware.jwebassembly.module.TypeManager.CHAR;
import static de.inetsoftware.jwebassembly.module.TypeManager.DOUBLE;
import static de.inetsoftware.jwebassembly.module.TypeManager.FLOAT;
import static de.inetsoftware.jwebassembly.module.TypeManager.INT;
import static de.inetsoftware.jwebassembly.module.TypeManager.LONG;
import static de.inetsoftware.jwebassembly.module.TypeManager.SHORT;
import static de.inetsoftware.jwebassembly.module.TypeManager.TYPE_DESCRIPTION_ARRAY_TYPE;
import static de.inetsoftware.jwebassembly.module.TypeManager.TYPE_DESCRIPTION_INSTANCEOF_OFFSET;
import static de.inetsoftware.jwebassembly.module.TypeManager.TYPE_DESCRIPTION_TYPE_NAME;
import static de.inetsoftware.jwebassembly.module.TypeManager.VOID;

import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Type;
import java.util.Map;

import de.inetsoftware.jwebassembly.api.annotation.Partial;
import de.inetsoftware.jwebassembly.api.annotation.Replace;
import de.inetsoftware.jwebassembly.api.annotation.WasmTextCode;
import de.inetsoftware.jwebassembly.module.TypeManager;

/**
 * Replacement for java.lang.Class
 *
 * @param <T> the type of the class modeled by this {@code Class}
 * @author Volker Berlin
 */
@Partial( "java/lang/Class" )
class ReplacementForClass<T> {

    /**
     * The pointer in the memory for the class/type description.
     */
    final int vtable;

    final int classIdx;

    private static void registerNatives() {}

    /**
     * Create a instance
     * 
     * @param vtable
     *            the pointer in the memory for the class/type description.
     * @param classIdx
     *            the class index, the ID of the class
     */
    private ReplacementForClass( int vtable, int classIdx ) {
        this.vtable = vtable;
        this.classIdx = classIdx;
    }

    /**
     * Replacement for {@link Object#getClass()}. The documentation of the memory of the type description is done in method:
     * {@link TypeManager.StructType#writeToStream(java.io.ByteArrayOutputStream, java.util.function.ToIntFunction)}
     * 
     * @param obj
     *            the instance
     * @return the class
     */
    @WasmTextCode( "local.get 0 " // THIS
                    + "struct.get java/lang/Object .vtable " // vtable is on index 0
                    + "local.tee 1 " // save the vtable location
                    + "i32.const " + TYPE_DESCRIPTION_INSTANCEOF_OFFSET + " " // vtable is on index 0
                    + "i32.add " //
                    + "call $java/lang/Class.getIntFromMemory(I)I " //
                    + "local.get 1 " // get the vtable location
                    + "i32.add " //
                    + "i32.const 4 " // length of instanceof
                    + "i32.add " //
                    + "call $java/lang/Class.getIntFromMemory(I)I " // first entry in instanceof is ever the id of the Class self
                    + "call $java/lang/Class.classConstant(I)Ljava/lang/Class; " //
                    + "return " //
    )
    @Replace( "java/lang/Object.getClass()Ljava/lang/Class;" )
    private static native ReplacementForClass<?> getClassObject( Object obj );

    /**
     * Throw the exception of a failed Java cast. It is called from the synthetic cast function if exception handling is
     * enabled.
     *
     * @param obj
     *            the object, not null
     * @param classIdx
     *            the id/index of the target class
     * @see TypeManager#createCast(boolean)
     */
    private static void classCastException( Object obj, int classIdx ) {
        throw new ClassCastException( obj.getClass().getName() + " cannot be cast to " + classConstant( classIdx ).getName() );
    }

    /**
     * WASM code
     * <p>
     * Get a constant Class from the table.
     * 
     * @param classIdx
     *            the id/index of the Class.
     * @return the string
     * @see TypeManager#getClassConstantFunction()
     */
    private static ReplacementForClass<?> classConstant( int classIdx ) {
        ReplacementForClass<?> clazz = getClassFromTable( classIdx );
        if( clazz != null ) {
            return clazz;
        }

        /*
            The memory/data section has the follow content:
             ┌──────────────────────────────────┐
             | Type/Class descriptions (vtable) |
             ├──────────────────────────────────┤
             | Type/Class table                 |
             ├──────────────────────────────────┤
             | String table                     |
             └──────────────────────────────────┘
        */
        int vtable = getIntFromMemory( classIdx * 4 + typeTableMemoryOffset() );
        clazz = new ReplacementForClass<>( vtable, classIdx );
        // save the string for future use
        setClassIntoTable( classIdx, clazz );
        return clazz;
    }

    /**
     * WASM code
     * <p>
     * Get a Class instance from the Class table. Should be inlined from the optimizer.
     * 
     * @param classIdx
     *            the id/index of the Class.
     * @return the string or null if not already set.
     */
    @WasmTextCode( "local.get 0 " + //
                    "table.get 2 " + // table 2 is used for classes
                    "return" )
    private static native ReplacementForClass<?> getClassFromTable( int classIdx );

    /**
     * WASM code
     * <p>
     * Set a Class instance in the Class table. Should be inlined from the optimizer.
     * 
     * @param strIdx
     *            the id/index of the string.
     * @param clazz
     *            the Class instance
     */
    @WasmTextCode( "local.get 0 " + //
                    "local.get 1 " + //
                    "table.set 2 " + // table 2 is used for classes
                    "return" )
    private static native void setClassIntoTable( int strIdx, ReplacementForClass<?> clazz );

    /**
     * WASM code
     * <p>
     * Placeholder for a synthetic function. Should be inlined from the optimizer.
     * 
     * @return the memory offset of the string data in the element section
     */
    private static native int typeTableMemoryOffset();

    /**
     * WASM code
     * <p>
     * Placeholder for a synthetic function. Should be inlined from the optimizer.
     * 
     * @return the count of entries in the type table
     */
    private static native int typeCount();

    /**
     * WASM code
     * <p>
     * Get the pointer to the type description of an object. Should be inlined from the optimizer.
     * 
     * @param obj
     *            the instance, not null
     * @return the memory position
     */
    @WasmTextCode( "local.get 0 " + //
                    "struct.get java/lang/Object .vtable " + //
                    "return" )
    private static native int getVTable( Object obj );

    /**
     * If the instanceof list of a type description contains the class.
     * 
     * @param vtable
     *            the pointer to the type description
     * @param classIdx
     *            the id/index of the class to search
     * @return true, if it is a sub type
     */
    private static boolean isSubType( int vtable, int classIdx ) {
        int pos = vtable + getIntFromMemory( vtable + TYPE_DESCRIPTION_INSTANCEOF_OFFSET );
        for( int count = getIntFromMemory( pos ); count > 0; count-- ) {
            pos += 4;
            if( getIntFromMemory( pos ) == classIdx ) {
                return true;
            }
        }
        return false;
    }

    /**
     * Search a class in the type table.
     * 
     * @param className
     *            the fully qualified name of the desired class.
     * @return the class or null if the class is not part of the module
     */
    private static ReplacementForClass<?> findClass( String className ) {
        int typeTable = typeTableMemoryOffset();
        int count = typeCount();
        // the primitive classes can not be found by name
        for( int i = VOID + 1; i < count; i++ ) {
            int vtable = getIntFromMemory( i * 4 + typeTable );
            if( className.equals( StringTable.stringConstant( getIntFromMemory( vtable + TYPE_DESCRIPTION_TYPE_NAME ) ) ) ) {
                return classConstant( i );
            }
        }
        return null;
    }

    /**
     * WASM code
     * <p>
     * Load an i32 from memory. The offset must be aligned. Should be inlined from the optimizer.
     * 
     * @param pos
     *            the memory position
     * @return the value from the memory
     */
    @WasmTextCode( "local.get 0 " + //
                    "i32.load offset=0 align=4 " + //
                    "return" )
    private static native int getIntFromMemory( int pos );

    /**
     * Replacement of the Java method forName(String). Only classes that are part of the module can be found. A class
     * name in a string does not add the class to the module.
     * 
     * @param className
     *            the fully qualified name of the desired class.
     * @return the {@code Class} object for the class with the specified name.
     */
    public static ReplacementForClass<?> forName( String className ) throws ClassNotFoundException {
        ReplacementForClass<?> clazz = findClass( className );
        if( clazz == null ) {
            throw new ClassNotFoundException( className );
        }
        return clazz;
    }

    /**
     * Replacement of the Java method forName(String)
     * 
     * @param name
     *            the fully qualified name of the desired class.
     * @return the {@code Class} object for the class with the specified name.
     */
    public static ReplacementForClass<?> forName(String name, boolean initialize, ClassLoader loader) throws ClassNotFoundException {
        return forName( name );
    }

    /**
     * Replacement of the Java 9 method forName(Module,String)
     * 
     * @param module
     *            the module
     * @param name
     *            the fully qualified name of the desired class.
     * @return the {@code Class} object for the class with the specified name or null if not found.
     */
    @Replace( "java/lang/Class.forName(Ljava/lang/Module;Ljava/lang/String;)Ljava/lang/Class;" )
    public static ReplacementForClass<?> forName( Object module, String name ) {
        return findClass( name );
    }

    /**
     * Replacement of the Java method newInstance()
     * 
     * @return a newly allocated instance of the class represented by this object.
     */
    public T newInstance() throws InstantiationException, IllegalAccessException {
        throw new InstantiationException( getName() ); // TODO
    }

    /**
     * Replacement of the Java method isInstance()
     * 
     * @param obj
     *            the object to check
     * @return true if {@code obj} is an instance of this class
     */
    public boolean isInstance( Object obj ) {
        return obj != null && isSubType( getVTable( obj ), classIdx );
    }

    /**
     * Replacement of the Java method isAssignableFrom()
     * 
     * @param cls
     *            the class to check
     * @return true, if type {@code cls} can be assigned to objects of this class
     */
    public boolean isAssignableFrom( ReplacementForClass<?> cls ) {
        return isSubType( cls.vtable, classIdx );
    }

    /**
     * Replacement of the Java method isInterface()
     *
     * @return  {@code true} if this object represents an interface;
     */
    public boolean isInterface() {
        // only interfaces, primitive types and java.lang.Object have no super class
        return !isPrimitive() && superClassIndex( classIdx ) < 0 && (Object)this != Object.class;
    }

    /**
     * Replacement of the Java method isArray()
     * @return {@code true} if this object represents an array class;
     */
    public boolean isArray() {
        int classIdx = getIntFromMemory( vtable + TYPE_DESCRIPTION_ARRAY_TYPE );
        return classIdx >= 0;
    }

    /**
     * Replacement of the Java method {@link Class#isPrimitive()}
     * 
     * @return true if and only if this class represents a primitive type
     */
    public boolean isPrimitive() {
        // the first 9 classes are primitive classes
        return classIdx <= VOID;
    }

    /**
     * Replacement for {@link Class#getName()}
     * 
     * @return the name
     */
    public String getName() {
        return StringTable.stringConstant( getIntFromMemory( vtable + TYPE_DESCRIPTION_TYPE_NAME ) );
    }

    /**
     * Replacement of the Java method getClassLoader()
     */
    public ClassLoader getClassLoader() {
        return null;
    }

    /**
     * Replacement of the Java method getClassLoader0()
     */
    ClassLoader getClassLoader0() {
        return null;
    }

    /**
     * Replacement of the Java methods getSuperclass()
     *
     * @return the super class or null for Object, interfaces and primitive types
     */
    public ReplacementForClass<?> getSuperclass() {
        int superIdx = superClassIndex( classIdx );
        return superIdx >= 0 ? classConstant( superIdx ) : null;
    }

    /**
     * Get the class index of the super class. The compiler creates the code for this method (SuperClassFunctionName).
     *
     * @param classIdx
     *            the class index
     * @return the class index of the super class or -1
     */
    private static native int superClassIndex( int classIdx );

    /**
     * Replacement of the Java methods getPackage()
     */
    public Package getPackage() {
        return null;
    }

    /**
     * Replacement of the Java method getInterfaces()
     * @return an array of interfaces implemented by this class.
     */
    public Class<?>[] getInterfaces() { //TODO
        return new Class<?>[0];
    }

    /**
     * Replacement of the Java method getGenericInterfaces()
     * @return an array of interfaces implemented by this class
     */
    public Type[] getGenericInterfaces() { // TODO
        return getInterfaces();
    }

    /**
     * Replacement of the native Java method getComponentType()
     */
    public ReplacementForClass<?> getComponentType() {
        int classIdx = getIntFromMemory( vtable + TYPE_DESCRIPTION_ARRAY_TYPE );
        return classIdx >= 0 ? classConstant( classIdx ) : null;
    }

    /**
     * Replacement of the Java method componentType(), exists since Java 12
     */
    public ReplacementForClass<?> componentType() {
        return getComponentType();
    }

    /**
     * Replacement of the Java method descriptorString() in Java 12 and higher. The original use sun.invoke.util.Wrapper
     * which pulls java.lang.constant and the Formatter into the module in Java 25.
     */
    public String descriptorString() {
        if( isPrimitive() ) {
            switch( classIdx ) {
                case BOOLEAN:
                    return "Z";
                case BYTE:
                    return "B";
                case CHAR:
                    return "C";
                case DOUBLE:
                    return "D";
                case FLOAT:
                    return "F";
                case INT:
                    return "I";
                case LONG:
                    return "J";
                case SHORT:
                    return "S";
                default:
                    return "V";
            }
        }
        if( isArray() ) {
            return "[" + getComponentType().descriptorString();
        }
        return "L" + getName().replace( '.', '/' ) + ";";
    }

    /**
     * Replacement of the native Java method isHidden(), exists since Java 15
     */
    public boolean isHidden() {
        return false;
    }

    /**
     * Replacement of the Java method isRecord(), exists since Java 16
     */
    public boolean isRecord() {
        ReplacementForClass<?> superClass = getSuperclass();
        return superClass != null && "java.lang.Record".equals( superClass.getName() );
    }

    /**
     * Replacement of the native Java method getModifiers()
     */
    public int getModifiers() {
        return 0;
    }

    /**
     * Gets the signers of this class.
     */
    public Object[] getSigners() {
        return null;
    }

    /**
     * Get the declaring class
     * @return the declaring class for this class
     */
    private Class<?> getDeclaringClass0() {
        return null;
    }

    /**
     * Replacement of the Java method getSimpleName()
     * 
     * @return the simple name of the underlying class
     */
    public String getSimpleName() {
        if( isArray() )
            return getComponentType().getSimpleName() + "[]";

        String simpleName = getName();
        int index = simpleName.lastIndexOf( '$' ) + 1;
        if( index == 0 ) { // top level class
            return simpleName.substring( simpleName.lastIndexOf( '.' ) + 1 ); // strip the package name
        }

        // Remove leading "\$[0-9]*" from the name
        int length = simpleName.length();
        while( index < length ) {
            char ch = simpleName.charAt( index );
            if( '0' <= ch && ch <= '9' ) {
                index++;
            } else  {
                break;
            }
        }
        // Eventually, this is the empty string iff this is an anonymous class
        return simpleName.substring( index );
    }

    /**
     * Replacement of the Java method getTypeName()
     * 
     * @return an informative string for the name of this type
     */
    public String getTypeName() {
        if (isArray()) {
            try {
                ReplacementForClass<?> cl = this;
                int dimensions = 0;
                while (cl.isArray()) {
                    dimensions++;
                    cl = cl.getComponentType();
                }
                StringBuilder sb = new StringBuilder();
                sb.append(cl.getName());
                for (int i = 0; i < dimensions; i++) {
                    sb.append("[]");
                }
                return sb.toString();
            } catch (Throwable e) { /*FALLTHRU*/ }
        }
        return getName();
    }

    /**
     * Replacement of the Java method getCanonicalName()
     * 
     * @return the canonical name of the underlying class
     */
    public String getCanonicalName() {
        String canonicalName;
        if( isArray() ) {
            canonicalName = getComponentType().getCanonicalName();
            if( canonicalName != null )
                return canonicalName + "[]";
            else
                return null;
        }
        canonicalName = getName();
        int idx = canonicalName.indexOf( '$' );
        if( idx >= 0 ) {
            int length = canonicalName.length();
            do {
                // an anonymous or local class at any nesting level has no canonical name
                idx++;
                if( idx < length ) {
                    char ch = canonicalName.charAt( idx );
                    if( '0' <= ch && ch <= '9' ) {
                        return null;
                    }
                }
                idx = canonicalName.indexOf( '$', idx );
            } while( idx >= 0 );
            return canonicalName.replace( '$', '.' );
        }
        return canonicalName;
    }

    /**
     * Returns an array containing {@code Method} objects reflecting all the
     * public methods of the class or interface represented by this {@code
     * Class} object
     */
    @WasmTextCode( "unreachable" ) // TODO
    public native Method[] getMethods();

    /**
     * Returns an array containing {@code Constructor} objects reflecting
     * all the public constructors of the class represented by this
     * {@code Class} object.
     */
    @WasmTextCode( "unreachable" ) // TODO
    public native Constructor<?>[] getConstructors();

    /**
     * Replacement of the Java method getMethod()
     */
    @WasmTextCode( "unreachable" ) // TODO
    public native Method getMethod(String name, Class<?>... parameterTypes);

    /**
     * Returns a {@code Constructor} object that reflects the specified
     * public constructor of the class represented by this {@code Class}
     * object.
     */
    @WasmTextCode( "unreachable" ) // TODO
    public native Constructor<T> getConstructor(Class<?>... parameterTypes);

    /**
     * Returns an array of {@code Field} objects reflecting all the fields
     */
    @WasmTextCode( "unreachable" ) // TODO
    public native Field[] getDeclaredFields();

    /**
     * Returns an array containing {@code Method} objects reflecting all the
     * declared methods of the class or interface represented by this {@code
     * Class} object
     */
    @WasmTextCode( "unreachable" ) // TODO
    public native Method[] getDeclaredMethods();

    /**
     * Returns an array of {@code Constructor} objects reflecting all the
     * constructors declared by the class represented by this
     */
    @WasmTextCode( "unreachable" ) // TODO
    public native Constructor<?>[] getDeclaredConstructors();

    /**
     * Replacement of the Java method getDeclaredField()
     */
    @WasmTextCode( "unreachable" ) // TODO
    public native Field getDeclaredField(String name);

    /**
     * Replacement of the Java method getDeclaredMethod()
     */
    @WasmTextCode( "unreachable" ) // TODO
    public native Method getDeclaredMethod(String name, Class<?>... parameterTypes);

    /**
     * Replacement of the Java method getDeclaredConstructor()
     */
    @WasmTextCode( "unreachable" ) // TODO
    public native Constructor<T> getDeclaredConstructor(Class<?>... parameterTypes);

    /**
     * Replacement of the Java method getResourceAsStream()
     */
    public InputStream getResourceAsStream(String name) {
        return null; //TODO
    }

    /**
     * Returns the {@code ProtectionDomain} of this class.
     */
    public java.security.ProtectionDomain getProtectionDomain() {
        return new java.security.ProtectionDomain(null, null);
    }

    /**
     * Replacement of the native Java method {@link Class#getPrimitiveClass}
     * 
     * @param name
     *            the class name
     * @return the class
     * @see TypeManager#PRIMITIVE_CLASSES
     */
    static ReplacementForClass<?> getPrimitiveClass( String name ) {
        switch( name ) {
            case "boolean":
                return classConstant( BOOLEAN );
            case "byte":
                return classConstant( BYTE );
            case "char":
                return classConstant( CHAR );
            case "double":
                return classConstant( DOUBLE );
            case "float":
                return classConstant( FLOAT );
            case "int":
                return classConstant( INT );
            case "long":
                return classConstant( LONG );
            case "short":
                return classConstant( SHORT );
            case "void":
                return classConstant( VOID );
        }
        return null;
    }

    /**
     * Replacement of the native Java method {@link Class#desiredAssertionStatus()}
     * 
     * @return the desired assertion status of the specified class.
     */
    public boolean desiredAssertionStatus() {
        return false;
    }

    /**
     * Replacement of the Java method enumConstantDirectory()
     *
     * Returns a map from simple name to enum constant.  This package-private
     * method is used internally by Enum to implement
     */
    @WasmTextCode( "unreachable" ) // TODO
    native Map<String, T> enumConstantDirectory();

    /**
     * Replacement of the Java method {@link Class#getEnumConstants()}
     *
     * @return the enum constants or null if this class is not an enum
     */
    public T[] getEnumConstants() {
        T[] values = getEnumConstantsShared();
        return (values != null) ? values.clone() : null;
    }

    /**
     * Replacement of the Java method getEnumConstantsShared(). The result is shared and should not modify.
     *
     * @return the enum constants or null if this class is not an enum
     */
    @SuppressWarnings( "unchecked" )
    T[] getEnumConstantsShared() {
        return (T[])enumConstants( classIdx );
    }

    /**
     * Get the value of the synthetic static field $VALUES of the enum class. The compiler creates the code for this
     * method (EnumConstantsFunctionName).
     *
     * @param classIdx
     *            the class index of the enum class
     * @return the shared array or null if not an enum
     */
    private static native Object enumConstants( int classIdx );

    /**
     * Replacement of the Java method cast(Object)
     *
     * @param obj the object to be cast
     * @return the object after casting, or null if obj is null
     */
    @SuppressWarnings("unchecked")
    public T cast(Object obj) {
        if (obj != null && !isInstance(obj))
            throw new ClassCastException("Cannot cast " + obj.getClass().getName() + " to " + getName());
        return (T) obj;
    }

    /**
     * Replacement of the Java method asSubclass(Class)
     *
     * @param clazz
     *            the class of the type to cast this class object to
     * @return this
     */
    @SuppressWarnings( "unchecked" )
    public <U> ReplacementForClass<? extends U> asSubclass( ReplacementForClass<U> clazz ) {
        if( clazz.isAssignableFrom( this ) )
            return (ReplacementForClass<? extends U>)this;
        else
            throw new ClassCastException( this.toString() );
    }
}
