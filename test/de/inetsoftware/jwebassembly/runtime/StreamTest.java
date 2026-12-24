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
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.ClassRule;
import org.junit.runners.Parameterized.Parameters;

import de.inetsoftware.jwebassembly.ScriptEngine;
import de.inetsoftware.jwebassembly.WasmRule;
import de.inetsoftware.jwebassembly.api.annotation.Export;

/**
 * @author Volker Berlin
 */
public class StreamTest extends AbstractBaseTest {

    @ClassRule
    public static WasmRule rule = new WasmRule( TestClass.class );

    public StreamTest( ScriptEngine script, String method, Object[] params ) {
        super( rule, script, method, params );
    }

    @Parameters( name = "{0}-{1}" )
    public static Collection<Object[]> data() {
        ArrayList<Object[]> list = new ArrayList<>();
        for( ScriptEngine script : ScriptEngine.testEngines() ) {
            addParam( list, script, "mapCollectSize" );
            addParam( list, script, "filter" );
            addParam( list, script, "map" );
            addParam( list, script, "sorted" );
            addParam( list, script, "sortedComparator" );
            addParam( list, script, "collect" );
            addParam( list, script, "joining" );
            addParam( list, script, "reduce" );
            addParam( list, script, "arrayStream" );
            addParam( list, script, "intStreamSum" );
            addParam( list, script, "intStreamFilterMap" );
            addParam( list, script, "mapToIntSum" );
        }
        rule.setTestParameters( list );
        return list;
    }

    static class TestClass {

        private static List<Integer> numbers() {
            List<Integer> list = new ArrayList<>();
            list.add( 5 );
            list.add( 2 );
            list.add( 9 );
            list.add( 4 );
            return list;
        }

        @Export
        static int mapCollectSize() {
            return numbers().stream().map( i -> i + 1 ).collect( Collectors.toList() ).size();
        }

        @Export
        static int filter() {
            return (int)numbers().stream().filter( i -> i > 3 ).count();
        }

        @Export
        static int map() {
            List<Integer> list = numbers().stream().map( i -> i * 10 ).collect( Collectors.toList() );
            return list.get( 0 ) * 100 + list.get( 3 );
        }

        @Export
        static int sorted() {
            int result = 0;
            for( Integer i : numbers().stream().sorted().collect( Collectors.toList() ) ) {
                result = result * 10 + i;
            }
            return result;
        }

        @Export
        static int sortedComparator() {
            int result = 0;
            for( Integer i : numbers().stream().sorted( Comparator.reverseOrder() ).collect( Collectors.toList() ) ) {
                result = result * 10 + i;
            }
            return result;
        }

        @Export
        static int collect() {
            ArrayList<Integer> list = numbers().stream().filter( i -> i != 2 ).collect( Collectors.toCollection( ArrayList::new ) );
            return list.size() * 100 + list.get( 1 );
        }

        @Export
        static String joining() {
            return numbers().stream().map( i -> "n" + i ).collect( Collectors.joining( ", ", "[", "]" ) );
        }

        @Export
        static int reduce() {
            return numbers().stream().reduce( 0, ( a, b ) -> a * 2 + b );
        }

        @Export
        static String arrayStream() {
            return Arrays.stream( new String[] { "c", "a", "b" } ).sorted().collect( Collectors.joining() );
        }

        @Export
        static int intStreamSum() {
            return IntStream.range( 0, 10 ).sum();
        }

        @Export
        static int intStreamFilterMap() {
            return IntStream.of( 1, 2, 3, 4, 5 ).filter( i -> i % 2 == 1 ).map( i -> i * i ).sum();
        }

        @Export
        static int mapToIntSum() {
            return numbers().stream().mapToInt( Integer::intValue ).sum();
        }
    }
}
