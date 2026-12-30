# Run without a JVM: native and WebAssembly

A generated Fluxtion processor doesn't have to run on a JVM. It can also become a native program or a WebAssembly module.

| Host | Good for | Status |
|---|---|---|
| JVM | Servers, long-running applications and Mongoose | The ordinary route |
| Native program | Command-line tools and short jobs without Java installed at run time | Works with the released tools; an additional build step |
| WebAssembly | Logic in a browser or Node without a server | A public developer example; hosted builds and support for particular edge services are in development |

Test your own components in the host you choose.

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

The tested native executable was about 14 MB. This is an example size, not a general size or speed guarantee.

**Your own graph:** libraries using reflection may need GraalVM reachability metadata. Test the native executable with your own inputs and failure cases, not only the JVM version. Generating a new processor follows the ordinary [generation](../build/compile.md) and [compiler sign-in](../build/sign-in.md) workflow.

## WebAssembly

**Try it without installing anything:** [drive the browser processor](https://fluxtion-playground.dev/fluxtion-wasm/tester), send events and inspect its audit record. Read the [introduction for Java developers](https://fluxtion-playground.dev/wasm-introduction) for background.

Fluxtion generates Java processor code. [TeaVM](https://teavm.org) compiles the application to WebAssembly; a host passes events in and results out. The public example uses JSON at that boundary.

### Build the current example

Use Java 21, Maven, Node with WebAssembly GC, Python 3 and a browser with WebAssembly GC. The example uses runtime **1.2.0**, builder/compiler **1.1.0** and TeaVM **0.14.1**; Node **22.18.0 / 25.9.0** and Chrome **159** were checked.

From a new directory:

```sh
git clone https://github.com/telaminai/fluxtion-wasm.git
cd fluxtion-wasm
mvn -pl examples/hello-current -am verify
python3 -m http.server 8000 --bind 127.0.0.1 --directory examples/hello-current/web
```

Open **http://127.0.0.1:8000**. Send a trade or choose **Run all six examples**. Each result shows the sink, call order and an expandable audit record. Repeating a trade skips the trigger and service; changing it runs both. Quantity **13** deliberately throws: cleanup runs and the next event succeeds.

The [example](https://github.com/telaminai/fluxtion-wasm/tree/2a480f127cae46396a5253ab516044b5e539663c/examples/hello-current) ships its generated processor, so its normal build needs no compiler sign-in. After changing graph wiring, use the example's optional regeneration profile with your [compiler sign-in](../build/sign-in.md), then rebuild.

### What was checked

The build runs [six expected-result cases and a JVM/Node comparison](https://github.com/telaminai/fluxtion-wasm/blob/2a480f127cae46396a5253ab516044b5e539663c/examples/hello-current/test/compare.mjs), including a deliberate failure; the browser was checked with the same inputs. Outputs and audit text match with the application clock fixed; test your own graph in the host you choose.

### Services and host boundaries

Adapt the example's [service reflection metadata](https://github.com/telaminai/fluxtion-wasm/blob/2a480f127cae46396a5253ab516044b5e539663c/examples/hello-current/src/main/java/com/acme/hello/ServiceReflection.java) and its registration when changing service types.

The host supplies threads, file and network I/O, feeds and external services. Libraries with reflection or other JVM dependencies need target-specific integration and tests.
