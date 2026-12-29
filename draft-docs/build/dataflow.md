# Build a DataFlow

<p class="lead">Subscribe to input values, transform them, and give the result a named destination.</p>

The DSL builds components in the same graph as annotated Java nodes. `subscribe` selects an input type, `filter` decides which values pass, `map` transforms a value, and `sink` names an output the host can attach to. Their calls follow the [execution rules](../rules/index.md); the DSL is an authoring API, not a separate scheduler.

## A pipeline with state

This declaration comes from the published trade tutorial. `Trade` is a record with `symbol` and `qty` fields. The filter rejects zero quantities, the map normalises the symbol and scales the quantity, and the grouped sum keeps a running total per symbol. It is not a window over the last N events.

```java
DataFlow flow = DataFlowBuilder
                .subscribe(Trade.class)
                .filter(t -> t.qty() != 0)                   // ignore zero-qty noise
                .sink("trades")
                .map(t -> new Trade(
                        t.symbol().toLowerCase(),
                        t.qty() * 10))                      // Map - symbol, qty
                .groupBy(
                        Trade::symbol,                       // key: symbol
                        Trade::qty,                          // value: qty
                        Aggregates.intSumFactory())          // aggregator: running sum per key
                .map(GroupBy::toMap)                         // emit Map<symbol, Integer>
                .sink("netPosition")                         // named sink
                .build();
```

The `trades` sink sees values before mapping; `netPosition` sees the grouped map. The host attaches consumers with `addSink` and submits inputs with `onEvent`. A sink name alone does not write to a file or a network.

The tutorial creates its own scheduled executor to send sample events. That thread belongs to the application. Its console totals depend on the included sequence; this page does not claim a new run of the tutorial. For the shorter checked entry points, start with `HelloFluxtion` in the [catalogue](../test/examples.md).

## Choose the next operation

| Need | Guide |
|---|---|
| Maintain a result per key or join keyed values | [Group and aggregate](groups.md) |
| Restrict a result to time or count boundaries | [Windows and clocks](windows.md) |
| Change when computation, notification or clearing happens | [Trigger controls](trigger-controls.md) |
| Feed an existing Java component or consume its value | [Combine nodes and DataFlow](combine.md) |
| Find an overload or primitive specialisation | [DataFlow API index](../reference/dataflow.md) |

Functions can hold state and cause external effects. Make those choices explicit in [application tests](../test/own-application.md); a fluent expression does not make a function pure.
