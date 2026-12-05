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

import de.inetsoftware.jwebassembly.api.annotation.WasmTextCode;

/**
 * The WASm string table to create String constant on the fly and hold it.
 *
 * @author Volker Berlin
 */
class StringTable {

    /**
     * WASM code<p>
     * Get a constant string from the table.
     * 
     * @param strIdx
     *            the id/index of the string.
     * @return the string
     * @see #STRING_CONSTANT_FUNCTION
     */
    static String stringConstant( int strIdx ) {
        String str = getStringFromTable( strIdx );
        if( str != null ) {
            return str;
        }

        // read the compact string length
        int offset = getIntFromMemory( strIdx * 4 + stringsMemoryOffset() );
        int length = 0;
        int b;
        int shift = 0;
        do {
            b = getUnsignedByteFromMemory( offset++ );
            length += (b & 0x7F) << shift;
            shift += 7;
        } while( b >= 0x80 );

        // decode the UTF-8 bytes from the data section. We can not use new String(byte[]) because in Java 9 and higher
        // this use StringCoding and Charset.defaultCharset() which needs self string constants -> endless recursion.
        char[] chars = new char[length];
        int count = 0;
        int end = offset + length;
        while( offset < end ) {
            int ch = getUnsignedByteFromMemory( offset++ ) & 0xFF;
            if( ch <= 0x7F ) {
                // ASCII
            } else if( ch <= 0xDF ) {
                ch = ((ch & 0x1F) << 6) | (getUnsignedByteFromMemory( offset++ ) & 0x3F);
            } else if( ch <= 0xEF ) {
                ch = ((ch & 0x0F) << 12) | ((getUnsignedByteFromMemory( offset++ ) & 0x3F) << 6) | (getUnsignedByteFromMemory( offset++ ) & 0x3F);
            } else {
                ch = ((ch & 0x07) << 18) | ((getUnsignedByteFromMemory( offset++ ) & 0x3F) << 12) | ((getUnsignedByteFromMemory( offset++ ) & 0x3F) << 6) | (getUnsignedByteFromMemory( offset++ ) & 0x3F);
                chars[count++] = (char)(0xD7C0 + ((ch >> 10) & 0x3ff)); // high surrogate
                ch = 0xDC00 + (ch & 0x3ff); // low surrogate
            }
            chars[count++] = (char)ch;
        }
        // In Java 9 and higher the constructors use the constant "" for an empty string -> endless recursion.
        // The constructor with a StringBuilder copy only the value of the builder in Java 8 and in Java 11.
        str = count == 0 ? new String( new StringBuilder() ) : new String( chars, 0, count );
        // save the string for future use
        setStringIntoTable( strIdx, str );
        return str;
    }

    /**
     * WASM code<p>
     * Get a string from the string table. Should be inlined from the optimizer.
     * 
     * @param strIdx
     *            the id/index of the string.
     * @return the string or null if not already set.
     */
    @WasmTextCode( "local.get 0 " + //
                    "table.get 1 " + //
                    "return" )
    private static native String getStringFromTable( int strIdx );

    /**
     * WASM code<p>
     * Set a string in the string table. Should be inlined from the optimizer.
     * 
     * @param strIdx
     *            the id/index of the string.
     * @param str
     *            the string
     */
    @WasmTextCode( "local.get 0 " + //
                    "local.get 1 " + //
                    "table.set 1 " + //
                    "return" )
    private static native void setStringIntoTable( int strIdx, String str );

    /**
     * WASM code<p>
     * Placeholder for a synthetic function. Should be inlined from the optimizer.
     * @return the memory offset of the serialized string data in the element section
     */
    private static native int stringsMemoryOffset();

    /**
     * WASM code<p>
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
     * WASM code<p>
     * Load a byte from the memory. Should be inlined from the optimizer.
     * 
     * @param pos
     *            the memory position
     * @return the value from the memory
     */
    @WasmTextCode( "local.get 0 " + //
                    "i32.load8_u offset=0 " + //
                    "return" )
    private static native byte getUnsignedByteFromMemory( int pos );
}
