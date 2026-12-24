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

import org.junit.ClassRule;
import org.junit.runners.Parameterized.Parameters;

import de.inetsoftware.jwebassembly.ScriptEngine;
import de.inetsoftware.jwebassembly.WasmRule;
import de.inetsoftware.jwebassembly.api.annotation.Export;

/**
 * Test the compare operators of float and double, especially with NaN. With NaN every operator except != is false.
 * Every operator adds one or two bits to the result.
 */
public class FloatingPointCompare extends AbstractBaseTest {

    @ClassRule
    public static WasmRule rule = new WasmRule( TestClass.class );

    public FloatingPointCompare( ScriptEngine script, String method, Object[] params ) {
        super( rule, script, method, params );
    }

    @Parameters( name = "{0}-{1}" )
    public static Collection<Object[]> data() {
        ArrayList<Object[]> list = new ArrayList<>();
        for( ScriptEngine script : ScriptEngine.testEngines() ) {
            addParam( list, script, "ifElseFloatNaN" );
            addParam( list, script, "ifElseFloatNumbers" );
            addParam( list, script, "ifElseDoubleNaN" );
            addParam( list, script, "ifElseDoubleNumbers" );
            addParam( list, script, "emptyThenFloatNaN" );
            addParam( list, script, "emptyThenFloatNumbers" );
            addParam( list, script, "emptyThenDoubleNaN" );
            addParam( list, script, "emptyThenDoubleNumbers" );
            addParam( list, script, "ternaryFloatNaN" );
            addParam( list, script, "ternaryFloatNumbers" );
            addParam( list, script, "ternaryDoubleNaN" );
            addParam( list, script, "ternaryDoubleNumbers" );
            addParam( list, script, "variableFloatNaN" );
            addParam( list, script, "variableFloatNumbers" );
            addParam( list, script, "variableDoubleNaN" );
            addParam( list, script, "variableDoubleNumbers" );
            addParam( list, script, "negatedFloatNaN" );
            addParam( list, script, "negatedFloatNumbers" );
            addParam( list, script, "negatedDoubleNaN" );
            addParam( list, script, "negatedDoubleNumbers" );
            addParam( list, script, "andFloatNaNLeft" );
            addParam( list, script, "andFloatNaNRight" );
            addParam( list, script, "andFloatNaNBoth" );
            addParam( list, script, "andFloatLess" );
            addParam( list, script, "andFloatGreater" );
            addParam( list, script, "andFloatEqual" );
            addParam( list, script, "andDoubleNaNLeft" );
            addParam( list, script, "andDoubleNaNRight" );
            addParam( list, script, "andDoubleNaNBoth" );
            addParam( list, script, "andDoubleLess" );
            addParam( list, script, "andDoubleGreater" );
            addParam( list, script, "andDoubleEqual" );
            addParam( list, script, "orFloatNaNLeft" );
            addParam( list, script, "orFloatNaNRight" );
            addParam( list, script, "orFloatNaNBoth" );
            addParam( list, script, "orFloatLess" );
            addParam( list, script, "orFloatGreater" );
            addParam( list, script, "orFloatEqual" );
            addParam( list, script, "orDoubleNaNLeft" );
            addParam( list, script, "orDoubleNaNRight" );
            addParam( list, script, "orDoubleNaNBoth" );
            addParam( list, script, "orDoubleLess" );
            addParam( list, script, "orDoubleGreater" );
            addParam( list, script, "orDoubleEqual" );
            addParam( list, script, "whileLoopFloatNaN" );
            addParam( list, script, "whileLoopFloatNumbers" );
            addParam( list, script, "whileLoopDoubleNaN" );
            addParam( list, script, "whileLoopDoubleNumbers" );
            addParam( list, script, "doWhileLoopFloatNaN" );
            addParam( list, script, "doWhileLoopFloatNumbers" );
            addParam( list, script, "doWhileLoopDoubleNaN" );
            addParam( list, script, "doWhileLoopDoubleNumbers" );
            addParam( list, script, "compareFloatNaN" );
            addParam( list, script, "compareFloatNumbers" );
            addParam( list, script, "compareDoubleNaN" );
            addParam( list, script, "compareDoubleNumbers" );
        }
        rule.setTestParameters( list );
        return list;
    }

    static class TestClass {

        @Export
        static int ifElseFloatNaN() {
            return ifElse( ifElse( ifElse( 1, Float.NaN, 1F ), 1F, Float.NaN ), Float.NaN, Float.NaN );
        }

        @Export
        static int ifElseFloatNumbers() {
            return ifElse( ifElse( ifElse( 1, 1F, 2F ), 2F, 1F ), 2F, 2F );
        }

        /**
         * If/else with code in both branches.
         */
        private static int ifElse( int result, float a, float b ) {
            if( a < b ) {
                result = result * 2 + 1;
            } else {
                result = result * 2;
            }
            if( a <= b ) {
                result = result * 2 + 1;
            } else {
                result = result * 2;
            }
            if( a > b ) {
                result = result * 2 + 1;
            } else {
                result = result * 2;
            }
            if( a >= b ) {
                result = result * 2 + 1;
            } else {
                result = result * 2;
            }
            if( a == b ) {
                result = result * 2 + 1;
            } else {
                result = result * 2;
            }
            if( a != b ) {
                result = result * 2 + 1;
            } else {
                result = result * 2;
            }
            return result;
        }

        @Export
        static int ifElseDoubleNaN() {
            return ifElse( ifElse( ifElse( 1, Double.NaN, 1.0 ), 1.0, Double.NaN ), Double.NaN, Double.NaN );
        }

        @Export
        static int ifElseDoubleNumbers() {
            return ifElse( ifElse( ifElse( 1, 1.0, 2.0 ), 2.0, 1.0 ), 2.0, 2.0 );
        }

        /**
         * If/else with code in both branches.
         */
        private static int ifElse( int result, double a, double b ) {
            if( a < b ) {
                result = result * 2 + 1;
            } else {
                result = result * 2;
            }
            if( a <= b ) {
                result = result * 2 + 1;
            } else {
                result = result * 2;
            }
            if( a > b ) {
                result = result * 2 + 1;
            } else {
                result = result * 2;
            }
            if( a >= b ) {
                result = result * 2 + 1;
            } else {
                result = result * 2;
            }
            if( a == b ) {
                result = result * 2 + 1;
            } else {
                result = result * 2;
            }
            if( a != b ) {
                result = result * 2 + 1;
            } else {
                result = result * 2;
            }
            return result;
        }

        @Export
        static int emptyThenFloatNaN() {
            return emptyThen( emptyThen( emptyThen( 1, Float.NaN, 1F ), 1F, Float.NaN ), Float.NaN, Float.NaN );
        }

        @Export
        static int emptyThenFloatNumbers() {
            return emptyThen( emptyThen( emptyThen( 1, 1F, 2F ), 2F, 1F ), 2F, 2F );
        }

        /**
         * An empty THEN block, the compiler negates the condition.
         */
        private static int emptyThen( int result, float a, float b ) {
            result *= 2;
            if( a < b ) {
                // nothing
            } else {
                result++;
            }
            result *= 2;
            if( a <= b ) {
                // nothing
            } else {
                result++;
            }
            result *= 2;
            if( a > b ) {
                // nothing
            } else {
                result++;
            }
            result *= 2;
            if( a >= b ) {
                // nothing
            } else {
                result++;
            }
            result *= 2;
            if( a == b ) {
                // nothing
            } else {
                result++;
            }
            result *= 2;
            if( a != b ) {
                // nothing
            } else {
                result++;
            }
            return result;
        }

        @Export
        static int emptyThenDoubleNaN() {
            return emptyThen( emptyThen( emptyThen( 1, Double.NaN, 1.0 ), 1.0, Double.NaN ), Double.NaN, Double.NaN );
        }

        @Export
        static int emptyThenDoubleNumbers() {
            return emptyThen( emptyThen( emptyThen( 1, 1.0, 2.0 ), 2.0, 1.0 ), 2.0, 2.0 );
        }

        /**
         * An empty THEN block, the compiler negates the condition.
         */
        private static int emptyThen( int result, double a, double b ) {
            result *= 2;
            if( a < b ) {
                // nothing
            } else {
                result++;
            }
            result *= 2;
            if( a <= b ) {
                // nothing
            } else {
                result++;
            }
            result *= 2;
            if( a > b ) {
                // nothing
            } else {
                result++;
            }
            result *= 2;
            if( a >= b ) {
                // nothing
            } else {
                result++;
            }
            result *= 2;
            if( a == b ) {
                // nothing
            } else {
                result++;
            }
            result *= 2;
            if( a != b ) {
                // nothing
            } else {
                result++;
            }
            return result;
        }

        @Export
        static int ternaryFloatNaN() {
            return ternary( ternary( ternary( 1, Float.NaN, 1F ), 1F, Float.NaN ), Float.NaN, Float.NaN );
        }

        @Export
        static int ternaryFloatNumbers() {
            return ternary( ternary( ternary( 1, 1F, 2F ), 2F, 1F ), 2F, 2F );
        }

        /**
         * The compare in a conditional operator.
         */
        private static int ternary( int result, float a, float b ) {
            result = result * 2 + (a < b ? 1 : 0);
            result = result * 2 + (a <= b ? 1 : 0);
            result = result * 2 + (a > b ? 1 : 0);
            result = result * 2 + (a >= b ? 1 : 0);
            result = result * 2 + (a == b ? 1 : 0);
            result = result * 2 + (a != b ? 1 : 0);
            return result;
        }

        @Export
        static int ternaryDoubleNaN() {
            return ternary( ternary( ternary( 1, Double.NaN, 1.0 ), 1.0, Double.NaN ), Double.NaN, Double.NaN );
        }

        @Export
        static int ternaryDoubleNumbers() {
            return ternary( ternary( ternary( 1, 1.0, 2.0 ), 2.0, 1.0 ), 2.0, 2.0 );
        }

        /**
         * The compare in a conditional operator.
         */
        private static int ternary( int result, double a, double b ) {
            result = result * 2 + (a < b ? 1 : 0);
            result = result * 2 + (a <= b ? 1 : 0);
            result = result * 2 + (a > b ? 1 : 0);
            result = result * 2 + (a >= b ? 1 : 0);
            result = result * 2 + (a == b ? 1 : 0);
            result = result * 2 + (a != b ? 1 : 0);
            return result;
        }

        @Export
        static int variableFloatNaN() {
            return variable( variable( variable( 1, Float.NaN, 1F ), 1F, Float.NaN ), Float.NaN, Float.NaN );
        }

        @Export
        static int variableFloatNumbers() {
            return variable( variable( variable( 1, 1F, 2F ), 2F, 1F ), 2F, 2F );
        }

        /**
         * The result of the compare is saved in a variable.
         */
        private static int variable( int result, float a, float b ) {
            boolean value;
            value = a < b;
            result = result * 2 + (value ? 1 : 0);
            value = a <= b;
            result = result * 2 + (value ? 1 : 0);
            value = a > b;
            result = result * 2 + (value ? 1 : 0);
            value = a >= b;
            result = result * 2 + (value ? 1 : 0);
            value = a == b;
            result = result * 2 + (value ? 1 : 0);
            value = a != b;
            result = result * 2 + (value ? 1 : 0);
            return result;
        }

        @Export
        static int variableDoubleNaN() {
            return variable( variable( variable( 1, Double.NaN, 1.0 ), 1.0, Double.NaN ), Double.NaN, Double.NaN );
        }

        @Export
        static int variableDoubleNumbers() {
            return variable( variable( variable( 1, 1.0, 2.0 ), 2.0, 1.0 ), 2.0, 2.0 );
        }

        /**
         * The result of the compare is saved in a variable.
         */
        private static int variable( int result, double a, double b ) {
            boolean value;
            value = a < b;
            result = result * 2 + (value ? 1 : 0);
            value = a <= b;
            result = result * 2 + (value ? 1 : 0);
            value = a > b;
            result = result * 2 + (value ? 1 : 0);
            value = a >= b;
            result = result * 2 + (value ? 1 : 0);
            value = a == b;
            result = result * 2 + (value ? 1 : 0);
            value = a != b;
            result = result * 2 + (value ? 1 : 0);
            return result;
        }

        @Export
        static int negatedFloatNaN() {
            return negated( negated( negated( 1, Float.NaN, 1F ), 1F, Float.NaN ), Float.NaN, Float.NaN );
        }

        @Export
        static int negatedFloatNumbers() {
            return negated( negated( negated( 1, 1F, 2F ), 2F, 1F ), 2F, 2F );
        }

        /**
         * The negated compare is with NaN not the same as the opposite operator.
         */
        private static int negated( int result, float a, float b ) {
            result *= 2;
            if( !(a < b) ) {
                result++;
            }
            result *= 2;
            if( !(a <= b) ) {
                result++;
            }
            result *= 2;
            if( !(a > b) ) {
                result++;
            }
            result *= 2;
            if( !(a >= b) ) {
                result++;
            }
            result *= 2;
            if( !(a == b) ) {
                result++;
            }
            result *= 2;
            if( !(a != b) ) {
                result++;
            }
            return result;
        }

        @Export
        static int negatedDoubleNaN() {
            return negated( negated( negated( 1, Double.NaN, 1.0 ), 1.0, Double.NaN ), Double.NaN, Double.NaN );
        }

        @Export
        static int negatedDoubleNumbers() {
            return negated( negated( negated( 1, 1.0, 2.0 ), 2.0, 1.0 ), 2.0, 2.0 );
        }

        /**
         * The negated compare is with NaN not the same as the opposite operator.
         */
        private static int negated( int result, double a, double b ) {
            result *= 2;
            if( !(a < b) ) {
                result++;
            }
            result *= 2;
            if( !(a <= b) ) {
                result++;
            }
            result *= 2;
            if( !(a > b) ) {
                result++;
            }
            result *= 2;
            if( !(a >= b) ) {
                result++;
            }
            result *= 2;
            if( !(a == b) ) {
                result++;
            }
            result *= 2;
            if( !(a != b) ) {
                result++;
            }
            return result;
        }

        @Export
        static int andFloatNaNLeft() {
            return and( 1, Float.NaN, 1F );
        }

        @Export
        static int andFloatNaNRight() {
            return and( 1, 1F, Float.NaN );
        }

        @Export
        static int andFloatNaNBoth() {
            return and( 1, Float.NaN, Float.NaN );
        }

        @Export
        static int andFloatLess() {
            return and( 1, 1F, 2F );
        }

        @Export
        static int andFloatGreater() {
            return and( 1, 2F, 1F );
        }

        @Export
        static int andFloatEqual() {
            return and( 1, 2F, 2F );
        }

        /**
         * The compare as first and as last condition of an AND.
         */
        private static int and( int result, float a, float b ) {
            result *= 2;
            if( a < b && result != 0 ) {
                result++;
            }
            result *= 2;
            if( result != 0 && a < b ) {
                result++;
            }
            result *= 2;
            if( a <= b && result != 0 ) {
                result++;
            }
            result *= 2;
            if( result != 0 && a <= b ) {
                result++;
            }
            result *= 2;
            if( a > b && result != 0 ) {
                result++;
            }
            result *= 2;
            if( result != 0 && a > b ) {
                result++;
            }
            result *= 2;
            if( a >= b && result != 0 ) {
                result++;
            }
            result *= 2;
            if( result != 0 && a >= b ) {
                result++;
            }
            result *= 2;
            if( a == b && result != 0 ) {
                result++;
            }
            result *= 2;
            if( result != 0 && a == b ) {
                result++;
            }
            result *= 2;
            if( a != b && result != 0 ) {
                result++;
            }
            result *= 2;
            if( result != 0 && a != b ) {
                result++;
            }
            return result;
        }

        @Export
        static int andDoubleNaNLeft() {
            return and( 1, Double.NaN, 1.0 );
        }

        @Export
        static int andDoubleNaNRight() {
            return and( 1, 1.0, Double.NaN );
        }

        @Export
        static int andDoubleNaNBoth() {
            return and( 1, Double.NaN, Double.NaN );
        }

        @Export
        static int andDoubleLess() {
            return and( 1, 1.0, 2.0 );
        }

        @Export
        static int andDoubleGreater() {
            return and( 1, 2.0, 1.0 );
        }

        @Export
        static int andDoubleEqual() {
            return and( 1, 2.0, 2.0 );
        }

        /**
         * The compare as first and as last condition of an AND.
         */
        private static int and( int result, double a, double b ) {
            result *= 2;
            if( a < b && result != 0 ) {
                result++;
            }
            result *= 2;
            if( result != 0 && a < b ) {
                result++;
            }
            result *= 2;
            if( a <= b && result != 0 ) {
                result++;
            }
            result *= 2;
            if( result != 0 && a <= b ) {
                result++;
            }
            result *= 2;
            if( a > b && result != 0 ) {
                result++;
            }
            result *= 2;
            if( result != 0 && a > b ) {
                result++;
            }
            result *= 2;
            if( a >= b && result != 0 ) {
                result++;
            }
            result *= 2;
            if( result != 0 && a >= b ) {
                result++;
            }
            result *= 2;
            if( a == b && result != 0 ) {
                result++;
            }
            result *= 2;
            if( result != 0 && a == b ) {
                result++;
            }
            result *= 2;
            if( a != b && result != 0 ) {
                result++;
            }
            result *= 2;
            if( result != 0 && a != b ) {
                result++;
            }
            return result;
        }

        @Export
        static int orFloatNaNLeft() {
            return or( 1, Float.NaN, 1F );
        }

        @Export
        static int orFloatNaNRight() {
            return or( 1, 1F, Float.NaN );
        }

        @Export
        static int orFloatNaNBoth() {
            return or( 1, Float.NaN, Float.NaN );
        }

        @Export
        static int orFloatLess() {
            return or( 1, 1F, 2F );
        }

        @Export
        static int orFloatGreater() {
            return or( 1, 2F, 1F );
        }

        @Export
        static int orFloatEqual() {
            return or( 1, 2F, 2F );
        }

        /**
         * The compare as first and as last condition of an OR.
         */
        private static int or( int result, float a, float b ) {
            result *= 2;
            if( a < b || result == 0 ) {
                result++;
            }
            result *= 2;
            if( result == 0 || a < b ) {
                result++;
            }
            result *= 2;
            if( a <= b || result == 0 ) {
                result++;
            }
            result *= 2;
            if( result == 0 || a <= b ) {
                result++;
            }
            result *= 2;
            if( a > b || result == 0 ) {
                result++;
            }
            result *= 2;
            if( result == 0 || a > b ) {
                result++;
            }
            result *= 2;
            if( a >= b || result == 0 ) {
                result++;
            }
            result *= 2;
            if( result == 0 || a >= b ) {
                result++;
            }
            result *= 2;
            if( a == b || result == 0 ) {
                result++;
            }
            result *= 2;
            if( result == 0 || a == b ) {
                result++;
            }
            result *= 2;
            if( a != b || result == 0 ) {
                result++;
            }
            result *= 2;
            if( result == 0 || a != b ) {
                result++;
            }
            return result;
        }

        @Export
        static int orDoubleNaNLeft() {
            return or( 1, Double.NaN, 1.0 );
        }

        @Export
        static int orDoubleNaNRight() {
            return or( 1, 1.0, Double.NaN );
        }

        @Export
        static int orDoubleNaNBoth() {
            return or( 1, Double.NaN, Double.NaN );
        }

        @Export
        static int orDoubleLess() {
            return or( 1, 1.0, 2.0 );
        }

        @Export
        static int orDoubleGreater() {
            return or( 1, 2.0, 1.0 );
        }

        @Export
        static int orDoubleEqual() {
            return or( 1, 2.0, 2.0 );
        }

        /**
         * The compare as first and as last condition of an OR.
         */
        private static int or( int result, double a, double b ) {
            result *= 2;
            if( a < b || result == 0 ) {
                result++;
            }
            result *= 2;
            if( result == 0 || a < b ) {
                result++;
            }
            result *= 2;
            if( a <= b || result == 0 ) {
                result++;
            }
            result *= 2;
            if( result == 0 || a <= b ) {
                result++;
            }
            result *= 2;
            if( a > b || result == 0 ) {
                result++;
            }
            result *= 2;
            if( result == 0 || a > b ) {
                result++;
            }
            result *= 2;
            if( a >= b || result == 0 ) {
                result++;
            }
            result *= 2;
            if( result == 0 || a >= b ) {
                result++;
            }
            result *= 2;
            if( a == b || result == 0 ) {
                result++;
            }
            result *= 2;
            if( result == 0 || a == b ) {
                result++;
            }
            result *= 2;
            if( a != b || result == 0 ) {
                result++;
            }
            result *= 2;
            if( result == 0 || a != b ) {
                result++;
            }
            return result;
        }

        @Export
        static int whileLoopFloatNaN() {
            return whileLoop( whileLoop( whileLoop( 1, Float.NaN, 1F ), 1F, Float.NaN ), Float.NaN, Float.NaN );
        }

        @Export
        static int whileLoopFloatNumbers() {
            return whileLoop( whileLoop( whileLoop( 1, 1F, 2F ), 2F, 1F ), 2F, 2F );
        }

        /**
         * The compare is the condition of a loop. The counter protects against an endless loop.
         */
        private static int whileLoop( int result, float a, float b ) {
            int count;
            result *= 2;
            count = 0;
            while( a < b ) {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            }
            result *= 2;
            count = 0;
            while( a <= b ) {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            }
            result *= 2;
            count = 0;
            while( a > b ) {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            }
            result *= 2;
            count = 0;
            while( a >= b ) {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            }
            result *= 2;
            count = 0;
            while( a == b ) {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            }
            result *= 2;
            count = 0;
            while( a != b ) {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            }
            return result;
        }

        @Export
        static int whileLoopDoubleNaN() {
            return whileLoop( whileLoop( whileLoop( 1, Double.NaN, 1.0 ), 1.0, Double.NaN ), Double.NaN, Double.NaN );
        }

        @Export
        static int whileLoopDoubleNumbers() {
            return whileLoop( whileLoop( whileLoop( 1, 1.0, 2.0 ), 2.0, 1.0 ), 2.0, 2.0 );
        }

        /**
         * The compare is the condition of a loop. The counter protects against an endless loop.
         */
        private static int whileLoop( int result, double a, double b ) {
            int count;
            result *= 2;
            count = 0;
            while( a < b ) {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            }
            result *= 2;
            count = 0;
            while( a <= b ) {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            }
            result *= 2;
            count = 0;
            while( a > b ) {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            }
            result *= 2;
            count = 0;
            while( a >= b ) {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            }
            result *= 2;
            count = 0;
            while( a == b ) {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            }
            result *= 2;
            count = 0;
            while( a != b ) {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            }
            return result;
        }

        @Export
        static int doWhileLoopFloatNaN() {
            return doWhileLoop( doWhileLoop( doWhileLoop( 1, Float.NaN, 1F ), 1F, Float.NaN ), Float.NaN, Float.NaN );
        }

        @Export
        static int doWhileLoopFloatNumbers() {
            return doWhileLoop( doWhileLoop( doWhileLoop( 1, 1F, 2F ), 2F, 1F ), 2F, 2F );
        }

        /**
         * The compare is the condition at the end of a loop. The counter protects against an endless loop.
         */
        private static int doWhileLoop( int result, float a, float b ) {
            int count;
            result *= 2;
            count = 0;
            do {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            } while( a < b );
            result *= 2;
            count = 0;
            do {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            } while( a <= b );
            result *= 2;
            count = 0;
            do {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            } while( a > b );
            result *= 2;
            count = 0;
            do {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            } while( a >= b );
            result *= 2;
            count = 0;
            do {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            } while( a == b );
            result *= 2;
            count = 0;
            do {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            } while( a != b );
            return result;
        }

        @Export
        static int doWhileLoopDoubleNaN() {
            return doWhileLoop( doWhileLoop( doWhileLoop( 1, Double.NaN, 1.0 ), 1.0, Double.NaN ), Double.NaN, Double.NaN );
        }

        @Export
        static int doWhileLoopDoubleNumbers() {
            return doWhileLoop( doWhileLoop( doWhileLoop( 1, 1.0, 2.0 ), 2.0, 1.0 ), 2.0, 2.0 );
        }

        /**
         * The compare is the condition at the end of a loop. The counter protects against an endless loop.
         */
        private static int doWhileLoop( int result, double a, double b ) {
            int count;
            result *= 2;
            count = 0;
            do {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            } while( a < b );
            result *= 2;
            count = 0;
            do {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            } while( a <= b );
            result *= 2;
            count = 0;
            do {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            } while( a > b );
            result *= 2;
            count = 0;
            do {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            } while( a >= b );
            result *= 2;
            count = 0;
            do {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            } while( a == b );
            result *= 2;
            count = 0;
            do {
                if( ++count == 3 ) {
                    result++;
                    break;
                }
            } while( a != b );
            return result;
        }

        @Export
        static int compareFloatNaN() {
            float nan = Float.NaN;
            int result = 1;
            result = result * 10 + Float.compare( nan, nan );
            result = result * 10 + Float.compare( nan, 1 );
            result = result * 10 + Float.compare( 1, nan );
            result = result * 10 + Float.compare( nan, Float.POSITIVE_INFINITY );
            result = result * 10 + Float.compare( Float.NEGATIVE_INFINITY, nan );
            return result;
        }

        @Export
        static int compareFloatNumbers() {
            int result = 1;
            result = result * 10 + Float.compare( 1, 2 );
            result = result * 10 + Float.compare( 2, 1 );
            result = result * 10 + Float.compare( 2, 2 );
            result = result * 10 + Float.compare( 0F, -0F );
            result = result * 10 + Float.compare( -0F, 0F );
            return result;
        }

        @Export
        static int compareDoubleNaN() {
            double nan = Double.NaN;
            int result = 1;
            result = result * 10 + Double.compare( nan, nan );
            result = result * 10 + Double.compare( nan, 1 );
            result = result * 10 + Double.compare( 1, nan );
            result = result * 10 + Double.compare( nan, Double.POSITIVE_INFINITY );
            result = result * 10 + Double.compare( Double.NEGATIVE_INFINITY, nan );
            return result;
        }

        @Export
        static int compareDoubleNumbers() {
            int result = 1;
            result = result * 10 + Double.compare( 1, 2 );
            result = result * 10 + Double.compare( 2, 1 );
            result = result * 10 + Double.compare( 2, 2 );
            result = result * 10 + Double.compare( 0.0, -0.0 );
            result = result * 10 + Double.compare( -0.0, 0.0 );
            return result;
        }
    }
}
