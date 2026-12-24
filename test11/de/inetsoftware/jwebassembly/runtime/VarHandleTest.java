/*
 * Copyright 2023 - 2026 Volker Berlin (i-net software)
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


import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.ArrayList;
import java.util.Collection;

import org.junit.ClassRule;
import org.junit.runners.Parameterized.Parameters;

import de.inetsoftware.jwebassembly.ScriptEngine;
import de.inetsoftware.jwebassembly.WasmRule;
import de.inetsoftware.jwebassembly.api.annotation.Export;
import de.inetsoftware.jwebassembly.web.DOMString;
import de.inetsoftware.jwebassembly.web.JSObject;

/**
 * @author Volker Berlin
 */
public class VarHandleTest extends AbstractBaseTest {

    @ClassRule
    public static WasmRule rule = new WasmRule( TestClass.class );

    public VarHandleTest( ScriptEngine script, String method, Object[] params ) {
        super( rule, script, method, params );
    }

    @Parameters( name = "{0}-{1}" )
    public static Collection<Object[]> data() {
        ArrayList<Object[]> list = new ArrayList<>();
        for( ScriptEngine script : ScriptEngine.testEngines() ) {
            addParam( list, script, "set" );
            addParam( list, script, "intGetSet" );
            addParam( list, script, "intCompareAndSet" );
            addParam( list, script, "intCompareAndExchange" );
            addParam( list, script, "intGetAndOperations" );
            addParam( list, script, "longGetAndOperations" );
            addParam( list, script, "floatOperations" );
            addParam( list, script, "doubleOperations" );
            addParam( list, script, "booleanOperations" );
            addParam( list, script, "referenceOperations" );
            addParam( list, script, "intArray" );
            addParam( list, script, "longArray" );
            addParam( list, script, "objectArray" );
            addParam( list, script, "convertObject" );
            addParam( list, script, "convertReferences" );
            addParam( list, script, "convertPrimitives" );
            addParam( list, script, "convertReturn" );
            addParam( list, script, "convertArray" );
            addParam( list, script, "boxingResult" );
            addParam( list, script, "boxingValue" );
            addParam( list, script, "unboxingResult" );
            addParam( list, script, "unboxingValue" );
            addParam( list, script, "boxingArray" );
            addParam( list, script, "fences" );
            addParam( list, script, "staticInt" );
            addParam( list, script, "staticLong" );
            addParam( list, script, "staticObject" );
        }
        rule.setTestParameters( list );

        return list;
    }

    static class TestClass {

        private static final VarHandle STR;

        private static final VarHandle INT;

        private static final VarHandle LONG;

        private static final VarHandle FLOAT;

        private static final VarHandle DOUBLE;

        private static final VarHandle BOOL;

        private static final VarHandle OBJ;

        private static final VarHandle STR_ARRAY  = MethodHandles.arrayElementVarHandle( String[].class );

        private static final VarHandle CHAR;

        private static final VarHandle BYTE;

        private static final VarHandle INTEGER;

        private static final VarHandle STATIC_INT;

        private static final VarHandle STATIC_LONG;

        private static final VarHandle STATIC_STR;

        private static final VarHandle INT_ARRAY  = MethodHandles.arrayElementVarHandle( int[].class );

        private static final VarHandle LONG_ARRAY = MethodHandles.arrayElementVarHandle( long[].class );

        private static final VarHandle OBJ_ARRAY  = MethodHandles.arrayElementVarHandle( Object[].class );

        static {
            try {
                MethodHandles.Lookup l = MethodHandles.lookup();
                STR = l.findVarHandle( TestData.class, "str", String.class );
                INT = l.findVarHandle( TestData.class, "i", int.class );
                LONG = l.findVarHandle( TestData.class, "l", long.class );
                FLOAT = l.findVarHandle( TestData.class, "f", float.class );
                DOUBLE = l.findVarHandle( TestData.class, "d", double.class );
                BOOL = l.findVarHandle( TestData.class, "b", boolean.class );
                OBJ = l.findVarHandle( TestData.class, "obj", Object.class );
                CHAR = l.findVarHandle( TestData.class, "c", char.class );
                BYTE = l.findVarHandle( TestData.class, "by", byte.class );
                INTEGER = l.findVarHandle( TestData.class, "integer", Integer.class );
                STATIC_INT = l.findStaticVarHandle( TestData.class, "staticInt", int.class );
                STATIC_LONG = l.findStaticVarHandle( TestData.class, "staticLong", long.class );
                STATIC_STR = l.findStaticVarHandle( TestData.class, "staticStr", String.class );
            } catch( ReflectiveOperationException e ) {
                throw new ExceptionInInitializerError( e );
            }
        }

        @Export
        static DOMString set() {
            TestData data = new TestData();
            STR.set( data, "abc" );
            return JSObject.domString( data.str );
        }

        @Export
        static int intGetSet() {
            TestData data = new TestData();
            INT.set( data, 5 );
            INT.setRelease( data, (int)INT.get( data ) + 1 );
            INT.setOpaque( data, (int)INT.getAcquire( data ) * 2 );
            INT.setVolatile( data, (int)INT.getVolatile( data ) + (int)INT.getOpaque( data ) + 1 );
            return data.i;
        }

        @Export
        static int intCompareAndSet() {
            TestData data = new TestData();
            data.i = 3;
            boolean a = INT.compareAndSet( data, 3, 7 );
            boolean b = INT.compareAndSet( data, 3, 9 ); // fails
            boolean c = INT.weakCompareAndSet( data, 7, 11 );
            boolean d = INT.weakCompareAndSetPlain( data, 11, 12 );
            boolean e = INT.weakCompareAndSetAcquire( data, 12, 13 );
            boolean f = INT.weakCompareAndSetRelease( data, 1, 14 ); // fails
            return (a ? 1 : 0) + (b ? 2 : 0) + (c ? 4 : 0) + (d ? 8 : 0) + (e ? 16 : 0) + (f ? 32 : 0) + data.i * 100;
        }

        @Export
        static int intCompareAndExchange() {
            TestData data = new TestData();
            data.i = 3;
            int a = (int)INT.compareAndExchange( data, 3, 7 );
            int b = (int)INT.compareAndExchange( data, 3, 9 ); // fails
            int c = (int)INT.compareAndExchangeAcquire( data, 7, 5 );
            int d = (int)INT.compareAndExchangeRelease( data, 7, 6 ); // fails
            return a + 10 * (b + 10 * (c + 10 * (d + 10 * data.i)));
        }

        @Export
        static int intGetAndOperations() {
            TestData data = new TestData();
            data.i = 12;
            int a = (int)INT.getAndAdd( data, 5 );
            int b = (int)INT.getAndBitwiseOr( data, 0x20 );
            int c = (int)INT.getAndBitwiseAnd( data, 0x0F );
            int d = (int)INT.getAndBitwiseXor( data, 0xFF );
            int e = (int)INT.getAndSet( data, 3 );
            int f = (int)INT.getAndAddAcquire( data, 2 );
            int g = (int)INT.getAndSetRelease( data, 9 );
            return a + 31 * (b + 31 * (c + 31 * (d + 31 * (e + 31 * (f + 31 * (g + 31 * data.i))))));
        }

        @Export
        static long longGetAndOperations() {
            TestData data = new TestData();
            data.l = 0x1_0000_0000L;
            boolean ok = LONG.compareAndSet( data, 0x1_0000_0000L, 12L );
            boolean fail = LONG.compareAndSet( data, 0x1_0000_0000L, 13L );
            long a = (long)LONG.getAndAdd( data, 5L );
            long b = (long)LONG.getAndBitwiseOr( data, 0x2_0000_0000L );
            long c = (long)LONG.getAndBitwiseAnd( data, 0x2_0000_000FL );
            long d = (long)LONG.getAndBitwiseXor( data, 0xFFL );
            long e = (long)LONG.getAndSet( data, 3L );
            long f = (long)LONG.compareAndExchange( data, 3L, 4L );
            return (ok ? 1 : 0) + (fail ? 2 : 0) + 31 * (a + 31 * (b + 31 * (c + 31 * (d + 31 * (e + 31 * (f + 31 * (long)LONG.get( data ) ))))));
        }

        @Export
        static float floatOperations() {
            TestData data = new TestData();
            data.f = 1.5F;
            boolean ok = FLOAT.compareAndSet( data, 1.5F, 2.5F );
            boolean fail = FLOAT.compareAndSet( data, 1.5F, 3.5F );
            float a = (float)FLOAT.getAndAdd( data, 0.25F );
            float b = (float)FLOAT.getAndSet( data, 7F );
            return (ok ? 1 : 0) + (fail ? 2 : 0) + 10 * a + 100 * b + 1000 * data.f;
        }

        @Export
        static double doubleOperations() {
            TestData data = new TestData();
            data.d = 1.5;
            boolean ok = DOUBLE.compareAndSet( data, 1.5, 2.5 );
            boolean fail = DOUBLE.compareAndSet( data, 1.5, 3.5 );
            double a = (double)DOUBLE.getAndAdd( data, 0.25 );
            double b = (double)DOUBLE.compareAndExchange( data, 2.75, 7.0 );
            return (ok ? 1 : 0) + (fail ? 2 : 0) + 10 * a + 100 * b + 1000 * (double)DOUBLE.getAcquire( data );
        }

        @Export
        static int booleanOperations() {
            TestData data = new TestData();
            boolean ok = BOOL.compareAndSet( data, false, true );
            boolean fail = BOOL.compareAndSet( data, false, true );
            boolean a = (boolean)BOOL.getAndBitwiseXor( data, true );
            boolean b = (boolean)BOOL.getAndBitwiseOr( data, true );
            boolean c = (boolean)BOOL.getAndBitwiseAnd( data, false );
            return (ok ? 1 : 0) + (fail ? 2 : 0) + (a ? 4 : 0) + (b ? 8 : 0) + (c ? 16 : 0) + (data.b ? 32 : 0);
        }

        @Export
        static int referenceOperations() {
            TestData data = new TestData();
            Object o1 = new Object();
            Object o2 = new Object();
            Object o3 = new Object();
            data.obj = o1;
            boolean ok = OBJ.compareAndSet( data, o1, o2 );
            boolean fail = OBJ.compareAndSet( data, o1, o3 );
            Object a = OBJ.getAndSet( data, o3 );
            Object b = OBJ.compareAndExchange( data, o3, o1 );
            Object c = OBJ.compareAndExchange( data, o3, o2 ); // fails
            Object d = OBJ.getAcquire( data );
            return (ok ? 1 : 0) + (fail ? 2 : 0) + (a == o2 ? 4 : 0) + (b == o3 ? 8 : 0) + (c == o1 ? 16 : 0) + (d == o1 ? 32 : 0);
        }

        @Export
        static int intArray() {
            int[] array = new int[4];
            INT_ARRAY.set( array, 1, 5 );
            INT_ARRAY.setRelease( array, 2, (int)INT_ARRAY.getAcquire( array, 1 ) + 1 );
            boolean ok = INT_ARRAY.compareAndSet( array, 2, 6, 7 );
            boolean fail = INT_ARRAY.compareAndSet( array, 2, 6, 8 );
            int a = (int)INT_ARRAY.getAndAdd( array, 3, 10 );
            int b = (int)INT_ARRAY.compareAndExchange( array, 3, 10, 11 );
            int c = (int)INT_ARRAY.getAndSet( array, 0, 4 );
            INT_ARRAY.setVolatile( array, 1, (int)INT_ARRAY.getVolatile( array, 1 ) * 3 );
            return (ok ? 1 : 0) + (fail ? 2 : 0) + 4 * (a + 31 * (b + 31 * (c + 31 * (array[0] + 31 * (array[1] + 31 * (array[2] + 31 * array[3]))))));
        }

        @Export
        static long longArray() {
            long[] array = new long[3];
            LONG_ARRAY.set( array, 0, 0x1_0000_0000L );
            boolean ok = LONG_ARRAY.compareAndSet( array, 0, 0x1_0000_0000L, 5L );
            long a = (long)LONG_ARRAY.getAndAdd( array, 1, 7L );
            long b = (long)LONG_ARRAY.getAndBitwiseOr( array, 2, 0x3_0000_0000L );
            return (ok ? 1 : 0) + 2 * (a + 31 * (b + 31 * (array[0] + 31 * (array[1] + 31 * array[2]))));
        }

        @Export
        static int objectArray() {
            Object[] array = new Object[3];
            Object o1 = new Object();
            Object o2 = new Object();
            OBJ_ARRAY.setRelease( array, 0, o1 );
            boolean ok = OBJ_ARRAY.compareAndSet( array, 1, null, o2 );
            boolean fail = OBJ_ARRAY.compareAndSet( array, 1, null, o1 );
            Object a = OBJ_ARRAY.getAndSet( array, 2, o1 );
            Object b = OBJ_ARRAY.getAcquire( array, 0 );
            Object c = OBJ_ARRAY.get( array, 1 );
            return (ok ? 1 : 0) + (fail ? 2 : 0) + (a == null ? 4 : 0) + (b == o1 ? 8 : 0) + (c == o2 ? 16 : 0) + (array[2] == o1 ? 32 : 0);
        }

        /** the object has only the type Object at the call */
        @Export
        static int convertObject() {
            Object data = new TestData();
            INT.set( data, 5 );
            boolean ok = INT.compareAndSet( data, 5, 7 );
            int a = (int)INT.getAndAdd( data, 3 );
            int b = (int)INT.compareAndExchange( data, 10, 4 );
            return (ok ? 1 : 0) + 10 * (a + 10 * (b + 100 * (int)INT.get( data )));
        }

        /** the type of the values and the result is different to the type of the field */
        @Export
        static int convertReferences() {
            TestData data = new TestData();
            Object value = "abc";
            STR.set( data, value );
            boolean ok = STR.compareAndSet( data, value, (Object)"abcd" );
            Object a = STR.getAndSet( data, null );
            OBJ.set( data, "ab" );
            String b = (String)OBJ.get( data );
            String c = (String)OBJ.compareAndExchange( data, b, null );
            String d = (String)OBJ.getAndSet( data, "abcde" );
            return (ok ? 1 : 0) + 10 * (((String)a).length() + 10 * (b.length() + 10 * c.length())) + (d == null ? 10000 : 0) + (data.str == null ? 20000 : 0);
        }

        /** a primitive value with a smaller type than the field */
        @Export
        static double convertPrimitives() {
            TestData data = new TestData();
            int i = -3;
            long l = 1L << 40;
            float f = 1.5F;
            LONG.set( data, i );
            boolean ok = LONG.compareAndSet( data, i, 12 );
            long a = (long)LONG.getAndAdd( data, i );
            FLOAT.set( data, i );
            float b = (float)FLOAT.getAndSet( data, l );
            DOUBLE.set( data, i );
            double c = (double)DOUBLE.getAndSet( data, l );
            double d = (double)DOUBLE.getAndAdd( data, f );
            return (ok ? 1 : 0) + a + data.l * 100 + b * 1000 + c * 10000 + d + data.d + data.f;
        }

        /** the result has a larger type than the field */
        @Export
        static double convertReturn() {
            TestData data = new TestData();
            data.i = -5;
            data.l = 1L << 40;
            data.f = 2.5F;
            long a = (long)INT.get( data );
            double b = (double)INT.getAndAdd( data, 2 );
            float c = (float)INT.compareAndExchange( data, -3, 8 );
            double d = (double)LONG.get( data );
            float e = (float)LONG.get( data );
            double f = (double)FLOAT.get( data );
            return a + b * 10 + c * 100 + d + e + f * 1000 + data.i;
        }

        /** different types on the access of array elements */
        @Export
        static int convertArray() {
            Object array = new String[] { "a", "ab", "abc" };
            Object value = "abcd";
            STR_ARRAY.set( array, 0, value );
            Object[] objects = (Object[])array;
            Object a = STR_ARRAY.getAndSet( objects, 1, value );
            Object[] objects2 = { value, null };
            String b = (String)OBJ_ARRAY.get( objects2, 0 );
            long[] longs = new long[2];
            LONG_ARRAY.set( longs, 1, b.length() );
            return ((String)a).length() + 10 * (b.length() + 10 * (((String)objects[1]).length() + 10 * (int)longs[1]));
        }

        /** a primitive field but the caller expects an object */
        @Export
        static double boxingResult() {
            TestData data = new TestData();
            data.i = 5;
            data.l = 6;
            data.f = 7.5F;
            data.d = 8.5;
            data.b = true;
            data.c = 'a';
            data.by = -9;
            Object i = INT.get( data );
            Number l = (Number)LONG.getAndAdd( data, 1L );
            Float f = (Float)FLOAT.getAndSet( data, 1F );
            Object d = DOUBLE.get( data );
            Object b = BOOL.get( data );
            Object c = CHAR.get( data );
            Object by = BYTE.get( data );
            return (Integer)i + l.intValue() * 10 + f * 100 + (Double)d * 1000 + ((Boolean)b ? 10000 : 0) + ((Character)c) * 100000 + (Byte)by * 0.125;
        }

        /** a field with an object but the caller use primitive values */
        @Export
        static int boxingValue() {
            TestData data = new TestData();
            OBJ.set( data, 'b' );
            boolean isChar = data.obj instanceof Character;
            OBJ.set( data, true );
            boolean isBoolean = data.obj instanceof Boolean;
            OBJ.set( data, 12 );
            boolean ok = OBJ.compareAndSet( data, 12, 13 );
            INTEGER.set( data, 14 );
            return (isChar ? 1 : 0) + (isBoolean ? 2 : 0) + (ok ? 4 : 0) + (Integer)data.obj * 10 + data.integer * 1000;
        }

        /** a field with an object but the caller expects a primitive value */
        @Export
        static double unboxingResult() {
            TestData data = new TestData();
            data.integer = 5;
            int a = (int)INTEGER.get( data );
            long b = (long)INTEGER.getAndSet( data, 6 );
            double c = (double)INTEGER.get( data );
            data.obj = 7.5;
            double d = (double)OBJ.get( data );
            data.obj = 'c';
            char e = (char)OBJ.get( data );
            return a + b * 10 + c * 100 + d * 1000 + e * 10000;
        }

        /** a primitive field but the caller has an object */
        @Export
        static double unboxingValue() {
            TestData data = new TestData();
            Integer i = 3;
            Object obj = 4;
            Character c = 'd';
            INT.set( data, i );
            boolean ok = INT.compareAndSet( data, i, obj );
            LONG.set( data, i );
            DOUBLE.set( data, c );
            BOOL.set( data, (Object)true );
            BYTE.set( data, (Object)(byte)-5 );
            return (ok ? 1 : 0) + data.i * 10 + data.l * 100 + data.d * 1000 + (data.b ? 1000000 : 0) + data.by * 0.125;
        }

        @Export
        static int boxingArray() {
            Object[] objects = new Object[2];
            OBJ_ARRAY.set( objects, 1, 5 );
            int a = (int)OBJ_ARRAY.get( objects, 1 );
            int[] ints = { 1, 2 };
            Object b = INT_ARRAY.getAndAdd( ints, 0, (Integer)a );
            return a + (Integer)b * 10 + ints[0] * 100;
        }

        @Export
        static int fences() {
            VarHandle.fullFence();
            VarHandle.acquireFence();
            VarHandle.releaseFence();
            VarHandle.loadLoadFence();
            VarHandle.storeStoreFence();
            return 42;
        }

        @Export
        static int staticInt() {
            STATIC_INT.set( 7 );
            int result = (int)STATIC_INT.getAndAdd( 5 ); // 7
            result = result * 100 + (int)STATIC_INT.getAndBitwiseOr( 3 ); // 12
            result = result * 100 + (int)STATIC_INT.getAndSet( 20 ); // 15
            result = result * 10 + (STATIC_INT.compareAndSet( 20, 21 ) ? 1 : 0);
            result = result * 10 + (STATIC_INT.compareAndSet( 20, 22 ) ? 1 : 0);
            return result * 100 + (int)STATIC_INT.getVolatile();
        }

        @Export
        static long staticLong() {
            // the field is only used via the VarHandle
            STATIC_LONG.set( 0L );
            long result = (long)STATIC_LONG.getAndAdd( 0x100000000L );
            result += (long)STATIC_LONG.compareAndExchange( 0x100000000L, 5L );
            return result + (long)STATIC_LONG.getAcquire();
        }

        @Export
        static DOMString staticObject() {
            STATIC_STR.setRelease( "abc" );
            String result = (String)STATIC_STR.getAndSet( "def" );
            return JSObject.domString( result + TestData.staticStr );
        }
    }

    static class TestData {
        String  str;

        int     i;

        long    l;

        float   f;

        double  d;

        boolean b;

        Object  obj;

        char    c;

        byte    by;

        Integer integer;

        static int    staticInt;

        static long   staticLong;

        static String staticStr;
    }
}
