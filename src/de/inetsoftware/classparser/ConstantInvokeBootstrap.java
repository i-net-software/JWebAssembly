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
 * Bootstrap for {@code java.lang.invoke.ConstantBootstraps.invoke()}. It describes a dynamic constant that is the result of
 * a method call. It is used for the enum constants in a switch with patterns in Java 21.
 *
 * @author Volker Berlin
 */
class ConstantInvokeBootstrap extends BootstrapMethod {

    private final Object[] arguments;

    /**
     * Create an instance.
     */
    ConstantInvokeBootstrap( DataInputStream input, ConstantPool constantPool, ConstantMethodRef factoryMethod ) throws IOException {
        super( factoryMethod );
        arguments = new Object[input.readUnsignedShort()];
        for( int i = 0; i < arguments.length; i++ ) {
            arguments[i] = constantPool.get( input.readUnsignedShort() );
        }
    }

    /**
     * Get the static arguments. The first is the method to call, the others are the parameters of this method.
     *
     * @return the arguments
     */
    Object[] getArguments() {
        return arguments;
    }
}
