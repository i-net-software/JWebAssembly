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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;

import org.junit.ClassRule;
import org.junit.runners.Parameterized.Parameters;

import de.inetsoftware.jwebassembly.JWebAssembly;
import de.inetsoftware.jwebassembly.ScriptEngine;
import de.inetsoftware.jwebassembly.WasmRule;
import de.inetsoftware.jwebassembly.api.annotation.Export;

/**
 * Tests for the language features and the API between Java 18 and Java 21.
 *
 * @author Volker Berlin
 */
public class Java21Test extends AbstractBaseTest {

    @ClassRule
    public static WasmRule rule = new WasmRule( TestClass.class );

    public Java21Test( ScriptEngine script, String method, Object[] params ) {
        super( rule, script, method, params );
    }

    @Parameters( name = "{0}-{1}" )
    public static Collection<Object[]> data() {
        ArrayList<Object[]> list = new ArrayList<>();
        for( ScriptEngine script : ScriptEngine.testEngines() ) {
            addParam( list, script, "typeSwitch" );
            addParam( list, script, "typeSwitchStatement" );
            addParam( list, script, "guardedSwitch" );
            addParam( list, script, "nullLabel" );
            addParam( list, script, "nullDefaultLabel" );
            addParam( list, script, "sealedSwitch" );
            addParam( list, script, "stringPatternSwitch" );
            addParam( list, script, "integerPatternSwitch" );
            addParam( list, script, "characterPatternSwitch" );
            addParam( list, script, "enumPatternSwitch" );
            addParam( list, script, "qualifiedEnumSwitch" );
            addParam( list, script, "enumExhaustiveSwitch" );
            addParam( list, script, "arrayPatternSwitch" );
            addParam( list, script, "switchInLoop" );
            addParam( list, script, "recordPattern" );
            addParam( list, script, "nestedRecordPattern" );
            addParam( list, script, "recordPatternSwitch" );
            addParam( list, script, "genericRecordPattern" );
            addParam( list, script, "matchException" );
            addParam( list, script, "matchExceptionInSwitch" );
            addParam( list, script, "recordPatternInTry" );
            addParam( list, script, "recordPatternInLambda" );
            addParam( list, script, "sequencedList" );
            addParam( list, script, "sequencedMap" );
            addParam( list, script, "sequencedSet" );
            addParam( list, script, "stringMethods" );
            addParam( list, script, "stringBuilderRepeat" );
            addParam( list, script, "mathMethods" );
            addParam( list, script, "dataStreams" );
            addParam( list, script, "atomics" );
            addParam( list, script, "floatToString" );
        }
        rule.setTestParameters( list );
        rule.setProperty( JWebAssembly.WASM_USE_EH, "true" ); // for the MatchException
        return list;
    }

    static class TestClass {

        enum Day {
            MONDAY, SATURDAY, SUNDAY {
                @Override
                String extra() {
                    return "!";
                }
            };

            String extra() {
                return "";
            }
        }

        sealed interface Shape permits Circle, Rectangle, Unit, Color {
        }

        record Circle( double radius ) implements Shape {
        }

        record Rectangle( Point a, Point b ) implements Shape {
        }

        record Point( int x, int y ) {
        }

        static final class Unit implements Shape {
        }

        enum Color implements Shape {
            RED, GREEN
        }

        record Box<T>( T value ) {
        }

        record Positive( int value ) {
            public int value() {
                if( value < 0 ) {
                    throw new IllegalStateException( "negative" );
                }
                return value;
            }
        }

        private static String type( Object obj ) {
            return switch( obj ) {
                case Integer i -> "Integer " + (i + 1);
                case Long l -> "Long " + (l + 2);
                case String s -> "String " + s.length();
                case List<?> list -> "List " + list.size();
                case CharSequence chars -> "CharSequence " + chars.length();
                default -> "other";
            };
        }

        @Export
        static String typeSwitch() {
            return type( 5 ) + ", " + type( 5L ) + ", " + type( "abc" ) + ", " + type( List.of( 1, 2 ) ) + ", " + type( new StringBuilder( "xy" ) ) + ", " + type( 'c' );
        }

        private static int typeStatement( Object obj ) {
            int result = 0;
            switch( obj ) {
                case Integer i when i > 100:
                    result = 1;
                    break;
                case Integer i:
                    result = i;
                    break;
                case String s:
                    for( int i = 0; i < s.length(); i++ ) {
                        if( s.charAt( i ) == 'x' ) {
                            break;
                        }
                        result += 10;
                    }
                    // no break
                default:
                    result += 7;
            }
            return result;
        }

        @Export
        static int typeSwitchStatement() {
            return ((typeStatement( 200 ) * 100 + typeStatement( 42 )) * 100 + typeStatement( "abxc" )) * 100 + typeStatement( 1.5 );
        }

        private static String guarded( Object obj, int limit ) {
            return switch( obj ) {
                case String s when s.length() > limit -> "long " + s;
                case String s when s.isEmpty() || s.charAt( 0 ) == 'a' -> "a-string " + s;
                case String s -> "string " + s;
                case Integer i when i > limit && i < 100 -> "big " + i;
                case Integer i when i < 0 -> "negative " + i;
                case Number n -> "number " + n.intValue();
                default -> "other";
            };
        }

        @Export
        static String guardedSwitch() {
            return guarded( "abcdef", 3 ) + ", " + guarded( "ab", 3 ) + ", " + guarded( "", 3 ) + ", " + guarded( "b", 3 ) + ", " + guarded( 50, 3 ) + ", " + guarded( -5, 3 ) + ", "
                            + guarded( 1, 3 ) + ", " + guarded( 200, 3 ) + ", " + guarded( 7L, 3 ) + ", " + guarded( new Object(), 3 );
        }

        private static String withNull( Object obj ) {
            return switch( obj ) {
                case null -> "null";
                case String s -> s;
                default -> "other";
            };
        }

        @Export
        static String nullLabel() {
            return withNull( null ) + withNull( "a" ) + withNull( 5 );
        }

        private static int withNullDefault( String str ) {
            return switch( str ) {
                case "one" -> 1;
                case "two" -> 2;
                case null, default -> 3;
            };
        }

        @Export
        static int nullDefaultLabel() {
            return withNullDefault( "one" ) * 1000 + withNullDefault( "two" ) * 100 + withNullDefault( null ) * 10 + withNullDefault( "x" );
        }

        private static double area( Shape shape ) {
            // without a default the compiler add a MatchException
            return switch( shape ) {
                case Circle c -> 3 * c.radius() * c.radius();
                case Rectangle r -> (r.b().x() - r.a().x()) * (r.b().y() - r.a().y());
                case Unit u -> 1;
                case Color c -> c.ordinal() * 1000;
            };
        }

        @Export
        static double sealedSwitch() {
            return area( new Circle( 2 ) ) + area( new Rectangle( new Point( 10, 20 ), new Point( 30, 25 ) ) ) + area( new Unit() ) + area( Color.GREEN );
        }

        private static String stringPattern( String str ) {
            return switch( str ) {
                case "yes", "YES" -> "1";
                case "no" -> "2";
                case String s when s.length() == 1 && (s.equals( "y" ) || s.equals( "Y" )) -> "3";
                case "n" -> "4";
                case String s -> s + "?";
            };
        }

        @Export
        static String stringPatternSwitch() {
            return stringPattern( "yes" ) + stringPattern( "YES" ) + stringPattern( "no" ) + stringPattern( "Y" ) + stringPattern( "n" ) + stringPattern( "foo" );
        }

        private static String integerPattern( Integer value ) {
            return switch( value ) {
                case 1 -> "one";
                case Integer i when i > 1000 -> "big" + i;
                case 2, 3 -> "few";
                case -500 -> "minus";
                case Integer i -> "n" + i;
            };
        }

        @Export
        static String integerPatternSwitch() {
            return integerPattern( 1 ) + integerPattern( 5000 ) + integerPattern( 2 ) + integerPattern( 3 ) + integerPattern( -500 ) + integerPattern( 500 );
        }

        private static int characterPattern( Character value ) {
            return switch( value ) {
                case 'a' -> 1;
                case Character c when c >= '0' && c <= '9' -> 2;
                case 'b' -> 3;
                case Character c -> c;
            };
        }

        @Export
        static int characterPatternSwitch() {
            return ((characterPattern( 'a' ) * 10 + characterPattern( '5' )) * 10 + characterPattern( 'b' )) * 1000 + characterPattern( 'z' );
        }

        private static String enumPattern( Day day, boolean flag ) {
            return switch( day ) {
                case MONDAY -> "work";
                case Day d when flag -> "flag" + d.ordinal();
                case SUNDAY -> "relax" + day.extra();
                case SATURDAY -> "party";
                case null -> "null";
            };
        }

        @Export
        static String enumPatternSwitch() {
            String result = enumPattern( null, true );
            for( Day day : Day.values() ) {
                result += ' ' + enumPattern( day, false ) + ' ' + enumPattern( day, true );
            }
            return result;
        }

        private static int qualifiedEnum( Shape shape ) {
            return switch( shape ) {
                case Color.RED -> 1;
                case Color.GREEN -> 2;
                case Circle c -> 3;
                case Shape s -> 4;
            };
        }

        @Export
        static int qualifiedEnumSwitch() {
            return qualifiedEnum( Color.RED ) * 1000 + qualifiedEnum( Color.GREEN ) * 100 + qualifiedEnum( new Circle( 1 ) ) * 10 + qualifiedEnum( new Unit() );
        }

        private static int enumExhaustive( Day day ) {
            return switch( day ) {
                case MONDAY -> 1;
                case SATURDAY -> 2;
                case SUNDAY -> 3;
            };
        }

        @Export
        static int enumExhaustiveSwitch() {
            return enumExhaustive( Day.MONDAY ) * 100 + enumExhaustive( Day.SUNDAY ) * 10 + enumExhaustive( Day.SATURDAY );
        }

        private static int arrayPattern( Object obj ) {
            return switch( obj ) {
                case int[] ints -> ints.length;
                case String[] strings when strings.length > 1 -> strings[1].length();
                case Object[] objects -> objects.length * 10;
                default -> 9;
            };
        }

        @Export
        static int arrayPatternSwitch() {
            return ((arrayPattern( new int[4] ) * 100 + arrayPattern( new String[] { "a", "abc" } )) * 100 + arrayPattern( new Integer[2] )) * 10 + arrayPattern( "" );
        }

        @Export
        static String switchInLoop() {
            Object[] values = { 1, "a", 2, null, "stop", 3 };
            String result = "";
            LOOP: for( Object value : values ) {
                switch( value ) {
                    case null -> {
                        continue LOOP;
                    }
                    case String s when s.equals( "stop" ) -> {
                        break LOOP;
                    }
                    case String s -> result += s;
                    case Integer i -> {
                        if( i == 1 ) {
                            continue;
                        }
                        result += i;
                    }
                    default -> throw new IllegalStateException();
                }
                result += ';';
            }
            return result;
        }

        @Export
        static int recordPattern() {
            Object obj = new Point( 3, 4 );
            int result = 0;
            if( obj instanceof Point( int x, int y ) ) {
                result = x * 10 + y;
            }
            if( obj instanceof Point( var x, var y ) && x > 5 ) {
                result += 1000;
            }
            if( !(obj instanceof Point p) ) {
                return -1;
            }
            return result + p.x() * 100;
        }

        @Export
        static int nestedRecordPattern() {
            Object obj = new Rectangle( new Point( 1, 2 ), new Point( 3, 4 ) );
            int result = 0;
            if( obj instanceof Rectangle( Point( var x1, var y1 ), Point( int x2, int y2 ) ) ) {
                result = ((x1 * 10 + y1) * 10 + x2) * 10 + y2;
            }
            // a null component does not match a nested record pattern
            obj = new Rectangle( null, new Point( 3, 4 ) );
            if( obj instanceof Rectangle( Point( var x1, var y1 ), Point p2 ) ) {
                result += 10000;
            }
            if( obj instanceof Rectangle( var p1, Point p2 ) && p1 == null ) {
                result += 50000;
            }
            return result;
        }

        private static String recordSwitch( Object obj ) {
            return switch( obj ) {
                case Point( int x, int y ) when x == y -> "same " + x;
                case Point( int x, int y ) -> x + "/" + y;
                case Rectangle( Point( int x, int y ), Point b ) when x == 0 -> "zero " + y + b;
                case Rectangle( Point a, Point( int x, int y ) ) -> a + " to " + x + ";" + y;
                case Rectangle r -> "rectangle";
                case Circle( double r ) -> "circle " + (int)r;
                default -> "other";
            };
        }

        @Export
        static String recordPatternSwitch() {
            return recordSwitch( new Point( 1, 1 ) ) + ", " + recordSwitch( new Point( 1, 2 ) ) + ", " + recordSwitch( new Rectangle( new Point( 0, 5 ), new Point( 6, 7 ) ) ) + ", "
                            + recordSwitch( new Rectangle( new Point( 1, 5 ), new Point( 6, 7 ) ) ) + ", " + recordSwitch( new Rectangle( new Point( 1, 5 ), null ) ) + ", "
                            + recordSwitch( new Circle( 8 ) ) + ", " + recordSwitch( "" );
        }

        private static String box( Box<? extends Object> box ) {
            return switch( box ) {
                case Box<?>( String s ) -> "string " + s;
                case Box<?>( Box<?>( Integer i ) ) -> "nested " + (i + 1);
                case Box<?>( var value ) -> "value " + value;
            };
        }

        @Export
        static String genericRecordPattern() {
            return box( new Box<>( "a" ) ) + ", " + box( new Box<>( new Box<>( 41 ) ) ) + ", " + box( new Box<>( 1L ) ) + ", " + box( new Box<>( null ) );
        }

        private static int positive( Object obj ) {
            if( obj instanceof Positive( int value ) && value > 10 ) {
                return value;
            }
            return 0;
        }

        @Export
        static String matchException() {
            String result = positive( new Positive( 42 ) ) + "," + positive( new Positive( 1 ) ) + "," + positive( "" );
            try {
                result += positive( new Positive( -1 ) );
            } catch( MatchException ex ) {
                result += "," + ex.getMessage() + "," + (ex.getCause() instanceof IllegalStateException);
            }
            return result;
        }

        @Export
        static String matchExceptionInSwitch() {
            String result = "";
            for( int i = 1; i > -2; i-- ) {
                Object obj = new Box<>( new Positive( i ) );
                try {
                    result += switch( obj ) {
                        case Box<?>( Positive( int value ) ) when value > 0 -> "value " + value;
                        case Box<?>( var value ) -> "box";
                        default -> "other";
                    };
                } catch( MatchException ex ) {
                    result += ex.getCause().getMessage();
                } finally {
                    result += ";";
                }
            }
            return result;
        }

        private static StringBuilder log;

        private static void logPoint( Object obj ) {
            try {
                if( obj instanceof Point( int x, int y ) ) {
                    log.append( x ).append( '/' ).append( y );
                }
                if( obj instanceof Positive( int value ) ) {
                    log.append( value );
                }
                log.append( ' ' );
            } catch( MatchException ex ) {
                log.append( "failed " );
            }
        }

        @Export
        static String recordPatternInTry() {
            log = new StringBuilder();
            logPoint( new Point( 1, 2 ) );
            logPoint( new Positive( 3 ) );
            logPoint( new Positive( -3 ) );
            logPoint( null );
            return log.append( "end" ).toString();
        }

        @Export
        static int recordPatternInLambda() {
            ToIntFunction<Object> sum = obj -> obj instanceof Point( int x, int y ) ? x + y : -1;
            Consumer<Object> consumer = obj -> {
                if( obj instanceof Point( int x, int y ) ) {
                    log.append( x * y );
                }
            };
            log = new StringBuilder();
            consumer.accept( new Point( 3, 5 ) );
            return sum.applyAsInt( new Point( 3, 4 ) ) * 100 + sum.applyAsInt( "" ) + log.length();
        }

        @Export
        static String sequencedList() {
            ArrayList<String> list = new ArrayList<>( List.of( "a", "b", "c" ) );
            list.addFirst( "x" );
            list.addLast( "y" );
            String result = list.getFirst() + list.getLast() + list.removeLast();
            for( String str : list.reversed() ) {
                result += str;
            }
            return result + List.of( 1, 2, 3 ).reversed();
        }

        @Export
        static String sequencedMap() {
            LinkedHashMap<String, Integer> map = new LinkedHashMap<>();
            map.put( "b", 2 );
            map.putFirst( "a", 1 );
            map.putLast( "c", 3 );
            return map.firstEntry().getKey() + map.lastEntry().getValue() + map.reversed() + map.pollFirstEntry().getValue() + map.sequencedKeySet().getFirst();
        }

        @Export
        static String sequencedSet() {
            LinkedHashSet<String> set = new LinkedHashSet<>( List.of( "a", "b" ) );
            set.addFirst( "b" );
            set.addLast( "c" );
            return set.getFirst() + set.getLast() + set.reversed();
        }

        @Export
        static String stringMethods() {
            return "a,b;c".splitWithDelimiters( "[,;]", 0 ).length + "|" + "hello".indexOf( 'l', 0, 3 ) + "|" + "hello".indexOf( "lo", 1, 5 ) + "|" + Character.toString( 'x' );
        }

        @Export
        static String stringBuilderRepeat() {
            return new StringBuilder( "<" ).repeat( "ab", 3 ).repeat( '-', 2 ).append( '>' ).toString();
        }

        @Export
        static int mathMethods() {
            return Math.clamp( 500L, 1, 99 ) * 10000 + Math.ceilDiv( 7, 2 ) * 100 + Math.ceilMod( 7, 2 ) + Math.clamp( -5L, 1, 99 );
        }

        @Export
        static String dataStreams() throws IOException {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream output = new DataOutputStream( bytes );
            output.writeBoolean( true );
            output.writeShort( -2 );
            output.writeChar( 'ä' );
            output.writeInt( 0x89ABCDEF );
            output.writeLong( 0x89ABCDEF01234567L );
            output.writeFloat( -1.5F );
            output.writeDouble( 1234.5 );
            output.writeUTF( "xä€" );
            byte[] data = bytes.toByteArray();
            DataInputStream input = new DataInputStream( new ByteArrayInputStream( data ) );
            return data.length + "," + data[5] + "," + input.readBoolean() + "," + input.readShort() + "," + input.readChar() + "," + input.readInt() + "," + input.readLong() + ","
                            + input.readFloat() + "," + input.readDouble() + "," + input.readUTF();
        }

        @Export
        static int atomics() {
            AtomicInteger i = new AtomicInteger( 5 );
            int result = i.compareAndExchange( 5, 6 ); // 5
            result = result * 10 + i.compareAndExchange( 5, 7 ); // 6
            result = result * 10 + (i.weakCompareAndSetPlain( 6, 8 ) ? 1 : 0);
            result = result * 10 + i.getAcquire(); // 8
            i.setOpaque( 9 );
            result = result * 10 + i.getOpaque(); // 9
            AtomicLong l = new AtomicLong( 3 );
            result = result * 10 + (int)l.compareAndExchangeAcquire( 3, 4 ); // 3
            l.setOpaque( l.getAcquire() + 1 );
            return result * 10 + (int)l.getOpaque(); // 5
        }

        @Export
        static String floatToString() {
            // a new algorithm since Java 19
            return 2e23 + "|" + 1.1F + "|" + 0.1 + "|" + 1e-5 + "|" + 100.0 + "|" + Double.MIN_VALUE + "|" + Float.MAX_VALUE + "|" + -0.0 + "|" + Double.NaN;
        }
    }
}
