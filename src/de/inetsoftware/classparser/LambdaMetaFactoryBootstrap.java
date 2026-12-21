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
package de.inetsoftware.classparser;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Bootstrap for {@code java.lang.invoke.LambdaMetafactory}.
 * 
 * @author Volker Berlin
 */
public class LambdaMetaFactoryBootstrap extends BootstrapMethod {

    /**
     * Signature and return type of method to be implemented by the function object.
     */
    private final String      samMethodType;

    /**
     * A direct method handle describing the implementation method which should be called
     */
    private final ConstantRef implMethod;

    /**
     * The reference kind of the method handle of the implementation method.
     */
    private final int         implMethodKind;

    /**
     * The signature and return type that should be enforced dynamically at invocation time. This may be the same as
     * {@code samMethodType}, or may be a specialization of it.
     */
    private final String      instantiatedMethodType;

    /**
     * Additional interfaces of the lambda object from altMetafactory.
     */
    private final List<String> markerInterfaces;

    /** altMetafactory flag: the lambda object is serializable */
    private static final int  FLAG_SERIALIZABLE = 1;

    /** altMetafactory flag: additional marker interfaces follow */
    private static final int  FLAG_MARKERS      = 2;

    /**
     * Create an instance.
     */
    LambdaMetaFactoryBootstrap( DataInputStream input, ConstantPool constantPool, ConstantMethodRef factoryMethod ) throws IOException {
        super( factoryMethod );
        int argCount = input.readUnsignedShort();

        samMethodType = (String)constantPool.get( input.readUnsignedShort() );
        int implMethodIdx = input.readUnsignedShort();
        implMethod = (ConstantRef)constantPool.get( implMethodIdx );
        implMethodKind = constantPool.getReferenceKind( implMethodIdx );
        instantiatedMethodType = (String)constantPool.get( input.readUnsignedShort() );

        // the extra parameters of LambdaMetafactory.altMetafactory: flags, marker interfaces and bridges
        // occur for example if the Lambda type has 2 types compound with "&" like in java.time.chrono.AbstractChronology
        Object[] extra = new Object[argCount - 3];
        for( int i = 0; i < extra.length; i++ ) {
            extra[i] = constantPool.get( input.readUnsignedShort() );
        }
        List<String> markers = new ArrayList<>();
        int idx = 0;
        int flags = idx < extra.length && extra[idx] instanceof Integer ? (Integer)extra[idx++] : 0;
        if( (flags & FLAG_SERIALIZABLE) != 0 ) {
            markers.add( "java/io/Serializable" );
        }
        if( (flags & FLAG_MARKERS) != 0 && idx < extra.length ) {
            int count = (Integer)extra[idx++];
            for( int i = 0; i < count; i++ ) {
                markers.add( ((ConstantClass)extra[idx++]).getName() );
            }
        }
        markerInterfaces = markers;
        // the bridges (FLAG_BRIDGES) are not needed, every signature of the functional method calls the lambda method
    }

    /**
     * The additional interfaces of the lambda object from LambdaMetafactory.altMetafactory, for example of an
     * intersection type like {@code (Runnable & Serializable)}.
     *
     * @return the class names of the interfaces, can be empty
     */
    public List<String> getMarkerInterfaces() {
        return markerInterfaces;
    }

    /**
     * Signature and return type of method to be implemented by the function object.
     * 
     * @see java.lang.invoke.LambdaMetafactory#metafactory parameter samMethodType
     * @return the signature
     */
    public String getSamMethodType() {
        return samMethodType;
    }

    /**
     * The real method in the parent class that implements the lambda expression
     * 
     * @return the method (ConstantMethodRef or ConstantInterfaceRef)
     */
    public ConstantRef getImplMethod() {
        return implMethod;
    }

    /**
     * The reference kind of the method handle of the implementation method.
     *
     * @return one of the REF_* constants
     */
    public int getImplMethodKind() {
        return implMethodKind;
    }

    /**
     * The signature and return type that should be enforced dynamically at invocation time.
     *
     * @return the signature
     */
    public String getInstantiatedMethodType() {
        return instantiatedMethodType;
    }

    /** reference kind of a method handle for a virtual method */
    public static final int REF_invokeVirtual       = 5;

    /** reference kind of a method handle for a static method */
    public static final int REF_invokeStatic        = 6;

    /** reference kind of a method handle for a private instance method */
    public static final int REF_invokeSpecial       = 7;

    /** reference kind of a method handle for a constructor */
    public static final int REF_newInvokeSpecial    = 8;

    /** reference kind of a method handle for an interface method */
    public static final int REF_invokeInterface     = 9;
}
