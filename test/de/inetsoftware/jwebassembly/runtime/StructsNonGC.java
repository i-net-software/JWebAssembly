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
package de.inetsoftware.jwebassembly.runtime;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

import org.junit.ClassRule;
import org.junit.runners.Parameterized.Parameters;

import de.inetsoftware.jwebassembly.ScriptEngine;
import de.inetsoftware.jwebassembly.WasmRule;
import de.inetsoftware.jwebassembly.api.annotation.Export;
import de.inetsoftware.jwebassembly.web.DOMString;
import de.inetsoftware.jwebassembly.web.JSObject;

@SuppressWarnings( { "javadoc", "null", "rawtypes", "cast", "boxing" } )
public class StructsNonGC extends AbstractBaseTest {

    @ClassRule
    public static WasmRule rule = new WasmRule( TestClass.class, Abc.class );

    public StructsNonGC( ScriptEngine script, String method, Object[] params ) {
        super( rule, script, method, params );
    }

    @Parameters( name = "{0}-{1}" )
    public static Collection<Object[]> data() {
        ArrayList<Object[]> list = new ArrayList<>();
        ScriptEngine[] engines = ScriptEngine.testEngines();
        for( ScriptEngine script : engines ) {
            addParam( list, script, "isNull" );
            addParam( list, script, "isNotNull" );
            addParam( list, script, "isSame" );
            addParam( list, script, "isNotSame" );
            addParam( list, script, "nullInTenary" );
            addParam( list, script, "simple" );
            addParam( list, script, "callSuperMethod" );
            addParam( list, script, "callVirtualMethod" );
            addParam( list, script, "useGlobalObject" );
            addParam( list, script, "multipleAssign" );
            addParam( list, script, "getDefaultValue" );
            addParam( list, script, "callAbstractMethod" );
            addParam( list, script, "instanceof1" );
            addParam( list, script, "instanceof2" );
            addParam( list, script, "instanceof3" );
            addParam( list, script, "instanceof4" );
            addParam( list, script, "cast1" );
            addParam( list, script, "cast2" );
            addParam( list, script, "objectClassName" );
            addParam( list, script, "integerClassName" );
            addParam( list, script, "classClassName" );
            addParam( list, script, "classConst" );
            addParam( list, script, "intClassName" );
            addParam( list, script, "getComponentType" );
            addParam( list, script, "branchWithObjectResult" );
            addParam( list, script, "callParameterFromCondition" );
            addParam( list, script, "lambda0" );
            addParam( list, script, "lambda1" );
            addParam( list, script, "lambda2" );
            addParam( list, script, "lambda3" );
            addParam( list, script, "lambdaWithInstanceAccess" );
            addParam( list, script, "lambdaInsideTryCatch" );
            addParam( list, script, "lambdaCastParameter" );
            addParam( list, script, "methodRefBoxing" );
            addParam( list, script, "methodRefVirtual" );
            addParam( list, script, "methodRefInterface" );
            addParam( list, script, "methodRefConstructor" );
            addParam( list, script, "methodRefWidening" );
            addParam( list, script, "methodRefVarargs" );
            addParam( list, script, "lambdaMarkerInterface" );
            addParam( list, script, "lambdaBridge" );
            addParam( list, script, "lambdaBridgeParameter" );
            if( isLambdaBridgeSupported() ) {
                addParam( list, script, "lambdaBridgeMerged" );
            }
            addParam( list, script, "simpleName_Object" );
            addParam( list, script, "simpleName_Anonymous" );
            addParam( list, script, "simpleName_Array" );
            addParam( list, script, "simpleName_InnerClass" );
            addParam( list, script, "simpleName_LocalClass" );
            addParam( list, script, "canonicalName_Object" );
            addParam( list, script, "canonicalName_Anonymous" );
            addParam( list, script, "canonicalName_Array" );
            addParam( list, script, "canonicalName_InnerClass" );
            addParam( list, script, "canonicalName_LocalClass" );
            addParam( list, script, "canonicalName_Primitive" );
            addParam( list, script, "isPrimitive_int" );
            addParam( list, script, "isPrimitive_Object" );
            addParam( list, script, "cloneObject" );
            addParam( list, script, "classIsInstance" );
            addParam( list, script, "classIsAssignableFrom" );
            addParam( list, script, "classIsAssignableFromArray" );
            addParam( list, script, "instanceOfArrayInterface" );
            addParam( list, script, "instanceOfArraySuperInterface" );
            addParam( list, script, "instanceOfArrayOfArray" );
            addParam( list, script, "instanceOfArrayJdk" );
            addParam( list, script, "castArrayInterface" );
            addParam( list, script, "classIsInterface" );
            addParam( list, script, "classForName" );
            addParam( list, script, "classForNameArray" );
        }
        rule.setTestParameters( list );
        return list;
    }

    /**
     * The Eclipse compiler does not pass the bridge of lambdaBridgeMerged() to the LambdaMetafactory, then already the
     * Java reference fails with an AbstractMethodError. javac creates the bridge.
     *
     * @return true, if the Java code works
     */
    private static boolean isLambdaBridgeSupported() {
        try {
            TestClass.lambdaBridgeMerged();
            return true;
        } catch( AbstractMethodError ex ) {
            return false;
        }
    }

    static class TestClass {

        @Export
        static boolean isNull() {
            Object val = null;
            return val == null;
        }

        @Export
        static boolean isNotNull() {
            Object val = null;
            return val != null;
        }

        @Export
        static boolean isSame() {
            Object val1 = null;
            Object val2 = null;
            return val1 == val2;
        }

        @Export
        static boolean isNotSame() {
            Object val1 = null;
            Object val2 = null;
            return val1 != val2;
        }

        @Export
        static boolean nullInTenary() {
            Abc2 abc = new Abc2();
            abc.abc = abc != null ? null : null;
            return abc.abc == null;
        }

        @Export
        static int simple() {
            Abc val = new Abc2();
            val.a = 63;
            return val.a;
        }

        /**
         * Call a method that is declared in the super class of the instance 
         */
        @Export
        static int callSuperMethod() {
            Abc2 val = new Abc2();
            val.foo();
            return val.a;
        }

        /**
         * Call an overridden method
         */
        @Export
        static int callVirtualMethod() {
            Abc val = new Abc2();
            val.bar();
            return val.a;
        }

        /**
         * Access a object in a global/static variable.
         */
        static Abc2 valGlobal;
        @Export
        static int useGlobalObject() {
            valGlobal = new Abc2();
            valGlobal.foo();
            return valGlobal.a;
        }

        /**
         * Assign multiple with a field. There are complex stack operation
         */
        @Export
        static int multipleAssign() {
            Abc2 val = new Abc2();
            for( int i = 0; i < 1_000; i++ ) {
                val = val.abc = new Abc2();
                val.a = i;
            }
            return val.a;
        }

        @Export
        static int getDefaultValue() {
            Abc2 val = new Abc2();
            return val.getDefault();
        }

        @Export
        static int callAbstractMethod() {
            Ab val = new Abc2();
            return val.abstractBar();
        }

        @Export
        static boolean instanceof1() {
            Object obj = new Object();
            return obj instanceof Integer;
        }

        @Export
        static boolean instanceof2() {
            Object obj = new Object();
            return obj instanceof Object;
        }

        @Export
        static boolean instanceof3() {
            Object obj = new LinkedList();
            return obj instanceof List;
        }

        @Export
        static boolean instanceof4() {
            Object obj = null;
            return obj instanceof List;
        }

        @Export
        static int cast1() {
            Object obj = new Integer(42);
            Integer val = (Integer)obj;
            return val.intValue();
        }

        @Export
        static Integer cast2() {
            Object obj = null;
            Integer val = (Integer)obj;
            return val;
        }

        @Export
        static DOMString objectClassName() {
            Object obj = new Object();
            Class clazz = obj.getClass();
            return JSObject.domString( clazz.getName() );
        }

        @Export
        static DOMString integerClassName() {
            Object obj = new Integer(42);
            Class clazz = obj.getClass();
            return JSObject.domString( clazz.getName() );
        }

        @Export
        static DOMString classClassName() {
            Object obj = new Object();
            Class clazz = obj.getClass().getClass();
            return JSObject.domString( clazz.getName() );
        }

        @Export
        static DOMString classConst() {
            Class clazz = Float.class;
            return JSObject.domString( clazz.getName() );
        }

        /**
         * Shallow copy of a Cloneable object with fields of different types and from the super class.
         */
        @Export
        static int cloneObject() throws CloneNotSupportedException {
            CloneablePoint point = new CloneablePoint();
            point.x = 3;
            point.y = 4L;
            point.z = 5;
            CloneablePoint copy = point.clone();
            copy.x = 42;
            return point.x * 1000 + copy.x * 10 + (int)copy.y + copy.z + (point != copy ? 1000_000 : 0); // 1003429
        }

        @Export
        static DOMString intClassName() {
            Class<?> clazz = int.class; // Integer.TYPE;
            return JSObject.domString( clazz.getName() );
        }

        @Export
        static DOMString simpleName_Object() {
            Object obj = new Object();
            Class clazz = obj.getClass();
            return JSObject.domString( clazz.getSimpleName() );
        }

        @Export
        static DOMString simpleName_Anonymous() {
            Object obj = new Object() {};
            Class clazz = obj.getClass();
            return JSObject.domString( clazz.getSimpleName() );
        }

        @Export
        static DOMString simpleName_Array() {
            Object obj = new Object[0];
            Class clazz = obj.getClass();
            return JSObject.domString( clazz.getSimpleName() );
        }

        @Export
        static DOMString simpleName_InnerClass() {
            Class clazz = TestClass.class;
            return JSObject.domString( clazz.getSimpleName() );
        }

        @Export
        static DOMString simpleName_LocalClass() {
            class Foobar {}
            Object obj = new Foobar();
            Class clazz = obj.getClass();
            return JSObject.domString( clazz.getSimpleName() );
        }

        @Export
        static DOMString canonicalName_Object() {
            Object obj = new Object();
            Class clazz = obj.getClass();
            return JSObject.domString( String.valueOf( clazz.getCanonicalName() ) );
        }

        /** an anonymous class has no canonical name */
        @Export
        static DOMString canonicalName_Anonymous() {
            Object obj = new Object() {};
            Class clazz = obj.getClass();
            return JSObject.domString( String.valueOf( clazz.getCanonicalName() ) );
        }

        @Export
        static DOMString canonicalName_Array() {
            Object obj = new Object[0];
            Class clazz = obj.getClass();
            return JSObject.domString( String.valueOf( clazz.getCanonicalName() ) );
        }

        @Export
        static DOMString canonicalName_InnerClass() {
            Class clazz = TestClass.class;
            return JSObject.domString( String.valueOf( clazz.getCanonicalName() ) );
        }

        /** a local class has no canonical name */
        @Export
        static DOMString canonicalName_LocalClass() {
            class Foobar {}
            Object obj = new Foobar();
            Class clazz = obj.getClass();
            return JSObject.domString( String.valueOf( clazz.getCanonicalName() ) );
        }

        @Export
        static DOMString canonicalName_Primitive() {
            Class<?> clazz = int.class;
            return JSObject.domString( String.valueOf( clazz.getCanonicalName() ) );
        }

        @Export
        static boolean getComponentType() {
            Class<?> clazz = byte.class;
            clazz = clazz.getComponentType();
            return clazz == null;
        }

        @Export
        static int branchWithObjectResult() {
            Integer val1 = 42;
            Integer val2 = 7;
            Integer val = val1 == val2 ? val1 : val2;
            return val;
        }

        /**
         * To find the instruction that push the object of the method call we need to consider an IF THEN ELSE when analyzing the stack. 
         */
        @Export
        static int callParameterFromCondition() {
            Abc abc = new Abc();
            return abc.add( 42, abc == null ? 7 : 13 );
        }

        @Export
        static int lambda0() {
            IntSupplier val = () -> 42;
            return val.getAsInt();
        }

        @Export
        static int lambda1() {
            IntUnaryOperator val = (x) -> x;
            return val.applyAsInt( 13 );
        }

        @Export
        static int lambda2() {
            int v1 = 42;
            IntUnaryOperator val = (x) -> x + v1;
            return val.applyAsInt( 13 );
        }

        @Export
        static double lambda3() {
            int v1 = 42;
            int v2 = 7;
            DoubleUnaryOperator val = (x) -> x * v2 + v1;
            return val.applyAsDouble( 13 );
        }

        @Export
        public static int lambdaWithInstanceAccess() {
            TestClass test = new TestClass();
            return test.lambdaWithInstanceAccessImpl();
        }
        private int field;
        private int lambdaWithInstanceAccessImpl() {
            field = 13;
            IntSupplier val = () -> field;
            return val.getAsInt();
        }

        @Export
        public static int lambdaInsideTryCatch() {
            int result = 17;
            int field = 13;
            try {
                IntSupplier val = () -> field;
                result = val.getAsInt();
            } catch( Throwable ex ) {
                result = 42;
            }
            return result;
        }

        /** The parameter of the interface method is Object and must be cast to Integer */
        @Export
        static int lambdaCastParameter() {
            Function<Integer, Integer> func = (x) -> x + 1;
            return func.apply( 41 );
        }

        /** Unboxing of the parameter and boxing of the return value */
        @Export
        static int methodRefBoxing() {
            Function<Integer, Integer> func = TestClass::twice;
            return func.apply( 21 );
        }

        private static int twice( int value ) {
            return 2 * value;
        }

        /** Method reference to a virtual method, the receiver is the first parameter */
        @Export
        static int methodRefVirtual() {
            ToIntFunction<Integer> func = Integer::intValue;
            return func.applyAsInt( 42 );
        }

        /** Method reference to an interface method, the boolean return value must be dropped */
        @Export
        static int methodRefInterface() {
            List<Integer> list = new ArrayList<>();
            BiConsumer<List<Integer>, Integer> add = List::add;
            add.accept( list, 5 );
            add.accept( list, 7 );
            Consumer<Integer> boundAdd = list::add;
            boundAdd.accept( 9 );
            return list.size() * 100 + list.get( 2 );
        }

        /** Method reference to a constructor */
        @Export
        static int methodRefConstructor() {
            Supplier<TestClass> supplier = TestClass::new;
            TestClass test = supplier.get();
            test.field = 5;
            return test.field;
        }

        /** Widening of the int return value to double */
        @Export
        static double methodRefWidening() {
            DoubleSupplier supplier = TestClass::fortyTwo;
            return supplier.getAsDouble();
        }

        private static int fortyTwo() {
            return 42;
        }

        /** Method reference to a varargs method, javac creates a synthetic lambda method for the varargs array */
        @Export
        static int methodRefVarargs() {
            Function<Integer, List<Integer>> one = Arrays::asList;
            BiFunction<Integer, Integer, List<Integer>> two = Arrays::asList;
            return one.apply( 5 ).size() * 10 + two.apply( 6, 7 ).size() + two.apply( 6, 7 ).get( 1 ) * 100;
        }

        /** Lambda of an intersection type, created with altMetafactory and FLAG_MARKERS */
        @Export
        static int lambdaMarkerInterface() {
            IntSupplier supplier = (IntSupplier & LambdaMarker)() -> 3;
            Object obj = supplier;
            return supplier.getAsInt() * 10 + (obj instanceof LambdaMarker ? 1 : 0);
        }

        /** The functional method overrides a method with a more general signature, altMetafactory with FLAG_BRIDGES */
        @Export
        static int lambdaBridge() {
            StringSupplier strings = () -> "abc";
            ObjectSupplier objects = strings;
            return strings.get().length() * 10 + ((String)objects.get()).length();
        }

        /** The functional method overrides a method with a more general parameter type, altMetafactory with FLAG_BRIDGES */
        @Export
        static int lambdaBridgeParameter() {
            StringConsumer strings = value -> value.length();
            GenericConsumer<String> generic = strings;
            return strings.accept( "abc" ) * 10 + generic.accept( "de" );
        }

        /** The functional method is inherited from 2 interfaces with different return types, only altMetafactory bridges it */
        @Export
        static int lambdaBridgeMerged() {
            MergedSupplier merged = () -> "abcd";
            ObjectSupplier objects = merged;
            PlainStringSupplier chars = merged;
            return merged.get().length() * 100 + ((String)objects.get()).length() * 10 + chars.get().length();
        }

        /** every bit is the result of a check */
        private static int bits( boolean... checks ) {
            int result = 1;
            for( boolean check : checks ) {
                result = result * 2 + (check ? 1 : 0);
            }
            return result;
        }

        @Export
        static int classIsInstance() {
            Object abc = new Abc();
            Runnable lambda = () -> {};
            return bits( Abc.class.isInstance( abc ), Ab.class.isInstance( abc ), TestDefault.class.isInstance( abc ), Object.class.isInstance( abc ), //
                         String.class.isInstance( abc ), Abc.class.isInstance( null ), Abc.class.isInstance( "" ), //
                         Runnable.class.isInstance( lambda ), Runnable.class.isInstance( abc ), //
                         int[].class.isInstance( new int[1] ), int.class.isInstance( Integer.valueOf( 1 ) ) );
        }

        @Export
        static int classIsAssignableFrom() {
            return bits( Ab.class.isAssignableFrom( Abc.class ), Abc.class.isAssignableFrom( Ab.class ), Abc.class.isAssignableFrom( Abc.class ), //
                         TestDefault.class.isAssignableFrom( Abc.class ), Object.class.isAssignableFrom( TestDefault.class ), //
                         TestDefault.class.isAssignableFrom( Object.class ), Object.class.isAssignableFrom( int.class ), //
                         int.class.isAssignableFrom( int.class ), long.class.isAssignableFrom( int.class ), //
                         GenericConsumer.class.isAssignableFrom( StringConsumer.class ), StringConsumer.class.isAssignableFrom( GenericConsumer.class ) );
        }

        @Export
        static int classIsAssignableFromArray() {
            return bits( Object.class.isAssignableFrom( int[].class ), Object[].class.isAssignableFrom( Abc[].class ), Ab[].class.isAssignableFrom( Abc[].class ), //
                         Abc[].class.isAssignableFrom( Ab[].class ), Object[].class.isAssignableFrom( int[].class ), Object[].class.isAssignableFrom( int[][].class ), //
                         Cloneable.class.isAssignableFrom( int[].class ), java.io.Serializable.class.isAssignableFrom( Abc[].class ), //
                         TestDefault.class.isAssignableFrom( Abc[].class ) );
        }

        /** arrays are covariant, also for the interfaces of the component */
        @Export
        static int instanceOfArrayInterface() {
            Object array = new Abc2[1];
            Object interfaces = new TestDefault[1];
            Object objects = new Object[1];
            return bits( array instanceof TestDefault[], array instanceof Ab[], array instanceof Runnable[], //
                         interfaces instanceof TestDefault[], interfaces instanceof Object[], interfaces instanceof Abc[], //
                         objects instanceof TestDefault[], TestDefault[].class.isInstance( array ), //
                         TestDefault[].class.isAssignableFrom( Abc[].class ), TestDefault[].class.isAssignableFrom( Ab[].class ) );
        }

        /** the component is an interface or implements an interface that extends other interfaces */
        @Export
        static int instanceOfArraySuperInterface() {
            Object array = new StringConsumer[1];
            Object consumers = new GenericConsumer[1];
            Object enums = new Level[1];
            return bits( array instanceof GenericConsumer[], consumers instanceof StringConsumer[], consumers instanceof GenericConsumer[], //
                         enums instanceof TestDefault[], enums instanceof Comparable[], enums instanceof Enum[], enums instanceof Runnable[] );
        }

        /** every array implements Cloneable and Serializable, also as component */
        @Export
        static int instanceOfArrayOfArray() {
            Object array = new Abc[1][1];
            Object ints = new int[1][1];
            return bits( array instanceof TestDefault[][], array instanceof TestDefault[], array instanceof Object[][], array instanceof Cloneable[], //
                         array instanceof java.io.Serializable[], array instanceof Cloneable[][], ints instanceof Cloneable[], //
                         ints instanceof java.io.Serializable[], ints instanceof Object[][], ints instanceof Cloneable, ints instanceof Cloneable[][] );
        }

        @Export
        static int instanceOfArrayJdk() {
            Object strings = new String[1];
            Object numbers = new Integer[1];
            return bits( strings instanceof CharSequence[], strings instanceof Comparable[], strings instanceof java.io.Serializable[], strings instanceof Number[], //
                         numbers instanceof CharSequence[], numbers instanceof Comparable[], numbers instanceof java.io.Serializable[], numbers instanceof Number[] );
        }

        @Export
        static int castArrayInterface() {
            Object array = new Abc[] { new Abc(), new Abc2(), null };
            TestDefault[] cast = (TestDefault[])array;
            TestDefault[] clone = cast.clone();
            Object[] nested = new Abc2[][] { { new Abc2(), new Abc2() } };
            TestDefault[][] nestedCast = (TestDefault[][])nested;
            Cloneable[] cloneables = (Cloneable[])nested;
            return cast[0].getDefault() * 1000 + clone[1].getDefault() * 100 + nestedCast[0].length * 10 + cloneables.length;
        }

        @Export
        static int classIsInterface() {
            return bits( Runnable.class.isInterface(), TestDefault.class.isInterface(), Object.class.isInterface(), Ab.class.isInterface(), Abc.class.isInterface(), //
                         int.class.isInterface(), void.class.isInterface(), int[].class.isInterface(), Runnable[].class.isInterface() );
        }

        @Export
        static int classForName() throws ClassNotFoundException {
            // the class must be part of the module, the name in the string is not enough
            Class<?> clazz = Abc.class;
            return bits( Class.forName( "de.inetsoftware.jwebassembly.runtime.StructsNonGC$Abc" ) == clazz, //
                         Class.forName( clazz.getName(), true, TestClass.class.getClassLoader() ) == clazz, //
                         Class.forName( "java.lang.Object" ) == Object.class );
        }

        @Export
        static int classForNameArray() throws ClassNotFoundException {
            Object[] arrays = { new int[1], new Abc[1], new int[1][1] };
            return bits( Class.forName( "[I" ) == arrays[0].getClass(), //
                         Class.forName( "[Lde.inetsoftware.jwebassembly.runtime.StructsNonGC$Abc;" ) == arrays[1].getClass(), //
                         Class.forName( "[[I" ) == arrays[2].getClass() );
        }

        @Export
        static boolean isPrimitive_int() {
            return int.class.isPrimitive();
        }

        @Export
        static boolean isPrimitive_Object() {
            return Object.class.isPrimitive();
        }
    }

    interface TestDefault {
        default int getDefault() {
            return 7;
        }
    }

    enum Level implements TestDefault {
        low
    }

    static abstract class Ab {
        abstract int abstractBar();
    }

    static class Abc extends Ab implements TestDefault {
        int  a;

        long b;
        
        final void foo() {
            a = 1;
        }

        void bar() {
            a = 2;
        }

        @Override
        int abstractBar() {
            return 2;
        }

        int add( int a, int b ) {
            return a + b;
        }
    }

    /**
     * An abstract Cloneable class, with GC the synthetic clone function must not have a branch for it.
     */
    static abstract class CloneableBase implements Cloneable {
        short z;
    }

    static class CloneablePoint extends CloneableBase implements Cloneable {
        int  x;

        long y;

        @Override
        protected CloneablePoint clone() throws CloneNotSupportedException {
            return (CloneablePoint)super.clone();
        }
    }

    static class Abc2 extends Abc {
        Abc2  abc;

        @Override
        void bar() {
            a = 3;
        }

        @Override
        int abstractBar() {
            return 3;
        }
    }

    /** a marker interface for a lambda of an intersection type */
    interface LambdaMarker {
    }

    interface ObjectSupplier {
        Object get();
    }

    /** overrides the functional method with a more specific return type, the lambda needs a bridge */
    interface StringSupplier extends ObjectSupplier {
        @Override
        String get();
    }

    interface GenericConsumer<T> {
        int accept( T value );
    }

    /** overrides the functional method with a more specific parameter type, the lambda needs a bridge */
    interface StringConsumer extends GenericConsumer<String> {
        @Override
        int accept( String value );
    }

    interface PlainStringSupplier {
        String get();
    }

    /**
     * Inherits get() with 2 return types without own declaration. javac creates no bridge in the interface, only the
     * LambdaMetafactory with FLAG_BRIDGES.
     */
    interface MergedSupplier extends ObjectSupplier, PlainStringSupplier {
    }
}
