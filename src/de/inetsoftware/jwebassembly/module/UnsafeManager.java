/*
 * Copyright 2023 - 2026 Volker Berlin (i-net software)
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
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import de.inetsoftware.classparser.FieldInfo;
import de.inetsoftware.jwebassembly.WasmException;
import de.inetsoftware.jwebassembly.module.StackInspector.StackValue;
import de.inetsoftware.jwebassembly.module.TypeManager.StructType;
import de.inetsoftware.jwebassembly.module.WasmInstruction.Type;
import de.inetsoftware.jwebassembly.wasm.AnyType;
import de.inetsoftware.jwebassembly.wasm.NamedStorageType;
import de.inetsoftware.jwebassembly.wasm.StructOperator;
import de.inetsoftware.jwebassembly.wasm.ValueType;
import de.inetsoftware.jwebassembly.wasm.ValueTypeParser;
import de.inetsoftware.jwebassembly.wasm.VariableOperator;

/**
 * Replace Unsafe operations with simpler WASM operations which does not need reflections.
 * 
 * In Java a typical Unsafe code look like:
 * 
 * <pre>
 * <code>
 * private static final Unsafe UNSAFE = Unsafe.getUnsafe();
 * private static final long FIELD_OFFSET = UNSAFE.objectFieldOffset(Foobar.class.getDeclaredField("field"));
 * 
 * ...
 * 
 * UNSAFE.compareAndSwapInt(this, FIELD_OFFSET, expect, update);
 * </code>
 * </pre>
 * 
 * Because WASM does not support reflection the native code of UNSAFE can't simple replaced. That this manager convert
 * this to the follow pseudo code in WASM:
 * 
 * <pre>
 * <code>
 * Foobar..compareAndSwapInt(this, FIELD_OFFSET, expect, update);
 * 
 * ...
 * 
 * boolean .compareAndSwapInt(Object obj, long fieldOffset, int expect, int update ) {
 *     if( obj.field == expect ) {
 *         obj.field = update;
 *         return true;
 *     }
 *     return false;
 * }
 * </code>
 * </pre>
 * 
 * @author Volker Berlin
 */
class UnsafeManager {

    /** Unsafe class bane in Java 8 */
    static final String                              UNSAFE_8  = "sun/misc/Unsafe";

    /** Unsafe class bane in Java 11 */
    static final String                              UNSAFE_11 = "jdk/internal/misc/Unsafe";

    /** Wrapper for Unsafe */
    static final String                              FIELDUPDATER = "java/util/concurrent/atomic/AtomicReferenceFieldUpdater";

    /** VARHANDLE as modern replacement of Unsafe */
    static final String                              VARHANDLE = "java/lang/invoke/VarHandle";

    static final String                              METHOD_HANDLES = "java/lang/invoke/MethodHandles$Lookup";

    /** The factory for VarHandles of array elements. */
    static final String                              ARRAY_ELEMENT_VARHANDLE = "java/lang/invoke/MethodHandles.arrayElementVarHandle(Ljava/lang/Class;)Ljava/lang/invoke/VarHandle;";

    /** The helper method for Lookup.findVarHandle() in Java 25. The field is declared in the class of the caller. */
    static final String                              FIND_VARHANDLE_CALLER = "jdk/internal/invoke/MhUtil.findVarHandle(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/Class;)Ljava/lang/invoke/VarHandle;";

    /** The helper method for Lookup.findVarHandle() in Java 25. */
    static final String                              FIND_VARHANDLE_CLASS = "jdk/internal/invoke/MhUtil.findVarHandle(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/Class;Ljava/lang/String;Ljava/lang/Class;)Ljava/lang/invoke/VarHandle;";

    /** The helper method for Unsafe.objectFieldOffset() in AtomicMarkableReference of Java 8 */
    static final String                              MARKABLE_FIELD_OFFSET = "java/util/concurrent/atomic/AtomicMarkableReference.objectFieldOffset(Lsun/misc/Unsafe;Ljava/lang/String;Ljava/lang/Class;)J";

    /** The helper method for Unsafe.objectFieldOffset() in AtomicStampedReference of Java 8 */
    static final String                              STAMPED_FIELD_OFFSET = "java/util/concurrent/atomic/AtomicStampedReference.objectFieldOffset(Lsun/misc/Unsafe;Ljava/lang/String;Ljava/lang/Class;)J";

    /** The helper method in ForkJoinPool of Java 25 that calculates the offset of an array element. */
    static final String                              SLOT_OFFSET = "java/util/concurrent/ForkJoinPool.slotOffset(I)J";

    /** The factory of Lookup. The Lookup is only used for findVarHandle() which is replaced. */
    static final String                              LOOKUP = "java/lang/invoke/MethodHandles.lookup()Ljava/lang/invoke/MethodHandles$Lookup;";

    @Nonnull
    private final FunctionManager                    functions;

    @Nonnull
    private final TypeManager                        types;

    @Nonnull
    private final ClassFileLoader                    classFileLoader;

    @Nonnull
    private final HashMap<FunctionName, UnsafeState> unsafes      = new HashMap<>();

    @Nonnull
    private final HashMap<Integer, UnsafeState>      localStates  = new HashMap<>();

    /** The states of the offsets that are direct a parameter of the access function. The key is the placeholder of the offset. */
    @Nonnull
    private final IdentityHashMap<WasmInstruction, UnsafeState> directStates = new IdentityHashMap<>();

    /**
     * Create an instance of the manager
     * 
     * @param options
     *            compiler option/properties
     * @param classFileLoader
     *            for loading the class files
     */
    UnsafeManager( @Nonnull WasmOptions options, @Nonnull ClassFileLoader classFileLoader ) {
        this.functions = options.functions;
        this.types = options.types;
        this.classFileLoader = classFileLoader;
    }

    /**
     * Replace any Unsafe API call with direct field access.
     * 
     * @param instructions
     *            the instruction list of a function/method
     * @param className
     *            the name of the class with the function/method like: java/lang/String
     * @throws IOException
     *             If any I/O error occur
     */
    void replaceUnsafe( @Nonnull List<WasmInstruction> instructions, @Nonnull String className ) throws IOException {
        // search for Unsafe function calls
        localStates.clear();
        directStates.clear();
        for( int i = 0; i < instructions.size(); i++ ) {
            WasmInstruction instr = instructions.get( i );
            switch( instr.getType() ) {
                case CallVirtual:
                case Call:
                    WasmCallInstruction callInst = (WasmCallInstruction)instr;
                    switch( callInst.getFunctionName().className ) {
                        case UNSAFE_8:
                        case UNSAFE_11:
                        case FIELDUPDATER:
                            patch( instructions, i, callInst );
                            break;
                        case VARHANDLE:
                        case METHOD_HANDLES:
                            patchVarHandle( instructions, i, callInst );
                            break;
                        default:
                            switch( callInst.getFunctionName().signatureName ) {
                                case ARRAY_ELEMENT_VARHANDLE:
                                    patch_arrayElementVarHandle( instructions, i, callInst );
                                    break;
                                case FIND_VARHANDLE_CALLER:
                                    patch_findVarHandle( instructions, i, callInst, false, className );
                                    break;
                                case FIND_VARHANDLE_CLASS:
                                    patch_findVarHandle( instructions, i, callInst, false, null );
                                    break;
                                case MARKABLE_FIELD_OFFSET:
                                case STAMPED_FIELD_OFFSET:
                                    patch_objectFieldOffset_Java11( instructions, i, callInst, 1, 2 );
                                    break;
                                case LOOKUP:
                                    // MethodHandles.<clinit> would pull in the complete java.lang.invoke implementation
                                    // the null must have the type of the Lookup for a local variable with GC
                                    instructions.set( i, new WasmStructInstruction( StructOperator.NULL, "java/lang/invoke/MethodHandles$Lookup", null, callInst.getCodePosition(), callInst.getLineNumber(), callInst.getTypeManager() ) );
                                    break;
                            }
                    }
                    break;
                default:
            }
        }
    }

    /**
     * If the call of the function is replaced by this manager. Such a function is never compiled.
     *
     * @param name
     *            the function name
     * @return true, if the call is replaced
     */
    static boolean isReplacedMethod( @Nonnull FunctionName name ) {
        switch( name.className ) {
            case UNSAFE_8:
            case UNSAFE_11:
            case FIELDUPDATER:
            case VARHANDLE:
            case METHOD_HANDLES:
                return true;
        }
        switch( name.signatureName ) {
            case ARRAY_ELEMENT_VARHANDLE:
            case FIND_VARHANDLE_CALLER:
            case FIND_VARHANDLE_CLASS:
            case LOOKUP:
            case MARKABLE_FIELD_OFFSET:
            case STAMPED_FIELD_OFFSET:
                return true;
            default:
                return false;
        }
    }

    /**
     * Patch in the instruction list an Unsafe method call. It does not change the count of instructions.
     * 
     * @param instructions
     *            the instruction list of a function/method
     * @param idx
     *            the index in the instructions
     * @param callInst
     *            the method call to Unsafe
     * @throws IOException
     *             If any I/O error occur
     */
    private void patch( @Nonnull List<WasmInstruction> instructions, int idx, @Nonnull WasmCallInstruction callInst ) throws IOException {
        FunctionName name = callInst.getFunctionName();
        switch( name.signatureName ) {
            case "sun/misc/Unsafe.getUnsafe()Lsun/misc/Unsafe;":
            case "jdk/internal/misc/Unsafe.getUnsafe()Ljdk/internal/misc/Unsafe;":
                patch_getUnsafe( instructions, idx );
                break;
            case "sun/misc/Unsafe.objectFieldOffset(Ljava/lang/reflect/Field;)J":
            case "jdk/internal/misc/Unsafe.objectFieldOffset(Ljava/lang/reflect/Field;)J":
                patch_objectFieldOffset_Java8( instructions, idx, callInst );
                break;
            case "jdk/internal/misc/Unsafe.objectFieldOffset(Ljava/lang/Class;Ljava/lang/String;)J":
                patch_objectFieldOffset_Java11( instructions, idx, callInst, 2, 1 );
                break;
            case "java/util/concurrent/atomic/AtomicReferenceFieldUpdater.newUpdater(Ljava/lang/Class;Ljava/lang/Class;Ljava/lang/String;)Ljava/util/concurrent/atomic/AtomicReferenceFieldUpdater;":
                patch_objectFieldOffset_Java11( instructions, idx, callInst, 3, 1 );
                break;
            case "jdk/internal/misc/Unsafe.staticFieldBase(Ljava/lang/reflect/Field;)Ljava/lang/Object;":
                patch_staticFieldBase( instructions, idx, callInst );
                break;
            case "jdk/internal/misc/Unsafe.staticFieldOffset(Ljava/lang/reflect/Field;)J":
                patch_staticFieldOffset( instructions, idx, callInst );
                break;
            case "sun/misc/Unsafe.arrayBaseOffset(Ljava/lang/Class;)I":
            case "jdk/internal/misc/Unsafe.arrayBaseOffset(Ljava/lang/Class;)I":
            case "jdk/internal/misc/Unsafe.arrayBaseOffset(Ljava/lang/Class;)J": // Java 25
                patch_arrayBaseOffset( instructions, idx, callInst );
                break;
            case "sun/misc/Unsafe.arrayIndexScale(Ljava/lang/Class;)I":
            case "jdk/internal/misc/Unsafe.arrayIndexScale(Ljava/lang/Class;)I":
                patch_arrayIndexScale( instructions, idx, callInst );
                break;
            case "sun/misc/Unsafe.getObject(Ljava/lang/Object;J)Ljava/lang/Object;":
            case "sun/misc/Unsafe.getObjectVolatile(Ljava/lang/Object;J)Ljava/lang/Object;":
            case "sun/misc/Unsafe.getInt(Ljava/lang/Object;J)I":
            case "sun/misc/Unsafe.getLong(Ljava/lang/Object;J)J":
            case "jdk/internal/misc/Unsafe.getInt(Ljava/lang/Object;J)I":
            case "jdk/internal/misc/Unsafe.getLong(Ljava/lang/Object;J)J":
            case "jdk/internal/misc/Unsafe.getObject(Ljava/lang/Object;J)Ljava/lang/Object;":
            case "jdk/internal/misc/Unsafe.getObjectAcquire(Ljava/lang/Object;J)Ljava/lang/Object;":
            case "jdk/internal/misc/Unsafe.getLongOpaque(Ljava/lang/Object;J)J":
            case "jdk/internal/misc/Unsafe.getReference(Ljava/lang/Object;J)Ljava/lang/Object;":
            case "jdk/internal/misc/Unsafe.getReferenceAcquire(Ljava/lang/Object;J)Ljava/lang/Object;":
            case "jdk/internal/misc/Unsafe.getReferenceVolatile(Ljava/lang/Object;J)Ljava/lang/Object;":
            case "jdk/internal/misc/Unsafe.getReferenceOpaque(Ljava/lang/Object;J)Ljava/lang/Object;":
            case "jdk/internal/misc/Unsafe.getIntOpaque(Ljava/lang/Object;J)I":
            case "jdk/internal/misc/Unsafe.getIntAcquire(Ljava/lang/Object;J)I":
            case "jdk/internal/misc/Unsafe.getIntVolatile(Ljava/lang/Object;J)I":
            case "jdk/internal/misc/Unsafe.getLongAcquire(Ljava/lang/Object;J)J":
            case "jdk/internal/misc/Unsafe.getLongVolatile(Ljava/lang/Object;J)J":
                patchFieldFunction( instructions, idx, callInst, name, 1 );
                break;
            case "sun/misc/Unsafe.getAndAddInt(Ljava/lang/Object;JI)I":
            case "sun/misc/Unsafe.getAndSetInt(Ljava/lang/Object;JI)I":
            case "sun/misc/Unsafe.putOrderedInt(Ljava/lang/Object;JI)V":
            case "sun/misc/Unsafe.putInt(Ljava/lang/Object;JI)V":
            case "sun/misc/Unsafe.putIntVolatile(Ljava/lang/Object;JI)V":
            case "sun/misc/Unsafe.getAndAddLong(Ljava/lang/Object;JJ)J":
            case "sun/misc/Unsafe.getAndSetLong(Ljava/lang/Object;JJ)J":
            case "sun/misc/Unsafe.putOrderedLong(Ljava/lang/Object;JJ)V":
            case "sun/misc/Unsafe.putLong(Ljava/lang/Object;JJ)V":
            case "sun/misc/Unsafe.putOrderedObject(Ljava/lang/Object;JLjava/lang/Object;)V":
            case "sun/misc/Unsafe.putObjectVolatile(Ljava/lang/Object;JLjava/lang/Object;)V":
            case "sun/misc/Unsafe.putObject(Ljava/lang/Object;JLjava/lang/Object;)V":
            case "sun/misc/Unsafe.getAndSetObject(Ljava/lang/Object;JLjava/lang/Object;)Ljava/lang/Object;":
            case "jdk/internal/misc/Unsafe.getAndAddInt(Ljava/lang/Object;JI)I":
            case "jdk/internal/misc/Unsafe.getAndSetInt(Ljava/lang/Object;JI)I":
            case "jdk/internal/misc/Unsafe.putIntRelease(Ljava/lang/Object;JI)V":
            case "jdk/internal/misc/Unsafe.putInt(Ljava/lang/Object;JI)V":
            case "jdk/internal/misc/Unsafe.putIntVolatile(Ljava/lang/Object;JI)V":
            case "jdk/internal/misc/Unsafe.putByte(Ljava/lang/Object;JB)V":
            case "jdk/internal/misc/Unsafe.getAndAddLong(Ljava/lang/Object;JJ)J":
            case "jdk/internal/misc/Unsafe.getAndSetLong(Ljava/lang/Object;JJ)J":
            case "jdk/internal/misc/Unsafe.putLongRelease(Ljava/lang/Object;JJ)V":
            case "jdk/internal/misc/Unsafe.putLongVolatile(Ljava/lang/Object;JJ)V":
            case "jdk/internal/misc/Unsafe.putLong(Ljava/lang/Object;JJ)V":
            case "jdk/internal/misc/Unsafe.putObject(Ljava/lang/Object;JLjava/lang/Object;)V":
            case "jdk/internal/misc/Unsafe.putObjectRelease(Ljava/lang/Object;JLjava/lang/Object;)V":
            case "jdk/internal/misc/Unsafe.getAndBitwiseAndInt(Ljava/lang/Object;JI)I":
            case "jdk/internal/misc/Unsafe.getAndBitwiseOrInt(Ljava/lang/Object;JI)I":
            case "jdk/internal/misc/Unsafe.getAndBitwiseOrLong(Ljava/lang/Object;JJ)J":
            case "jdk/internal/misc/Unsafe.putIntOpaque(Ljava/lang/Object;JI)V":
            case "jdk/internal/misc/Unsafe.putLongOpaque(Ljava/lang/Object;JJ)V":
            case "jdk/internal/misc/Unsafe.putReference(Ljava/lang/Object;JLjava/lang/Object;)V":
            case "jdk/internal/misc/Unsafe.putReferenceRelease(Ljava/lang/Object;JLjava/lang/Object;)V":
            case "jdk/internal/misc/Unsafe.putReferenceVolatile(Ljava/lang/Object;JLjava/lang/Object;)V":
            case "jdk/internal/misc/Unsafe.putReferenceOpaque(Ljava/lang/Object;JLjava/lang/Object;)V":
            case "jdk/internal/misc/Unsafe.getAndSetReference(Ljava/lang/Object;JLjava/lang/Object;)Ljava/lang/Object;":
            case "jdk/internal/misc/Unsafe.getAndSetBoolean(Ljava/lang/Object;JZ)Z":
                patchFieldFunction( instructions, idx, callInst, name, 2 );
                break;
            case "sun/misc/Unsafe.compareAndSwapInt(Ljava/lang/Object;JII)Z":
            case "sun/misc/Unsafe.compareAndSwapLong(Ljava/lang/Object;JJJ)Z":
            case "sun/misc/Unsafe.compareAndSwapObject(Ljava/lang/Object;JLjava/lang/Object;Ljava/lang/Object;)Z":
            case "jdk/internal/misc/Unsafe.compareAndSetBoolean(Ljava/lang/Object;JZZ)Z":
            case "jdk/internal/misc/Unsafe.compareAndSetInt(Ljava/lang/Object;JII)Z":
            case "jdk/internal/misc/Unsafe.compareAndSetLong(Ljava/lang/Object;JJJ)Z":
            case "jdk/internal/misc/Unsafe.compareAndSetObject(Ljava/lang/Object;JLjava/lang/Object;Ljava/lang/Object;)Z":
            case "jdk/internal/misc/Unsafe.compareAndSetReference(Ljava/lang/Object;JLjava/lang/Object;Ljava/lang/Object;)Z":
            case "jdk/internal/misc/Unsafe.weakCompareAndSetReference(Ljava/lang/Object;JLjava/lang/Object;Ljava/lang/Object;)Z":
            case "jdk/internal/misc/Unsafe.weakCompareAndSetInt(Ljava/lang/Object;JII)Z":
            case "jdk/internal/misc/Unsafe.weakCompareAndSetIntAcquire(Ljava/lang/Object;JII)Z":
            case "jdk/internal/misc/Unsafe.weakCompareAndSetIntPlain(Ljava/lang/Object;JII)Z":
            case "jdk/internal/misc/Unsafe.weakCompareAndSetIntRelease(Ljava/lang/Object;JII)Z":
            case "jdk/internal/misc/Unsafe.weakCompareAndSetLong(Ljava/lang/Object;JJJ)Z":
            case "jdk/internal/misc/Unsafe.weakCompareAndSetLongAcquire(Ljava/lang/Object;JJJ)Z":
            case "jdk/internal/misc/Unsafe.weakCompareAndSetLongPlain(Ljava/lang/Object;JJJ)Z":
            case "jdk/internal/misc/Unsafe.weakCompareAndSetLongRelease(Ljava/lang/Object;JJJ)Z":
            case "jdk/internal/misc/Unsafe.compareAndExchangeInt(Ljava/lang/Object;JII)I":
            case "jdk/internal/misc/Unsafe.compareAndExchangeIntAcquire(Ljava/lang/Object;JII)I":
            case "jdk/internal/misc/Unsafe.compareAndExchangeIntRelease(Ljava/lang/Object;JII)I":
            case "jdk/internal/misc/Unsafe.compareAndExchangeLong(Ljava/lang/Object;JJJ)J":
            case "jdk/internal/misc/Unsafe.compareAndExchangeLongAcquire(Ljava/lang/Object;JJJ)J":
            case "jdk/internal/misc/Unsafe.compareAndExchangeLongRelease(Ljava/lang/Object;JJJ)J":
            case "jdk/internal/misc/Unsafe.compareAndExchangeReference(Ljava/lang/Object;JLjava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;":
                patchFieldFunction( instructions, idx, callInst, name, 3 );
                break;
            case "java/util/concurrent/atomic/AtomicReferenceFieldUpdater.compareAndSet(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Z":
                patchFieldFunction( instructions, idx, callInst, name, 4 );
                break;
            case "jdk/internal/misc/Unsafe.getCharUnaligned(Ljava/lang/Object;JZ)C":
            case "jdk/internal/misc/Unsafe.getShortUnaligned(Ljava/lang/Object;JZ)S":
            case "jdk/internal/misc/Unsafe.getIntUnaligned(Ljava/lang/Object;J)I":
            case "jdk/internal/misc/Unsafe.getIntUnaligned(Ljava/lang/Object;JZ)I":
            case "jdk/internal/misc/Unsafe.getLongUnaligned(Ljava/lang/Object;J)J":
            case "jdk/internal/misc/Unsafe.getLongUnaligned(Ljava/lang/Object;JZ)J":
            case "jdk/internal/misc/Unsafe.putCharUnaligned(Ljava/lang/Object;JC)V":
            case "jdk/internal/misc/Unsafe.copyMemory(Ljava/lang/Object;JLjava/lang/Object;JJ)V":
            case "jdk/internal/misc/Unsafe.copySwapMemory(Ljava/lang/Object;JLjava/lang/Object;JJJ)V":
                patch_unsupportedMemoryAccess( instructions, idx, callInst, name );
                break;
            case "jdk/internal/misc/Unsafe.isBigEndian()Z":
                patch_isBigEndian( instructions, idx, callInst );
                break;
            case "jdk/internal/misc/Unsafe.shouldBeInitialized(Ljava/lang/Class;)Z":
                replaceWithConstNumber( instructions, idx, callInst, 2, 0 );
                break;
            case "jdk/internal/misc/Unsafe.storeFence()V":
            case "jdk/internal/misc/Unsafe.storeStoreFence()V":
            case "jdk/internal/misc/Unsafe.loadFence()V":
                remove( instructions, idx, callInst, 1 );
                break;
            case "jdk/internal/misc/Unsafe.ensureClassInitialized(Ljava/lang/Class;)V":
            case "jdk/internal/misc/Unsafe.unpark(Ljava/lang/Object;)V":
            case "sun/misc/Unsafe.unpark(Ljava/lang/Object;)V":
                remove( instructions, idx, callInst, 2 );
                break;
            case "sun/misc/Unsafe.park(ZJ)V":
            case "jdk/internal/misc/Unsafe.park(ZJ)V":
                remove( instructions, idx, callInst, 3 );
                break;
            default:
                throw new WasmException( "Unsupported Unsafe method: " + name.signatureName, -1 );
        }
    }

    /**
     * Replace a call to Unsafe.getUnsafe() with a NOP operation. If the value is not saved in a variable then it is replaced
     * with null.
     * 
     * @param instructions
     *            the instruction list of a function/method
     * @param idx
     *            the index in the instructions
     */
    private void patch_getUnsafe( @Nonnull List<WasmInstruction> instructions, int idx ) {
        WasmInstruction instr = instructions.get( idx + 1 );

        // assign to a static field or to a local variable like in java.util.concurrent.ForkJoinWorkerThread$InnocuousForkJoinWorkerThread of Java 8
        if( instr.getType() == Type.Global || instr.getType() == Type.Local ) {
            nop( instructions, idx, idx + 2 );
        } else {
            // a direct method call on it like in jdk.internal.vm.ScopedValueContainer of Java 25
            WasmCallInstruction callInst = (WasmCallInstruction)instructions.get( idx );
            instructions.set( idx, new WasmStructInstruction( StructOperator.NULL, callInst.getFunctionName().className, null, callInst.getCodePosition(), callInst.getLineNumber(), callInst.getTypeManager() ) );
        }
    }

    /**
     * Find the field on which the offset is assign: long FIELD_OFFSET = UNSAFE.objectFieldOffset(...
     * 
     * @param instructions
     *            the instruction list of a function/method
     * @param idx
     *            the index in the instructions
     * @return the state
     */
    @Nonnull
    private UnsafeState findUnsafeState( @Nonnull List<WasmInstruction> instructions, int idx ) {
        // find the field on which the offset is assign: long FIELD_OFFSET = UNSAFE.objectFieldOffset(...
        WasmInstruction instr;
        idx++;
        INSTR: do {
            instr = instructions.get( idx );
            switch( instr.getType() ) {
                case Convert:
                    idx++;
                    continue INSTR;
                case Global:
                    break;
                case Jump:
                    int pos = ((JumpInstruction)instr).getJumpPosition();
                    for( idx++; idx < instructions.size(); idx++) {
                        instr = instructions.get( idx );
                        if( instr.getCodePosition() >= pos ) {
                            break;
                        }
                    }
                    continue INSTR;
                case Local:
                    // occur with jdk.internal.misc.InnocuousThread
                    UnsafeState state = new UnsafeState();
                    localStates.put( ((WasmLocalInstruction)instr).getIndex(), state );
                    return state;
                default:
                    throw new WasmException( "Unsupported assign operation for Unsafe field offset: " + instr.getType(), -1 );
            }
            break;
        } while( true );
        FunctionName fieldNameWithOffset = ((WasmGlobalInstruction)instr).getFieldName();
        UnsafeState state = unsafes.get( fieldNameWithOffset );
        if( state == null ) {
            unsafes.put( fieldNameWithOffset, state = new UnsafeState() );
        }
        return state;
    }

    /**
     * Get the class name from the stack value. It is searching a WasmConstClassInstruction that produce the value of
     * the stack value.
     * 
     * @param instructions
     *            the instruction list of a function/method
     * @param stackValue
     *            the stack value (instruction and position that produce an stack value)
     * @return the class name like: java/lang/String
     */
    @Nonnull
    private static String getClassConst( List<WasmInstruction> instructions, StackValue stackValue ) {
        WasmInstruction instr = stackValue.instr;
        switch( instr.getType() ) {
            case Local:
                int slot = ((WasmLocalInstruction)instr).getSlot();
                for( int i = stackValue.idx - 1; i >= 0; i-- ) {
                    instr = instructions.get( i );
                    if( instr.getType() == Type.Local ) {
                        WasmLocalInstruction loadInstr = (WasmLocalInstruction)instr;
                        if( loadInstr.getSlot() == slot && loadInstr.getOperator() == VariableOperator.set ) {
                            stackValue = StackInspector.findInstructionThatPushValue( instructions.subList( 0, i ), 1, instr.getCodePosition() );
                            instr = stackValue.instr;
                            break;
                        }

                    }
                }
                break;
            default:
        }
        return ((WasmConstClassInstruction)instr).getValue();
    }

    /**
     * Patch a method call to Unsafe.objectFieldOffset() and find the parameter for other patch operations.
     * 
     * @param instructions
     *            the instruction list
     * @param idx
     *            the index in the instructions
     * @param callInst
     *            the method call to Unsafe
     * @throws IOException
     *             If any I/O error occur
     */
    private void patch_objectFieldOffset_Java8( List<WasmInstruction> instructions, int idx, WasmCallInstruction callInst ) throws IOException {
        UnsafeState state = findUnsafeState( instructions, idx );

        // objectFieldOffset() has 2 parameters THIS(Unsafe) and a Field
        List<WasmInstruction> paramInstructions = instructions.subList( 0, idx );
        int from = StackInspector.findInstructionThatPushValue( paramInstructions, 2, callInst.getCodePosition() ).idx;

        StackValue stackValue = StackInspector.findInstructionThatPushValue( paramInstructions, 1, callInst.getCodePosition() );
        WasmInstruction instr = stackValue.instr;
        WasmCallInstruction fieldInst = (WasmCallInstruction)instr;

        FunctionName fieldFuncName = fieldInst.getFunctionName();
        switch( fieldFuncName.signatureName ) {
            case "java/lang/Class.getDeclaredField(Ljava/lang/String;)Ljava/lang/reflect/Field;":
                stackValue = StackInspector.findInstructionThatPushValue( instructions.subList( 0, stackValue.idx ), 1, fieldInst.getCodePosition() );
                state.fieldName = ((WasmConstStringInstruction)stackValue.instr).getValue();

                // find the class value on which getDeclaredField is called
                stackValue = StackInspector.findInstructionThatPushValue( instructions.subList( 0, stackValue.idx ), 1, fieldInst.getCodePosition() );
                state.typeName = getClassConst( instructions, stackValue );
                break;

            default:
                throw new WasmException( "Unsupported Unsafe method to get target field: " + fieldFuncName.signatureName, -1 );
        }

        useFieldName( state );
        nop( instructions, from, idx + 2 );
    }

    /**
     * Patch a method call to Unsafe.objectFieldOffset() and find the parameter for other patch operations.
     * 
     * @param instructions
     *            the instruction list
     * @param idx
     *            the index in the instructions
     * @param callInst
     *            the method call to Unsafe
     * @param classParamIdx
     *            the position of the class parameter on the stack, 1 is the last parameter
     * @param nameParamIdx
     *            the position of the field name parameter on the stack, 1 is the last parameter
     * @throws IOException
     *             If any I/O error occur
     */
    private void patch_objectFieldOffset_Java11( List<WasmInstruction> instructions, int idx, WasmCallInstruction callInst, int classParamIdx, int nameParamIdx ) throws IOException {
        boolean isDirect = isDirectParameter( instructions.get( idx + 1 ) );
        UnsafeState state = isDirect ? new UnsafeState() : findUnsafeState( instructions, idx );

        // objectFieldOffset() has 3 parameters THIS(Unsafe), class and the fieldname
        List<WasmInstruction> paramInstructions = instructions.subList( 0, idx );
        int from = StackInspector.findInstructionThatPushValue( paramInstructions, 3, callInst.getCodePosition() ).idx;

        StackValue stackValue = StackInspector.findInstructionThatPushValue( paramInstructions, nameParamIdx, callInst.getCodePosition() );
        state.fieldName = ((WasmConstStringInstruction)stackValue.instr).getValue();

        // find the class value on which getDeclaredField is called
        stackValue = StackInspector.findInstructionThatPushValue( paramInstructions, classParamIdx, callInst.getCodePosition() );
        state.typeName = getClassConst( instructions, stackValue );

        useFieldName( state );
        if( isDirect ) {
            // the access function needs a value as offset
            nop( instructions, from, idx );
            WasmInstruction placeholder = new WasmConstNumberInstruction( 0L, callInst.getCodePosition(), callInst.getLineNumber() );
            instructions.set( idx, placeholder );
            directStates.put( placeholder, state );
        } else {
            nop( instructions, from, idx + 2 );
        }
    }

    /**
     * If the offset is not assigned to a variable. It is a parameter of the access function like in
     * java.util.concurrent.CopyOnWriteArrayList of Java 25:
     *
     * <pre>
     * <code>
     * U.putReference( this, U.objectFieldOffset( CopyOnWriteArrayList.class, "lock" ), new Object() );
     * </code>
     * </pre>
     *
     * @param next
     *            the instruction after the call of objectFieldOffset
     * @return true, if it is a parameter
     */
    private static boolean isDirectParameter( @Nonnull WasmInstruction next ) {
        switch( next.getType() ) {
            case Convert:
            case Jump:
                return false;
            case Global:
                return next.getPushValueType() != null;
            case Local:
                return ((WasmLocalInstruction)next).getOperator() == VariableOperator.get;
            default:
                return true;
        }
    }

    /**
     * Patch a method call to Unsafe.staticFieldBase(). The value is not needed because the static field is accessed
     * directly. It is replaced with null.
     *
     * @param instructions
     *            the instruction list
     * @param idx
     *            the index in the instructions
     * @param callInst
     *            the method call to Unsafe
     */
    private void patch_staticFieldBase( List<WasmInstruction> instructions, int idx, WasmCallInstruction callInst ) {
        // staticFieldBase() has 2 parameters THIS(Unsafe) and a Field
        int from = StackInspector.findInstructionThatPushValue( instructions.subList( 0, idx ), 2, callInst.getCodePosition() ).idx;
        nop( instructions, from, idx );
        instructions.set( idx, new WasmStructInstruction( StructOperator.NULL, "java/lang/Object", null, callInst.getCodePosition(), callInst.getLineNumber(), callInst.getTypeManager() ) );
    }

    /**
     * Patch a method call to Unsafe.staticFieldOffset() and find the parameter for other patch operations. The Field was
     * saved in a local variable because it is also needed for staticFieldBase(), see java.util.concurrent.ForkJoinPool in
     * Java 21.
     *
     * @param instructions
     *            the instruction list
     * @param idx
     *            the index in the instructions
     * @param callInst
     *            the method call to Unsafe
     * @throws IOException
     *             If any I/O error occur
     */
    private void patch_staticFieldOffset( List<WasmInstruction> instructions, int idx, WasmCallInstruction callInst ) throws IOException {
        UnsafeState state = findUnsafeState( instructions, idx );

        // staticFieldOffset() has 2 parameters THIS(Unsafe) and a Field
        List<WasmInstruction> paramInstructions = instructions.subList( 0, idx );
        int from = StackInspector.findInstructionThatPushValue( paramInstructions, 2, callInst.getCodePosition() ).idx;
        StackValue fieldValue = StackInspector.findInstructionThatPushValue( paramInstructions, 1, callInst.getCodePosition() );

        int setIdx = -1;
        if( fieldValue.instr.getType() == Type.Local ) {
            int slot = ((WasmLocalInstruction)fieldValue.instr).getSlot();
            for( int i = fieldValue.idx - 1; i >= 0; i-- ) {
                WasmInstruction instr = instructions.get( i );
                if( instr.getType() == Type.Local && ((WasmLocalInstruction)instr).getSlot() == slot && ((WasmLocalInstruction)instr).getOperator() == VariableOperator.set ) {
                    setIdx = i;
                    fieldValue = StackInspector.findInstructionThatPushValue( instructions.subList( 0, i ), 1, instr.getCodePosition() );
                    break;
                }
            }
        }
        if( !(fieldValue.instr instanceof WasmCallInstruction) || !"java/lang/Class.getDeclaredField(Ljava/lang/String;)Ljava/lang/reflect/Field;".equals( ((WasmCallInstruction)fieldValue.instr).getFunctionName().signatureName ) ) {
            throw new WasmException( "Unsupported Unsafe method to get target field: " + fieldValue.instr, -1 );
        }

        int codePosition = fieldValue.instr.getCodePosition();
        StackValue stackValue = StackInspector.findInstructionThatPushValue( instructions.subList( 0, fieldValue.idx ), 1, codePosition );
        state.fieldName = ((WasmConstStringInstruction)stackValue.instr).getValue();
        stackValue = StackInspector.findInstructionThatPushValue( instructions.subList( 0, stackValue.idx ), 1, codePosition );
        state.typeName = getClassConst( instructions, stackValue );
        state.isStatic = true;
        state.fieldType = classFileLoader.get( state.typeName ).getField( state.fieldName ).getType();

        if( setIdx >= 0 ) {
            // the reflection call and the assign to the local variable
            nop( instructions, stackValue.idx, setIdx + 1 );
        }
        nop( instructions, from, idx + 2 );
    }

    /**
     * Patch a method call to Unsafe.arrayBaseOffset() and find the parameter for other patch operations.
     * 
     * @param instructions
     *            the instruction list
     * @param idx
     *            the index in the instructions
     * @param callInst
     *            the method call to Unsafe
     */
    private void patch_arrayBaseOffset( List<WasmInstruction> instructions, int idx, WasmCallInstruction callInst ) {
        UnsafeState state = findUnsafeState( instructions, idx );

        // objectFieldOffset() has 2 parameters THIS(Unsafe) and a Class from an array
        List<WasmInstruction> paramInstructions = instructions.subList( 0, idx );
        int from = StackInspector.findInstructionThatPushValue( paramInstructions, 2, callInst.getCodePosition() ).idx;

        StackValue stackValue = StackInspector.findInstructionThatPushValue( paramInstructions, 1, callInst.getCodePosition() );
        state.typeName = getClassConst( instructions, stackValue );

        nop( instructions, from, idx );
        // we put the constant value 0 on the stack, we does not need array base offset in WASM
        ValueType offsetType = callInst.getPushValueType() == ValueType.i64 ? ValueType.i64 : ValueType.i32; // long since Java 25
        instructions.set( idx, new WasmConstNumberInstruction( 0L, offsetType, callInst.getCodePosition(), callInst.getLineNumber() ) );
    }

    /**
     * Patch method call to Unsafe.arrayIndexScale()
     * 
     * @param instructions
     *            the instruction list
     * @param idx
     *            the index in the instructions
     * @param callInst
     *            the method call to Unsafe
     */
    private void patch_arrayIndexScale( List<WasmInstruction> instructions, int idx, WasmCallInstruction callInst ) {
        int from = StackInspector.findInstructionThatPushValue( instructions.subList( 0, idx ), 2, callInst.getCodePosition() ).idx;

        nop( instructions, from, idx );
        // we put the constant value 1 on the stack because we does not want shift array positions
        instructions.set( idx, new WasmConstNumberInstruction( 1, callInst.getCodePosition(), callInst.getLineNumber() ) );
    }

    /**
     * Mark the field as used
     * 
     * @param state
     *            the state
     * @throws IOException
     *             If any I/O error occur
     */
    private void useFieldName( @Nonnull UnsafeState state ) throws IOException {
        FieldInfo fieldInfo = classFileLoader.get( state.typeName ).getField( state.fieldName );
        NamedStorageType fieldName = new NamedStorageType( state.typeName, fieldInfo, types );
        types.valueOf( state.typeName ).useFieldName( fieldName );
        state.fieldType = fieldInfo.getType();
    }

    /**
     * Patch an unsafe function that access a field
     * 
     * @param instructions
     *            the instruction list
     * @param idx
     *            the index in the instructions
     * @param callInst
     *            the method call to Unsafe
     * @param name
     *            the calling function
     * @param fieldNameParam
     *            the function parameter on the stack with the field offset on the stack. This must be a long (Java signature "J") for Unsafe. This is the parameter count from right.
     */
    private void patchFieldFunction( List<WasmInstruction> instructions, int idx, final WasmCallInstruction callInst, FunctionName name, int fieldNameParam ) {
        StackValue stackValue = StackInspector.findInstructionThatPushValue( instructions.subList( 0, idx ), fieldNameParam, callInst.getCodePosition() );
        WasmInstruction instr = stackValue.instr;

        Set<FunctionName> fieldNames;
        FunctionName fieldNameWithOffset = null;
        UnsafeState state = null;
        if( instr.getType() == Type.Global ) {
            fieldNameWithOffset = ((WasmGlobalInstruction)instr).getFieldName();
            fieldNames = Collections.singleton( fieldNameWithOffset );
        } else {
            fieldNames = new HashSet<>();
            if( instr.getType() == Type.Local ) {
                // occur with jdk.internal.misc.InnocuousThread
                state = localStates.get(  ((WasmLocalInstruction)instr).getIndex() );
            } else {
                state = directStates.get( instr );
            }
            if( state != null ) {
                fieldNameWithOffset = new FunctionName( state.typeName, state.fieldName, "" );
            }
            if( fieldNameWithOffset == null ) {
                // java.util.concurrent.ConcurrentHashMap.tabAt() calculate a value with the field
                int pos2 = stackValue.idx;
                stackValue = StackInspector.findInstructionThatPushValue( instructions.subList( 0, idx ), fieldNameParam + 1, callInst.getCodePosition() );
                int i = stackValue.idx;
                for( ; i <= pos2; i++ ) {
                    FunctionName offsetField = getOffsetField( instructions.get( i ) );
                    if( offsetField != null ) {
                        fieldNameWithOffset = offsetField;
                        fieldNames.add( offsetField );
                    }
                }
                if( fieldNameWithOffset == null ) {
                    // java.util.concurrent.ForkJoinPool of Java 8 saves the calculated value in a local variable first
                    fieldNameWithOffset = findFieldNamesFromLocal( instructions, pos2, fieldNames );
                }
            }
        }

        // this is the second position that we need to patch the signature
        List<AnyType> signatureTypes = new ArrayList<>();
        for( ValueTypeParser it = new ValueTypeParser( name.signature, types ); it.hasNext(); ) {
            signatureTypes.add( it.next() );
        }
        String valueType = fieldNameWithOffset.className;
        for(FunctionName fieldNameWithOffset_ : fieldNames ) {
            UnsafeState st = unsafes.get( fieldNameWithOffset_ );
            if( st != null && st.typeName != null ) {
                valueType = st.getTargetType(); // if not found then we are in the scan phase. The static code was not scanned yet.
                break;
            }
        }
        signatureTypes.add( 1, types.valueOf( valueType ) );

        UnsafeState state_ = state;

        WatCodeSyntheticFunctionName func =
                        new WatCodeSyntheticFunctionName( fieldNameWithOffset.className, '.' + fieldNameWithOffset.methodName + '.' + name.methodName, name.signature, "", signatureTypes ) {
                            @Override
                            public Iterator<AnyType> getSignature( TypeManager types ) {
                                // The first instance of this function name is used. If it was created in the scan
                                // phase before the static code with the field offset was scanned then the type of the
                                // object parameter was not known. We update it now.
                                for( FunctionName fieldNameWithOffset_ : fieldNames ) {
                                    UnsafeState st = unsafes.get( fieldNameWithOffset_ );
                                    if( st != null && st.typeName != null ) {
                                        signatureTypes.set( 1, types.valueOf( st.getTargetType() ) );
                                        break;
                                    }
                                }
                                return super.getSignature( types );
                            }

                            @Override
                            protected String getCode() {
                                UnsafeState state = state_;
                                for(FunctionName fieldNameWithOffset : fieldNames ) {
                                    if( state != null ) {
                                        break;
                                    }
                                    state = unsafes.get( fieldNameWithOffset );
                                }
                                if( state == null ) {
                                    if( functions.isFinish() ) {
                                        throw new RuntimeException( this.fullName + name.signature );
                                    }
                                    // we are in the scan phase. The static code was not scanned yet.
                                    return "";
                                }
                                AnyType[] paramTypes = callInst.getPopValueTypes();
                                String target; // the object or the array with the index
                                String load;
                                String store;
                                if( state.isStatic ) {
                                    target = "";
                                    load = "global.get $" + state.typeName + '.' + state.fieldName;
                                    store = " global.set $" + state.typeName + '.' + state.fieldName;
                                } else if( state.fieldName != null ) {
                                    // field access
                                    target = "local.get 1 "; // THIS
                                    load = target + "struct.get " + state.typeName + ' ' + state.fieldName;
                                    store = " struct.set " + state.typeName + ' ' + state.fieldName;
                                } else {
                                    // array access
                                    target = "local.get 1 " // the array
                                                    + "local.get 2 " // the array index
                                                    + "i32.wrap_i64 "; // long -> int
                                    load = target + "array.get " + state.typeName;
                                    store = " array.set " + state.typeName;
                                }
                                switch( name.methodName ) {
                                    case "compareAndSwapInt":
                                    case "compareAndSetInt":
                                    case "compareAndSetBoolean":
                                    case "compareAndSwapLong":
                                    case "compareAndSetLong":
                                    case "compareAndSwapObject":
                                    case "compareAndSetObject":
                                    case "compareAndSetReference":
                                    case "weakCompareAndSetReference":
                                    case "weakCompareAndSetInt":
                                    case "weakCompareAndSetIntAcquire":
                                    case "weakCompareAndSetIntPlain":
                                    case "weakCompareAndSetIntRelease":
                                    case "weakCompareAndSetLong":
                                    case "weakCompareAndSetLongAcquire":
                                    case "weakCompareAndSetLongPlain":
                                    case "weakCompareAndSetLongRelease":
                                    case "compareAndSet": // AtomicReferenceFieldUpdater
                                        int paramOffset = "java/util/concurrent/atomic/AtomicReferenceFieldUpdater".equals( name.className ) ? -1 : 0;
                                        return load //
                                                        + " local.get " + (3 + paramOffset) // expected
                                                        + ' ' + getCompareType( paramTypes[3] ) + ".eq" //
                                                        + " if " //
                                                        + target //
                                                        + "local.get " + (4 + paramOffset) // update
                                                        + store //
                                                        + " i32.const 1" //
                                                        + " return" //
                                                        + " end" //
                                                        + " i32.const 0" //
                                                        + " return";

                                    case "compareAndExchangeInt":
                                    case "compareAndExchangeIntAcquire":
                                    case "compareAndExchangeIntRelease":
                                    case "compareAndExchangeLong":
                                    case "compareAndExchangeLongAcquire":
                                    case "compareAndExchangeLongRelease":
                                    case "compareAndExchangeReference":
                                        return load //
                                                        + " local.tee 5" // temp
                                                        + " local.get 3 " // expected
                                                        + getCompareType( paramTypes[3] ) + ".eq" //
                                                        + " if " //
                                                        + target //
                                                        + "local.get 4" // update
                                                        + store //
                                                        + " end" //
                                                        + " local.get 5" // temp
                                                        + " return";

                                    case "getAndAddInt":
                                    case "getAndAddLong":
                                    case "getAndBitwiseAndInt":
                                    case "getAndBitwiseOrInt":
                                    case "getAndBitwiseOrLong":
                                        String operator;
                                        switch( name.methodName ) {
                                            case "getAndBitwiseAndInt":
                                                operator = ".and";
                                                break;
                                            case "getAndBitwiseOrInt":
                                            case "getAndBitwiseOrLong":
                                                operator = ".or";
                                                break;
                                            default:
                                                operator = ".add";
                                        }
                                        return target //
                                                        + load //
                                                        + " local.tee 4" // temp
                                                        + " local.get 3 " // delta
                                                        + paramTypes[3] + operator //
                                                        + store //
                                                        + " local.get 4" // temp
                                                        + " return";

                                    case "getAndSetInt":
                                    case "getAndSetLong":
                                    case "getAndSetObject":
                                    case "getAndSetReference":
                                    case "getAndSetBoolean":
                                        return load //
                                                        + ' ' + target //
                                                        + "local.get 3" // newValue
                                                        + store //
                                                        + " return";

                                    case "putOrderedInt":
                                    case "putInt":
                                    case "putByte":
                                    case "putIntVolatile":
                                    case "putOrderedLong":
                                    case "putLong":
                                    case "putLongVolatile":
                                    case "putOrderedObject":
                                    case "putObjectVolatile":
                                    case "putObject":
                                    case "putObjectRelease":
                                    case "putIntRelease":
                                    case "putLongRelease":
                                    case "putIntOpaque":
                                    case "putLongOpaque":
                                    case "putReference":
                                    case "putReferenceRelease":
                                    case "putReferenceVolatile":
                                    case "putReferenceOpaque":
                                        return target //
                                                        + "local.get 3" // x
                                                        + store;

                                    case "getInt":
                                    case "getIntOpaque":
                                    case "getIntAcquire":
                                    case "getIntVolatile":
                                    case "getLong":
                                    case "getObject":
                                    case "getObjectVolatile":
                                    case "getObjectAcquire":
                                    case "getLongOpaque":
                                    case "getLongAcquire":
                                    case "getLongVolatile":
                                    case "getReference":
                                    case "getReferenceAcquire":
                                    case "getReferenceVolatile":
                                    case "getReferenceOpaque":
                                        return load + " return";
                                }

                                throw new RuntimeException( name.signatureName );
                            }
                        };
        boolean needThisParameter = false;
        functions.markAsNeeded( func, needThisParameter ); // original function has an THIS parameter of the Unsafe instance, we need to consume it
        WasmCallInstruction call = new WasmCallInstruction( func, callInst.getCodePosition(), callInst.getLineNumber(), callInst.getTypeManager(), needThisParameter );
        instructions.set( idx, call );

        // a virtual method call has also a DUP of this because we need for virtual method dispatch the parameter 2 times.
        for( int i = stackValue.idx; i >= 0; i-- ) {
            instr = instructions.get( i );
            if( instr.getType() == Type.DupThis && ((DupThis)instr).getValue() == callInst ) {
                nop( instructions, i, i + 1 );
                break;
            }
        }
    }

    /**
     * Get the type prefix of the WAT instruction to compare two values.
     *
     * @param type
     *            the type of the values
     * @return the type
     */
    @Nonnull
    private static AnyType getCompareType( @Nonnull AnyType type ) {
        return type.isRefType() ? ValueType.ref : type == ValueType.bool ? ValueType.i32 : type;
    }

    /**
     * Get the static field with the offset that is used from the instruction.
     *
     * @param instr
     *            the instruction
     * @return the field or null, if the instruction does not use a static field
     */
    @Nullable
    private static FunctionName getOffsetField( @Nonnull WasmInstruction instr ) {
        switch( instr.getType() ) {
            case Global:
                return ((WasmGlobalInstruction)instr).getFieldName();
            case Call:
                if( SLOT_OFFSET.equals( ((WasmCallInstruction)instr).getFunctionName().signatureName ) ) {
                    return new FunctionName( "java/util/concurrent/ForkJoinPool", "ABASE", "J" );
                }
                return null;
            default:
                return null;
        }
    }

    /**
     * Find the fields from which the value of a local variable was calculated. For example:
     *
     * <pre>
     * <code>
     * long j = ((index &amp; mask) &lt;&lt; ASHIFT) + ABASE;
     * U.getObject( array, j );
     * </code>
     * </pre>
     *
     * @param instructions
     *            the instruction list
     * @param idx
     *            the index of the instruction that push the value of the variable, it can be a convert from int to long
     * @param fieldNames
     *            the container for the found fields
     * @return the last found field
     */
    @Nonnull
    private static FunctionName findFieldNamesFromLocal( List<WasmInstruction> instructions, int idx, Set<FunctionName> fieldNames ) {
        WasmInstruction instr = instructions.get( idx );
        if( instr.getType() == Type.Convert ) {
            instr = instructions.get( --idx );
        }
        FunctionName fieldName = null;
        if( instr.getType() == Type.Local ) {
            int slot = ((WasmLocalInstruction)instr).getSlot();
            while( --idx >= 0 ) {
                instr = instructions.get( idx );
                if( instr.getType() == Type.Local && ((WasmLocalInstruction)instr).getSlot() == slot && ((WasmLocalInstruction)instr).getOperator() != VariableOperator.get ) {
                    // go back to the first instruction of the expression that is assigned
                    int from = idx;
                    for( int count = 1; count > 0 && from > 0; ) {
                        instr = instructions.get( --from );
                        count += instr.getPopCount() - (instr.getPushValueType() != null ? 1 : 0);
                    }
                    if( from == idx - 1 && instructions.get( from ).getType() == Type.Local ) {
                        // a copy of another variable, for example from a dup: foo( a, k = slotOffset( i ) )
                        return findFieldNamesFromLocal( instructions, from, fieldNames );
                    }
                    for( ; from < idx; from++ ) {
                        FunctionName offsetField = getOffsetField( instructions.get( from ) );
                        if( offsetField != null ) {
                            fieldName = offsetField;
                            fieldNames.add( offsetField );
                        }
                    }
                    break;
                }
            }
        }
        if( fieldName == null ) {
            throw new WasmException( "Unsupported Unsafe field offset: " + instr, -1 );
        }
        return fieldName;
    }

    /**
     * Patch an unsafe function that access the memory with byte offsets over the array elements. This is not possible in
     * WebAssembly. The callers must be replaced.
     * 
     * @param instructions
     *            the instruction list
     * @param idx
     *            the index in the instructions
     * @param callInst
     *            the method call to Unsafe
     * @param name
     *            the calling function
     */
    private void patch_unsupportedMemoryAccess( List<WasmInstruction> instructions, int idx, final WasmCallInstruction callInst, FunctionName name ) {
        replaceWithSyntheticCall( instructions, idx, callInst, //
                                  new WatCodeSyntheticFunctionName( "", name.methodName, name.signature, "unreachable", getSyntheticSignature( callInst ) ) );
    }

    /**
     * Patch an unsafe function that access a field
     * 
     * @param instructions
     *            the instruction list
     * @param idx
     *            the index in the instructions
     * @param callInst
     *            the method call to Unsafe
     */
    private void patch_isBigEndian( List<WasmInstruction> instructions, int idx, final WasmCallInstruction callInst ) {
//        int from = StackInspector.findInstructionThatPushValue( instructions.subList( 0, idx ), 1, callInst.getCodePosition() ).idx;
//
//        nop( instructions, from, idx );

        // on x86 use little endian
        instructions.set( idx, new WasmConstNumberInstruction( 0, callInst.getCodePosition(), callInst.getLineNumber() ) );
    }

    /**
     * Patch an unsafe function that access a field
     * 
     * @param instructions
     *            the instruction list
     * @param idx
     *            the index in the instructions
     * @param callInst
     *            the method call to Unsafe
     */
    private void replaceWithConstNumber( List<WasmInstruction> instructions, int idx, final WasmCallInstruction callInst, int paramCount, int number ) {
        int from = StackInspector.findInstructionThatPushValue( instructions.subList( 0, idx ), 1, callInst.getCodePosition() ).idx;

        nop( instructions, from, idx );

        // on x86 use little endian
        instructions.set( idx, new WasmConstNumberInstruction( number, callInst.getCodePosition(), callInst.getLineNumber() ) );
    }

    /**
     * Remove an unsafe function that access a field
     * 
     * @param instructions
     *            the instruction list
     * @param idx
     *            the index in the instructions
     * @param callInst
     *            the method call to Unsafe
     * @param paramCount
     *            the count of params that must be removed from stack (including THIS if instance method)
     */
    private void remove( List<WasmInstruction> instructions, int idx, final WasmCallInstruction callInst, int paramCount ) {
        int from = StackInspector.findInstructionThatPushValue( instructions.subList( 0, idx ), paramCount, callInst.getCodePosition() ).idx;

        nop( instructions, from, idx + 1 );
    }

    /**
     * Replace the instructions with NOP operations
     * 
     * @param instructions
     *            the instruction list
     * @param from
     *            starting index
     * @param to
     *            end index
     */
    private void nop( List<WasmInstruction> instructions, int from, int to ) {
        for( int i = from; i < to; i++ ) {
            WasmInstruction instr = instructions.get( i );
            instructions.set( i, new WasmNopInstruction( instr.getCodePosition(), instr.getLineNumber() ) );
        }
    }

    /**
     * Patch a method call to MethodHandles.Lookup or VarHandle.
     *
     * @param instructions
     *            the instruction list
     * @param idx
     *            the index in the instructions
     * @param callInst
     *            the method call
     * @throws IOException
     *             If any I/O error occur
     */
    private void patchVarHandle( List<WasmInstruction> instructions, int idx, WasmCallInstruction callInst ) throws IOException {
        FunctionName name = callInst.getFunctionName();
        switch( name.methodName ) {
            case "findVarHandle":
                patch_findVarHandle( instructions, idx, callInst, false, null );
                break;
            case "findStaticVarHandle":
                patch_findVarHandle( instructions, idx, callInst, true, null );
                break;
            case "ensureInitialized":
                // all static initializer are running in the start function, there is nothing to do. It returns the class.
                replaceWithSyntheticCall( instructions, idx, callInst, //
                                          new WatCodeSyntheticFunctionName( "", "ensureInitialized", name.signature, "local.get 1 return", getSyntheticSignature( callInst ) ) );
                break;
            case "get":
            case "getVolatile":
            case "getAcquire":
            case "getOpaque":
            case "set":
            case "setVolatile":
            case "setRelease":
            case "setOpaque":
            case "compareAndSet":
            case "weakCompareAndSet":
            case "weakCompareAndSetPlain":
            case "weakCompareAndSetAcquire":
            case "weakCompareAndSetRelease":
            case "compareAndExchange":
            case "compareAndExchangeAcquire":
            case "compareAndExchangeRelease":
            case "getAndSet":
            case "getAndSetAcquire":
            case "getAndSetRelease":
            case "getAndAdd":
            case "getAndAddAcquire":
            case "getAndAddRelease":
            case "getAndBitwiseOr":
            case "getAndBitwiseOrAcquire":
            case "getAndBitwiseOrRelease":
            case "getAndBitwiseAnd":
            case "getAndBitwiseAndAcquire":
            case "getAndBitwiseAndRelease":
            case "getAndBitwiseXor":
            case "getAndBitwiseXorAcquire":
            case "getAndBitwiseXorRelease":
                if( !VARHANDLE.equals( name.className ) ) {
                    throw new WasmException( "Unsupported VarHandle method: " + name.signatureName, -1 );
                }
                patchVarHandleAccess( instructions, idx, callInst, name );
                break;
            case "fullFence":
            case "acquireFence":
            case "releaseFence":
            case "loadLoadFence":
            case "storeStoreFence":
                // static methods without parameters. WebAssembly is single threaded, there is nothing to order.
                nop( instructions, idx, idx + 1 );
                break;
            default:
                throw new WasmException( "Unsupported VarHandle method: " + name.signatureName, -1 );
        }
    }

    /**
     * Patch a method call to MethodHandles.arrayElementVarHandle(Class). The VarHandle is not created. Instead the array
     * type is saved. The calls on the VarHandle are replaced with array operations.
     *
     * <pre>
     * <code>
     * static final VarHandle QA = MethodHandles.arrayElementVarHandle( ForkJoinTask[].class );
     * </code>
     * </pre>
     *
     * @param instructions
     *            the instruction list
     * @param idx
     *            the index in the instructions
     * @param callInst
     *            the method call to MethodHandles.arrayElementVarHandle
     */
    private void patch_arrayElementVarHandle( List<WasmInstruction> instructions, int idx, WasmCallInstruction callInst ) {
        UnsafeState state = findUnsafeState( instructions, idx );

        // arrayElementVarHandle() is static and has 1 parameter, the class of the array
        StackValue stackValue = StackInspector.findInstructionThatPushValue( instructions.subList( 0, idx ), 1, callInst.getCodePosition() );
        state.typeName = getClassConst( instructions, stackValue );
        state.fieldName = null; // marker for array access

        nop( instructions, stackValue.idx, idx + 2 );
    }

    /**
     * Patch a method call to MethodHandles.Lookup.findVarHandle() or findStaticVarHandle() and find the parameter for
     * other patch operations.
     *
     * @param instructions
     *            the instruction list
     * @param idx
     *            the index in the instructions
     * @param callInst
     *            the method call to Lookup
     * @param isStatic
     *            true, if the VarHandle is for a static field
     * @param className
     *            the name of the class with the field or null, if the class is a parameter of the method call
     * @throws IOException
     *             If any I/O error occur
     */
    private void patch_findVarHandle( List<WasmInstruction> instructions, int idx, WasmCallInstruction callInst, boolean isStatic, @Nullable String className ) throws IOException {
        UnsafeState state = findUnsafeState( instructions, idx );

        // findVarHandle() has 4 parameters THIS(Lookup), class (optional), the fieldname and the type
        List<WasmInstruction> paramInstructions = instructions.subList( 0, idx );
        int from = StackInspector.findInstructionThatPushValue( paramInstructions, className == null ? 4 : 3, callInst.getCodePosition() ).idx;

        StackValue stackValue = StackInspector.findInstructionThatPushValue( paramInstructions, 2, callInst.getCodePosition() );
        state.fieldName = ((WasmConstStringInstruction)stackValue.instr).getValue();

        if( className == null ) {
            // find the class value on which findVarHandle is called
            stackValue = StackInspector.findInstructionThatPushValue( paramInstructions, 3, callInst.getCodePosition() );
            className = getClassConst( instructions, stackValue );
        }
        state.typeName = className;

        if( isStatic ) {
            state.isStatic = true;
            state.fieldType = classFileLoader.get( state.typeName ).getField( state.fieldName ).getType();
        } else {
            useFieldName( state );
        }
        nop( instructions, from, idx + 2 );
    }

    /**
     * Patch an access method of a VarHandle (get, set, compareAndSet, getAndAdd, ...). The VarHandle must be saved in a
     * static field which was assigned with MethodHandles.Lookup.findVarHandle(), findStaticVarHandle() or
     * MethodHandles.arrayElementVarHandle().
     * The call is replaced with a call to a synthetic function that accesses the field or the array element directly.
     * The VarHandle itself stays the first parameter of the synthetic function but is not used.
     *
     * @param instructions
     *            the instruction list
     * @param idx
     *            the index in the instructions
     * @param callInst
     *            the method call to the VarHandle
     * @param name
     *            the calling function
     */
    private void patchVarHandleAccess( List<WasmInstruction> instructions, int idx, final WasmCallInstruction callInst, FunctionName name ) {
        // the VarHandle is the first parameter (THIS) of the call
        StackValue stackValue = StackInspector.findInstructionThatPushValue( instructions.subList( 0, idx ), callInst.getPopCount(), callInst.getCodePosition() );
        if( stackValue.instr.getType() != Type.Global ) {
            throw new WasmException( "Unsupported VarHandle that is not a static field: " + name.signatureName, callInst.getLineNumber() );
        }
        FunctionName varHandleField = ((WasmGlobalInstruction)stackValue.instr).getFieldName();

        WatCodeSyntheticFunctionName func =
                        new WatCodeSyntheticFunctionName( varHandleField.className, '.' + varHandleField.methodName + '.' + name.methodName, name.signature, "", getSyntheticSignature( callInst ) ) {
                            @Override
                            protected String getCode() {
                                UnsafeState state = unsafes.get( varHandleField );
                                if( state == null ) {
                                    if( functions.isFinish() ) {
                                        throw new WasmException( "VarHandle was not initialized with findVarHandle() or arrayElementVarHandle(): " + varHandleField.signatureName, -1 );
                                    }
                                    // we are in the scan phase. The static code was not scanned yet.
                                    return "";
                                }
                                return getVarHandleCode( state, name );
                            }
                        };
        replaceWithSyntheticCall( instructions, idx, callInst, func );
    }

    /**
     * Get the signature for a static synthetic function that replace a virtual method. The object (THIS), the parameters of
     * the call site and the return type.
     *
     * @param callInst
     *            the virtual method call
     * @return the types
     */
    @Nonnull
    private List<AnyType> getSyntheticSignature( WasmCallInstruction callInst ) {
        List<AnyType> signatureTypes = new ArrayList<>();
        signatureTypes.add( callInst.getPopValueTypes()[0] );
        for( ValueTypeParser it = new ValueTypeParser( callInst.getFunctionName().signature, types ); it.hasNext(); ) {
            signatureTypes.add( it.next() );
        }
        return signatureTypes;
    }

    /**
     * Replace a virtual method call with the call to a static synthetic function. The object (THIS) is the first parameter.
     *
     * @param instructions
     *            the instruction list
     * @param idx
     *            the index in the instructions
     * @param callInst
     *            the virtual method call
     * @param func
     *            the synthetic function
     */
    private void replaceWithSyntheticCall( List<WasmInstruction> instructions, int idx, WasmCallInstruction callInst, FunctionName func ) {
        functions.markAsNeeded( func, false );
        WasmCallInstruction call = new WasmCallInstruction( func, callInst.getCodePosition(), callInst.getLineNumber(), callInst.getTypeManager(), false );
        instructions.set( idx, call );

        // a virtual method call has also a DUP of this because we need for virtual method dispatch the parameter 2 times.
        for( int i = idx; i >= 0; i-- ) {
            WasmInstruction instr = instructions.get( i );
            if( instr.getType() == Type.DupThis && ((DupThis)instr).getValue() == callInst ) {
                nop( instructions, i, i + 1 );
                break;
            }
        }
    }

    /**
     * Create the WAT code for an access method of a VarHandle. The parameters of the function are: the unused VarHandle,
     * the object (field access), the array and the index (array access) or nothing (static field access), and then the
     * values of the access method.
     * WebAssembly is single threaded, that the memory order of the access modes (plain, opaque, acquire/release,
     * volatile) is not relevant.
     * <p>
     * The signature of the call is polymorphic. It has the static types of the caller, which can be different to the types
     * of the object and the field. Like in Java the values are converted.
     *
     * @param state
     *            the target of the VarHandle
     * @param name
     *            the access method of the VarHandle
     * @return the WAT code
     */
    @Nonnull
    private String getVarHandleCode( @Nonnull UnsafeState state, @Nonnull FunctionName name ) {
        // the Java signatures of the parameters, the first is the target. The AnyType has not the difference between int and char.
        List<String> params = new ArrayList<>();
        ValueTypeParser parser = new ValueTypeParser( name.signature, types );
        for( int idx = parser.getIndex(); parser.next() != null; idx = parser.getIndex() ) {
            params.add( name.signature.substring( idx, parser.getIndex() ) );
        }
        String returnType = name.signature.substring( parser.getIndex() );

        boolean isArray = state.fieldName == null;
        int value = isArray ? 2 : state.isStatic ? 0 : 1; // the index of the first value parameter
        String fieldSignature = isArray ? state.typeName.substring( 1 ) : state.fieldType;
        AnyType fieldType = new ValueTypeParser( fieldSignature, types ).next();
        String target;
        String load;
        String store;
        if( state.isStatic ) {
            target = "";
            load = "global.get $" + state.typeName + '.' + state.fieldName;
            store = " global.set $" + state.typeName + '.' + state.fieldName;
        } else {
            String targetSignature = isArray ? state.typeName : 'L' + state.typeName + ';';
            target = "local.get 1" + convert( params.get( 0 ), targetSignature, name ) + (isArray ? " local.get 2" + convert( params.get( 1 ), "I", name ) : "");
            load = target + (isArray ? " array.get " + state.typeName : " struct.get " + state.typeName + ' ' + state.fieldName);
            store = isArray ? " array.set " + state.typeName : " struct.set " + state.typeName + ' ' + state.fieldName;
        }
        // the values after the target, converted to the type of the field
        String value1 = params.size() > value ? " local.get " + (value + 1) + convert( params.get( value ), fieldSignature, name ) : "";
        String value2 = params.size() > value + 1 ? " local.get " + (value + 2) + convert( params.get( value + 1 ), fieldSignature, name ) : "";

        String methodName = name.methodName;
        if( methodName.endsWith( "Acquire" ) || methodName.endsWith( "Release" ) ) {
            methodName = methodName.substring( 0, methodName.length() - 7 );
        }

        // the result is the value of the field, only the compareAndSet methods return a boolean
        boolean isBooleanResult = methodName.startsWith( "compareAndSet" ) || methodName.startsWith( "weakCompareAndSet" );
        String returnValue = isBooleanResult ? " return" : convert( fieldSignature, returnType, name ) + " return";

        switch( methodName ) {
            case "get":
            case "getVolatile":
            case "getOpaque":
                return load + returnValue;

            case "set":
            case "setVolatile":
            case "setOpaque":
                return target + value1 + store;

            case "compareAndSet":
            case "weakCompareAndSet":
            case "weakCompareAndSetPlain":
                return compare( load, value1, fieldType ) //
                                + " if" //
                                + "   " + target + value2 + store //
                                + "   i32.const 1" //
                                + "   return" //
                                + " end" //
                                + " i32.const 0" //
                                + " return";

            case "compareAndExchange":
                // if equals then the expected value is also the old value
                return compare( load, value1, fieldType ) //
                                + " if" //
                                + "   " + target + value2 + store //
                                + value1 //
                                + returnValue //
                                + " end " //
                                + load //
                                + returnValue;

            case "getAndSet":
                return load //
                                + ' ' + target + value1 + store //
                                + returnValue;

            case "getAndAdd":
                return getAndOperation( "add", load, target, store, value1, fieldType ) + returnValue;
            case "getAndBitwiseOr":
                return getAndOperation( "or", load, target, store, value1, fieldType ) + returnValue;
            case "getAndBitwiseAnd":
                return getAndOperation( "and", load, target, store, value1, fieldType ) + returnValue;
            case "getAndBitwiseXor":
                return getAndOperation( "xor", load, target, store, value1, fieldType ) + returnValue;
        }
        throw new WasmException( "Unsupported VarHandle method: " + name.signatureName, -1 );
    }

    /**
     * Create the WAT code to convert the value on the stack from one type to another type. This is the conversion of
     * MethodHandle.asType() which is used if the types at the call of a VarHandle are different to its own types. There
     * is one difference, an object with an unknown type (for example Object) must have exactly the box type of the
     * primitive type. Java allows here also a smaller type like Integer for a long.
     *
     * @param from
     *            the Java signature of the type of the value on the stack
     * @param to
     *            the Java signature of the needed type, can be void
     * @param name
     *            the access method of the VarHandle, for the error message
     * @return the code, empty if no conversion is needed
     */
    @Nonnull
    private String convert( @Nonnull String from, @Nonnull String to, @Nonnull FunctionName name ) {
        if( "V".equals( to ) || from.equals( to ) ) {
            return "";
        }
        boolean isFromPrimitive = from.length() == 1;
        boolean isToPrimitive = to.length() == 1;
        AnyType fromType = new ValueTypeParser( from, types ).next();
        AnyType toType = new ValueTypeParser( to, types ).next();

        if( isFromPrimitive && isToPrimitive ) {
            if( fromType == toType ) {
                return "";
            }
            // Java allows only widening conversions
            switch( (ValueType)toType ) {
                case i64:
                    if( fromType == ValueType.i32 ) {
                        return " i64.extend_i32_s";
                    }
                    break;
                case f32:
                    if( fromType != ValueType.f64 ) {
                        return fromType == ValueType.i64 ? " f32.convert_i64_s" : " f32.convert_i32_s";
                    }
                    break;
                case f64:
                    return fromType == ValueType.f32 ? " f64.promote_f32" : fromType == ValueType.i64 ? " f64.convert_i64_s" : " f64.convert_i32_s";
                default:
            }
        } else if( isFromPrimitive ) {
            // boxing
            String box = getBoxType( from );
            if( convert( box, to, name ).isEmpty() ) {
                return " call $" + box.substring( 1, box.length() - 1 ) + ".valueOf(" + from + ')' + box;
            }
        } else if( isToPrimitive ) {
            // unboxing
            for( char primitive : "ZBCSIJFD".toCharArray() ) {
                String box = getBoxType( String.valueOf( primitive ) );
                if( from.equals( box ) ) {
                    return " struct.get " + box.substring( 1, box.length() - 1 ) + " value" + convert( String.valueOf( primitive ), to, name );
                }
            }
            // the type is only known at runtime
            String box = getBoxType( to );
            return convert( from, box, name ) + convert( box, to, name );
        } else {
            if( !(toType instanceof StructType) || toType == types.valueOf( "java/lang/Object" ) || fromType.isSubTypeOf( toType ) ) {
                return "";
            }
            return " ref.cast " + ((StructType)toType).getName();
        }
        throw new WasmException( "Unsupported conversion from " + from + " to " + to + ": " + name.signatureName, -1 );
    }

    /**
     * Get the box type of a primitive type.
     *
     * @param primitive
     *            the Java signature of the primitive type, for example "I"
     * @return the Java signature of the class, for example "Ljava/lang/Integer;"
     */
    @Nonnull
    private static String getBoxType( @Nonnull String primitive ) {
        switch( primitive ) {
            case "Z":
                return "Ljava/lang/Boolean;";
            case "B":
                return "Ljava/lang/Byte;";
            case "C":
                return "Ljava/lang/Character;";
            case "S":
                return "Ljava/lang/Short;";
            case "I":
                return "Ljava/lang/Integer;";
            case "J":
                return "Ljava/lang/Long;";
            case "F":
                return "Ljava/lang/Float;";
            case "D":
                return "Ljava/lang/Double;";
            default:
                throw new IllegalArgumentException( primitive );
        }
    }

    /**
     * Create the WAT code for getAndAdd and getAndBitwiseXXX. The old value is on the stack after it. It save the result
     * of the operation of the old and the parameter value.
     *
     * @param operation
     *            the numeric operation like "add" or "or"
     * @param load
     *            the code to load the value
     * @param target
     *            the code to push the target (object or array and index) on the stack
     * @param store
     *            the code to save the value
     * @param value
     *            the code to push the parameter value on the stack
     * @param type
     *            the type of the field
     * @return the WAT code
     */
    @Nonnull
    private static String getAndOperation( String operation, String load, String target, String store, String value, AnyType type ) {
        return load // the old value is the return value
                        + ' ' + target //
                        + ' ' + load //
                        + value //
                        + ' ' + type + '.' + operation //
                        + store;
    }

    /**
     * Create the WAT code that compares the current value with the value of a parameter. Like VarHandle floating point
     * values are compared with its bit representation.
     *
     * @param load
     *            the code to load the current value
     * @param value
     *            the code to push the expected value on the stack
     * @param type
     *            the type of the field
     * @return the code that push the boolean result on the stack
     */
    @Nonnull
    private static String compare( String load, String value, AnyType type ) {
        if( type.isRefType() ) {
            return load + value + " ref.eq";
        }
        if( type == ValueType.f32 ) {
            return load + " i32.reinterpret_f32" + value + " i32.reinterpret_f32 i32.eq";
        }
        if( type == ValueType.f64 ) {
            return load + " i64.reinterpret_f64" + value + " i64.reinterpret_f64 i64.eq";
        }
        return load + value + ' ' + type + ".eq";
    }

    /**
     * Hold the state from declaring of Unsafe address
     */
    static class UnsafeState {
        String fieldName;

        String typeName;

        /** the Java signature of the field type, null for an array */
        String fieldType;

        /** true, if the field is static. */
        boolean isStatic;

        /**
         * Get the type of the object parameter of the access functions.
         *
         * @return the class name
         */
        String getTargetType() {
            // the object of a static field is the unused value of Unsafe.staticFieldBase()
            return isStatic ? "java/lang/Object" : typeName;
        }
    }
}
