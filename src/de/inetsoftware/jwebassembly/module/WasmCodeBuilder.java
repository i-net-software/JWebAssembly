/*
 * Copyright 2018 - 2026 Volker Berlin (i-net software)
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
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Function;

import javax.annotation.Nonnegative;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import de.inetsoftware.classparser.BootstrapMethod;
import de.inetsoftware.classparser.ClassFile;
import de.inetsoftware.classparser.Code;
import de.inetsoftware.classparser.ConstantClass;
import de.inetsoftware.classparser.FieldInfo;
import de.inetsoftware.classparser.LambdaMetaFactoryBootstrap;
import de.inetsoftware.classparser.Member;
import de.inetsoftware.classparser.MethodInfo;
import de.inetsoftware.classparser.ObjectMethodsBootstrap;
import de.inetsoftware.classparser.StringConcatFactoryBootstrap;
import de.inetsoftware.classparser.SwitchBootstrap;
import de.inetsoftware.jwebassembly.WasmException;
import de.inetsoftware.jwebassembly.javascript.NonGC;
import de.inetsoftware.jwebassembly.module.StackInspector.StackValue;
import de.inetsoftware.jwebassembly.module.TypeManager.LambdaType;
import de.inetsoftware.jwebassembly.module.TypeManager.StructType;
import de.inetsoftware.jwebassembly.module.TypeManager.StructTypeKind;
import de.inetsoftware.jwebassembly.module.WasmInstruction.Type;
import de.inetsoftware.jwebassembly.wasm.AnyType;
import de.inetsoftware.jwebassembly.wasm.ArrayOperator;
import de.inetsoftware.jwebassembly.wasm.ArrayType;
import de.inetsoftware.jwebassembly.wasm.MemoryOperator;
import de.inetsoftware.jwebassembly.wasm.NamedStorageType;
import de.inetsoftware.jwebassembly.wasm.NumericOperator;
import de.inetsoftware.jwebassembly.wasm.StructOperator;
import de.inetsoftware.jwebassembly.wasm.ValueType;
import de.inetsoftware.jwebassembly.wasm.ValueTypeParser;
import de.inetsoftware.jwebassembly.wasm.VariableOperator;
import de.inetsoftware.jwebassembly.wasm.WasmBlockOperator;

/**
 * Base class for Code Building.
 *
 * @author Volker Berlin
 */
public abstract class WasmCodeBuilder {

    /** Java method name of of constructor */
    static final String         CONSTRUCTOR = "<init>";

    /** Java method name of static constructor or initialization method  */ 
    static final String         CLASS_INIT = "<clinit>";

    private final LocaleVariableManager localVariables;

    private final List<WasmInstruction> instructions;

    private TypeManager                 types;

    private FunctionManager             functions;

    private WasmOptions                 options;

    private StringManager               strings;

    private ClassFileLoader             classFileLoader;

    /**
     * Create a new instance of CodeBuilder
     */
    protected WasmCodeBuilder() {
        localVariables = new LocaleVariableManager();
        instructions = new ArrayList<>();
    }

    /**
     * Create a new instance with shared resources
     * 
     * @param codeBuilder
     *            other instance of CodeBuilder
     */
    WasmCodeBuilder( @Nonnull WasmCodeBuilder codeBuilder ) {
        localVariables = codeBuilder.localVariables;
        instructions = codeBuilder.instructions;
    }

    /**
     * Initialize the code builder;
     * 
     * @param options
     *            compiler properties
     * @param classFileLoader
     *            for loading the class files
     */
    void init( @Nonnull WasmOptions options, @Nonnull ClassFileLoader classFileLoader ) {
        this.localVariables.init( options );
        this.types = options.types;
        this.functions = options.functions;
        this.strings = options.strings; 
        this.options = options;
        this.classFileLoader = classFileLoader;
    }

    /**
     * Get the list of instructions
     * 
     * @return the list
     */
    @Nonnull
    List<WasmInstruction> getInstructions() {
        return instructions;
    }

    /**
     * Get the manager of local variables
     * @return the manager
     */
    @Nonnull
    LocaleVariableManager getLocalVariables() {
        return localVariables;
    }

    /**
     * Add a cast of the value on the top of the stack to the given type if the value is not already a sub type. This is
     * only needed with GC. It is a pure WebAssembly cast without a ClassCastException.
     *
     * @param type
     *            the required type, for example the type of a field
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addCastToType( @Nonnull AnyType type, int javaCodePos, int lineNumber ) {
        if( !options.useGC() || !(type instanceof StructType) ) {
            return;
        }
        AnyType valueType = findValueTypeFromStack( 1, javaCodePos );
        if( valueType == type || valueType == ValueType.eqref || valueType.isSubTypeOf( type ) ) {
            return;
        }
        instructions.add( new WasmStructInstruction( StructOperator.CAST, (StructType)type, null, javaCodePos, lineNumber, types ) );
    }

    /**
     * Declare the THIS parameter with the given type and cast it at the start of the function to the real type of the
     * class. The code of the function use a local variable for THIS.
     * <p>
     * With GC all functions of the same vtable or itable slot need the same signature for call_indirect. A sub class
     * can not declare THIS with its own type.
     *
     * @param paramType
     *            the type of the THIS parameter in the signature, typical java/lang/Object
     * @param thisType
     *            the real type of THIS
     */
    void castThisParameter( @Nonnull AnyType paramType, @Nonnull StructType thisType ) {
        int thisIdx = localVariables.moveThisToLocal( paramType, thisType );
        if( thisIdx < 0 ) {
            return;
        }
        int javaCodePos = 0;
        int lineNumber = instructions.isEmpty() ? -1 : instructions.get( 0 ).getLineNumber();
        // the cast can not fail because the call_indirect was dispatched over the vtable of THIS. That we does not need the Java cast with ClassCastException.
        instructions.add( 0, new WasmLocalInstruction( VariableOperator.get, 0, localVariables, javaCodePos, lineNumber ) );
        instructions.add( 1, new WasmStructInstruction( StructOperator.CAST, thisType, null, javaCodePos, lineNumber, types ) );
        instructions.add( 2, new WasmLocalInstruction( VariableOperator.set, thisIdx, localVariables, javaCodePos, lineNumber ) );
    }

    /**
     * Get the compiler settings
     * 
     * @return the settings
     */
    @Nonnull
    WasmOptions getOptions() {
        return options;
    }

    /**
     * Check if the last instruction is a return instruction
     * 
     * @return true, if a return
     */
    boolean isEndsWithReturn() {
        WasmInstruction instr = instructions.get( instructions.size() - 1 );
        if( instr.getType() == Type.Block ) {
            return ((WasmBlockInstruction)instr).getOperation() == WasmBlockOperator.RETURN;
        }
        return false;
    }

    /**
     * We need the value type from the stack.
     * 
     * @param count
     *            the count of values on the stack back. 1 means the last value. 2 means the penultimate value.
     * @param javaCodePos
     *            current code position for which the stack is inspected
     * @return the type of the last push value
     */
    @Nonnull
    AnyType findValueTypeFromStack( int count, int javaCodePos ) {
        return StackInspector.findInstructionThatPushValue( instructions, count, javaCodePos ).instr.getPushValueType();
    }

    /**
     * Find the array component type from stack.
     * 
     * @param count
     *            the count of values on the stack back. 1 means the last value. 2 means the penultimate value.
     * @param javaCodePos
     *            current code position for which the stack is inspected
     * @return the type
     */
    @Nonnull
    AnyType findArrayTypeFromStack( int count, int javaCodePos ) {
        StackValue stackValue = StackInspector.findInstructionThatPushValue( instructions, count, javaCodePos );
        AnyType type = stackValue.instr.getPushValueType();
        if( stackValue.merged ) {
            // the instruction is only from the first branch, the type of the other branches can be different
            AnyType stackType = localVariables.getStackType( count, javaCodePos );
            if( stackType instanceof ArrayType ) {
                type = stackType;
            }
        }
        if( type instanceof ArrayType ) {
            return ((ArrayType)type).getArrayType();
        }

        if( stackValue.instr instanceof WasmLoadStoreInstruction ) {
            return types.arrayType( types.valueOf( "java/lang/Object" ) ).getArrayType();
        }
        return ValueType.eqref;
    }

    /**
     * Find the instruction that push the x-th value to the stack.
     * 
     * @param count
     *            the count of values on the stack back. 1 means the last value. 2 means the penultimate value.
     * @param javaCodePos
     *            current code position for which the stack is inspected
     * @return the instruction
     */
    @Nonnull
    private WasmInstruction findInstructionThatPushValue( int count, int javaCodePos ) {
        return StackInspector.findInstructionThatPushValue( instructions, count, javaCodePos ).instr;
    }

    /**
     * Get the data types of the local variables. The value is only valid until the next call.
     * 
     * @param paramCount
     *            the count of method parameter which should be exclude
     * @return the reused list with fresh values
     */
    List<AnyType> getLocalTypes( int paramCount ) {
        return localVariables.getLocalTypes( paramCount );
    }

    /**
     * Get the name of the variable or null if no name available
     * 
     * @param idx
     *            the wasm variable index
     * @return the name
     */
    String getLocalName( int idx ) {
        return localVariables.getLocalName( idx );
    }

    /**
     * Get the slot of the temporary variable.
     * 
     * @param valueType
     *            the valueType for the variable
     * @param startCodePosition
     *            the start of the Java code position
     * @param endCodePosition
     *            the end of the Java code position
     * @return the slot
     */
    int getTempVariable( AnyType valueType, int startCodePosition, int endCodePosition ) {
        return localVariables.getTempVariable( valueType, startCodePosition, endCodePosition );
    }

    /**
     * Get the type manager.
     * 
     * @return the type manager
     */
    @Nonnull
    protected TypeManager getTypeManager() {
        return types;
    }

    /**
     * For loading missing class declarations
     * @return the loader
     */
    @Nonnull
    protected ClassFileLoader getClassFileLoader() {
        return classFileLoader;
    }

    /**
     * Reset the code builder.
     * 
     * @param code
     *            the Java method code
     * @param method
     *            the method with signature as fallback for a missing variable table. If null signature is used and the method must be static.
     * @param signature
     *            alternative for method signature, can be null if method is set
     */
    protected void reset( Code code, MethodInfo method, Iterator<AnyType> signature ) {
        instructions.clear();
        localVariables.reset( code, method, signature );
    }

    /**
     * Create a WasmLoadStoreInstruction.
     * 
     * @param valueType
     *            the value type
     * @param load
     *            true: if load
     * @param javaIdx
     *            the memory/slot index of the variable in Java byte code
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addLoadStoreInstruction( @Nonnull AnyType valueType, boolean load, @Nonnegative int javaIdx, int javaCodePos, int lineNumber ) {
        instructions.add( new WasmLoadStoreInstruction( load ? VariableOperator.get : VariableOperator.set, javaIdx, localVariables, javaCodePos, lineNumber ) );
        if( load && options.useGC() ) {
            AnyType castType = localVariables.getLoadCastType( javaCodePos );
            if( castType != null ) {
                // the variable has a more general type than its consumer requires
                addCastToType( castType, javaCodePos, lineNumber );
            }
        }
    }

    /**
     * Create a WasmLoadStoreInstruction local.get/local.set.
     * 
     * @param op
     *            the operation
     * @param wasmIdx
     *            the index of the variable
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addLocalInstruction( VariableOperator op, @Nonnegative int wasmIdx, int javaCodePos, int lineNumber ) {
        switch( op ) {
            case set:
            case tee:
                AnyType valueType = findValueTypeFromStack( 1, javaCodePos );
                localVariables.useIndex( valueType, wasmIdx );
        }
        instructions.add( new WasmLocalInstruction( op, wasmIdx, localVariables, javaCodePos, lineNumber ) );
    }

    /**
     * Get a possible slot from the instruction
     * 
     * @param instr
     *            the instruction
     * @param javaCodePos
     *            the code position/offset in the Java method on which the slot should be used
     * @return the slot or -1 if there no slot
     */
    private int getPossibleSlot( @Nonnull WasmInstruction instr, int javaCodePos ) {
        // if it is a GET to a local variable then we can use it. If there is a jump target between then the value can also
        // come from another branch, for example: a = b = condition ? x : y;
        if( instr.getType() == Type.Local && localVariables.isLinearCode( instr.getCodePosition(), javaCodePos ) ) {
            WasmLocalInstruction local1 = (WasmLocalInstruction)instr;
            switch( local1.getOperator() ) {
                case get:
                case tee:
                    return local1.getSlot();
                default:
            }
        }
        return -1;
    }

    /**
     * Get the type of a stack value that should be duplicated with a temporary variable.
     * 
     * @param count
     *            the count of values on the stack back. 1 means the last value. 2 means the penultimate value.
     * @param instr
     *            the instruction that push the value
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @return the type
     */
    @Nonnull
    private AnyType findDupType( int count, @Nonnull WasmInstruction instr, int javaCodePos ) {
        if( !localVariables.isLinearCode( instr.getCodePosition(), javaCodePos ) ) {
            // the instruction is only from one branch, the type of the other branch can be different
            AnyType type = localVariables.getStackType( count, javaCodePos );
            if( type instanceof StructType ) {
                return type;
            }
        }
        return instr.getPushValueType();
    }

    /**
     * Get the type of a stack value that should be duplicated with a temporary variable.
     * 
     * @param count
     *            the count of values on the stack back. 1 means the last value. 2 means the penultimate value.
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @return the type
     */
    @Nonnull
    private AnyType findDupType( int count, int javaCodePos ) {
        return findDupType( count, findInstructionThatPushValue( count, javaCodePos ), javaCodePos );
    }

    /**
     * Create a WasmDupInstruction.
     * 
     * @param dup2
     *            call from dup2 instruction
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addDupInstruction( boolean dup2, int javaCodePos, int lineNumber ) {
        WasmInstruction instr = findInstructionThatPushValue( 1, javaCodePos );
        if( !dup2 && isMovableNullConstant( instr, javaCodePos ) ) {
            // for example: a = b = null; every null constant gets its type from its own consumer, see addDupX1Instruction
            addStructInstruction( StructOperator.NULL, "java/lang/Object", null, javaCodePos, lineNumber );
            return;
        }
        AnyType type = findDupType( 1, instr, javaCodePos );
        int slot = getPossibleSlot( instr, javaCodePos );

        // occur with:
        // int[] data = new int[x];
        // data[i] |= any;
        instr = dup2 && type != ValueType.i64 && type != ValueType.f64 ? //
                        findInstructionThatPushValue( 2, javaCodePos ) : null;

        int slot2;
        if( instr != null ) {
            slot2 = getPossibleSlot( instr, javaCodePos );
            if( slot2 < 0 ) {
                slot2 = getTempVariable( findDupType( 2, instr, javaCodePos ), javaCodePos, javaCodePos + 1 );
                if( slot < 0 ) {
                    slot = getTempVariable( type, javaCodePos, javaCodePos + 1 );
                    instructions.add( new WasmLoadStoreInstruction( VariableOperator.set, slot, localVariables, javaCodePos, lineNumber ) );
                } else {
                    instructions.add( new WasmBlockInstruction( WasmBlockOperator.DROP, null, javaCodePos, lineNumber ) );
                }
                instructions.add( new WasmLoadStoreInstruction( VariableOperator.tee, slot2, localVariables, javaCodePos, lineNumber ) );
                instructions.add( new WasmLoadStoreInstruction( VariableOperator.get, slot, localVariables, javaCodePos, lineNumber ) );
            }
        } else {
            slot2 = -1; // for compiler only
        }

        //alternate we need to create a new locale variable
        if( slot < 0 ) {
            slot = getTempVariable( type, javaCodePos, javaCodePos + 1 );
            instructions.add( new WasmLoadStoreInstruction( VariableOperator.tee, slot, localVariables, javaCodePos, lineNumber ) );
        } else {
            localVariables.expandUse( slot, javaCodePos );
        }
        if( instr != null ) {
            instructions.add( new WasmLoadStoreInstruction( VariableOperator.get, slot2, localVariables, javaCodePos, lineNumber ) );
        }
        instructions.add( new WasmLoadStoreInstruction( VariableOperator.get, slot, localVariables, javaCodePos, lineNumber ) );
    }

    /**
     * Simulate the dup_x1 Java byte code instruction.<p>
     * 
     * ..., value2, value1 → ..., value1, value2, value1
     * 
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addDupX1Instruction( int javaCodePos, int lineNumber ) {
        StackValue stackValue1 = StackInspector.findInstructionThatPushValue( instructions, 1, javaCodePos );
        if( isMovableNullConstant( stackValue1.instr, javaCodePos ) ) {
            // for example: return field = null; or a = b = null;
            // A temporary variable for the null value would have the type java/lang/Object which does not match the
            // consumer. That we remove the null constant and add new null constants. The type of the null constants
            // is set from its consumer in patchTypeOfNullConst().
            // The instructions after the null constant does not consume the null and there is no jump target between.
            // That moving the null constant does not change the semantic.
            AnyType type2 = findDupType( 2, javaCodePos );
            instructions.remove( stackValue1.idx );
            int varSlot2 = getTempVariable( type2, javaCodePos, javaCodePos + 1 );
            instructions.add( new WasmLoadStoreInstruction( VariableOperator.set, varSlot2, localVariables, javaCodePos, lineNumber ) );
            addStructInstruction( StructOperator.NULL, "java/lang/Object", null, javaCodePos, lineNumber );
            instructions.add( new WasmLoadStoreInstruction( VariableOperator.get, varSlot2, localVariables, javaCodePos, lineNumber ) );
            addStructInstruction( StructOperator.NULL, "java/lang/Object", null, javaCodePos, lineNumber );
            return;
        }

        AnyType type1 = findDupType( 1, javaCodePos );
        AnyType type2 = findDupType( 2, javaCodePos );

        int varSlot1 = getTempVariable( type1, javaCodePos, javaCodePos + 1 );
        int varSlot2 = getTempVariable( type2, javaCodePos, javaCodePos + 1 );

        // save in temp variables
        instructions.add( new WasmLoadStoreInstruction( VariableOperator.set, varSlot1, localVariables, javaCodePos, lineNumber ) );
        instructions.add( new WasmLoadStoreInstruction( VariableOperator.set, varSlot2, localVariables, javaCodePos, lineNumber ) );

        // and restore it in new order on the stack
        instructions.add( new WasmLoadStoreInstruction( VariableOperator.get, varSlot1, localVariables, javaCodePos, lineNumber ) );
        instructions.add( new WasmLoadStoreInstruction( VariableOperator.get, varSlot2, localVariables, javaCodePos, lineNumber ) );
        instructions.add( new WasmLoadStoreInstruction( VariableOperator.get, varSlot1, localVariables, javaCodePos, lineNumber ) );
    }

    /**
     * If the instruction is a null constant (aconst_null).
     *
     * @param instr
     *            the instruction
     * @return true, if a null constant
     */
    private static boolean isNullConstant( @Nonnull WasmInstruction instr ) {
        return instr.getType() == Type.Struct && ((WasmStructInstruction)instr).getOperator() == StructOperator.NULL;
    }

    /**
     * If the instruction is a null constant that can be duplicated or moved to the current position. This is needed only
     * with GC, see addDupX1Instruction.
     *
     * @param instr
     *            the instruction that push the value
     * @param javaCodePos
     *            the current code position/offset in the Java method
     * @return true, if a null constant and there is no jump target between
     */
    private boolean isMovableNullConstant( @Nonnull WasmInstruction instr, int javaCodePos ) {
        return options.useGC() && isNullConstant( instr ) && localVariables.isLinearCode( instr.getCodePosition(), javaCodePos );
    }

    /**
     * Simulate the dup_x2 Java byte code instruction.<p>
     * 
     * ..., value3, value2, value1 → ..., value1, value3, value2, value1
     * 
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addDupX2Instruction( int javaCodePos, int lineNumber ) {
        StackValue stackValue1 = StackInspector.findInstructionThatPushValue( instructions, 1, javaCodePos );
        if( isMovableNullConstant( stackValue1.instr, javaCodePos ) ) {
            // for example: a = array[i] = null; see addDupX1Instruction
            AnyType type2 = findDupType( 2, javaCodePos );
            AnyType type3 = findDupType( 3, javaCodePos );
            instructions.remove( stackValue1.idx );
            int varSlot2 = getTempVariable( type2, javaCodePos, javaCodePos + 1 );
            int varSlot3 = getTempVariable( type3, javaCodePos, javaCodePos + 1 );
            instructions.add( new WasmLoadStoreInstruction( VariableOperator.set, varSlot2, localVariables, javaCodePos, lineNumber ) );
            instructions.add( new WasmLoadStoreInstruction( VariableOperator.set, varSlot3, localVariables, javaCodePos, lineNumber ) );
            addStructInstruction( StructOperator.NULL, "java/lang/Object", null, javaCodePos, lineNumber );
            instructions.add( new WasmLoadStoreInstruction( VariableOperator.get, varSlot3, localVariables, javaCodePos, lineNumber ) );
            instructions.add( new WasmLoadStoreInstruction( VariableOperator.get, varSlot2, localVariables, javaCodePos, lineNumber ) );
            addStructInstruction( StructOperator.NULL, "java/lang/Object", null, javaCodePos, lineNumber );
            return;
        }

        AnyType type1 = findDupType( 1, javaCodePos );
        AnyType type2 = findDupType( 2, javaCodePos );
        AnyType type3 = findDupType( 3, javaCodePos );

        int varSlot1 = getTempVariable( type1, javaCodePos, javaCodePos + 1 );
        int varSlot2 = getTempVariable( type2, javaCodePos, javaCodePos + 1 );
        int varSlot3 = getTempVariable( type3, javaCodePos, javaCodePos + 1 );

        // save in temp variables
        instructions.add( new WasmLoadStoreInstruction( VariableOperator.set, varSlot1, localVariables, javaCodePos, lineNumber ) );
        instructions.add( new WasmLoadStoreInstruction( VariableOperator.set, varSlot2, localVariables, javaCodePos, lineNumber ) );
        instructions.add( new WasmLoadStoreInstruction( VariableOperator.set, varSlot3, localVariables, javaCodePos, lineNumber ) );

        // and restore it in new order on the stack
        instructions.add( new WasmLoadStoreInstruction( VariableOperator.get, varSlot1, localVariables, javaCodePos, lineNumber ) );
        instructions.add( new WasmLoadStoreInstruction( VariableOperator.get, varSlot3, localVariables, javaCodePos, lineNumber ) );
        instructions.add( new WasmLoadStoreInstruction( VariableOperator.get, varSlot2, localVariables, javaCodePos, lineNumber ) );
        instructions.add( new WasmLoadStoreInstruction( VariableOperator.get, varSlot1, localVariables, javaCodePos, lineNumber ) );
    }

    /**
     * Add a global instruction
     * 
     * @param load
     *            true: if load
     * @param ref
     *            reference to a static field
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addGlobalInstruction( boolean load, Member ref, int javaCodePos, int lineNumber ) {
        FunctionName name = new FunctionName( ref );
        AnyType type = new ValueTypeParser( ref.getType(), types ).next();
        // the static constructors are marked as used after the scan of all functions, the check if it used is done on writing
        FunctionName clinit = load ? new FunctionName( name.className, CLASS_INIT, "()V" ) : null;
        addGlobalInstruction( load, name, type, clinit, javaCodePos, lineNumber );
    }

    /**
     * Add a global instruction
     * 
     * @param load
     *            true: if load
     * @param name
     *            reference to a static field
     * @param type
     *            the type of the static field
     * @param clinit
     *            a reference to the class/static constructor which should executed before access a static field
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addGlobalInstruction( boolean load, FunctionName name, AnyType type, FunctionName clinit, int javaCodePos, int lineNumber ) {
        instructions.add( new WasmGlobalInstruction( load, name, type, clinit, functions, javaCodePos, lineNumber ) );
        functions.markClassAsUsed( name.className );
    }

    /**
     * Add a global field access instruction
     * 
     * @param load
     *            true: if load (get)
     * @param fieldName
     *            the fieldName like java/lang/System.err
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addGlobalInstruction( boolean load, String fieldName, int javaCodePos, int lineNumber ) {
        try {
            if( fieldName.startsWith( "$" ) ) {
                fieldName = fieldName.substring( 1 );
            }
            FunctionName name = new FunctionName( fieldName + "()V" );
            ClassFile classFile = classFileLoader.get( name.className );
            FieldInfo field = classFile.getField( name.methodName );
            AnyType type = new ValueTypeParser( field.getType(), types ).next();
            addGlobalInstruction( load, name, type, null, javaCodePos, lineNumber );
        } catch( Throwable ex ) {
            throw WasmException.create( ex, lineNumber );
        }
    }

    /**
     * Add a WasmTableInstruction table.get/table.set.
     * 
     * @param load
     *            true: if load
     * @param idx
     *            the index of the table
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addTableInstruction( boolean load, @Nonnegative int idx, int javaCodePos, int lineNumber ) {
        instructions.add( new WasmTableInstruction( load, idx, javaCodePos, lineNumber ) );
    }

    /**
     * Add a constant instruction.
     * 
     * @param value
     *            the value
     * @param valueType
     *            the value type
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addConstInstruction( Number value, ValueType valueType, int javaCodePos, int lineNumber ) {
        instructions.add( new WasmConstNumberInstruction( value, valueType, javaCodePos, lineNumber ) );
    }

    /**
     * Add a constant instruction with unknown value type.
     * 
     * @param value
     *            the value
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addConstInstruction( Object value, int javaCodePos, int lineNumber ) {
        if( value.getClass() == String.class ) {
            instructions.add( new WasmConstStringInstruction( (String)value, strings, types, javaCodePos, lineNumber ) );
        } else if( value instanceof Number ) {
            instructions.add( new WasmConstNumberInstruction( (Number)value, javaCodePos, lineNumber ) );
        } else if( value instanceof ConstantClass ) {
            instructions.add( new WasmConstClassInstruction( (ConstantClass)value, types, javaCodePos, lineNumber ) );
        } else {
            //TODO There can be MethodType and MethodHandle
            throw new WasmException( "Class constants are not supported. : " + value, lineNumber );
        }
    }

    /**
     * Add a numeric operation instruction
     * 
     * @param numOp
     *            the operation
     * @param valueType
     *            the value type
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     * @return the added instruction
     */
    protected WasmNumericInstruction addNumericInstruction( @Nullable NumericOperator numOp, @Nullable ValueType valueType, int javaCodePos, int lineNumber ) {
        WasmNumericInstruction numeric = new WasmNumericInstruction( numOp, valueType, javaCodePos, lineNumber );
        instructions.add( numeric );
        if( !options.useGC() && options.ref_eq == null && (numOp == NumericOperator.ref_eq || numOp == NumericOperator.ref_ne ) ) {
            functions.markAsNeeded( options.ref_eq = getNonGC( "ref_eq", lineNumber ), false );
        }
        return numeric;
    }

    /**
     * Add a value convert/cast instruction.
     * 
     * @param conversion
     *            the conversion
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addConvertInstruction( ValueTypeConvertion conversion, int javaCodePos, int lineNumber ) {
        instructions.add( new WasmConvertInstruction( conversion, javaCodePos, lineNumber ) );
    }

    /**
     * Add a static function call.
     * 
     * @param name
     *            the function name that should be called
     * @param needThisParameter
     *            true, if the hidden THIS parameter is needed, If it is an instance method call.
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addCallInstruction( @Nonnull FunctionName name, boolean needThisParameter, int javaCodePos, int lineNumber ) {
        name = functions.markAsNeeded( name, needThisParameter );
        WasmCallInstruction instruction = new WasmCallInstruction( name, javaCodePos, lineNumber, types, needThisParameter );

        if( CONSTRUCTOR.equals( name.methodName ) ) {
            // check if there a factory for the constructor in JavaScript then we need to do some more complex patching
            Function<String, Object> importAnannotation = functions.getImportAnannotation( name );
            FunctionName factoryName = null;

            if( importAnannotation != null ) { // JavaScript replacement for a constructor via import
                // The new signature need a return value. The <init> of Java has ever a void return value
                String signature = name.signature;
                signature = signature.substring( 0, signature.length() - 1 ) + "Ljava/lang/Object;";
                factoryName = new ImportSyntheticFunctionName( "String", "init", signature, importAnannotation );
            } else {
                MethodInfo replace = functions.replace( name, null );
                if( replace != null && !CONSTRUCTOR.equals( replace.getName() ) ) {
                    // the constructor was replaced with a factory method. Typical this method called then a JavaScript replacement
                    factoryName = new FunctionName( replace );
                }
            }

            if( factoryName != null ) {
                // the constructor was replaced we need also replace the create instance instruction
                List<WasmInstruction> instructions = this.instructions;
                for( int i = instructions.size() - 1; i >= 0; i-- ) {
                    WasmInstruction instr = instructions.get( i );
                    if( instr.getType() == Type.Struct ) {
                        WasmStructInstruction struct = (WasmStructInstruction)instr;
                        if( struct.getOperator() == StructOperator.NEW_DEFAULT ) {
                            instructions.set( i, new WasmNopInstruction( struct.getCodePosition(), struct.getLineNumber() ) ); // replace NEW_DEFAULT with Nop, Nop because the code position can be needed for the branch manager
                            instr = instructions.get( ++i );
//                            if( instr.getType() == Type.Dup ) {
//                                instructions.remove( i ); // dup of the instance reference if it is later assign, missing if the object after the constructor is never assign
//                            }
                            break;
                        }
                    }
                }
                // the new instruction
                instruction = new WasmCallInstruction( factoryName, javaCodePos, lineNumber, types, false );
            }
        }

        instructions.add( instruction );
        if( !UnsafeManager.isReplacedMethod( name ) ) {
            // the call will be replaced, the static initializer of the class is not needed
            functions.markClassAsUsed( name.className );
        }
    }

    /**
     * If the variable is overwritten in the last instructions, for example in the parameters of a.foo( a = b ).
     * 
     * @param slot
     *            the slot of the variable
     * @param idx
     *            the index of the first instruction to check
     * @return true, if there is a store to the variable
     */
    private boolean isOverwritten( int slot, int idx ) {
        for( ; idx < instructions.size(); idx++ ) {
            WasmInstruction instr = instructions.get( idx );
            if( instr.getType() == Type.Local ) {
                WasmLocalInstruction local = (WasmLocalInstruction)instr;
                if( local.getSlot() == slot && local.getOperator() != VariableOperator.get ) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Add indirect call to the instruction.
     * 
     * @param indirectCall
     *            the instruction
     */
    private void addCallIndirectInstruction( WasmCallIndirectInstruction indirectCall ) {
        //  For access to the vtable the THIS parameter must be duplicated on stack before the function parameters 

        // find the instruction that THIS push on the stack 
        int count = indirectCall.getPopCount();
        int javaCodePos = indirectCall.getCodePosition();
        StackValue stackValue = StackInspector.findInstructionThatPushValue( instructions, count, javaCodePos );
        WasmInstruction instr = stackValue.instr;
        int varSlot = -1;
        // if it is a GET to a local variable then we can use it. But not if the value can come from another branch.
        if( instr.getType() == Type.Local && !stackValue.merged ) {
            WasmLocalInstruction local1 = (WasmLocalInstruction)instr;
            if( local1.getOperator() == VariableOperator.get && !isOverwritten( local1.getSlot(), stackValue.nextIdx ) ) {
                varSlot = local1.getSlot();
            }
        }
        //alternate we need to create a new locale variable
        if( varSlot < 0 ) {
            varSlot = getTempVariable( indirectCall.getThisType(), instr.getCodePosition(), javaCodePos + 1 );
            int idx = count == 1 ? instructions.size() : stackValue.nextIdx;
            int codePos = stackValue.merged ? stackValue.nextCodePos : instr.getCodePosition() + 1;
            instructions.add( idx, new DupThis( indirectCall, varSlot, localVariables, codePos ) );
        }
        indirectCall.setVariableSlotOfThis( varSlot, localVariables );
        instructions.add( indirectCall );
        options.registerGet_i32(); // for later access of the vtable
    }

    /**
     * Add a virtual/method function call.
     * 
     * @param name
     *            the function name that should be called
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addCallVirtualInstruction( FunctionName name, int javaCodePos, int lineNumber ) {
        FunctionName calledName = name;
        name = functions.markAsNeeded( name, true );
        if( types.valueOf( name.className ).getKind() == StructTypeKind.Interface ) {
            // A virtual call of a method that is only declared in an interface (miranda method), for example
            // AbstractImmutableList.get(int). The vtable index of an interface method is different in every class
            // that implements the interface. That we need an interface call.
            addCallInterfaceInstruction( name, javaCodePos, lineNumber );
            return;
        }
        if( name == calledName && isMirandaCandidate( name ) ) {
            // the alias to the interface method is set later in the scan, then the code is created again as interface call
            options.getCallInterface(); // mark the function as needed
        }
        addCallIndirectInstruction( new WasmCallVirtualInstruction( name, javaCodePos, lineNumber, types, options ) );
        options.getCallVirtual(); // mark the function as needed
        functions.markClassAsUsed( name.className );
    }

    /**
     * Check if the method is not declared in its class. Then it can be a method that is only declared in an interface.
     *
     * @param name
     *            the function name of a virtual call
     * @return true, if the class does not declare the method
     */
    private boolean isMirandaCandidate( FunctionName name ) {
        try {
            ClassFile classFile = classFileLoader.get( name.className );
            return classFile != null && classFile.getMethod( name.methodName, name.signature ) == null;
        } catch( IOException ex ) {
            throw WasmException.create( ex, -1 );
        }
    }

    /**
     * Check if the method is declared in java.lang.Object.
     *
     * @param name
     *            the function name of an interface call
     * @return true, if Object has such a method
     */
    private boolean isMethodOfObject( FunctionName name ) {
        try {
            ClassFile classFile = classFileLoader.get( "java/lang/Object" );
            return classFile != null && classFile.getMethod( name.methodName, name.signature ) != null;
        } catch( IOException ex ) {
            throw WasmException.create( ex, -1 );
        }
    }

    /**
     * Add interface function call
     * @param name
     *            the function name that should be called
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addCallInterfaceInstruction( FunctionName name, int javaCodePos, int lineNumber ) {
        if( isMethodOfObject( name ) ) {
            // Since Java 18 the compiler use invokeinterface for the methods of Object if the variable is an interface,
            // for example "invokeinterface java/util/Set.getClass()". Every object has it in the vtable.
            addCallVirtualInstruction( new FunctionName( "java/lang/Object", name.methodName, name.signature ), javaCodePos, lineNumber );
            return;
        }
        name = functions.markAsNeeded( name, true );
        addCallIndirectInstruction( new WasmCallInterfaceInstruction( name, javaCodePos, lineNumber, types, options ) );
        options.getCallInterface(); // mark the function as needed
        functions.markClassAsUsed( name.className );
    }

    /**
     * Add a block operation.
     * 
     * @param op
     *            the operation
     * @param data
     *            extra data for some operations
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addBlockInstruction( WasmBlockOperator op, @Nullable Object data, int javaCodePos, int lineNumber ) {
        instructions.add( new WasmBlockInstruction( op, data, javaCodePos, lineNumber ) );
    }

    /**
     * Add a no operation to the instruction list as marker on the code position. This instruction will not be write to
     * the output.
     * 
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addNopInstruction( int javaCodePos, int lineNumber ) {
        instructions.add( new WasmNopInstruction( javaCodePos, lineNumber ) );
    }

    /**
     * Add a Jump instruction for later stack inspection
     * 
     * @param jumpPos
     *            the position of the jump
     * @param popCount
     *            the the count of values that are removed from the stack.
     * @param pushValueType
     *            optional type of a push value
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addJumpPlaceholder( int jumpPos, int popCount, AnyType pushValueType, int javaCodePos, int lineNumber ) {
        instructions.add( new JumpInstruction( jumpPos, popCount, pushValueType, javaCodePos, lineNumber ) );
    }

    /**
     * Get a non GC polyfill function.
     * @param name the function name
     * @param lineNumber the line number for a possible error
     * @return the function name
     */
    private FunctionName getNonGC( String name, int lineNumber ) {
        try {
            ClassFile classFile = classFileLoader.get( NonGC.class.getName().replace( '.', '/' ) );
            for( MethodInfo method : classFile.getMethods() ) {
                if( name.equals( method.getName() ) ) {
                    return new FunctionName( method );
                }
            }
        } catch( Throwable ex ) {
            throw WasmException.create( ex, lineNumber );
        }
        throw new WasmException( "Not implemented NonGC polyfill function: " + name, lineNumber );
    }

    /**
     * Add an array operation to the instruction list as marker on the code position.
     * 
     * @param op
     *            the operation
     * @param type
     *            the array/component type of the array
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addArrayInstruction( @Nonnull ArrayOperator op, @Nonnull AnyType type, int javaCodePos, int lineNumber ) {
        boolean useGC = options.useGC();
        if( useGC ) {
            // replace the the array wrapper on the stack with the native array 
            int idx;
            int javaPos = javaCodePos;
            switch( op ) {
                case GET:
                case GET_S:
                case GET_U:
                    StackValue stackValue = StackInspector.findInstructionThatPushValue( instructions, 2, javaCodePos );
                    idx = stackValue.nextIdx;
                    javaPos = stackValue.nextCodePos;
                    break;
                case SET:
                    // TODO add also a StructOperator.CAST before SET to prevent a value in the array of wrong type like after GET
                    stackValue = StackInspector.findInstructionThatPushValue( instructions, 3, javaCodePos );
                    idx = stackValue.nextIdx;
                    javaPos = stackValue.nextCodePos;
                    break;
                case LEN:
                    //TODO type is null
                    idx = instructions.size();
                    break;
                default:
                    idx = -1;
            }
            if( idx >= 0 ) {
                ArrayType arrayType = types.arrayType( type );
                instructions.add( idx, new WasmStructInstruction( StructOperator.GET, arrayType, arrayType.getNativeFieldName(), javaPos, lineNumber, types ) );
            }
        }

        WasmArrayInstruction arrayInst = new WasmArrayInstruction( op, type, types, javaCodePos, lineNumber );
        instructions.add( arrayInst );
        SyntheticFunctionName name = arrayInst.createNonGcFunction( useGC );
        if( name != null ) {
            functions.markAsNeeded( name, !name.istStatic() );
            functions.markAsImport( name, name.getAnnotation() );
        }
        if( useGC ) {
            switch( op ) {
                case GET:
                    // because missing covariance the native array of every reference type use java/lang/Object as compomnet type. If the component type of the java array is different we need to cast
                    if( type.isRefType() && type != types.valueOf( "java/lang/Object" ) ) {
                        instructions.add( new WasmStructInstruction( StructOperator.CAST, (StructType)type, null, javaCodePos, lineNumber, types ) );
                    }
            }
        }
    }

    /**
     * Add a new multi dimensional array instruction
     * 
     * @param dim
     *            the dimension of the array &gt;= 2
     * @param typeName
     *            the full type name
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addMultiNewArrayInstruction( int dim, String typeName, int javaCodePos, int lineNumber ) {
        ArrayType type = (ArrayType)new ValueTypeParser( typeName, types ).next();
        addMultiNewArrayInstruction( dim, type, javaCodePos, lineNumber );
    }

    /**
     * Add a new multi dimensional array instruction
     * 
     * @param dim
     *            the dimension of the array &gt;= 2
     * @param type
     *            the full type
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addMultiNewArrayInstruction( int dim, ArrayType type, int javaCodePos, int lineNumber ) {
        MultiArrayFunctionName name = new MultiArrayFunctionName( dim, type );
        addCallInstruction( name, false, javaCodePos, lineNumber );
    }

    /**
     * Add a struct/object operation to the instruction list.
     * 
     * @param op
     *            the operation
     * @param typeName
     *            the type name like "java/lang/Object"
     * @param fieldName
     *            the name of field if needed for the operation
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addStructInstruction( StructOperator op, @Nonnull String typeName, @Nullable NamedStorageType fieldName, int javaCodePos, int lineNumber ) {
        if( op == StructOperator.CAST && types.valueOf( typeName ).getKind() == StructTypeKind.js ) {
            // a native JavaScript value has no vtable, a cast is not possible and not needed
            return;
        }
        WasmStructInstruction structInst = new WasmStructInstruction( op, typeName, fieldName, javaCodePos, lineNumber, types );
        instructions.add( structInst );
        switch( op ) {
            case CAST:
            case INSTANCEOF:
                structInst.createNonGcFunction();
                break;
            case NEW_DEFAULT:
                if( options.useGC() ) {
                    addDupInstruction( false, javaCodePos, lineNumber );
                    addConstInstruction( structInst.getStructType().getVTable(), javaCodePos, lineNumber );
                    instructions.add( new WasmStructInstruction( StructOperator.SET, typeName, new NamedStorageType( ValueType.i32, "", TypeManager.FIELD_VTABLE ), javaCodePos, lineNumber, types ) );
                    break;
                }
                //$FALL-THROUGH$
            default:
                if( !options.useGC() ) {
                    SyntheticFunctionName name = structInst.createNonGcFunction();
                    if( name != null ) {
                        functions.markAsNeeded( name, !name.istStatic() );
                        functions.markAsImport( name, name.getAnnotation() );
                    }
                }
        }
    }

    /**
     * Add invoke dynamic operation. (Creating of a lambda expression)
     * 
     * @param method
     *            the BootstrapMethod, described the method that should be executed
     * @param factorySignature
     *            Get the signature of the factory method. For example "()Ljava.lang.Runnable;" for the lambda expression
     *            <code>Runnable run = () -&gt; foo();</code>
     * @param interfaceMethodName
     *            The simple name of the generated method of the single function interface.
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addInvokeDynamic( BootstrapMethod method, String factorySignature, String interfaceMethodName, int javaCodePos, int lineNumber ) {
        switch( method.getFactoryClassName() ) {
            case "java/lang/invoke/LambdaMetafactory":
                // Create the synthetic lambda class that hold the lambda expression.
                LambdaType type = types.lambdaType( (LambdaMetaFactoryBootstrap)method, factorySignature, interfaceMethodName, lineNumber );
                functions.markAsNeeded( type.getLambdaMethod(), true );
                String lambdaTypeName = type.getName();

                // Save the captured values from the stack into temp variables (reverse order, top of stack first)
                ArrayList<NamedStorageType> paramFields = type.getParamFields();
                int paramCount = paramFields.size();
                int[] paramSlots = new int[paramCount];
                for( int i = paramCount - 1; i >= 0; i-- ) {
                    paramSlots[i] = getTempVariable( paramFields.get( i ).getType(), javaCodePos, javaCodePos + 1 );
                    instructions.add( new WasmLoadStoreInstruction( VariableOperator.set, paramSlots[i], localVariables, javaCodePos, lineNumber ) );
                }

                // Create the instance of the synthetic lambda class and save the captured values in fields
                addStructInstruction( StructOperator.NEW_DEFAULT, lambdaTypeName, null, javaCodePos, lineNumber );
                for( int i = 0; i < paramCount; i++ ) {
                    addDupInstruction( false, javaCodePos, lineNumber );
                    instructions.add( new WasmLoadStoreInstruction( VariableOperator.get, paramSlots[i], localVariables, javaCodePos, lineNumber ) );
                    addStructInstruction( StructOperator.SET, lambdaTypeName, paramFields.get( i ), javaCodePos, lineNumber );
                }
                return;

            case "java/lang/invoke/StringConcatFactory": {
                // Simulate StringBuilder: new StringBuilder().append(...)...append(...).toString()
                String recipe = ((StringConcatFactoryBootstrap)method).getRecipe();

                // Get AnyType for each param (for temp variable creation)
                ValueTypeParser parser = new ValueTypeParser( factorySignature, types );
                ArrayList<AnyType> paramTypes = new ArrayList<>();
                ArrayList<String> paramDescs = new ArrayList<>();
                do {
                    int idx = parser.getIndex();
                    AnyType param = parser.next();
                    if( param == null ) {
                        break;
                    }
                    paramTypes.add( param );
                    paramDescs.add( factorySignature.substring( idx, parser.getIndex() ) );
                } while( true );

                // Save arguments from stack into temp variables (reverse order, top of stack first)
                int numParams = paramTypes.size();
                int[] tempSlots = new int[numParams];
                for( int i = numParams - 1; i >= 0; i-- ) {
                    AnyType paramType = paramTypes.get( i );
                    tempSlots[i] = getTempVariable( paramType, javaCodePos, javaCodePos + 1 );
                    instructions.add( new WasmLoadStoreInstruction( VariableOperator.set, tempSlots[i], localVariables, javaCodePos, lineNumber ) );
                }

                // Create StringBuilder instance
                addStructInstruction( StructOperator.NEW_DEFAULT, "java/lang/StringBuilder", null, javaCodePos, lineNumber );
                addDupInstruction( false, javaCodePos, lineNumber );
                addCallInstruction( new FunctionName( "java/lang/StringBuilder", "<init>", "()V" ), true, javaCodePos, lineNumber );

                // Process the recipe: literal chars, \1 tags for the next argument and \2 tags for the next constant
                Object[] constants = ((StringConcatFactoryBootstrap)method).getConstants();
                int argNum = 0;
                int constNum = 0;
                StringBuilder literalBuf = new StringBuilder();
                for( int i = 0; i < recipe.length(); i++ ) {
                    char ch = recipe.charAt( i );
                    if( ch == 2 ) {
                        // a constant is like a literal
                        literalBuf.append( constants[constNum++] );
                    } else if( ch == 1 ) {
                        // flush accumulated literal
                        if( literalBuf.length() > 0 ) {
                            addConstInstruction( literalBuf.toString(), javaCodePos, lineNumber );
                            addCallInstruction( new FunctionName( "java/lang/StringBuilder", "append", "(Ljava/lang/String;)Ljava/lang/StringBuilder;" ), true, javaCodePos, lineNumber );
                            literalBuf.setLength( 0 );
                        }
                        // append argument from temp variable
                        instructions.add( new WasmLoadStoreInstruction( VariableOperator.get, tempSlots[argNum], localVariables, javaCodePos, lineNumber ) );
                        String jvmDesc = paramDescs.get( argNum++ );
                        addCallInstruction( new FunctionName( "java/lang/StringBuilder", "append", getStringBuilderAppendSignature( jvmDesc ) ), true, javaCodePos, lineNumber );
                    } else {
                        literalBuf.append( ch );
                    }
                }
                // flush remaining literal
                if( literalBuf.length() > 0 ) {
                    addConstInstruction( literalBuf.toString(), javaCodePos, lineNumber );
                    addCallInstruction( new FunctionName( "java/lang/StringBuilder", "append", "(Ljava/lang/String;)Ljava/lang/StringBuilder;" ), true, javaCodePos, lineNumber );
                }

                // Call toString()
                addCallInstruction( new FunctionName( "java/lang/StringBuilder", "toString", "()Ljava/lang/String;" ), true, javaCodePos, lineNumber );
                return;
            }

            case "java/lang/runtime/ObjectMethods":
                // toString(), hashCode() and equals() of a record
                RecordFunctionName recordFunction = new RecordFunctionName( (ObjectMethodsBootstrap)method, interfaceMethodName, factorySignature, types, classFileLoader );
                addCallInstruction( recordFunction, false, javaCodePos, lineNumber );
                return;

            case "java/lang/runtime/SwitchBootstraps":
                // find the label of a switch with patterns
                addCallInstruction( new SwitchFunctionName( (SwitchBootstrap)method, factorySignature, types ), false, javaCodePos, lineNumber );
                return;

            default:
                throw new WasmException( "Unsupported invoke dynamic bootstrap factory: " + method.getFactoryClassName(), lineNumber );
        }
    }

    /**
     * Get the StringBuilder.append() method signature for the given JVM type descriptor.
     * Maps primitive types to the correct append overload (byte/short widen to int).
     */
    static String getStringBuilderAppendSignature( @Nonnull String jvmDesc ) {
        switch( jvmDesc ) {
            case "Z": return "(Z)Ljava/lang/StringBuilder;";
            case "C": return "(C)Ljava/lang/StringBuilder;";
            case "B": // byte and short widen to int
            case "S":
            case "I": return "(I)Ljava/lang/StringBuilder;";
            case "J": return "(J)Ljava/lang/StringBuilder;";
            case "F": return "(F)Ljava/lang/StringBuilder;";
            case "D": return "(D)Ljava/lang/StringBuilder;";
            case "Ljava/lang/String;": return "(Ljava/lang/String;)Ljava/lang/StringBuilder;";
            default: return "(Ljava/lang/Object;)Ljava/lang/StringBuilder;";
        }
    }

    /**
     * Create an instance of a load/store to the linear memory instruction
     * 
     * @param op
     *            the operation
     * @param type
     *            the type of the static field
     * @param offset
     *            the base offset which will be added to the offset value on the stack
     * @param alignment
     *            the alignment of the value on the linear memory (0: 8 Bit; 1: 16 Bit; 2: 32 Bit)
     * @param javaCodePos
     *            the code position/offset in the Java method
     * @param lineNumber
     *            the line number in the Java source code
     */
    protected void addMemoryInstruction( MemoryOperator op, ValueType type, int offset, int alignment, int javaCodePos, int lineNumber ) {
        instructions.add( new WasmMemoryInstruction( op, type, offset, alignment, javaCodePos, lineNumber ) );
    }
}
