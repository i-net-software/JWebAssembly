/*
 * Copyright 2018 - 2026 Volker Berlin (i-net software)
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
package de.inetsoftware.jwebassembly.runtime;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Objects;
import java.util.zip.CRC32;

import org.junit.Assume;
import org.junit.ClassRule;
import org.junit.Test;
import org.junit.runners.Parameterized.Parameters;

import de.inetsoftware.jwebassembly.ScriptEngine;
import de.inetsoftware.jwebassembly.WasmRule;
import de.inetsoftware.jwebassembly.api.annotation.Export;
import de.inetsoftware.jwebassembly.web.DOMString;
import de.inetsoftware.jwebassembly.web.JSObject;

public class ArrayOperations extends AbstractBaseTest {

    @ClassRule
    public static WasmRule rule = new WasmRule( TestClass.class );

    public ArrayOperations( ScriptEngine script, String method, Object[] params ) {
        super( rule, script, method, params );
    }

    @Parameters( name = "{0}-{1}" )
    public static Collection<Object[]> data() {
        ArrayList<Object[]> list = new ArrayList<>();

        for( ScriptEngine script : ScriptEngine.testEngines() ) {
            addParam( list, script, "length" );
            addParam( list, script, "cloneIntArray" );
            addParam( list, script, "cloneObjectArray" );
            addParam( list, script, "loopByte" );
            addParam( list, script, "byteArraySign" );
            addParam( list, script, "charBooleanArrays" );
            addParam( list, script, "loopShort" );
            addParam( list, script, "loopChar" );
            addParam( list, script, "loopInt" );
            addParam( list, script, "loopLong" );
            addParam( list, script, "loopFloat" );
            addParam( list, script, "loopDouble" );
            addParam( list, script, "loopObject" );
            addParam( list, script, "copyBack2Front" );
            addParam( list, script, "copyFront2Back" );
            addParam( list, script, "arraycopyCharAsObject" );
            addParam( list, script, "arraycopyTernary" );
            addParam( list, script, "arraycopyFooToObject" );
            addParam( list, script, "dup2" );
            addParam( list, script, "dup2FromStack" );
            addParam( list, script, "dup_x2" );
            addParam( list, script, "byteArrayClassName" );
            addParam( list, script, "shortArrayClassName" );
            addParam( list, script, "charArrayClassName" );
            addParam( list, script, "intArrayClassName" );
            addParam( list, script, "longArrayClassName" );
            addParam( list, script, "floatArrayClassName" );
            addParam( list, script, "doubleArrayClassName" );
            addParam( list, script, "booleanArrayClassName" );
            addParam( list, script, "objectArrayClassName" );
            addParam( list, script, "stringArrayClassName" );
            addParam( list, script, "stringMatrixClassName" );
            addParam( list, script, "byteArrayComponentTypeClassName" );
            addParam( list, script, "shortArrayComponentTypeClassName" );
            addParam( list, script, "charArrayComponentTypeClassName" );
            addParam( list, script, "intArrayComponentTypeClassName" );
            addParam( list, script, "longArrayComponentTypeClassName" );
            addParam( list, script, "floatArrayComponentTypeClassName" );
            addParam( list, script, "doubleArrayComponentTypeClassName" );
            addParam( list, script, "booleanArrayComponentTypeClassName" );
            addParam( list, script, "objectArrayComponentTypeClassName" );
            addParam( list, script, "arrayNewInstance_getLength" );
            addParam( list, script, "isArrayOfArray" );
            addParam( list, script, "isArrayOfObject" );
            addParam( list, script, "calculatedArrayIndex" );
        }
        rule.setTestParameters( list );
        return list;
    }

    @Test
    @Override
    public void test() {
        super.test();
    }

    static class TestClass {

        @Export
        static int length() {
            return new int[5].length;
        }

        @Export
        static byte loopByte() {
            byte[] data = {-1,2,3};
            byte sum = 0;
            for( byte i : data ) {
                sum += i;
            }
            return sum;
        }

        /**
         * The values of a byte array are signed. The sum is an int, that a missing sign extension is not hidden by the
         * cast to byte. Used, for example, by StringCoding.hasNegatives() of Java 11.
         */
        @Export
        static int byteArraySign() {
            byte[] data = {(byte)0xC3, -1, 127, -128};
            int sum = 0;
            for( byte b : data ) {
                sum = sum * 1000 + b;
                if( b < 0 ) {
                    sum++;
                }
            }
            return sum;
        }

        /**
         * Default values, unsigned values, clone and arraycopy of char and boolean arrays.
         */
        @Export
        static int charBooleanArrays() {
            char[] chars = new char[4];
            chars[1] = (char)0xFFFF;
            chars[2] = 'a';
            char[] clone = chars.clone();
            clone[3] = (char)-2; // 0xFFFE
            System.arraycopy( clone, 1, chars, 0, 3 );
            boolean[] bools = new boolean[3];
            bools[1] = true;
            boolean[] boolClone = bools.clone();
            boolClone[2] = !boolClone[0];
            int result = 0;
            for( char ch : chars ) {
                result = result * 31 + ch;
            }
            for( boolean b : boolClone ) {
                result = result * 31 + (b ? 1 : 0);
            }
            for( boolean b : bools ) {
                result = result * 31 + (b ? 1 : 0);
            }
            return result;
        }

        @Export
        static short loopShort() {
            short[] data = {-1,-2,-3};
            short sum = 0;
            for( short i : data ) {
                sum += i;
            }
            return sum;
        }

        @Export
        static char loopChar() {
            char[] data = {1,2,0x8000};
            char sum = 0;
            for( char i : data ) {
                sum += i;
            }
            return sum;
        }

        @Export
        static int loopInt() {
            int[] data = {1,2,3};
            int sum = 0;
            for( int i : data ) {
                sum += i;
            }
            return sum;
        }

        @Export
        static int loopLong() {
            long[] data = {1,2,3};
            long sum = 0;
            for( long i : data ) {
                sum += i;
            }
            return (int)sum;
        }

        @Export
        static float loopFloat() {
            float[] data = {1,2,3};
            float sum = 0;
            for( float i : data ) {
                sum += i;
            }
            return sum;
        }

        @Export
        static double loopDouble() {
            double[] data = {1,2,3};
            double sum = 0;
            for( double i : data ) {
                sum += i;
            }
            return sum;
        }

        @Export
        static int loopObject() {
            Object[] data = {null,null,null};
            int sum = 0;
            for( Object obj : data ) {
                sum++;
            }
            return sum;
        }

        @Export
        static double copyBack2Front() {
            byte[] a = new byte[50];
            for( int i = 0; i < a.length; i++ ) {
                a[i] = (byte)i;
            }

            System.arraycopy( a, 20, a, 15, 10 );
            CRC32 crc = new CRC32();
            crc.update( a );
            return crc.getValue();
        }

        @Export
        static double copyFront2Back() {
            byte[] a = new byte[50];
            for( int i = 0; i < a.length; i++ ) {
                a[i] = (byte)i;
            }

            System.arraycopy( a, 15, a, 20, 10 );
            CRC32 crc = new CRC32();
            crc.update( a );
            return crc.getValue();
        }

        /**
         * The arrays are only known as Object. The array type must be detected at runtime.
         */
        @Export
        static int arraycopyCharAsObject() {
            Object src = new char[] { 'a', 'b', 'c', 'd' };
            Object dest = new char[5];
            System.arraycopy( src, 1, dest, 2, 3 );
            int result = 0;
            for( char ch : (char[])dest ) {
                result = result * 31 + ch;
            }
            return result;
        }

        /**
         * The arrays come from a ternary with different array types.
         */
        @Export
        static int arraycopyTernary() {
            int result = 0;
            for( int i = 0; i < 2; i++ ) {
                Object src = i == 0 ? new int[] { 1, 2, 3 } : new long[] { 4, 5, 6 };
                Object dest = i == 0 ? new int[4] : new long[4];
                System.arraycopy( src, 0, dest, 1, 3 );
                if( dest instanceof int[] ) {
                    for( int v : (int[])dest ) {
                        result = result * 31 + v;
                    }
                } else {
                    for( long v : (long[])dest ) {
                        result = result * 31 + (int)v;
                    }
                }
            }
            return result;
        }

        /**
         * Copy from an array of a class type to an Object array and back.
         */
        @Export
        static int arraycopyFooToObject() {
            Foo[] src = { new Foo( 1 ), new Foo( 2 ), new Foo( 3 ) };
            Object[] objects = new Object[4];
            System.arraycopy( src, 0, objects, 1, 3 );
            Foo[] dest = new Foo[2];
            System.arraycopy( objects, 2, dest, 0, 2 );
            int result = objects[0] == null ? 1 : 0;
            for( int i = 1; i < objects.length; i++ ) {
                result = result * 31 + ((Foo)objects[i]).value;
            }
            for( Foo foo : dest ) {
                result = result * 31 + foo.value;
            }
            return result;
        }

        static class Foo {
            final int value;

            Foo( int value ) {
                this.value = value;
            }
        }

        @Export
        static int dup2() {
            int[] data = {1,2,3};
            int sum = 0;

            for( int i = 0; i < data.length; i++ ) {
                data[i] |= 13; // use dup2 to duplicate the array and the index
                sum += data[i];
            }
            return sum;
        }

        @Export
        static int dup2FromStack() {
            int[] data = {1,2,3};
            int i = 0;

            // use dup2 to duplicate the array and the index from stack (not variable)
            Objects.requireNonNull( data )[i+1] |= 13;

            return data[1];
        }

        @Export
        static int dup_x2() {
            Object[] data = {null,null,null};
            int index = 1;
            Object value = null;

            if ((data[index] = value) != null) { // test for instruction dup_x2
                return 1;
            } else {
                return 2;
            }
        }

        @Export
        static DOMString byteArrayClassName() {
            return JSObject.domString( new byte[0].getClass().getName() );
        }

        @Export
        static DOMString shortArrayClassName() {
            return JSObject.domString( new short[0].getClass().getName() );
        }

        @Export
        static DOMString charArrayClassName() {
            return JSObject.domString( new char[0].getClass().getName() );
        }

        @Export
        static DOMString intArrayClassName() {
            return JSObject.domString( new int[0].getClass().getName() );
        }

        @Export
        static DOMString longArrayClassName() {
            return JSObject.domString( new long[0].getClass().getName() );
        }

        @Export
        static DOMString floatArrayClassName() {
            return JSObject.domString( new float[0].getClass().getName() );
        }

        @Export
        static DOMString doubleArrayClassName() {
            return JSObject.domString( new double[0].getClass().getName() );
        }

        @Export
        static DOMString booleanArrayClassName() {
            return JSObject.domString( new boolean[0].getClass().getName() );
        }

        @Export
        static DOMString objectArrayClassName() {
            return JSObject.domString( new Object[0].getClass().getName() );
        }

        @Export
        static DOMString stringArrayClassName() {
            return JSObject.domString( new String[0].getClass().getName() );
        }

        @Export
        static DOMString stringMatrixClassName() {
            return JSObject.domString( new String[0][].getClass().getName() );
        }
        
        @Export
        static DOMString byteArrayComponentTypeClassName() {
            return JSObject.domString( new byte[0].getClass().getComponentType().getName() );
        }

        @Export
        static DOMString shortArrayComponentTypeClassName() {
            return JSObject.domString( new short[0].getClass().getComponentType().getName() );
        }

        @Export
        static DOMString charArrayComponentTypeClassName() {
            return JSObject.domString( new char[0].getClass().getComponentType().getName() );
        }

        @Export
        static DOMString intArrayComponentTypeClassName() {
            return JSObject.domString( new int[0].getClass().getComponentType().getName() );
        }

        @Export
        static DOMString longArrayComponentTypeClassName() {
            return JSObject.domString( new long[0].getClass().getComponentType().getName() );
        }

        @Export
        static DOMString floatArrayComponentTypeClassName() {
            return JSObject.domString( new float[0].getClass().getComponentType().getName() );
        }

        @Export
        static DOMString doubleArrayComponentTypeClassName() {
            return JSObject.domString( new double[0].getClass().getComponentType().getName() );
        }

        @Export
        static DOMString booleanArrayComponentTypeClassName() {
            return JSObject.domString( new boolean[0].getClass().getComponentType().getName() );
        }

        @Export
        static DOMString objectArrayComponentTypeClassName() {
            return JSObject.domString( new Object[0].getClass().getComponentType().getName() );
        }

        @Export
        static int arrayNewInstance_getLength() {
            Object obj = Array.newInstance( byte.class, 42 );
            return Array.getLength( obj );
        }

        @Export
        static boolean isArrayOfArray() {
            Object obj = new Object[42];
            Class<?> clazz = obj.getClass();
            return clazz.isArray();
        }

        @Export
        static boolean isArrayOfObject() {
            Object obj = new Object();
            Class<?> clazz = obj.getClass();
            return clazz.isArray();
        }

        @Export
        static int calculatedArrayIndex() {
            int off = 1;
            int[] data = { 1, 2, 3 };
            int val = data[off + 1];
            return val;
        }

        /**
         * The clone is a copy, a change of the clone does not change the original.
         */
        @Export
        static int cloneIntArray() {
            int[] data = { 1, 2, 3 };
            int[] copy = data.clone();
            copy[0] = 42;
            return data[0] * 1000 + copy[0] * 10 + copy.length; // 1423
        }

        /**
         * The clone of an object array must have the same type, else the cast after clone() fails with GC.
         */
        @Export
        static int cloneObjectArray() {
            Integer[] data = { 1, 2, 3 };
            Integer[] copy = data.clone();
            copy[0] = 42;
            Object obj = copy.clone();
            return data[0] * 1000 + copy[0] * 10 + ((Integer[])obj).length + (data != copy ? 1000_000 : 0); // 1001423
        }
    }
}
