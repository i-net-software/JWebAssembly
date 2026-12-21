/*
   Copyright 2026 Volker Berlin (i-net software)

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

import de.inetsoftware.jwebassembly.wasm.AnyType;
import de.inetsoftware.jwebassembly.wasm.ValueType;

/**
 * A call_indirect of a function in the function table. The parameters and the function index (i32) are on the stack.
 * The FunctionName defines only the function type, the called function is selected at runtime with the index.
 *
 * @author Volker Berlin
 */
class WasmCallTableInstruction extends WasmCallInstruction {

    /**
     * Create an instance of a call_indirect instruction
     *
     * @param typeName
     *            a function with the signature of the called functions
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     * @param types
     *            the type manager
     */
    WasmCallTableInstruction( FunctionName typeName, int javaCodePos, int lineNumber, @Nonnull TypeManager types ) {
        super( typeName, javaCodePos, lineNumber, types, false );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void writeTo( @Nonnull ModuleWriter writer ) throws IOException {
        writer.writeVirtualFunctionCall( getFunctionName(), null );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    int getPopCount() {
        return super.getPopCount() + 1; // the function index
    }

    /**
     * {@inheritDoc}
     */
    @Override
    AnyType[] getPopValueTypes() {
        AnyType[] params = super.getPopValueTypes();
        int count = params == null ? 0 : params.length;
        AnyType[] valueTypes = new AnyType[count + 1];
        if( params != null ) {
            System.arraycopy( params, 0, valueTypes, 0, count );
        }
        valueTypes[count] = ValueType.i32;
        return valueTypes;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String toString() {
        return getClass().getSimpleName() + ": call_indirect $" + getFunctionName().signatureName;
    }
}
