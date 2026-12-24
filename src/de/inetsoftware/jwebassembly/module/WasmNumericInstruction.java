/*
   Copyright 2018 - 2026 Volker Berlin (i-net software)

   Licensed under the Apache License, Version 2.0 (the "License");
   you may not use this file except in compliance with the License.
   You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.

*/
package de.inetsoftware.jwebassembly.module;

import java.io.IOException;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import de.inetsoftware.jwebassembly.wasm.AnyType;
import de.inetsoftware.jwebassembly.wasm.NumericOperator;
import de.inetsoftware.jwebassembly.wasm.ValueType;

/**
 * WasmInstruction for numeric operation.
 * 
 * @author Volker Berlin
 *
 */
class WasmNumericInstruction extends WasmInstruction {

    NumericOperator         numOp;

    private final ValueType valueType;

    /**
     * If the result of the compare operation must be negated. The opposite operator can not be used for floating point
     * types because with NaN both operators are false.
     */
    private boolean         not;

    /**
     * Create an instance of numeric operation.
     * 
     * @param numOp
     *            the numeric operation
     * @param valueType
     *            the type of the parameters
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    WasmNumericInstruction( @Nullable NumericOperator numOp, @Nullable ValueType valueType, int javaCodePos, int lineNumber ) {
        super( javaCodePos, lineNumber );
        this.numOp = numOp;
        this.valueType = valueType;
    }

    /**
     * If this is an operation with floating point values.
     * 
     * @return true, if float or double
     */
    boolean isFloatingPoint() {
        return valueType == ValueType.f32 || valueType == ValueType.f64;
    }

    /**
     * Negate the boolean result of this compare operation.
     */
    void negateResult() {
        not = !not;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    Type getType() {
        return Type.Numeric;
    }

    /**
     * {@inheritDoc}
     */
    public void writeTo( @Nonnull ModuleWriter writer ) throws IOException {
        writer.writeNumericOperator( numOp, valueType );
        if( not ) {
            writer.writeNumericOperator( NumericOperator.eqz, ValueType.i32 );
        }
    }

    /**
     * {@inheritDoc}
     */
    AnyType getPushValueType() {
        switch( numOp ) {
            case eqz:
            case eq:
            case ne:
            case gt:
            case lt:
            case le:
            case ge:
            case ifnull:
            case ifnonnull:
                return ValueType.i32;
            default:
                return valueType;
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    int getPopCount() {
        switch( numOp ) {
            case eqz:
            case ifnull:
            case ifnonnull:
            case neg:
            case sqrt:
            case abs:
            case ceil:
            case floor:
            case trunc:
            case nearest:
                return 1;
            default:
                return 2;
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    AnyType[] getPopValueTypes() {
        switch( numOp ) {
            case eqz:
            case ifnull:
            case ifnonnull:
            case neg:
            case sqrt:
            case abs:
            case ceil:
            case floor:
            case trunc:
            case nearest:
                return new AnyType[] { ValueType.i32 };
            default:
                return new AnyType[] { valueType, valueType };
        }
    }

    /**
     * Only used for debugging
     */
    @Override
    public String toString() {
        return getClass().getSimpleName() + ": " + valueType + '.' + numOp + (not ? " not" : "");
    }
}
