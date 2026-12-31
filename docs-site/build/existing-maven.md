# Add Fluxtion to an existing Maven project

<p class="lead">Generate the processor before compiling the application code that uses it.</p>

Use Java 21 and Maven. Both complete configurations below use runtime **1.3.0**, builder **1.2.0** with `provided` scope, and Maven plugin **1.3.5**. In an existing POM, merge the repositories, plugin repositories, dependencies and build plugins into their corresponding sections. The [current BOM](../reference/versions.md#current-documentation-baseline) can supply dependency versions; the Maven plugin keeps its own version.

<span id="what-changes-in-an-existing-project"></span>

## No generated processor yet: use stages {#staged-build}

Use this configuration when your application refers to a processor that still needs to be generated. It compiles the graph first, then generates or reuses the processor and compiles the application in the same Maven invocation. It also handles later graph changes before running tests.

The POM uses the [first processor's authored classes](../start/first-processor.md#read-the-complete-files), including `Graph` and `Main` in `com.acme.first`. Start with **no generated Java, GraphML or saved fingerprint**. [Download this complete POM](../assets/examples/1.3.0/staged-first-processor-pom.xml) or copy it below:

<!-- public-code:current-staged-pom -->

When adapting it, keep the execution order and make these two names match your project:

- Set `generatedPackage` to the package chosen by your graph builder: `com.acme.first.generated` here.
- The first compile excludes `**/*Main.java`; the host compile includes it. Extend **both** patterns to cover every class that refers to the generated processor, such as your service adapters or runners. Graph definitions and their component types must compile without those classes.

To find candidate host classes, search `src/main/java` for your generated package name (for example, `grep -rlF 'com.acme.first.generated' src/main/java`), then review the matches before extending both patterns.

For the first hosted generation, [sign in to the compiler](sign-in.md), then build:

```sh
mvn fluxtion:login
mvn clean package
```

Approve the browser sign-in. Later unchanged builds reuse the committed processor with `mvn clean package`, without sign-in. After a graph change, the same staged build regenerates when signed in; signed out, it stops with FLX-1022. No `regen` profile is required by this POM. Skipping Fluxtion cannot supply a processor that does not exist yet.

| Phase | Result |
|---|---|
| `initialize` | Clear the previous staging directory |
| `process-resources` | Compile graph/component classes, then scan them and write or reuse generated source in staging |
| `compile` | Compile the staged processor, compile the host, then promote generated files into their source/resource locations and compiled resources |
| `test` and `package` | Test the newly compiled behaviour and package it |

Promotion precedes tests. If a test fails, review or restore the generated changes before committing; a failed build must not be released. Keep the generated Java, GraphML and saved fingerprint together, as described below.

The [30 December 2026 check](../test/evidence.md#maven-staged-bootstrap) generated from an empty generated package, passed the unchanged test, and reused the result with the [earlier POM](../assets/examples/staged-first-processor-pom.xml) for runtime 1.2.0 and builder 1.1.0. Changing the limit from 100 to 200 then failed the original test in the **same** Maven invocation: the test saw the new behaviour. Generation in that check used compiler 1.1.0 locally; it did not exercise hosted sign-in.

## Generated Java already present: the smaller POM {#complete-generation-plugin-block}

Use this smaller configuration when the generated Java is already present for the first compile, and your build process follows the two-build procedure after generation described below. [Download this smaller POM](../assets/examples/1.3.0/first-processor-pom.xml). It updates the dependency pair from [Your first processor](../start/first-processor.md). Regenerate with the matching compiler when upgrading.

<!-- public-code:current-first-pom -->

[View the original POM in the versioned example](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.3/getting-started/first-processor/pom.xml).

## Declare a builder

The `scan` goal discovers compiled `FluxtionGraphBuilder` implementations. This is `src/main/java/com/acme/first/Graph.java` from the same checked example; its [Price, Position, Risk and Alert classes](../start/first-processor.md#read-the-complete-files) are ordinary application components:

<!-- public-code:first-graph -->

Keep graph definitions and node types in named packages. The builder chooses the generated package and processor name. Commit these generated files together with the graph and node source:

| File in this example | Purpose |
|---|---|
| `src/main/java/com/acme/first/generated/RiskProcessor.java` | Generated processor source |
| `src/main/resources/com/acme/first/generated/RiskProcessor.graphml` | Graph resource |
| `src/main/resources/com/acme/first/generated/RiskProcessor.fluxtion-request.json` | Saved fingerprint |

For another processor, these names become `<Processor>.java`, `<Processor>.graphml` and `<Processor>.fluxtion-request.json` in its generated package. Keep all three in version control; do not ignore the generated package. Other recreated resources and the `.fluxtion-reused` marker are not the saved fingerprint. [Generate and reuse](compile.md#saved-fingerprint) explains the reuse check.

## Why the smaller POM needs two builds after generation {#maven-stage-order}

| Maven phase | What happens with this plugin block |
|---|---|
| `compile` | Compile the current Java, including any previously generated processor |
| `process-classes` | Scan the compiled graph; reuse matching generated files or generate changed ones |
| `test` and `package` | Test and package the classes compiled earlier in this build |

!!! warning "A successful first build can package the old processor"
    After a graph change, this POM generates new Java **after compilation**. The same build can report success, pass a test against the old processor and package its old classes. Do not run or ship that jar. Compile the generated source in a second clean build, or use the [staged configuration above](#staged-build).

An unchanged processor builds normally with `mvn clean package`. After changing the graph:

```sh
mvn fluxtion:login
mvn -DskipTests package
mvn clean package
```

Approve the browser sign-in, and review the generated changes and test results. Commit the changed graph and generated files together once the second build and application tests pass. Follow the [first processor's changed-limit exercise](../start/first-processor.md#change-the-configured-limit) for a concrete change and expected result. This POM has no `regen` or `generate-fluxtion` profile.

## Stop CI before publishing stale classes

CI should build a reviewed, committed generated processor. Run this guard before uploading or deploying its jar. It rejects changed, staged or new generated source, graph resources and saved fingerprints. Adapt the package paths to include **every** generated processor in your project:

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

Choose the [staged configuration above](#staged-build) to generate and compile the changed processor before testing and packaging in one Maven invocation. Transfer its executions and exclusions together.

## Check the adaptation

Check an unchanged build, a graph change and a failed application test. Clean after renaming a class or package, and inspect the generated source and packaged contents. `-DskipFluxtion` skips the check; it cannot make an old processor implement a changed graph. [Embedding](../run/embedding.md) shows how the application creates and drives a generated processor.
