# Control update, publish and reset

<p class="lead">Collect input values and publish the current result only when a signal arrives.</p>

<!-- checked:trigger-publish -->

## What you see

The complete `TriggerPublishOverrideSample` prints `[A, B, C, D]` at the first `publishMe` signal and `[E, F, G, H]` at the second. Its test checks those two list publications and all eight node inputs.

Run it from the [examples checkout](../test/examples.md#build-and-run):

<!-- checked-run:trigger-publish -->

## Reset the accumulated values

<!-- checked:trigger-reset -->

This example publishes the empty list on reset, then `[E]` and `[E, F]`. Its test checks the full sequence.

## Sample only when an update signal arrives

<!-- checked:trigger-update -->

This produces `[C]`, then `[C, F]`: an update trigger uses the latest input, not a queue of missed inputs.

## Good to know

- `publishTrigger` adds publication; `publishTriggerOverride` replaces ordinary publication. See the [control table](../reference/dataflow.md#trigger-control-reference).
- Coincident reset/publish/update computes and publishes before resetting; reset alone and filter reset differ. Read the [reset and filter contracts](../reference/dataflow.md#trigger-control-reference).
- All four trigger setters are refused on unsupported merge, join, flat-map and subscription steps. `peek` and `auditLog` support only publish triggers. This is an `IllegalArgumentException`, without an FLX code; see the [message and supported placement](../reference/dataflow.md#unsupported-placements).
