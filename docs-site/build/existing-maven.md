# Add Fluxtion to an existing Maven project

<p class="lead">Use the example project's complete Maven build as a working base, then move its generation stages into your project.</p>

From the public `fluxtion-examples` **v1.2.0** checkout, with JDK 21 and Maven 3.9+:

```sh
mvn -pl compiler/aot-compiler -am clean package
```

## What you see

The build reuses the committed `PriceLadderProcessor`, compiles it and its Java host, then runs four `PriceExampleTest` checks. The ordinary build needs no compiler sign-in. A fresh Maven cache downloads dependencies.

Use both the [root POM](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0/pom.xml) and the [AOT module POM](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0/compiler/aot-compiler/pom.xml). The root owns repository URLs, BOM **1.1.0**, plugin **1.3.5** and shared plugin versions. The module owns staged compilation, generation and promotion. Copy those units together; change the generated package, builder and host names for your application.

## Run the generated application

<!-- checked-run:embed -->

It prints two price ladders: the output applies a skew of 10 and keeps four levels. [Embedding](../run/embedding.md) shows the host code.

## Regenerate after a graph change

[Sign in to the compiler](sign-in.md), then use this example's regeneration profile:

```sh
mvn -pl compiler/aot-compiler -am -Pregen clean package
```

The example's profile is called `regen`. The downloadable Java starter calls its equivalent `generate-fluxtion`; use the profile from the project you chose.

## Good to know

- A lone `scan` goal is not the build pipeline: compile the model, stage generation, compile generated code and hosts, then promote. See [stage order](../maintainers/docs.md#maven-stage-order).
- Promotion precedes tests: inspect or restore changed generated source after a test failure. Clean after class/package renames to remove stale artifacts.
- Keep the request stamp and matching generated resources together when relying on [reuse](compile.md); test both an unchanged build and a graph change in your adapted project.
