/*
 * Copyright 2026 Volker Berlin (i-net software)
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
package de.inetsoftware.jwebassembly;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;

/**
 * Load classes that was compiled with the Eclipse compiler (ecj). The class files are saved with the extension ".ecj"
 * in the test folder. That neither javac, Gradle nor Eclipse handle it as class file. The sources are in the folder
 * test-ecj. With this test the byte code is the same if the tests run with Gradle (javac) or in Eclipse.
 */
public class EcjClassLoader extends ClassLoader {

    private static final String EXTENSION = ".ecj";

    /**
     * Create a new instance.
     */
    public EcjClassLoader() {
        super( EcjClassLoader.class.getClassLoader() );
    }

    /**
     * Load a class that was compiled with the Eclipse compiler.
     *
     * @param className
     *            the full qualified name of the class
     * @return the class
     */
    public static Class<?> load( String className ) {
        try {
            return new EcjClassLoader().loadClass( className );
        } catch( ClassNotFoundException ex ) {
            throw new IllegalStateException( ex );
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected Class<?> findClass( String name ) throws ClassNotFoundException {
        String resource = name.replace( '.', '/' ) + EXTENSION;
        try( InputStream input = getParent().getResourceAsStream( resource ) ) {
            if( input == null ) {
                throw new ClassNotFoundException( name );
            }
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while( (count = input.read( buffer )) > 0 ) {
                output.write( buffer, 0, count );
            }
            byte[] bytes = output.toByteArray();
            return defineClass( name, bytes, 0, bytes.length );
        } catch( IOException ex ) {
            throw new ClassNotFoundException( name, ex );
        }
    }

    /**
     * Map the class file of an Eclipse compiled class to its resource. The WasmRule use it to compile the class.
     *
     * {@inheritDoc}
     */
    @Override
    protected URL findResource( String name ) {
        if( name.endsWith( ".class" ) ) {
            return getParent().getResource( name.substring( 0, name.length() - 6 ) + EXTENSION );
        }
        return null;
    }
}
