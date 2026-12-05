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

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nonnull;

import de.inetsoftware.jwebassembly.javascript.JavaScriptSyntheticFunctionName;
import de.inetsoftware.jwebassembly.module.TypeManager.StructType;
import de.inetsoftware.jwebassembly.wasm.AnyType;
import de.inetsoftware.jwebassembly.wasm.ArrayOperator;
import de.inetsoftware.jwebassembly.wasm.ArrayType;
import de.inetsoftware.jwebassembly.wasm.NumericOperator;
import de.inetsoftware.jwebassembly.wasm.StructOperator;
import de.inetsoftware.jwebassembly.wasm.ValueType;
import de.inetsoftware.jwebassembly.wasm.WasmBlockOperator;
import de.inetsoftware.jwebassembly.watparser.WatParser;

/**
 * Implementation of the placeholder ReplacementForArray.newObjectArray(int componentClassIdx, int length) which is used
 * from java.lang.reflect.Array.newInstance(Class,int) for non primitive component types. The new array must have the
 * exact type of the component class else a later cast like in Arrays.copyOf() fails. The code compares the class index
 * of the component with the component of every array type. The code is created after the scan phase if all types and
 * vtables are known.
 * <p>
 * If there is no array type for the component class in the module then null is returned. The caller then creates an
 * Object[].
 *
 * @author Volker Berlin
 */
class NewObjectArrayFunctionName extends SyntheticFunctionName {

    static final String SIGNATURE_NAME = "de/inetsoftware/jwebassembly/module/nativecode/ReplacementForArray.newObjectArray(II)Ljava/lang/Object;";

    @Nonnull
    private final TypeManager types;

    /**
     * Create a new instance.
     *
     * @param types
     *            the type manager
     */
    NewObjectArrayFunctionName( @Nonnull TypeManager types ) {
        super( "de/inetsoftware/jwebassembly/module/nativecode/ReplacementForArray", "newObjectArray", "(II)Ljava/lang/Object;" );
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
        StructType objectType = types.valueOf( "java/lang/Object" );
        List<AnyType> sig = new ArrayList<>();
        sig.add( ValueType.i32 ); // the class index of the component
        sig.add( ValueType.i32 ); // the length
        sig.add( null );
        sig.add( objectType ); // return value
        watParser.reset( null, null, sig.iterator() );

        boolean useGC = codeBuilder.getOptions().useGC();
        // JavaScript function which create an array object with the given vtable without GC
        FunctionName nonGcNewArray = useGC ? null : new JavaScriptSyntheticFunctionName( "NonGC", "array_new_vtable", () -> //
                        "(v,l)=>Object.seal({0:v,1:0,2:Object.seal(new Array(l).fill(null))})", //
                        ValueType.i32, ValueType.i32, null, ValueType.externref );

        if( !types.isFinish() ) {
            // scan phase, the types are not complete. Register only the needed functions.
            if( nonGcNewArray != null ) {
                codeBuilder.addConstInstruction( 0, ValueType.i32, 0, -1 );
                codeBuilder.addConstInstruction( 0, ValueType.i32, 0, -1 );
                codeBuilder.addCallInstruction( nonGcNewArray, false, 0, -1 );
                codeBuilder.addBlockInstruction( WasmBlockOperator.DROP, null, 0, -1 );
            }
            codeBuilder.addBlockInstruction( WasmBlockOperator.UNREACHABLE, null, 0, -1 );
            return codeBuilder;
        }

        List<WasmInstruction> instructions = codeBuilder.getInstructions();
        int pos = 0;
        for( StructType type : types.getStructTypes() ) {
            if( type.getKind() != TypeManager.StructTypeKind.array ) {
                continue;
            }
            ArrayType arrayType = (ArrayType)type;
            AnyType componentType = arrayType.getArrayType();
            if( !(componentType instanceof StructType) ) {
                continue; // primitive component types are handled in Java code
            }
            pos += 10;

            // if( componentClassIdx == componentType.classIndex ) {
            codeBuilder.addLoadStoreInstruction( ValueType.i32, true, 0, pos, -1 );
            codeBuilder.addConstInstruction( ((StructType)componentType).getClassIndex(), ValueType.i32, pos, -1 );
            codeBuilder.addNumericInstruction( NumericOperator.eq, ValueType.i32, pos, -1 );
            codeBuilder.addBlockInstruction( WasmBlockOperator.IF, ValueType.empty, pos, -1 );

            codeBuilder.addConstInstruction( arrayType.getVTable(), ValueType.i32, pos, -1 );
            if( useGC ) {
                // new wrapper( vtable, hashcode, new native array( length ) )
                codeBuilder.addConstInstruction( 0, ValueType.i32, pos, -1 ); // hashcode
                codeBuilder.addLoadStoreInstruction( ValueType.i32, true, 1, pos, -1 );
                instructions.add( new WasmArrayInstruction( ArrayOperator.NEW_ARRAY, componentType, types, pos, -1 ) );
                instructions.add( new WasmStructInstruction( StructOperator.NEW, arrayType, null, pos, -1, types ) );
            } else {
                codeBuilder.addLoadStoreInstruction( ValueType.i32, true, 1, pos, -1 );
                codeBuilder.addCallInstruction( nonGcNewArray, false, pos, -1 );
            }

            codeBuilder.addBlockInstruction( WasmBlockOperator.RETURN, null, pos, -1 );
            codeBuilder.addBlockInstruction( WasmBlockOperator.END, null, pos, -1 );
        }
        // no array type for this component in the module
        codeBuilder.addStructInstruction( StructOperator.NULL, "java/lang/Object", null, pos + 10, -1 );
        return codeBuilder;
    }
}
