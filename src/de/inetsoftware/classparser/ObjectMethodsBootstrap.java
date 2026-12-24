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
 * Bootstrap for {@code java.lang.runtime.ObjectMethods}. It is used for the methods toString(), hashCode() and equals()
 * of a record.
 *
 * @author Volker Berlin
 */
public class ObjectMethodsBootstrap extends BootstrapMethod {

    private final String        recordClassName;

    private final ConstantRef[] components;

    /**
     * Create an instance.
     */
    ObjectMethodsBootstrap( DataInputStream input, ConstantPool constantPool, ConstantMethodRef factoryMethod ) throws IOException {
        super( factoryMethod );

        int argCount = input.readUnsignedShort();
        recordClassName = ((ConstantClass)constantPool.get( input.readUnsignedShort() )).getName();
        input.readUnsignedShort(); // the names of the components separated with semicolon, identical to the names of the fields
        components = new ConstantRef[argCount - 2];
        for( int i = 0; i < components.length; i++ ) {
            components[i] = (ConstantRef)constantPool.get( input.readUnsignedShort() );
        }
    }

    /**
     * Get the class name of the record.
     *
     * @return the name like "com/foo/Bar"
     */
    public String getRecordClassName() {
        return recordClassName;
    }

    /**
     * Get the references to the fields of the record components in the order of the declaration.
     *
     * @return the fields
     */
    public ConstantRef[] getComponents() {
        return components;
    }
}
