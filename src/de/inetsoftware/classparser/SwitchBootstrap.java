/*
 * Copyright 2026 Volker Berlin (i-net software)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package de.inetsoftware.classparser;

import java.io.DataInputStream;
import java.io.IOException;

/**
 * Bootstrap for {@code java.lang.runtime.SwitchBootstraps}. It is used for a switch with patterns in Java 21.
 *
 * @author Volker Berlin
 */
public class SwitchBootstrap extends BootstrapMethod {

    private final String   methodName;

    private final Object[] labels;

    private String         className;

    private String         uniqueName;

    /**
     * Create an instance.
     */
    SwitchBootstrap( DataInputStream input, ConstantPool constantPool, ConstantMethodRef factoryMethod ) throws IOException {
        super( factoryMethod );
        methodName = factoryMethod.getName();
        labels = new Object[input.readUnsignedShort()];
        for( int i = 0; i < labels.length; i++ ) {
            labels[i] = constantPool.get( input.readUnsignedShort() );
        }
    }

    /**
     * Replace the labels that are dynamic constants with a reference to the enum constant or with the descriptor of the
     * primitive type. This is possible if all bootstrap methods of the class are loaded.
     *
     * @param bootstrapMethods
     *            all bootstrap methods of the class
     * @param idx
     *            the index of this method
     * @param className
     *            the name of the class with the switch
     * @throws IOException
     *             if the dynamic constant is not an enum constant or a primitive class
     */
    void resolveLabels( BootstrapMethod[] bootstrapMethods, int idx, String className ) throws IOException {
        this.className = className;
        uniqueName = methodName + '.' + idx;
        for( int i = 0; i < labels.length; i++ ) {
            if( labels[i] instanceof ConstantInvokeDynamic ) {
                ConstantInvokeDynamic constant = (ConstantInvokeDynamic)labels[i];
                if( bootstrapMethods[constant.getBootstrapMethodIndex()] instanceof PrimitiveClassBootstrap ) {
                    labels[i] = constant.getName().charAt( 0 );
                    continue;
                }
                // EnumDesc.of( ClassDesc.of( "com.foo.Bar" ), "NAME" )
                Object[] enumDesc = getArguments( labels[i], bootstrapMethods, "java/lang/Enum$EnumDesc", 3 );
                Object[] classDesc = getArguments( enumDesc[1], bootstrapMethods, "java/lang/constant/ClassDesc", 2 );
                labels[i] = createEnumConstant( ((String)classDesc[1]).replace( '.', '/' ), (String)enumDesc[2] );
            }
        }
    }

    /**
     * Get the arguments of a dynamic constant that calls a factory method "of".
     *
     * @param constant
     *            the dynamic constant
     * @param bootstrapMethods
     *            all bootstrap methods of the class
     * @param className
     *            the expected class of the factory method
     * @param count
     *            the expected count of arguments
     * @return the arguments, the first is the factory method
     * @throws IOException
     *             if it is any other constant
     */
    private static Object[] getArguments( Object constant, BootstrapMethod[] bootstrapMethods, String className, int count ) throws IOException {
        if( constant instanceof ConstantInvokeDynamic ) {
            BootstrapMethod method = bootstrapMethods[((ConstantInvokeDynamic)constant).getBootstrapMethodIndex()];
            if( method instanceof ConstantInvokeBootstrap ) {
                Object[] arguments = ((ConstantInvokeBootstrap)method).getArguments();
                if( arguments.length == count && arguments[0] instanceof ConstantRef ) {
                    ConstantRef factory = (ConstantRef)arguments[0];
                    if( className.equals( factory.getClassName() ) && "of".equals( factory.getName() ) ) {
                        return arguments;
                    }
                }
            }
        }
        throw new IOException( "Unsupported dynamic constant as label of a switch, expected: " + className );
    }

    /**
     * Create the reference to the static field of an enum constant.
     *
     * @param enumClassName
     *            the class name like "com/foo/Bar"
     * @param constantName
     *            the name of the constant
     * @return the reference
     */
    private static ConstantFieldRef createEnumConstant( String enumClassName, String constantName ) {
        return new ConstantFieldRef( new ConstantClass( enumClassName ), new ConstantNameAndType( constantName, 'L' + enumClassName + ';' ) );
    }

    /**
     * Get the name of the class with the switch.
     *
     * @return the name like "com/foo/Bar"
     */
    public String getClassName() {
        return className;
    }

    /**
     * Get a name that is unique in the class.
     *
     * @return the name
     */
    public String getUniqueName() {
        return uniqueName;
    }

    /**
     * Get the labels of the switch. The possible types are:
     * <ul>
     * <li>ConstantClass - the value must be an instance of the class
     * <li>String - the value must be equal
     * <li>Integer - the value must be a Character or a Number with the same integer value
     * <li>ConstantFieldRef - the value must be the enum constant
     * <li>Character - the descriptor of a primitive type, the value must have this type
     * </ul>
     *
     * @param selectorType
     *            the Java descriptor of the switch value
     * @return the labels in the order of the declaration
     */
    public Object[] getLabels( String selectorType ) {
        if( !"enumSwitch".equals( methodName ) ) {
            return labels;
        }
        // the strings are the names of the constants of the enum
        String enumClassName = selectorType.substring( 1, selectorType.length() - 1 );
        Object[] result = labels.clone();
        for( int i = 0; i < result.length; i++ ) {
            if( result[i] instanceof String ) {
                result[i] = createEnumConstant( enumClassName, (String)result[i] );
            }
        }
        return result;
    }
}
