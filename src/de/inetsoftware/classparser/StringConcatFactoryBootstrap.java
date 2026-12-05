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

/**
 * Bootstrap for {@code java.lang.invoke.StringConcatFactory}.
 * 
 * @author Volker Berlin
 */
public class StringConcatFactoryBootstrap extends BootstrapMethod {

    private final String   recipe;

    private final Object[] constants;

    /**
     * Create an instance.
     */
    StringConcatFactoryBootstrap( DataInputStream input, ConstantPool constantPool, ConstantMethodRef factoryMethod ) throws IOException {
        super( factoryMethod );

        // occur in Java 11
        int argCount = input.readUnsignedShort();
        recipe = (String)constantPool.get( input.readUnsignedShort() );
        // the additional static arguments are the constants for the \2 tags of the recipe
        constants = new Object[argCount - 1];
        for( int i = 0; i < constants.length; i++ ) {
            constants[i] = constantPool.get( input.readUnsignedShort() );
        }
    }

    /**
     * Get the constants for the \2 tags of the recipe in the order of the tags.
     *
     * @return the constants
     */
    public Object[] getConstants() {
        return constants;
    }

    /**
     * Get the pattern to concat the string
     * @return the pattern
     */
    public String getRecipe() {
        return recipe;
    }
}
