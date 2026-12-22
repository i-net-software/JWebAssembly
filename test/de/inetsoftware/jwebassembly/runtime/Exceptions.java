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

import java.util.ArrayList;
import java.util.Collection;
import java.util.function.Function;

import org.junit.ClassRule;
import org.junit.Test;
import org.junit.runners.Parameterized.Parameters;

import de.inetsoftware.jwebassembly.JWebAssembly;
import de.inetsoftware.jwebassembly.ScriptEngine;
import de.inetsoftware.jwebassembly.WasmRule;
import de.inetsoftware.jwebassembly.api.annotation.Export;
import de.inetsoftware.jwebassembly.web.DOMString;
import de.inetsoftware.jwebassembly.web.JSObject;

public class Exceptions extends AbstractBaseTest {

    @ClassRule
    public static WasmRule rule = new WasmRule( TestClass.class );

    public Exceptions( ScriptEngine script, String method, Object[] params ) {
        super( rule, script, method, params );
    }

    @Parameters( name = "{0}-{1}" )
    public static Collection<Object[]> data() {
        ArrayList<Object[]> list = new ArrayList<>();
        for( ScriptEngine script : ScriptEngine.testEngines() ) {
            addParam( list, script, "simple" );
            addParam( list, script, "simpleLong" );
            addParam( list, script, "direct" );
            addParam( list, script, "rethrow" );
            addParam( list, script, "tryFinally" );
            addParam( list, script, "tryFinally2" );
            addParam( list, script, "complex" );
            addParam( list, script, "sync" );
            addParam( list, script, "syncWithInnerTryCatch" );
            addParam( list, script, "syncInsideCondition" );
            addParam( list, script, "emptyCatch" );
            addParam( list, script, "multiCatch" );
            addParam( list, script, "multiCatch2" );
            addParam( list, script, "multiCatch3" );
            addParam( list, script, "multiCatch4" );
            addParam( list, script, "multiCatchUseException" );
            addParam( list, script, "serialCatch" );
            addParam( list, script, "tryReturn" );
            addParam( list, script, "whileTrueTryFinally" );
            addParam( list, script, "ifMultipleInFinally" );
            addParam( list, script, "catchWithContinue" );
            addParam( list, script, "doWhileInTry" );
            addParam( list, script, "doWhileIsTry" );
            addParam( list, script, "breakFromTry" );
            addParam( list, script, "breakFromTryWithException" );
            addParam( list, script, "parseNumericZone" );
            addParam( list, script, "classCast" );
            addParam( list, script, "classCastInLambda" );
            addParam( list, script, "classForNameNotFound" );
            addParam( list, script, "classCastWithClass" );
            if( script.useGC != null ) {
                // without GC the JavaScript import clones any object
                addParam( list, script, "cloneNotSupported" );
            }
        }
        rule.setTestParameters( list );
        rule.setProperty( JWebAssembly.WASM_USE_EH, "true" );
        return list;
    }

    @Test
    public void test() {
        super.test();
    }

    static class TestClass {

        @Export
        static int simple() {
            int r;
            try {
                r = 5 / 0;
            } catch(Exception ex ) {
                r = 2;
            }
            return r;
        }

        @Export
        static long simpleLong() {
            long r;
            try {
                r = 5L / 0L;
            } catch(Exception ex ) {
                r = 2L;
            }
            return r;
        }

        @Export
        static int direct() {
            try {
                return 5 / 0;
            } catch(Exception ex ) {
                return 2;
            }
        }

        @Export
        static DOMString rethrow() {
            String msg = "ok";
            try {
                rethrowImpl();
            } catch(Exception ex ) {
                msg = ex.getMessage();
            }
            return JSObject.domString( msg );
        }

        private static int rethrowImpl() {
            try {
                return 5 / 0;
            } catch(Exception ex ) {
                throw ex;
            }
        }

        @Export
        static int tryFinally() {
            int v = 1;
            try {
                v++;
                v = 5 / 0;
            } finally {
                v++;
                return v;
            }
        }

        @Export
        static int tryFinally2() {
            int v = 1;
            try {
                v++;
            } finally {
                v++;
            }
            return v;
        }

        @Export
        static int complex() {
            int v = 1;
            try {
                if( v == 1 ) {
                    v++;
                    v = divNull();
                } else {
                    v += 2;
                }
            } finally {
                v++;
                return v;
            }
        }

        private static int divNull() {
            return 5 / 0;
        }

        // a synchronized also add an try/finally internally 
        @Export
        static int sync() {
            int v = 1;
            Object monitor = new Object();
            synchronized( monitor ) {
                v++;
            }
            return v;
        }

        @Export
        static int syncWithInnerTryCatch() {
            int result;
            Object obj = new Object();
            synchronized( obj ) {
                try {
                    result = 13;
                } catch( Exception x ) {
                    result = 42;
                }
            }
            return result;
        }

        @Export
        static int syncInsideCondition() {
            int value = 0;
            Object obj = new Object();
            if( value == 0 ) {
                synchronized( obj ) {
                    value = 42;
                }
            }
            return value;
        }

        @Export
        static int emptyCatch() {
            int h = 127; // variable slot 0
            try {
                int i = h + 1; // variable slot 1
            } catch( NumberFormatException nfe ) { // reuse variable slot 1
                // nothing
            }
            return h;
        }

        @Export
        static int multiCatch() {
            int r;
            try {
                r = 5 / 0;
            } catch(RuntimeException ex ) {
                r = 1;
            } catch(Exception ex ) {
                r = 2;
            }
            return r;
        }

        /**
         * The exception variable of the second catch block is used and must be cast from Throwable to the type of the
         * parameter.
         */
        @Export
        static int multiCatchUseException() {
            int r;
            try {
                r = 5 / 0;
            } catch( NullPointerException ex ) {
                r = 1;
            } catch( ArithmeticException ex ) {
                r = exceptionValue( ex );
            }
            return r;
        }

        private static int exceptionValue( RuntimeException ex ) {
            return ex == null ? 0 : 3;
        }

        @Export
        static int multiCatch2() {
            int r;
            try {
                r = 5 / 0;
            } catch(NumberFormatException | ArithmeticException ex ) {
                r = 1;
            }
            return r;
        }

        @Export
        public static int multiCatch3() throws Throwable {
            try {
                new Throwable();
                return 42;
            } catch( IllegalStateException x ) {
            } catch( IllegalArgumentException | NullPointerException x ) {
                throw new Throwable( x );
            }
            return 13;
        }

        @Export
        static int multiCatch4() throws Throwable {
            try {
              Object val = null;
              return 42;
            } catch( ArrayIndexOutOfBoundsException | IllegalArgumentException x ) {
                throw new Throwable( x );
            } catch( Throwable x ) {
                throw new Throwable( x );
            }
        }

        @Export
        static int serialCatch() {
            int r = 42;
            try {
                r = 5 / 0;
            } catch(RuntimeException ex ) {
                // nothing
            }
            try {
                r = 5 / 0;
            } catch(RuntimeException ex ) {
                // nothing
            }
            try {
                r = 5 / 0;
            } catch(RuntimeException ex ) {
                // nothing
            }
            return r;
        }

        @Export
        static public int tryReturn() {
            boolean flag = true;
            try {
                if( flag )
                    return 13;
            } finally {
                flag = true;
            }
            return 42;
        }

        @Export
        static int whileTrueTryFinally() {
            int sw = 1;
            LOOP: while( true ) {
                try {
                    if( sw == 1 ) {
                        sw = 2;
                        continue LOOP;
                    }
                } finally {
                    sw++;
                }
                break;
            }
            return sw;
        }

        @Export
        private static int ifMultipleInFinally() throws Throwable {
            int pos = 0;
            try {
                pos = 13;
            } catch( Throwable ex ) {
                pos = 42;
            } finally {
                if( pos < -13 || pos == 0 ) {
                    return 17;
                }
            }
            return pos;
        }

        @Export
        static private int catchWithContinue() {
            int val = 0;

            for( int i = 0; i < 10; i++ ) {
                try {
                    val = 42;
                } catch( Throwable ex ) {
                    continue;
                }
                val = 13;
            }
            return val;
        }

        /**
         * The loop starts on the same code position like the try block, like ObjectInputStream$BlockDataInputStream.refill()
         */
        @Export
        static int doWhileInTry() {
            int pos = 0;
            int end = 0;
            try {
                do {
                    pos++;
                    if( pos > 100 ) {
                        throw new IllegalStateException();
                    }
                } while( pos != 7 );
                end = pos;
            } catch( RuntimeException ex ) {
                end = -1;
            }
            return end;
        }

        /**
         * The loop is the complete try block, the try block and the loop start and end on the same code position.
         */
        @Export
        static int doWhileIsTry() {
            int pos = 0;
            try {
                do {
                    pos++;
                    if( pos > 100 ) {
                        throw new IllegalStateException();
                    }
                } while( pos != 7 );
            } catch( RuntimeException ex ) {
                pos = -1;
            }
            return pos;
        }

        /**
         * A break of a labeled try block splits the range in the exception table, like
         * SimpleDateFormat.subParseNumericZone()
         */
        @Export
        static int breakFromTry() {
            return breakFromTryImpl( new int[] { 1, 2, 3 } );
        }

        @Export
        static int breakFromTryWithException() {
            return breakFromTryImpl( new int[] { 1 } );
        }

        private static int breakFromTryImpl( int[] data ) {
            int index = 0;
            parse: try {
                if( get( data, index++ ) != 1 ) {
                    break parse;
                }
                int value = get( data, index++ );
                if( value != 2 ) {
                    break parse;
                }
                if( get( data, index++ ) != 4 ) {
                    break parse;
                }
                return 100;
            } catch( IndexOutOfBoundsException ex ) {
                index += 10;
            }
            return index;
        }

        /**
         * Many breaks of a labeled try block with nested conditions, like SimpleDateFormat.subParseNumericZone() of Java
         * 11
         */
        @Export
        static int parseNumericZone() {
            int[] hhmm = { '1', '2', '3', '4' };
            int[] hh_mm = { '0', '9', ':', '1', '5' };
            int[] hh = { '0', '7' };
            int[] h = { '5' };
            int[] wrong = { '2', '5', '0', '0' };
            int result = parseNumericZoneImpl( hhmm, 0, 2, false );
            result = result * 10 + parseNumericZoneImpl( hh_mm, 0, 0, true );
            result = result * 10 + parseNumericZoneImpl( hh, 0, 1, false );
            result = result * 10 + parseNumericZoneImpl( h, 0, 0, true ) + 5;
            result = result * 10 + parseNumericZoneImpl( wrong, 0, 2, false ) + 5;
            result = result * 10 + parseNumericZoneImpl( hhmm, 1, 2, false ) + 5;
            return result;
        }

        private static int parseNumericZoneImpl( int[] text, int start, int count, boolean colon ) {
            int index = start;
            parse: try {
                int c = get( text, index++ );
                int hours;
                if( !isDigit( c ) ) {
                    break parse;
                }
                hours = c - '0';
                c = get( text, index++ );
                if( isDigit( c ) ) {
                    hours = hours * 10 + (c - '0');
                } else {
                    if( count > 0 || !colon ) {
                        break parse;
                    }
                    --index;
                }
                if( hours > 23 ) {
                    break parse;
                }
                int minutes = 0;
                if( count != 1 ) {
                    c = get( text, index++ );
                    if( colon ) {
                        if( c != ':' ) {
                            break parse;
                        }
                        c = get( text, index++ );
                    }
                    if( !isDigit( c ) ) {
                        break parse;
                    }
                    minutes = c - '0';
                    c = get( text, index++ );
                    if( !isDigit( c ) ) {
                        break parse;
                    }
                    minutes = minutes * 10 + (c - '0');
                    if( minutes > 59 ) {
                        break parse;
                    }
                }
                minutes += hours * 60;
                return index + (minutes > 0 ? 0 : 1);
            } catch( IndexOutOfBoundsException e ) {
            }
            return 1 - index;
        }

        private static boolean isDigit( int c ) {
            return c >= '0' && c <= '9';
        }

        /** array access with a Java exception, WebAssembly does not throw an ArrayIndexOutOfBoundsException */
        private static int get( int[] data, int idx ) {
            if( idx >= data.length ) {
                throw new IndexOutOfBoundsException();
            }
            return data[idx];
        }

        /**
         * Object.clone() of an object whose class does not implement Cloneable.
         */
        @Export
        static DOMString cloneNotSupported() {
            String msg = "no exception";
            try {
                new NotCloneable().cloneIt();
            } catch( CloneNotSupportedException ex ) {
                msg = ex.getMessage();
            }
            return JSObject.domString( msg );
        }

        /**
         * Class.forName() with an unknown class and with a primitive class, which can not be found by name.
         */
        @Export
        static int classForNameNotFound() {
            int result = 0;
            try {
                Class.forName( "not.existing.Clazz" );
            } catch( ClassNotFoundException ex ) {
                result += "not.existing.Clazz".equals( ex.getMessage() ) ? 1 : 2;
            }
            try {
                Class.forName( "int" );
            } catch( ClassNotFoundException ex ) {
                result += 10;
            }
            return result;
        }

        /**
         * A cast with Class.cast() and Class.asSubclass().
         */
        @Export
        static int classCastWithClass() {
            Object obj = "abc";
            int result = String.class.cast( obj ).length();
            try {
                Integer.class.cast( obj );
            } catch( ClassCastException ex ) {
                result += 10;
            }
            if( Integer.class.asSubclass( Number.class ) == Integer.class ) {
                result += 100;
            }
            try {
                String.class.asSubclass( Number.class );
            } catch( ClassCastException ex ) {
                result += 1000;
            }
            return result;
        }

        /**
         * A cast of an object with a wrong type.
         */
        @Export
        static int classCast() {
            Object obj = Integer.valueOf( 42 );
            try {
                return ((String)obj).length();
            } catch( ClassCastException ex ) {
                return 13;
            }
        }

        /**
         * The lambda casts the parameter to the parameter type of the implementation method.
         */
        @SuppressWarnings( { "rawtypes", "unchecked" } )
        @Export
        static int classCastInLambda() {
            Function<String, Integer> length = String::length;
            Function raw = length;
            try {
                return (Integer)raw.apply( Integer.valueOf( 42 ) );
            } catch( ClassCastException ex ) {
                return 13;
            }
        }

        static class NotCloneable {
            Object cloneIt() throws CloneNotSupportedException {
                return clone();
            }
        }

//        @Export
//        static int npe() {
//            Object obj = new NullPointerException();
//            return 3;
//        }
    }
}
