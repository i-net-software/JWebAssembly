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
 * Bootstrap for {@code java.lang.invoke.ConstantBootstraps.primitiveClass()}. It describes a dynamic constant that is the
 * class of a primitive type like {@code int.class}. The name of the constant is the descriptor of the primitive type. It is
 * used in Java 25 for a switch over a record component with a primitive type.
 *
 * @author Volker Berlin
 */
class PrimitiveClassBootstrap extends BootstrapMethod {

    /**
     * Create an instance.
     */
    PrimitiveClassBootstrap( DataInputStream input, ConstantMethodRef factoryMethod ) throws IOException {
        super( factoryMethod );
        int count = input.readUnsignedShort();
        if( count != 0 ) {
            throw new IOException( "Unexpected arguments for a primitive class: " + count );
        }
    }
}
