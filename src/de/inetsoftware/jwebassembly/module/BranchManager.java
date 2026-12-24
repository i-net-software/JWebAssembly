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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import de.inetsoftware.classparser.Code;
import de.inetsoftware.classparser.CodeInputStream;
import de.inetsoftware.classparser.ConstantClass;
import de.inetsoftware.classparser.TryCatchFinally;
import de.inetsoftware.jwebassembly.WasmException;
import de.inetsoftware.jwebassembly.module.TypeManager.BlockType;
import de.inetsoftware.jwebassembly.module.TypeManager.StructType;
import de.inetsoftware.jwebassembly.module.WasmInstruction.Type;
import de.inetsoftware.jwebassembly.wasm.AnyType;
import de.inetsoftware.jwebassembly.wasm.ArrayType;
import de.inetsoftware.jwebassembly.wasm.NumericOperator;
import de.inetsoftware.jwebassembly.wasm.ValueType;
import de.inetsoftware.jwebassembly.wasm.VariableOperator;
import de.inetsoftware.jwebassembly.wasm.WasmBlockOperator;

/**
 * This class calculates the offsets from Java bytecode jump instructions (e.g., GOTO, try/catch) to WebAssembly block
 * operations (such as block/end, loop/end, if/else/end, and try-table). Unlike Java bytecode, WebAssembly does not
 * support arbitrary GOTO operations. Since the compiled Java bytecode relies heavily on GOTOs, this class reconstructs
 * the original high-level block structure of the source code.
 * <p>
 * 
 * For every method the follow process is run:
 * <ul>
 * <li>First call {@link #reset(Code)}. This clear also the {@link #instructions} list.
 * <li>Then for Java Byte Code is parsed. Every instruction which can be converted 1:1 will be added to the
 * {@link #instructions} list in {@link JavaMethodWasmCodeBuilder} which have a reference. This operations know original
 * Java Byte Code positions. its The structure operations will be added with one of the addXYZ methods. This add
 * {@link ParsedBlock} objects to the {@link #breakOperations}.
 * <li>The the method {@link #calculate()} is called. In this method:
 * <ul>
 * <li>The try catch structure from {@link #exceptionTable} is added also to the {@link #breakOperations}.
 * <li>Then the loops are detected. Multiple IF and GOTO {@link ParsedBlock} are reduced to one {@link ParsedBlock} with
 * a LOOP operation.
 * <li>Now it generate a tree {@link BranchNode} as intermediate layer. This BranchNode represented WebAssembly block
 * operations.
 * </ul>
 * <li>Finally in the method {@link #handle(CodeInputStream)} it iterate over the tree an patch/inject the
 * {@link #instructions}.
 * </ul>
 * 
 * @author Volker Berlin
 *
 */
class BranchManager {

    private final ArrayList<ParsedBlock>        allParsedOperations = new ArrayList<>();

    /** Root of tree which represented the WebAssembly block structure. The body of one WebAssembly function. */
    private final BranchNode                    root                = new BranchNode( 0, Integer.MAX_VALUE, null, null );

    private final HashMap<Integer, ParsedBlock> loops               = new HashMap<>();

    private final WasmOptions                   options;

    /** list with converted WebAssembly code instructions */
    private final List<WasmInstruction>         instructions;

    private final LocaleVariableManager         localVariables;

    private TryCatchFinally[]                   exceptionTable;

    private final ArrayList<BreakBlock>         breakOperations = new ArrayList<>();

    /**
     * BR and BR_IF instructions that {@link #convertToLoop} has added directly to the instructions. Their deep is relative to
     * the BLOCK and LOOP node of the loop. As long as the loop is not in the tree, there is a value with its loop.
     */
    private final IdentityHashMap<WasmInstruction, ParsedBlock> pendingLoopBreaks = new IdentityHashMap<>();

    private BlockType                           conditionType;

    private BlockType                           tryTableType;

    /**
     * Create a branch manager.
     * 
     * @param options
     *            compiler option/properties
     * @param instructions
     *            the target for instructions
     * @param localVariables
     *            the local variables
     */
    BranchManager( WasmOptions options, List<WasmInstruction> instructions, LocaleVariableManager localVariables ) {
        this.options = options;
        this.instructions = instructions;
        this.localVariables = localVariables;
    }

    /**
     * Remove all branch information for reusing the manager.
     * 
     * @param code
     *            the Java method code
     */
    void reset( @Nonnull Code code ) {
        allParsedOperations.clear();
        root.clear();
        loops.clear();
        breakOperations.clear();
        pendingLoopBreaks.clear();
        root.endPos = code.getCodeSize();
        exceptionTable = code.getExceptionTable();
    }

    /**
     * Add a new GOTO operator to handle from this manager.
     * 
     * @param startPosition
     *            the byte position of the start position
     * @param offset
     *            the relative jump position
     * @param nextPosition
     *            the position of the next instruction
     * @param lineNumber
     *            the current line number
     */
    void addGotoOperator( int startPosition, int offset, int nextPosition, int lineNumber ) {
        allParsedOperations.add( new ParsedBlock( JavaBlockOperator.GOTO, startPosition, offset, nextPosition, lineNumber ) );
    }

    /**
     * Add a new RETURN to help analyze structures.
     * 
     * @param startPosition
     *            the byte position of the start position
     * @param nextPosition
     *            the position of the next instruction
     * @param lineNumber
     *            the current line number
     */
    void addReturnOperator( int startPosition, int nextPosition, int lineNumber ) {
        allParsedOperations.add( new ParsedBlock( JavaBlockOperator.RETURN, startPosition, Integer.MAX_VALUE - startPosition, nextPosition, lineNumber ) );
    }

    /**
     * Add a new IF operator.
     * 
     * @param startPosition
     *            the byte position of the start position
     * @param offset
     *            the relative jump position
     * @param lineNumber
     *            the current line number
     * @param instr
     *            the compare instruction
     */
    void addIfOperator( int startPosition, int offset, int lineNumber, WasmNumericInstruction instr ) {
        JumpInstruction jump = new JumpInstruction( startPosition + offset, 1, null, startPosition, lineNumber );
        instructions.add( jump );
        allParsedOperations.add( new IfParsedBlock( startPosition, offset, lineNumber, instr ) );
    }

    /**
     * Add a new switch block.
     * 
     * @param startPosition
     *            the byte position of the start position
     * @param lineNumber
     *            the current line number
     * @param keys
     *            the values of the cases or null if a tableswitch
     * @param positions
     *            the code positions
     * @param defaultPosition
     *            the code position of the default block
     * @param branches
     *            the instructions of a lookupswitch that jump to the positions, the last jump to the default block. null if a
     *            tableswitch
     */
    void addSwitchOperator( int startPosition, int lineNumber, @Nullable int[] keys, @Nonnull int[] positions, int defaultPosition, @Nullable WasmBlockInstruction[] branches ) {
        allParsedOperations.add( new SwitchParsedBlock( startPosition, lineNumber, keys, positions, defaultPosition, branches ) );
    }

    /**
     * Calculate all block operators from the parsed information.
     */
    void calculate() {
        List<ParsedBlock> parsedOperations = allParsedOperations;
        addTryCatchBlocks( parsedOperations );
        addLoops( parsedOperations );
        normalizeEmptyThenBlocks( parsedOperations );
        calculate( root, parsedOperations );
        for( BreakBlock breakBlock : breakOperations ) {
            calculateBreak( breakBlock );
        }
    }

    /**
     * Add TryCatchParsedBlock to the parsed operations based on the exception table from Java.
     * 
     * @param parsedOperations
     *            the parsed operations
     */
    private void addTryCatchBlocks( List<ParsedBlock> parsedOperations ) {
        int countOps = parsedOperations.size();

        for( TryCatchFinally tryCatch : exceptionTable ) {
            TryCatchParsedBlock node = new TryCatchParsedBlock( tryCatch );
            parsedOperations.add( node );

            int handlerPos = tryCatch.getHandler();
            int gotoPos = handlerPos - 3; //tryCatch.getEnd() points some time before and some time after the goto 
            int endPos = root.endPos;


            // find all try blocks and the end position of the last catch/finally handler 
            int idx;
            for( idx = 0; idx < countOps; idx++ ) {
                ParsedBlock parsedBlock = parsedOperations.get( idx );

                if( parsedBlock.startPosition == gotoPos && parsedBlock.op == JavaBlockOperator.GOTO && parsedBlock.startPosition < parsedBlock.endPosition
                                && parsedBlock.endPosition < endPos ) {
                    endPos = parsedBlock.endPosition;
                    break;
                }

                if( parsedBlock.startPosition > gotoPos ) {
                    break;
                }

                if( handlerPos < parsedBlock.endPosition && endPos > parsedBlock.endPosition ) {
                    endPos = parsedBlock.endPosition;
                }
            }
            node.catchEndPosition = endPos; // we can not the endPosition here because this can change sorting of the blocks
        }

        if( countOps != parsedOperations.size() ) {
            parsedOperations.sort( null );
        }
    }

    /**
     * In the compiled Java byte code there is no marker for the start of loop. But we need this marker. That we add a
     * virtual loop operator on the target position of GOTO operators with a negative offset.
     * @param parsedOperations
     *            the parsed operations
     */
    private void addLoops( List<ParsedBlock> parsedOperations ) {
        MAIN:
        for( int b = 0; b < parsedOperations.size(); b++ ) {
            ParsedBlock parsedBlock = parsedOperations.get( b );
            if( parsedBlock.startPosition > parsedBlock.endPosition ) {
                switch ( parsedBlock.op ) {
                    case GOTO: // do while(true) loop; Continue
                    case IF:   // do while(condition) loop
                        int start = parsedBlock.endPosition;
                        ParsedBlock loop = loops.get( start );
                        if( loop == null ) {
                            loop = new ParsedBlock( JavaBlockOperator.LOOP, start, 0, start, parsedBlock.lineNumber );
                            loops.put( start, loop );
                            // if a condition before the loop points to a position within the loop, then it must be a conditional return and a jump to the loop condition.
                            for( int n = b - 1; n >= 0; n-- ) {
                                ParsedBlock prevBlock = parsedOperations.get( n );
                                switch( prevBlock.op ) {
                                    case IF:
                                        if( prevBlock.startPosition < start && prevBlock.endPosition > start && prevBlock.endPosition < parsedBlock.startPosition ) {
                                            prevBlock.endPosition = start;
                                        }
                                        break;
                                    case LOOP:
                                        if( start == prevBlock.nextPosition ) {
                                            loop.startPosition = prevBlock.startPosition;
                                            parsedBlock.endPosition = prevBlock.startPosition;
                                        }
                                        break;
                                    default:
                                }
                            }
                        }
                        if( loop.endPosition < parsedBlock.nextPosition ) {
                            int nextPosition = parsedBlock.startPosition; // Jump position for Continue
                            int endPosition = parsedBlock.nextPosition;

                            // if a condition behind the loop points to a position inside the loop, the loop must be extended to avoid overlapping blocks.
                            for( int n = b + 1; n < parsedOperations.size(); n++ ) {
                                ParsedBlock block = parsedOperations.get( n );
                                if( block.startPosition > endPosition && endPosition > block.endPosition && block.endPosition > start ) {
                                    nextPosition = block.startPosition;
                                    endPosition = block.nextPosition;
                                }
                            }

                            // if there is a structure like a SWITCH that overlap the loop then we must be extended the loop to avoid this.
                            for( int n = b - 1; n >= 0; n-- ) {
                                ParsedBlock prevBlock = parsedOperations.get( n );
                                switch( prevBlock.op ) {
                                    case SWITCH:
                                        if( start <= prevBlock.startPosition && prevBlock.endPosition > endPosition ) {
                                            nextPosition = prevBlock.endPosition;
                                            endPosition = nextPosition;
                                        }
                                        break;
                                    case TRY:
                                        // Only for a try block inside the loop. If the jump back to the start of the loop is inside the try
                                        // block then the loop is inside the try block, for example a do/while loop as first statement in the try block.
                                        if( start <= prevBlock.startPosition && prevBlock.endPosition <= parsedBlock.startPosition && ((TryCatchParsedBlock)prevBlock).catchEndPosition > endPosition ) {
                                            nextPosition = ((TryCatchParsedBlock)prevBlock).catchEndPosition;
                                            endPosition = nextPosition;
                                        }
                                        break;
                                    default:
                                }
                            }

                            loop.nextPosition = nextPosition; // Jump position for Continue
                            loop.endPosition = endPosition;
                        }
                        break;
                    default:
                        throw new WasmException( "Unimplemented loop code operation: " + parsedBlock.op, parsedBlock.lineNumber );
                }
            } else {
                switch ( parsedBlock.op ) {
                    case GOTO:
                        // forward GOTO can be a while(condition) loop.
                        // while(condition) {
                        //    ....
                        // }
                        // will be compiled from Eclipse compiler 4.7 to:
                        // GOTO CONDITION:
                        // START:
                        // ....
                        // CONDITION:
                        // if<cond> START:
                        // we can not match this in WASM because a missing GOTO that we need to move the condition to the start of the loop
                        int nextPos = parsedBlock.nextPosition;

                        for( int n = b - 1; n >= 0; n-- ) {
                            ParsedBlock block = parsedOperations.get( n );
                            if( block.op == JavaBlockOperator.IF && block.endPosition == nextPos ) {
                                // a normal GOTO before the ELSE
                                continue MAIN;
                            }
                        }

                        for( int n = b + 1; n < parsedOperations.size(); n++ ) {
                            ParsedBlock nextBlock = parsedOperations.get( n );
                            if( nextBlock.op == JavaBlockOperator.IF && nextBlock.endPosition == nextPos ) { // Eclipse loop with normal goto
                                parsedOperations.remove( n );
                                ((IfParsedBlock)nextBlock).negateCompare();

                                int conditionStart = parsedBlock.endPosition;
                                int conditionEnd = nextBlock.nextPosition;
                                if( conditionStart == conditionEnd ) {
                                    // WHILE loop in ELSE block. 
                                    // The GOTO from the ELSE and the jump to the end of the WHILE loop is merged to one GOTO.
                                    for( n = b - 1; n >= 0; n-- ) {
                                        ParsedBlock prevBlock = parsedOperations.get( n );
                                        if( prevBlock.endPosition > nextPos && prevBlock.endPosition < conditionStart ) {
                                            conditionStart = prevBlock.endPosition;
                                            prevBlock.endPosition = parsedBlock.nextPosition;
                                            // Create the second GOTO
                                            parsedOperations.add( b, new ParsedBlock( JavaBlockOperator.GOTO, parsedBlock.startPosition, parsedBlock.endPosition - parsedBlock.startPosition, parsedBlock.nextPosition, parsedBlock.lineNumber ) );
                                            // we have only 3 code positions but need 6 for two GOTO
                                            parsedBlock.startPosition = parsedBlock.nextPosition;
                                            break;
                                        }
                                    }
                                    if( conditionStart == conditionEnd ) {
                                        throw new WasmException( "Loop condition start not found. Jump from " + parsedBlock.startPosition + " to " + parsedBlock.endPosition, parsedBlock.lineNumber );
                                    }
                                }
                                convertToLoop( parsedBlock, conditionStart, conditionEnd, parsedOperations.subList( b, parsedOperations.size() ) );

                                // if conditions that point at the end of the loop for optimization must now point at start.
                                for( n = b - 1; n >= 0; n-- ) {
                                    ParsedBlock prevBlock = parsedOperations.get( n );
                                    if( prevBlock.op == JavaBlockOperator.IF && prevBlock.endPosition == conditionStart ) {
                                        prevBlock.endPosition = parsedBlock.startPosition;
                                    }
                                }
                                break;
                            }
                            if( nextBlock.op == JavaBlockOperator.GOTO && nextBlock.endPosition == nextPos ) { // Eclipse loop with wide goto_w
                                ParsedBlock prevBlock = parsedOperations.get( n - 1 );
                                if( prevBlock.op == JavaBlockOperator.IF && prevBlock.endPosition == nextBlock.nextPosition ) {
                                    int conditionStart = parsedBlock.endPosition;
                                    int conditionEnd = prevBlock.nextPosition;
                                    if( conditionStart >= conditionEnd ) {
                                        // WHILE loop in ELSE block.
                                        // occur with java.math.BigInteger.add(int[],int[]) in Java 8
                                        break;
                                    }
                                    convertToLoop( parsedBlock, conditionStart, conditionEnd, parsedOperations.subList( b, parsedOperations.size() ) );
                                    parsedOperations.remove( n );
                                    parsedOperations.remove( n - 1 );
                                    break;
                                }
                            }
                        }
                        break;
                    default:
                }
            }
        }

        if( loops.size() > 0 ) {
            parsedOperations.addAll( loops.values() );
            parsedOperations.sort( null );
        }
    }

    /**
     * Convert the GOTO block with condition at the end into a loop block and move the condition from the end to the
     * start like wasm it required.
     * 
     * @param gotoBlock
     *            the goto block
     * @param conditionStart
     *            the code position where condition code start
     * @param conditionEnd
     *            the end position
     * @param parsedOperations
     *            the parsed operations that span the loop
     */
    private void convertToLoop( ParsedBlock gotoBlock, int conditionStart, int conditionEnd, List<ParsedBlock> parsedOperations ) {
        // add breaks to the instructions list if there are more as one condition before we move it
        for( int b = 0; b < parsedOperations.size(); b++ ) {
            ParsedBlock block = parsedOperations.get( b );
            int nextPosition = block.nextPosition;
            if( block.op == JavaBlockOperator.IF && nextPosition >= conditionStart && block.endPosition == conditionEnd ) {
                int size = instructions.size();
                for( int i = 0; i < size; i++ ) {
                    WasmInstruction instr = instructions.get( i );
                    int codePos = instr.getCodePosition();
                    if( codePos >= conditionEnd ) {
                        break;
                    }
                    if( codePos >= nextPosition ) {
                        addLoopBreak( i, new WasmBlockInstruction( WasmBlockOperator.BR_IF, 1, nextPosition, gotoBlock.lineNumber  ), gotoBlock );
                        break;
                    }
                }
                parsedOperations.remove( b-- );
            }
        }

        // move the loop conditions to the start of the loop
        int conditionNew = gotoBlock.startPosition;
        int nextPos = gotoBlock.nextPosition;
        int conditionIdx = -1;

        int i;
        for( i = 0; i < instructions.size(); i++ ) {
            WasmInstruction instr = instructions.get( i );
            int codePos = instr.getCodePosition();
            if( codePos == nextPos && conditionIdx < 0 ) {
                conditionIdx = i;
            }
            if( codePos >= conditionEnd ) {
                break;
            }
            if( codePos >= conditionStart ) {
                instr.setCodePosition( conditionNew );
                instructions.remove( i );
                instructions.add( conditionIdx++, instr );
            }
        }

        gotoBlock.op = JavaBlockOperator.LOOP;
        gotoBlock.nextPosition = conditionStart; // Jump position for Continue
        gotoBlock.endPosition = conditionEnd;
        addLoopBreak( i, new WasmBlockInstruction( WasmBlockOperator.BR, 0, conditionStart, gotoBlock.lineNumber ), gotoBlock );
        addLoopBreak( conditionIdx++, new WasmBlockInstruction( WasmBlockOperator.BR_IF, 1, conditionNew, gotoBlock.lineNumber  ), gotoBlock );
    }

    /**
     * Add a BR or BR_IF instruction of a loop to the instructions before the loop is in the tree.
     *
     * @param idx
     *            the index in the instructions list
     * @param instr
     *            the break instruction with a deep relative to the BLOCK and LOOP of the loop
     * @param loop
     *            the loop
     */
    private void addLoopBreak( int idx, WasmBlockInstruction instr, ParsedBlock loop ) {
        instructions.add( idx, instr );
        pendingLoopBreaks.put( instr, loop );
    }

    /**
     * Normalize all empty THEN blocks like:
     * 
     * <pre>
     * if (condition) {
     * } else {
     *      ....
     * }
     * </pre>
     * 
     * are changed to: if (!condition) { .... }
     * </pre>
     * The THEN block contains only a single GOTO operation. This operation is removed and the IF condition is negate.
     * The removing of the GOTO operation make it easier to convert it to a valid WebAssembly structure without GOTO.
     * 
     * @param parsedOperations
     *            the parsed operations
     */
    private static void normalizeEmptyThenBlocks( List<ParsedBlock> parsedOperations ) {
        // occur also with cascaded conditional operator like: int result = (a < 0 ? false : a == c ) && (b < 0 ? false : b == c ) ? 17 : 18;
        for( int i = 0; i < parsedOperations.size() - 1; i++ ) {
            ParsedBlock ifBlock = parsedOperations.get( i );
            if( ifBlock.op == JavaBlockOperator.IF ) {
                ParsedBlock nextBlock = parsedOperations.get( i + 1 );
                if( nextBlock.op == JavaBlockOperator.GOTO && nextBlock.startPosition == ifBlock.nextPosition
                                && ifBlock.endPosition == nextBlock.nextPosition ) {
                    ((IfParsedBlock)ifBlock).negateCompare();
                    ifBlock.endPosition = nextBlock.endPosition;
                    parsedOperations.remove( i + 1 );
                }
            }
        }
    }

    /**
     * Calculate the branch tree for the given branch and parsed sub operations.
     * 
     * @param parent the parent branch/block in the hierarchy.
     * @param parsedOperations the not consumed parsed operations of the parent block. 
     */
    private void calculate( BranchNode parent, List<ParsedBlock> parsedOperations ) {
        while( !parsedOperations.isEmpty() ) {
            ParsedBlock parsedBlock = parsedOperations.remove( 0 );
            switch( parsedBlock.op ) {
                case IF:
                    calculateIf( parent, (IfParsedBlock)parsedBlock, parsedOperations );
                    break;
                case SWITCH:
                    calculateSwitch( parent, (SwitchParsedBlock)parsedBlock, parsedOperations );
                    break;
                case GOTO:
                    calculateGoto( parent, parsedBlock, parsedOperations );
                    break;
                case LOOP:
                    calculateLoop( parent, parsedBlock, parsedOperations );
                    break;
                case TRY:
                    calculateTry( parent, (TryCatchParsedBlock)parsedBlock, parsedOperations );
                    break;
                case RETURN:
                    // noting, only use as alternative GOTO
                    break;
                default:
                    throw new WasmException( "Unimplemented block code operation: " + parsedBlock.op, parsedBlock.lineNumber );
            }
        }
    }

    /**
     * Calculate the operations which are inside the given branch node.
     * @param branch
     *            the parent branch/block in the hierarchy.
     * @param parsedOperations
     *            the not consumed parsed operations of the parent block.
     */
    private void calculateSubOperations( BranchNode branch, List<ParsedBlock> parsedOperations ) {
        int endPos = branch.endPos;
        int idx = 0;
        int size = parsedOperations.size();
        for( ; idx < size; idx++ ) {
            ParsedBlock parsedBlock = parsedOperations.get( idx );
            if( parsedBlock.startPosition >= endPos ) {
                break;
            }
        }
        if( idx > 0 ) {
            calculate( branch, parsedOperations.subList( 0, idx ) );
        }
    }

    /**
     * Calculate the IF ELSE and END control structure. The resulting code in WebAssembly look like:
     * 
     * <pre>
     * block
     *   block
     *     ;; if part
     *     br_if 0
     *   end
     *   ;; else part
     * end
     * </pre>
     * 
     * @param parent
     *            the parent branch
     * @param startBlock
     *            the start block of the if control structure
     * @param parsedOperations
     *            the not consumed operations in the parent branch
     */
    private void calculateIf( BranchNode parent, IfParsedBlock startBlock, List<ParsedBlock> parsedOperations ) {
        IfPositions positions = searchElsePosition( startBlock, parsedOperations );

        BlockType conditionType = getConditionType();
        BranchNode branch;
        int endPos = positions.elsePos;
        int startPos = startBlock.nextPosition - 1;
        boolean createThenBlock = endPos <= parent.endPos;
        if( createThenBlock ) {
            // normal IF block

            if( startPos > endPos ) {
                // the condition in a do while(condition) loop
                int breakDeep = calculateContinueDeep( parent, endPos );
                instructions.add( findIdxOfCodePos( startPos + 1 ), new WasmBlockInstruction( WasmBlockOperator.BR_IF, breakDeep, startPos, startBlock.lineNumber ) );
                return;
            }

            boolean overlapp = parent.overlapped( startPos );
            if( !overlapp ) {
                ArrayList<BreakBlock> breakOperations = this.breakOperations;
                for( int i = breakOperations.size() - 1; i >= 0; i-- ) {
                    BreakBlock breakBlock = breakOperations.get( i );
                    int ep = breakBlock.endPosition;
                    if( startPos < ep && ep < endPos && breakBlock.breakPos < startPos ) {
                        overlapp = true;
                        break;
                    }
                }
            }
            if( overlapp ) {
                branch = addMiddleNode( parent, parent.startPos, endPos );
            } else {
                branch = new BranchNode( startPos, endPos, WasmBlockOperator.BLOCK, WasmBlockOperator.END, conditionType );
                parent.add( branch );
            }
        } else {
            branch = parent;
            // a jump outside of the parent, we will create the block later
        }
        breakOperations.add( new BreakBlock( WasmBlockOperator.BR_IF, branch, startPos, startBlock.endPosition ) );

        for( int i = 0; i < positions.ifCount; i++ ) {
            IfParsedBlock parsedBlock = (IfParsedBlock)parsedOperations.remove( 0 );
            int start = parsedBlock.nextPosition - 1;
            int end = parsedBlock.endPosition;
            if( start > end ) {
                // the condition in a do while(condition) loop
                int breakDeep = calculateContinueDeep( parent, end );
                instructions.add( findIdxOfCodePos( start + 1 ), new WasmBlockInstruction( WasmBlockOperator.BR_IF, breakDeep, start, parsedBlock.lineNumber ) );
            } else {
                breakOperations.add( new BreakBlock( WasmBlockOperator.BR_IF, branch, start, end ) );
            }
        }

        if( createThenBlock ) {
            // handle jumps outside the then but inside calling parent and create the needed blocks in the hierarchy. Typical this is the ELSE block.
            for( int i = 0; i < parsedOperations.size(); i++ ) {
                ParsedBlock block = parsedOperations.get( i );
                if( block.startPosition >= endPos ) {
                    break;
                }
                if( block.op == JavaBlockOperator.GOTO || block.op == JavaBlockOperator.IF ) {
                    int endPosition = block.endPosition;
                    if( endPosition > endPos && endPosition < parent.endPos ) {
                        BranchNode nodeParent = branch;
                        BranchNode node;
                        do {
                            node = nodeParent;
                            nodeParent = nodeParent.parent;
                        } while( nodeParent.endPos < endPosition );
                        if( nodeParent.endPos == endPosition ) {
                            // there is already a block end on this position
                            continue;
                        }
                        addMiddleNode( nodeParent, branch.startPos, endPosition );
                    }
                }
            }
            while( branch != parent ) {
                calculateSubOperations( branch, parsedOperations );
                branch = branch.parent;
            }
        }
    }

    /**
     * Search the start positions of the THEN and ELSE branch from an parsed Java IF control block. The IfParsedBlock
     * has only an offset and one jump position. We need to look for GOTO to detect an ELSE. And we need to look for IF
     * to detect multiple conditions in the IF expression.
     * 
     * @param startBlock
     *            the start block of the IF control structure
     * @param parsedOperations
     *            the not consumed (resolved) operations in the parent branch
     * @return the calculated positions
     */
    private IfPositions searchElsePosition( IfParsedBlock startBlock, List<ParsedBlock> parsedOperations ) {
        int parsedOpCount = parsedOperations.size();

        // find the end position of the else block
        int endElse = startBlock.endPosition;
        boolean newElsePositionFound = true;
        LOOP:
        for( int i = 0; i < parsedOpCount; i++ ) {
            ParsedBlock parsedBlock;
            if( newElsePositionFound ) {
                newElsePositionFound = false;
                for( int j = i; j < parsedOpCount; j++ ) {
                    parsedBlock = parsedOperations.get( j );
                    switch( parsedBlock.op ) {
                        case IF:
                            break;
                        case GOTO:
                            if( parsedBlock.nextPosition == endElse ) {
                                break LOOP;
                            }
                            break;
                        default:
                            if( parsedBlock.nextPosition < endElse ) {
                                break LOOP;
                            }
                    }
                }
            }
            parsedBlock = parsedOperations.get( i );
            switch( parsedBlock.op ) {
                case IF:
                case GOTO:
                    if( parsedBlock.startPosition < endElse && endElse < parsedBlock.endPosition ) {
                        endElse = parsedBlock.endPosition;
                        newElsePositionFound = true;
                    }
                    break;
                default:
            }
            if( parsedBlock.startPosition > endElse ) {
                parsedOpCount = i;
                break;
            }
        }

        // first search for the first GOTO, any IF that point after the GOTO can not be part of the primary IF condition.
        // This occur with a second IF inside of the THEN. This can jump directly to the end of the ELSE.
        for( int i = 0; i < parsedOpCount; i++ ) {
            ParsedBlock parsedBlock = parsedOperations.get( i );
            if( parsedBlock.op == JavaBlockOperator.GOTO ) {
                // find the last IF that point to this GOTO
                int gotoNext = parsedBlock.nextPosition;
                for( ; i > 0; i-- ) {
                    parsedBlock = parsedOperations.get( i-1 );
                    if( parsedBlock.endPosition == gotoNext ) {
                        break;
                    }
                }
                parsedOpCount = i;
                break;
            }
        }

        int ifCount = 0;
        int thenPos = startBlock.nextPosition;
        int elsePos = startBlock.endPosition;
        for( ; ifCount < parsedOpCount; ifCount++ ) {
            ParsedBlock parsedBlock = parsedOperations.get( ifCount );
            if( parsedBlock.op != JavaBlockOperator.IF || parsedBlock.endPosition > endElse ) {
                // seems a second IF inside the THEN part.
                break;
            }
            if( parsedBlock.endPosition < elsePos ) {
                // The IF jumps not to ELSE part. This can be an inner IF or it is a combination of (||) and (&&) operation
                boolean isContinue = false;
                for( int i = ifCount + 1; i < parsedOpCount; i++ ) {
                    ParsedBlock op = parsedOperations.get( i );
                    if( op.endPosition >= elsePos ) {
                        isContinue = op.op == JavaBlockOperator.IF;
                        break;
                    }
                }
                if( !isContinue ) {
                    // really seems a second IF within the THEN part.
                    break;
                }
            }
            if( parsedBlock.nextPosition > elsePos ) {
                // occur if there are 2 IF blocks without ELSE behind the other, this IF is the second that we can cancel the analyze at this point
                break;
            }
            thenPos = Math.max( thenPos, parsedBlock.nextPosition );
            elsePos = Math.max( elsePos, parsedBlock.endPosition );
        }
        IfPositions pos = new IfPositions();
        pos.ifCount = ifCount;
        pos.elsePos = elsePos;
        return pos;
    }

    /**
     * Insert a constant i32 operation before the given code position
     * 
     * @param constant
     *            the i32 value
     * @param pos
     *            the code position
     * @param lineNumber
     *            the line number for possible error messages
     */
    private void insertConstBeforePosition( int constant, int pos, int lineNumber ) {
        instructions.add( findIdxOfCodePos( pos ), new WasmConstNumberInstruction( constant, pos - 1, lineNumber ) );
    }

    /**
     * Find the index of the instruction with the given Java code position.
     * 
     * @param codePosition
     *            a position (offset) in the original Java Code
     * @return the index of the first WebAssembly instruction on this Java Code position
     */
    private int findIdxOfCodePos( int codePosition ) {
        int size = instructions.size();
        for( int i = 0; i < size; i++ ) {
            if( instructions.get( i ).getCodePosition() >= codePosition ) {
                return i;
            }
        }
        return size;
    }

    /**
     * Find the deepest child node on the code position
     * 
     * @param parent
     *            the node to start the search
     * @param codePosition
     *            the code position
     * @return the deepest node on the position
     */
    @Nonnull
    private BranchNode findChildNodeAt( @Nonnull BranchNode parent, int codePosition ) {
        for( BranchNode node : parent ) {
            // the end position of a block is position of the first instruction outside of the block 
            if( node.startPos <= codePosition && codePosition < node.endPos ) {
                return findChildNodeAt( node, codePosition );
            }
        }
        return parent;
    }

    /**
     * Calculate the break deep for a continue in a do while(condition) loop.
     * 
     * @param parent
     *            current branch
     * @param startPos
     *            the start position of the loop
     * @return the deep count
     */
    private int calculateContinueDeep( BranchNode parent, int startPos ) {
        int deep = 0;
        while( parent != null && parent.startPos > startPos ) {
            deep++;
            parent = parent.parent;
        }
        return deep;
    }

    /**
     * Get the block type for condition like a SWITCH or IF. This is a block with a i32 as input parameter.
     * 
     * @return the block type
     */
    @Nonnull
    private BlockType getConditionType() {
        BlockType conditionType = this.conditionType;
        if( conditionType == null ) {
            this.conditionType = conditionType = options.types.blockType( Collections.singletonList( ValueType.i32 ), Collections.emptyList() );
        }
        return conditionType;
    }

    /**
     * Get the block type for try_table. This is a block with no input parameter and a exception as return.
     * 
     * @return the block type
     */
    @Nonnull
    private BlockType getTryTableType() {
        BlockType tryTableType = this.tryTableType;
        if( tryTableType == null ) {
            AnyType exceptionType = options.useGC() ? options.types.valueOf( "java/lang/Throwable" ) : ValueType.externref;
            this.tryTableType = tryTableType = options.types.blockType( Collections.emptyList(), Collections.singletonList( exceptionType ) );
        }
        return tryTableType;
    }

    /**
     * Calculate the blocks of a switch.
     * 
     * Sample: The follow Java code:
     * 
     * <pre>
     * int b;
     * switch( a ) {
     *     case 8:
     *         b = 1;
     *         break;
     *     default:
     *         b = 9;
     * }
     * return b;
     * </pre>
     *
     * Should be converted to the follow Wasm code for tableswitch:
     *
     * <pre>
     *  block
     *    block
     *      block
     *        get_local 0
     *        i32.const 8
     *        i32.sub
     *        br_table 0 1 
     *      end
     *      i32.const 1
     *      set_local 1
     *      br 1
     *    end
     *    i32.const 9
     *    set_local 1
     *  end
     *  get_local 1
     *  return
     * </pre>
     * 
     * and for lookupswitch
     * 
     * <pre>
     *  block
     *    block
     *      block
     *        get_local 0
     *        tee_local $switch
     *        i32.const 8
     *        i32.eq
     *        br_if 0
     *        br 1 
     *      end
     *      i32.const 1
     *      set_local 1
     *      br 1
     *    end
     *    i32.const 9
     *    set_local 1
     *  end
     *  get_local 1
     *  return
     * </pre>
     *
     * @param parent
     *            the parent branch
     * @param switchBlock
     *            the start block of the if control structure
     * @param parsedOperations
     *            the not consumed operations in the parent branch
     */
    private void calculateSwitch( BranchNode parent, SwitchParsedBlock switchBlock, List<ParsedBlock> parsedOperations ) {
        BlockType switchType = getConditionType();
        int startPosition = ((ParsedBlock)switchBlock).startPosition;
        int posCount = switchBlock.positions.length;
        boolean isTable = switchBlock.keys == null;

        // create a helper structure 
        SwitchCase[] cases = new SwitchCase[posCount + 1];
        SwitchCase switchCase = cases[posCount] = new SwitchCase();
        switchCase.key = Long.MAX_VALUE;
        switchCase.position = switchBlock.defaultPosition;
        switchCase.branch = isTable ? null : switchBlock.branches[posCount];
        for( int i = 0; i < switchBlock.positions.length; i++ ) {
            switchCase = cases[i] = new SwitchCase();
            switchCase.key = isTable ? i : switchBlock.keys[i];
            switchCase.position = switchBlock.positions[i];
            switchCase.branch = isTable ? null : switchBlock.branches[i];
        }

        // create a block for every switch case position, ordered by the position
        Arrays.sort( cases, ( a, b ) -> Integer.compare( a.position, b.position ) );
        int lastPosition = -1;
        BranchNode brTableNode = null;
        BranchNode blockNode = null;
        for( int i = 0; i < cases.length; i++ ) {
            switchCase = cases[i];
            int currentPosition = switchCase.position;
            if( lastPosition != currentPosition ) {
                if( isTable && blockNode == null ) {
                    blockNode = brTableNode = new BranchNode( currentPosition, currentPosition, WasmBlockOperator.BR_TABLE, null );
                }
                lastPosition = currentPosition;
                BranchNode node = new BranchNode( startPosition, currentPosition, WasmBlockOperator.BLOCK, WasmBlockOperator.END, switchType );
                if( blockNode != null ) {
                    node.add( blockNode );
                }
                blockNode = node;
            }
            switchCase.node = blockNode;
        }

        // add extra blocks for forward GOTO jumps like in SWITCH of Strings 
        for( int p = 0; p < parsedOperations.size(); p++ ) {
            ParsedBlock parsedBlock = parsedOperations.get( p );
            int start = parsedBlock.startPosition;
            if( start >= lastPosition ) {
                break;
            }
            if( parsedBlock.op != JavaBlockOperator.IF ) {
                continue;
            }
            int end = parsedBlock.endPosition;
            if( end > parent.endPos ) {
                break;
            }
            if( start < end ) {
                BranchNode branch = blockNode;
                while( branch.size() > 0 ) {
                    BranchNode node = branch.get( 0 );
                    if( start > node.endPos ) {
                        if( end > branch.endPos ) {
                            BranchNode parentNode = branch;
                            while( parentNode != null && end > parentNode.endPos ) {
                                parentNode = parentNode.parent;
                            }
                            BranchNode middleNode = new BranchNode( startPosition, end, WasmBlockOperator.BLOCK, WasmBlockOperator.END, switchType );
                            if( parentNode != null ) {
                                BranchNode child = parentNode.remove( 0 );
                                parentNode.add( middleNode );
                                middleNode.add( child );
                                patchBrDeep( middleNode );
                            } else {
                                // occur if the default is not the last case in the switch
                                middleNode.add( blockNode );
                                blockNode = middleNode;
                                lastPosition = end;
                            }
                        }
                        break;
                    }
                    branch = node;
                }
            }
        }

        parent.add( blockNode );

        BranchNode innerNode = blockNode = cases[0].node;
        do {
            calculateSubOperations( blockNode, parsedOperations );
            blockNode = blockNode.parent;
        } while( blockNode != parent );

        if( brTableNode != null ) {
            // sort back in the natural order and create a br_table
            Arrays.sort( cases, ( a, b ) -> Long.compare( a.key, b.key ) );
            int[] data = new int[cases.length];
            for( int i = 0; i < data.length; i++ ) {
                data[i] = calculateDeep( innerNode, cases[i].node );
            }
            brTableNode.data = data;
        } else {
            // the BR_IF and BR of a lookupswitch
            for( SwitchCase caze : cases ) {
                caze.branch.setData( calculateDeep( innerNode, caze.node ) );
            }
        }
    }

    /**
     * Count the real depth between the most inner block of a switch and the block of a case. There can be extra blocks
     * between the case blocks, for example from a break inside a case.
     * 
     * @param innerNode
     *            the most inner block
     * @param caseNode
     *            the block of the case
     * @return the depth for a branch
     */
    private static int calculateDeep( BranchNode innerNode, BranchNode caseNode ) {
        int deep = 0;
        for( BranchNode node = innerNode; node != caseNode; node = node.parent ) {
            deep++;
        }
        return deep;
    }

    /**
     * Patch the existing BR instructions after a new BLOCK node was injected in the hierarchy. The break position must
     * only increment if the old break position is outside of the new BLOCK.
     * 
     * @param newNode
     *            the new node
     */
    private void patchBrDeep( BranchNode newNode ) {
        for( WasmInstruction instr : instructions ) {
            int codePos = instr.getCodePosition();
            if( codePos < newNode.startPos ) {
                continue;
            }
            if( codePos >= newNode.endPos ) {
                break;
            }
            if( instr.getType() != Type.Block ) {
                continue;
            }
            WasmBlockInstruction blockInstr = (WasmBlockInstruction)instr;
            WasmBlockOperator op = blockInstr.getOperation();
            if( op != WasmBlockOperator.BR && op != WasmBlockOperator.BR_IF ) {
                continue; // the BR_IF and BR of a lookupswitch
            }
            if( pendingLoopBreaks.containsKey( instr ) ) {
                // The BLOCK and LOOP of this break are not in the tree yet. They will be added later inside the new node
                // because blocks can't overlap. The break targets its own loop, which is inside the new node.
                continue;
            }
            Integer data = (Integer)blockInstr.getData();
            // count the blocks between the new block and the instruction
            int blockCount = 0;
            BranchNode node = newNode;
            NEXT: while( true ) {
                for( BranchNode child : node ) {
                    if( child.startPos <= codePos && codePos < child.endPos ) {
                        node = child;
                        blockCount++;
                        continue NEXT;
                    }
                }
                break;
            }
            if( blockCount <= data ) { // old break position was outside of the new block
                blockInstr.setData( data + 1 );
            }
        }
        patchBrDeepInTree( newNode, 0 );

        // also change the parent for all break operations
        BranchNode parent = newNode.parent;
        for( BreakBlock breakBlock : breakOperations ) {
            if( breakBlock.branch == parent ) {
                int breakPos = breakBlock.breakPos;
                if( breakPos >= newNode.startPos && breakPos < newNode.endPos ) {
                    breakBlock.branch = newNode; 
                }
            }
        }
    }

    /**
     * Patch the existing BR instructions in the tree after a new BLOCK node was injected in the hierarchy. The break position must
     * only increment if the old break position is outside of the new BLOCK.
     * 
     * @param newNode
     *            the new node
     * @param deep
     *            the deep of recursion 
     */
    private void patchBrDeepInTree( BranchNode newNode, int deep ) {
        for( BranchNode node : newNode ) {
            if( node.startOp == WasmBlockOperator.BR || node.startOp == WasmBlockOperator.BR_IF ) {
                Integer data = (Integer)node.data;
                if( data >= deep ) {
                    node.data = data + 1;
                }
            } else if( node.startOp == WasmBlockOperator.BR_TABLE ) {
                // the data is null if the switch is not finish, then calculateSwitch() calculate it from the final tree
                int[] data = (int[])node.data;
                if( data != null ) {
                    for( int i = 0; i < data.length; i++ ) {
                        if( data[i] >= deep ) {
                            data[i]++;
                        }
                    }
                }
            } else {
                patchBrDeepInTree( node, deep + 1 );
            }
        }
    }

    /**
     * Helper structure for method calculateSwitch
     */
    private static class SwitchCase {
        long key;
        int position;
        BranchNode node;
        WasmBlockInstruction branch; // only for lookupswitch
    }

    /**
     * The not consumed GOTO operators of IF THEN ELSE must be break or continue in a loop.
     * 
     * @param parent
     *            the parent branch
     * @param gotoBlock
     *            the GOTO operation
     * @param parsedOperations
     *            the not consumed operations in the parent branch
     */
    private void calculateGoto ( @Nonnull BranchNode parent, @Nonnull ParsedBlock gotoBlock, List<ParsedBlock> parsedOperations ) {
        int jump = gotoBlock.endPosition; // jump position of the GOTO  
        int start = gotoBlock.startPosition;
        if( start > jump ) {
            // back jump to a previous position like in loops
            int deep = 0;
            BranchNode node = parent;
            do {
                if( node.startOp == WasmBlockOperator.LOOP && node.startPos == jump ) {
                    // the loop instruction itself doesn’t result in an iteration, instead a br 0 instruction causes the loop to repeat
                    parent.add( new BranchNode( start, start, WasmBlockOperator.BR, null, deep ) ); // continue to the start of the loop
                    return;
                }
                node = node.parent;
                deep++;
            } while( node != null );
            throw new WasmException( "GOTO code without target loop/block. Jump from " + start + " to " + jump, gotoBlock.lineNumber );
        } else {
            if( gotoBlock.nextPosition == jump ) {
                //A GOTO to the next position is like a NOP and can be ignored.
                //Occur in java.lang.Integer.getChars(int, int, char[]) of Java 8
                return;
            }
        }
        breakOperations.add( new BreakBlock( WasmBlockOperator.BR, parent, start, jump ) );
    }

    /**
     * Calculate the needed nodes for a loop. 
     * @param parent
     *            the parent branch
     * @param loopBlock
     *            the virtual LOOP operation
     * @param parsedOperations
     *            the not consumed operations in the parent branch
     */
    private void calculateLoop ( BranchNode parent, ParsedBlock loopBlock, List<ParsedBlock> parsedOperations ) {
        BranchNode blockNode = new BranchNode( loopBlock.startPosition, loopBlock.endPosition, WasmBlockOperator.BLOCK, WasmBlockOperator.END );
        parent.add( blockNode );
        BranchNode loopNode = new BranchNode( loopBlock.startPosition, loopBlock.endPosition, WasmBlockOperator.LOOP, WasmBlockOperator.END );
        blockNode.add( loopNode );
        // now the breaks of convertToLoop() are inside of the tree nodes, patchBrDeep() can count the deep
        pendingLoopBreaks.values().removeIf( block -> block == loopBlock );

        calculateSubOperations( loopNode, parsedOperations );
        // add the "br 0" as last child to receive the right order
//        loopNode.add( new BranchNode( loopBlock.endPosition, loopBlock.endPosition, WasmBlockOperator.BR, null, 0 ) ); // continue to the start of the loop
    }

    /**
     * Calculate the needed nodes for try/catch
     * Sample: The follow Java code:
     * 
     * <pre>
     * try {
     *   code1
     * catch(Exception ex)
     *   code2
     * }
     * code3
     * </pre>
     *
     * Should be converted to the follow Wasm code for try/catch:
     * 
     * <pre>
     * try
     *   code1
     * catch
     *   block (param exnref)(result anyref)
     *     br_on_exn 0 0
     *     rethrow
     *   end
     *   local.tee $ex
     *   i32.const classIndex(Exception)
     *   call $.instanceof
     *   i32.eqz
     *   if
     *     local.get $ex
     *     throw 0
     *   end
     *   code2
     * end
     * code3
     * </pre>
     *
     * @param parent
     *            the parent branch
     * @param tryBlock
     *            the virtual TRY operation
     * @param parsedOperations
     *            the not consumed operations in the parent branch
     */
    private void calculateTry( final BranchNode parent, TryCatchParsedBlock tryBlock, List<ParsedBlock> parsedOperations ) {
        TryCatchFinally tryCatch = tryBlock.tryCatch;

        ArrayList<TryCatchFinally> catches = new ArrayList<>();
        catches.add( tryCatch );

        int handlerPos = tryCatch.getHandler();
        int gotoPos = handlerPos - 3; //tryCatch.getEnd() points some time before and some time after the goto 
        int endPos = parent.endPos;

        // find all try blocks and the end position of the last catch/finally handler 
        int idx;
        for( idx = 0; idx < parsedOperations.size(); idx++ ) {
            ParsedBlock parsedBlock = parsedOperations.get( idx );

            if( parsedBlock.op == JavaBlockOperator.TRY && !tryCatch.isFinally() ) {
                TryCatchFinally tryCatch2 = ((TryCatchParsedBlock)parsedBlock).tryCatch;
                if( tryCatch.getStart() == tryCatch2.getStart() && tryCatch.getEnd() == tryCatch2.getEnd() ) {
                    catches.add( tryCatch2 );
                    parsedOperations.remove( idx-- );
                    continue;
                }
            }

            if( parsedBlock.startPosition == gotoPos && parsedBlock.op == JavaBlockOperator.GOTO && parsedBlock.startPosition < parsedBlock.endPosition && parsedBlock.endPosition <= endPos ) {
                parsedOperations.remove( idx );
                endPos = parsedBlock.endPosition;
                break;
            }

            if( parsedBlock.startPosition > gotoPos ) {
                break;
            }

            if( handlerPos < parsedBlock.endPosition && endPos > parsedBlock.endPosition ) {
                endPos = parsedBlock.endPosition;
            }
        }
 
        // define the try/catch/end block on the right position
        int startPos = tryBlock.startPosition;
        int catchPos = tryCatch.getHandler();

        BranchNode tryCatchNode, tryNode;
        parent.add( tryCatchNode = new BranchNode( startPos, endPos, WasmBlockOperator.BLOCK, WasmBlockOperator.END ) );
        tryCatchNode.add( tryNode = new BranchNode( startPos, catchPos, WasmBlockOperator.BLOCK, WasmBlockOperator.END, getTryTableType() ) );
        tryNode.add( new BranchNode( catchPos, catchPos, WasmBlockOperator.BR, null, 1 ) );
        if( options.useEH() ) {
            BranchNode tryTable = new BranchNode( startPos, catchPos, WasmBlockOperator.TRY_TABLE, WasmBlockOperator.END );
            tryNode.add( tryTable );
            tryNode = tryTable;
        } else {
            tryNode.add( new BranchNode( catchPos, catchPos, WasmBlockOperator.UNREACHABLE, null ) );
        }
        calculate( tryNode, parsedOperations.subList( 0, idx ) );

        // Create a block/end structure for every CATCH without the first CATCH
        BranchNode node = tryCatchNode;
        TryCatchFinally tryCurrent = tryCatch;
        for( int i = catches.size()-1; i > 0; i-- ) {
            TryCatchFinally tryCat = catches.get( i );
            int handler = tryCat.getHandler();

            if( tryCurrent.getHandler() == handler || tryCatch.getHandler() == handler ) {
                // multiple exception in catch block like "catch ( ArrayIndexOutOfBoundsException | IllegalArgumentException ex )"
                continue;
            }

            int blockGotoPos = handler - 3;
            for( idx = 0; idx < parsedOperations.size(); idx++ ) {
                ParsedBlock parsedBlock = parsedOperations.get( idx );
                if( parsedBlock.startPosition == blockGotoPos && parsedBlock.op == JavaBlockOperator.GOTO && parsedBlock.startPosition < parsedBlock.endPosition ) {
                    parsedOperations.remove( idx );
                    break;
                }
                if( parsedBlock.startPosition > blockGotoPos ) {
                    break;
                }
            }

            BranchNode block = new BranchNode( catchPos + 1, handler, WasmBlockOperator.BLOCK, WasmBlockOperator.END );
            block.add( new BranchNode( handler, handler, WasmBlockOperator.BR, null, catches.size() - i ) );
            node.add( block );
            node = block;

            int instrPos = findIdxOfCodePos( handler ) + 1;
            assert (instructions.get( instrPos ) instanceof WasmLoadStoreInstruction) && ((WasmLoadStoreInstruction)instructions.get( instrPos )).getOperator() == VariableOperator.set : "Catch block does not start with astore instruction " + instructions.get( instrPos );
            assert instructions.get( instrPos - 1 ) instanceof JumpInstruction : "Catch block does not start with a placeholder " + instructions.get( instrPos - 1 );
            // Every catch block store the exception from the stack but in WASM there is only one exception value on the
            // stack for all catch blocks. It was stored in the variable of the first catch block. The variable of this
            // catch block can be a different WASM variable. That we replace the placeholder of the exception value with
            // a load from the variable of the first catch block.
            int firstInstrPos = findIdxOfCodePos( catchPos ) + 1;
            WasmLoadStoreInstruction firstStore = (WasmLoadStoreInstruction)instructions.get( firstInstrPos );
            WasmInstruction placeholder = instructions.get( instrPos - 1 );
            instructions.set( instrPos - 1, new WasmLoadStoreInstruction( VariableOperator.get, firstStore.getSlot(), localVariables, placeholder.getCodePosition(), placeholder.getLineNumber() ) {
                @Override
                int getIndex() {
                    return firstStore.getIndex();
                }
            } );

            tryCurrent = tryCat;
        }

        // calculate branch operations inside the CATCH/FINALLY blocks
        calculateTrySubOperations( tryCatchNode, node, parsedOperations );

        // Create the unboxing and the type check of the exceptions from the catch blocks 
        if( !tryCatch.isFinally() ) {
            // add a "if $exception instanceof type" check to the WASM code
            int instrPos = findIdxOfCodePos( catchPos ) + 1;
            WasmLoadStoreInstruction ex = (WasmLoadStoreInstruction)instructions.get( instrPos );

            node.add( new BranchNode( 0, 0, null, null ) {
                @Override
                int handle(int codePosition, java.util.List<WasmInstruction> instructions, int idx, int lineNumber) {
                    if( codePosition == catchPos + 1 ) {
                        FunctionName instanceOf = options.getInstanceOf();

                        instructions.add( idx++, new WasmBlockInstruction( WasmBlockOperator.BLOCK, null, catchPos, lineNumber ) );
                        int brIf = -1;
                        int handler = -1;
                        for( int i = 0; i < catches.size(); i++ ) {
                            TryCatchFinally tryCat = catches.get( i );
                            String exceptionTypeName = tryCat.getType().getName();
                            StructType type = options.types.valueOf( exceptionTypeName );
                            instructions.add( idx++, new WasmLoadStoreInstruction( VariableOperator.get, ex.getSlot(), localVariables, catchPos, lineNumber ) );
                            instructions.add( idx++, new WasmConstNumberInstruction( type.getClassIndex(), catchPos, lineNumber ) );
                            instructions.add( idx++, new WasmCallInstruction( instanceOf, catchPos, lineNumber, options.types, false, exceptionTypeName ) );
                            if( handler != tryCat.getHandler() ) {
                                // if not multiple exception in catch block like "catch ( ArrayIndexOutOfBoundsException | IllegalArgumentException ex )"
                                handler = tryCat.getHandler();
                                brIf++;
                            }
                            instructions.add( idx++, new WasmBlockInstruction( WasmBlockOperator.BR_IF, brIf, catchPos, lineNumber ) );
                        }
                        instructions.add( idx++, new WasmLoadStoreInstruction( VariableOperator.get, ex.getSlot(), localVariables, catchPos, lineNumber ) );
                        instructions.add( idx++, new WasmBlockInstruction( WasmBlockOperator.THROW, null, catchPos, lineNumber ) );
                        instructions.add( idx++, new WasmBlockInstruction( WasmBlockOperator.END, null, catchPos, lineNumber ) );
                    }
                    return idx;
                }
            } );
        }
    }

    /**
     * Calculate branch operations inside the CATCH/FINALLY blocks.
     * 
     * @param catchNode
     *            the parent node
     * @param node
     *            the most inner node
     * @param parsedOperations
     *            the not consumed operations in the parent branch
     */
    private void calculateTrySubOperations( BranchNode catchNode, BranchNode node, List<ParsedBlock> parsedOperations ) {
        do {
            calculateSubOperations( node, parsedOperations );
            if( node == catchNode ) {
                break;
            }
            node = node.parent;
        } while( true );
    }

    /**
     * Get the catch type if there are a start of a catch block on the code position.
     * 
     * @param codePosition
     *            the code position
     * @return the type or null
     */
    @Nullable
    AnyType getCatchType( int codePosition ) {
        for( TryCatchFinally tryCatch : exceptionTable ) {
            if( tryCatch.getHandler() == codePosition ) {
                if( options.useGC() ) {
                    /*
                     * The try_table in WASM produces Throwable (the common supertype), so the exception local
                     * must be typed as Throwable to avoid a type mismatch when storing the caught exception.
                     */
                    return options.types.valueOf( "java/lang/Throwable" );
                }
                return ValueType.externref;
            }
        }
        return null;
    }

    /**
     * Add the break to the block hierarchy. Add an extra block if needed and correct the break deep of other
     * instructions.
     * 
     * @param breakBlock
     *            the description of the break.
     */
    private void calculateBreak( BreakBlock breakBlock ) {
        int deep = -1;
        int gotoEndPos = breakBlock.endPosition;
        BranchNode branch = findChildNodeAt( breakBlock.branch, breakBlock.breakPos );
        BranchNode parent = branch;
        int startPos = parent.startPos;
        while( parent != null && parent.endPos < gotoEndPos ) {
            deep++;
            startPos = parent.startPos;
            parent = parent.parent;
        }

        if( parent != null && parent.startOp == WasmBlockOperator.LOOP && parent.endPos == gotoEndPos ) {
            // a break in a LOOP is only a continue, we need to break to the outer block
            deep++;
            startPos = parent.startPos;
            parent = parent.parent;
        }

        if( parent != null && parent.endPos > gotoEndPos ) {

            // check if we break into an ELSE block which is possible in Java with a GOTO, occur with concatenated conditional operators
            for( int i = 1; i < parent.size(); i++ ) {
                BranchNode node = parent.get( i );
                if( gotoEndPos == node.startPos ) {
                    if( node.startOp == WasmBlockOperator.ELSE ) {
                        // we can't break into an else block that we break to the IF and push a zero to the stack
                        node = parent.get( i - 1 ); // should be the IF to the ELSE
                        breakBlock.endPosition = node.startPos;
                        breakBlock.breakToElseBlock = true;
                        calculateBreak( breakBlock );
                        return;
                    }
                    break;
                }
            }

            BranchNode middleNode = addMiddleNode( parent, startPos, gotoEndPos );
            if( parent == branch ) {
                branch = middleNode;
            }
        }

        WasmBlockOperator op = breakBlock.op;
        if( breakBlock.breakToElseBlock ) {
            // push zero that we switch into the ELSE block
            if( op == WasmBlockOperator.BR_IF ) {
                // we need to split it in a separate IF and BR instruction
                BranchNode child = new BranchNode( breakBlock.breakPos - 1, breakBlock.breakPos, WasmBlockOperator.IF, WasmBlockOperator.END, ValueType.empty );
                branch.add( child );
                branch = child;
                op = WasmBlockOperator.BR;
            }
            insertConstBeforePosition( 0, breakBlock.breakPos, -1 );
        }
        BranchNode breakNode = new BranchNode( breakBlock.breakPos, breakBlock.breakPos, op, null, deep + 1 );
        // add the BranchNode on the right position
        int childCount = branch.size();
        for( int i = 0; i < childCount; i++ ) {
            BranchNode child = branch.get( i );
            if( child.endPos> breakBlock.breakPos ) {
                branch.add( i, breakNode );
                return;
            }
        }
        branch.add( breakNode );
    }

    /**
     * Add a middle block node and move children in the range to the new middle node
     * 
     * @param parent
     *            the parent node
     * @param startPos
     *            the start code position of the new node
     * @param endPos
     *            the end code position of the new node
     * @return the new node
     */
    private BranchNode addMiddleNode( BranchNode parent, int startPos, int endPos ) {
        Object data = null;
        // use same input parameter if parent or child start on same position
        if( parent.startPos == startPos ) {
            WasmBlockOperator startOp = parent.startOp;
            if( startOp != null ) {
                switch( parent.startOp ) {
                    case BLOCK:
                        // only the input parameters, not the result of the parent, for example of the try block
                        if( parent.data instanceof BlockType && ((BlockType)parent.data).getResults().isEmpty() ) {
                            data = parent.data;
                        }
                        break;
                    default:
                }
            }
        }

        BranchNode middleNode = new BranchNode( startPos, endPos, WasmBlockOperator.BLOCK, WasmBlockOperator.END, data );
        int idx = 0;
        for( Iterator<BranchNode> it = parent.iterator(); it.hasNext(); ) {
            BranchNode child = it.next();
            if( child.startPos < startPos ) {
                idx++;
                continue;
            }
            if( child.endPos > endPos ) {
                break;
            }
            middleNode.add( child );
            it.remove();

            if( child.startPos == startPos && child.startOp == WasmBlockOperator.BLOCK && child.data != tryTableType ) {
                assert child.data == null || ((BlockType)child.data).getResults().size() == 0 : "Only input parameters should be accepted";
                middleNode.data = child.data;
            }
        }


        parent.add( idx, middleNode );
        patchBrDeep( middleNode );
        return middleNode;
    }

    /**
     * Check on every instruction position if there any branch is ending
     * 
     * @param byteCode
     *            the byte code stream
     */
    void handle( CodeInputStream byteCode ) {
        int codePosition = -1;
        for( int idx = 0; idx < instructions.size(); idx++ ) {
            WasmInstruction instr = instructions.get( idx );
            int lineNumber;
            int nextCodePosition = instr.getCodePosition();
            if( nextCodePosition <= codePosition ) {
                continue;
            }
            lineNumber = instr.getLineNumber();
            do {
                // call it for every position for the case that a Jump is call to a intermediate position
                codePosition++;
                idx = root.handle( codePosition, instructions, idx, lineNumber );
            } while( codePosition < nextCodePosition );
        }
        root.handle( byteCode.getCodePosition(), instructions, instructions.size(), byteCode.getLineNumber() );
        root.calculateBlockType( instructions );
    }

    /**
     * Recalculate block types after null constants have been patched.
     */
    void recalculateBlockTypes() {
        root.calculateBlockType( instructions );
    }

    /**
     * Description of single block/branch from the parsed Java byte code. The original parsed Java Code is plain. On
     * parsing the Java code for every jump a ParsedBlock is created. The ParsedBlock are accumulate on a list.
     */
    private static class ParsedBlock implements Comparable<ParsedBlock> {
        private JavaBlockOperator op;

        int                       startPosition;

        int                       endPosition;

        int                       nextPosition;

        int                       lineNumber;

        private ParsedBlock( JavaBlockOperator op, int startPosition, int offset, int nextPosition, int lineNumber ) {
            this.op = op;
            this.startPosition = startPosition;
            this.endPosition = startPosition + offset;
            this.nextPosition = nextPosition;
            this.lineNumber = lineNumber;
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public int compareTo( ParsedBlock o ) {
            return startPosition < o.startPosition ? -1 : startPosition > o.startPosition ? 1 : // first order on the start position
                            -Integer.compare( endPosition, o.endPosition ); // then reverse on the end position that outer blocks occur first
        }
    }

    /**
     * Description of a parsed IF operation.
     */
    private static class IfParsedBlock extends ParsedBlock {

        private WasmNumericInstruction instr;

        /**
         * Create new instance
         * 
         * @param startPosition
         *            the byte position of the start position
         * @param offset
         *            the relative jump position
         * @param lineNumber
         *            the Java line number for possible error messages
         * @param instr
         *            the compare instruction
         */
        private IfParsedBlock( int startPosition, int offset, int lineNumber, WasmNumericInstruction instr ) {
            super( JavaBlockOperator.IF, startPosition, offset, startPosition + 3, lineNumber );
            this.instr = instr;
        }

        /**
         * Negate the compare operation of this instruction. For example from an != operator it convert to == operator.
         */
        private void negateCompare() {
            if( instr.isFloatingPoint() && instr.numOp != NumericOperator.eq && instr.numOp != NumericOperator.ne ) {
                // with NaN the opposite operator is not the negation, for example !(a < b) is not a >= b
                instr.negateResult();
                return;
            }
            NumericOperator newOp;
            switch( instr.numOp ) {
                case eq:
                    newOp = NumericOperator.ne;
                    break;
                case ne:
                    newOp = NumericOperator.eq;
                    break;
                case gt:
                    newOp = NumericOperator.le;
                    break;
                case lt:
                    newOp = NumericOperator.ge;
                    break;
                case le:
                    newOp = NumericOperator.gt;
                    break;
                case ge:
                    newOp = NumericOperator.lt;
                    break;
                case ifnull:
                    newOp = NumericOperator.ifnonnull;
                    break;
                case ifnonnull:
                    newOp = NumericOperator.ifnull;
                    break;
                case ref_eq:
                    newOp = NumericOperator.ref_ne;
                    break;
                case ref_ne:
                    newOp = NumericOperator.ref_eq;
                    break;
                default:
                    throw new WasmException( "Not a compare operation: " + instr.numOp, lineNumber );
            }
            instr.numOp = newOp;
        }
    }

    /**
     * Description of a parsed switch structure.
     */
    private static class SwitchParsedBlock extends ParsedBlock {
        private int[] keys;

        private int[] positions;

        private int   defaultPosition;

        private WasmBlockInstruction[] branches;

        private SwitchParsedBlock( int startPosition, int lineNumber, @Nullable int[] keys, @Nonnull int[] positions, int defaultPosition, @Nullable WasmBlockInstruction[] branches ) {
            super( JavaBlockOperator.SWITCH, startPosition, 0, startPosition, lineNumber );
            this.keys = keys;
            this.positions = positions;
            this.defaultPosition = defaultPosition;
            this.branches = branches;

            // calculate the end position of the switch
            int end = defaultPosition;
            for( int i = positions.length - 1; i >= 0; i-- ) {
                end = Math.max( defaultPosition, positions[i] );
            }
            this.endPosition = end;
        }
    }

    /**
     * Description of a parsed try-Catch structure.
     */
    private static class TryCatchParsedBlock extends ParsedBlock {
        private final TryCatchFinally tryCatch;
        private int catchEndPosition;

        TryCatchParsedBlock( TryCatchFinally tryCatch ) {
            super( JavaBlockOperator.TRY, tryCatch.getStart(), tryCatch.getEnd() - tryCatch.getStart(), tryCatch.getStart(), -1 );
            this.tryCatch = tryCatch;
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public int compareTo( ParsedBlock o ) {
            int compare = super.compareTo( o );
            if( compare == 0 && o instanceof TryCatchParsedBlock ) {
                // sort the finally block first as most outer block
                TryCatchParsedBlock ot = (TryCatchParsedBlock)o;
                if( tryCatch.isFinally() ) {
                    if( !ot.tryCatch.isFinally() ) {
                        return -1;
                    }
                } else {
                    if( ot.tryCatch.isFinally() ) {
                        return 1;
                    }
                }
                // the other catch blocks in it natural order
                return Integer.compare( tryCatch.getHandler(), ot.tryCatch.getHandler() );
            }
            return compare;
        }
    }

    /**
     * Describes a code branch/block node in a generated tree structure. The {@link BranchManager#calculate()} method
     * generates the BranchNode tree from a list of {@link ParsedBlock} objects.
     */
    private class BranchNode extends ArrayList<BranchNode> {

        private final int               startPos;

        private int                     endPos;

        private final WasmBlockOperator startOp;

        private WasmBlockOperator       endOp;

        /**
         * Extra data depending of the operator. For example the return type of a block.
         */
        private Object                  data;

        private BranchNode              parent;

        /**
         * A instruction for which the return type must be calculated.
         */
        private WasmBlockInstruction    startBlock;

        /**
         * The position of the startBlock in the instructions
         */
        private int                     startIdx;

        /**
         * Create a new description.
         * 
         * @param startPos
         *            the start position in the Java code. Limit also the children.
         * @param endPos
         *            the end position in the Java code. Limit also the children.
         * @param startOp
         *            The WASM operation on the start position. Can be null if there is nothing in WASM.
         * @param endOp
         *            the WASM operation on the end position. Can be null if there is nothing in WASM.
         */
        BranchNode( int startPos, int endPos, WasmBlockOperator startOp, WasmBlockOperator endOp ) {
            this( startPos, endPos, startOp, endOp, null );
        }

        /**
         * Create a new description.
         * 
         * @param startPos
         *            the start position in the Java code. Limit also the children.
         * @param endPos
         *            the end position in the Java code. Limit also the children.
         * @param startOp
         *            The WASM operation on the start position. Can be null if there is nothing in WASM.
         * @param endOp
         *            the WASM operation on the end position. Can be null if there is nothing in WASM.
         * @param data
         *            extra data depending of the start operator
         */
        BranchNode( int startPos, int endPos, WasmBlockOperator startOp, WasmBlockOperator endOp, Object data ) {
            this.startPos = startPos;
            this.endPos = endPos;
            this.startOp = startOp;
            this.endOp = endOp;
            this.data = data;
            assert startPos <= endPos : "negative block size: " + this;
       }

        /**
         * {@inheritDoc}
         */
        @Override
        public boolean add( BranchNode node ) {
            node.parent = this;
            assert node.startOp == null || (node.startPos >= startPos && node.endPos <= endPos) : "Node outside parent: " + this + " + " + node;

            int size = size();
            if( size > 0 && node.startOp != null ) {
                int nodeStartPos = node.startPos;
                for( int i = size - 1; i >= 0; i-- ) {
                    if( get( i ).endPos <= nodeStartPos ) {
                        assert !overlapped( i + 1, node ): "Node on wrong level: " + node + "; parent: " + this;
                        super.add( i + 1, node );
                        return true;
                    }
                }
            }
            super.add( 0, node );
            return true;
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public void add( int index, BranchNode node ) {
            node.parent = this;
            assert node.startOp == null || (node.startPos >= startPos && node.endPos <= endPos): "Node outside parent: " + this + " + " + node;
            assert !overlapped( index, node ): "Node on wrong level: " + node + "; parent: " + this;
            super.add( index, node );
        }

        /**
         * If the given node overlapped with other existing child nodes and should not be added.
         * @param index the possible insert code position
         * @param node the node
         * @return true, if the position is already consumed from a child
         */
        private boolean overlapped( int index, @Nonnull BranchNode node ) {
            if( node.startOp == null ) {
                return false;
            }
            if( index > 0 ) {
                BranchNode before = get( index - 1 );
                if( before.endPos > node.startPos ) {
                    return true;
                }
            }
            if( index < size() ) {
                BranchNode after = get( index );
                if( node.endPos > after.startPos ) {
                    return true;
                }
            }
            return false;
        }

        /**
         * If the given position overlapped with other existing child nodes 
         * @param startPos the code position
         * @return true, if the position is already consumed from a child
         */
        boolean overlapped( int startPos ) {
            for( int i = size() - 1; i >= 0; i-- ) {
                BranchNode node = get( i );
                if( node.endPos <= startPos ) {
                    return false;
                }
                if( node.startPos < startPos ) {
                    return true;
                }
            }
            return false;
        }

        /**
         * Handle branches on the current codePosition
         * 
         * @param codePosition
         *            current code position in Java Code, important for calculating jump position
         * @param instructions
         *            the target for instructions
         * @param idx
         *            index in the current instructions
         * @param lineNumber
         *            the line number in the Java source code
         * @return the new index in the instructions
         */
        int handle( int codePosition, List<WasmInstruction> instructions, int idx, int lineNumber ) {
            if( codePosition < startPos || codePosition > endPos ) {
                return idx;
            }
            if( codePosition == startPos && startOp != null ) {
                startBlock = new WasmBlockInstruction( startOp, data, codePosition, lineNumber );
                instructions.add( idx++, startBlock );
                startIdx = idx;
            }
            for( BranchNode branch : this ) {
                idx = branch.handle( codePosition, instructions, idx, lineNumber );
            }
            if( codePosition == endPos && endOp != null ) {
                instructions.add( idx++, new WasmBlockInstruction( endOp, null, codePosition, lineNumber ) );
            }
            return idx;
        }

        /**
         * Calculate the block type (return type). The value type that is on the stack after the block.
         * 
         * @param instructions
         *            the instructions of the function
         */
        void calculateBlockType( List<WasmInstruction> instructions ) {
            for( int i = size() - 1; i >= 0; i-- ) {
                BranchNode branch = get( i );
                branch.calculateBlockType( instructions );
            }

            if( startBlock == null ) {
                return;
            }
            switch( startBlock.getOperation() ) {
                case IF:
                case BLOCK:
                try {
                    ArrayDeque<AnyType> stack = new ArrayDeque<>();
                    stack.push( ValueType.empty );

                    BlockType blockType = startBlock.getData() instanceof BlockType ? (BlockType)startBlock.getData() : null;
                    if( blockType != null ) {
                        for( AnyType param : blockType.getParams() ) {
                            stack.push( param );
                        }
                    }

                    INSTRUCTIONS: for( int i = startIdx; i < instructions.size(); i++ ) {
                        WasmInstruction instr = instructions.get( i );
                        if( instr.getType() == Type.Jump ) {
                            continue;
                        }
                        int codePos = instr.getCodePosition();
                        if( codePos > endPos ) {
                            break;
                        }
                        int popCount = instr.getPopCount();
                        for( int p = 0; p < popCount; p++ ) {
                            stack.pop();
                        }
                        AnyType pushValue = instr.getPushValueType();
                        if( pushValue != null ) {
                            stack.push( pushValue );
                        }

                        if( instr.getType() == Type.Block ) {
                            WasmBlockInstruction blockInstr = (WasmBlockInstruction)instr;
                            switch( blockInstr.getOperation() ) {
                                case RETURN:
                                    // set "empty" block type
                                    while( stack.size() > 1 ) {
                                        stack.pop();
                                    }
                                    break INSTRUCTIONS;
                                case IF:
                                case BLOCK:
                                case LOOP:
                                case TRY_TABLE:
                                    // skip the content of the block, important to not count ELSE blocks
                                    i = StackInspector.findEndInstruction( instructions, i );
                                    break;
                                case END:
                                case ELSE:
                                    break INSTRUCTIONS;
                                case BR:
                                    Integer data = (Integer)blockInstr.getData();
                                    if( data > 0 ) {
                                        // TODO we should check the ELSE block in this case if there is any
                                        // set "empty" block type
                                        while( stack.size() > 1 ) {
                                            stack.pop();
                                        }
                                    }
                                    break INSTRUCTIONS;
                                default:
                            }
                        }
                    }

                    AnyType result = stack.pop();
                    if( result == ValueType.empty || result.isRefType() ) {
                        // a ternary operation can produce different types in its branches, for example: c ? new TreeBin() : node
                        // or the end of the block is not reachable like in a switch expression with: default -> throw new Exception()
                        result = joinBranchTypes( instructions, result );
                    }
                    if( blockType == null ) {
                        startBlock.setData( result );
                    } else if( result != ValueType.empty ) {
                        result = options.types.blockType( blockType.getParams(), Collections.singletonList( result ) );
                        startBlock.setData( result );
                    }
                } catch( Throwable th ) {
                    throw WasmException.create( th, startBlock.getLineNumber() );
                }
                break;
                default:
            }
        }

        /**
         * Join the type of the fall through value with the values of all BR instructions that leave this block with a
         * value. The result is the common super type.
         *
         * @param instructions
         *            the instructions of the function
         * @param result
         *            the type of the fall through value at the end of the block, can be empty
         * @return the common super type or empty if there is no value
         */
        @Nonnull
        private AnyType joinBranchTypes( List<WasmInstruction> instructions, @Nonnull AnyType result ) {
            int depth = 0;
            for( int i = startIdx; i < instructions.size(); i++ ) {
                WasmInstruction instr = instructions.get( i );
                if( instr.getType() != Type.Block ) {
                    continue;
                }
                WasmBlockInstruction blockInstr = (WasmBlockInstruction)instr;
                switch( blockInstr.getOperation() ) {
                    case IF:
                    case BLOCK:
                    case LOOP:
                    case TRY_TABLE:
                        depth++;
                        break;
                    case END:
                        if( depth == 0 ) {
                            return result;
                        }
                        depth--;
                        break;
                    case BR:
                        if( (Integer)blockInstr.getData() == depth ) {
                            AnyType type = findTopValueType( instructions, i );
                            if( type != null ) {
                                result = result == ValueType.empty ? type : joinTypes( result, type );
                            }
                        }
                        break;
                    default:
                }
            }
            return result;
        }

        /**
         * Find the type of the value on the top of the stack before the given instruction. Only the code in the same
         * block is inspected, nested blocks are skipped.
         *
         * @param instructions
         *            the instructions of the function
         * @param idx
         *            the index of the instruction
         * @return the type or null if not found
         */
        @Nullable
        private AnyType findTopValueType( List<WasmInstruction> instructions, int idx ) {
            int needed = 1;
            for( int i = idx - 1; i >= startIdx; i-- ) {
                WasmInstruction instr = instructions.get( i );
                if( instr.getType() == Type.Jump ) {
                    continue; // only a marker
                }
                if( instr.getType() == Type.Block ) {
                    switch( ((WasmBlockInstruction)instr).getOperation() ) {
                        case END:
                            // a nested block, its result type is already calculated
                            i = findStartInstruction( instructions, i );
                            if( i < startIdx ) {
                                return null;
                            }
                            instr = instructions.get( i );
                            break;
                        case DROP:
                        case BR_IF:
                        case MONITOR_ENTER:
                        case MONITOR_EXIT:
                            break;
                        default:
                            return null; // the start of the same block or not reachable
                    }
                }
                if( instr.getPushValueType() != null && --needed == 0 ) {
                    return instr.getPushValueType();
                }
                needed += instr.getPopCount();
            }
            return null;
        }

        /**
         * Find the start instruction of a block.
         *
         * @param instructions
         *            the instructions of the function
         * @param idx
         *            the index of the END instruction
         * @return the index of the start or -1 if not found
         */
        private int findStartInstruction( List<WasmInstruction> instructions, int idx ) {
            int depth = 0;
            for( ; idx >= 0; idx-- ) {
                WasmInstruction instr = instructions.get( idx );
                if( instr.getType() == Type.Block ) {
                    switch( ((WasmBlockInstruction)instr).getOperation() ) {
                        case END:
                            depth++;
                            break;
                        case IF:
                        case BLOCK:
                        case LOOP:
                        case TRY_TABLE:
                            if( --depth == 0 ) {
                                return idx;
                            }
                            break;
                        default:
                    }
                }
            }
            return -1;
        }

        /**
         * Get the common super type of two reference types.
         *
         * @param type1
         *            first type
         * @param type2
         *            second type
         * @return the common super type
         */
        @Nonnull
        private AnyType joinTypes( @Nonnull AnyType type1, @Nonnull AnyType type2 ) {
            if( type1 == type2 || type2 == ValueType.eqref || type2.isSubTypeOf( type1 ) ) {
                return type1;
            }
            if( type1 == ValueType.eqref || type1.isSubTypeOf( type2 ) ) {
                return type2;
            }
            if( type1 instanceof ArrayType && type2 instanceof ArrayType ) {
                // Arrays with an equal parent have the same structure and are the same type in WebAssembly. With the parent we
                // would lose the compatibility to an array of a common interface.
                for( StructType t1 = (StructType)type1; t1.getParent() instanceof ArrayType; t1 = t1.getParent() ) {
                    for( StructType t2 = (StructType)type2; t2.getParent() instanceof ArrayType; t2 = t2.getParent() ) {
                        if( t1.getParent() == t2.getParent() ) {
                            return t1;
                        }
                    }
                }
            }
            if( type1 instanceof StructType ) {
                for( StructType parent = ((StructType)type1).getParent(); parent != null; parent = parent.getParent() ) {
                    if( type2.isSubTypeOf( parent ) ) {
                        return parent;
                    }
                }
            }
            return type1;
        }

        /**
         * For remove().
         *
         * @return {@code true} if this object is the same as the obj argument; {@code false} otherwise.
         */
        @Override
        public boolean equals( Object obj ) {
            return this == obj;
        }

        /**
         * Only used for debugging
         */
        @Override
        public String toString() {
            return startOp + "(" + startPos + '-' + endPos + ')';
        }
    }

    /**
     * Positions inside a IF control structure.
     */
    private static class IfPositions {
        /** Count of boolean operations in the IF top level condition. This can be (&&) or (||) operations.  */
        private int ifCount;

        /** The position of the first instruction in the ELSE part. */
        private int elsePos;
    }

    /**
     * Described a break to a block that will be added later.
     */
    private static class BreakBlock {

        private final WasmBlockOperator op;

        private final int               breakPos;

        private int                     endPosition;

        private BranchNode              branch;

        private boolean                 breakToElseBlock;

        /**
         * Create Break
         * 
         * @param op
         *            BR or BR_IF
         * @param branch
         *            the parent block which should contain the break
         * @param breakPos
         *            the position where the break should be inserted.
         * @param endPosition
         *            the Jump position
         */
        BreakBlock( @Nonnull WasmBlockOperator op, @Nonnull BranchNode branch, int breakPos, int endPosition ) {
            this.op = op;
            this.breakPos = breakPos;
            this.endPosition = endPosition;
            this.branch = branch;
            assert breakPos < endPosition : "Continue not possible: " + this;
        }

        /**
         * Only used for debugging
         */
        @Override
        public String toString() {
            return op + "(" + breakPos + "->" + endPosition + ")";
        }
    }
}
