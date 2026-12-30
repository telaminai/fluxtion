# Run without a JVM: native and WebAssembly

For components supported by the target, a generated Fluxtion processor can run on the JVM, as a native program, or as a WebAssembly module. Test your own components and their outputs in the host you choose.

| Host | Good for | Status |
|---|---|---|
| JVM | Servers, long-running applications and Mongoose | The ordinary route |
| Native program | Command-line tools and short jobs without Java installed at run time | Works with the released tools; an additional build step |
| WebAssembly | Logic in a browser or Node without a server | A public developer example; hosted builds and support for particular edge services are in development |

## Native program

Use Java 21 and Maven to build the Java classes, with GraalVM's `native-image` also on your path. The run below used Oracle GraalVM 25.0.4 on an Apple silicon Mac. The native build is limited to two workers and a 2 GB Java heap.

```sh
git clone --branch v1.2.0-docs.3 https://github.com/telaminai/fluxtion-examples.git
cd fluxtion-examples/getting-started/first-processor
mvn clean package dependency:build-classpath -Dmdep.outputFile=target/runtime.classpath -DincludeScope=runtime
FX_CP="target/classes:$(cat target/runtime.classpath)"
native-image -J-Xmx2g --parallelism=2 --no-fallback -cp "$FX_CP" -o first-processor com.acme.first.Main
./first-processor
```

The example ships its generated processor, so this build does not need compiler sign-in. It uses runtime 1.2.0 and builder 1.1.0. On 30 December 2026, the native program and JVM program printed the same eight lines:

```text
price
risk
position
risk
position
risk
alert 150.0
price
```

The tested native executable was about 14 MB. This is an example size, not a general size or speed guarantee. The check used cached dependencies and a local copy of the tagged repository, with outbound networking disabled; it was not a fresh-download installation test.

**Your own graph:** libraries using reflection may need GraalVM reachability metadata. Test the native executable with your own inputs and failure cases, not only the JVM version. Generating a new processor follows the ordinary [generation](../build/compile.md) and [compiler sign-in](../build/sign-in.md) workflow.

## WebAssembly

**Try it without installing anything:** [drive the browser processor](https://fluxtion-playground.dev/fluxtion-wasm/tester), send events and inspect its audit record. Read the [introduction for Java developers](https://fluxtion-playground.dev/wasm-introduction) for background.

Fluxtion generates Java processor code. [TeaVM](https://teavm.org) compiles the application to WebAssembly; a host passes events in and results out. The public example uses JSON at that boundary.

### Build the public example

Use Java 21, Maven and a Node version with WebAssembly GC. The probes were checked with Node 22.18.0 and 25.9.0.

```sh
git clone https://github.com/telaminai/fluxtion-wasm.git
cd fluxtion-wasm
mvn install
node examples/capabilities/probe/run-probes.mjs
```

The checked source was commit `b589b8a0c42308057d3c0e3f4b97a963d615aca3`. It ships its generated processor and pins runtime and builder 1.0.9; the generated source identifies generator 1.0.49. All 14 probes passed. These commands were repeated from a local copy with cached dependencies and outbound networking disabled.

For a browser host, serve `examples/capabilities/web` over HTTP and open it in a browser with WebAssembly GC. Chrome 159 was checked. The deployed playground module's build version is not recorded; the source repository's version pins do not establish the deployed module's version.

The repository's [older example developer guide](https://github.com/telaminai/fluxtion-wasm/blob/b589b8a0c42308057d3c0e3f4b97a963d615aca3/docs/getting-started.md) describes its host and build setup. Its cloud-key and Node 20 instructions are historical. Use the current [generation](../build/compile.md) and [sign-in](../build/sign-in.md) instructions for a new processor.

### What was checked on the current runtime

On 30 December 2026, one small graph was compared on the JVM, Node 22.18.0 and 25.9.0, and Chrome 159, using runtime 1.2.0, builder 1.1.0 and TeaVM 0.14.1. Six inputs included a repeated input and a deliberate failure. Calls, outputs, failure cleanup, next-event recovery and the complete audit text matched, with the application clock fixed and setup audit drained. No remaining audit fields were normalised. This is evidence for that graph, not arbitrary Java applications.

### Services and host boundaries

For service injection that needs reflective access, TeaVM may need a `ReflectionSupplier` plus its `META-INF/services/org.teavm.classlib.ReflectionSupplier` entry. In the service-using test, omitting it caused a `dereferencing a null pointer` trap. Adapt the public [supplier example](https://github.com/telaminai/fluxtion-wasm/blob/b589b8a0c42308057d3c0e3f4b97a963d615aca3/examples/capabilities/src/main/java/com/telamin/fluxtion/wasm/cap/generated/CapabilitiesProcessorReflectionSupplier.java) and [registration](https://github.com/telaminai/fluxtion-wasm/blob/b589b8a0c42308057d3c0e3f4b97a963d615aca3/examples/capabilities/src/main/resources/META-INF/services/org.teavm.classlib.ReflectionSupplier) to your graph's class names and method descriptors.

The processor does not bring Mongoose feeds, connections or thread management into the browser. Its host supplies inputs and carries out supported effects. File access, network access, reflection and other library requirements need target-specific integration and tests. A working Node or browser example does not establish compatibility with every edge platform.
