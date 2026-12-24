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

import de.inetsoftware.jwebassembly.EcjClassLoader;
import de.inetsoftware.jwebassembly.ScriptEngine;
import de.inetsoftware.jwebassembly.WasmRule;

/**
 * Test control flow with byte code of the Eclipse compiler. The source of the tested class is
 * test-ecj/de/inetsoftware/jwebassembly/ecj/EcjControlFlow.java
 */
public class EclipseCompilerControlFlow extends AbstractBaseTest {

    @ClassRule
    public static WasmRule rule = new WasmRule( EcjClassLoader.load( "de.inetsoftware.jwebassembly.ecj.EcjControlFlow" ) );

    public EclipseCompilerControlFlow( ScriptEngine script, String method, Object[] params ) {
        super( rule, script, method, params );
    }

    @Parameters( name = "{0}-{1}" )
    public static Collection<Object[]> data() {
        ArrayList<Object[]> list = new ArrayList<>();
        for( ScriptEngine script : ScriptEngine.testEngines() ) {
            addParam( list, script, "whileLoopInElse_3" );
            addParam( list, script, "whileLoopInElse_13" );
            addParam( list, script, "whileLoopInThen_3" );
            addParam( list, script, "whileLoopInThen_13" );
            addParam( list, script, "whileLoopWithAndInElse_3" );
            addParam( list, script, "whileLoopWithAndInElse_13" );
            addParam( list, script, "nestedLoopsInElse_3" );
            addParam( list, script, "nestedLoopsInElse_13" );
            addParam( list, script, "forLoopInElse_3" );
            addParam( list, script, "forLoopInElse_13" );
            addParam( list, script, "whileLoopFloatNaN" );
            addParam( list, script, "whileLoopFloatNumbers" );
            addParam( list, script, "whileLoopDoubleNaN" );
            addParam( list, script, "whileLoopDoubleNumbers" );
            addParam( list, script, "wideThenBranch" );
            addParam( list, script, "wideElseBranch" );
        }
        rule.setTestParameters( list );
        return list;
    }
}
