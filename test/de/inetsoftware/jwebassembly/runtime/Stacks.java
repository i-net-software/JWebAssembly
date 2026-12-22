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

public class Stacks extends AbstractBaseTest {

    @ClassRule
    public static WasmRule rule = new WasmRule( TestClass.class, Node.class, Foo.class, Base.class, Sub.class, Sub2.class, Other.class );

    public Stacks( ScriptEngine script, String method, Object[] params ) {
        super( rule, script, method, params );
    }

    @Parameters( name = "{0}-{1}" )
    public static Collection<Object[]> data() {
        ArrayList<Object[]> list = new ArrayList<>();
        for( ScriptEngine script : ScriptEngine.testEngines() ) {
            addParam( list, script, "dupInt" );
            addParam( list, script, "dupFloat" );
            addParam( list, script, "dupDouble" );
            addParam( list, script, "dupLong" );
            addParam( list, script, "dupCondition" );
            addParam( list, script, "dupConditionObject" );
            addParam( list, script, "dup2Condition" );
            addParam( list, script, "dup2ConditionArray" );
            addParam( list, script, "callConditionLocal" );
            addParam( list, script, "callConditionNoParam" );
            addParam( list, script, "callConditionNew" );
            addParam( list, script, "callConditionNested" );
            addParam( list, script, "callConditionInterface" );
            addParam( list, script, "callOverwriteThis" );
            addParam( list, script, "arrayConditionGet" );
            addParam( list, script, "arrayConditionSet" );
            addParam( list, script, "arrayConditionLength" );
            addParam( list, script, "lambdaCaptureCall" );
            addParam( list, script, "lambdaCaptureTypes" );
            addParam( list, script, "lambdaConditionCapture" );
            addParam( list, script, "typeConditionArray" );
            addParam( list, script, "typeConditionArrayNested" );
            addParam( list, script, "typeConditionArraySub" );
            addParam( list, script, "typeConditionArrayParam" );
            addParam( list, script, "typeConditionArrayElement" );
            addParam( list, script, "typeConditionArrayElementClass" );
            addParam( list, script, "typeConditionArrayOfArray" );
            addParam( list, script, "typeConditionConstructor" );
            addParam( list, script, "typeConditionConstructorNested" );
            addParam( list, script, "typeConditionArrayInit" );
            addParam( list, script, "dupNullLocal" );
            addParam( list, script, "dupNullField" );
            addParam( list, script, "dupNullArray" );
            addParam( list, script, "dupNullArrayChain" );
            addParam( list, script, "dupNullArrayReturn" );
            addParam( list, script, "dupNullArrayOfArray" );
            addParam( list, script, "dupNullArrayCondition" );
            addParam( list, script, "dupArray" );
        }
        rule.setTestParameters( list );
        return list;
    }

    static class TestClass {

        @Export
        static int dupInt() {
            int a, b, c, d;
            a = b = c = d = 3;
            return b;
        }

        @Export
        static float dupFloat() {
            float a = 1;
            float b = 2;
            a = b = 3.25F;
            return b;
        }

        @Export
        static double dupDouble() {
            double a = 1;
            double b = 2;
            a = b = 3.25;
            return b;
        }

        @Export
        static int dupLong() {
            long a = 1;
            long b = 2;
            a = b = 3;
            return (int)b;
        }

        /** the value null is saved in local variables of different types, dup */
        @Export
        static int dupNullLocal() {
            Node node = new Node();
            String str = "a";
            Node node2 = node;
            node = node2 = null;
            str = null;
            return (node == null ? 1 : 0) + (node2 == null ? 2 : 0) + (str == null ? 4 : 0);
        }

        /** dup_x1 */
        @Export
        static int dupNullField() {
            Node node = new Node();
            Node next = node.next = new Node();
            int result = next == node.next ? 1 : 0;
            next = node.next = null;
            return result + (next == null ? 2 : 0) + (node.next == null ? 4 : 0);
        }

        /** dup_x2 */
        @Export
        static int dupNullArray() {
            Node[] nodes = { new Node(), new Node() };
            Node node = nodes[1];
            node = nodes[1] = null;
            return (node == null ? 1 : 0) + (nodes[1] == null ? 2 : 0) + (nodes[0] == null ? 4 : 0);
        }

        /** a chain of dup_x2 with different array types */
        @Export
        static int dupNullArrayChain() {
            String[] strings = { "a", "b" };
            Object[] objects = { "c", "d" };
            Object obj = objects[0] = strings[1] = null;
            return (obj == null ? 1 : 0) + (objects[0] == null ? 2 : 0) + (strings[1] == null ? 4 : 0) + (strings[0] == null ? 8 : 0);
        }

        private static Node clear( Node[] nodes, int idx ) {
            return nodes[idx] = null;
        }

        /** dup_x2 before a return */
        @Export
        static int dupNullArrayReturn() {
            Node[] nodes = { new Node(), new Node() };
            return (clear( nodes, 0 ) == null ? 1 : 0) + (nodes[0] == null ? 2 : 0) + (nodes[1] == null ? 4 : 0);
        }

        /** the element is an array */
        @Export
        static int dupNullArrayOfArray() {
            int[][] array = { { 1 }, { 2 } };
            int[] element = array[0] = null;
            return (element == null ? 1 : 0) + (array[0] == null ? 2 : 0) + array[1][0] * 10;
        }

        /** a jump between the null constant and dup_x2 */
        @Export
        static int dupNullArrayCondition() {
            Node[] nodes = { new Node(), new Node() };
            Node node = null;
            for( int i = 0; i < 2; i++ ) {
                node = nodes[i] = i == 1 ? null : new Node();
            }
            return (node == null ? 1 : 0) + (nodes[0] == null ? 2 : 0) + (nodes[1] == null ? 4 : 0);
        }

        /** dup_x2 with a value that is not null and dup2_x2 */
        @Export
        static int dupArray() {
            Node[] nodes = new Node[2];
            Node node = nodes[1] = new Node();
            long[] longs = new long[2];
            long value = longs[1] = 42;
            return (node == nodes[1] ? 1 : 0) + (nodes[0] == null ? 2 : 0) + (int)(value + longs[1]) * 10;
        }

        private static int choose( boolean first ) {
            int x = 1;
            int y = 2;
            int a, b;
            a = b = first ? x : y;
            return a * 10 + b;
        }

        /** the value of dup comes from a local variable of only one branch */
        @Export
        static int dupCondition() {
            return choose( true ) * 100 + choose( false );
        }

        private static int chooseObject( boolean first ) {
            Node node = new Node();
            String str = "abc";
            Object a, b;
            a = b = first ? node : str;
            return (a == node ? 1 : 0) + (b == node ? 2 : 0) + (a == str ? 4 : 0) + (b == str ? 8 : 0);
        }

        /** both branches have different types */
        @Export
        static int dupConditionObject() {
            return chooseObject( true ) * 100 + chooseObject( false );
        }

        private static int chooseIndex( boolean first ) {
            int[] data = { 1, 2 };
            int x = 0;
            int y = 1;
            data[first ? x : y] += 5;
            return data[0] * 10 + data[1];
        }

        /** the array index of dup2 comes from a condition */
        @Export
        static int dup2Condition() {
            return chooseIndex( true ) * 100 + chooseIndex( false );
        }

        private static int chooseArray( boolean first ) {
            int[] data1 = { 1, 2 };
            int[] data2 = { 3, 4 };
            int i = 1;
            (first ? data1 : data2)[i] += 5;
            return data1[1] * 10 + data2[1];
        }

        /** the array of dup2 comes from a condition */
        @Export
        static int dup2ConditionArray() {
            return chooseArray( true ) * 1000 + chooseArray( false );
        }

        private static int callVirtual( boolean first ) {
            Base a = new Base();
            Base b = new Sub();
            return (first ? a : b).foo( 1 );
        }

        /** THIS of a virtual call comes from a condition with local variables */
        @Export
        static int callConditionLocal() {
            return callVirtual( true ) * 100 + callVirtual( false );
        }

        private static int callVirtualNoParam( boolean first ) {
            Base a = new Base();
            Base b = new Sub();
            return (first ? a : b).bar();
        }

        /** THIS is the only parameter of the virtual call */
        @Export
        static int callConditionNoParam() {
            return callVirtualNoParam( true ) * 100 + callVirtualNoParam( false );
        }

        private static int callVirtualNew( boolean first ) {
            return (first ? new Base() : new Sub()).foo( 1 );
        }

        /** THIS comes from a condition with new instances */
        @Export
        static int callConditionNew() {
            return callVirtualNew( true ) * 100 + callVirtualNew( false );
        }

        private static int callVirtualNested( int select, boolean param ) {
            Base a = new Base();
            Base b = new Sub();
            Base c = new Sub2();
            return (select == 0 ? a : select == 1 ? b : c).foo( param ? 1 : 2 ) * 100 //
                            + (select < 2 ? select == 0 ? a : b : c).foo( param ? 1 : 2 );
        }

        /** nested conditions for THIS and a condition for the parameter */
        @Export
        static int callConditionNested() {
            int result = 0;
            for( int i = 0; i < 3; i++ ) {
                result = result * 7 + callVirtualNested( i, true );
                result = result * 7 + callVirtualNested( i, false );
            }
            return result;
        }

        private static int callInterface( boolean first ) {
            Foo a = new Base();
            Foo b = new Sub();
            return (first ? a : b).foo( 1 ) * 10 + (first ? new Sub2() : b).foo( 1 );
        }

        /** THIS of an interface call comes from a condition */
        @Export
        static int callConditionInterface() {
            return callInterface( true ) * 1000 + callInterface( false );
        }

        /** the variable of THIS is overwritten in the parameters */
        @Export
        static int callOverwriteThis() {
            Base a = new Base();
            Base b = new Sub();
            return a.foo( (a = b) == b ? 1 : 2 ) * 100 + a.foo( 1 );
        }

        private static int arrayGet( boolean first, int idx ) {
            int[] a = { 1, 2 };
            int[] b = { 3, 4 };
            String[] c = { "a", "bb" };
            String[] d = { "ccc", "dddd" };
            return (first ? a : b)[idx] * 10 + (first ? c : d)[idx].length();
        }

        /** the array comes from a condition */
        @Export
        static int arrayConditionGet() {
            return arrayGet( true, 0 ) * 100 + arrayGet( false, 1 );
        }

        private static int arraySet( boolean first, int idx ) {
            int[] a = { 1, 2 };
            int[] b = { 3, 4 };
            Node[] c = new Node[2];
            Node[] d = new Node[2];
            (first ? a : b)[idx] = 5;
            (first ? c : d)[first ? idx : 0] = first ? new Node() : c[0];
            return a[0] * 1000 + a[1] * 100 + b[0] * 10 + b[1] + (c[idx] == null ? 0 : 10000) + (d[0] == null ? 0 : 20000);
        }

        /** store into an array that comes from a condition */
        @Export
        static int arrayConditionSet() {
            return arraySet( true, 0 ) * 10 + arraySet( false, 1 );
        }

        private static int arrayLength( boolean first ) {
            int[] a = { 1, 2 };
            int[] b = { 3 };
            return (first ? a : b).length;
        }

        @Export
        static int arrayConditionLength() {
            return arrayLength( true ) * 10 + arrayLength( false );
        }

        private static int lambdaCapture( boolean first ) {
            int x = 1;
            int y = 2;
            Base a = new Base();
            Base b = new Sub();
            Base c = first ? a : b;
            Foo foo1 = (first ? a : b)::foo;
            int z = first ? x : y;
            Foo foo2 = p -> c.foo( p ) + z;
            return foo1.foo( 1 ) * 100 + foo2.foo( 1 );
        }

        private static Base create( int count ) {
            return count == 0 ? new Base() : new Sub();
        }

        private static Foo createLambda( byte b, char c, boolean z, long l, double d, Base base, String str ) {
            return x -> x + b + c + (z ? 1 : 0) + (int)l + (int)d + base.foo( 1 ) + str.length();
        }

        /** the captured value of a method reference is the result of a call */
        @Export
        static int lambdaCaptureCall() {
            Foo foo = create( 1 )::foo;
            return foo.foo( 1 );
        }

        /** captured values with different types */
        @Export
        static int lambdaCaptureTypes() {
            return createLambda( (byte)-3, 'a', true, 1000L, 20000.5, create( 1 ), "abc" ).foo( 1 );
        }

        /** the captured value of a method reference comes from a condition */
        @Export
        static int lambdaConditionCapture() {
            return lambdaCapture( true ) * 10000 + lambdaCapture( false );
        }

        private static int conditionArray( int i ) {
            Foo[] foos = i == 0 ? new Base[] { new Sub() } : new Other[] { new Other( 40 ), new Other( 50 ) };
            return foos[0].foo( foos.length );
        }

        /** arrays of different classes, the common type is an array of an interface */
        @Export
        static int typeConditionArray() {
            return conditionArray( 0 ) * 10000 + conditionArray( 1 ) * 100 + conditionArray( 2 );
        }

        private static int conditionArraySub( int i ) {
            Foo[] foos = i == 0 ? new Sub[] { new Sub() } : i == 1 ? new Other[] { new Other( 40 ) } : new Sub2[] { new Sub2(), null };
            return foos[0].foo( foos.length );
        }

        /** arrays with a different deep in the class hierarchy */
        @Export
        static int typeConditionArraySub() {
            return conditionArraySub( 0 ) * 10000 + conditionArraySub( 1 ) * 100 + conditionArraySub( 2 );
        }

        private static int conditionArrayNested( int i ) {
            Foo[] foos = i == 0 ? new Base[] { new Sub() } : i == 1 ? new Other[] { new Other( 40 ) } : new Foo[] { new Base(), null };
            return foos[0].foo( foos.length );
        }

        /** three branches, the last one has the type of the interface */
        @Export
        static int typeConditionArrayNested() {
            return conditionArrayNested( 0 ) * 10000 + conditionArrayNested( 1 ) * 100 + conditionArrayNested( 2 );
        }

        private static int length( Foo[] foos ) {
            return foos.length;
        }

        private static int conditionArrayParam( int i ) {
            return length( i == 0 ? new Base[4] : new Other[i] );
        }

        /** the array is directly a parameter */
        @Export
        static int typeConditionArrayParam() {
            return conditionArrayParam( 0 ) * 10000 + conditionArrayParam( 1 ) * 100 + conditionArrayParam( 2 );
        }

        private static int conditionArrayElement( int i ) {
            return (i == 0 ? new Base[] { new Sub() } : new Other[] { new Other( 40 ) })[0].foo( i );
        }

        /** the type of the array element comes not from the first branch */
        @Export
        static int typeConditionArrayElement() {
            return conditionArrayElement( 0 ) * 10000 + conditionArrayElement( 1 ) * 100 + conditionArrayElement( 2 );
        }

        private static int conditionArrayElementClass( int i ) {
            return (i == 0 ? new Sub[] { new Sub() } : new Sub2[] { new Sub2() })[0].foo( i );
        }

        /** the common type is an array of the super class */
        @Export
        static int typeConditionArrayElementClass() {
            return conditionArrayElementClass( 0 ) * 10000 + conditionArrayElementClass( 1 ) * 100 + conditionArrayElementClass( 2 );
        }

        private static int conditionArrayOfArray( int i ) {
            Foo[][] foos = i == 0 ? new Base[][] { { new Sub() } } : new Other[][] { { new Other( 40 ) }, {} };
            return foos[0][0].foo( foos.length );
        }

        /** arrays with more dimensions */
        @Export
        static int typeConditionArrayOfArray() {
            return conditionArrayOfArray( 0 ) * 10000 + conditionArrayOfArray( 1 ) * 100 + conditionArrayOfArray( 2 );
        }

        private static int conditionConstructor( int i ) {
            Foo foo = i == 0 ? new Other( i > 0 ? 40 : 50 ) : new Base();
            return foo.foo( i );
        }

        /** a condition in the parameters of the first branch */
        @Export
        static int typeConditionConstructor() {
            return conditionConstructor( 0 ) * 10000 + conditionConstructor( 1 ) * 100 + conditionConstructor( 2 );
        }

        private static int conditionConstructorNested( int i ) {
            Foo foo = i == 0 ? new Other( i > 0 || i < -4 ? 40 : 50 ) : i == 1 ? new Other( i > 0 && i < 4 ? 60 : 70 ) : new Base();
            return foo.foo( i );
        }

        /** conditions in the parameters of more branches */
        @Export
        static int typeConditionConstructorNested() {
            return conditionConstructorNested( 0 ) * 10000 + conditionConstructorNested( 1 ) * 100 + conditionConstructorNested( 2 );
        }

        private static int conditionArrayInit( int i ) {
            Object obj = i == 0 ? new int[] { i > 0 ? 1 : 2 } : new Other( 40 );
            return obj instanceof Other ? ((Other)obj).foo( i ) : ((int[])obj)[0];
        }

        /** a condition in the initializer of an array */
        @Export
        static int typeConditionArrayInit() {
            return conditionArrayInit( 0 ) * 10000 + conditionArrayInit( 1 ) * 100 + conditionArrayInit( 2 );
        }
    }

    static class Node {
        Node next;
    }

    interface Foo {
        int foo( int x );
    }

    static class Base implements Foo {
        @Override
        public int foo( int x ) {
            return x + 10;
        }

        int bar() {
            return 11;
        }
    }

    static class Sub extends Base {
        @Override
        public int foo( int x ) {
            return x + 20;
        }

        @Override
        int bar() {
            return 22;
        }
    }

    static class Sub2 extends Base {
        @Override
        public int foo( int x ) {
            return x + 30;
        }
    }

    static class Other implements Foo {
        private final int value;

        Other( int value ) {
            this.value = value;
        }

        @Override
        public int foo( int x ) {
            return x + value;
        }
    }
}
