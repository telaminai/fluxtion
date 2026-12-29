# Combine nodes and DataFlow

<p class="lead">Use Java classes for the behaviour that needs them and DSL steps for the transformations around them.</p>

## From a node into a flow

`subscribeToNode(node)` includes the node if necessary and observes its graph change notifications. Map the node to the value you need; a Java getter alone does not declare when that value changed. `SubscribeToNodeSample` in the [catalogue](../test/examples.md) keeps the latest four strings from a node.

## From a flow into a node

Use `flowSupplier()` to get a typed `FlowSupplier`. Hold it as a node reference and call `get()` when your trigger runs. This excerpt from the published guide shows that boundary; imports are omitted.

```java
public static void main(String[] args) {
    FlowSupplier<String> stringFlow = DataFlowBuilder
            .subscribe(String.class)
            .flowSupplier();

    DataFlow processor = DataFlowBuilder
            .subscribeToNode(new MyFlowHolder(stringFlow))
            .build();

    processor.onEvent("test");
}

public record MyFlowHolder(FlowSupplier<String> flowSupplier) {
    @OnTrigger
    public boolean onTrigger() {
        //FlowSupplier is used at runtime to access the current value of the data flow
        System.out.println("triggered by data flow -> " + flowSupplier.get().toUpperCase());
        return true;
    }
}
```

The published result for `"test"` is `triggered by data flow -> TEST`. Ordering is [R4](../rules/index.md#r4), and normal trigger activation is [R8](../rules/index.md#r8). Do not call the trigger yourself as well.

## Push into existing code

`push` can call an ordinary method on a component; `mapFromSupplier` can then read the value that method updated. This is useful for adapting an existing API. An arbitrary setter called outside the graph does not automatically become a graph event. Raise a new event when that is the intended boundary, following [R11](../rules/index.md#r11).

The [recorded price/position example](index.md) already combines annotated nodes and a DSL sink in one tested graph. Compare a separately authored Spring or pure DSL implementation with its own tests.
