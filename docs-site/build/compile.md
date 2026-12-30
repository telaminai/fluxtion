# Generate and reuse a processor

<p class="lead">Build a committed generated processor, then regenerate it when your graph changes.</p>

For a first project or an existing application's build, start with [Maven integration](existing-maven.md). The commands below belong to the larger staged AOT example.

## What the saved fingerprint means {#saved-fingerprint}

The plugin keeps a saved fingerprint of the inputs used to generate a processor, called its **request stamp**. An **ensure build** compares the current generation inputs with that record: matching inputs reuse the saved processor; changed inputs need generation or stop with a diagnostic. Keep the generated Java, resources and fingerprint together. This checks whether generation inputs match; application tests check the resulting behaviour.

## Build the staged example

In the public `fluxtion-examples` **v1.2.0** checkout, with JDK 21 and Maven 3.9+:

```sh
mvn -pl compiler/aot-compiler -am clean package
```

## What you see

The build reuses the committed `PriceLadderProcessor`, compiles the application and runs four output/effect/harness checks. An unchanged build reuses the matching processor without compiler sign-in.

## Regenerate a changed graph

After [compiler sign-in](sign-in.md):

```sh
mvn -pl compiler/aot-compiler -am -Pregen clean package
```

The model goes to the hosted compiler, generated Java comes back, and Maven compiles it. Review the generated source, graph resources and test results together. The downloadable Java starter uses the profile name `generate-fluxtion`; use your project's own POM and instructions.

## Run the compiled application

<!-- checked-run:embed -->

The application prints `Input PriceLadder` and `Output PriceLadder`; the [published output test](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0/compiler/aot-compiler/src/test/java/com/telamin/fluxtion/example/compile/aot/PriceExampleTest.java#L18-L24) contains both complete expected lines. Generated dispatch runs with the runtime and application dependencies; it makes no compiler-service call.

## How the staged build differs {#staged-build}

The versioned [AOT module POM](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0/compiler/aot-compiler/pom.xml) and [root POM](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0/pom.xml) work together. Unlike the smaller first-processor POM, this pipeline compiles generated source before completing the same build:

| Stage | Required result |
|---|---|
| `initialize` | Clear previous staging artifacts |
| `process-resources` | Compile model classes, then reuse or generate processor source into staging |
| `compile` | Compile staged source and hosts, then promote the generated package |
| `test` and `package` | Test behaviour and package the application |

For an existing application, [Maven integration provides a complete standalone staged POM](existing-maven.md#staged-build), including the first build without generated classes.

Keep these executions, exclusions and profiles together when adapting this advanced pipeline. Promotion happens before tests, so review or restore generated changes after a failed test. Clean after class or package renames. The `regen` profile belongs to this versioned example; the smaller [first-processor plugin block](existing-maven.md#complete-generation-plugin-block) uses two builds instead.

Check that [configured node values survive generation](../reference/limits.md#preserve-configured-values): inspect the generated Java and test non-default values.

## Good to know

- Interpreted and DSL builds also use the model-service boundary; see [what compilation sends](sign-in.md#what-compilation-sends).
- `-DskipFluxtion` skips the generation check; it does not generate a processor for a changed graph. See [reuse and artifact ownership](../reference/versions.md#generation-reference).
- Keep public node types, named packages, generated sources/resources and saved fingerprints together; [Maven integration](existing-maven.md) owns the build stages.
- Reuse checks inputs to generation; your tests check behaviour. [R13](../rules/index.md#r13) scopes the supported execution comparisons.
