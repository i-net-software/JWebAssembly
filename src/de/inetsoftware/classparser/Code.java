/*
   Copyright 2011 - 2026 Volker Berlin (i-net software)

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
package de.inetsoftware.classparser;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.BitSet;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import de.inetsoftware.classparser.Attributes.AttributeInfo;

/**
 * @author Volker Berlin
 */
public class Code {

    @Nonnull
    private static final TryCatchFinally[] NO_TRY_CATCHES = new TryCatchFinally[0];

    @Nonnull
    private final ConstantPool      constantPool;

    private final int               maxStack;

    private final int               maxLocals;

    private final byte[]            codeData;

    @Nonnull
    private final TryCatchFinally[] exceptionTable;

    /**
     * The code positions of the accessor calls in record patterns. null, if there is no record pattern.
     */
    @Nullable
    private BitSet                  recordPatternCalls;

    private final Attributes        attributes;

    private LineNumberTable         lineNumberTable;

    private LocalVariableTable      localVariableTable;

    private StackMapTable           stackMapTable;

    /**
     * The code of a method attribute. http://docs.oracle.com/javase/specs/jvms/se7/html/jvms-4.html#jvms-4.7.3
     * http://docs.oracle.com/javase/specs/jvms/se5.0/html/ClassFile.doc.html#1546
     *
     * @param input
     *            the stream of the code attribute
     * @param constantPool
     *            the ConstantPool of the class
     * @throws IOException
     *             if an I/O error occurs
     */
    Code( DataInputStream input, @Nonnull ConstantPool constantPool ) throws IOException {
        this.constantPool = constantPool;
        maxStack = input.readUnsignedShort(); //max_stack
        maxLocals = input.readUnsignedShort(); //max_locals;
        codeData = new byte[input.readInt()];
        input.readFully( codeData );

        exceptionTable = readExceptionTable( input );
        attributes = new Attributes( input, constantPool );
    }

    /**
     * Read the exception table and correct some problems.
     * 
     * @param input
     *            the stream of the code attribute
     * @return the exception table
     * @throws IOException
     *             if an I/O error occurs
     */
    @Nonnull
    private TryCatchFinally[] readExceptionTable( DataInputStream input ) throws IOException {
        int tryCatchCount = input.readUnsignedShort();
        if( tryCatchCount > 0 ) {
            // read all definitions
            TryCatchFinally[] exceptionTable = new TryCatchFinally[tryCatchCount];
            for( int i = 0; i < tryCatchCount; i++ ) {
                exceptionTable[i] = new TryCatchFinally( input, constantPool );
            }
            tryCatchCount = removeRecordPatternCatches( exceptionTable );

            for( int i = 0; i < tryCatchCount - 1; i++ ) {
                TryCatchFinally try1 = exceptionTable[i];

                if( try1.getStart() == try1.getHandler() ) {
                    // see with end of synchronized block, compiled with Eclipse 2019-09
                    tryCatchCount--;
                    System.arraycopy( exceptionTable, i + 1, exceptionTable, i, tryCatchCount - i );
                    i--;
                    continue;
                }

                for( int k = i + 1; k < tryCatchCount; k++ ) {
                    TryCatchFinally try2 = exceptionTable[k];
                    if( try1.getHandler() == try2.getHandler() && try1.getType() == try2.getType() ) {
                        // in java.util.Hashtable.equals(Object) of java 1.8.0_171 there is the try block split
                        try1.setStart( Math.min( try1.getStart(), try2.getStart() ) );
                        try1.setEnd( Math.max( try1.getEnd(), try2.getEnd() ) );
                        tryCatchCount--;
                        System.arraycopy( exceptionTable, k + 1, exceptionTable, k, tryCatchCount - k );
                        k--;
                    }
                }
            }

            if( tryCatchCount == exceptionTable.length ) {
                return exceptionTable;
            } else {
                return Arrays.copyOf( exceptionTable, tryCatchCount );
            }
        } else {
            return NO_TRY_CATCHES;
        }
    }

    /**
     * Remove the catch blocks of record patterns. The Java compiler creates for every accessor call of a record pattern a
     * try block that contains only the call itself. All use the same catch block at the end of the method:
     *
     * <pre>
     * catch( Throwable th ) {
     *     throw new MatchException( th.toString(), th );
     * }
     * </pre>
     *
     * The catch block is replaced with NOP. The caller of {@link #isRecordPatternCall(int)} must create the MatchException.
     *
     * @param exceptionTable
     *            the exception table
     * @return the new count of valid entries in the table
     */
    private int removeRecordPatternCatches( @Nonnull TryCatchFinally[] exceptionTable ) {
        int count = exceptionTable.length;
        for( int i = 0; i < count; i++ ) {
            int handler = exceptionTable[i].getHandler();
            int handlerEnd = getMatchExceptionHandlerEnd( handler );
            if( handlerEnd < 0 ) {
                continue;
            }

            BitSet calls = new BitSet();
            boolean isRecordPattern = true;
            for( int k = 0; k < count; k++ ) {
                TryCatchFinally tryCatch = exceptionTable[k];
                if( tryCatch.getHandler() == handler ) {
                    int start = tryCatch.getStart();
                    isRecordPattern &= (codeData[start] & 0xFF) == 182 && start + 3 == tryCatch.getEnd(); // a single invokevirtual
                    calls.set( start );
                }
            }
            if( !isRecordPattern ) {
                continue;
            }

            if( recordPatternCalls == null ) {
                recordPatternCalls = new BitSet();
            }
            recordPatternCalls.or( calls );

            int nopStart = handler;
            if( (codeData[handler - 3] & 0xFF) == 167 && handler - 3 + readUnsignedShort( handler - 2 ) == handlerEnd ) {
                // the GOTO that jumps over the catch block
                nopStart -= 3;
            }
            Arrays.fill( codeData, nopStart, handlerEnd, (byte)0 );

            int newCount = i;
            for( int k = i; k < count; k++ ) {
                if( exceptionTable[k].getHandler() != handler ) {
                    exceptionTable[newCount++] = exceptionTable[k];
                }
            }
            count = newCount;
            i--;
        }
        return count;
    }

    /**
     * Check if there is the catch block of a record pattern on the position.
     *
     * @param pos
     *            the start position of the catch block
     * @return the end position of the catch block or -1 if it is any other code
     */
    private int getMatchExceptionHandlerEnd( int pos ) {
        int slotSize = getLoadStoreSize( pos, 58, 75 ); // astore, astore_0
        if( slotSize < 0 || codeData.length < pos + 3 * slotSize + 11 ) {
            return -1;
        }
        pos += slotSize;
        if( (codeData[pos] & 0xFF) != 187 // new
                        || !"java/lang/MatchException".equals( ((ConstantClass)constantPool.get( readUnsignedShort( pos + 1 ) )).getName() ) //
                        || (codeData[pos + 3] & 0xFF) != 89 ) { // dup
            return -1;
        }
        pos += 4;
        if( getLoadStoreSize( pos, 25, 42 ) != slotSize ) { // aload, aload_0
            return -1;
        }
        pos += slotSize;
        if( (codeData[pos] & 0xFF) != 182 // invokevirtual
                        || !"toString".equals( ((ConstantRef)constantPool.get( readUnsignedShort( pos + 1 ) )).getName() ) ) {
            return -1;
        }
        pos += 3;
        if( getLoadStoreSize( pos, 25, 42 ) != slotSize ) { // aload, aload_0
            return -1;
        }
        pos += slotSize;
        if( (codeData[pos] & 0xFF) != 183 || (codeData[pos + 3] & 0xFF) != 191 ) { // invokespecial, athrow
            return -1;
        }
        return pos + 4;
    }

    /**
     * Get the size of an aload or astore instruction.
     *
     * @param pos
     *            the code position
     * @param op
     *            the operation with a slot as parameter
     * @param op0
     *            the operation for the slot 0
     * @return the size in bytes or -1 if there is any other instruction
     */
    private int getLoadStoreSize( int pos, int op, int op0 ) {
        int code = codeData[pos] & 0xFF;
        if( code == op ) {
            return 2;
        }
        if( code >= op0 && code <= op0 + 3 ) {
            return 1;
        }
        return code == 196 && (codeData[pos + 1] & 0xFF) == op ? 4 : -1; // wide
    }

    /**
     * Read an unsigned short from the byte code.
     *
     * @param pos
     *            the code position
     * @return the value
     */
    private int readUnsignedShort( int pos ) {
        return (codeData[pos] & 0xFF) << 8 | codeData[pos + 1] & 0xFF;
    }

    /**
     * If this is the call of an accessor in a record pattern. An exception of the accessor must be wrapped in a
     * java.lang.MatchException. There is no entry in the exception table for it.
     *
     * @param codePosition
     *            the code position of the invokevirtual instruction
     * @return true, if a call from a record pattern
     */
    public boolean isRecordPatternCall( int codePosition ) {
        return recordPatternCalls != null && recordPatternCalls.get( codePosition );
    }

    /**
     * Get the constant pool of this code.
     * 
     * @return the ConstantPool of the class
     */
    @Nonnull
    public ConstantPool getConstantPool() {
        return constantPool;
    }

    /**
     * Get exception table of this code block.
     * 
     * @return the table, can be empty
     */
    @Nonnull
    public TryCatchFinally[] getExceptionTable() {
        return exceptionTable;
    }

    /**
     * Get the line number table. is null if the code was optimized.
     * 
     * @return the table or null
     * @throws IOException
     *             if any I/O error occur
     */
    @Nullable
    public LineNumberTable getLineNumberTable() throws IOException {
        if( lineNumberTable != null ) {
            return lineNumberTable;
        }
        AttributeInfo data = attributes.get( "LineNumberTable" );
        if( data != null ) {
            lineNumberTable = new LineNumberTable( data.getDataInputStream() );
        }
        return lineNumberTable;
    }

    /**
     * Get the local variable table of this method.
     * 
     * @return the variables
     * @throws IOException
     *             if any I/O error occur
     */
    @Nonnull
    public LocalVariableTable getLocalVariableTable() throws IOException {
        if( localVariableTable != null ) {
            return localVariableTable;
        }
        AttributeInfo data = attributes.get( "LocalVariableTable" );
        if( data != null ) {
            localVariableTable = new LocalVariableTable( maxLocals, constantPool, data.getDataInputStream() );
            // we does not need any generics information
            // data = attributes.get( "LocalVariableTypeTable" );
        } else {
            // return only the maxLocals
            localVariableTable = new LocalVariableTable( maxLocals );
        }
        return localVariableTable;
    }

    /**
     * Get the stack map table of this method.
     * 
     * @return the table or null
     * @throws IOException
     *             if any I/O error occur
     */
    @Nullable
    public StackMapTable getStackMapTable() throws IOException {
        if( stackMapTable != null ) {
            return stackMapTable;
        }
        AttributeInfo data = attributes.get( "StackMapTable" );
        if( data != null ) {
            stackMapTable = new StackMapTable( data.getDataInputStream(), constantPool );
        }
        return stackMapTable;
    }

    public int getFirstLineNr() throws IOException {
        LineNumberTable table = getLineNumberTable();
        if( table == null ) {
            return -1;
        } else {
            return table.getMinLineNr();
        }
    }

    /**
     * Get the stream of Java Byte code instruction of this method.
     * 
     * @return the stream
     */
    public CodeInputStream getByteCode() {
        return new CodeInputStream( codeData, 0, codeData.length, this );
    }

    /**
     * Get the last position of the code.
     * 
     * @return the size.
     */
    public int getCodeSize() {
        return codeData.length;
    }
}
