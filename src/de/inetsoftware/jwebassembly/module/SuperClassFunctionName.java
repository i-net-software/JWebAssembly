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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nonnull;

import de.inetsoftware.classparser.ClassFile;
import de.inetsoftware.classparser.ConstantClass;
import de.inetsoftware.jwebassembly.WasmException;
import de.inetsoftware.jwebassembly.module.TypeManager.StructType;
import de.inetsoftware.jwebassembly.wasm.AnyType;
import de.inetsoftware.jwebassembly.wasm.NumericOperator;
import de.inetsoftware.jwebassembly.wasm.ValueType;
import de.inetsoftware.jwebassembly.wasm.WasmBlockOperator;
import de.inetsoftware.jwebassembly.watparser.WatParser;

/**
 * Implementation of the placeholder Class.superClassIndex(int classIdx) which is used from the replacement of
 * Class.getSuperclass(). It returns the class index of the super class. If the direct super class is not used in the
 * module then the next used super class is returned. The code is created after the scan phase if all types are known.
 * <p>
 * Returns -1 for java.lang.Object, interfaces and primitive types. For all other types like arrays and lambdas the
 * class index of java.lang.Object is returned.
 *
 * @author Volker Berlin
 */
class SuperClassFunctionName extends SyntheticFunctionName {

    static final String           SIGNATURE_NAME = "java/lang/Class.superClassIndex(I)I";

    @Nonnull
    private final TypeManager     types;

    @Nonnull
    private final ClassFileLoader classFileLoader;

    /**
     * Create a new instance.
     *
     * @param types
     *            the type manager
     * @param classFileLoader
     *            the class file loader
     */
    SuperClassFunctionName( @Nonnull TypeManager types, @Nonnull ClassFileLoader classFileLoader ) {
        super( "java/lang/Class", "superClassIndex", "(I)I" );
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
        List<AnyType> sig = new ArrayList<>();
        sig.add( ValueType.i32 ); // the class index
        sig.add( null );
        sig.add( ValueType.i32 ); // return value
        watParser.reset( null, null, sig.iterator() );

        if( !types.isFinish() ) {
            // scan phase, the types are not complete.
            codeBuilder.addBlockInstruction( WasmBlockOperator.UNREACHABLE, null, 0, -1 );
            return codeBuilder;
        }

        List<StructType> structTypes = types.getStructTypes();
        Map<String, StructType> typeByName = new HashMap<>();
        for( StructType type : structTypes ) {
            typeByName.put( type.getName(), type );
        }
        StructType objectType = types.valueOf( "java/lang/Object" );

        int pos = 0;
        try {
            for( StructType type : structTypes ) {
                int superIdx;
                switch( type.getKind() ) {
                    case normal:
                        superIdx = -1;
                        ClassFile classFile = classFileLoader.get( type.getName() );
                        while( classFile != null ) {
                            ConstantClass superClass = classFile.getSuperClass();
                            if( superClass == null ) {
                                break;
                            }
                            StructType superType = typeByName.get( superClass.getName() );
                            if( superType != null ) {
                                superIdx = superType.getClassIndex();
                                break;
                            }
                            classFile = classFileLoader.get( superClass.getName() );
                        }
                        break;
                    case primitive:
                    case Interface:
                    case js:
                        superIdx = -1;
                        break;
                    default:
                        continue; // arrays and lambdas extends java.lang.Object
                }
                if( superIdx == objectType.getClassIndex() ) {
                    continue; // default
                }
                pos += 10;

                // if( classIdx == type.classIndex ) return superIdx;
                codeBuilder.addLoadStoreInstruction( ValueType.i32, true, 0, pos, -1 );
                codeBuilder.addConstInstruction( type.getClassIndex(), ValueType.i32, pos, -1 );
                codeBuilder.addNumericInstruction( NumericOperator.eq, ValueType.i32, pos, -1 );
                codeBuilder.addBlockInstruction( WasmBlockOperator.IF, ValueType.empty, pos, -1 );
                codeBuilder.addConstInstruction( superIdx, ValueType.i32, pos, -1 );
                codeBuilder.addBlockInstruction( WasmBlockOperator.RETURN, null, pos, -1 );
                codeBuilder.addBlockInstruction( WasmBlockOperator.END, null, pos, -1 );
            }
        } catch( IOException ex ) {
            throw WasmException.create( ex, -1 );
        }
        codeBuilder.addConstInstruction( objectType.getClassIndex(), ValueType.i32, pos + 10, -1 );
        return codeBuilder;
    }
}
