# Group and aggregate

<div class="example-page"></div>

<p class="lead">Count integers separately by odd and even keys, then reset the counts.</p>

<!-- example:groupby-source -->

## What you see

The complete example continues with more inputs after the first reset. Its test checks these lines:

<!-- example:groupby-output -->

The key function chooses `evens` or `odds`; `countFactory()` keeps one count per key. `TreeMap` makes the printed key order explicit.

## Keep distinct values

`GroupByToSetSample` collects values instead of counting them:

<!-- checked:group-set -->

Repeated `2` or `5` values occur only once in their group. Choose `groupByToList` to keep duplicates; both examples have checked outputs in the [catalogue](../test/examples.md#groups-and-joins).

## Reduce the groups to one total

<!-- checked:group-reduce -->

The inputs total 17. The example prints both the keyed sums and the reduced sum after each input.

<!-- example:groupby-run -->

## Sum each key over a time window

`groupByTumbling(key, value, aggregateFactory, bucketSizeMillis)` keeps one aggregate per key. The published five-second case uses `symbol` as the key and sums `amountTraded`:

<!-- public-code:five-second-window -->

The three trades contribute 10 + 20 to DEMO_A and 7 to DEMO_B. A scheduled input observes the clock at 5,000 ms and prints:

```text
volume:{DEMO_A=30, DEMO_B=7}
```

This controls the **processor clock**, not timestamps carried by trades. The source comment's “event time” means that supplied clock value here; `groupByTumblingEventTime` is the separate timestamp-based API. Inputs finish before the scheduler takes over, so calls are serial. The scheduler closes before teardown. This one-shot demonstration is not a continuous delivery queue or a timer-accuracy guarantee.

From the [v1.2.0-docs.1 checkout](https://github.com/telaminai/fluxtion-examples/tree/v1.2.0-docs.1), after its default build and [compiler sign-in](sign-in.md), opt into this test:

```sh
mvn -Pcheck-interpreted -pl reference -Dtest=WindowCasesTest#aScheduledTickPublishesTheFiveSecondGroupedWindow test
```

This DSL test requests **one model construction** and is excluded from the service-free default build. The published acceptance check ran the ten-test window suite using local checking infrastructure, including this five-second delay; it did not run the hosted sign-in path. [Complete source](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.1/reference/src/main/java/com/telamin/fluxtion/example/reference/groupby/TumblingGroupBySample.java) · [Output test](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.1/reference/src/test/java/com/telamin/fluxtion/example/reference/WindowCasesTest.java).

[Windows and clocks](windows.md#grouped-windows) explains clock advancement, quiet feeds and the older 250 ms case.

## Good to know

- Reset publishes the empty map in this example; other operators have their own [trigger/reset behaviour](trigger-controls.md).
- Inner, left, right and full joins differ in which unmatched keys they keep; select the matching [checked join example](../test/examples.md#groups-and-joins).
- Join pairs contain left/right values; map them into your result and decide how to represent absent values.
- Custom mutable values cannot be copied generically; see [mutable value limits](../reference/limits.md) and [time windows](windows.md). Printed key order says nothing about sibling callback order under [R6–R8](../rules/index.md#r6).
