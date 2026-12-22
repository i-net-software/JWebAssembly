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
package de.inetsoftware.jwebassembly.module;

import static de.inetsoftware.jwebassembly.module.WasmCodeBuilder.CLASS_INIT;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import de.inetsoftware.classparser.ClassFile;
import de.inetsoftware.classparser.Code;
import de.inetsoftware.classparser.ConstantClass;
import de.inetsoftware.classparser.MethodInfo;
import de.inetsoftware.jwebassembly.JWebAssembly;
import de.inetsoftware.jwebassembly.WasmException;
import de.inetsoftware.jwebassembly.javascript.JavaScriptWriter;
import de.inetsoftware.jwebassembly.module.TypeManager.StructType;
import de.inetsoftware.jwebassembly.module.nativecode.ReplacementForEnums;
import de.inetsoftware.jwebassembly.wasm.AnyType;
import de.inetsoftware.jwebassembly.wasm.FunctionType;
import de.inetsoftware.jwebassembly.wasm.ValueType;
import de.inetsoftware.jwebassembly.wasm.ValueTypeParser;
import de.inetsoftware.jwebassembly.watparser.WatParser;

/**
 * Generate the WebAssembly output.
 * 
 * @author Volker Berlin
 */
public class ModuleGenerator {

    private static final String JAVA_STRING    = "Ljava/lang/String;";

    private static final String DOM_STRING     = "Lde/inetsoftware/jwebassembly/web/DOMString;";

    /** convert a JavaScript string to a Java String, see createStringExportWrapper() */
    private static final String TO_JAVA_STRING = "de/inetsoftware/jwebassembly/web/JSObject.toJavaString(Lde/inetsoftware/jwebassembly/web/JSValue;)Ljava/lang/String;";

    /** convert a Java String to a JavaScript string, see createStringExportWrapper() */
    private static final String TO_DOM_STRING  = "de/inetsoftware/jwebassembly/web/JSObject.toDomString(Ljava/lang/String;)Lde/inetsoftware/jwebassembly/web/DOMString;";

    private static final int JAVA_VERSION;
    static {
        String version = System.getProperty( "java.version" );
        if( version.startsWith( "1." ) ) {
            version = version.substring( 2 );
        }
        JAVA_VERSION = Integer.parseInt( version.split( "\\D", 2 )[0] );
    }

    private final ModuleWriter              writer;

    private final JavaScriptWriter          javaScript;

    @Nonnull
    private final ClassFileLoader           classFileLoader;

    private final JavaMethodWasmCodeBuilder javaCodeBuilder;

    private final WatParser                 watParser;

    /**
     * Synthetic functions with WAT code which was empty on scanning, for example because the static code with the
     * target of a VarHandle was not scanned yet.
     */
    private final List<SyntheticFunctionName> pendingSynthetics = new ArrayList<>();

    private String                          sourceFile;

    private String                          className;

    private String                          methodName;

    private final FunctionManager           functions;

    private final TypeManager               types;

    private final StringManager             strings;

    private final CodeOptimizer             optimizer;

    private final StaticCodeBuilder         staticCodeBuilder;

    private final HashSet<String>           exportNames = new HashSet<>();

    /**
     * Create a new generator.
     * 
     * @param writer
     *            the target writer
     * @param target
     *            the target for the module data
     * @param libraries
     *            libraries 
     */
    public ModuleGenerator( @Nonnull ModuleWriter writer, WasmTarget target, @Nonnull List<URL> libraries ) {
        this.watParser = new WatParser();
        this.javaCodeBuilder = new JavaMethodWasmCodeBuilder( watParser );
        this.writer = writer;
        this.javaScript = new JavaScriptWriter( target );
        this.classFileLoader = new ClassFileLoader( new URLClassLoader( libraries.toArray( new URL[libraries.size()] ) ) );
        WasmOptions options = writer.options;
        functions = options.functions;
        types = options.types;
        strings = options.strings;
        optimizer = options.optimizer;
        javaCodeBuilder.init( options, classFileLoader );
        ((WasmCodeBuilder)watParser).init( options, classFileLoader );
        types.init( classFileLoader, writer );
        staticCodeBuilder = new StaticCodeBuilder( writer.options, classFileLoader, javaCodeBuilder );

        scanLibraries( libraries );

        //register some synthetic functions
        types.getTypeTableMemoryOffsetFunctionName();
        types.getTypeCountFunctionName();
    }

    /**
     * Scan the libraries for annotated methods
     * 
     * @param libraries
     *            libraries
     */
    private void scanLibraries( @Nonnull List<URL> libraries ) {
        // search for replacement methods in the libraries
        for( URL url : libraries ) {
            try {
                File file = new File(url.toURI());
                if( file.isDirectory() ) {
                    for( Iterator<Path> iterator = Files.walk( file.toPath() ).iterator(); iterator.hasNext(); ) {
                        Path path = iterator.next();
                        if( path.toString().endsWith( ".class" ) ) {
                            ClassFile classFile = new ClassFile( new BufferedInputStream( Files.newInputStream( path ) ) );
                            prepare( classFile );
                        }
                    }
                }
            } catch( Exception e ) {
                e.printStackTrace();
            }

            try (ZipInputStream input = new ZipInputStream( url.openStream() )) {
                do {
                    ZipEntry entry = input.getNextEntry();
                    if( entry == null ) {
                        break;
                    }
                    if( entry.getName().endsWith( ".class" ) ) {
                        try {
                            ClassFile classFile = new ClassFile( new BufferedInputStream( input ) {
                                @Override
                                public void close() {
                                } // does not close the zip stream
                            } );
                            prepare( classFile );
                        } catch( Throwable th ) {
                            JWebAssembly.LOGGER.log( Level.SEVERE, "Parsing error with " + entry.getName() + " in " + url, th );
                        }
                    }
                } while( true );
            } catch( IOException e ) {
                e.printStackTrace();
            }
        }
    }

    /**
     * Prepare the content of the class.
     * 
     * @param classFile
     *            the class file
     * @throws WasmException
     *             if some Java code can't converted
     * @throws IOException
     *             if any I/O error occur
     */
    public void prepare( @Nonnull ClassFile classFile ) throws IOException {
        classFileLoader.cache( classFile );
        // check if this class replace another class
        Map<String,Object> annotationValues;
        if( (annotationValues = classFile.getAnnotation( JWebAssembly.REPLACE_ANNOTATION )) != null ) {
            String signatureName = (String)annotationValues.get( "value" );
            if( signatureName != null && isConditionMatch( annotationValues ) ) {
                classFileLoader.replace( signatureName, classFile );
            }
        }

        // check if this class extends another class with partial code
        if( (annotationValues = classFile.getAnnotation( JWebAssembly.PARTIAL_ANNOTATION )) != null ) {
            String signatureName = (String)annotationValues.get( "value" );
            if( signatureName != null && isConditionMatch( annotationValues ) ) {
                classFileLoader.partial( signatureName, classFile );
            }
        }


        iterateMethods( classFile, m -> prepareMethod( m ) );
    }

    /**
     * Get the next function that should be scanned. If there is no more function then the pending synthetic functions
     * are scanned again because the scan of other functions can provide the missing information for its code.
     *
     * @return the next function or null if all is scanned
     */
    @Nullable
    private FunctionName nextScanLater() {
        FunctionName next = functions.nextScannLater();
        while( next == null && rescanPendingSynthetics() ) {
            next = functions.nextScannLater();
        }
        return next;
    }

    /**
     * Scan the synthetic functions again whose WAT code was empty on the last scan. The code can need further
     * functions, for example the imports for struct access in the non-GC mode.
     *
     * @return true, if the code of any function is now available
     */
    private boolean rescanPendingSynthetics() {
        boolean found = false;
        for( Iterator<SyntheticFunctionName> it = pendingSynthetics.iterator(); it.hasNext(); ) {
            SyntheticFunctionName synth = it.next();
            className = synth.className;
            methodName = synth.methodName;
            if( !synth.getCodeBuilder( watParser ).getInstructions().isEmpty() ) {
                it.remove();
                found = true;
            }
        }
        return found;
    }

    /**
     * Scan all needed methods/functions in a loop. If the scan find more needed content then the loop continue.
     *
     * @throws IOException
     *             if any I/O error occur
     */
    private void scanFunctions() throws IOException {
        FunctionName next;
        NEXT:
        while( (next = nextScanLater()) != null ) {
            className = next.className;
            methodName = next.methodName;
            JWebAssembly.LOGGER.fine( "scan " + next.signatureName );
            if( !(next instanceof SyntheticFunctionName) && CloneFunctionName.SIGNATURE_NAME.equals( next.signatureName ) ) {
                // Object.clone() with GC, JavaScript can not clone a WebAssembly GC object, the compiler creates the code for all types
                CloneFunctionName clone = new CloneFunctionName( types );
                functions.markAsNeededAndReplaceIfExists( clone );
                next = clone;
            }
            if( !(next instanceof SyntheticFunctionName) && NewObjectArrayFunctionName.SIGNATURE_NAME.equals( next.signatureName ) ) {
                // Array.newInstance() with an object component, the compiler creates the code for all array types
                NewObjectArrayFunctionName newArray = new NewObjectArrayFunctionName( types );
                functions.markAsNeededAndReplaceIfExists( newArray );
                next = newArray;
            }
            if( !(next instanceof SyntheticFunctionName) && EnumConstantsFunctionName.SIGNATURE_NAME.equals( next.signatureName ) ) {
                // Class.getEnumConstants(), the compiler creates the code for all enum types
                EnumConstantsFunctionName enumConstants = new EnumConstantsFunctionName( types, classFileLoader, functions );
                functions.markAsNeededAndReplaceIfExists( enumConstants );
                next = enumConstants;
            }
            if( !(next instanceof SyntheticFunctionName) && SuperClassFunctionName.SIGNATURE_NAME.equals( next.signatureName ) ) {
                // Class.getSuperclass(), the compiler creates the code for all types
                SuperClassFunctionName superClass = new SuperClassFunctionName( types, classFileLoader );
                functions.markAsNeededAndReplaceIfExists( superClass );
                next = superClass;
            }
            if( !(next instanceof SyntheticFunctionName) && StringManager.OFFSET_SIGNATURE_NAME.equals( next.signatureName ) ) {
                // used from StringTable.stringConstant(), this is also called for class names without any string constant in the code
                SyntheticFunctionName offsetFunction = strings.createOffsetFunction();
                functions.markAsNeededAndReplaceIfExists( offsetFunction );
                next = offsetFunction;
            }
            if( next instanceof SyntheticFunctionName ) {
                SyntheticFunctionName synth = (SyntheticFunctionName)next;
                if( synth.hasWasmCode() ) {
                    if( synth.getCodeBuilder( watParser ).getInstructions().isEmpty() ) {
                        pendingSynthetics.add( synth );
                    }
                } else {
                    functions.markAsImport( synth, synth.getAnnotation() );
                }
                functions.markAsScanned( next );
                continue;
            }

            MethodInfo method = null;
            ClassFile classFile = classFileLoader.get( next.className );
            if( classFile != null ) {

                //temporary Hack because the generated Enum.valueOf(String) use Reflection which currently is not supported
                if( classFile.isEnum() && "valueOf".equals( next.methodName ) && next.signature.startsWith( "(Ljava/lang/String;)" ) ) {
                    String replaceForEnums = ReplacementForEnums.class.getName().replace( ".", "/" );
                    // every enum needs its own instance because partial() patches the references to the template class
                    ClassFile file = classFileLoader.getNewInstance( replaceForEnums );
                    classFileLoader.partial( next.className, file );
                    MethodInfo method2 = classFile.getMethod( "valueOf_", next.signature );
                    functions.addReplacement( next, method2 );
                }

                sourceFile = classFile.getSourceFile();
                className = classFile.getThisClass().getName();
                method = classFile.getMethod( next.methodName, next.signature );
            }
            if( method == null ) {
                method = functions.replace( next, null );
            }
            if( method != null ) {
                createInstructions( functions.replace( next, method ) );
                functions.markAsScanned( next );
                if( functions.needThisParameter( next ) ) {
                    types.valueOf( next.className ); // for the case that the type unknown yet
                }
                continue;
            }

            if( classFile == null ) {
                // all extends from object, also arrays
                classFile = classFileLoader.get( "java/lang/Object" );
            }

            // search if there is a super class with the same signature
            ClassFile superClassFile = classFile;
            while( superClassFile != null ) {
                method = superClassFile.getMethod( next.methodName, next.signature );
                if( method != null ) {
                    FunctionName name = new FunctionName( method );
                    functions.markAsNeeded( name, !method.isStatic() );
                    functions.setAlias( next, name );
                    continue NEXT; // we have found a super method
                }
                ConstantClass superClass = superClassFile.getSuperClass();
                superClassFile = superClass == null ? null : classFileLoader.get( superClass.getName() );
            }

            // search if there is a default implementation in an interface
            superClassFile = classFile;
            while( superClassFile != null ) {
                if( scanFunctionInterfaces( superClassFile, next ) ) {
                    continue NEXT; // we have found a super method
                }
                ConstantClass superClass = superClassFile.getSuperClass();
                superClassFile = superClass == null ? null : classFileLoader.get( superClass.getName() );
            }

            throw new WasmException( "Missing function: " + next.signatureName, -1 );
        }
    }

    /**
     * Search if there is a default implementation in an interface for the given method.
     * 
     * @param classFile
     *            the class to scan
     * @param next
     *            the method to scan
     * @return true, if method was found
     * @throws IOException
     *             if any I/O error occur
     */
    private boolean scanFunctionInterfaces( ClassFile classFile, FunctionName next ) throws IOException {
        // first scan direct interfaces
        for( ConstantClass iface : classFile.getInterfaces() ) {
            ClassFile iClassFile = classFileLoader.get( iface.getName() );
            MethodInfo method = iClassFile.getMethod( next.methodName, next.signature );
            if( method != null ) {
                FunctionName name = new FunctionName( method );
                functions.markAsNeeded( name, !method.isStatic() );
                functions.setAlias( next, name );
                return true; // we have found a super method
            }
        }
        // then possible super interfaces
        for( ConstantClass iface : classFile.getInterfaces() ) {
            ClassFile iClassFile = classFileLoader.get( iface.getName() );
            if( scanFunctionInterfaces( iClassFile, next ) ) {
                return true; // we have found a super method
            }
        }
        return false;
    }

    /**
     * Check if the constraints of a Replace or Partial annotation match the current Java version and the GC mode of the
     * compiler.
     * @param annotationValues the annotation values map
     * @return true if the constraints match or no constraints are set
     */
    private boolean isConditionMatch( Map<String, Object> annotationValues ) {
        Object gcObj = annotationValues.get( "gc" ); // the name of the enum constant GcMode
        if( gcObj != null ) {
            switch( gcObj.toString() ) {
                case "GC":
                    if( !writer.options.useGC() ) {
                        return false;
                    }
                    break;
                case "NON_GC":
                    if( writer.options.useGC() ) {
                        return false;
                    }
                    break;
                default:
            }
        }
        Object minObj = annotationValues.get( "minVersion" );
        Object maxObj = annotationValues.get( "maxVersion" );
        if( minObj instanceof Integer ) {
            int minVersion = (Integer)minObj;
            if( minVersion > 0 && JAVA_VERSION < minVersion ) {
                return false;
            }
        }
        if( maxObj instanceof Integer ) {
            int maxVersion = (Integer)maxObj;
            if( maxVersion > 0 && JAVA_VERSION > maxVersion ) {
                return false;
            }
        }
        return true;
    }

    /**
     * Finish the prepare after all classes/methods are prepare. This must be call before we can start with write the
     * first method.
     * @throws IOException
     *             if any I/O error occur
     */
    public void prepareFinish() throws IOException {
        int functCount;
        do {
            scanFunctions();
            functCount = functions.getNeededCount();    // scan the functions can find new needed types or only new needed fields in the known types
            scanForClinit();
            types.scanTypeHierarchy();                  // scan the type hierarchy can find new functions
            markCloneFunctions();
        } while( functCount < functions.getNeededCount() );

        // write only the needed imports to the output
        for( Iterator<FunctionName> iterator = functions.getNeededImports(); iterator.hasNext(); ) {
            FunctionName name = iterator.next();

            functions.markAsWritten( name );
            Function<String, Object> importAnannotation = functions.getImportAnannotation( name );
            String importModule = (String)importAnannotation.apply( "module" );
            if( importModule == null || importModule.isEmpty() ) {
                // use className if module is not set 
                importModule = name.className.substring( name.className.lastIndexOf( '/' ) + 1 );
            }
            String importName = (String)importAnannotation.apply( "name" );
            if( importName == null || importName.isEmpty() ) {
                // use method name as function if not set
                importName = name.methodName;
            }
            writer.prepareImport( name, importModule, importName );
            writeMethodSignature( name, FunctionType.Import, null );
            javaScript.addImport( importModule, importName, importAnannotation );
        }

        // add a start method for the static class constructors
        prepareStartFunction();

        // init/write the function types
        for( Iterator<FunctionName> iterator = functions.getWriteLater(); iterator.hasNext(); ) {
            FunctionName name = iterator.next();
            writeMethodSignature( name, FunctionType.Code, null );
        }

        // register types of abstract and interface methods
        for( Iterator<FunctionName> iterator = functions.getAbstractedFunctions(); iterator.hasNext(); ) {
            FunctionName name = iterator.next();
            writeMethodSignature( name, FunctionType.Abstract, null );
        }

        // scan again if there are new types or new needed fields
        types.scanTypeHierarchy();

        JWebAssembly.LOGGER.fine( "scan finish" );
        writer.prepareFinish();
        types.prepareFinish( writer );
        functions.prepareFinish();
        strings.prepareFinish( writer );
    }

    /**
     * If Object.clone() is used with GC then every array type and every non abstract class that implements Cloneable
     * needs its own copy function. Its function index is written in the type description.
     */
    private void markCloneFunctions() {
        if( !writer.options.useGC() || !functions.isUsed( new FunctionName( CloneFunctionName.SIGNATURE_NAME ) ) ) {
            return;
        }
        for( StructType type : types.getStructTypes() ) {
            if( type.getCloneFunction() == null && CloneFunctionName.needCopyFunction( types, type ) ) {
                CloneTypeFunctionName copy = new CloneTypeFunctionName( types, type );
                functions.markAsNeeded( copy, false );
                type.setCloneFunction( copy );
            }
        }
    }

    /**
     * Scan for needed static constructors. The static code of all classes that used in any form must be executed.
     * 
     * @throws IOException
     *             if any I/O error occur
     */
    private void scanForClinit() throws IOException {
        JWebAssembly.LOGGER.fine( "scan for needed <clinit>" );
        for( Iterator<String> iterator = functions.getUsedClasses(); iterator.hasNext(); ) {
            String className = iterator.next();
            ClassFile classFile = classFileLoader.get( className );
            if( classFile != null ) {
                MethodInfo method = classFile.getMethod( CLASS_INIT, "()V" );
                if( method != null ) {
                    functions.markAsNeeded( new FunctionName( method ), false );
                }
            }
        }
    }

    /**
     * Add a start method for the static class constructors
     * 
     * @throws IOException
     *             if any I/O error occur
     */
    private void prepareStartFunction() throws IOException {
        // add the start function/section only if there are static code
        Iterator<FunctionName> writeLaterClinit = functions.getWriteLaterClinit();
        if( writeLaterClinit.hasNext() ) {
            FunctionName start = staticCodeBuilder.createStartFunction( writeLaterClinit );
            functions.markAsNeeded( start, false );
            writeMethodSignature( start, FunctionType.Start, null );
        }
    }

    /**
     * Finish the code generation.
     * 
     * @throws IOException
     *             if any I/O error occur
     */
    public void finish() throws IOException {
        for( Iterator<FunctionName> it = functions.getWriteLater(); it.hasNext(); ) {
            FunctionName next = it.next();
            sourceFile = null; // clear previous value for the case an IO exception occur
            className = next.className;
            methodName = next.methodName;
            if( next instanceof SyntheticFunctionName ) {
                writeExport( next, next.methodName ); // for example the wrapper of an export with String parameters
                writeMethodImpl( next, ((SyntheticFunctionName)next).getCodeBuilder( watParser ) );
            } else {
                ClassFile classFile = classFileLoader.get( next.className );
                if( classFile == null ) {
                    throw new WasmException( "Missing function: " + next.signatureName, -1 );
                } else {
                    sourceFile = classFile.getSourceFile();
                    className = classFile.getThisClass().getName();
                    MethodInfo method = classFile.getMethod( next.methodName, next.signature );
                    if( method != null ) {
                        try {
                            Map<String, Object> wat = method.getAnnotation( JWebAssembly.TEXTCODE_ANNOTATION  );
                            if( wat != null ) {
                                String signature = (String)wat.get( "signature" );
                                if( signature == null ) {
                                    signature = method.getType();
                                }
                                next = new FunctionName( method, signature );
                            } else {
                                method = functions.replace( next, method );
                            }
                            if( functions.needToWrite( next ) ) {
                                writeMethod( next, method );
                            }
                        } catch (Throwable ex){
                            throw WasmException.create( ex, sourceFile, className, methodName, -1 );
                        }
                    } else {
                        if( functions.needToWrite( next ) ) {
                            throw new WasmException( "Missing function: " + next.signatureName, -1 );
                        }
                    }
                }
            }
        }
        javaScript.finish();
    }

    /**
     * Iterate over all methods of the classFile and run the handler.
     * 
     * @param classFile
     *            the classFile
     * @param handler
     *            the handler
     * @throws WasmException
     *             if some Java code can't converted
     */
    private void iterateMethods( ClassFile classFile, Consumer<MethodInfo> handler ) throws WasmException {
        sourceFile = null; // clear previous value for the case an IO exception occur
        className = null;
        try {
            sourceFile = classFile.getSourceFile();
            className = classFile.getThisClass().getName();
            MethodInfo[] methods = classFile.getMethods();
            for( MethodInfo method : methods ) {
                handler.accept( method );
            }
        } catch( Throwable ioex ) {
            throw WasmException.create( ioex, sourceFile, className, methodName, -1 );
        }
    }

    /**
     * Prepare the method.
     * 
     * @param method
     *            the method
     * @throws WasmException
     *             if some Java code can't converted
     */
    private void prepareMethod( MethodInfo method ) throws WasmException {
        try {
            FunctionName name = new FunctionName( method );
            methodName = name.methodName;
            if( functions.isKnown( name ) ) {
                return;
            }
            Map<String,Object> annotationValues;
            if( (annotationValues = method.getAnnotation( JWebAssembly.REPLACE_ANNOTATION )) != null ) {
                if( isConditionMatch( annotationValues ) ) {
                    functions.needThisParameter( name); // register this class that process the annotation of this replacement function not a second time. iSKnown() returns true now.
                    String signatureName = (String)annotationValues.get( "value" );
                    name = new FunctionName( signatureName );
                    functions.addReplacement( name, method );
                    if( functions.replace( name, null ) == method && method.getAnnotation( JWebAssembly.IMPORT_ANNOTATION ) == null ) {
                        // an explicit replacement has a higher priority as an import of a partial class, for example with a GcMode condition
                        functions.removeImport( name );
                    }
                }
            }
            if( (annotationValues = method.getAnnotation( JWebAssembly.IMPORT_ANNOTATION )) != null ) {
                if( !method.isStatic() ) {
                    throw new WasmException( "Import method must be static: " + name.fullName, -1 );
                }
                MethodInfo replacement = functions.replace( name, null );
                if( replacement != null && replacement != method ) {
                    // the method was already replaced by another method, the replacement has a higher priority
                    return;
                }
                functions.markAsImport( name, annotationValues );
                return;
            }
            if( (annotationValues = method.getAnnotation( JWebAssembly.EXPORT_ANNOTATION )) != null ) {
                if( !method.isStatic() ) {
                    throw new WasmException( "Export method must be static: " + name.fullName, -1 );
                }
                FunctionName wrapper = createStringExportWrapper( name );
                // with String in the signature the wrapper is exported and the method is only called from the wrapper or from Java code
                functions.markAsExport( wrapper != null ? wrapper : name, annotationValues );
                return;
            }
        } catch( Throwable ioex ) {
            throw WasmException.create( ioex, sourceFile, className, methodName, -1 );
        }
    }

    /**
     * Create a wrapper function for an exported function with java/lang/String in the signature. JavaScript can not
     * create or read a Java String object. The wrapper has a DOMString (native JavaScript string) instead of every
     * String and converts the parameters and the return value. The exported function self is still callable from Java
     * code with Java strings. A JavaScript null is converted to a Java null and vice versa.
     *
     * @param name
     *            the exported function
     * @return the wrapper or null if there is no String in the signature
     */
    @Nullable
    private static FunctionName createStringExportWrapper( @Nonnull FunctionName name ) {
        String signature = name.signature;
        if( !signature.contains( JAVA_STRING ) ) {
            return null;
        }
        StringBuilder code = new StringBuilder();
        int end = signature.indexOf( ')' );
        int paramIdx = 0;
        for( int i = 1; i < end; ) {
            int start = i;
            while( signature.charAt( i ) == '[' ) {
                i++;
            }
            if( signature.charAt( i ) == 'L' ) {
                i = signature.indexOf( ';', i );
            }
            i++;
            code.append( "local.get " ).append( paramIdx++ ).append( ' ' );
            if( JAVA_STRING.equals( signature.substring( start, i ) ) ) {
                code.append( "call $" ).append( TO_JAVA_STRING ).append( ' ' );
            }
        }
        code.append( "call $" ).append( name.signatureName ).append( ' ' );
        if( JAVA_STRING.equals( signature.substring( end + 1 ) ) ) {
            code.append( "call $" ).append( TO_DOM_STRING ).append( ' ' );
        }
        code.append( "return" );
        String wrapperSignature = signature.replace( JAVA_STRING, DOM_STRING );
        return new WatCodeSyntheticFunctionName( name.className, name.methodName, wrapperSignature, code.toString(), (AnyType[])null );
    }

    /**
     * Write the content of a method.
     *
     * @param name
     *            the function name that should be written. This can be differ from the value in the MethodInfo
     * @param method
     *            the method
     * @throws WasmException
     *             if some Java code can't converted
     * @throws IOException
     *             if any I/O error occur
     */
    private void writeMethod( FunctionName name, MethodInfo method ) throws WasmException, IOException {
        WasmCodeBuilder codeBuilder = createInstructions( method );
        if( codeBuilder == null ) {
            return;
        }
        writeExport( name, method );
        writeMethodImpl( name, codeBuilder );
    }

    /**
     * Create the instructions in a code builder
     * 
     * @param method
     *            the method to parse
     * @return the CodeBuilder or null if it is an import function
     * @throws IOException
     *             if any I/O error occur
     */
    @Nullable
    private WasmCodeBuilder createInstructions( MethodInfo method ) throws IOException {
        Code code = null;
        try {
            Map<String,Object> annotationValues;
            if( (annotationValues = method.getAnnotation( JWebAssembly.IMPORT_ANNOTATION )) != null ) {
                FunctionName name = new FunctionName( method );
                functions.markAsImport( name, annotationValues );

                // Scan also the types of used imports
                for( Iterator<AnyType> it = new ValueTypeParser( name.signature, types ); it.hasNext(); ) {
                    it.next();
                }
                return null;
            }
            code = method.getCode();
            if( method.getAnnotation( JWebAssembly.TEXTCODE_ANNOTATION ) != null ) {
                Map<String, Object> wat = method.getAnnotation( JWebAssembly.TEXTCODE_ANNOTATION );
                String watCode = (String)wat.get( "value" );
                String signature = (String)wat.get( "signature" );
                if( signature == null ) {
                    signature = method.getType();
                }
                watParser.parse( watCode, method, null, code == null ? -1 : code.getFirstLineNr() );
                return watParser;
            } else if( code != null ) {
                javaCodeBuilder.buildCode( code, method );
                return javaCodeBuilder;
            } else if( method.isAbstract() ) { // abstract methods and interface methods does not have code
                functions.markAsAbstract( new FunctionName( method ) ); // there is nothing to write for an abstract method
                return null;
            } else {
                FunctionName name = new FunctionName( method );

                if( writer.options.ignoreNative() ) {
                    JWebAssembly.LOGGER.severe( "Native method will throw an exception at runtime: " + name.signatureName );
                    WatCodeSyntheticFunctionName nativeStub = new WatCodeSyntheticFunctionName( name.className, name.methodName, name.signature, "unreachable", (AnyType[])null );
                    functions.markAsNeededAndReplaceIfExists( nativeStub );
                    return null;
                }

                throw new WasmException( "Native methods cannot be compiled to WebAssembly: " + name.signatureName +"\nIf you want to use classes with native code, you must use a library that implements these native methods, such as 'de.inetsoftware:jwebassembly-api:+' or implements this native method self.", -1 );
            }
        } catch( Throwable ioex ) {
            int lineNumber = code == null ? -1 : code.getFirstLineNr();
            throw WasmException.create( ioex, sourceFile, className, methodName, lineNumber );
        }
    }

    /**
     * Write the method instruction to the Wasm writer.
     * 
     * @param name
     *            the name of the function
     * @param codeBuilder
     *            the code builder with instructions
     * @throws WasmException
     *             if some Java code can't converted
     * @throws IOException
     *             if an i/O error occur
     */
    private void writeMethodImpl( FunctionName name, WasmCodeBuilder codeBuilder ) throws WasmException, IOException {
        writer.writeMethodStart( name, sourceFile );
        functions.markAsWritten( name );
        if( isThisAsObject( name ) ) {
            codeBuilder.castThisParameter( types.valueOf( "java/lang/Object" ), types.valueOf( name.className ) );
        }
        writeMethodSignature( name, FunctionType.Code, codeBuilder );

        List<WasmInstruction> instructions = codeBuilder.getInstructions();
        optimizer.optimize( instructions );

        int lastJavaSourceLine = -1;
        for( WasmInstruction instruction : instructions ) {
            try {
                // add source-map information
                int javaSourceLine = instruction.getLineNumber();
                if( javaSourceLine >= 0 && javaSourceLine != lastJavaSourceLine ) {
                    writer.markSourceLine( javaSourceLine );
                    lastJavaSourceLine = javaSourceLine;
                }

                switch( instruction.getType() ) {
                    case Block:
                        switch( ((WasmBlockInstruction)instruction).getOperation() ) {
                            case TRY_TABLE:
                            case THROW:
                            case RETHROW:
                                if( writer.options.useEH() ) {
                                    writer.writeException();
                                }
                                break;
                            default:
                        }
                        break;
                    default:
                }

                instruction.writeTo( writer );
            } catch( Throwable th ) {
                throw WasmException.create( th, instruction.getLineNumber() );
            }
        }
        writer.writeMethodFinish();
    }

    /**
     * Look for a Export annotation and if there write an export directive.
     * 
     * @param name
     *            the function name
     * @param method
     *            the method
     * 
     * @throws IOException
     *             if any IOException occur
     */
    private void writeExport( FunctionName name, MethodInfo method ) throws IOException {
        writeExport( name, method.getName() );
    }

    /**
     * Look for a Export annotation and if there write an export directive.
     *
     * @param name
     *            the function name
     * @param defaultExportName
     *            the export name if the annotation does not define a name
     *
     * @throws IOException
     *             if any IOException occur
     */
    private void writeExport( FunctionName name, String defaultExportName ) throws IOException {
        Map<String,Object> export = functions.getExportAnannotation( name );
        if( export != null ) {
            String exportName = (String)export.get( "name" );
            if( exportName == null || exportName.isEmpty() ) {
                exportName = defaultExportName;  // TODO naming conversion rule if no name was set
            }
            JWebAssembly.LOGGER.fine( "Export " + name.fullName + " as '" + exportName + "'" );
            if( !exportNames.add( exportName ) ) {
                throw new WasmException( "Duplicate export name '" + exportName + "' for " + name.fullName + ". Rename the method or use the 'name' attribute of the @Export annotation to create a unique export name.", -1 );
            }
            writer.writeExport( name, exportName );
        }
    }

    /**
     * If the THIS parameter of the function is declared as java/lang/Object. With GC all functions of the same vtable
     * or itable slot must have the same signature, because call_indirect requires an exact match of the function type.
     * An overriding method in a sub class can not declare THIS with its own type. Constructors are never called
     * virtual. Of the synthetic functions only the lambda functions (not static) are used in an itable.
     *
     * @param name
     *            the function name
     * @return true, if THIS is declared as java/lang/Object
     */
    private boolean isThisAsObject( @Nonnull FunctionName name ) {
        if( !writer.options.useGC() || !functions.needThisParameter( name ) || WasmCodeBuilder.CONSTRUCTOR.equals( name.methodName ) ) {
            return false;
        }
        if( name instanceof SyntheticFunctionName ) {
            return !((SyntheticFunctionName)name).istStatic();
        }
        return true;
    }

    /**
     * Write the parameter and return signatures
     * 
     * @param name
     *            the Java signature, typical method.getType();
     * @param funcType
     *            the type of function
     * @param codeBuilder
     *            the calculated variables 
     * @throws IOException
     *             if any I/O error occur
     * @throws WasmException
     *             if some Java code can't converted
     */
    private void writeMethodSignature( @Nonnull FunctionName name, @Nonnull FunctionType funcType, @Nullable WasmCodeBuilder codeBuilder ) throws IOException, WasmException {
        writer.writeMethodParamStart( name, funcType );
        int paramCount = 0;
        if( functions.needThisParameter( name ) ) {
            if( isThisAsObject( name ) ) {
                // the real THIS is a local variable, see castThisParameter()
                writer.writeMethodParam( "param", types.valueOf( "java/lang/Object" ), "thisObject" );
            } else {
                StructType instanceType = types.valueOf( name.className );
                writer.writeMethodParam( "param", instanceType, "this" );
            }
            paramCount++;
        }
        Iterator<AnyType> parser = name.getSignature( types );
        AnyType type;
        for( String kind : new String[] {"param","result"}) {
            while( parser.hasNext() && (type = parser.next()) != null ) {
                String paramName = null;
                if( kind == "param" ) {
                    if( codeBuilder != null ) {
                        paramName = codeBuilder.getLocalName( paramCount );
                    }
                    paramCount++;
                }
                if( type != ValueType.empty ) {
                    writer.writeMethodParam( kind, type, paramName );
                }
            }
        }
        if( codeBuilder != null ) {
            List<AnyType> localTypes = codeBuilder.getLocalTypes( paramCount );
            for( int i = 0; i < localTypes.size(); i++ ) {
                type = localTypes.get( i );
                int idx = paramCount + i;
                String paramName = codeBuilder.getLocalName( idx );
                writer.writeMethodParam( "local", type, paramName );
            }
        }
        writer.writeMethodParamFinish( name );
    }

}
