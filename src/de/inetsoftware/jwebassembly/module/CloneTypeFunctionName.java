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

import de.inetsoftware.jwebassembly.module.TypeManager.StructType;
import de.inetsoftware.jwebassembly.module.TypeManager.StructTypeKind;
import de.inetsoftware.jwebassembly.wasm.AnyType;
import de.inetsoftware.jwebassembly.wasm.ArrayOperator;
import de.inetsoftware.jwebassembly.wasm.ArrayType;
import de.inetsoftware.jwebassembly.wasm.NamedStorageType;
import de.inetsoftware.jwebassembly.wasm.StructOperator;
import de.inetsoftware.jwebassembly.wasm.ValueType;
import de.inetsoftware.jwebassembly.wasm.WasmBlockOperator;
import de.inetsoftware.jwebassembly.watparser.WatParser;

/**
 * The shallow copy of exactly one type with GC, used from Object.clone(). WebAssembly GC has no generic copy of a
 * struct, struct.new and struct.get need the static type. The function index is saved in the type description of the
 * type (TYPE_DESCRIPTION_CLONE_FUNCTION) and called with call_indirect from {@link CloneFunctionName}. All functions have
 * the same signature (Object)Object.
 * <ul>
 * <li>Array: a new native array with array.copy of the elements
 * <li>Cloneable class: struct.new with all fields
 * </ul>
 * The hash code of the clone is 0, it is a new identity.
 *
 * @author Volker Berlin
 */
class CloneTypeFunctionName extends SyntheticFunctionName {

    @Nonnull
    private final TypeManager types;

    @Nonnull
    private final StructType  type;

    /**
     * Create a new instance.
     *
     * @param types
     *            the type manager
     * @param type
     *            the array type or the type of a cloneable class
     */
    CloneTypeFunctionName( @Nonnull TypeManager types, @Nonnull StructType type ) {
        super( CloneFunctionName.CLASS_NAME, "clone_" + type.getName(), CloneFunctionName.SIGNATURE );
        this.types = types;
        this.type = type;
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
        sig.add( objectType ); // the object to clone
        sig.add( null );
        sig.add( objectType ); // return value
        watParser.reset( null, null, sig.iterator() );

        if( !types.isFinish() ) {
            // scan phase, the fields are not complete. The code does not call any function.
            codeBuilder.addBlockInstruction( WasmBlockOperator.UNREACHABLE, null, 0, -1 );
            return codeBuilder;
        }

        if( type.getKind() == StructTypeKind.array ) {
            addArrayClone( codeBuilder, (ArrayType)type, objectType );
        } else {
            addStructClone( codeBuilder, objectType );
        }
        codeBuilder.addBlockInstruction( WasmBlockOperator.RETURN, null, 0, -1 );
        return codeBuilder;
    }

    /**
     * Add the instructions for the clone of an array. The new array is on the stack.
     *
     * @param codeBuilder
     *            the target
     * @param arrayType
     *            the array type
     * @param objectType
     *            the type of the parameter
     */
    private void addArrayClone( WasmCodeBuilder codeBuilder, ArrayType arrayType, StructType objectType ) {
        List<WasmInstruction> instructions = codeBuilder.getInstructions();
        AnyType componentType = arrayType.getArrayType();
        AnyType nativeType = arrayType.getNativeArrayType();
        NamedStorageType nativeField = arrayType.getNativeFieldName();
        int tempSlot = codeBuilder.getTempVariable( nativeType, 0, 1 );

        // native = new native array( obj.array.length )
        addParamAs( codeBuilder, objectType );
        instructions.add( new WasmStructInstruction( StructOperator.GET, arrayType, nativeField, 0, -1, types ) );
        instructions.add( new WasmArrayInstruction( ArrayOperator.LEN, componentType, types, 0, -1 ) );
        instructions.add( new WasmArrayInstruction( ArrayOperator.NEW_ARRAY, componentType, types, 0, -1 ) );
        codeBuilder.addLoadStoreInstruction( nativeType, false, tempSlot, 0, -1 );

        // array.copy( native, 0, obj.array, 0, native.length )
        codeBuilder.addLoadStoreInstruction( nativeType, true, tempSlot, 0, -1 );
        codeBuilder.addConstInstruction( 0, ValueType.i32, 0, -1 );
        addParamAs( codeBuilder, objectType );
        instructions.add( new WasmStructInstruction( StructOperator.GET, arrayType, nativeField, 0, -1, types ) );
        codeBuilder.addConstInstruction( 0, ValueType.i32, 0, -1 );
        codeBuilder.addLoadStoreInstruction( nativeType, true, tempSlot, 0, -1 );
        instructions.add( new WasmArrayInstruction( ArrayOperator.LEN, componentType, types, 0, -1 ) );
        instructions.add( new WasmArrayInstruction( ArrayOperator.COPY, componentType, types, 0, -1 ) );

        // new wrapper( vtable, hashcode, native )
        codeBuilder.addConstInstruction( arrayType.getVTable(), ValueType.i32, 0, -1 );
        codeBuilder.addConstInstruction( 0, ValueType.i32, 0, -1 );
        codeBuilder.addLoadStoreInstruction( nativeType, true, tempSlot, 0, -1 );
        instructions.add( new WasmStructInstruction( StructOperator.NEW, arrayType, null, 0, -1, types ) );
    }

    /**
     * Add the instructions for the clone of an object. The new object is on the stack.
     *
     * @param codeBuilder
     *            the target
     * @param objectType
     *            the type of the parameter
     */
    private void addStructClone( WasmCodeBuilder codeBuilder, StructType objectType ) {
        List<WasmInstruction> instructions = codeBuilder.getInstructions();
        int tempSlot = codeBuilder.getTempVariable( type, 0, 1 );
        addParamAs( codeBuilder, objectType );
        codeBuilder.addLoadStoreInstruction( type, false, tempSlot, 0, -1 );

        for( NamedStorageType field : type.getFields() ) {
            switch( field.getName() ) {
                case TypeManager.FIELD_VTABLE:
                    codeBuilder.addConstInstruction( type.getVTable(), ValueType.i32, 0, -1 );
                    break;
                case TypeManager.FIELD_HASHCODE:
                    codeBuilder.addConstInstruction( 0, ValueType.i32, 0, -1 ); // new identity
                    break;
                default:
                    codeBuilder.addLoadStoreInstruction( type, true, tempSlot, 0, -1 );
                    instructions.add( new WasmStructInstruction( StructOperator.GET, type, field, 0, -1, types ) );
            }
        }
        instructions.add( new WasmStructInstruction( StructOperator.NEW, type, null, 0, -1, types ) );
    }

    /**
     * Load the parameter and cast it to the type. It is a WebAssembly cast without Java check, because the function was
     * selected over the type description of the object.
     *
     * @param codeBuilder
     *            the target
     * @param objectType
     *            the type of the parameter
     */
    private void addParamAs( WasmCodeBuilder codeBuilder, StructType objectType ) {
        codeBuilder.addLoadStoreInstruction( objectType, true, 0, 0, -1 );
        codeBuilder.getInstructions().add( new WasmStructInstruction( StructOperator.CAST, type, null, 0, -1, types ) );
    }
}
