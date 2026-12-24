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
package de.inetsoftware.jwebassembly.runtime;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;

import org.junit.ClassRule;
import org.junit.runners.Parameterized.Parameters;

import de.inetsoftware.jwebassembly.ScriptEngine;
import de.inetsoftware.jwebassembly.WasmRule;
import de.inetsoftware.jwebassembly.api.annotation.Export;

/**
 * Tests for records (Java 16).
 *
 * @author Volker Berlin
 */
public class RecordTest extends AbstractBaseTest {

    @ClassRule
    public static WasmRule rule = new WasmRule( TestClass.class );

    public RecordTest( ScriptEngine script, String method, Object[] params ) {
        super( rule, script, method, params );
    }

    @Parameters( name = "{0}-{1}" )
    public static Collection<Object[]> data() {
        ArrayList<Object[]> list = new ArrayList<>();
        for( ScriptEngine script : ScriptEngine.testEngines() ) {
            addParam( list, script, "accessor" );
            addParam( list, script, "toStringSimple" );
            addParam( list, script, "toStringAllTypes" );
            addParam( list, script, "toStringNull" );
            addParam( list, script, "toStringEmpty" );
            addParam( list, script, "toStringLocal" );
            addParam( list, script, "toStringNested" );
            addParam( list, script, "toStringVirtual" );
            addParam( list, script, "hashCodeSimple" );
            addParam( list, script, "hashCodeAllTypes" );
            addParam( list, script, "hashCodeNull" );
            addParam( list, script, "hashCodeEmpty" );
            addParam( list, script, "equalsSimple" );
            addParam( list, script, "equalsAllTypes" );
            addParam( list, script, "equalsFloatingPoint" );
            addParam( list, script, "equalsEmpty" );
            addParam( list, script, "compactConstructor" );
            addParam( list, script, "customMethods" );
            addParam( list, script, "mapKey" );
            addParam( list, script, "isRecord" );
        }
        rule.setTestParameters( list );
        return list;
    }

    static class TestClass {

        record Point( int x, int y ) {
        }

        record Empty() {
        }

        record AllTypes( boolean z, byte b, char c, short s, int i, long l, float f, double d, String str, Object obj ) {
        }

        record Floating( float f, double d ) {
        }

        record Line<T>( T start, T end ) {
        }

        record Range( int min, int max ) implements Comparable<Range> {

            static int count;

            Range {
                if( min > max ) {
                    int temp = min;
                    min = max;
                    max = temp;
                }
                count++;
            }

            Range( int max ) {
                this( 0, max );
            }

            int length() {
                return max - min;
            }

            @Override
            public int compareTo( Range other ) {
                return Integer.compare( length(), other.length() );
            }

            @Override
            public String toString() {
                return min + ".." + max;
            }
        }

        private static AllTypes createAllTypes( int i ) {
            return new AllTypes( true, (byte)-2, 'c', (short)-4, i, 1234567890123L, 1.5F, -2.25, "abc", new Point( 7, i ) );
        }

        private static int bit( int value, boolean bit ) {
            return (value << 1) | (bit ? 1 : 0);
        }

        @Export
        static int accessor() {
            Point p = new Point( 13, 42 );
            return p.x() * 100 + p.y;
        }

        @Export
        static String toStringSimple() {
            return new Point( 13, -42 ).toString();
        }

        @Export
        static String toStringAllTypes() {
            return createAllTypes( 5 ).toString();
        }

        @Export
        static String toStringNull() {
            return new Line<>( null, "end" ).toString();
        }

        @Export
        static String toStringEmpty() {
            return new Empty().toString();
        }

        @Export
        static String toStringLocal() {
            record Local( String name ) {
            }
            return new Local( "foo" ).toString();
        }

        @Export
        static String toStringNested() {
            return new Line<>( new Point( 1, 2 ), new Point( 3, 4 ) ).toString();
        }

        @Export
        static String toStringVirtual() {
            Object[] data = { new Point( 1, 2 ), new Empty(), new Range( 5 ) };
            String result = "";
            for( Object obj : data ) {
                result += obj;
            }
            return result;
        }

        @Export
        static int hashCodeSimple() {
            return new Point( 13, 42 ).hashCode();
        }

        @Export
        static int hashCodeAllTypes() {
            return createAllTypes( 5 ).hashCode();
        }

        @Export
        static int hashCodeNull() {
            return new Line<>( null, "end" ).hashCode();
        }

        @Export
        static int hashCodeEmpty() {
            return new Empty().hashCode();
        }

        @Export
        static int equalsSimple() {
            Point p = new Point( 1, 2 );
            int result = bit( 1, p.equals( p ) );
            result = bit( result, p.equals( new Point( 1, 2 ) ) );
            result = bit( result, p.equals( new Point( 1, 3 ) ) );
            result = bit( result, p.equals( new Point( 2, 2 ) ) );
            result = bit( result, p.equals( null ) );
            result = bit( result, p.equals( "foo" ) );
            result = bit( result, p.equals( new Empty() ) );
            return result;
        }

        @Export
        static int equalsAllTypes() {
            AllTypes a = createAllTypes( 5 );
            int result = bit( 1, a.equals( createAllTypes( 5 ) ) );
            result = bit( result, a.equals( createAllTypes( 6 ) ) );
            result = bit( result, a.equals( new AllTypes( a.z, a.b, a.c, a.s, a.i, a.l, a.f, a.d, a.str, a.obj ) ) );
            result = bit( result, a.equals( new AllTypes( !a.z, a.b, a.c, a.s, a.i, a.l, a.f, a.d, a.str, a.obj ) ) );
            result = bit( result, a.equals( new AllTypes( a.z, (byte)1, a.c, a.s, a.i, a.l, a.f, a.d, a.str, a.obj ) ) );
            result = bit( result, a.equals( new AllTypes( a.z, a.b, 'x', a.s, a.i, a.l, a.f, a.d, a.str, a.obj ) ) );
            result = bit( result, a.equals( new AllTypes( a.z, a.b, a.c, (short)1, a.i, a.l, a.f, a.d, a.str, a.obj ) ) );
            result = bit( result, a.equals( new AllTypes( a.z, a.b, a.c, a.s, a.i, 1, a.f, a.d, a.str, a.obj ) ) );
            result = bit( result, a.equals( new AllTypes( a.z, a.b, a.c, a.s, a.i, a.l, 1, a.d, a.str, a.obj ) ) );
            result = bit( result, a.equals( new AllTypes( a.z, a.b, a.c, a.s, a.i, a.l, a.f, 1, a.str, a.obj ) ) );
            result = bit( result, a.equals( new AllTypes( a.z, a.b, a.c, a.s, a.i, a.l, a.f, a.d, "x", a.obj ) ) );
            result = bit( result, a.equals( new AllTypes( a.z, a.b, a.c, a.s, a.i, a.l, a.f, a.d, a.str, null ) ) );
            return result;
        }

        @Export
        static int equalsFloatingPoint() {
            // the behavior is different to the operator ==
            int result = bit( 1, new Floating( 0.0F, -0.0 ).equals( new Floating( 0.0F, -0.0 ) ) );
            result = bit( result, new Floating( 0.0F, 0 ).equals( new Floating( -0.0F, 0 ) ) );
            result = bit( result, new Floating( 0, 0.0 ).equals( new Floating( 0, -0.0 ) ) );
            result = bit( result, new Floating( Float.NaN, Double.NaN ).equals( new Floating( Float.NaN, Double.NaN ) ) );
            result = bit( result, new Floating( Float.NaN, 0 ).equals( new Floating( 1, 0 ) ) );
            result = bit( result, new Floating( 0, 1 ).equals( new Floating( 0, Double.NaN ) ) );
            return result;
        }

        @Export
        static int equalsEmpty() {
            return bit( bit( 1, new Empty().equals( new Empty() ) ), new Empty().equals( null ) );
        }

        @Export
        static int compactConstructor() {
            Range.count = 0;
            Range range = new Range( 42, 13 );
            return range.min * 10000 + range.max() * 100 + new Range( 7 ).length() * 10 + Range.count;
        }

        @Export
        static String customMethods() {
            Range a = new Range( 1, 5 );
            Range b = new Range( 3 );
            return a + " " + b + " " + a.compareTo( b );
        }

        @Export
        static String mapKey() {
            HashMap<Point, String> map = new HashMap<>();
            map.put( new Point( 1, 2 ), "a" );
            map.put( new Point( 2, 1 ), "b" );
            map.put( new Point( 1, 2 ), "c" );
            return map.size() + map.get( new Point( 1, 2 ) ) + map.get( new Point( 2, 1 ) ) + map.get( new Point( 2, 2 ) );
        }

        @Export
        static int isRecord() {
            Object point = new Point( 1, 2 );
            return bit( bit( 1, point.getClass().isRecord() ), "".getClass().isRecord() );
        }
    }
}
