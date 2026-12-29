# Deliver and buffer events

<p class="lead">Send typed inputs to a processor, or buffer several inputs before triggering their dependent calculation.</p>

<!-- checked:events -->

## What you see

<!-- checked-output:events -->

Run `MultipleEventTypes` from the [examples checkout](../test/examples.md#build-and-run):

<!-- checked-run:events -->

## Handle more than one type

The node declares a handler for each type:

<!-- checked:event-handlers -->

Every matching handler runs, including matching supertype and filter handlers. [R1 and R2](../rules/index.md#r1) define matching.

## Buffer before calculating {#buffer-a-calculation}

`BufferAndTriggerExample` runs handlers as inputs arrive, then triggers the dependent calculation once:

<!-- checked:event-buffer -->

Its test checks that `Child:triggered` appears once, last, after the calculation marker. Handler work has already happened before that marker.

## Good to know

- Keep calls serial; `onEvent` is not a concurrency boundary. See [delivery reference](../rules/extensions.md#delivery-reference).
- Buffering does not roll back mutations: `init()` and `tearDown()` discard pending answers; other closing calls calculate first. See the [batch table](../rules/extensions.md#delivery-reference).
- A host action can use `runInEventCycle`, but its audit argument is not dispatched and its failure/queue behaviour differs from a node failure. Read the [host-action contract](../rules/extensions.md#delivery-reference) before using it.
