# Add Fluxtion to an existing Maven project

<p class="lead">Keep your application's build and add the stages that generate, compile and test its processor.</p>

For a first working project, run [Your first processor](../start/first-processor.md). Its standalone POM uses a simple two-build regeneration sequence; keep that distinction when adopting the staged build below. For a staged build with checked reuse and regeneration, use the public `fluxtion-examples` **v1.2.0** [root POM](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0/pom.xml) and [AOT module POM](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0/compiler/aot-compiler/pom.xml) together. [Generate and reuse](compile.md) gives its commands and recorded checks.

## What changes in an existing project

1. Add the public repository and the [matching dependency set](../reference/versions.md#current-documentation-baseline). Keep builder/compiler dependencies in the build; the generated application needs the runtime and your component dependencies.
2. Put node classes and a `FluxtionGraphBuilder` in named packages. Select your own generated package and processor class name.
3. Transfer the AOT example's complete stage order: clear staging, compile model classes, check reuse or generate into staging, compile generated code and hosts, then promote the generated artifacts. Change package, builder and host names consistently. A lone `scan` goal is not this pipeline.
4. Keep the generated source, graph resources and matching request stamp together. The unchanged ensure build reuses them; a changed graph or forced generation needs [compiler sign-in](sign-in.md).
5. Test an unchanged build, one graph change and a failed test before relying on your adaptation. Promotion precedes tests, so inspect or restore generated changes after a failure. Clean after class or package renames.

The staged examples use `-Pregen`; the downloadable Java scaffold uses `-Pgenerate-fluxtion`. The standalone first processor instead detects a changed graph automatically and needs two package builds. Keep the commands and configuration from the project you chose. `-DskipFluxtion` bypasses generation checking and cannot make an old processor implement a changed graph.

The [Maven stage reference](../maintainers/docs.md#maven-stage-order) explains why the order matters. [Embedding](../run/embedding.md) shows how the application creates and drives a generated processor.
