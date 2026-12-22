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
 * Test a module without any string constant. The only strings are the class names from the type descriptions. There must
 * not be a string constant in the TestClass.
 */
public class NoStringConstants extends AbstractBaseTest {

    @ClassRule
    public static WasmRule rule = new WasmRule( TestClass.class, Foo.class );

    public NoStringConstants( ScriptEngine script, String method, Object[] params ) {
        super( rule, script, method, params );
    }

    @Parameters( name = "{0}-{1}" )
    public static Collection<Object[]> data() {
        ArrayList<Object[]> list = new ArrayList<>();
        for( ScriptEngine script : ScriptEngine.testEngines() ) {
            addParam( list, script, "className" );
            addParam( list, script, "classForName" );
            addParam( list, script, "cloneArray" );
        }
        rule.setTestParameters( list );
        return list;
    }

    static class TestClass {

        @Export
        static int className() {
            String name = new Foo().getClass().getName();
            return name.length() * 1000 + name.charAt( name.length() - 1 );
        }

        @Export
        static int classForName() throws ClassNotFoundException {
            Class<?> clazz = new Foo().getClass();
            return Class.forName( clazz.getName() ) == clazz ? 1 : 0;
        }

        @Export
        static int cloneArray() {
            int[] data = { 1, 2, 3 };
            int[] copy = data.clone();
            copy[0] = 5;
            return data[0] * 100 + copy[0] * 10 + copy.length;
        }
    }

    static class Foo {
    }
}
