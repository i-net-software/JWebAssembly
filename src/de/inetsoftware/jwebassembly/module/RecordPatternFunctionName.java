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
package de.inetsoftware.jwebassembly.module;

import java.util.Collections;

import javax.annotation.Nonnull;

import de.inetsoftware.classparser.Member;
import de.inetsoftware.jwebassembly.wasm.AnyType;
import de.inetsoftware.jwebassembly.wasm.StructOperator;
import de.inetsoftware.jwebassembly.wasm.ValueType;
import de.inetsoftware.jwebassembly.wasm.WasmBlockOperator;
import de.inetsoftware.jwebassembly.watparser.WatParser;

/**
 * Call the accessor of a record component for a record pattern. An exception of the accessor is wrapped in a
 * java.lang.MatchException. The function has the record as parameter and returns the value of the component:
 *
 * <pre>
 * try {
 *     return record.component();
 * } catch( Throwable th ) {
 *     throw new MatchException( th.toString(), th );
 * }
 * </pre>
 *
 * The Java compiler creates a try block for every single call of an accessor and one shared catch block at the end of the
 * method. This can not be converted to nested WebAssembly blocks.
 *
 * @author Volker Berlin
 */
class RecordPatternFunctionName extends SyntheticFunctionName {

    private static final String MATCH_EXCEPTION = "java/lang/MatchException";

    @Nonnull
    private final FunctionName  accessor;

    @Nonnull
    private final TypeManager   types;

    /**
     * Create a new instance.
     *
     * @param accessor
     *            the accessor method of the record
     * @param types
     *            the type manager
     */
    RecordPatternFunctionName( @Nonnull Member accessor, @Nonnull TypeManager types ) {
        super( accessor.getClassName(), ".pattern." + accessor.getName(), "(L" + accessor.getClassName() + ';' + accessor.getType().substring( 1 ) );
        this.accessor = new FunctionName( accessor );
        this.types = types;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected boolean hasWasmCode() {
        return true;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected WasmCodeBuilder getCodeBuilder( WatParser watParser ) {
        WasmCodeBuilder codeBuilder = watParser;
        codeBuilder.reset( null, null, getSignature( types ) );

        WasmOptions options = codeBuilder.getOptions();
        int pos = 0;
        if( !options.useEH() ) {
            // without exception handling there is nothing to catch
            addCallAccessor( codeBuilder, pos );
            return codeBuilder;
        }

        AnyType throwable = options.useGC() ? types.valueOf( "java/lang/Throwable" ) : ValueType.externref;
        codeBuilder.addBlockInstruction( WasmBlockOperator.BLOCK, types.blockType( Collections.emptyList(), Collections.singletonList( throwable ) ), pos, -1 );
        codeBuilder.addBlockInstruction( WasmBlockOperator.TRY_TABLE, null, pos, -1 );
        addCallAccessor( codeBuilder, pos );
        codeBuilder.addBlockInstruction( WasmBlockOperator.RETURN, null, pos, -1 );
        codeBuilder.addBlockInstruction( WasmBlockOperator.END, null, pos, -1 );
        codeBuilder.addBlockInstruction( WasmBlockOperator.UNREACHABLE, null, pos, -1 );
        codeBuilder.addBlockInstruction( WasmBlockOperator.END, null, pos, -1 );

        // the exception is on the stack
        pos++;
        int slot = codeBuilder.getTempVariable( throwable, pos, pos + 1 );
        codeBuilder.addLoadStoreInstruction( throwable, false, slot, pos, -1 );
        codeBuilder.addStructInstruction( StructOperator.NEW_DEFAULT, MATCH_EXCEPTION, null, pos, -1 );
        codeBuilder.addDupInstruction( false, pos, -1 );
        codeBuilder.addLoadStoreInstruction( throwable, true, slot, pos, -1 );
        codeBuilder.addCallVirtualInstruction( new FunctionName( "java/lang/Throwable", "toString", "()Ljava/lang/String;" ), pos, -1 );
        codeBuilder.addLoadStoreInstruction( throwable, true, slot, pos, -1 );
        codeBuilder.addCallInstruction( new FunctionName( MATCH_EXCEPTION, "<init>", "(Ljava/lang/String;Ljava/lang/Throwable;)V" ), true, pos, -1 );
        codeBuilder.addBlockInstruction( WasmBlockOperator.THROW, null, pos, -1 );
        return codeBuilder;
    }

    /**
     * Add the call of the accessor method.
     *
     * @param codeBuilder
     *            the target for the instructions
     * @param pos
     *            the code position
     */
    private void addCallAccessor( @Nonnull WasmCodeBuilder codeBuilder, int pos ) {
        codeBuilder.addLoadStoreInstruction( types.valueOf( accessor.className ), true, 0, pos, -1 );
        codeBuilder.addCallVirtualInstruction( accessor, pos, -1 );
    }
}
