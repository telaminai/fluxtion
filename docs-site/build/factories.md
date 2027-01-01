# Create nodes with factories

<div class="example-page"></div>

<p class="lead">A plain constructor in your graph builder is usually enough to create a node. Use a build-time factory when you want to reuse construction logic selected by injection, with configuration or supporting nodes. Supply live application objects separately at runtime.</p>

| Need | Mechanism |
|---|---|
| Construct a configured graph node | `NodeFactory`, selected by `@Inject` |
| Supply or replace a host-owned object | [`InstanceSupplier` and `injectInstance`](../run/context.md#supply-a-runtime-object) |
| Notify a node when a host service is registered or removed | [Registered services](services.md) |

## Run the factory example

Download the [runtime bindings project](../assets/examples/runtime-bindings-1.3.0.zip), extract it and enter `runtime-bindings/`. With **JDK 21 and Maven**:

<!-- public-code:factory-command -->

The included processor runs without compiler sign-in. Output:

<!-- public-code:factory-output -->

## Select and configure the factory

First, the two ordinary classes the factory will construct. `LabelStyle` holds configuration; `PrefixNode` receives it in its constructor and handles text:

<!-- public-code:factory-style -->

<!-- public-code:factory-node -->

`FactoryLabels` requests a `PrefixNode` from the named factory. `@Config` supplies a string value:

<!-- public-code:factory-consumer -->

The node holds a normal reference to its injected dependency. When `PrefixNode` handles the input and reports a change, `FactoryLabels.updated()` reads its result under the [execution rules](../rules/index.md).

## Create the node and its dependency

The factory reads the configuration map, registers a supporting `LabelStyle` and returns its configured node:

<!-- public-code:factory-implementation -->

Use the object returned by `NodeRegistry`: it may reuse an existing node. In this example, `LabelStyle` holds only a prefix string. `PrefixNode` has a constructor that accepts it, so the generated Java can reconstruct the dependency.

Register the factory when building the graph:

<!-- public-code:factory-registration -->

This is build-time node construction. Running `new FactoryProcessor()` uses the generated construction code; it does not run `PrefixFactory.createNode()` or call the compiler. The example was also run with only application classes, the runtime and its Agrona dependency on the classpath.

??? info "Complete host for the generated factory example"

    <!-- public-code:factory-host -->

The factory is not a runtime container for a socket, database connection or host client. Supply those through [runtime injection](../run/context.md#supply-a-runtime-object) or [registered services](services.md). Build-time node configuration is part of the graph model; [compiler sign-in](sign-in.md) explains what generation sends.

## Versions and regeneration

The download contains three independent examples: this factory, runtime object injection and [feed subscriptions](../run/subscriptions.md). Its **seven tests passed** on runtime **1.3.0**, builder/compiler **1.2.0** and Maven plugin **1.3.5**; see [recorded checks](../test/evidence.md#runtime-bindings).

The default build compiles included generated Java and does **not** detect graph changes. After changing a graph or generation settings, [sign in](sign-in.md) and run:

<!-- public-code:bindings-regenerate -->

The first stage regenerates **all three processors**; the second compiles them and runs the tests. Keep the generated Java and GraphML together. Use [Maven integration](existing-maven.md) for automatic reuse checks in a larger application.
