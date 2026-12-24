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

import java.lang.ref.PhantomReference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.StringJoiner;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.ClassRule;
import org.junit.runners.Parameterized.Parameters;

import de.inetsoftware.jwebassembly.ScriptEngine;
import de.inetsoftware.jwebassembly.WasmRule;
import de.inetsoftware.jwebassembly.api.annotation.Export;

/**
 * Tests for the language features and the API between Java 12 and Java 17. Records are tested in RecordTest.
 *
 * @author Volker Berlin
 */
public class Java17Test extends AbstractBaseTest {

    @ClassRule
    public static WasmRule rule = new WasmRule( TestClass.class );

    public Java17Test( ScriptEngine script, String method, Object[] params ) {
        super( rule, script, method, params );
    }

    @Parameters( name = "{0}-{1}" )
    public static Collection<Object[]> data() {
        ArrayList<Object[]> list = new ArrayList<>();
        for( ScriptEngine script : ScriptEngine.testEngines() ) {
            addParam( list, script, "switchInt" );
            addParam( list, script, "switchYield" );
            addParam( list, script, "switchString" );
            addParam( list, script, "switchEnum" );
            addParam( list, script, "switchAsParameter" );
            addParam( list, script, "switchNested" );
            addParam( list, script, "switchReference" );
            addParam( list, script, "switchDefaultThrow" );
            addParam( list, script, "switchDefaultThrowPrimitive" );
            addParam( list, script, "switchInIfElse" );
            addParam( list, script, "textBlock" );
            addParam( list, script, "patternInstanceof" );
            addParam( list, script, "patternInstanceofScope" );
            addParam( list, script, "sealedClasses" );
            addParam( list, script, "localTypes" );
            addParam( list, script, "privateInterfaceMethod" );
            addParam( list, script, "stringMethods" );
            addParam( list, script, "stringTransform" );
            addParam( list, script, "streamToList" );
            addParam( list, script, "streamCollect" );
            addParam( list, script, "stringJoiner" );
            addParam( list, script, "bufferPut" );
            addParam( list, script, "charsetEncoding" );
            addParam( list, script, "nullPointerException" );
            addParam( list, script, "weakReference" );
            addParam( list, script, "phantomReference" );
            addParam( list, script, "reentrantLock" );
        }
        rule.setTestParameters( list );
        return list;
    }

    static class TestClass {

        enum Day {
            MONDAY, TUESDAY, SATURDAY, SUNDAY
        }

        sealed interface Shape permits Circle, Square, Polygon {
            double area();
        }

        record Circle( double radius ) implements Shape {
            @Override
            public double area() {
                return 3 * radius * radius;
            }
        }

        static final class Square implements Shape {
            private final double size;

            Square( double size ) {
                this.size = size;
            }

            @Override
            public double area() {
                return size * size;
            }
        }

        static non-sealed class Polygon implements Shape {
            @Override
            public double area() {
                return 0.5;
            }
        }

        interface Greeting {
            private String prefix() {
                return "Hello ";
            }

            default String greet( String name ) {
                java.util.function.Supplier<String> supplier = this::prefix;
                return supplier.get() + prefix() + name;
            }
        }

        private static int intSwitch( int value ) {
            return switch( value ) {
                case 1, 2, 3 -> 10;
                case 4 -> 20;
                default -> -1;
            };
        }

        @Export
        static int switchInt() {
            return intSwitch( 2 ) * 10000 + intSwitch( 4 ) * 100 + intSwitch( 5 );
        }

        private static int yieldSwitch( int value ) {
            int result = switch( value ) {
                case 1:
                    yield 5;
                case 2: {
                    int sum = 0;
                    for( int i = 0; i < 4; i++ ) {
                        sum += i;
                    }
                    yield sum;
                }
                default:
                    if( value > 100 ) {
                        yield 7;
                    }
                    yield 8;
            };
            return result;
        }

        @Export
        static int switchYield() {
            return yieldSwitch( 1 ) * 1000 + yieldSwitch( 2 ) * 100 + yieldSwitch( 101 ) * 10 + yieldSwitch( 3 );
        }

        private static int stringSwitch( String str ) {
            return switch( str ) {
                case "one" -> 1;
                case "two", "zwei" -> 2;
                default -> str.length();
            };
        }

        @Export
        static int switchString() {
            return stringSwitch( "one" ) * 1000 + stringSwitch( "zwei" ) * 100 + stringSwitch( "two" ) * 10 + stringSwitch( "fourth" );
        }

        private static String enumSwitch( Day day ) {
            // without a default the compiler add an IncompatibleClassChangeError
            return switch( day ) {
                case MONDAY, TUESDAY -> "work";
                case SATURDAY -> "party";
                case SUNDAY -> "relax";
            };
        }

        @Export
        static String switchEnum() {
            String result = "";
            for( Day day : Day.values() ) {
                result += enumSwitch( day ) + ' ';
            }
            return result;
        }

        private static int sum( int a, int b, int c ) {
            return a * 100 + b * 10 + c;
        }

        private static int parameterSwitch( int value ) {
            // there are values on the stack before the switch
            return sum( value, switch( value ) {
                case 1 -> 4;
                case 2 -> 5;
                default -> 6;
            }, value + 1 );
        }

        @Export
        static int switchAsParameter() {
            return parameterSwitch( 1 ) * 1000 + parameterSwitch( 3 );
        }

        private static int nestedSwitch( int a, int b ) {
            return switch( a ) {
                case 1 -> switch( b ) {
                    case 1 -> 11;
                    case 2 -> 12;
                    default -> 13;
                };
                case 2 -> b > 1 ? 21 : 22;
                default -> 31;
            };
        }

        @Export
        static int switchNested() {
            return ((nestedSwitch( 1, 2 ) * 100 + nestedSwitch( 1, 5 )) * 100 + nestedSwitch( 2, 2 )) * 100 + nestedSwitch( 3, 1 );
        }

        private static Object referenceSwitch( int value ) {
            return switch( value ) {
                case 1 -> "text";
                case 2 -> Integer.valueOf( 42 );
                case 3 -> new Circle( 1 );
                default -> null;
            };
        }

        @Export
        static String switchReference() {
            return referenceSwitch( 1 ) + "," + referenceSwitch( 2 ) + "," + referenceSwitch( 3 ) + "," + referenceSwitch( 4 );
        }

        private static Object switchDefaultThrow( char c ) {
            return switch( c ) {
                case ' ' -> "blank";
                case '#' -> Integer.valueOf( 5 );
                case '+' -> new StringBuilder( "plus" );
                case '-' -> "minus";
                default -> throw new IllegalArgumentException( String.valueOf( c ) );
            };
        }

        @Export
        static String switchDefaultThrow() {
            return "" + switchDefaultThrow( ' ' ) + switchDefaultThrow( '#' ) + switchDefaultThrow( '+' ) + switchDefaultThrow( '-' );
        }

        private static long switchDefaultThrowPrimitive( int value ) {
            return 3 * switch( value ) {
                case 1 -> 5L;
                case 1000 -> value + 1L;
                default -> {
                    if( value < 0 ) {
                        throw new IllegalArgumentException();
                    } else {
                        throw new IllegalStateException();
                    }
                }
            };
        }

        @Export
        static double switchDefaultThrowPrimitive() {
            return switchDefaultThrowPrimitive( 1 ) + switchDefaultThrowPrimitive( 1000 );
        }

        private static int switchInIfElse( int x, int ch ) {
            int result;
            if( x == 1 ) {
                switch( ch ) {
                    case 58 -> {
                        result = 1;
                    }
                    case 61, 33 -> {
                        result = 2;
                        if( ch == 61 ) {
                            result = 3;
                        } else {
                            result = 4;
                        }
                    }
                    case 62 -> result = 5;
                    case 60 -> {
                        ch = x + 1;
                        if( ch != 61 && ch != 33 ) {
                            result = 6;
                            break;
                        }
                        result = 7;
                    }
                    case 36, 64 -> throw new IllegalArgumentException();
                    default -> {
                        if( ch == 0 ) {
                            return 10;
                        }
                        result = 11;
                    }
                }
            } else {
                result = 12;
            }
            return result;
        }

        @Export
        static int switchInIfElse() {
            int hash = 0;
            for( int x = 0; x < 3; x++ ) {
                for( int ch = 0; ch < 70; ch++ ) {
                    if( ch != 36 && ch != 64 ) {
                        hash = hash * 31 + switchInIfElse( x, ch );
                    }
                }
            }
            return hash;
        }

        @Export
        static String textBlock() {
            return """
                            <html>
                              "quoted" \
                            joined\s
                            </html>
                            """;
        }

        private static String describe( Object obj ) {
            if( obj instanceof String s && s.length() > 2 ) {
                return "String " + s.length();
            }
            if( obj instanceof Integer i ) {
                return "Integer " + (i + 1);
            }
            if( obj instanceof int[] array ) {
                return "array " + array.length;
            }
            return "other";
        }

        @Export
        static String patternInstanceof() {
            return describe( "abc" ) + ", " + describe( "a" ) + ", " + describe( 41 ) + ", " + describe( new int[5] ) + ", " + describe( null );
        }

        private static int patternScope( Object obj ) {
            if( !(obj instanceof String s) ) {
                return -1;
            }
            return s.length();
        }

        @Export
        static int patternInstanceofScope() {
            return patternScope( "abcd" ) * 10 + patternScope( 5 );
        }

        @Export
        static double sealedClasses() {
            Shape[] shapes = { new Circle( 2 ), new Square( 3 ), new Polygon() };
            double sum = 0;
            for( Shape shape : shapes ) {
                sum += shape.area();
            }
            return sum;
        }

        @Export
        static String localTypes() {
            enum Color {
                RED, GREEN
            }
            interface Named {
                String name();
            }
            record Item( String name, Color color ) implements Named {
            }
            Named named = new Item( "foo", Color.GREEN );
            return named.name() + named + Color.valueOf( "RED" ).ordinal();
        }

        @Export
        static String privateInterfaceMethod() {
            return new Greeting() {
            }.greet( "World" );
        }

        @Export
        static String stringMethods() {
            return "[" + " a ".strip() + "|" + "ab".repeat( 2 ) + "|" + "  ".isBlank() + "|" + "x\ny".indent( 2 ) + "|" + "  a\n b".stripIndent() + "|"
                            + "a\\tb".translateEscapes() + "|" + "x".concat( "ä€" ) + "]";
        }

        @Export
        static int stringTransform() {
            return "abc".transform( s -> s.length() * 7 );
        }

        @Export
        static String streamToList() {
            List<String> list = Stream.of( "a", "bb", "ccc" ).filter( s -> s.length() > 1 ).map( s -> s + s.length() ).toList();
            return list.size() + list.get( 0 ) + list.get( 1 );
        }

        @Export
        static String streamCollect() {
            List<Integer> list = List.of( 3, 1, 2 );
            return list.stream().map( i -> i * 2 ).sorted().map( String::valueOf ).collect( Collectors.joining( ",", "[", "]" ) ) + list.stream().mapToInt( i -> i ).sum();
        }

        @Export
        static String stringJoiner() {
            StringJoiner joiner = new StringJoiner( ", ", "{", "}" );
            joiner.setEmptyValue( "empty" );
            String result = joiner.toString();
            joiner.add( "a" ).add( "ä€" ).merge( new StringJoiner( "-" ).add( "x" ).add( "y" ) );
            return result + joiner + joiner.length() + String.join( "|", "1", "2", "3" ) + String.join( ";", List.of( "4", "5" ) );
        }

        @Export
        static String bufferPut() {
            CharBuffer chars = CharBuffer.allocate( 10 );
            chars.put( CharBuffer.wrap( "abc".toCharArray() ) ).put( CharBuffer.wrap( "def" ) ).put( "ghi" );
            chars.flip();
            ByteBuffer bytes = ByteBuffer.allocate( 5 );
            bytes.put( (byte)1 ).put( ByteBuffer.wrap( new byte[] { 2, 3, 4 } ) );
            // source and target are the same array
            ByteBuffer source = bytes.duplicate();
            source.position( 0 ).limit( 3 );
            bytes.position( 1 );
            bytes.put( source );
            IntBuffer ints = IntBuffer.allocate( 3 );
            ints.put( IntBuffer.wrap( new int[] { 100000, 7 } ) );
            return chars.toString() + bytes.get( 0 ) + bytes.get( 1 ) + bytes.get( 2 ) + bytes.get( 3 ) + ints.get( 0 ) + ints.get( 1 );
        }

        @Export
        static String charsetEncoding() {
            byte[] bytes = "aä€".getBytes( StandardCharsets.UTF_8 );
            CharBuffer chars = StandardCharsets.UTF_8.decode( ByteBuffer.wrap( bytes ) );
            ByteBuffer encoded = StandardCharsets.UTF_8.encode( "xyzö" );
            return bytes.length + chars.toString() + encoded.remaining() + new String( bytes, StandardCharsets.UTF_8 );
        }

        @Export
        static String nullPointerException() {
            return new NullPointerException().getMessage() + new NullPointerException( "foo" ).getMessage();
        }

        @Export
        static int weakReference() {
            Object obj = new Object();
            WeakReference<Object> ref = new WeakReference<>( obj );
            int result = ref.refersTo( obj ) ? 1 : 0;
            result += ref.refersTo( null ) ? 10 : 0;
            ref.clear();
            result += ref.refersTo( null ) ? 100 : 0;
            result += ref.get() == null ? 1000 : 0;
            return result;
        }

        @Export
        static int phantomReference() {
            Object obj = new Object();
            PhantomReference<Object> ref = new PhantomReference<>( obj, new ReferenceQueue<>() );
            int result = ref.refersTo( obj ) ? 1 : 0;
            result += ref.get() == null ? 10 : 0;
            ref.clear();
            result += ref.refersTo( obj ) ? 100 : 0;
            return result;
        }

        @Export
        static int reentrantLock() {
            ReentrantLock lock = new ReentrantLock();
            int result = lock.isLocked() ? 1 : 0;
            lock.lock();
            lock.lock();
            result += lock.getHoldCount() * 10;
            lock.unlock();
            result += lock.isLocked() ? 100 : 0;
            lock.unlock();
            result += lock.isLocked() ? 1000 : 0;
            result += lock.tryLock() ? 10000 : 0;
            return result;
        }
    }
}
