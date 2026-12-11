# Build with Gradle

The [JWebAssembly Gradle plugin](https://github.com/i-net-software/JWebAssembly-Gradle) compiles Java sources and produces the WebAssembly output and its JavaScript loader.

## Apply the plugin

The published plugin and compiler release is `0.4`. The API snapshot is currently distributed through JitPack:

```gradle
plugins {
    id 'java'
    id 'de.inetsoftware.jwebassembly' version '0.4'
}

repositories {
    mavenCentral()
    maven { url = uri('https://jitpack.io') }
}

dependencies {
    implementation 'com.github.i-net-software:jwebassembly-api:master-SNAPSHOT'
}

wasm {
    compilerVersion = '0.4'
}
```

The `wasm` task uses the Java source sets and compile classpath. Run it with:

```sh
gradle wasm
```

To use the development compiler instead, set `compilerVersion` to a full JitPack coordinate, for example `com.github.i-net-software:jwebassembly:master-SNAPSHOT`.

## Java version

The compiler itself targets Java 8. Plugin `0.4` was reported to contain class files newer than Java 8, so use JDK 11 or newer for Gradle if you see `UnsupportedClassVersionError` for `WasmPlugin`. The current plugin source declares Java 8 compatibility; use a newer plugin snapshot or build it from source if Java 8 support is required.

## Export a method

Annotate methods that JavaScript should call:

```java
import de.inetsoftware.jwebassembly.api.annotation.Export;

public final class Example {
    @Export
    public static int add(int a, int b) {
        return a + b;
    }
}
```

## Task options

Common `wasm` settings are:

```gradle
wasm {
    // 'Binary' is the default; use 'Text' for a readable .wat file.
    format = 'Text'

    // A compiler release, version range, or full dependency coordinate.
    compilerVersion = '0.4'

    // Include method and parameter names in the output and emit a source map.
    debugNames = true

    // Path prefix used by the browser to locate sources for source maps.
    sourceMapBase = '/src/main/java/'

    // Optional output directory.
    destinationDir = file('build/wasm')
}
```

The task also accepts the archive and source-set related properties inherited from Gradle's `AbstractArchiveTask`. See [`WasmTask.java`](https://github.com/i-net-software/JWebAssembly-Gradle/blob/master/src/de/inetsoftware/jwebassembly/gradle/WasmTask.java) for the complete implementation and the [Gradle wiki page](https://github.com/i-net-software/JWebAssembly/wiki/Build-with-Gradle) for additional examples.
