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

import module java.base;

import org.junit.ClassRule;
import org.junit.runners.Parameterized.Parameters;

import de.inetsoftware.jwebassembly.JWebAssembly;
import de.inetsoftware.jwebassembly.ScriptEngine;
import de.inetsoftware.jwebassembly.WasmRule;
import de.inetsoftware.jwebassembly.api.annotation.Export;

/**
 * Tests for the language features and the API between Java 22 and Java 25.
 *
 * @author Volker Berlin
 */
public class Java25Test extends AbstractBaseTest {

    @ClassRule
    public static WasmRule rule = new WasmRule( TestClass.class );

    public Java25Test( ScriptEngine script, String method, Object[] params ) {
        super( rule, script, method, params );
    }

    @Parameters( name = "{0}-{1}" )
    public static Collection<Object[]> data() {
        ArrayList<Object[]> list = new ArrayList<>();
        for( ScriptEngine script : ScriptEngine.testEngines() ) {
            addParam( list, script, "unnamedVariables" );
            addParam( list, script, "unnamedPatterns" );
            addParam( list, script, "unnamedPatternSwitch" );
            addParam( list, script, "unnamedMatchException" );
            addParam( list, script, "primitiveComponents" );
            addParam( list, script, "constructorPrologue" );
            addParam( list, script, "constructorPrologueCheck" );
            addParam( list, script, "constructorPrologueInner" );
            addParam( list, script, "gathererWindow" );
            addParam( list, script, "gathererScan" );
            addParam( list, script, "gathererCustom" );
            addParam( list, script, "scopedValue" );
            addParam( list, script, "scopedValueException" );
            addParam( list, script, "getChars" );
            addParam( list, script, "mathMethods" );
            addParam( list, script, "instantUntil" );
            addParam( list, script, "collections" );
            addParam( list, script, "numberFormat" );
            addParam( list, script, "parseNumbers" );
            addParam( list, script, "descriptorString" );
        }
        rule.setTestParameters( list );
        rule.setProperty( JWebAssembly.WASM_USE_EH, "true" ); // for the MatchException
        return list;
    }

    static class TestClass {

        sealed interface Shape permits Circle, Rectangle, Line {
        }

        record Circle( int radius ) implements Shape {
        }

        record Rectangle( Point a, Point b ) implements Shape {
        }

        record Line( Point a, Point b ) implements Shape {
        }

        record Point( int x, int y ) {
        }

        record Positive( int value, String name ) {
            public int value() {
                if( value < 0 ) {
                    throw new IllegalStateException( "negative" );
                }
                return value;
            }
        }

        @Export
        static int unnamedVariables() {
            int count = 0;
            for( String _ : List.of( "a", "b", "c" ) ) {
                count++;
            }
            for( int i = 0, _ = 5; i < 2; i++ ) {
                count += 10;
            }
            try {
                count += Integer.parseInt( "x" );
            } catch( NumberFormatException _ ) {
                count += 100;
            }
            var _ = new Point( 1, 2 );
            BiFunction<Integer, Integer, Integer> second = ( _, b ) -> b * 1000;
            return count + second.apply( 7, 3 );
        }

        @Export
        static int unnamedPatterns() {
            Object obj = new Rectangle( new Point( 1, 2 ), new Point( 3, 4 ) );
            int result = 0;
            if( obj instanceof Rectangle( Point( int x, _ ), _ ) ) {
                result += x;
            }
            if( obj instanceof Rectangle( _, Point( _, int y ) ) ) {
                result += y * 10;
            }
            if( obj instanceof Rectangle _ ) {
                result += 500;
            }
            return result;
        }

        private static String shape( Shape shape ) {
            return switch( shape ) {
                case Circle( _ ) -> "circle";
                case Rectangle( Point( var x, _ ), _ ) when x > 5 -> "right";
                case Rectangle _, Line _ -> "points";
            };
        }

        @Export
        static String unnamedPatternSwitch() {
            Point p = new Point( 1, 2 );
            return shape( new Circle( 1 ) ) + "," + shape( new Rectangle( new Point( 6, 1 ), p ) ) + "," + shape( new Rectangle( p, p ) ) + "," + shape( new Line( p, null ) );
        }

        @Export
        static String unnamedMatchException() {
            String result = "";
            for( int i = 1; i > -2; i -= 2 ) {
                Object obj = new Positive( i, "name" );
                try {
                    if( obj instanceof Positive( _, String name ) ) { // the accessor of the unnamed component is called
                        result += name;
                    }
                } catch( MatchException _ ) {
                    result += ",failed1";
                }
                try {
                    if( obj instanceof Positive( int value, _ ) ) {
                        result += value;
                    }
                } catch( MatchException _ ) {
                    result += ",failed2";
                }
            }
            return result;
        }

        record Primitives( boolean z, byte b, char c, short s, long j, float f, double d ) {
        }

        private static String primitives( Object obj ) {
            return switch( obj ) {
                case Primitives( boolean z, _, _, _, long j, _, _ ) when z && j > 5 -> "long" + j;
                case Primitives( _, byte b, char c, short s, _, _, _ ) when b > 5 -> "byte" + b + c + s;
                case Primitives( _, _, _, _, _, float f, double d ) -> "float" + (f + d);
                default -> "other";
            };
        }

        @Export
        static String primitiveComponents() {
            return primitives( new Primitives( true, (byte)1, 'a', (short)2, 1L << 40, 1.5F, 2.25 ) ) + "," + primitives( new Primitives( false, (byte)7, 'b', (short)-3, 9, 1.5F, 2.25 ) ) + ","
                            + primitives( new Primitives( true, (byte)-1, 'c', (short)4, 5, 1.5F, 2.25 ) ) + "," + primitives( "" );
        }

        static class Base {
            final String text;

            Base( int value ) {
                text = describe() + value;
            }

            String describe() {
                return "base";
            }
        }

        static class Derived extends Base {
            private final String name;

            private final int    size;

            Derived( String name ) {
                if( name.isEmpty() ) {
                    throw new IllegalArgumentException( "empty" );
                }
                this.name = name;
                int length = 0;
                for( int i = 0; i < name.length(); i++ ) {
                    if( name.charAt( i ) != ' ' ) {
                        length++;
                    }
                }
                this.size = length;
                super( length > 3 ? length * 2 : 0 );
            }

            @Override
            String describe() { // called from the super constructor
                return name + size + ':';
            }
        }

        @Export
        static String constructorPrologue() {
            return new Derived( "a bc" ).text + "," + new Derived( "abcd" ).text;
        }

        @Export
        static String constructorPrologueCheck() {
            try {
                return new Derived( "" ).text;
            } catch( IllegalArgumentException ex ) {
                return ex.getMessage();
            }
        }

        static class Outer {
            int factor = 3;

            class Inner extends Base {
                final int value;

                Inner( int value ) {
                    int product = value * factor;
                    this.value = product;
                    super( product + 1 );
                }

                @Override
                String describe() {
                    return "inner" + value + "/";
                }
            }
        }

        @Export
        static String constructorPrologueInner() {
            Outer outer = new Outer();
            return outer.new Inner( 5 ).text;
        }

        @Export
        static String gathererWindow() {
            return Stream.of( 1, 2, 3, 4, 5 ).gather( Gatherers.windowFixed( 2 ) ).toList() + "|" + Stream.of( 1, 2, 3, 4 ).gather( Gatherers.windowSliding( 3 ) ).toList();
        }

        @Export
        static String gathererScan() {
            return Stream.of( 1, 2, 3, 4 ).gather( Gatherers.scan( () -> 0, ( Integer a, Integer b ) -> a + b ) ).map( i -> i * 2 ).toList() + "|"
                            + Stream.of( "a", "b", "c" ).gather( Gatherers.fold( () -> "", ( String a, String b ) -> a + b ) ).findFirst().get();
        }

        @Export
        static int gathererCustom() {
            // the gatherer stops the stream
            Gatherer<Integer, ?, Integer> limit = Gatherer.of( ( _, i, downstream ) -> i < 4 && downstream.push( i * i ) );
            return Stream.iterate( 1, i -> i + 1 ).gather( limit ).mapToInt( i -> i ).sum();
        }

        private static final ScopedValue<String> SCOPED = ScopedValue.newInstance();

        @Export
        static String scopedValue() {
            String result = SCOPED.isBound() + ",";
            result += ScopedValue.where( SCOPED, "a" ).call( () -> {
                String outer = SCOPED.get();
                String inner = ScopedValue.where( SCOPED, "b" ).call( () -> SCOPED.get() );
                return outer + inner + SCOPED.get();
            } );
            return result + "," + SCOPED.orElse( "none" );
        }

        @Export
        static String scopedValueException() {
            String result = "";
            try {
                ScopedValue.where( SCOPED, "a" ).run( () -> {
                    throw new IllegalStateException( SCOPED.get() );
                } );
            } catch( IllegalStateException ex ) {
                result += ex.getMessage();
            }
            try {
                result += SCOPED.get();
            } catch( NoSuchElementException _ ) {
                result += ",unbound";
            }
            return result;
        }

        @Export
        static String getChars() {
            char[] chars = new char[6];
            Arrays.fill( chars, '-' );
            CharSequence seq = new StringBuilder( "abcdef" );
            seq.getChars( 1, 3, chars, 0 );
            seq = "xyz";
            seq.getChars( 0, 2, chars, 3 );
            return new String( chars );
        }

        @Export
        static String mathMethods() {
            String result = Math.powExact( 3, 4 ) + "," + Math.unsignedMultiplyExact( 6, 7 ) + "," + Math.unsignedPowExact( 2L, 40 );
            try {
                result += Math.powExact( 10, 10 );
            } catch( ArithmeticException _ ) {
                result += ",overflow";
            }
            return result;
        }

        @Export
        static String instantUntil() {
            return Instant.ofEpochSecond( 100 ).until( Instant.ofEpochSecond( 3800, 500_000_000 ) ).toString();
        }

        @Export
        static String collections() {
            Map<String, Integer> map = new HashMap<>();
            TreeMap<Integer, String> tree = new TreeMap<>();
            for( int i = 0; i < 20; i++ ) {
                map.merge( "k" + i % 3, i, Integer::sum );
                tree.put( 20 - i, "v" + i );
            }
            PriorityQueue<Integer> queue = new PriorityQueue<>( List.of( 5, 1, 3 ) );
            ArrayDeque<String> deque = new ArrayDeque<>( List.of( "x" ) );
            deque.push( "y" );
            BitSet bits = new BitSet();
            bits.set( 3, 6 );
            return map.get( "k1" ) + tree.firstEntry().getValue() + tree.headMap( 3 ).size() + queue.poll() + deque + bits + new StringJoiner( "+", "[", "]" ).add( "a" ).add( "b" );
        }

        @Export
        static String numberFormat() {
            // the digits are written with DecimalDigits since Java 25
            return Integer.MIN_VALUE + "|" + Integer.toString( 1234567 ) + "|" + Long.MIN_VALUE + "|" + Long.toString( 98765432101L ) + "|" + new StringBuilder( "€" ).append( -120 ).append( 34567890123L ) + "|"
                            + Integer.toHexString( -2 );
        }

        private static String parse( String str, int radix ) {
            String result;
            try {
                result = "" + Integer.parseInt( str, radix );
            } catch( NumberFormatException ex ) {
                result = ex.getMessage();
            }
            try {
                return result + "/" + Long.parseLong( str, radix );
            } catch( NumberFormatException ex ) {
                return result + "/" + ex.getMessage();
            }
        }

        @Export
        static String parseNumbers() {
            String[] values = { "0", "-0", "+42", "-7f", "2147483647", "2147483648", "-2147483648", "-2147483649", "9223372036854775807", "9223372036854775808", "-9223372036854775808",
                            "-9223372036854775809", "99999999999999999999", "", "-", "+", "1 ", "1-", null };
            String result = "";
            for( String value : values ) {
                result += parse( value, 10 ) + "\n" + parse( value, 16 ) + "\n";
            }
            return result + parse( "zZ", 36 ) + "\n" + parse( "-1010", 2 ) + "\n" + parse( "1", 1 ) + "\n" + parse( "1", 37 );
        }

        @Export
        static String descriptorString() {
            return int.class.descriptorString() + boolean.class.descriptorString() + long.class.descriptorString() + void.class.descriptorString() + int[].class.descriptorString()
                            + String.class.descriptorString() + String[][].class.descriptorString();
        }
    }
}
