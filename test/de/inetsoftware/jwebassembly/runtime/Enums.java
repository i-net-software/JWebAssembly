/*
 * Copyright 2022 - 2026 Volker Berlin (i-net software)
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
import java.util.EnumMap;
import java.util.EnumSet;

import org.junit.ClassRule;
import org.junit.runners.Parameterized.Parameters;

import de.inetsoftware.jwebassembly.ScriptEngine;
import de.inetsoftware.jwebassembly.WasmRule;
import de.inetsoftware.jwebassembly.api.annotation.Export;
import de.inetsoftware.jwebassembly.web.DOMString;
import de.inetsoftware.jwebassembly.web.JSObject;

/**
 * @author Volker Berlin
 */
public class Enums extends AbstractBaseTest {

    @ClassRule
    public static WasmRule rule = new WasmRule( TestClass.class );

    public Enums( ScriptEngine script, String method, Object[] params ) {
        super( rule, script, method, params );
    }

    @Parameters( name = "{0}-{1}" )
    public static Collection<Object[]> data() {
        ArrayList<Object[]> list = new ArrayList<>();
        for( ScriptEngine script : ScriptEngine.testEngines() ) {
            addParam( list, script, "ordinal" );
            addParam( list, script, "name" );
            addParam( list, script, "values" );
            addParam( list, script, "valueOf" );
            addParam( list, script, "enumMap" );
            addParam( list, script, "enumSet" );
            addParam( list, script, "getEnumConstants" );
            addParam( list, script, "getDeclaringClass" );
            addParam( list, script, "getSuperclass" );
        }
        rule.setTestParameters( list );
        return list;
    }

    static class TestClass {

        @Export
        static int ordinal() {
            return TestEnum.Foobar.ordinal();
        }

        @Export
        static DOMString name() {
            return JSObject.domString( TestEnum.Foobar.name() );
        }

        @Export
        static DOMString values() {
            StringBuilder builder = new StringBuilder();
            for( TestEnum testEnum : TestEnum.values() ) {
                builder.append( testEnum.name() );
            }
            return JSObject.domString( builder.toString() );
        }

        @Export
        static DOMString valueOf() {
            return JSObject.domString( TestEnum.valueOf( "Bar" ).toString() );
        }

        @Export
        static int enumMap() {
            EnumMap<TestEnum, Integer> map = new EnumMap<>( TestEnum.class );
            map.put( TestEnum.Bar, 5 );
            map.put( TestEnum.Foobar, 7 );
            return map.get( TestEnum.Bar ) * 100 + map.get( TestEnum.Foobar ) * 10 + map.size();
        }

        @Export
        static int enumSet() {
            EnumSet<TestEnum> set = EnumSet.of( TestEnum.Foo, TestEnum.Foobar );
            int result = set.size() * 10 + (set.contains( TestEnum.Bar ) ? 1 : 0);
            result = result * 10 + EnumSet.allOf( TestEnum.class ).size();
            return result * 10 + EnumSet.complementOf( set ).iterator().next().ordinal();
        }

        @Export
        static int getEnumConstants() {
            TestEnum[] values = TestEnum.class.getEnumConstants();
            int result = values.length * 10 + values[2].ordinal();
            result = result * 10 + BodyEnum.class.getEnumConstants().length;
            return result * 10 + (String.class.getEnumConstants() == null ? 1 : 0);
        }

        @Export
        static int getDeclaringClass() {
            int result = TestEnum.Foo.getDeclaringClass() == TestEnum.class ? 1 : 0;
            // the constant with a body is an instance of a sub class
            result = result * 10 + (BodyEnum.Second.getDeclaringClass() == BodyEnum.class ? 1 : 0);
            result = result * 10 + (BodyEnum.Second.getClass() != BodyEnum.class ? 1 : 0);
            return result * 10 + BodyEnum.Second.value();
        }

        @Export
        static int getSuperclass() {
            int result = TestEnum.class.getSuperclass() == Enum.class ? 1 : 0;
            result = result * 10 + (BodyEnum.Second.getClass().getSuperclass() == BodyEnum.class ? 1 : 0);
            result = result * 10 + (Object.class.getSuperclass() == null ? 1 : 0);
            return result * 10 + (Integer.class.getSuperclass() == Number.class ? 1 : 0);
        }
    }

    static enum TestEnum {
        Foo, Bar, Foobar;
    }

    static enum BodyEnum {
        First,
        Second {
            @Override
            int value() {
                return 7;
            }
        };

        int value() {
            return 3;
        }
    }
}
