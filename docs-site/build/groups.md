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

Use `groupByTumbling(key, value, aggregateFactory, bucketSizeMillis)`. The published `TumblingGroupBySample` sums `amountTraded` for each `symbol` in 250 ms buckets:

<!-- checked:tumbling-group -->

For five-second buckets, set the last argument to `5_000`. The example's checked run uses 250 ms and a controlled clock; adjust the clock inputs when testing a different period. [Windows and clocks](windows.md#grouped-windows) explains clock advancement, ticks and quiet-feed limits.

## Good to know

- Reset publishes the empty map in this example; other operators have their own [trigger/reset behaviour](trigger-controls.md).
- Inner, left, right and full joins differ in which unmatched keys they keep; select the matching [checked join example](../test/examples.md#groups-and-joins).
- Join pairs contain left/right values; map them into your result and decide how to represent absent values.
- Custom mutable values cannot be copied generically; see [mutable value limits](../reference/limits.md) and [time windows](windows.md). Printed key order says nothing about sibling callback order under [R6–R8](../rules/index.md#r6).
