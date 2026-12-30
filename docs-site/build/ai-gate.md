# Put a gate in front of an AI agent

<div class="example-page"></div>

The assistant proposes a refund; fixed rules decide whether to request payment, ask a person or refuse. A person decides the larger allowed refunds, and only a result from the payment system can mark one **paid**.

This runnable example uses recorded proposals, approvals and payment results. It needs no AI service, payment service or key. Its payment adapter collects requests without paying anyone.

## Six recorded cases

The automatic limit is **£100**, the maximum **£1,000**. Amounts in the Java and log are whole GBP pence.

| What arrives | What happens | Which component decides |
|---|---|---|
| R1: £40, then a successful payment result | Payment requested, then `PAID` | `RefundGate` accepts the amount; `Outcome` handles the payment result. |
| R2: £400, Alice approves, payment succeeds | Wait for a person, then request and confirm payment | `RefundGate` requires approval; `Approvals` records Alice's answer; `Outcome` handles payment. |
| R3: £400, Morgan refuses | `REFUSED`; no payment request | `Approvals` records Morgan's refusal. |
| R4: £4,000 | `REFUSED`; no payment request | `RefundGate` applies the maximum. |
| R5: £40, then a failed payment result | Payment requested, then `NOT_PAID_NEEDS_PERSON` | `Outcome` records the failure. |
| R1 arrives again | `DUPLICATE original=PAID`; no new request | `RefundGate` finds the existing id. |

There are **three payment requests**. A request is not a completed payment.

## The graph

<div class="gate-graph" role="img" aria-label="RefundProposed enters refundGate, which feeds approvalDesk, which feeds outcome. ApprovalGiven enters approvalDesk; PaymentResult enters outcome.">
<div class="gate-stage"><p><code>RefundProposed</code><span aria-hidden="true">↓</span></p><div><strong>refundGate</strong><span>Amount and duplicate id</span></div></div>
<span class="gate-edge" aria-hidden="true">→</span>
<div class="gate-stage"><p><code>ApprovalGiven</code><span aria-hidden="true">↓</span></p><div><strong>approvalDesk</strong><span>A named person's answer</span></div></div>
<span class="gate-edge" aria-hidden="true">→</span>
<div class="gate-stage"><p><code>PaymentResult</code><span aria-hidden="true">↓</span></p><div><strong>outcome</strong><span>Requests and results</span></div></div>
</div>

The three application nodes and their declared dependencies, from the [published graph](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.2/use-cases/ai-refund-gate/src/main/resources/com/acme/refunds/generated/RefundProcessor.graphml). `Outcome` writes to the host's named `payments`, `approvals` and `decisions` sinks. Framework nodes and sinks are omitted from this drawing.

## Three questions to the log

These are exact node-log excerpts from the [recorded run](../assets/examples/ai-refund-gate-audit-2026-12-29.yaml), with invocation tracing enabled. The application explicitly logs its reasons; keep the log with its matching build and graph.

### Why was £4,000 refused?

`refundGate.propose` records 400,000 pence, the maximum rule and its decision:

<!-- public-code:gate-refusal -->

### Who approved £400?

`approvalDesk.approve` records Alice; `outcome.request` then requests payment:

<!-- public-code:gate-approval -->

This records the supplied name. Authenticating the person is the host's job.

### Why was nothing paid in R5?

First, the request:

<!-- public-code:gate-payment-request -->

Then the payment-result handler records failure:

<!-- public-code:gate-payment-failed -->

The fixture reports failure; this demonstration contacts no real payment service. It does not automatically retry.

## Run it signed out

Use **Java 21 and Maven**. [Download examples v1.2.0-docs.3](https://codeload.github.com/telaminai/fluxtion-examples/zip/refs/tags/v1.2.0-docs.3), extract it, and open `use-cases/ai-refund-gate`. Run from that directory so it finds `data/events.txt`:

<!-- public-code:gate-run -->

This checkout selects BOM **1.1.2**; its Java sources, generated processor and tests are unchanged from the recorded version below. The generated processor, graph and saved fingerprint are included. The unchanged build reuses them without compiler sign-in; a fresh Maven cache needs public dependency downloads. The eight tests check the decisions, requests, audit and replay. Expected output:

<!-- public-code:gate-output -->

Main writes its audit and event journal under `target/run/`, then replays the journal into fresh state with non-paying collectors. It compares decisions and requests, not timestamps. This is the example's own journal; [state and replay](../run/state-replay.md) explains the wider responsibilities.

### Change one limit

In `Graph.java`, change the first argument of `new RefundGate(10_000L, 100_000L)` to `2_500L`, making the automatic limit £25. Run the first command again. Signed out, it stops with [FLX-1022](../troubleshooting/errors/FLX-1022.md): the changed graph needs generation and compiler sign-in.

£40 would now need a person. Agree the new expected results before changing the tests, then [sign in](sign-in.md) and follow the [generation and compilation stages](existing-maven.md#complete-generation-plugin-block). Review and test the new build before using it. Do not edit the generated files or saved fingerprint.

## What it lets through

A wrong proposal within the limits can pass. There is no cumulative limit: many small refunds, or the same refund under a new id, can all pass. The gate checks the proposed action, not the assistant's reasoning, customer identity or entitlement.

Duplicate history and waiting approvals disappear after a crash unless the host saves them. Paying exactly once is also the payment system's job: use durable request identity and reconcile uncertain results. If the payment sink throws, state and earlier outputs are not rolled back; investigate the payment system before retrying. See [the failure rule](../rules/index.md#r12).

## Connect your own assistant

`Host.accept` is the integration point. Your assistant adapter supplies **only `RefundProposed`**. Separate host adapters authenticate the person supplying `ApprovalGiven` and the service supplying `PaymentResult`; do not expose the fixture's three event kinds as one assistant-controlled input. Queue external responses until the current event returns.

[Read the source and tests](https://github.com/telaminai/fluxtion-examples/tree/v1.2.0-docs.3/use-cases/ai-refund-gate) · [Audit settings](../observe/audit.md) · [Licence and cost](../start/licence-and-cost.md)

*The log was recorded on 29 December 2026 from examples v1.2.0-docs.2: runtime 1.2.0, compiler 1.1.0, BOM 1.1.1, Maven plugin 1.3.5. The example source is [GPL-3.0-only](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.2/LICENSE).*
