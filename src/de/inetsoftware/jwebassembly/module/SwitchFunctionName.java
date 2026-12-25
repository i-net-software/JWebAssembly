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

import javax.annotation.Nonnull;

import de.inetsoftware.classparser.ConstantClass;
import de.inetsoftware.classparser.Member;
import de.inetsoftware.classparser.SwitchBootstrap;
import de.inetsoftware.jwebassembly.WasmException;
import de.inetsoftware.jwebassembly.wasm.AnyType;
import de.inetsoftware.jwebassembly.wasm.NumericOperator;
import de.inetsoftware.jwebassembly.wasm.StructOperator;
import de.inetsoftware.jwebassembly.wasm.ValueType;
import de.inetsoftware.jwebassembly.wasm.ValueTypeParser;
import de.inetsoftware.jwebassembly.wasm.WasmBlockOperator;
import de.inetsoftware.jwebassembly.watparser.WatParser;

/**
 * Find the matching label of a switch with patterns. In Java the code is created at runtime from
 * java.lang.runtime.SwitchBootstraps. The function has the parameters:
 * <ul>
 * <li>value - the value of the switch
 * <li>restart - the index of the first label to check. It is greater 0 if the guard (when) of the previous label was false.
 * </ul>
 * It returns the index of the label, -1 if the value is null or the count of labels if there is no match.
 *
 * @author Volker Berlin
 */
class SwitchFunctionName extends SyntheticFunctionName {

    private static final int    VALUE         = 0;

    private static final int    RESTART       = 1;

    private static final String SUPPORT_CLASS = "de/inetsoftware/jwebassembly/module/nativecode/SwitchSupport";

    /** The Java descriptor of the switch value. */
    @Nonnull
    private final String        selectorType;

    @Nonnull
    private final Object[]      labels;

    @Nonnull
    private final TypeManager   types;

    /**
     * Create a new instance.
     *
     * @param bootstrap
     *            the description of the switch
     * @param signature
     *            the signature like "(Ljava/lang/Object;I)I"
     * @param types
     *            the type manager
     */
    SwitchFunctionName( @Nonnull SwitchBootstrap bootstrap, @Nonnull String signature, @Nonnull TypeManager types ) {
        super( bootstrap.getClassName(), '.' + bootstrap.getUniqueName(), signature );
        this.selectorType = signature.substring( 1, signature.lastIndexOf( "I)I" ) );
        this.labels = bootstrap.getLabels( selectorType );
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
        AnyType valueType = new ValueTypeParser( signature, types ).next();

        int pos = 0;
        boolean isPrimitive = selectorType.length() == 1; // a record component since Java 25
        if( !isPrimitive ) {
            // if( value == null ) return -1;
            codeBuilder.addLoadStoreInstruction( valueType, true, VALUE, pos, -1 );
            codeBuilder.addNumericInstruction( NumericOperator.ifnull, ValueType.i32, pos, -1 );
            addIfReturn( codeBuilder, -1, pos );
        }

        for( int i = 0; i < labels.length; i++ ) {
            // if( restart <= i && value matches label ) return i;
            pos++;
            codeBuilder.addLoadStoreInstruction( ValueType.i32, true, RESTART, pos, -1 );
            codeBuilder.addConstInstruction( i, ValueType.i32, pos, -1 );
            codeBuilder.addNumericInstruction( NumericOperator.le, ValueType.i32, pos, -1 );
            codeBuilder.addBlockInstruction( WasmBlockOperator.IF, ValueType.empty, pos, -1 );
            if( isPrimitive ) {
                addPrimitiveMatch( codeBuilder, labels[i], pos );
            } else {
                addMatch( codeBuilder, valueType, labels[i], pos );
            }
            addIfReturn( codeBuilder, i, pos );
            codeBuilder.addBlockInstruction( WasmBlockOperator.END, null, pos, -1 );
        }
        codeBuilder.addConstInstruction( labels.length, ValueType.i32, pos + 1, -1 );
        return codeBuilder;
    }

    /**
     * Add the code that check if the value matches to the label. The result is a boolean on the stack.
     *
     * @param codeBuilder
     *            the target for the instructions
     * @param valueType
     *            the type of the value
     * @param label
     *            the label
     * @param pos
     *            the code position
     */
    private static void addMatch( @Nonnull WasmCodeBuilder codeBuilder, @Nonnull AnyType valueType, Object label, int pos ) {
        codeBuilder.addLoadStoreInstruction( valueType, true, VALUE, pos, -1 );
        if( label instanceof ConstantClass ) {
            codeBuilder.addStructInstruction( StructOperator.INSTANCEOF, ((ConstantClass)label).getName(), null, pos, -1 );
        } else if( label instanceof String ) {
            codeBuilder.addConstInstruction( label, pos, -1 );
            codeBuilder.addCallInstruction( new FunctionName( "java/util/Objects", "equals", "(Ljava/lang/Object;Ljava/lang/Object;)Z" ), false, pos, -1 );
        } else if( label instanceof Integer ) {
            codeBuilder.addConstInstruction( (Integer)label, ValueType.i32, pos, -1 );
            codeBuilder.addCallInstruction( new FunctionName( SUPPORT_CLASS, "isEqual", "(Ljava/lang/Object;I)Z" ), false, pos, -1 );
        } else if( label instanceof Member ) { // enum constant
            codeBuilder.addGlobalInstruction( true, (Member)label, pos, -1 );
            codeBuilder.addNumericInstruction( NumericOperator.ref_eq, ValueType.i32, pos, -1 );
        } else {
            throw new WasmException( "Unsupported label of a switch: " + label, -1 );
        }
    }

    /**
     * Add the code that check if a primitive value matches to the label. The result is a boolean on the stack. Without
     * preview features the Java compiler creates only labels with the type of the value. Such a label matches always.
     *
     * @param codeBuilder
     *            the target for the instructions
     * @param label
     *            the label
     * @param pos
     *            the code position
     */
    private void addPrimitiveMatch( @Nonnull WasmCodeBuilder codeBuilder, Object label, int pos ) {
        if( !(label instanceof Character) || selectorType.charAt( 0 ) != (Character)label ) {
            throw new WasmException( "Unsupported label of a switch with the primitive type " + selectorType + ": " + label, -1 );
        }
        codeBuilder.addConstInstruction( 1, ValueType.i32, pos, -1 );
    }

    /**
     * Add the code: <code>if( value on stack ) return result;</code>
     *
     * @param codeBuilder
     *            the target for the instructions
     * @param result
     *            the return value
     * @param pos
     *            the code position
     */
    private static void addIfReturn( @Nonnull WasmCodeBuilder codeBuilder, int result, int pos ) {
        codeBuilder.addBlockInstruction( WasmBlockOperator.IF, ValueType.empty, pos, -1 );
        codeBuilder.addConstInstruction( result, ValueType.i32, pos, -1 );
        codeBuilder.addBlockInstruction( WasmBlockOperator.RETURN, null, pos, -1 );
        codeBuilder.addBlockInstruction( WasmBlockOperator.END, null, pos, -1 );
    }
}
