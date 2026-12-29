# Add Fluxtion to an existing Maven project

<p class="lead">Start with the first processor's working Maven configuration, then adapt its graph and host to your application.</p>

Use Java 21 and Maven. The complete configuration below comes from the [compiled first processor](../start/first-processor.md): runtime **1.2.0**, builder **1.1.0** with `provided` scope, and Maven plugin **1.3.5**. For an existing POM, merge the repositories, plugin repositories, dependencies and build plugins into their corresponding sections. The [current BOM](../reference/versions.md#current-documentation-baseline) can supply the dependency versions; the Maven plugin keeps its own version.

## Complete Maven configuration {#complete-generation-plugin-block}

<span id="what-changes-in-an-existing-project"></span>

Run [the first processor](../start/first-processor.md) unchanged before adapting it. This simple configuration starts with its generated Java already present for the first compile; use the [staged configuration](compile.md#staged-build) when the host depends on classes that still need to be generated.

<!-- public-code:first-pom -->

[View the same POM in the versioned example](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.1/getting-started/first-processor/pom.xml).

## Declare a builder

The `scan` goal discovers compiled `FluxtionGraphBuilder` implementations. This is `src/main/java/com/acme/first/Graph.java` from the same checked example; its [Price, Position, Risk and Alert classes](../start/first-processor.md#read-the-complete-files) are ordinary application components:

<!-- public-code:first-graph -->

Keep graph definitions and node types in named packages. The builder chooses the generated package and processor name. Commit these generated files together with the graph and node source:

| File in this example | Purpose |
|---|---|
| `src/main/java/com/acme/first/generated/RiskProcessor.java` | Generated processor source |
| `src/main/resources/com/acme/first/generated/RiskProcessor.graphml` | Graph resource |
| `src/main/resources/com/acme/first/generated/RiskProcessor.fluxtion-request.json` | Saved fingerprint, also called the request stamp |

For another processor, these names become `<Processor>.java`, `<Processor>.graphml` and `<Processor>.fluxtion-request.json` in its generated package. Keep all three in version control; do not ignore the generated package. Other recreated resources and the `.fluxtion-reused` marker are not the request stamp. [Generate and reuse](compile.md#saved-fingerprint) explains the reuse check.

## Why this project needs two builds after generation {#maven-stage-order}

| Maven phase | What happens with this plugin block |
|---|---|
| `compile` | Compile the current Java, including any previously generated processor |
| `process-classes` | Scan the compiled graph; reuse matching generated files or generate changed ones |
| `test` and `package` | Test and package the classes compiled earlier in this build |

!!! warning "A successful first build can package the old processor"
    After a graph change, this POM generates new Java **after compilation**. The same build can report success, pass a test against the old processor and package its old classes. Do not run or ship that jar. Compile the generated source in a second clean build, or use the staged configuration below.

An unchanged processor builds normally with `mvn clean package`. After changing the graph:

```sh
mvn fluxtion:login
mvn -DskipTests package
mvn clean package
```

Approve the browser sign-in, and review the generated changes and test results. Commit the changed graph and generated files together once the second build and application tests pass. Follow the [first processor's changed-limit exercise](../start/first-processor.md#change-the-configured-limit) for a concrete change and expected result. This POM has no `regen` or `generate-fluxtion` profile.

## Stop CI before publishing stale classes

CI should build a reviewed, committed generated processor. Run this guard before uploading or deploying its jar. It rejects changed, staged or new generated source, graph resources and request stamps. Adapt the package paths to include **every** generated processor in your project:

```sh
set -eu
mvn clean package
fluxtion_java=src/main/java/com/acme/first/generated
fluxtion_graphs=':(glob)src/main/resources/com/acme/first/generated/**/*.graphml'
fluxtion_stamps=':(glob)src/main/resources/com/acme/first/generated/**/*.fluxtion-request.json'
git diff --exit-code HEAD -- "$fluxtion_java" "$fluxtion_graphs" "$fluxtion_stamps"
test -z "$(git ls-files --others --exclude-standard -- "$fluxtion_java" "$fluxtion_graphs" "$fluxtion_stamps")"
```

The guard deliberately checks the committed generation artifacts, not temporary reuse markers or recreated copies. Do not ignore new files matching those paths: Git's untracked-file check follows ignore rules. A failure means regenerate and review locally, run the second clean build and application tests, then commit the results and retry CI. Do not automatically commit generation changes inside the release job.

In the **29 December 2026** local generation check with compiler **1.1.0**, runtime **1.2.0** and plugin **1.3.5**, changing the configured limit from 100 to 200 made the first build succeed and its original test pass. The processor source changed to 200; the generated-file guard returned **1**, which fails the CI step. That check exercised Maven's phases with a local generator, without compiler sign-in or a hosted generation request.

Choose the [staged configuration](compile.md#staged-build) if your pipeline must generate and compile the changed processor before testing and packaging in a single Maven invocation. Transfer that whole configuration; adding its profile name to the POM above does not create its stages.

## Check the adaptation

Check an unchanged build, a graph change and a failed application test. Clean after renaming a class or package, and inspect the generated source and packaged contents. `-DskipFluxtion` skips the check; it cannot make an old processor implement a changed graph. [Embedding](../run/embedding.md) shows how the application creates and drives a generated processor.
