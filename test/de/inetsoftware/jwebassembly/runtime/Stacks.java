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
    public static WasmRule rule = new WasmRule( TestClass.class, Node.class );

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
    }

    static class Node {
        Node next;
    }
}
