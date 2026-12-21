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
package de.inetsoftware.jwebassembly.module.nativecode;

import de.inetsoftware.jwebassembly.api.annotation.GcMode;
import de.inetsoftware.jwebassembly.api.annotation.Replace;

/**
 * Replacement for java.lang.Object
 *
 * @author Volker Berlin
 */
public class ReplacementForObject {

    /**
     * Replacement of {@link Object#clone()} with GC. JavaScript can not clone a WebAssembly GC struct.
     *
     * @param obj
     *            the object to clone
     * @return the shallow copy
     * @throws CloneNotSupportedException
     *             if the object is not an array and its class does not implement Cloneable
     */
    @Replace( value = "java/lang/Object.clone()Ljava/lang/Object;", gc = GcMode.GC )
    private static Object clone0( Object obj ) throws CloneNotSupportedException {
        Object clone = cloneGC( obj );
        if( clone == null ) {
            throw new CloneNotSupportedException( obj.getClass().getName() );
        }
        return clone;
    }

    /**
     * Placeholder for a synthetic function. Create a shallow copy of an array or of an object whose class implements
     * Cloneable. The compiler creates the code after the scan phase if all types are known.
     *
     * @param obj
     *            the object to clone
     * @return the copy or null if the object is not cloneable
     * @see de.inetsoftware.jwebassembly.module.CloneFunctionName
     */
    private static native Object cloneGC( Object obj );
}
