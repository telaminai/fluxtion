# Embed in an application

<p class="lead">Create a generated processor, initialise it, connect its output, and send it work from your Java application.</p>

This host uses the generated `PriceLadderProcessor` from the public examples:

<!-- checked:embed -->

## What you see

The example prints an input price ladder and its output. Every price increases by 10, four levels remain, and the fifth level is cleared. `PriceExampleTest` checks both complete printed lines.

From the `v1.2.0` examples checkout, build with `mvn clean package`, then:

<!-- checked-run:embed -->

## Use events instead of an exported service

For a graph driven by `onEvent`, the checked `MultipleEventTypes` example sends a string and an integer:

<!-- checked:events -->

<!-- checked-output:events -->

This DSL example builds and initialises its processor; the generated price example calls `init()` explicitly. [Deliver events](events.md) explains buffering as another choice.

## Release the processor

The generated price example finishes with:

<!-- checked:embed-close -->

For nodes with start and stop hooks, use the [lifecycle example](lifecycle.md), which shows `start()`, `stop()` and `tearDown()` together.

## Good to know

- Deliver serially on the owning thread; choose [Mongoose](mongoose.md) when you want a host to manage feeds and threads.
- Install a binary audit sink before `init()`, and set a test clock after it; see [initialisation](../rules/extensions.md#lifecycle-reference).
- Package the runtime and application dependencies; keep generation in the build. See [generation and reuse](../build/compile.md).
- Errors can leave partial state and external effects; the [host checklist](../reference/limits.md#embedding-checklist) covers shutdown, retry and resource ownership.
