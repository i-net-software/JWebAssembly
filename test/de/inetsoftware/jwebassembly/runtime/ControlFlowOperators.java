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

import org.junit.ClassRule;
import org.junit.runners.Parameterized.Parameters;

import de.inetsoftware.jwebassembly.ScriptEngine;
import de.inetsoftware.jwebassembly.WasmRule;
import de.inetsoftware.jwebassembly.api.annotation.Export;

@SuppressWarnings( { "javadoc", "null", "rawtypes", "cast", "boxing", "unused" } )
public class ControlFlowOperators extends AbstractBaseTest {

    @ClassRule
    public static WasmRule rule = new WasmRule( TestClass.class );

    public ControlFlowOperators( ScriptEngine script, String method, Object[] params ) {
        super( rule, script, method, params );
    }

    @Parameters( name = "{0}-{1}" )
    public static Collection<Object[]> data() {
        ArrayList<Object[]> list = new ArrayList<>();
        for( ScriptEngine script : ScriptEngine.testEngines() ) {
            addParam( list, script, "ifeq" );
            addParam( list, script, "ifne" );
            addParam( list, script, "iflt" );
            addParam( list, script, "ifMultiple" );
            addParam( list, script, "ifMultipleDouble" );
            addParam( list, script, "ifCompare" );
            addParam( list, script, "switchDirect" );
            addParam( list, script, "switchWithConditionMethodParams" );
            addParam( list, script, "switchWithConditionSelect" );
            addParam( list, script, "endlessLoop" );
            addParam( list, script, "doWhileLoop" );
            addParam( list, script, "doWhileLoopTwoConditions" );
            addParam( list, script, "doWhileLoopWithBreak" );
            addParam( list, script, "whileLoop" );
            addParam( list, script, "whileLoopWithContinue" );
            addParam( list, script, "whileLoopInElse_3" );
            addParam( list, script, "whileLoopInElse_13" );
            addParam( list, script, "whileLoopInElseAfterReturn" );
            addParam( list, script, "whileLoopAfterIfWithReturn" );
            addParam( list, script, "whileLoopInsideLoop" );
            addParam( list, script, "whileTrueInsideWhileTrue" );
            addParam( list, script, "whileTrueContinueWithSwitch" );
            addParam( list, script, "forLoop" );
            addParam( list, script, "conditionalOperator" );
            addParam( list, script, "conditionalOperator2" );
            addParam( list, script, "conditionalOperatorConcated" );
            addParam( list, script, "conditionalOperatorConcated2" );
            addParam( list, script, "redifineVariable" );
            addParam( list, script, "ifAnd_0" );
            addParam( list, script, "ifAnd_3" );
            addParam( list, script, "ifAnd_6" );
            addParam( list, script, "if4And_6" );
            addParam( list, script, "if4And_7" );
            addParam( list, script, "ifOr0" );
            addParam( list, script, "ifOr1" );
            addParam( list, script, "ifOr3" );
            addParam( list, script, "ifOr5" );
            addParam( list, script, "ifOr7" );
            addParam( list, script, "ifAndOr0" );
            addParam( list, script, "ifAndOr2" );
            addParam( list, script, "ifAndOr4" );
            addParam( list, script, "ifAndOr6" );
            addParam( list, script, "ifAndOr8" );
            addParam( list, script, "ifAndOrComplex" );
            addParam( list, script, "ifAndOrComplex2" );
            addParam( list, script, "ifWithoutElseAndLoop" );
            addParam( list, script, "ifOrWithMulti" );
            addParam( list, script, "ifMultipleInsideThen" );
            addParam( list, script, "ifWithConditionalInsideThen" );
            addParam( list, script, "conditionalInsideIf_1" );
            addParam( list, script, "conditionalInsideIf_2" );
            addParam( list, script, "conditionalInsideIf_3" );
            addParam( list, script, "conditionalInsideIf_4" );
            addParam( list, script, "ifWithReturn8" );
            addParam( list, script, "ifWithReturn17" );
            addParam( list, script, "ifWithReturn21" );
            addParam( list, script, "ifWithReturn27" );
            addParam( list, script, "ifWithReturn28" );
            addParam( list, script, "stringSwitchNormalFoo" );
            addParam( list, script, "stringSwitchNormalBar" );
            addParam( list, script, "stringSwitchNormalDefault" );
            addParam( list, script, "stringSwitchReverseFoo" );
            addParam( list, script, "stringSwitchReverseBar" );
            addParam( list, script, "stringSwitchReverseDefault" );
            addParam( list, script, "stringSwitchContinue1" );
            addParam( list, script, "stringSwitchContinue2" );
            addParam( list, script, "stringSwitchContinueDefault" );
            addParam( list, script, "switchBreakInNestedIf" );
            addParam( list, script, "switchContinueInIfElse" );
            addParam( list, script, "lookupSwitchWithoutDefault" );
            addParam( list, script, "conditionalInConcatInElse" );
            addParam( list, script, "tableSwitchLarge" );
            addParam( list, script, "lookupSwitchInIfElse" );
        }
        rule.setTestParameters( list );
        return list;
    }

    static class TestClass {

        @Export
        static int ifeq() {
            int condition = 0;
            if( condition != 0 ) {
                return 13;
            } else {
                return 76;
            }
        }

        @Export
        static int ifne() {
            int condition = 3;
            if( condition == 0 ) {
                return 13;
            } else {
                return 76;
            }
        }

        @Export
        static int iflt() {
            int condition = 3;
            if( condition >= 0 ) {
                condition = 13;
            } else {
                condition = 76;
            }
            return condition;
        }

        @Export
        static int ifMultiple() {
            int condition = 3;
            if( condition <= 0 ) {
                if( condition < 0 ) {
                    condition = 13;
                }
            } else {
                if( condition > 0 ) {
                    condition++;
                } else {
                    condition--;
                }
            }
            if( condition > 2 ) {
                condition++;
            } else {
                condition = 0;
            }
            if( condition >= 2 ) {
                condition++;
            } else {
                condition = 0;
            }
            if( condition <= 123 ) {
                condition++;
            } else {
                condition = 0;
            }
            if( condition < 123 ) {
                condition++;
            } else {
                condition = 0;
            }
            if( condition != 123 ) {
                condition++;
            } else {
                condition = 0;
            }
            return condition;
        }

        @Export
        static int ifMultipleDouble() {
            double condition = 3;
            if( condition <= 0 ) {
                if( condition < 0 ) {
                    condition = 13;
                }
            } else {
                if( condition > 0 ) {
                    condition++;
                } else {
                    condition--;
                }
            }
            if( condition > 2 ) {
                condition *= 2;
            } else {
                condition = 0;
            }
            if( condition >= 2 ) {
                condition *= 2;
            } else {
                condition = 0;
            }
            if( condition <= 123 ) {
                condition *= 2;
            } else {
                condition = 0;
            }
            if( condition < 123 ) {
                condition *= 2;
            } else {
                condition = 0;
            }
            if( condition != 123 ) {
                condition *= 2;
            } else {
                condition = 0;
            }
            if( condition == 123 ) {
                condition = 0;
            } else {
                condition *= 2;
            }
            int x = (int)(25 / condition); // prevent 0 as value
            return (int)condition;
        }

        @Export
        static int ifCompare() {
            double condition = 3.0;
            int result;
            if( condition >= 3.5 ) {
                result = 13;
            } else {
                result = 76;
            }
            return result;
        }

        @Export
        static int switchDirect() {
            return tableSwitch(10) + (tableSwitch( 9 ) * 10) + (tableSwitch( -1 ) * 100) + (lookupSwitch(Integer.MAX_VALUE) * 1000) + (lookupSwitch(0) * 10000 );
        }

        private static int tableSwitch( int a ) {
            int b;
            switch( 1 + a - 1 ){
                case 8:
                case 9:
                    b = 2;
                    break;
                case 10:
                case 11:
                    b = 1;
                    break;
                default:
                    b = 9;
            }
            return b;
        }

        private static int lookupSwitch( int a ) {
            int b;
            switch(a){
                case 1:
                    b = 1;
                    break;
                case 1000:
                case 1001:
                    if( a == 1000 ) {
                        b = 2;
                        break;
                    } else {
                        b = 0;
                    }
                    //$FALL-THROUGH$
                case Integer.MAX_VALUE:
                    b = 3;
                    break;
                default:
                    b = 9;
            }
            return b;
        }

        @Export
        public static int switchWithConditionMethodParams() {
            int last = 8;
            switch( last ) {
                case -2:
                    last = -13;
                    break;
                default:
                    last = tableSwitch( (last == 0 ? 0 : last) );
                    break;
            }
            return last;
        }

        @Export
        private static int switchWithConditionSelect() {
            boolean cond = true;
            int c1 = 1;
            int c2 = 2;
            int b;
            switch( cond ? c1 : c2 ) {
                case 1:
                    b = 17;
                    switch( cond ? c1 : c2 ) {
                        case 1:
                            b = 13;
                            break;
                        case 2:
                            b = 14;
                            break;
                    }
                    break;
                case 2:
                case 1001:
                    if( c1 == 1000 ) {
                        b = 1000;
                        break;
                    } else {
                        b = 1001;
                    }
                    //$FALL-THROUGH$
                case Integer.MAX_VALUE:
                    b = 3;
                    break;
                default:
                    b = 9;
            }
            return b;
        }

        @Export
        static int endlessLoop() {
            int a = 0;
            int b = 0;
            do {
                if( a < 10 ) {
                    b++;
                } else {
                    return a;
                }
                a++;
            } while( true );
        }

        @Export
        static double doWhileLoop() {
            int a = 0;
            double d = 1.01;
            do {
                d *= 2;
                a++;
            } while( a < 10 );
            return d;
        }

        @Export
        static int doWhileLoopTwoConditions() {
            int val = 42;
            int shift = 1;
            do {
                val >>>= shift;
            } while (val > 7 && shift > 0);

            return val;
        }

        @Export
        static double doWhileLoopWithBreak() {
            int a = 0;
            double d = 1.01;
            do {
                a++;
                if( a == 5 ) {
                    break;
                }
                d *= 2;
            } while( a < 10 );
            return a * d;
        }

        @Export
        static int whileLoop() {
            float a = 0;
            int b = 1;
            while( a < 10 ) {
                b *= 2;
                a++;
            }
            return b;
        }

        @Export
        public static int whileLoopWithContinue() {
            int i = 0;
            int value = 0;
            while( i < 16 ) {
                i++;
                if( i > 8 ) {
                    continue;
                }
                value |= 1 << i;
            }
            return value;
        }

        private static int whileLoopInElse( int yIndex ) {
            int result = 0;
            if( yIndex == 3 ) {
                result = 42;
            } else {
                while( yIndex > 7 ) {
                    result++;
                    yIndex--;
                }
            }
            return result;
        }

        @Export
        public static int whileLoopInElse_3() {
            return whileLoopInElse( 3 );
        }

        @Export
        public static int whileLoopInElse_13() {
            return whileLoopInElse( 13 );
        }

        @Export
        public static int whileLoopInElseAfterReturn() {
            int yIndex = 13;
            int result = 0;
            if (yIndex == 3) {
                return 42;
            } else {
                while (yIndex > 7) {
                    result++;
                    yIndex--;
                }
            }
            return result;
        }

        @Export
        public static int whileLoopAfterIfWithReturn() {
            int yIndex = 13;
            int result = 0;
            if (yIndex < 3) {
                if( yIndex == 3 ) {
                    return 42;
                }
                while (yIndex > 7) {
                    result++;
                    yIndex--;
                }
            }
            return result;
        }

        @Export
        public static int whileLoopInsideLoop() {
            int i = 15;

            MAIN: while( true ) {
                while( i >= 9 ) {
                    i--;
                }
                int start = i;

                while( i > start ) {
                    if( true ) {
                        i--;
                        continue MAIN;
                    }
                }
                return start;
            }
        }

        @Export
        static int whileTrueInsideWhileTrue() {
            int sw = 1;
            while( true ) {
                if( sw != 1 ) {
                    sw++;
                    break;
                }
                sub: while( true ) {
                    if( sw == 1 ) {
                        sw = 2;
                        break;
                    } else {
                        sw = 17;
                    }
                }
            }
            return sw;
        }

        @Export
        static int whileTrueContinueWithSwitch() {
            int sw = 1;
            LOOP:
            while( true ) {
                switch(sw) {
                    case 1:
                        sw++;
                        continue LOOP;
                    case 5:
                        return sw;
                    default:
                        sw++;
                }
                break;
            }
            return sw;
        }

        @Export
        static int forLoop() {
            int a = 0;
            for( int i = 0; i < 10; i++ ) {
                a += i;
            }
            return a;
        }

        @Export
        static int conditionalOperator () {
            int condition = 4;
            return condition >= 4 ? condition < 4 ? 1 : 2 : condition == 4 ? 3 : 4;
        }

        @Export
        static int conditionalOperator2() {
            int val = 42;
            int result = 3 + (val == 1 ? 1 : (val == 2 ? 2 : (val == 3 ? 3 : 4)));
            return result;
        }

        @Export
        static int conditionalOperatorConcated () {
            int a = 7;
            int b = 13;
            int c = 42;
            int result = (a < 0 ? false : a == c ) && (b < 0 ? false : b == c ) ? 3 : 4;
            return result;
        }

        @Export
        static int conditionalOperatorConcated2() {
            int a = 7;
            int b = 13;
            int c = 42;
            return (a < 0 ? a != b : a != c ) && (b < 0 ? false : b == c ) ? 17 : 18;
        }

        @Export
        static double redifineVariable() {
            int x = 42;
            if( x > 0 ) {
                double a = 1;
                double b = 2.5;
                return a + b;
            } else {
                int a = 1;
                int b = 3;
                return a + b;
            }
        }

        @Export
        static int ifAnd_0() {
            return ifAnd( 0 );
        }

        @Export
        static int ifAnd_3() {
            return ifAnd( 3 );
        }

        @Export
        static int ifAnd_6() {
            return ifAnd( 6 );
        }

        private static int ifAnd( int condition ) {
            int result;
            if( condition > 0 && condition < 5 ) {
                result = 42;
            } else {
                result = 76;
            }
            return result;
        }

        @Export
        static int if4And_6() {
            return if4And( 6 );
        }

        @Export
        static int if4And_7() {
            return if4And( 7 );
        }

        private static int if4And( int condition ) {
            int result;
            if( condition > 1 && condition > 3  && condition > 5  && condition > 7 ) {
                result = 42;
            } else {
                result = 76;
            }
            return result;
        }

        @Export
        static int ifOr0() {
            return ifOr( 0 );
        }

        @Export
        static int ifOr1() {
            return ifOr( 1 );
        }

        @Export
        static int ifOr3() {
            return ifOr( 3 );
        }

        @Export
        static int ifOr5() {
            return ifOr( 5 );
        }

        @Export
        static int ifOr7() {
            return ifOr( 7 );
        }

        private static int ifOr( int condition ) {
            int result;
            if( condition == 1 || condition == 3 || condition == 5 || condition == 7 ) {
                result = 42;
            } else {
                result = 76;
            }
            return result;
        }

        @Export
        static int ifAndOr0() {
            return ifAndOr( 0 );
        }

        @Export
        static int ifAndOr2() {
            return ifAndOr( 2 );
        }

        @Export
        static int ifAndOr4() {
            return ifAndOr( 4 );
        }

        @Export
        static int ifAndOr6() {
            return ifAndOr( 6 );
        }

        @Export
        static int ifAndOr8() {
            return ifAndOr( 8 );
        }

        private static int ifAndOr( int condition ) {
            int result;
            if( (condition >= 1 && condition <= 3) || (condition >= 5 && condition <= 7) ) {
                result = 42;
            } else {
                result = 76;
            }
            return result;
        }

        @Export
        private static int ifAndOrComplex() {
            int b1 = 0;
            int b2 = 0;
            int result;
            if( (b1 == 0xf0 && (b2  < 0x90 || b2 > 0xbf)) ||
                   (b1 == 0xf4 && (b2 & 0xf0) != 0x80) ||
                   (b2 & 0xc0) != 0x80) {
                result = 13;
            } else {
                result = 42;
            }
            return result;
        }

        @Export
        private static int ifAndOrComplex2() {
            int result = ifAndOrComplex2Impl( false, false, false );
            result = result * 10 + ifAndOrComplex2Impl( true, false, false );
            result = result * 10 + ifAndOrComplex2Impl( true, true, false );
            result = result * 10 + ifAndOrComplex2Impl( true, false, true );
            return result;
        }

        private static int ifAndOrComplex2Impl( boolean a, boolean b, boolean c ) {
            int result = 13;
            if( a && (b || c)) {
                result = 42;
            } else {
                result = 17;
            }
            return result;
        }

        private static int ifWithoutElseAndLoop;

        @Export
        static int ifWithoutElseAndLoop() {
            int n = 1;
            // because some compiler (Eclipse) move the loop condition to the end of the loop. Then there can be an optimization that the if jump to the end of the loop.
            if( ifWithoutElseAndLoop != 1 ) {
                ifWithoutElseAndLoop = 1;
            }
            while( n < 10 ) {
                ifWithoutElseAndLoop *= n++;
            }
            return ifWithoutElseAndLoop;
        }

        @Export
        static int ifOrWithMulti() {
            int len = 4;

            // the GOTO before the ELSE is not related to the main IF condition 
            if( (len == 4 || len == 9) ) {
                if( len == 9 ) {
                    len = 13;
                } else {
                    len = 42;
                }
            }
            return len;
        }

        @Export
        static int ifMultipleInsideThen() {
            int result = 0;
            if( (result == 7) || (result == 13) ) {
                // multiple IF inside the primary IF
                if( result == -1 ) {
                    result = 1;
                } else {
                    result = 2;
                }

                if( result > result ) {
                    result = 3;
                }
            } else {
                result = 4;
            }
            return result;
        }

        @Export
        static int ifWithConditionalInsideThen() {
            int val = 42;
            int result = 0;
            if( val > 20 ) {
                if( val > 21 ) {
                    result = val == 42 ? 4 : 5;
                }
            } else {
                result = 3;
            }
            return result + 13;
        }

        @Export
        static int conditionalInsideIf_1() {
            return conditionalInsideIf( null, null, null );
        }

        @Export
        static int conditionalInsideIf_2() {
            return conditionalInsideIf( null, null, "foo" );
        }

        @Export
        static int conditionalInsideIf_3() {
            return conditionalInsideIf( "foo", null, null );
        }

        @Export
        static int conditionalInsideIf_4() {
            return conditionalInsideIf( null, "foo", null );
        }

        static int conditionalInsideIf( Object a, Object b, Object c ) {
            if( (a == null ? b == null : a == b ) ) {
                return c == null ? 1 : 2;
            } else {
                return 3;
            }
        }

        @Export
        static int ifWithReturn8() {
            return ifWithReturn( 8, 0 );
        }

        @Export
        static int ifWithReturn17() {
            return ifWithReturn( 8, 13 );
        }

        @Export
        static int ifWithReturn21() {
            return ifWithReturn( 8, 5 );
        }

        @Export
        static int ifWithReturn27() {
            return ifWithReturn( 0, 0 );
        }

        @Export
        static int ifWithReturn28() {
            return ifWithReturn( 0, 1 );
        }

        private static int ifWithReturn( int a, int b ) {
            if( a > 7 ) {
                if( b > 1 ) {
                    if( b == 13 ) {
                        return 17;
                    } else {
                        return 21;
                    }
                }
            } else {
                if( a == b ) {
                    return 27;
                } else {
                    return 28;
                }
            }
            return a;
        }

        @Export
        static int stringSwitchNormalFoo() {
            return stringSwitchNormal( "foo" );
        }

        @Export
        static int stringSwitchNormalBar() {
            return stringSwitchNormal( "bar" );
        }

        @Export
        static int stringSwitchNormalDefault() {
            return stringSwitchNormal( "default" );
        }

        private static int stringSwitchNormal( String tagName ) {
            switch( tagName ) {
                case "foo":
                    return 1;
                case "bar":
                    return 2;
                default:
                    return 3;
            }
        }

        @Export
        static int stringSwitchReverseFoo() {
            return stringSwitchReverse( "foo" );
        }

        @Export
        static int stringSwitchReverseBar() {
            return stringSwitchReverse( "bar" );
        }

        @Export
        static int stringSwitchReverseDefault() {
            return stringSwitchReverse( "default" );
        }

        private static int stringSwitchReverse( String tagName ) {
            switch( tagName ) {
                default:
                    return 3;
                case "bar":
                    return 2;
                case "foo":
                    return 1;
            }
        }

        @Export
        static int stringSwitchContinue1() {
            return stringSwitchContinue( "1" );
        }

        @Export
        static int stringSwitchContinue2() {
            return stringSwitchContinue( "2" );
        }

        @Export
        static int stringSwitchContinueDefault() {
            return stringSwitchContinue( "8" );
        }

        /**
         * Strings have continue hash codes that a compiler could use a tableswitch.
         */
        private static int stringSwitchContinue( String tagName ) {
            switch( tagName ) {
                case "1":
                    return 1;
                case "2":
                    return 2;
                case "3":
                    return 3;
                case "4":
                    return 4;
                case "5":
                    return 5;
                case "6":
                    return 7;
                default:
                    return 8;
            }
        }

        @Export
        static int switchBreakInNestedIf() {
            int result = 0;
            // every case and the default after the case with the nested IF must be reached
            for( int ch = 47; ch <= 54; ch++ ) {
                result = result * 3 + switchBreakInNestedIf( ch, false, true, 0, 0, 0 ) % 3;
            }
            result = result * 10 + switchBreakInNestedIf( 49, true, true, 0, 0, 0 ); // break
            result = result * 10 + switchBreakInNestedIf( 49, false, true, 1, 2, 3 ); // return 20
            result = result * 10 + switchBreakInNestedIf( 49, false, true, 1, 2, 0 ); // break from nested IF
            result = result * 10 + switchBreakInNestedIf( 49, false, true, 1, 0, 0 ); // 30 + p1 + 1
            result = result * 10 + switchBreakInNestedIf( 49, false, false, 1, 0, 0 ); // -1
            return result;
        }

        /**
         * A tableswitch with a break from inside of nested IFs like in java.util.regex.Pattern.escape() of Java 11. The
         * nested IFs must not move the blocks of the following cases.
         */
        private static int switchBreakInNestedIf( int ch, boolean inclass, boolean create, int p1, int p2, int p3 ) {
            switch( ch ) {
                case '0':
                    return 10;
                case '1':
                    if( inclass ) {
                        break;
                    }
                    if( create ) {
                        if( p1 == 1 ) {
                            if( p2 == 2 ) {
                                if( p3 == 3 ) {
                                    return 20;
                                }
                                break;
                            }
                            p1++;
                        }
                        return 30 + p1;
                    }
                    return -1;
                case '2':
                    return 40;
                case '3':
                case '4':
                    return 50;
                case '5':
                    return 61;
                default:
                    return ch;
            }
            return -2;
        }

        @Export
        static int switchContinueInIfElse() {
            int result = 0;
            result = result * 31 + switchContinueInIfElse( "(0" ); // group first, head is null
            result = result * 31 + switchContinueInIfElse( "a(0" ); // group after an atom
            result = result * 31 + switchContinueInIfElse( "((.0" );
            result = result * 31 + switchContinueInIfElse( "[$(|" );
            return result;
        }

        /**
         * A lookupswitch with a continue from the IF and the ELSE branch in a case like in
         * java.util.regex.Pattern.sequence() of Java 11.
         */
        private static int switchContinueInIfElse( String pattern ) {
            int[] temp = new int[pattern.length() + 2];
            for( int i = 0; i < pattern.length(); i++ ) {
                temp[i] = pattern.charAt( i );
            }
            int cursor = 0;
            int head = 0;
            int tail = 0;
            int node;
            int count = 0;
            LOOP: for( ;; ) {
                int ch = temp[cursor];
                switch( ch ) {
                    case '(':
                        cursor++;
                        node = cursor < 0 ? 0 : cursor;
                        if( node == 0 ) {
                            continue;
                        }
                        if( head == 0 ) {
                            head = node;
                        } else {
                            count += tail;
                        }
                        tail = node * 2;
                        count++;
                        continue;
                    case '$':
                        cursor++;
                        node = 3;
                        break;
                    case ')':
                    case '|':
                        break LOOP;
                    case '*':
                    case '+':
                    case '?':
                        return -1;
                    case '.':
                        cursor++;
                        node = 4;
                        break;
                    case '[':
                        cursor++;
                        node = 5;
                        break;
                    case '\\':
                        cursor++;
                        node = 6;
                        break;
                    case '^':
                        cursor++;
                        node = 7;
                        break;
                    case ']':
                    case '}':
                        cursor++;
                        node = 8;
                        break;
                    case 0:
                        if( cursor >= pattern.length() ) {
                            break LOOP;
                        }
                        // fall through
                    default:
                        cursor++;
                        node = 9;
                        break;
                }
                node = node * 2;
                if( head == 0 ) {
                    head = tail = node;
                } else {
                    tail = node;
                }
                count += 10;
            }
            return count * 100 + cursor * 10 + head;
        }

        @Export
        static int lookupSwitchWithoutDefault() {
            int result = 0;
            for( String str : new String[] { "-12", "+3", "45", "NaN", "x", "-0.5", "007" } ) {
                result = result * 31 + lookupSwitchWithoutDefault( str );
            }
            return result;
        }

        /**
         * A lookupswitch without default after an IF and inside a labeled block like in
         * jdk.internal.math.FloatingDecimal.readJavaFormatString() of Java 11. The extra block for the break must not
         * change the jump of the default.
         */
        private static int lookupSwitchWithoutDefault( String in ) {
            boolean isNegative = false;
            boolean signSeen = false;
            char c;
            parseNumber: try {
                in = in.trim();
                int len = in.length();
                if( len == 0 ) {
                    throw new NumberFormatException( "empty String" );
                }
                int i = 0;
                switch( in.charAt( i ) ) {
                    case '-':
                        isNegative = true;
                        // fall through
                    case '+':
                        i++;
                        signSeen = true;
                }
                c = in.charAt( i );
                if( c == 'N' ) {
                    if( len - i == 3 ) {
                        return 2;
                    }
                    break parseNumber;
                } else if( c == 'I' ) {
                    if( len - i == 8 ) {
                        return isNegative ? 4 : 5;
                    }
                    break parseNumber;
                } else if( c == '0' ) {
                    if( len > i + 1 ) {
                        char ch = in.charAt( i + 1 );
                        if( ch == 'x' || ch == 'X' ) {
                            return 6;
                        }
                    }
                }
                int value = 0;
                int nLeadZero = 0;
                int decPt = -1;
                skipLeadingZerosLoop: while( i < len ) {
                    c = in.charAt( i );
                    if( c == '0' ) {
                        nLeadZero++;
                    } else if( c == '.' ) {
                        if( decPt >= 0 ) {
                            throw new NumberFormatException( "multiple points" );
                        }
                        decPt = i;
                    } else {
                        break skipLeadingZerosLoop;
                    }
                    i++;
                }
                digitLoop: while( i < len ) {
                    c = in.charAt( i );
                    if( c >= '0' && c <= '9' ) {
                        value = value * 10 + c - '0';
                    } else if( c == '.' ) {
                        if( decPt >= 0 ) {
                            throw new NumberFormatException( "multiple points" );
                        }
                        decPt = i;
                    } else {
                        break digitLoop;
                    }
                    i++;
                }
                if( value == 0 && nLeadZero == 0 ) {
                    break parseNumber;
                }
                if( i < len ) {
                    break parseNumber;
                }
                return (isNegative ? 50 - value : value) * 2 + (signSeen ? 1 : 0) + (decPt >= 0 ? 100 : 0);
            } catch( StringIndexOutOfBoundsException ex ) {
                // ignore
            }
            return 3;
        }

        /**
         * A conditional operator inside a string concatenation as method parameter in the ELSE block, like in the
         * parser of JSqlParser (IntervalExpression).
         */
        @Export
        static int conditionalInConcatInElse() {
            return conditionalInConcatInElse( 0, true ) * 1000 + conditionalInConcatInElse( 1, true ) * 10 + conditionalInConcatInElse( 1, false ); // 3032
        }

        private static int conditionalInConcatInElse( int result, boolean signed ) {
            String token = "42";
            if( result == 0 ) {
                result = 3;
            } else {
                result = length( (signed ? "-" : "") + token );
            }
            return result;
        }

        private static int length( String str ) {
            return str.length();
        }

        /**
         * A tableswitch with 256 cases and the default as first case. It calculate a CRC32 with the switch as lookup
         * table.
         */
        @Export
        static int tableSwitchLarge() {
            byte[] data = { 1, 2, 3, 4, 5, 6, -1, -128, 127, 0 };
            int crc = 0 ^ (-1);
            for( int i = 0; i < data.length; i++ ) {
                int val;
                switch( (crc ^ data[i]) & 0xFF ) {
                    default: val = 0x0;break;
                    case 1: val = 0x77073096;break;
                    case 2: val = 0xee0e612c;break;
                    case 3: val = 0x990951ba;break;
                    case 4: val = 0x76dc419;break;
                    case 5: val = 0x706af48f;break;
                    case 6: val = 0xe963a535;break;
                    case 7: val = 0x9e6495a3;break;
                    case 8: val = 0xedb8832;break;
                    case 9: val = 0x79dcb8a4;break;
                    case 10: val = 0xe0d5e91e;break;
                    case 11: val = 0x97d2d988;break;
                    case 12: val = 0x9b64c2b;break;
                    case 13: val = 0x7eb17cbd;break;
                    case 14: val = 0xe7b82d07;break;
                    case 15: val = 0x90bf1d91;break;
                    case 16: val = 0x1db71064;break;
                    case 17: val = 0x6ab020f2;break;
                    case 18: val = 0xf3b97148;break;
                    case 19: val = 0x84be41de;break;
                    case 20: val = 0x1adad47d;break;
                    case 21: val = 0x6ddde4eb;break;
                    case 22: val = 0xf4d4b551;break;
                    case 23: val = 0x83d385c7;break;
                    case 24: val = 0x136c9856;break;
                    case 25: val = 0x646ba8c0;break;
                    case 26: val = 0xfd62f97a;break;
                    case 27: val = 0x8a65c9ec;break;
                    case 28: val = 0x14015c4f;break;
                    case 29: val = 0x63066cd9;break;
                    case 30: val = 0xfa0f3d63;break;
                    case 31: val = 0x8d080df5;break;
                    case 32: val = 0x3b6e20c8;break;
                    case 33: val = 0x4c69105e;break;
                    case 34: val = 0xd56041e4;break;
                    case 35: val = 0xa2677172;break;
                    case 36: val = 0x3c03e4d1;break;
                    case 37: val = 0x4b04d447;break;
                    case 38: val = 0xd20d85fd;break;
                    case 39: val = 0xa50ab56b;break;
                    case 40: val = 0x35b5a8fa;break;
                    case 41: val = 0x42b2986c;break;
                    case 42: val = 0xdbbbc9d6;break;
                    case 43: val = 0xacbcf940;break;
                    case 44: val = 0x32d86ce3;break;
                    case 45: val = 0x45df5c75;break;
                    case 46: val = 0xdcd60dcf;break;
                    case 47: val = 0xabd13d59;break;
                    case 48: val = 0x26d930ac;break;
                    case 49: val = 0x51de003a;break;
                    case 50: val = 0xc8d75180;break;
                    case 51: val = 0xbfd06116;break;
                    case 52: val = 0x21b4f4b5;break;
                    case 53: val = 0x56b3c423;break;
                    case 54: val = 0xcfba9599;break;
                    case 55: val = 0xb8bda50f;break;
                    case 56: val = 0x2802b89e;break;
                    case 57: val = 0x5f058808;break;
                    case 58: val = 0xc60cd9b2;break;
                    case 59: val = 0xb10be924;break;
                    case 60: val = 0x2f6f7c87;break;
                    case 61: val = 0x58684c11;break;
                    case 62: val = 0xc1611dab;break;
                    case 63: val = 0xb6662d3d;break;
                    case 64: val = 0x76dc4190;break;
                    case 65: val = 0x1db7106;break;
                    case 66: val = 0x98d220bc;break;
                    case 67: val = 0xefd5102a;break;
                    case 68: val = 0x71b18589;break;
                    case 69: val = 0x6b6b51f;break;
                    case 70: val = 0x9fbfe4a5;break;
                    case 71: val = 0xe8b8d433;break;
                    case 72: val = 0x7807c9a2;break;
                    case 73: val = 0xf00f934;break;
                    case 74: val = 0x9609a88e;break;
                    case 75: val = 0xe10e9818;break;
                    case 76: val = 0x7f6a0dbb;break;
                    case 77: val = 0x86d3d2d;break;
                    case 78: val = 0x91646c97;break;
                    case 79: val = 0xe6635c01;break;
                    case 80: val = 0x6b6b51f4;break;
                    case 81: val = 0x1c6c6162;break;
                    case 82: val = 0x856530d8;break;
                    case 83: val = 0xf262004e;break;
                    case 84: val = 0x6c0695ed;break;
                    case 85: val = 0x1b01a57b;break;
                    case 86: val = 0x8208f4c1;break;
                    case 87: val = 0xf50fc457;break;
                    case 88: val = 0x65b0d9c6;break;
                    case 89: val = 0x12b7e950;break;
                    case 90: val = 0x8bbeb8ea;break;
                    case 91: val = 0xfcb9887c;break;
                    case 92: val = 0x62dd1ddf;break;
                    case 93: val = 0x15da2d49;break;
                    case 94: val = 0x8cd37cf3;break;
                    case 95: val = 0xfbd44c65;break;
                    case 96: val = 0x4db26158;break;
                    case 97: val = 0x3ab551ce;break;
                    case 98: val = 0xa3bc0074;break;
                    case 99: val = 0xd4bb30e2;break;
                    case 100: val = 0x4adfa541;break;
                    case 101: val = 0x3dd895d7;break;
                    case 102: val = 0xa4d1c46d;break;
                    case 103: val = 0xd3d6f4fb;break;
                    case 104: val = 0x4369e96a;break;
                    case 105: val = 0x346ed9fc;break;
                    case 106: val = 0xad678846;break;
                    case 107: val = 0xda60b8d0;break;
                    case 108: val = 0x44042d73;break;
                    case 109: val = 0x33031de5;break;
                    case 110: val = 0xaa0a4c5f;break;
                    case 111: val = 0xdd0d7cc9;break;
                    case 112: val = 0x5005713c;break;
                    case 113: val = 0x270241aa;break;
                    case 114: val = 0xbe0b1010;break;
                    case 115: val = 0xc90c2086;break;
                    case 116: val = 0x5768b525;break;
                    case 117: val = 0x206f85b3;break;
                    case 118: val = 0xb966d409;break;
                    case 119: val = 0xce61e49f;break;
                    case 120: val = 0x5edef90e;break;
                    case 121: val = 0x29d9c998;break;
                    case 122: val = 0xb0d09822;break;
                    case 123: val = 0xc7d7a8b4;break;
                    case 124: val = 0x59b33d17;break;
                    case 125: val = 0x2eb40d81;break;
                    case 126: val = 0xb7bd5c3b;break;
                    case 127: val = 0xc0ba6cad;break;
                    case 128: val = 0xedb88320;break;
                    case 129: val = 0x9abfb3b6;break;
                    case 130: val = 0x3b6e20c;break;
                    case 131: val = 0x74b1d29a;break;
                    case 132: val = 0xead54739;break;
                    case 133: val = 0x9dd277af;break;
                    case 134: val = 0x4db2615;break;
                    case 135: val = 0x73dc1683;break;
                    case 136: val = 0xe3630b12;break;
                    case 137: val = 0x94643b84;break;
                    case 138: val = 0xd6d6a3e;break;
                    case 139: val = 0x7a6a5aa8;break;
                    case 140: val = 0xe40ecf0b;break;
                    case 141: val = 0x9309ff9d;break;
                    case 142: val = 0xa00ae27;break;
                    case 143: val = 0x7d079eb1;break;
                    case 144: val = 0xf00f9344;break;
                    case 145: val = 0x8708a3d2;break;
                    case 146: val = 0x1e01f268;break;
                    case 147: val = 0x6906c2fe;break;
                    case 148: val = 0xf762575d;break;
                    case 149: val = 0x806567cb;break;
                    case 150: val = 0x196c3671;break;
                    case 151: val = 0x6e6b06e7;break;
                    case 152: val = 0xfed41b76;break;
                    case 153: val = 0x89d32be0;break;
                    case 154: val = 0x10da7a5a;break;
                    case 155: val = 0x67dd4acc;break;
                    case 156: val = 0xf9b9df6f;break;
                    case 157: val = 0x8ebeeff9;break;
                    case 158: val = 0x17b7be43;break;
                    case 159: val = 0x60b08ed5;break;
                    case 160: val = 0xd6d6a3e8;break;
                    case 161: val = 0xa1d1937e;break;
                    case 162: val = 0x38d8c2c4;break;
                    case 163: val = 0x4fdff252;break;
                    case 164: val = 0xd1bb67f1;break;
                    case 165: val = 0xa6bc5767;break;
                    case 166: val = 0x3fb506dd;break;
                    case 167: val = 0x48b2364b;break;
                    case 168: val = 0xd80d2bda;break;
                    case 169: val = 0xaf0a1b4c;break;
                    case 170: val = 0x36034af6;break;
                    case 171: val = 0x41047a60;break;
                    case 172: val = 0xdf60efc3;break;
                    case 173: val = 0xa867df55;break;
                    case 174: val = 0x316e8eef;break;
                    case 175: val = 0x4669be79;break;
                    case 176: val = 0xcb61b38c;break;
                    case 177: val = 0xbc66831a;break;
                    case 178: val = 0x256fd2a0;break;
                    case 179: val = 0x5268e236;break;
                    case 180: val = 0xcc0c7795;break;
                    case 181: val = 0xbb0b4703;break;
                    case 182: val = 0x220216b9;break;
                    case 183: val = 0x5505262f;break;
                    case 184: val = 0xc5ba3bbe;break;
                    case 185: val = 0xb2bd0b28;break;
                    case 186: val = 0x2bb45a92;break;
                    case 187: val = 0x5cb36a04;break;
                    case 188: val = 0xc2d7ffa7;break;
                    case 189: val = 0xb5d0cf31;break;
                    case 190: val = 0x2cd99e8b;break;
                    case 191: val = 0x5bdeae1d;break;
                    case 192: val = 0x9b64c2b0;break;
                    case 193: val = 0xec63f226;break;
                    case 194: val = 0x756aa39c;break;
                    case 195: val = 0x26d930a;break;
                    case 196: val = 0x9c0906a9;break;
                    case 197: val = 0xeb0e363f;break;
                    case 198: val = 0x72076785;break;
                    case 199: val = 0x5005713;break;
                    case 200: val = 0x95bf4a82;break;
                    case 201: val = 0xe2b87a14;break;
                    case 202: val = 0x7bb12bae;break;
                    case 203: val = 0xcb61b38;break;
                    case 204: val = 0x92d28e9b;break;
                    case 205: val = 0xe5d5be0d;break;
                    case 206: val = 0x7cdcefb7;break;
                    case 207: val = 0xbdbdf21;break;
                    case 208: val = 0x86d3d2d4;break;
                    case 209: val = 0xf1d4e242;break;
                    case 210: val = 0x68ddb3f8;break;
                    case 211: val = 0x1fda836e;break;
                    case 212: val = 0x81be16cd;break;
                    case 213: val = 0xf6b9265b;break;
                    case 214: val = 0x6fb077e1;break;
                    case 215: val = 0x18b74777;break;
                    case 216: val = 0x88085ae6;break;
                    case 217: val = 0xff0f6a70;break;
                    case 218: val = 0x66063bca;break;
                    case 219: val = 0x11010b5c;break;
                    case 220: val = 0x8f659eff;break;
                    case 221: val = 0xf862ae69;break;
                    case 222: val = 0x616bffd3;break;
                    case 223: val = 0x166ccf45;break;
                    case 224: val = 0xa00ae278;break;
                    case 225: val = 0xd70dd2ee;break;
                    case 226: val = 0x4e048354;break;
                    case 227: val = 0x3903b3c2;break;
                    case 228: val = 0xa7672661;break;
                    case 229: val = 0xd06016f7;break;
                    case 230: val = 0x4969474d;break;
                    case 231: val = 0x3e6e77db;break;
                    case 232: val = 0xaed16a4a;break;
                    case 233: val = 0xd9d65adc;break;
                    case 234: val = 0x40df0b66;break;
                    case 235: val = 0x37d83bf0;break;
                    case 236: val = 0xa9bcae53;break;
                    case 237: val = 0xdebb9ec5;break;
                    case 238: val = 0x47b2cf7f;break;
                    case 239: val = 0x30b5ffe9;break;
                    case 240: val = 0xbdbdf21c;break;
                    case 241: val = 0xcabac28a;break;
                    case 242: val = 0x53b39330;break;
                    case 243: val = 0x24b4a3a6;break;
                    case 244: val = 0xbad03605;break;
                    case 245: val = 0xcdd70693;break;
                    case 246: val = 0x54de5729;break;
                    case 247: val = 0x23d967bf;break;
                    case 248: val = 0xb3667a2e;break;
                    case 249: val = 0xc4614ab8;break;
                    case 250: val = 0x5d681b02;break;
                    case 251: val = 0x2a6f2b94;break;
                    case 252: val = 0xb40bbe37;break;
                    case 253: val = 0xc30c8ea1;break;
                    case 254: val = 0x5a05df1b;break;
                    case 255: val = 0x2d02ef8d;break;
                }
                crc = (crc >>> 8) ^ val;
            }
            return crc ^ (-1);
        }

        /**
         * A switch with gaps in an IF with an ELSE. The breaks jump behind the ELSE block.
         */
        @Export
        static int lookupSwitchInIfElse() {
            int hash = 0;
            for( int x = 0; x < 3; x++ ) {
                for( int ch = 0; ch < 70; ch++ ) {
                    hash = hash * 31 + lookupSwitchInIfElse( x, ch );
                }
            }
            return hash;
        }

        private static int lookupSwitchInIfElse( int x, int ch ) {
            int result;
            if( x == 1 ) {
                switch( ch ) {
                    case 58:
                        result = 1;
                        break;
                    case 61:
                    case 33:
                        result = 2;
                        if( ch == 61 ) {
                            result = 3;
                        } else {
                            result = 4;
                        }
                        break;
                    case 60:
                        ch = x + 1;
                        if( ch != 61 && ch != 33 ) {
                            result = 6;
                            break;
                        }
                        result = 7;
                        break;
                    default:
                        if( ch == 0 ) {
                            return 10;
                        }
                        result = 11;
                }
            } else {
                result = 12;
            }
            return result;
        }
    }
}
