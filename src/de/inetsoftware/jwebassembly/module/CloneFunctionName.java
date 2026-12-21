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
import de.inetsoftware.jwebassembly.wasm.MemoryOperator;
import de.inetsoftware.jwebassembly.wasm.NamedStorageType;
import de.inetsoftware.jwebassembly.wasm.NumericOperator;
import de.inetsoftware.jwebassembly.wasm.StructOperator;
import de.inetsoftware.jwebassembly.wasm.ValueType;
import de.inetsoftware.jwebassembly.wasm.WasmBlockOperator;
import de.inetsoftware.jwebassembly.watparser.WatParser;

/**
 * Implementation of the placeholder ReplacementForObject.cloneGC(Object) which is used from java.lang.Object.clone()
 * with GC. JavaScript can not read or create a WebAssembly GC struct. The clone must have the exact struct type of the
 * original else a later cast fails. Every array type and every non abstract class that implements java.lang.Cloneable
 * has its own copy function ({@link CloneTypeFunctionName}). Its function index is saved in the type description
 * (TYPE_DESCRIPTION_CLONE_FUNCTION) and is called with call_indirect.
 * <p>
 * If the type has no copy function (index -1) then null is returned and the caller throws a
 * CloneNotSupportedException.
 *
 * @author Volker Berlin
 */
class CloneFunctionName extends SyntheticFunctionName {

    /** the class of the placeholder and of the synthetic copy functions */
    static final String         CLASS_NAME     = "de/inetsoftware/jwebassembly/module/nativecode/ReplacementForObject";

    /** the signature of the placeholder and of all copy functions */
    static final String         SIGNATURE      = "(Ljava/lang/Object;)Ljava/lang/Object;";

    static final String         SIGNATURE_NAME = CLASS_NAME + ".cloneGC" + SIGNATURE;

    @Nonnull
    private final TypeManager types;

    /**
     * Create a new instance.
     *
     * @param types
     *            the type manager
     */
    CloneFunctionName( @Nonnull TypeManager types ) {
        super( CLASS_NAME, "cloneGC", SIGNATURE );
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
     * If a copy function is needed for the type.
     *
     * @param types
     *            the type manager
     * @param type
     *            the type
     * @return true, for arrays and non abstract classes that implement Cloneable
     */
    static boolean needCopyFunction( @Nonnull TypeManager types, @Nonnull StructType type ) {
        switch( type.getKind() ) {
            case array:
                return true;
            case normal:
                return types.isCloneable( type );
            default:
                return false;
        }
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
            // scan phase, the types are not complete. The code does not call any function.
            codeBuilder.addBlockInstruction( WasmBlockOperator.UNREACHABLE, null, 0, -1 );
            return codeBuilder;
        }

        NamedStorageType vtableField = findField( objectType, TypeManager.FIELD_VTABLE );
        List<WasmInstruction> instructions = codeBuilder.getInstructions();
        int funcIdx = codeBuilder.getTempVariable( ValueType.i32, 0, 1 );

        // funcIdx = i32_load[ obj.vtable + TYPE_DESCRIPTION_CLONE_FUNCTION ]
        codeBuilder.addLoadStoreInstruction( objectType, true, 0, 0, -1 );
        instructions.add( new WasmStructInstruction( StructOperator.GET, objectType, vtableField, 0, -1, types ) );
        codeBuilder.addMemoryInstruction( MemoryOperator.load, ValueType.i32, TypeManager.TYPE_DESCRIPTION_CLONE_FUNCTION, 2, 0, -1 );
        codeBuilder.addLoadStoreInstruction( ValueType.i32, false, funcIdx, 0, -1 );

        // if( funcIdx == -1 ) return null; // not cloneable
        codeBuilder.addLoadStoreInstruction( ValueType.i32, true, funcIdx, 0, -1 );
        codeBuilder.addConstInstruction( -1, ValueType.i32, 0, -1 );
        codeBuilder.addNumericInstruction( NumericOperator.eq, ValueType.i32, 0, -1 );
        codeBuilder.addBlockInstruction( WasmBlockOperator.IF, ValueType.empty, 0, -1 );
        codeBuilder.addStructInstruction( StructOperator.NULL, "java/lang/Object", null, 0, -1 );
        codeBuilder.addBlockInstruction( WasmBlockOperator.RETURN, null, 0, -1 );
        codeBuilder.addBlockInstruction( WasmBlockOperator.END, null, 0, -1 );

        // return copyFunction( obj )
        codeBuilder.addLoadStoreInstruction( objectType, true, 0, 0, -1 );
        codeBuilder.addLoadStoreInstruction( ValueType.i32, true, funcIdx, 0, -1 );
        instructions.add( new WasmCallTableInstruction( this, 0, -1, types ) );
        codeBuilder.addBlockInstruction( WasmBlockOperator.RETURN, null, 0, -1 );
        return codeBuilder;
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
