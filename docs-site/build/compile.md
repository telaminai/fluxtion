# Generate and reuse a processor

<p class="lead">Build a committed generated processor, then regenerate it when your graph changes.</p>

In the public `fluxtion-examples` **v1.2.0** checkout, with JDK 21 and Maven 3.9+:

```sh
mvn -pl compiler/aot-compiler -am clean package
```

## What you see

The build reuses the committed `PriceLadderProcessor`, compiles the application and runs four output/effect/harness checks. An unchanged ensure build compares the current generation request with its stamp and needs no compiler sign-in.

## Regenerate a changed graph

After [compiler sign-in](sign-in.md):

```sh
mvn -pl compiler/aot-compiler -am -Pregen clean package
```

The model goes to the hosted compiler, generated Java comes back, and Maven compiles it. Review the generated source, graph resources and test results together. The downloadable Java starter uses the profile name `generate-fluxtion`; use your project's own POM and instructions.

## Run the compiled application

<!-- checked-run:embed -->

The application prints the two price ladders described in [embedding](../run/embedding.md). Generated dispatch runs with the runtime and application dependencies; it makes no compiler-service call.

## Good to know

- Interpreted and DSL builds also use the model-service boundary; see [what compilation sends](sign-in.md#what-compilation-sends).
- `-DskipFluxtion` skips the generation check; it does not generate a processor for a changed graph. See [reuse and artifact ownership](../reference/versions.md#generation-reference).
- Keep public node types, named packages, generated sources/resources and request stamps together; [Maven integration](existing-maven.md) owns the build stages.
- Reuse checks inputs to generation; your tests check behaviour. [R13](../rules/index.md#r13) scopes the supported execution comparisons.
