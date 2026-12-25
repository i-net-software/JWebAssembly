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
package de.inetsoftware.jwebassembly.module.nativecode;

/**
 * Helper methods for the code of a switch with patterns. They are compiled to WebAssembly.
 *
 * @author Volker Berlin
 */
public class SwitchSupport {

    /**
     * Check if the value of the switch is equal to an integer label.
     *
     * @param value
     *            the value: Character, Byte, Short or Integer
     * @param constant
     *            the label
     * @return true, if equal
     */
    static boolean isEqual( Object value, int constant ) {
        if( value instanceof Character ) {
            return ((Character)value).charValue() == constant;
        }
        return value instanceof Number && ((Number)value).intValue() == constant;
    }
}
