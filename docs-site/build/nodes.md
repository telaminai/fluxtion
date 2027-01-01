# Declare nodes and dependencies

<p class="lead">Put behaviour in Java classes. Give each component references to the values it needs.</p>

A node is an object included in the graph, directly through the builder or through a node's references. A callback annotation gives a method a role. The compiler arranges calls from those declarations; it does not infer dependencies hidden inside arbitrary method bodies.

## Start with a handler

This published example binds a node and sends it a string. Imports are omitted; the builder and annotation are from the Fluxtion API. For a complete runnable project use the [examples catalogue](../test/examples.md).

```java
public class WrapNode {
    public static class MyNode {
        @OnEventHandler
        public boolean handleStringEvent(String stringToProcess) {
            System.out.println("received:" + stringToProcess);
            return true;
        }
    }

    public static void main(String[] args) {
        var processor = DataFlowBuilder
                .subscribeToNode(new MyNode())
                .build();

        processor.onEvent("TEST");
    }
}
```

Its application output is `received:TEST`. The return value participates in [R6](../rules/index.md#r6); it does not report whether the Java object actually mutated.

## Declare what a node reads

Hold the parent in an instance field, commonly included through the constructor. Arrays and collections of nodes can declare several parents. The [risk example](index.md#imperative-components-and-references) shows price and position passed into risk, and risk passed into alert.

The ordering and triggering contracts are [R4](../rules/index.md#r4) and [R8](../rules/index.md#r8). `@NoTriggerReference` suppresses triggering through a reference but retains ordering. It is useful for a value that must be ready when another input causes work; it does not repair a circular dependency. See [extensions](../rules/extensions.md).

Choose stable, meaningful node names for sinks, lookup and audit inspection. Two distinct objects that compare equal can be represented by one node; in runtime 1.2.0 a list or array containing two equal objects holds that one node twice in every supported form. Use unequal objects when you need distinct components. Do not depend on their incidental declaration order: [R5](../rules/index.md#r5).

## Keep configuration separate from runtime services

For reusable build-time construction, use [node factories](factories.md). To supply a live object after generation, use [runtime instance injection](../run/context.md#supply-a-runtime-object).

Constructor inputs describe the graph's configured state and must be reconstructible for generated code. Public, named classes and accessible construction paths are easier to use across generated packages. A constructor argument is not automatically an event input. Register changing infrastructure at runtime through [services](services.md), and read the [compilation data boundary](sign-in.md#what-compilation-sends) before putting sensitive values in node configuration.

`@OnTrigger(parallelExecution = true)` and DSL `.parallel()` run sequentially in this release and issue [FLX-1048](../troubleshooting/errors/FLX-1048.md). Earlier generated code must be regenerated to get that behaviour.

[Callback lookup →](../reference/annotations.md) · [Combine nodes and DataFlow →](combine.md)
