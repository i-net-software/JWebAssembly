# JWebAssembly

[![Build with Java 8](https://github.com/i-net-software/JWebAssembly/actions/workflows/build8.yml/badge.svg)](https://github.com/i-net-software/JWebAssembly/actions/workflows/build8.yml)
[![Build with Java 11](https://github.com/i-net-software/JWebAssembly/actions/workflows/build11.yml/badge.svg)](https://github.com/i-net-software/JWebAssembly/actions/workflows/build11.yml)
[![Build with Java 17](https://github.com/i-net-software/JWebAssembly/actions/workflows/build17.yml/badge.svg)](https://github.com/i-net-software/JWebAssembly/actions/workflows/build17.yml)
[![Build with Java 21](https://github.com/i-net-software/JWebAssembly/actions/workflows/build21.yml/badge.svg)](https://github.com/i-net-software/JWebAssembly/actions/workflows/build21.yml)
[![Build with Java 25](https://github.com/i-net-software/JWebAssembly/actions/workflows/build25.yml/badge.svg)](https://github.com/i-net-software/JWebAssembly/actions/workflows/build25.yml)
[![License](https://img.shields.io/github/license/i-net-software/jwebassembly.svg)](https://github.com/i-net-software/jwebassembly/blob/master/LICENSE.txt)
[![Coverage Status](https://coveralls.io/repos/github/i-net-software/JWebAssembly/badge.svg?branch=master)](https://coveralls.io/github/i-net-software/JWebAssembly?branch=master)
[![Maven](https://img.shields.io/maven-central/v/de.inetsoftware/jwebassembly-compiler.svg)](https://mvnrepository.com/artifact/de.inetsoftware/jwebassembly-compiler)
[![JitPack](https://jitpack.io/v/i-net-software/jwebassembly.svg)](https://jitpack.io/#i-net-software/jwebassembly/master-SNAPSHOT)


JWebAssembly is a Java bytecode to [WebAssembly](https://webassembly.org/) compiler. It uses Java class files as input. That means it can compile any language that compiles to Java bytecode, like Clojure, Groovy, JRuby, Jython, Kotlin and Scala.
As output it generates the binary format (.wasm file) or the text format (.wat file). The target is to run Java natively in the browser with WebAssembly.

The difference to similar projects is that not a complete VM with GC and memory management should be ported. It's more like a 1:1 conversion. The generated WebAssembly code is similar in size to the original Java class files.

## Contribution
[Contributions](https://github.com/i-net-software/JWebAssembly/blob/master/CONTRIBUTING.md) are very welcome. This large project will not work without [contributions](https://github.com/i-net-software/JWebAssembly/blob/master/CONTRIBUTING.md).

## Documentation
The [documentation](https://github.com/i-net-software/JWebAssembly/wiki) can be found in the [wiki](https://github.com/i-net-software/JWebAssembly/wiki).

For a current Gradle setup and common `wasm` task options, see [Build with Gradle](docs/gradle.md).

## Roadmap
The compiler is feature complete for milestone 1. Please test it and report bugs if the compiled code does not have the same behavior as Java.

The trunk version already implements large parts of milestone 3: WebAssembly GC and exception handling, which are part of the final WebAssembly 3.0 standard, as well as support for Java 11, Java 17, Java 21 and Java 25 bytecode.

### Version 1.0 (Milestone 1)

#### Desired Features

* [x] Java byte code parser
* [x] test framework
* [x] Public API of the Compiler see [class JWebAssembly](src/de/inetsoftware/jwebassembly/JWebAssembly.java)
* [x] [Gradle Plugin](https://github.com/i-net-software/JWebAssembly-Gradle)
* [x] [Emulator](https://github.com/i-net-software/JWebAssembly/wiki/Debugging)
* [x] Binary format file writer and Text format file writer
* [x] Support for native methods [#2](https://github.com/i-net-software/JWebAssembly/issues/2)
* [x] Memory Management - with a polyfill on JavaScript side (default)
* [x] invoke static method calls
* [x] invoke instance method calls
* [x] invoke interface method calls
* [x] invoke dynamic method calls (lambdas)
* [x] invoke default method calls
* [x] String support
* [x] Simple Class object support
* [x] static constructors
* [x] Enum support
* [x] Optimizer - Optimize the WASM output of a single method after transpiling before writing to output
* [x] Hello World sample [(live)](https://i-net-software.github.io/JWebAssembly/samples/HelloWorld/HelloWorld.html), [(source code)](https://github.com/i-net-software/JWebAssembly/blob/master/docs/samples/HelloWorld/HelloWorld.java)
* [x] Collection framework compile

### Version 2.0 (Milestone 2)

#### Desired Features

* [ ] Full featured [library for accessing the DOM](https://github.com/i-net-software/JWebAssembly-API/tree/master/src/de/inetsoftware/jwebassembly/web).
* [ ] Embedding of Resources (properties, images, etc.)

### Version 3.0 (Milestone 3)

#### Desired Features

* [x] Exception handling with WebAssembly 3.0 (`try_table`, `exnref`) - compiler property `wasm.use_eh`
* [x] Memory Management with built-in WebAssembly GC without JavaScript polyfill - compiler property `wasm.use_gc`
* [x] Java 11 bytecode (e.g. `StringConcatFactory`, `VarHandle`)
* [x] Java 17 bytecode (e.g. records, sealed classes, switch expressions)
* [x] Java 21 bytecode (e.g. pattern matching for switch, record patterns)
* [x] Java 25 bytecode (e.g. unnamed variables and patterns, flexible constructor bodies)
* [ ] Multiple threads
* [ ] Reflection
* [ ] More optimizations like tail calls, removing of asserts, inlining of functions, etc.

#### Status of Required WebAssembly Features

GC and exception handling are optional and must be enabled with a compiler property. All used features are part of the final WebAssembly standard (GC and exception handling since WebAssembly 3.0) and are supported by current browsers (Chrome, Edge, Firefox, Safari, Opera, ...) and Node.js without any flags. If you want to know the status of your current browser then look at the [feature status](https://webassembly.org/features/).

| Feature                                    | Usage                     |
| ------------------------------------------ | ------------------------- |
| [Non-trapping float-to-int conversions][1] | always                    |
| [Reference types][2]                       | always                    |
| [Garbage collection][3]                    | with `wasm.use_gc=true`   |
| [Exception handling][4]                    | with `wasm.use_eh=true`   |

The tests run with Node.js, the nightly SpiderMonkey shell, [wabt.js](https://github.com/AssemblyScript/wabt.js/) and [wat2wasm](https://github.com/WebAssembly/wabt), each with and without GC.

## Required Java Version
The JWebAssembly compiler requires Java SE 8 or higher. It is tested with Java 8, Java 11, Java 17, Java 21 and Java 25 on [GitHub Actions](https://github.com/i-net-software/JWebAssembly/actions).

## Usage

The annotations and the DOM wrapper API are part of the separate library [JWebAssembly-API](https://github.com/i-net-software/JWebAssembly-API) (`de.inetsoftware:jwebassembly-api`).

### Exporting functions
To export a Java function to make it accessible from JavaScript, you must add the annotation `de.inetsoftware.jwebassembly.api.annotation.Export`.

```java
import de.inetsoftware.jwebassembly.api.annotation.Export;

@Export
public static int add( int a, int b ) {
    return a + b;
}
```

### Importing functions
To import a JavaScript function to make it accessible from Java, you must add the annotation `de.inetsoftware.jwebassembly.api.annotation.Import`.
The method can be declared native or can have a Java implementation which will be ignored on compiling.

```java
import de.inetsoftware.jwebassembly.api.annotation.Import;

@Import( module = "global.Math", name = "max" )
static int max( int a, int b) {
    return Math.max( a, b );
}
```

### Hello world sample in the browser with the DOM wrapper API
```java
@Export
public static void main() {
    Document document = Window.document();
    HTMLElement div = document.createElement("div");
    Text text = document.createTextNode("Hello World, this text come from WebAssembly."); 
    div.appendChild( text );
    document.body().appendChild( div );
}
```

### Compiler properties
The output of the compiler can be controlled with properties via `JWebAssembly.setProperty( key, value )` or the Gradle plugin.

| Property        | Default | Description |
| --------------- | ------- | ----------- |
| `DebugNames`    | false   | Add debug names to the output. |
| `SourceMapBase` |         | Relative path between the final wasm file location and the source files for the source map, e.g. `../../src/main/java/`. |
| `wasm.use_gc`   | false   | Use the GC instructions of WebAssembly (structs and arrays) instead of the GC of the JavaScript host. |
| `wasm.use_eh`   | false   | Use the exception handling instructions of WebAssembly instead of an `unreachable` instruction. |
| `IgnoreNative`  | false   | Replace all referenced native methods without a replacement in a library with a stub that throws an exception at runtime. |

### Java Limits
If you use it in the browser then only things can work that also work in the browser sandbox. This means file access or sockets will never work. Another problem are native parts of the Java VM. If there are no replacements via pure Java or JavaScript import then it will not work. [Contributions](https://github.com/i-net-software/JWebAssembly/blob/master/CONTRIBUTING.md) are welcome.

### Alternatives
* [TeaVM](https://github.com/konsoletyper/teavm)
* [CheerpJ](https://leaningtech.com/cheerpj/)
* [J2CL / J2Wasm](https://github.com/google/j2cl)

## For Tool Developer

If you want to develop some tools like plugins for a build system or an IDE, then you need to
* include the full contents of the packages [de.inetsoftware.jwebassembly](https://github.com/i-net-software/JWebAssembly/tree/master/src/de/inetsoftware/jwebassembly) and [de.inetsoftware.classparser](https://github.com/i-net-software/JWebAssembly/tree/master/src/de/inetsoftware/classparser) and its subpackages.
* create an instance of [de.inetsoftware.jwebassembly.JWebAssembly](https://github.com/i-net-software/JWebAssembly/blob/master/src/de/inetsoftware/jwebassembly/JWebAssembly.java) class and use its API.

[1]: https://github.com/WebAssembly/nontrapping-float-to-int-conversions
[2]: https://github.com/WebAssembly/reference-types
[3]: https://github.com/WebAssembly/gc
[4]: https://github.com/WebAssembly/exception-handling
