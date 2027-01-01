# Deliver and buffer events

<div class="example-page"></div>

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

## Run a host action in an event cycle

The [published host-event-cycle project](https://github.com/telaminai/fluxtion-examples/tree/v1.2.0-docs.3/compiler/host-event-cycle) compares a successful host action, a throwing host action and a throwing node. From the v1.2.0-docs.3 checkout, with Java 21 and Maven:

```sh
mvn -pl compiler/host-event-cycle -am clean package
mvn -pl compiler/host-event-cycle exec:java -Dexec.mainClass=com.acme.cycles.HostCycleMain
```

The unchanged generated processor needs no compiler sign-in. Its main prints these application-maintained callback lists; they are **not invocation-audit records**:

```text
success: [edit:success, action-ended, afterEvent, event:queued-success, afterEvent]
host failure: [edit:failure, afterEvent, caught:host failed, event:after-host-failure, afterEvent]
node failure: [event:node-failure, afterFailedEvent, caught:node failed, event:after-node-failure, afterEvent]
edits retained: 2
```

<!-- public-code:host-cycle -->

The host action's context string is audit context, not another dispatched event. On success, queued input follows the action's closing callback. A throwing host action still closes normally with `afterEvent`, then discards work queued by both the action and its close; its original exception reaches the caller. A node failure instead calls `afterFailedEvent`, skips `afterEvent` and discards its queued work. The next input works in both cases, and the two state edits remain: this is not transaction rollback.

`HostCycleTest` checks all three exact lists and the retained edit count on runtime **1.2.0**. Read the [host-action contract](../rules/extensions.md#delivery-reference) and [failure rule](../rules/index.md#r12) before choosing your recovery policy.

## Good to know

To request inputs from a registered feed and clean up its subscriptions, see [manage feed subscriptions](subscriptions.md). Feed delivery still follows the same serial ownership requirement.

- Keep calls serial; `onEvent` is not a concurrency boundary. See [delivery reference](../rules/extensions.md#delivery-reference).
- Buffering does not roll back mutations: `init()` and `tearDown()` discard pending answers; other closing calls calculate first. See the [batch table](../rules/extensions.md#delivery-reference).
- A host action can use `runInEventCycle`, but its audit argument is not dispatched and its failure/queue behaviour differs from a node failure. Read the [host-action contract](../rules/extensions.md#delivery-reference) before using it.
