# Build with components from other people's jars

<div class="example-page"></div>

<p class="lead">Build a supplier jar, use it from a separate application, then test a new component version.</p>

This example has two real local Maven modules: `com.acme.examples:greeting-component` and the application that depends on it. These are example coordinates, not an external product to download. The supplier exposes a public node with a String handler; it makes no service or network calls.

## Build and run the first version

From the [v1.2.0-docs.3 examples checkout](https://github.com/telaminai/fluxtion-examples/tree/v1.2.0-docs.3), with Java 21 and Maven:

```sh
mvn -f compiler/vendor-components/pom.xml clean package
java --add-opens java.base/jdk.internal.misc=ALL-UNNAMED -jar compiler/vendor-components/application/target/examples-component-application-1.0-SNAPSHOT-jar-with-dependencies.jar
```

The output is `Hello DEMO`. The supplier jar is `supplier/target/greeting-component-1.0-SNAPSHOT.jar`, relative to `compiler/vendor-components`. The application jar includes its runtime dependencies and runs without contacting a compiler.

<!-- public-code:supplier-first -->

The application names the supplier node in its graph:

<!-- public-code:supplier-graph -->

Its host constructs and drives the generated processor:

<!-- public-code:supplier-host -->

## Select the second supplier artifact

```sh
mvn -f compiler/vendor-components/pom.xml -Pcomponent-v2 clean package
java --add-opens java.base/jdk.internal.misc=ALL-UNNAMED -jar compiler/vendor-components/application/target/examples-component-application-1.0-SNAPSHOT-jar-with-dependencies.jar
```

Now the output is `Welcome DEMO`, and the supplier jar is `greeting-component-2.0-SNAPSHOT.jar`. The profile selects another source directory and artifact version; it does not edit a source file.

<!-- public-code:supplier-upgrade -->

Both versions keep the same public node and handler shape. Only the method body changes, so the generated processor and saved fingerprint are reused. `ComponentTest` specifies both expected outputs independently, selected by artifact version. Always use `clean` when switching versions so obsolete classes cannot masquerade as an upgrade. Restore v1 with the first build command.

## Integrate a component of your own

Pin supplier and Fluxtion versions together. Put the supplier jar on both the graph build and runtime classpaths, use its public interfaces and configuration, and inspect the assembled graph for naming conflicts. Keep supplier classes owned by the supplier. A dependency reference declares precedence; activation still follows [R4–R8](../rules/index.md#r4).

A change to the graph requires explicit `-Pregen`, [compiler sign-in](sign-in.md) and potentially one generation. Test compatibility and effects against independent expectations after an upgrade; this method-body example is not a general compatibility guarantee.

If you supply components, document their inputs, units, state, root node, constructors, names and supported versions. Supply small input/output fixtures and meaningful audit values so an integrator can explain a result.

## Versions and evidence

The [complete supplier/application project](https://github.com/telaminai/fluxtion-examples/tree/v1.2.0-docs.3/compiler/vendor-components) uses runtime **1.2.0** and compiler **1.1.0**. The default build selects v1; the [evidence page](../test/evidence.md#complete-projects) records checks of both versions. The example code is [GPL-3.0-only](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.3/LICENSE); apply your own supplier's licence and compatibility terms.
