# Which construct should I use?

<p class="lead">Start with the boundary you need: a stream transformation, a node callback or a host command.</p>

For a simple stream filter:

<!-- checked:filter -->

## What you see

<!-- checked-output:filter -->

Only `17` passes. Run `FilterSample` from the [examples checkout](../test/examples.md#build-and-run).

## Handle events in a Java node

<!-- checked:event-handlers -->

Use annotations when state and behaviour belong together in a component. [Write Java nodes](nodes.md) owns dependencies and callbacks.

## Let the host call a command interface

<!-- checked:service-export -->

Use [services](services.md) for a typed command boundary.

## Choose the next construct

| Task | Construct and owner | Contract to check |
|---|---|---|
| Receive a typed event | [`@OnEventHandler`](nodes.md) or [DSL subscription](dataflow.md) | [R1](../rules/index.md#r1), [R2](../rules/index.md#r2) |
| Recalculate from another node's result | A node reference and `@OnTrigger` | [R4](../rules/index.md#r4), [R6–R9](../rules/index.md#r6) |
| Read a parent without triggering from it | [`@NoTriggerReference`](../rules/extensions.md) | Ordering remains; [R4](../rules/index.md#r4) |
| Learn which parent reported an update | [`@OnParentUpdate`](../rules/extensions.md) | Callback role, guarding and current limits |
| Transform or reject a stream value | [`map` / `filter`](dataflow.md) | Last passing value and [publication controls](trigger-controls.md) |
| Keep keyed state or join it | [Grouping and joins](groups.md) | Key equality and mutation |
| Limit state by time or count | [Windows](windows.md) | Clock source, fullness and reset |
| Drive the graph through a typed command | [Exported service](services.md) | Outside-call cycle; void/Boolean restriction |
| Supply a host client or cache | [Registered service](services.md) | Runtime registration and deregistration |
| Share a component between Java and DSL | [`FlowSupplier` / `subscribeToNode`](combine.md) | [R4](../rules/index.md#r4), [R8](../rules/index.md#r8) |
| Reuse a generated subgraph | [Processor as a node](processors-as-nodes.md) | Lifecycle, queue, cleanup and change-report boundaries |
| Run host code within a cycle | [`runInEventCycle`](../run/events.md) | Re-entry and failure behaviour |
| Check a decision after a run | [Named audit values](../observe/audit.md) and [tests](../test/own-application.md) | Capture coverage, initial state and expected results |

## Good to know

- An ordinary Java call remains ordinary Java; use the [event APIs](../run/events.md) when you mean to raise another event.
- Trigger return values do not define external-effect retries or durability; [test those policies](../test/own-application.md) explicitly.
