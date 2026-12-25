/*
 * Copyright 2017 - 2026 Volker Berlin (i-net software)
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
package de.inetsoftware.jwebassembly.binary;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;

import javax.annotation.Nonnegative;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import de.inetsoftware.jwebassembly.WasmException;
import de.inetsoftware.jwebassembly.module.FunctionName;
import de.inetsoftware.jwebassembly.module.ModuleWriter;
import de.inetsoftware.jwebassembly.module.TypeManager.BlockType;
import de.inetsoftware.jwebassembly.module.TypeManager.StructType;
import de.inetsoftware.jwebassembly.module.TypeManager.StructTypeKind;
import de.inetsoftware.jwebassembly.module.ValueTypeConvertion;
import de.inetsoftware.jwebassembly.module.WasmOptions;
import de.inetsoftware.jwebassembly.module.WasmTarget;
import de.inetsoftware.jwebassembly.sourcemap.SourceMapWriter;
import de.inetsoftware.jwebassembly.sourcemap.SourceMapping;
import de.inetsoftware.jwebassembly.wasm.AnyType;
import de.inetsoftware.jwebassembly.wasm.ArrayOperator;
import de.inetsoftware.jwebassembly.wasm.ArrayType;
import de.inetsoftware.jwebassembly.wasm.FunctionType;
import de.inetsoftware.jwebassembly.wasm.MemoryOperator;
import de.inetsoftware.jwebassembly.wasm.NamedStorageType;
import de.inetsoftware.jwebassembly.wasm.NumericOperator;
import de.inetsoftware.jwebassembly.wasm.StructOperator;
import de.inetsoftware.jwebassembly.wasm.ValueType;
import de.inetsoftware.jwebassembly.wasm.VariableOperator;
import de.inetsoftware.jwebassembly.wasm.WasmBlockOperator;

/**
 * Module Writer for binary format. http://webassembly.org/docs/binary-encoding/
 * 
 * @author Volker Berlin
 */
public class BinaryModuleWriter extends ModuleWriter implements InstructionOpcodes {

    private static final byte[]         WASM_BINARY_MAGIC   = { 0, 'a', 's', 'm' };

    private static final int            WASM_BINARY_VERSION = 1;

    private WasmTarget                  target;

    private WasmOutputStream            wasm;

    private final boolean               createSourceMap;

    private WasmOutputStream            codeStream          = new WasmOutputStream( options );

    private List<TypeEntry>             functionTypes       = new ArrayList<>();

    private RecursiveGroupEntry         recursiveGroup;

    /** Index offset in the `functionTypes` list by recursive groups. */
    private int                         typesIndexOffset;

    private Map<String, Function>       functions           = new LinkedHashMap<>();

    private List<AnyType>               locals              = new ArrayList<>();

    private Map<String, Global>         globals             = new LinkedHashMap<>();

    private List<ExportEntry>           exports             = new ArrayList<>();

    private Map<String, ImportFunction> imports             = new LinkedHashMap<>();

    private Map<String, Function>       abstracts           = new HashMap<>();

    private Function                    function;

    private FunctionTypeEntry           functionType;

    private int                         exceptionSignatureIndex       = -1;

    private String                      javaSourceFile;

    private boolean                     callIndirect;

    private FunctionName                startFunction;

    private StructType                  stringType;

    private StructType                  classType;

    /**
     * Create new instance.
     * 
     * @param target
     *            the target for the module data.
     * @param options
     *            compiler properties
     * @throws IOException
     *             if any I/O error occur
     */
    public BinaryModuleWriter( WasmTarget target, WasmOptions options ) throws IOException {
        super( options );
        this.target = target;
        // for now we build the source map together with debug names
        createSourceMap = options.debugNames();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void close() throws IOException {
        wasm = new WasmOutputStream( options, target.getWasmOutput() );
        wasm.write( WASM_BINARY_MAGIC );
        wasm.writeInt32( WASM_BINARY_VERSION );

        writeSection( SectionType.Type, functionTypes );
        writeSection( SectionType.Import, imports.values() );
        writeSection( SectionType.Function, functions.values() );
        writeTableSection();
        writeMemorySection();
        writeTagSection();
        writeSection( SectionType.Global, globals.values() );
        writeSection( SectionType.Export, exports );
        writeStartSection();
        writeElementSection();
        writeCodeSection();
        writeDataSection();
        writeDebugNames();
        writeSourceMappingUrl();
        writeProducersSection();

        wasm.close();
    }

    /**
     * Write a section with list format to the output.
     * 
     * @param type
     *            the type of the section
     * @param entries
     *            the entries of the section
     * @throws IOException
     *             if any I/O error occur
     */
    private void writeSection( SectionType type, Collection<? extends SectionEntry> entries ) throws IOException {
        int count = entries.size();
        if( count > 0 ) {
            WasmOutputStream stream = new WasmOutputStream( options );
            stream.writeVaruint32( count );
            for( SectionEntry entry : entries ) {
                entry.writeSectionEntry( stream );
            }
            wasm.writeSection( type, stream );
        }
    }

    /**
     * Write the table section. It declare the space for the element section.
     * 
     * @throws IOException
     *             if any I/O error occur
     */
    private void writeTableSection() throws IOException {
        int stringCount = options.strings.size();
        int typeCount = options.types.size();
        if( !callIndirect && stringCount == 0 ) {
            return;
        }

        WasmOutputStream stream = new WasmOutputStream( options );
        int count = 1;
        if( stringCount > 0 ) {
            count++;
        }
        if( typeCount > 0 ) {
            count++;
        }
        stream.writeVaruint32( count ); // count of tables

        // indirect function table 
        int elemCount = callIndirect ? imports.size() + functions.size() : 0;
        stream.writeRefValueType( ValueType.funcref ); // the type of elements
        stream.writeVaruint32( 0 ); // flags; 1-maximum is available, 0-no maximum value available
        stream.writeVaruint32( elemCount ); // initial length
        //stream.writeVaruint32( elemCount ); // maximum length

        // string constants table
        if( count >= 2 ) {
            stream.writeRefValueType( stringType != null ? stringType : ValueType.externref ); // the type of elements
            stream.writeVaruint32( 0 ); // flags; 1-maximum is available, 0-no maximum value available
            stream.writeVaruint32( stringCount ); // initial length
        }

        // table with classes
        if( count >= 3 ) {
            stream.writeRefValueType( classType != null ? classType : ValueType.externref ); // the type of elements
            stream.writeVaruint32( 0 ); // flags; 1-maximum is available, 0-no maximum value available
            stream.writeVaruint32( typeCount ); // initial length
        }

        wasm.writeSection( SectionType.Table, stream );
    }

    /**
     * Write the memory section.
     * 
     * @throws IOException
     *             if any I/O error occur
     */
    private void writeMemorySection() throws IOException {
        int dataSize = dataStream.size();
        if( dataSize > 0 ) {
            WasmOutputStream stream = new WasmOutputStream( options );
            int pages = (dataSize + 0xFFFF) / 0x10000; // a page is defined with a size of 64KiB
            int count = 1;
            stream.writeVaruint32( count );
            for( int i = 0; i < count; i++ ) {
                stream.writeVaruint32( 0 ); // flags; 1-maximum is available, 0-no maximum value available
                stream.writeVaruint32( pages ); // initial length
                //stream.writeVaruint32( pages ); // maximum length
            }
            wasm.writeSection( SectionType.Memory, stream );
        }
    }

    /**
     * Write the tag section if needed.
     * 
     * @throws IOException
     *             if any I/O error occur
     */
    private void writeTagSection() throws IOException {
        if( exceptionSignatureIndex >= 0 ) {
            WasmOutputStream stream = new WasmOutputStream( options );
            stream.writeVaruint32( 1 );

            // tag declaration
            stream.writeVaruint32( 0 ); // tag type: exception = 0
            stream.writeVaruint32( exceptionSignatureIndex );

            wasm.writeSection( SectionType.Tag, stream );
        }
    }

    /**
     * Write a start section. The id of the function that should be automatically executed.
     * 
     * @throws IOException
     *             if any I/O error occur
     */
    private void writeStartSection() throws IOException {
        if( startFunction == null ) {
            return;
        }
        int id = getFunction( startFunction ).id;
        WasmOutputStream stream = new WasmOutputStream( options );
        stream.writeVaruint32( id );
        wasm.writeSection( SectionType.Start, stream );
    }

    /**
     * Write element section. This section create a matching between direct and indirect function call IDs.
     * 
     * @throws IOException
     *             if any I/O error occur
     */
    private void writeElementSection() throws IOException {
        if( !callIndirect ) {
            return;
        }

        int elemCount = imports.size() + functions.size();
        WasmOutputStream stream = new WasmOutputStream( options );
        stream.writeVaruint32( 1 ); // count of element segments to follow

        // element_segment
        stream.writeVaruint32( 0 ); // the table index (0 in the MVP)
        stream.writeConst( 0, ValueType.i32 ); // the offset on which the elements start
        stream.writeOpCode( END ); // end of offset instruction
        stream.writeVaruint32( elemCount );
        for( int i = 0; i < elemCount; i++ ) {
            stream.writeVaruint32( i ); // we use a 1:1 matching between direct function call numbers and indrect function numbers because the most functions will be indirect 
        }

        wasm.writeSection( SectionType.Element, stream );
    }

    /**
     * Write the code section to the output. This section contains the byte code.
     * 
     * @throws IOException
     *             if any I/O error occur
     */
    private void writeCodeSection() throws IOException {
        int size = functions.size();
        if( size == 0 ) {
            return;
        }

        int start = wasm.size();
        WasmOutputStream stream = new WasmOutputStream( options );
        stream.writeVaruint32( size );
        for( Entry<String, Function> entry : functions.entrySet() ) {
            try {
                Function func = entry.getValue();
                func.addCodeOffset( start + stream.size() );
                func.functionsStream.writeTo( stream );
            } catch( RuntimeException ex ) {
                throw WasmException.create( entry.getKey(), ex );
            }
        }
        wasm.writeSection( SectionType.Code, stream );

        SourceMapWriter sourceMap = createSourceMap ? new SourceMapWriter( options.getSourceMapBase() ) : null;
        if( sourceMap != null ) {
            int offset = wasm.size() - start - stream.size();
            for( Function func : functions.values() ) {
                if( func.sourceMappings != null ) {
                    func.addCodeOffset( offset );
                    for( SourceMapping mapping : func.sourceMappings ) {
                        sourceMap.addMapping( mapping );
                    }
                }
            }
            sourceMap.generate( target.getSourceMapOutput() );
        }
    }

    /**
     * Write the data section
     * 
     * @throws IOException
     *             if any I/O error occur
     */
    private void writeDataSection() throws IOException {
        int size = dataStream.size();
        if( size == 0 ) {
            return;
        }

        WasmOutputStream stream = new WasmOutputStream( options );
        stream.writeVaruint32( 1 ); // count, we use one large segment

        // one data segment
        stream.writeVaruint32( 0 ); // index (0 in the MVP)
        stream.writeConst( 0, ValueType.i32 ); // the offset on which the data start
        stream.writeOpCode( END ); // end of offset instruction
        stream.writeVaruint32( size );
        dataStream.writeTo( stream );

        wasm.writeSection( SectionType.Data, stream );
    }

    /**
     * Write optional the debug names into the custom "name" section.
     * 
     * @throws IOException
     *             if any I/O error occur
     */
    private void writeDebugNames() throws IOException {
        if( !options.debugNames() ) {
            return;
        }
        WasmOutputStream stream = new WasmOutputStream( options );
        stream.writeString( "name" ); // Custom Section name "name", content is part of the section length

        // write function names
        stream.write( 1 ); // 1 - Function name
        WasmOutputStream section = new WasmOutputStream( options );
        section.writeVaruint32( imports.size() + functions.size() );
        writeDebugFunctionNames( imports.entrySet(), section );
        writeDebugFunctionNames( functions.entrySet(), section );
        stream.writeVaruint32( section.size() );
        section.writeTo( stream );

        // write parameter and local variable names
        stream.write( 2 ); // 2 - Local names
        section.reset();
        section.writeVaruint32( imports.size() + functions.size() );
        WasmOutputStream localNames = new WasmOutputStream( options );
        writeDebugLocalNames( imports.entrySet(), localNames );
        writeDebugLocalNames( functions.entrySet(), localNames );
        localNames.writeTo( section );
        stream.writeVaruint32( section.size() );
        section.writeTo( stream );
 
        // write type names
        writeDebugTypeNames( stream, 4 );

        // write global names
        writeDebugGlobalNames( stream );

        // write field names
        writeDebugTypeNames( stream, 10 );

        wasm.writeSection( SectionType.Custom, stream );
    }

    /**
     * Write function names to the custom "name" section.
     * 
     * @param entries
     *            the functions
     * @param section
     *            the target
     * @throws IOException
     *             if any I/O error occur
     */
    private void writeDebugFunctionNames( Set<? extends Entry<String, ? extends Function>> entries, WasmOutputStream section ) throws IOException {
        for( Entry<String, ? extends Function> entry : entries ) {
            section.writeVaruint32( entry.getValue().id ); // function index
            String functionName = entry.getKey();
            functionName = functionName.substring( 0, functionName.indexOf( '(' ) );
            section.writeString( functionName );
        }
    }

    /**
     * Write parameter and local variable names to the custom "name" section.
     * 
     * @param entries
     *            the functions
     * @param section
     *            the target
     * @throws IOException
     *             if any I/O error occur
     */
    private void writeDebugLocalNames( Set<? extends Entry<String, ? extends Function>> entries, WasmOutputStream section ) throws IOException {
        for( Entry<String, ? extends Function> entry : entries ) {
            Function func = entry.getValue();
            section.writeVaruint32( func.id ); // function index
            Map<Integer,String> paramNames = func.paramNames;
            if( paramNames == null ) {
                section.writeVaruint32( 0 ); // count of named parameters and locals
            } else {
                section.writeVaruint32( paramNames.size() ); // count of named parameters and locals
                for( Entry<Integer, String> name : paramNames.entrySet() ) {
                    section.writeVaruint32( name.getKey() ); // the index of the parameter or local
                    section.writeString( name.getValue() );
                }
            }
        }
    }

    /**
     * Write the type or field names of the struct types to the custom "name" section.
     * 
     * @param stream
     *            the target
     * @param subsectionId
     *            4 - Type names, 10 - Field names
     * @throws IOException
     *             if any I/O error occur
     */
    private void writeDebugTypeNames( WasmOutputStream stream, int subsectionId ) throws IOException {
        WasmOutputStream section = new WasmOutputStream( options );
        WasmOutputStream entries = new WasmOutputStream( options );
        int count = 0;
        int typeIndex = 0;
        boolean fields = subsectionId == 10;
        for( TypeEntry typeEntry : functionTypes ) {
            if( typeEntry instanceof RecursiveGroupEntry ) {
                for( TypeEntry entry : ((RecursiveGroupEntry)typeEntry).getEntries() ) {
                    count += writeDebugTypeName( typeIndex++, entry, fields, entries );
                }
            } else {
                count += writeDebugTypeName( typeIndex++, typeEntry, fields, entries );
            }
        }
        if( count == 0 ) {
            return;
        }
        section.writeVaruint32( count );
        entries.writeTo( section );

        stream.write( subsectionId );
        stream.writeVaruint32( section.size() );
        section.writeTo( stream );
    }

    /**
     * Write the name of a single type or the names of its fields.
     * 
     * @param typeIndex
     *            the index of the type in the type section
     * @param entry
     *            the type entry
     * @param fields
     *            true, if the field names should be written instead of the type name
     * @param section
     *            the target
     * @return 1, if an entry was written, otherwise 0
     * @throws IOException
     *             if any I/O error occur
     */
    private int writeDebugTypeName( int typeIndex, TypeEntry entry, boolean fields, WasmOutputStream section ) throws IOException {
        StructType type;
        if( entry instanceof StructTypeEntry ) {
            type = ((StructTypeEntry)entry).getType();
        } else if( entry instanceof ArrayTypeEntry ) {
            type = ((ArrayTypeEntry)entry).getType();
        } else {
            return 0; // a function/block type has no name
        }
        if( fields ) {
            List<NamedStorageType> list = type.getFields();
            if( list == null ) {
                return 0;
            }
            WasmOutputStream temp = new WasmOutputStream( options );
            int fieldCount = 0;
            for( int i = 0; i < list.size(); i++ ) {
                String fieldName = list.get( i ).getName();
                if( fieldName != null ) {
                    temp.writeVaruint32( i );
                    temp.writeString( fieldName );
                    fieldCount++;
                }
            }
            if( fieldCount == 0 ) {
                return 0;
            }
            section.writeVaruint32( typeIndex );
            section.writeVaruint32( fieldCount );
            temp.writeTo( section );
        } else {
            section.writeVaruint32( typeIndex );
            section.writeString( type.getName() );
        }
        return 1;
    }

    /**
     * Write the global names to the custom "name" section.
     * 
     * @param stream
     *            the target
     * @throws IOException
     *             if any I/O error occur
     */
    private void writeDebugGlobalNames( WasmOutputStream stream ) throws IOException {
        if( globals.isEmpty() ) {
            return;
        }
        stream.write( 7 ); // 7 - Global names
        WasmOutputStream section = new WasmOutputStream( options );
        section.writeVaruint32( globals.size() );
        for( Entry<String, Global> entry : globals.entrySet() ) {
            section.writeVaruint32( entry.getValue().id ); // global index
            section.writeString( entry.getKey() ); // the full Java field name
        }
        stream.writeVaruint32( section.size() );
        section.writeTo( stream );
    }

    /**
     * Write the source mapping url
     * 
     * @throws IOException
     *             if any I/O error occur
     */
    private void writeSourceMappingUrl() throws IOException {
        if( !createSourceMap ) {
            return;
        }
        String url = target.getSourceMappingURL();
        if( url == null ) {
            return;
        }
        WasmOutputStream stream = new WasmOutputStream( options );
        stream.writeString( "sourceMappingURL" ); // Custom Section name "sourceMappingURL", content is part of the section length
        stream.writeString( url );
        wasm.writeSection( SectionType.Custom, stream );
    }

    /**
     * Write producer information to wasm
     * 
     * @throws IOException
     *             if any I/O error occur
     */
    private void writeProducersSection() throws IOException {
        Package pack = getClass().getPackage();
        String version = pack == null ? null : pack.getImplementationVersion();

        WasmOutputStream stream = new WasmOutputStream( options );
        stream.writeString( "producers" ); // Custom Section name "producers", content is part of the section length

        stream.writeVaruint32( 2 ); // field_count; number of fields that follow (language and processed-by)

        // field source language list
        stream.writeString( "language" );
        stream.writeVaruint32( 1 ); // field_value_count; number of values that follow
        stream.writeString( "Java" );
        stream.writeString( System.getProperty( "java.version" ) ); // version of the language

        // field individual tool list
        stream.writeString( "processed-by" );
        stream.writeVaruint32( 1 ); // field_value_count; number of values that follow
        stream.writeString( "JWebAssembly" );
        stream.writeString( version == null ? "" : version ); // version of the tool

        wasm.writeSection( SectionType.Custom, stream );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeStructType( StructType type ) throws IOException {
        type.writeToStream( dataStream, (funcName) -> getFunction( funcName ).id, options );

        if( type.getKind() == StructTypeKind.primitive ) {
            return;
        }

        if( type.getKind() == StructTypeKind.Interface || type.getKind() == StructTypeKind.js ) {
            return;
        }

        if( !options.useGC() ) {
            return;
        }

        switch( type.getName() ) {
            case "java/lang/String":
                stringType = type;
                break;
            case "java/lang/Class":
                classType = type;
                break;
        }

        if( type.isStartRecursive() ) {
            functionTypes.add( recursiveGroup = new RecursiveGroupEntry() );
        }

        TypeEntry entry = type.getKind() == StructTypeKind.array_native ? new ArrayTypeEntry( type ) : new StructTypeEntry( type );
        if( recursiveGroup == null ) {
            functionTypes.add( entry );
        } else {
            recursiveGroup.add( entry );
        }

        if( type.isEndRecursive() ) {
            typesIndexOffset += recursiveGroup.size() - 1;
            recursiveGroup = null;
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeBlockType( BlockType type ) throws IOException {
        FunctionTypeEntry entry = new FunctionTypeEntry();
        entry.params.addAll( type.getParams() );
        entry.results.addAll( type.getResults() );
        functionTypes.add( entry );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeException() throws IOException {
        if( exceptionSignatureIndex < 0 ) {
            FunctionTypeEntry type = new FunctionTypeEntry();
            AnyType eventType = options.useGC() ? options.types.valueOf( "java/lang/Throwable" ) : ValueType.externref;
            type.params.add( eventType );
            int idx = functionTypes.indexOf( type );
            if( idx < 0 ) {
                idx = functionTypes.size();
                functionTypes.add( type );
            }
            exceptionSignatureIndex = idx + typesIndexOffset;
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void prepareImport( FunctionName name, String importModule, String importName ) {
        ImportFunction importFunction;
        function = importFunction = new ImportFunction(importModule, importName);
        imports.put( name.signatureName, importFunction );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void prepareFinish() {
        // initialize the function index IDs
        // https://github.com/WebAssembly/design/blob/master/Modules.md#function-index-space
        int id = 0;
        for( ImportFunction entry : imports.values() ) {
            entry.id = id++;
        }
        for( Function function : functions.values() ) {
            function.id = id++;
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeExport( FunctionName name, String exportName ) throws IOException {
        exports.add( new ExportEntry( exportName, ExternalKind.Function, getFunction( name ).id ) );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeMethodParamStart( FunctionName name, FunctionType funcType ) throws IOException {
        switch( funcType ) {
            case Abstract:
                abstracts.put( name.signatureName, function = new Function() );
                break;
            case Start:
                startFunction = name;
                //$FALL-THROUGH$
            default:
                function = getFunction( name );
        }
        functionType = new FunctionTypeEntry();
        locals.clear();
        if( function.paramNames != null ) {
            function.paramNames.clear();
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeMethodParam( String kind, AnyType valueType, @Nullable String name ) throws IOException {
        switch( kind ) {
            case "param":
                functionType.params.add( valueType );
                break;
            case "result":
                functionType.results.add( valueType );
                return;
            case "local":
                locals.add( valueType );
                break;
        }
        if( options.debugNames() && name != null ) {
            if( function.paramNames == null ) {
                function.paramNames = new LinkedHashMap<>();
            }
            int index;
            switch( kind ) {
                case "param":
                    index = functionType.params.size() - 1;
                    break;
                default:
                    // a local variable is indexed after the parameters
                    index = functionType.params.size() + locals.size() - 1;
            }
            function.paramNames.put( index, name );
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeMethodParamFinish(FunctionName name) throws IOException {
        function.type = options.types.blockType( functionType.params, functionType.results );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeMethodStart( FunctionName name, String sourceFile ) throws IOException {
        if( createSourceMap ) {
            int idx = name.className.lastIndexOf( '/' );
            this.javaSourceFile = name.className.substring( 0, idx + 1 ) + sourceFile;
        }
        codeStream.reset();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void markSourceLine( int javaSourceLine ) {
        if( createSourceMap ) {
            function.markCodePosition( codeStream.size(), javaSourceLine, javaSourceFile );
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeMethodFinish() throws IOException {
        @SuppressWarnings( "resource" )
        WasmOutputStream localsTypeStream = new WasmOutputStream( options );
        int localEntryCount = 0;      // number of local entries in output
        int varCount = locals.size();
        for( int i = 0; i < varCount; ) {
            AnyType valueType = locals.get( i++ );
            int count = 1; // number of local variables of the same type
            while( i < varCount && locals.get( i ) == valueType ) {
                count++;
                i++;
            }
            localsTypeStream.writeVaruint32( count );
            localsTypeStream.writeRefValueType( valueType );
            localEntryCount++;
        }

        @SuppressWarnings( "resource" )
        WasmOutputStream localsStream = new WasmOutputStream( options );
        localsStream.writeVaruint32( localEntryCount );

        WasmOutputStream functionsStream = function.functionsStream = new WasmOutputStream( options );
        functionsStream.writeVaruint32( localsStream.size() + localsTypeStream.size() + codeStream.size() + 1 );
        localsStream.writeTo( functionsStream );
        localsTypeStream.writeTo( functionsStream );
        function.addCodeOffset( functionsStream.size() );
        codeStream.writeTo( functionsStream );
        functionsStream.write( END );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeConst( Number value, ValueType valueType ) throws IOException {
        codeStream.writeConst( value, valueType );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeLocal( VariableOperator op, int idx ) throws IOException {
        int code;
        switch( op ) {
            case get:
                code = LOCAL_GET;
                break;
            case set:
                code = LOCAL_SET;
                break;
            default:
                code = LOCAL_TEE;
        }
        codeStream.writeOpCode( code );
        codeStream.writeVaruint32( idx );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeGlobalAccess( boolean load, FunctionName name, AnyType type ) throws IOException {
        Global var = globals.get( name.fullName );
        if( var == null ) { // if not declared then create a definition in the global section
            var = new Global();
            var.id = globals.size();
            var.type = type;
            var.mutability = true;
            globals.put( name.fullName, var );
        }
        int op = load ? GLOBAL_GET : GLOBAL_SET;
        codeStream.writeOpCode( op );
        codeStream.writeVaruint32( var.id );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeTable( boolean load, @Nonnegative int idx ) throws IOException {
        codeStream.writeOpCode( load ? TABLE_GET : TABLE_SET );
        codeStream.writeVaruint32( idx );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeDefaultValue( AnyType type ) throws IOException {
        codeStream.writeDefaultValue( type );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeNumericOperator( NumericOperator numOp, @Nullable ValueType valueType ) throws IOException {
        int op = 0;
        switch( numOp ) {
            case add:
                switch( valueType ) {
                    case i32:
                        op = I32_ADD;
                        break;
                    case i64:
                        op = I64_ADD;
                        break;
                    case f32:
                        op = F32_ADD;
                        break;
                    case f64:
                        op = F64_ADD;
                        break;
                    default:
                }
                break;
            case sub:
                switch( valueType ) {
                    case i32:
                        op = I32_SUB;
                        break;
                    case i64:
                        op = I64_SUB;
                        break;
                    case f32:
                        op = F32_SUB;
                        break;
                    case f64:
                        op = F64_SUB;
                        break;
                    default:
                }
                break;
            case neg:
                switch( valueType ) {
                    case f32:
                        op = F32_NEG;
                        break;
                    case f64:
                        op = F64_NEG;
                        break;
                    default:
                }
                break;
            case mul:
                switch( valueType ) {
                    case i32:
                        op = I32_MUL;
                        break;
                    case i64:
                        op = I64_MUL;
                        break;
                    case f32:
                        op = F32_MUL;
                        break;
                    case f64:
                        op = F64_MUL;
                        break;
                    default:
                }
                break;
            case div:
                switch( valueType ) {
                    case i32:
                        op = I32_DIV_S;
                        break;
                    case i64:
                        op = I64_DIV_S;
                        break;
                    case f32:
                        op = F32_DIV;
                        break;
                    case f64:
                        op = F64_DIV;
                        break;
                    default:
                }
                break;
            case rem:
                switch( valueType ) {
                    case i32:
                        op = I32_REM_S;
                        break;
                    case i64:
                        op = I64_REM_S;
                        break;
                    default:
                }
                break;
            case and:
                switch( valueType ) {
                    case i32:
                        op = I32_AND;
                        break;
                    case i64:
                        op = I64_AND;
                        break;
                    default:
                }
                break;
            case or:
                switch( valueType ) {
                    case i32:
                        op = I32_OR;
                        break;
                    case i64:
                        op = I64_OR;
                        break;
                    default:
                }
                break;
            case xor:
                switch( valueType ) {
                    case i32:
                        op = I32_XOR;
                        break;
                    case i64:
                        op = I64_XOR;
                        break;
                    default:
                }
                break;
            case shl:
                switch( valueType ) {
                    case i32:
                        op = I32_SHL;
                        break;
                    case i64:
                        op = I64_SHL;
                        break;
                    default:
                }
                break;
            case shr_s:
                switch( valueType ) {
                    case i32:
                        op = I32_SHR_S;
                        break;
                    case i64:
                        op = I64_SHR_S;
                        break;
                    default:
                }
                break;
            case shr_u:
                switch( valueType ) {
                    case i32:
                        op = I32_SHR_U;
                        break;
                    case i64:
                        op = I64_SHR_U;
                        break;
                    default:
                }
                break;
            case eqz:
                switch( valueType ) {
                    case i32:
                        op = I32_EQZ;
                        break;
                    case i64:
                        op = I64_EQZ;
                        break;
                    default:
                }
                break;
            case eq:
                switch( valueType ) {
                    case i32:
                        op = I32_EQ;
                        break;
                    case i64:
                        op = I64_EQ;
                        break;
                    case f32:
                        op = F32_EQ;
                        break;
                    case f64:
                        op = F64_EQ;
                        break;
                    default:
                }
                break;
            case ne:
                switch( valueType ) {
                    case i32:
                        op = I32_NE;
                        break;
                    case i64:
                        op = I64_NE;
                        break;
                    case f32:
                        op = F32_NE;
                        break;
                    case f64:
                        op = F64_NE;
                        break;
                    default:
                }
                break;
            case gt:
                switch( valueType ) {
                    case i32:
                        op = I32_GT_S;
                        break;
                    case i64:
                        op = I64_GT_S;
                        break;
                    case f32:
                        op = F32_GT;
                        break;
                    case f64:
                        op = F64_GT;
                        break;
                    default:
                }
                break;
            case lt:
                switch( valueType ) {
                    case i32:
                        op = I32_LT_S;
                        break;
                    case i64:
                        op = I64_LT_S;
                        break;
                    case f32:
                        op = F32_LT;
                        break;
                    case f64:
                        op = F64_LT;
                        break;
                    default:
                }
                break;
            case le:
                switch( valueType ) {
                    case i32:
                        op = I32_LE_S;
                        break;
                    case i64:
                        op = I64_LE_S;
                        break;
                    case f32:
                        op = F32_LE;
                        break;
                    case f64:
                        op = F64_LE;
                        break;
                    default:
                }
                break;
            case ge:
                switch( valueType ) {
                    case i32:
                        op = I32_GE_S;
                        break;
                    case i64:
                        op = I64_GE_S;
                        break;
                    case f32:
                        op = F32_GE;
                        break;
                    case f64:
                        op = F64_GE;
                        break;
                    default:
                }
                break;
            case max:
                switch( valueType ) {
                    case f32:
                        op = F32_MAX;
                        break;
                    case f64:
                        op = F64_MAX;
                        break;
                    default:
                }
                break;
            case min:
                switch( valueType ) {
                    case f32:
                        op = F32_MIN;
                        break;
                    case f64:
                        op = F64_MIN;
                        break;
                    default:
                }
                break;
            case ifnull:
                op = REF_ISNULL;
                break;
            case ifnonnull:
                codeStream.writeOpCode( REF_ISNULL );
                op = I32_EQZ;
                break;
            case ref_eq:
                if( options.useGC() ) {
                    op = REF_EQ;
                } else {
                    writeFunctionCall( options.ref_eq, null );
                    return;
                }
                break;
            case ref_ne:
                if( options.useGC() ) {
                    codeStream.writeOpCode( REF_EQ );
                } else {
                    writeFunctionCall( options.ref_eq, null );
                }
                op = I32_EQZ;
                break;
            case sqrt:
                switch( valueType ) {
                    case f32:
                        op = F32_SQRT;
                        break;
                    case f64:
                        op = F64_SQRT;
                        break;
                    default:
                }
                break;
            case abs:
                switch( valueType ) {
                    case f32:
                        op = F32_ABS;
                        break;
                    case f64:
                        op = F64_ABS;
                        break;
                    default:
                }
                break;
            case ceil:
                switch( valueType ) {
                    case f32:
                        op = F32_CEIL;
                        break;
                    case f64:
                        op = F64_CEIL;
                        break;
                    default:
                }
                break;
            case floor:
                switch( valueType ) {
                    case f32:
                        op = F32_FLOOR;
                        break;
                    case f64:
                        op = F64_FLOOR;
                        break;
                    default:
                }
                break;
            case trunc:
                switch( valueType ) {
                    case f32:
                        op = F32_TRUNC;
                        break;
                    case f64:
                        op = F64_TRUNC;
                        break;
                    default:
                }
                break;
            case nearest:
                switch( valueType ) {
                    case f32:
                        op = F32_NEAREST;
                        break;
                    case f64:
                        op = F64_NEAREST;
                        break;
                    default:
                }
                break;
            case copysign:
                switch( valueType ) {
                    case f32:
                        op = F32_COPYSIGN;
                        break;
                    case f64:
                        op = F64_COPYSIGN;
                        break;
                    default:
                }
                break;

            default:
        }
        if( op == 0 ) {
            throw new Error( valueType + "." + numOp );
        }
        codeStream.writeOpCode( op );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeCast( ValueTypeConvertion cast ) throws IOException {
        int op;
        switch( cast ) {
            case i2l:
                op = I64_EXTEND_I32_S;
                break;
            case i2f:
                op = F32_CONVERT_I32_S;
                break;
            case i2d:
                op = F64_CONVERT_I32_S;
                break;
            case l2i:
                op = I32_WRAP_I64;
                break;
            case l2f:
                op = F32_CONVERT_I64_S;
                break;
            case l2d:
                op = F64_CONVERT_I64_S;
                break;
            case f2i:
                op = I32_TRUNC_SAT_F32_S;
                break;
            case f2l:
                op = I64_TRUNC_SAT_F32_S;
                break;
            case f2d:
                op = F64_PROMOTE_F32;
                break;
            case d2i:
                op = I32_TRUNC_SAT_F64_S;
                break;
            case d2l:
                op = I64_TRUNC_SAT_F64_S;
                break;
            case d2f:
                op = F32_DEMOTE_F64;
                break;
            case i2b:
                op = I32_EXTEND8_S;
                break;
            case i2s:
                op = I32_EXTEND16_S;
                break;
            case f2i_re:
                op = I32_REINTERPRET_F32;
                break;
            case i2f_re:
                op = F32_REINTERPRET_I32;
                break;
            case d2l_re:
                op = I64_REINTERPRET_F64;
                break;
            case l2d_re:
                op = F64_REINTERPRET_I64;
                break;
            default:
                throw new Error( "Unknown cast/type conversion: " + cast );
        }
        codeStream.writeOpCode( op );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeFunctionCall( FunctionName name, String comments ) throws IOException {
        Function func = getFunction( name );
        codeStream.writeOpCode( CALL );
        codeStream.writeVaruint32( func.id );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeVirtualFunctionCall( FunctionName name, AnyType type ) throws IOException {
        callIndirect = true;

        Function func = getFunction( name );
        codeStream.writeOpCode( CALL_INDIRECT );
        codeStream.writeVaruint32( func.type.getCode() );
        codeStream.writeVaruint32( 0 ); // table 0
    }

    /**
     * Get the function object for the name. If not exists then it will be created.
     * 
     * @param name
     *            the function name
     * @return the function object
     */
    @Nonnull
    private Function getFunction( FunctionName name ) {
        String signatureName = name.signatureName;
        Function func = functions.get( signatureName );
        if( func == null ) {
            func = imports.get( signatureName );
            if( func == null ) {
                func = abstracts.get( signatureName );
                if( func == null ) {
                    func = new Function();
                    functions.put( signatureName, func );
                }
            }
        }
        return func;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeBlockCode( @Nonnull WasmBlockOperator op, @Nullable Object data ) throws IOException {
        switch( op ) {
            case RETURN:
                codeStream.writeOpCode( RETURN );
                break;
            case IF:
                codeStream.writeOpCode( IF );
                codeStream.writeRefValueType( (AnyType)data );
                break;
            case ELSE:
                codeStream.writeOpCode( ELSE );
                break;
            case END:
                codeStream.writeOpCode( END );
                break;
            case DROP:
                codeStream.writeOpCode( DROP );
                break;
            case BLOCK:
                codeStream.writeOpCode( BLOCK );
                codeStream.writeRefValueType( data == null ? ValueType.empty : (AnyType)data ); // void; the return type of the block. 
                break;
            case BR:
                codeStream.writeOpCode( BR );
                codeStream.writeVaruint32( (Integer)data );
                break;
            case BR_IF:
                codeStream.writeOpCode( BR_IF );
                codeStream.writeVaruint32( (Integer)data );
                break;
            case BR_TABLE:
                codeStream.writeOpCode( BR_TABLE );
                int[] targets = (int[])data;
                codeStream.writeVaruint32( targets.length - 1 );
                for( int i : targets ) {
                    codeStream.writeVaruint32( i );
                }
                break;
            case BR_ON_NULL:
                codeStream.writeOpCode( BR_ON_NULL );
                codeStream.writeVaruint32( (Integer)data );
                break;
            case LOOP:
                codeStream.writeOpCode( LOOP );
                codeStream.writeValueType( ValueType.empty ); // void; the return type of the loop. currently we does not use it
                break;
            case UNREACHABLE:
                codeStream.writeOpCode( UNREACHABLE );
                break;
            case TRY_TABLE:
                if( options.useEH() ) {
                    codeStream.writeOpCode( TRY_TABLE );
                    codeStream.writeValueType( ValueType.empty );
                    codeStream.writeVaruint32( 1 ); // one catch clause
                    codeStream.write( 0x00 ); // catch (push args on match)
                    codeStream.writeVaruint32( 0 ); // tag index 0
                    codeStream.writeVaruint32( 0 ); // label 0 (branch to end of try_table)
                } else {
                    codeStream.writeOpCode( BLOCK );
                    codeStream.writeValueType( ValueType.empty );
                }
                break;
            case THROW:
                if( options.useEH() ) {
                    codeStream.writeOpCode( THROW );
                    codeStream.writeVaruint32( 0 );             // tag/exception ever 0 because currently there is only one with signature anyref
                } else {
                    codeStream.writeOpCode( UNREACHABLE );
                }
                break;
            case RETHROW:
                if( options.useEH() ) {
                    codeStream.writeOpCode( THROW_REF );
                } else {
                    codeStream.writeOpCode( UNREACHABLE );
                }
                break;
            case MONITOR_ENTER:
            case MONITOR_EXIT:
                codeStream.writeOpCode( DROP );
                break;
            default:
                throw new Error( "Unknown block: " + op );
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeArrayOperator( @Nonnull ArrayOperator op, ArrayType type ) throws IOException {
        int opCode;
        switch(op) {
            case NEW:
                codeStream.writeValueType( type.getNativeArrayType() );
                opCode = ARRAY_NEW_DEFAULT;
                break;
            case GET:
                opCode = ARRAY_GET;
                break;
            case GET_S:
                opCode = ARRAY_GET_S;
                break;
            case GET_U:
                opCode = ARRAY_GET_U;
                break;
            case SET:
                opCode = ARRAY_SET;
                break;
            case LEN:
                codeStream.writeOpCode( ARRAY_LEN ); // without type
                return;
            case NEW_ARRAY:
                opCode = ARRAY_NEW_DEFAULT;
                break;
            case COPY:
                codeStream.writeOpCode( ARRAY_COPY );
                codeStream.writeValueType( type.getNativeArrayType() ); // destination
                codeStream.writeValueType( type.getNativeArrayType() ); // source
                return;
            default:
                throw new Error( "Unknown operator: " + op );
        }
        codeStream.writeOpCode( opCode );
        codeStream.writeValueType( type.getNativeArrayType() );
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeStructOperator( StructOperator op, AnyType type, NamedStorageType fieldName, int idx ) throws IOException {
        int opCode;
        switch(op) {
            case NEW:
                opCode = STRUCT_NEW;
                break;
            case NEW_DEFAULT:
                opCode = STRUCT_NEW_DEFAULT;
                break;
            case GET:
                opCode = STRUCT_GET;
                break;
            case SET:
                opCode = STRUCT_SET;
                break;
            case NULL:
                opCode = REF_NULL;
                type = options.useGC() ? type : ValueType.externref;
                break;
            case CAST:
                opCode = REF_NULL_CAST;
                break;
            default:
                throw new Error( "Unknown operator: " + op );
        }
        codeStream.writeOpCode( opCode );
        if( type != null ) {
            codeStream.writeValueType( type );
        }
        if( idx >= 0 ) {
            codeStream.writeVaruint32( idx );
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void writeMemoryOperator( MemoryOperator memOp, ValueType valueType, int offset, int alignment ) throws IOException {
        int op = 0;
        switch( memOp ) {
            case load:
                switch( valueType ) {
                    case i32:
                        op = I32_LOAD;
                        break;
                    case i64:
                        op = I64_LOAD;
                        break;
                }
                break;
            case load8_u:
                switch( valueType ) {
                    case i32:
                        op = I32_LOAD8_U;
                        break;
                    case i64:
                        op = I64_LOAD8_U;
                        break;
                }
                break;
        }
        if( op == 0 ) {
            throw new Error( valueType + "." + memOp );
        }
        codeStream.writeOpCode( op );
        codeStream.write( alignment ); // 0: 8 Bit; 1: 16 Bit; 2: 32 Bit of the resulting offset
        codeStream.writeVaruint32( offset );
    }
}
