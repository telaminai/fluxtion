# Four ways to write a graph

<p class="lead">Choose how to express your application. The compiler takes care of coordinating the resulting graph.</p>

## One graph, whichever route you take

The public documentation describes Java/DSL and Spring authoring as inputs to Fluxtion graph compilation. The resulting components follow the [execution rules](../rules/index.md). The recorded example below checks mixed Java and DSL; it covers only that mixed graph; independently written graphs need their own comparison.

[Mixing Java nodes and DSL](combine.md) is documented and exercised here. This page makes no claim about mixing Spring XML and DSL in one authoring setup: that combination still needs a checked example.

Use price, position, risk and alert as a running comparison: price and position hold inputs, risk multiplies their current values, and alert runs when risk answers yes. AI is a way to author one of the other three representations, not a fourth representation at runtime.

| Way | You write | Good when |
|---|---|---|
| [With AI](with-ai.md) | Business rules and examples; the assistant writes Java, DSL or XML | You know the business better than the API |
| [DSL](dataflow.md) | A chain of steps such as subscribe, map, filter and group | Values flow through transformations and summaries |
| [Imperative Java](nodes.md) | Classes with annotated methods and node references | You have state and logic of your own |
| [Declarative Spring XML](spring.md) | Components and their wiring | Wiring needs to change without editing component Java |

## With AI: describe the outcome

> Keep the latest price and current position. Recalculate risk when either changes, and alert when their product exceeds 100. Agree the expected results for price 10, trades 5 and 10, then the unchanged price 10 before editing.

That is an authoring request, not a new tested implementation. Ask the assistant to use the project's chosen representation and explain the declared dependencies. [Daily authoring workflow](with-ai.md).

## Imperative: components and references

This is the graph declaration from the recorded Java example, formatted for reading:

```java
Price p = new Price();
Position q = new Position();
Risk r = new Risk(p, q);
Alert a = new Alert(r);
c.addNode(p, "price");
c.addNode(q, "position");
c.addNode(r, "risk");
c.addNode(a, "alert");
```

Risk holds references to price and position. Its trigger is ordinary Java:

```java
@OnTrigger
public boolean calc() {
    Log.a("risk");
    value = price.last * position.pos;
    return value > 100;
}
```

`Price.onTick` returns whether the price changed. `Position.onTrade` adds the quantity and returns whether it was nonzero. Alert holds a reference to risk and records its value when triggered. Risk also has an always-after-trigger callback and a callback for a yes answer; these account for the cleanup entries below.

Recorded trace, in input order:

```text
Tick[price=10.0]
  → [price, risk, risk.after]
Trade[qty=5]
  → [position, risk, risk.after]
Trade[qty=10]
  → [position, risk, alert 150.0,
     risk.yes, risk.after]
Tick[price=10.0]
  → [price]
```

The test also asserts that an unchanged price produces only `[price]`. This is a small in-process test of a generated Java processor, not a server demonstration. [See the test excerpt](../understand/benefits.md#easy-to-test).

## DSL: a chain of steps

The same recorded application includes this DSL branch alongside its Java nodes:

```java
DataFlowBuilder.subscribe(Trade.class)
    .map(Trade::size)
    .filter(Graph::big)
    .sink("big");
```

`Trade::size` supplies the quantity and `Graph.big` tests `i > 8`. The test attaches a collecting sink and checks that trades of 5 and 10 emit only `10`. This is a tested mixed Java/DSL graph. A pure DSL version of the complete price/position/risk/alert application is **example to come**. [DSL authoring](dataflow.md).

## Declarative: connect components in Spring XML

Spring XML names components and their constructor dependencies. Mongoose's control processor is a real use of that approach: it declares control inputs, state, decision nodes and effect handling in XML. [See the product example](../understand/our-products.md).

An XML version of the price/position/risk/alert example is **example to come**. It needs its own generated build and recorded result before code appears here.

!!! info "Versions and evidence"
    The included risk run uses runtime **1.2.0** and compiler **1.1.0**. Its one test passed, checking the four traces and the DSL sink value. These are recorded results from that runtime 1.2.0 / compiler 1.1.0 build.

[Choose a construct →](choose-a-construct.md) · [Generate and reuse a processor →](compile.md)
