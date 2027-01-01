# Embed in an application

<div class="example-page"></div>

<p class="lead">Let your Java application own a generated processor's lifecycle and deliver its events.</p>

How is it kept alive after a restart? See [Deployment and resilience](deployment-and-resilience.md).

## Run the complete host

From the [v1.2.0-docs.3 examples checkout](https://github.com/telaminai/fluxtion-examples/tree/v1.2.0-docs.3), with Java 21 and Maven:

```sh
mvn -pl compiler/embedding-host -am clean package
mvn -pl compiler/embedding-host exec:java -Dexec.mainClass=com.acme.embedding.EmbeddingMain
```

It prints `Processed DEMO`. The generated processor and matching saved fingerprint ship with the project, so this unchanged build needs no compiler sign-in.

<!-- public-code:lifecycle-host -->

The [complete module](https://github.com/telaminai/fluxtion-examples/tree/v1.2.0-docs.3/compiler/embedding-host) contains the node, graph, generated class and test. `EmbeddingTest` checks the exact callback sequence `init`, `start`, `onEvent:DEMO`, `stop`, `tearDown`, once each, and the single output line. The nested `finally` blocks ensure teardown is attempted after the inner work, including a failing stop; initialization itself is outside those blocks.

## Connect it to your application

Deliver calls serially. The processor does not create a delivery queue or take ownership of external threads. Install a binary audit sink before `init()`, and set a test clock after it; see [initialisation](../rules/extensions.md#lifecycle-reference). Your application owns input sources, output connections and closure of its resources.

Package the runtime and application dependencies. Keep generation in the build; use the module's `-Pregen` profile and [compiler sign-in](../build/sign-in.md) when a graph change requires new generated code. [Generate and reuse](../build/compile.md) explains its staged build.

For more than one input type, buffering and host-action failures, see [deliver events](events.md). For managed feeds and threads, use [Mongoose](mongoose.md). The [host checklist](../reference/limits.md#embedding-checklist) covers shutdown, partial state and retry decisions.

To wake an idle processor on its owner thread, use the [scheduled-timer example](timers.md). It includes a Java host, virtual-time tests and an application cancellation policy.

## Versions and evidence

This is the published runtime **1.2.0** / compiler **1.1.0** example. Its [recorded checks](../test/evidence.md#complete-projects) are collected with the other examples. It demonstrates serial lifecycle ownership, not a complete queued or concurrent host.
