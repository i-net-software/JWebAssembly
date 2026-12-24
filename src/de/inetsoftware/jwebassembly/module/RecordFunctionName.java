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

import java.io.IOException;

import javax.annotation.Nonnull;

import de.inetsoftware.classparser.ConstantRef;
import de.inetsoftware.classparser.ObjectMethodsBootstrap;
import de.inetsoftware.jwebassembly.WasmException;
import de.inetsoftware.jwebassembly.wasm.NamedStorageType;
import de.inetsoftware.jwebassembly.wasm.NumericOperator;
import de.inetsoftware.jwebassembly.wasm.StructOperator;
import de.inetsoftware.jwebassembly.wasm.ValueType;
import de.inetsoftware.jwebassembly.wasm.WasmBlockOperator;
import de.inetsoftware.jwebassembly.watparser.WatParser;

/**
 * Implementation of the generated methods toString(), hashCode() and equals() of a record. In Java the code is created
 * at runtime from java.lang.runtime.ObjectMethods. The function has the record as first parameter.
 *
 * @author Volker Berlin
 */
class RecordFunctionName extends SyntheticFunctionName {

    private static final String          STRING_BUILDER = "java/lang/StringBuilder";

    @Nonnull
    private final ObjectMethodsBootstrap bootstrap;

    @Nonnull
    private final String                 recordMethod;

    @Nonnull
    private final TypeManager            types;

    @Nonnull
    private final ClassFileLoader        classFileLoader;

    /**
     * Create a new instance.
     *
     * @param bootstrap
     *            the description of the record
     * @param recordMethod
     *            the name of the method: toString, hashCode or equals
     * @param signature
     *            the signature with the record as first parameter
     * @param types
     *            the type manager
     * @param classFileLoader
     *            the class file loader
     */
    RecordFunctionName( @Nonnull ObjectMethodsBootstrap bootstrap, @Nonnull String recordMethod, @Nonnull String signature, @Nonnull TypeManager types, @Nonnull ClassFileLoader classFileLoader ) {
        super( bootstrap.getRecordClassName(), ".record." + recordMethod, signature );
        this.bootstrap = bootstrap;
        this.recordMethod = recordMethod;
        this.types = types;
        this.classFileLoader = classFileLoader;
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
        switch( recordMethod ) {
            case "toString":
                buildToString( codeBuilder );
                break;
            case "hashCode":
                buildHashCode( codeBuilder );
                break;
            case "equals":
                buildEquals( codeBuilder );
                break;
            default:
                throw new WasmException( "Unknown method of a record: " + signatureName, -1 );
        }
        return codeBuilder;
    }

    /**
     * Create the code:
     * <code>new StringBuilder().append("Name[a=").append(this.a).append(", b=").append(this.b).append("]").toString()</code>
     *
     * @param codeBuilder
     *            the target for the instructions
     */
    private void buildToString( @Nonnull WasmCodeBuilder codeBuilder ) {
        String literal;
        try {
            literal = classFileLoader.getClassFile( className ).getSimpleName() + '[';
        } catch( IOException ex ) {
            throw WasmException.create( ex, -1 );
        }

        int pos = 0;
        codeBuilder.addStructInstruction( StructOperator.NEW_DEFAULT, STRING_BUILDER, null, pos, -1 );
        codeBuilder.addDupInstruction( false, pos, -1 );
        codeBuilder.addCallInstruction( new FunctionName( STRING_BUILDER, "<init>", "()V" ), true, pos, -1 );
        for( ConstantRef component : bootstrap.getComponents() ) {
            pos++;
            addAppendString( codeBuilder, literal + component.getName() + '=', pos );
            addGetComponent( codeBuilder, 0, component, pos );
            codeBuilder.addCallInstruction( new FunctionName( STRING_BUILDER, "append", WasmCodeBuilder.getStringBuilderAppendSignature( component.getType() ) ), true, pos, -1 );
            literal = ", ";
        }
        pos++;
        // a record without components has the name not written yet
        addAppendString( codeBuilder, bootstrap.getComponents().length == 0 ? literal + ']' : "]", pos );
        codeBuilder.addCallInstruction( new FunctionName( STRING_BUILDER, "toString", "()Ljava/lang/String;" ), true, pos, -1 );
    }

    /**
     * Append a constant string to the StringBuilder on the stack.
     *
     * @param codeBuilder
     *            the target for the instructions
     * @param str
     *            the constant
     * @param pos
     *            the code position
     */
    private static void addAppendString( @Nonnull WasmCodeBuilder codeBuilder, @Nonnull String str, int pos ) {
        codeBuilder.addConstInstruction( str, pos, -1 );
        codeBuilder.addCallInstruction( new FunctionName( STRING_BUILDER, "append", "(Ljava/lang/String;)Ljava/lang/StringBuilder;" ), true, pos, -1 );
    }

    /**
     * Create the code: <code>(0 * 31 + hash(this.a)) * 31 + hash(this.b)</code>
     *
     * @param codeBuilder
     *            the target for the instructions
     */
    private void buildHashCode( @Nonnull WasmCodeBuilder codeBuilder ) {
        int pos = 0;
        codeBuilder.addConstInstruction( 0, ValueType.i32, pos, -1 );
        for( ConstantRef component : bootstrap.getComponents() ) {
            pos++;
            codeBuilder.addConstInstruction( 31, ValueType.i32, pos, -1 );
            codeBuilder.addNumericInstruction( NumericOperator.mul, ValueType.i32, pos, -1 );
            addGetComponent( codeBuilder, 0, component, pos );
            codeBuilder.addCallInstruction( getHashFunction( component.getType() ), false, pos, -1 );
            codeBuilder.addNumericInstruction( NumericOperator.add, ValueType.i32, pos, -1 );
        }
    }

    /**
     * Get the static method to calculate the hash code of a component.
     *
     * @param type
     *            the Java descriptor of the component
     * @return the function
     */
    @Nonnull
    private static FunctionName getHashFunction( @Nonnull String type ) {
        String wrapper;
        switch( type ) {
            case "Z":
                wrapper = "java/lang/Boolean";
                break;
            case "B":
                wrapper = "java/lang/Byte";
                break;
            case "C":
                wrapper = "java/lang/Character";
                break;
            case "S":
                wrapper = "java/lang/Short";
                break;
            case "I":
                wrapper = "java/lang/Integer";
                break;
            case "J":
                wrapper = "java/lang/Long";
                break;
            case "F":
                wrapper = "java/lang/Float";
                break;
            case "D":
                wrapper = "java/lang/Double";
                break;
            default:
                return new FunctionName( "java/util/Objects", "hashCode", "(Ljava/lang/Object;)I" );
        }
        return new FunctionName( wrapper, "hashCode", '(' + type + ")I" );
    }

    /**
     * Create the code for equals( Object ).
     *
     * @param codeBuilder
     *            the target for the instructions
     */
    private void buildEquals( @Nonnull WasmCodeBuilder codeBuilder ) {
        // if( this == obj ) return true;
        int pos = 0;
        addLoadParameter( codeBuilder, 0, pos );
        addLoadParameter( codeBuilder, 1, pos );
        codeBuilder.addNumericInstruction( NumericOperator.ref_eq, ValueType.i32, pos, -1 );
        addIfReturn( codeBuilder, 1, pos );

        // if( !(obj instanceof ThisRecord) ) return false;
        pos++;
        addLoadParameter( codeBuilder, 1, pos );
        codeBuilder.addStructInstruction( StructOperator.INSTANCEOF, className, null, pos, -1 );
        codeBuilder.addNumericInstruction( NumericOperator.eqz, ValueType.i32, pos, -1 );
        addIfReturn( codeBuilder, 0, pos );

        for( ConstantRef component : bootstrap.getComponents() ) {
            // if( this.component != obj.component ) return false;
            pos++;
            addGetComponent( codeBuilder, 0, component, pos );
            addGetComponent( codeBuilder, 1, component, pos );
            switch( component.getType() ) {
                case "Z":
                case "B":
                case "C":
                case "S":
                case "I":
                    codeBuilder.addNumericInstruction( NumericOperator.ne, ValueType.i32, pos, -1 );
                    break;
                case "J":
                    codeBuilder.addNumericInstruction( NumericOperator.ne, ValueType.i64, pos, -1 );
                    break;
                case "F":
                    // different to == for NaN and -0.0
                    codeBuilder.addCallInstruction( new FunctionName( "java/lang/Float", "compare", "(FF)I" ), false, pos, -1 );
                    break;
                case "D":
                    codeBuilder.addCallInstruction( new FunctionName( "java/lang/Double", "compare", "(DD)I" ), false, pos, -1 );
                    break;
                default:
                    codeBuilder.addCallInstruction( new FunctionName( "java/util/Objects", "equals", "(Ljava/lang/Object;Ljava/lang/Object;)Z" ), false, pos, -1 );
                    codeBuilder.addNumericInstruction( NumericOperator.eqz, ValueType.i32, pos, -1 );
            }
            addIfReturn( codeBuilder, 0, pos );
        }
        codeBuilder.addConstInstruction( 1, ValueType.i32, pos + 1, -1 );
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

    /**
     * Push a parameter on the stack.
     *
     * @param codeBuilder
     *            the target for the instructions
     * @param param
     *            the index of the parameter, 0 - this record, 1 - the other object of equals()
     * @param pos
     *            the code position
     */
    private void addLoadParameter( @Nonnull WasmCodeBuilder codeBuilder, int param, int pos ) {
        codeBuilder.addLoadStoreInstruction( types.valueOf( param == 0 ? className : "java/lang/Object" ), true, param, pos, -1 );
    }

    /**
     * Push the value of a record component on the stack.
     *
     * @param codeBuilder
     *            the target for the instructions
     * @param param
     *            the index of the parameter with the record
     * @param component
     *            the field of the component
     * @param pos
     *            the code position
     */
    private void addGetComponent( @Nonnull WasmCodeBuilder codeBuilder, int param, @Nonnull ConstantRef component, int pos ) {
        addLoadParameter( codeBuilder, param, pos );
        if( param > 0 ) {
            codeBuilder.addStructInstruction( StructOperator.CAST, className, null, pos, -1 );
        }
        codeBuilder.addStructInstruction( StructOperator.GET, className, new NamedStorageType( component, types ), pos, -1 );
    }
}
