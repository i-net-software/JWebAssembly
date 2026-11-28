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
import de.inetsoftware.jwebassembly.wasm.AnyType;
import de.inetsoftware.jwebassembly.wasm.ArrayOperator;
import de.inetsoftware.jwebassembly.wasm.ArrayType;
import de.inetsoftware.jwebassembly.wasm.NamedStorageType;
import de.inetsoftware.jwebassembly.wasm.NumericOperator;
import de.inetsoftware.jwebassembly.wasm.StructOperator;
import de.inetsoftware.jwebassembly.wasm.ValueType;
import de.inetsoftware.jwebassembly.wasm.WasmBlockOperator;
import de.inetsoftware.jwebassembly.watparser.WatParser;

/**
 * Implementation of java.lang.Object.clone() with GC. JavaScript can not read or create a WebAssembly GC struct. The
 * clone must have the exact struct type of the original else a later cast fails. That the code compares the vtable of
 * THIS with the vtable of every array type and every class that implements java.lang.Cloneable. The code is created
 * after the scan phase if all types, fields and vtables are known.
 * <ul>
 * <li>Array: a new native array with array.copy of the elements (shallow copy)
 * <li>Cloneable class: struct.new with all fields (shallow copy)
 * <li>Any other type: unreachable, Java would throw a CloneNotSupportedException
 * </ul>
 * The hash code of the clone is 0, it is a new identity.
 *
 * @author Volker Berlin
 */
class CloneFunctionName extends SyntheticFunctionName {

    static final String         SIGNATURE_NAME = "java/lang/Object.clone()Ljava/lang/Object;";

    @Nonnull
    private final TypeManager types;

    /**
     * Create a new instance.
     *
     * @param types
     *            the type manager
     */
    CloneFunctionName( @Nonnull TypeManager types ) {
        super( "java/lang/Object", "clone", "()Ljava/lang/Object;" );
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
    protected boolean istStatic() {
        return false;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected WasmCodeBuilder getCodeBuilder( WatParser watParser ) {
        WasmCodeBuilder codeBuilder = watParser;
        StructType objectType = types.valueOf( "java/lang/Object" );
        List<AnyType> sig = new ArrayList<>();
        sig.add( objectType ); // THIS
        sig.add( null );
        sig.add( objectType ); // return value
        watParser.reset( null, null, sig.iterator() );

        if( !types.isFinish() ) {
            // scan phase, the types are not complete. The code does not call any function.
            codeBuilder.addBlockInstruction( WasmBlockOperator.UNREACHABLE, null, 0, -1 );
            return codeBuilder;
        }

        NamedStorageType vtableField = findField( objectType, TypeManager.FIELD_VTABLE );
        List<WasmInstruction> instructions = codeBuilder.getInstructions();
        int pos = 0;
        for( StructType type : types.getStructTypes() ) {
            boolean isArray;
            switch( type.getKind() ) {
                case array:
                    isArray = true;
                    break;
                case normal:
                    if( !types.isCloneable( type ) ) {
                        continue;
                    }
                    isArray = false;
                    break;
                default:
                    continue;
            }
            pos += 10;
            int vtable = type.getVTable();

            // if( this.vtable == vtable ) {
            codeBuilder.addLoadStoreInstruction( objectType, true, 0, pos, -1 );
            instructions.add( new WasmStructInstruction( StructOperator.GET, objectType, vtableField, pos, -1, types ) );
            codeBuilder.addConstInstruction( vtable, ValueType.i32, pos, -1 );
            codeBuilder.addNumericInstruction( NumericOperator.eq, ValueType.i32, pos, -1 );
            codeBuilder.addBlockInstruction( WasmBlockOperator.IF, ValueType.empty, pos, -1 );

            if( isArray ) {
                addArrayClone( codeBuilder, (ArrayType)type, objectType, pos );
            } else {
                addStructClone( codeBuilder, type, objectType, pos );
            }

            codeBuilder.addBlockInstruction( WasmBlockOperator.RETURN, null, pos, -1 );
            codeBuilder.addBlockInstruction( WasmBlockOperator.END, null, pos, -1 );
        }
        // not cloneable, Java would throw a CloneNotSupportedException
        codeBuilder.addBlockInstruction( WasmBlockOperator.UNREACHABLE, null, pos + 10, -1 );
        return codeBuilder;
    }

    /**
     * Add the instructions for the clone of an array. The new array is on the stack.
     *
     * @param codeBuilder
     *            the target
     * @param type
     *            the array type
     * @param objectType
     *            the type of THIS
     * @param pos
     *            the code position for the instructions
     */
    private void addArrayClone( WasmCodeBuilder codeBuilder, ArrayType type, StructType objectType, int pos ) {
        List<WasmInstruction> instructions = codeBuilder.getInstructions();
        AnyType componentType = type.getArrayType();
        AnyType nativeType = type.getNativeArrayType();
        NamedStorageType nativeField = type.getNativeFieldName();
        int tempSlot = codeBuilder.getTempVariable( nativeType, pos, pos + 1 );

        // native = new native array( this.array.length )
        addThisAs( codeBuilder, type, objectType, pos );
        instructions.add( new WasmStructInstruction( StructOperator.GET, type, nativeField, pos, -1, types ) );
        instructions.add( new WasmArrayInstruction( ArrayOperator.LEN, componentType, types, pos, -1 ) );
        instructions.add( new WasmArrayInstruction( ArrayOperator.NEW_ARRAY, componentType, types, pos, -1 ) );
        codeBuilder.addLoadStoreInstruction( nativeType, false, tempSlot, pos, -1 );

        // array.copy( native, 0, this.array, 0, native.length )
        codeBuilder.addLoadStoreInstruction( nativeType, true, tempSlot, pos, -1 );
        codeBuilder.addConstInstruction( 0, ValueType.i32, pos, -1 );
        addThisAs( codeBuilder, type, objectType, pos );
        instructions.add( new WasmStructInstruction( StructOperator.GET, type, nativeField, pos, -1, types ) );
        codeBuilder.addConstInstruction( 0, ValueType.i32, pos, -1 );
        codeBuilder.addLoadStoreInstruction( nativeType, true, tempSlot, pos, -1 );
        instructions.add( new WasmArrayInstruction( ArrayOperator.LEN, componentType, types, pos, -1 ) );
        instructions.add( new WasmArrayInstruction( ArrayOperator.COPY, componentType, types, pos, -1 ) );

        // new wrapper( vtable, hashcode, native )
        codeBuilder.addConstInstruction( type.getVTable(), ValueType.i32, pos, -1 );
        codeBuilder.addConstInstruction( 0, ValueType.i32, pos, -1 );
        codeBuilder.addLoadStoreInstruction( nativeType, true, tempSlot, pos, -1 );
        instructions.add( new WasmStructInstruction( StructOperator.NEW, type, null, pos, -1, types ) );
    }

    /**
     * Add the instructions for the clone of an object. The new object is on the stack.
     *
     * @param codeBuilder
     *            the target
     * @param type
     *            the type of the class
     * @param objectType
     *            the type of THIS
     * @param pos
     *            the code position for the instructions
     */
    private void addStructClone( WasmCodeBuilder codeBuilder, StructType type, StructType objectType, int pos ) {
        List<WasmInstruction> instructions = codeBuilder.getInstructions();
        int tempSlot = codeBuilder.getTempVariable( type, pos, pos + 1 );
        addThisAs( codeBuilder, type, objectType, pos );
        codeBuilder.addLoadStoreInstruction( type, false, tempSlot, pos, -1 );

        for( NamedStorageType field : type.getFields() ) {
            switch( field.getName() ) {
                case TypeManager.FIELD_VTABLE:
                    codeBuilder.addConstInstruction( type.getVTable(), ValueType.i32, pos, -1 );
                    break;
                case TypeManager.FIELD_HASHCODE:
                    codeBuilder.addConstInstruction( 0, ValueType.i32, pos, -1 ); // new identity
                    break;
                default:
                    codeBuilder.addLoadStoreInstruction( type, true, tempSlot, pos, -1 );
                    instructions.add( new WasmStructInstruction( StructOperator.GET, type, field, pos, -1, types ) );
            }
        }
        instructions.add( new WasmStructInstruction( StructOperator.NEW, type, null, pos, -1, types ) );
    }

    /**
     * Load THIS and cast it to the type. It is a WebAssembly cast without Java check, because the vtable was already
     * compared.
     *
     * @param codeBuilder
     *            the target
     * @param type
     *            the target type
     * @param objectType
     *            the type of THIS
     * @param pos
     *            the code position for the instructions
     */
    private void addThisAs( WasmCodeBuilder codeBuilder, StructType type, StructType objectType, int pos ) {
        codeBuilder.addLoadStoreInstruction( objectType, true, 0, pos, -1 );
        codeBuilder.getInstructions().add( new WasmStructInstruction( StructOperator.CAST, type, null, pos, -1, types ) );
    }

    /**
     * Find a field by name.
     *
     * @param type
     *            the struct type
     * @param name
     *            the field name
     * @return the field
     */
    @Nonnull
    private static NamedStorageType findField( StructType type, String name ) {
        for( NamedStorageType field : type.getFields() ) {
            if( field.getName().equals( name ) ) {
                return field;
            }
        }
        throw new IllegalStateException( "Missing field " + name + " in " + type.getName() );
    }
}
