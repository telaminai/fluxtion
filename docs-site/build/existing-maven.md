# Add Fluxtion to an existing Maven project

<p class="lead">Start with the first processor's working Maven configuration, then adapt its graph and host to your application.</p>

Use Java 21 and Maven. The [first processor's complete POM](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.1/getting-started/first-processor/pom.xml) is the starting point: copy its public repository declarations and dependencies into your project, then add the complete plugin block below inside `<build><plugins>`. It uses runtime **1.2.0**, builder **1.1.0** with `provided` scope, and Maven plugin **1.3.5**. The [current BOM](../reference/versions.md#current-documentation-baseline) can supply the dependency versions; the Maven plugin keeps its own version.

## Complete generation plugin block

<span id="what-changes-in-an-existing-project"></span>

Run [the first processor](../start/first-processor.md) unchanged before adapting it. This simple configuration starts with its generated Java already present for the first compile; use the [staged configuration](compile.md#staged-build) when the host depends on classes that still need to be generated.

<!-- public-code:first-plugin -->

This is copied from the tagged POM. The `scan` goal discovers your compiled `FluxtionGraphBuilder`; keep graph definitions and node types in named packages, and choose a generated package and processor name in that builder. Keep generated Java, graph resources and the saved fingerprint together in version control. [Generate and reuse](compile.md#saved-fingerprint) explains how that fingerprint decides reuse.

## Why this project needs two builds after generation {#maven-stage-order}

| Maven phase | What happens with this plugin block |
|---|---|
| `compile` | Compile the current Java, including any previously generated processor |
| `process-classes` | Scan the compiled graph; reuse matching generated files or generate changed ones |
| `test` and `package` | Test and package the classes compiled earlier in this build |

An unchanged processor builds normally with `mvn clean package`. When the graph changes, generation happens **after compilation**, so compile the new source in a second build before running or shipping it:

```sh
mvn fluxtion:login
mvn -DskipTests package
mvn clean package
```

Approve the browser sign-in, and review the generated changes and test results. Do not run the first build's stale jar. Follow the [first processor's changed-limit exercise](../start/first-processor.md#change-the-configured-limit) for a concrete change and expected result. This POM has no `regen` or `generate-fluxtion` profile.

For a pipeline that compiles generated code within one build, the larger examples have a separate [staged configuration](compile.md#staged-build). Transfer that whole configuration if choosing it; adding its profile name to the plugin block above does not create its stages.

## Check the adaptation

Check an unchanged build, a graph change and a failed application test. Clean after renaming a class or package, and inspect the generated source and packaged contents. `-DskipFluxtion` skips the check; it cannot make an old processor implement a changed graph. [Embedding](../run/embedding.md) shows how the application creates and drives a generated processor.
