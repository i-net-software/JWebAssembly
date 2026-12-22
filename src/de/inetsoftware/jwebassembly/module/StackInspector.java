/*
   Copyright 2020 - 2026 Volker Berlin (i-net software)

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

import java.util.ArrayDeque;
import java.util.List;
import java.util.NoSuchElementException;

import javax.annotation.Nonnull;

import de.inetsoftware.jwebassembly.WasmException;
import de.inetsoftware.jwebassembly.module.WasmInstruction.Type;
import de.inetsoftware.jwebassembly.wasm.AnyType;

/**
 * Inspect the current parsed instructions to find details over specific stack information.
 *
 * @author Volker Berlin
 */
class StackInspector {

    /**
     * Inspect the instructions to find details over a specific stack position.
     * 
     * @param instructions
     *            the parsed instructions
     * @param count
     *            the count of values on the stack back. 1 means the last value. 2 means the penultimate value.
     * @param javaCodePos
     *            the current code position, important to follow jumps in the code
     * @return details of the stack position
     */
    @Nonnull
    static StackValue findInstructionThatPushValue( List<WasmInstruction> instructions, int count, int javaCodePos ) {
        // because there can be jumps (GOTO) we can analyze the stack only forward. If we iterate backward we will not see that we are in a jump.
        ArrayDeque<StackValue> stack = new ArrayDeque<>();
        int size = instructions.size();
        for( int i = 0; i < size; i++ ) {
            WasmInstruction instr = instructions.get( i );
            int popCount = instr.getPopCount();
            for( int p = 0; p < popCount; p++ ) {
                stack.pop();
            }
            AnyType pushValue = instr.getPushValueType();
            if( pushValue != null ) {
                StackValue el = new StackValue();
                el.idx = i;
                el.instr = instr;
                el.nextIdx = i + 1;
                el.nextCodePos = instr.getCodePosition();
                stack.push( el );
            }
            if( instr.getType() == Type.Jump ) {
                if( popCount == 0 ) { // GOTO, for example on the end of the THEN branch
                    JumpInstruction jump = (JumpInstruction)instr;
                    int jumpPos = jump.getJumpPosition();
                    if( jumpPos > javaCodePos ) {
                        // we need a stack position inside a branch, we can remove all outside
                        stack.clear();
                    } else if( jumpPos > instr.getCodePosition() ) {
                        while( ++i < size && jumpPos > instructions.get( i ).getCodePosition() ) {
                            //nothing
                        }
                        StackValue el = stack.peek();
                        if( el != null ) {
                            // a conditional operator, the value of the other branches is on the stack at the jump target
                            el.nextIdx = i;
                            el.nextCodePos = jumpPos;
                            el.merged = true;
                        }
                        i--; // we are on the right position but the loop increment
                    }
                } else {
                    // TODO poCount == 1 means an ternary operator (Question mark operator). We should return the operator with the lowest level but not null (ValueType.eqref).
                }
            }
        }

        try {
            StackValue stackValue;
            do {
                stackValue = stack.pop();
            } while( --count > 0 );
            return stackValue;
        } catch( NoSuchElementException ex ) {
            throw new WasmException( "Push instruction not found", -1 ); // should never occur
        }
    }

    /**
     * Hold the state of the stack.
     */
    static class StackValue {
        /** the instruction index that push the stack value */
        int             idx;

        /** the instruction that push the stack value */
        WasmInstruction instr;

        /** the first instruction index at which the value is on the stack, for a merged value after all branches */
        int             nextIdx;

        /** the code position for an instruction that is inserted at nextIdx */
        int             nextCodePos;

        /**
         * If the value can come from different branches like condition ? a : b. The instruction is only from the first
         * branch.
         */
        boolean         merged;
    }

    /**
     * Find the END instruction of the block.
     * 
     * @param instructions
     *            the list of instructions
     * @param idx
     *            the index of the block start
     * @return the END index
     */
    static int findEndInstruction( List<WasmInstruction> instructions, int idx ) {
        return findEndInstruction( instructions, idx, 0 );
    }

    /**
     * Find the END instruction of the block.
     * 
     * @param instructions
     *            the list of instructions
     * @param idx
     *            the index of the instruction
     * @param count
     *            the count of END instructions, if this 0 then the idx must point on a block start
     * @return the END index
     */
    static int findEndInstruction( List<WasmInstruction> instructions, int idx, int count ) {
        for( ; idx < instructions.size(); idx++ ) {
            WasmInstruction instr = instructions.get( idx );
            if( instr.getType() == Type.Block ) {
                switch( ((WasmBlockInstruction)instr).getOperation() ) {
                    case IF:
                    case BLOCK:
                    case LOOP:
                    case TRY_TABLE:
                        count++;
                        break;
                    case END:
                        count--;
                        break;
                    default:
                }
            }
            if( count == 0 ) {
                break;
            }
        }
        return idx;
    }
}
