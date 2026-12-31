# Put a gate in front of an AI agent

A customer-service assistant proposes a refund. It never pays one. Three Java nodes check the proposal, wait for a person when needed, and request payment through a named sink. Only a later payment-system result can produce `PAID`.

This is a recorded demonstration: no AI service, payment service or key is needed. Amounts are whole GBP pence. Runtime **1.2.0**, compiler **1.1.0**, BOM **1.1.1**, Java **21**.

## Run it

From this directory, with Java 21 and Maven installed:

```sh
mvn -B verify
mvn -q exec:java -Dexec.mainClass=com.acme.refunds.Main
```

The generated processor, graph and request stamp are included. An unchanged build reuses them while signed out; an empty Maven cache still needs public dependency downloads. The example itself makes no network calls. Run from this directory so the recorded input `data/events.txt` is found.

The first eleven output lines are checked against `data/expected.txt`; the final line confirms the replay comparison:

```text
R1 PAYMENT_REQUESTED within_automatic_limit
R1 PAID payment_confirmed
R2 APPROVAL_REQUIRED above_automatic_limit
R2 PAYMENT_REQUESTED approved_by=Alice
R2 PAID payment_confirmed
R3 APPROVAL_REQUIRED above_automatic_limit
R3 REFUSED refused_by=Morgan
R4 REFUSED above_maximum
R5 PAYMENT_REQUESTED within_automatic_limit
R5 NOT_PAID_NEEDS_PERSON payment_failed
R1 DUPLICATE original=PAID
Replay: same decisions and requested actions (no AI or payment calls)
```

These are six scenarios: £40 accepted and paid; £400 approved by Alice and paid; £400 refused by Morgan; £4,000 refused by the limit; £40 whose payment fails; and the first proposal repeated. There are **three payment requests**, not four. A request is not a completed payment.

## Follow the action

```mermaid
flowchart LR
    AI[Recorded assistant proposal] --> G[RefundGate: amount and duplicate check]
    G --> A[Approvals: wait for a named person]
    Person[Host-authenticated person] --> A
    A --> O[Outcome]
    O --> P[payments sink: host payment adapter]
    P --> R[PaymentResult event]
    R --> O
    O --> D[Decision and audit evidence]
```

Read `Graph.java`, then `RefundGate.java`, `Approvals.java` and `Outcome.java`. References between the nodes declare the dependencies. A parent returns true when there is a new decision for the next node; returning an object alone does not publish an event. The named `payments`, `approvals` and `decisions` sinks are the graph's outputs.

`Graph.java` supplies the limits: up to 10,000 pence (£100) automatically, up to 100,000 pence (£1,000) only after approval, larger amounts refused. Zero and negative amounts are refused. Changing these limits requires regenerating and building the processor, rerunning the tests, and a new human sign-off. Do not edit generated files or their stamp by hand. The included artifacts were generated locally with compiler 1.1.0.

`Host.accept` is the small integration point. A real AI adapter produces **only `RefundProposed`**. Separate host adapters authenticate the person who creates `ApprovalGiven` and the payment service that creates `PaymentResult`. The recorded fixture contains all three so the full conversation runs without external services. An AI-provided person's name is not authorisation.

The payment sink in this host only collects requests. A real host would submit a request to its payment service and send the actual response back as `PaymentResult`; it must not interpret a successful request submission as a paid refund. Avoid a synchronous call back into the processor from a sink: enqueue external responses and deliver them after the current event returns.

## Ask the audit log

Invocation tracing is enabled, and each application node explicitly records its reason through `auditLog`. Main writes `target/run/audit.yaml` and the graph is `src/main/resources/com/acme/refunds/generated/RefundProcessor.graphml`.

- Why was R4 refused? Look for `refundId: R4` and `above_maximum`.
- Who approved R2? Look for `approved_by=Alice` and the approval handler's `person`.
- Why was nothing paid for R5? Its request is followed by `payment_failed` and `NOT_PAID_NEEDS_PERSON`, never `PAID`.

The audit test checks these reasons and the handler/trigger invocation entries. The host keeps string snapshots of completed audit records; it does not treat the processor's last-record accessor as an archive.

## Replay the same decisions

Main records the accepted fixture lines to `target/run/recorded-events.txt`, then feeds that file into a **fresh processor** and compares decisions and requested actions. It writes `replayed-decisions.txt` alongside `decisions.txt`. There is no second AI request and no real payment on replay: sinks remain collectors.

This is an explicit application event journal, not Fluxtion's general-purpose replay recorder. The rules use no clock; the test deliberately gives the two runs different clocks and compares decisions, not audit timestamps. Do not infer that timestamp-dependent applications reproduce all decisions from this example.

## What this does not establish

The gate checks the action, not the AI's reasoning. A wrong proposal within the limits goes through. The assistant chooses the ids and there is no cumulative limit: many small refunds, or the same refund under a new id, each within £100, all pass and can be paid. A real gate should use ids from the host’s own case system and enforce limits per customer and per day. It does not check customer identity, entitlement to a refund, currency conversion or business context.

State and previously emitted outputs are not rolled back after an exception. If a payment sink throws, the request remains marked `PAYMENT_REQUESTED`; the host must investigate the payment system rather than retry blindly. A test checks this explicitly. A reported failed payment becomes `NOT_PAID_NEEDS_PERSON`; this example does not automatically retry it.

Paying exactly once is also the payment system's responsibility: a proposal id by itself is not a guarantee. Use a durable idempotency key and reconcile uncertain results. This demonstration remembers ids only for the lifetime of one processor and ignores later approvals/results once their waiting state has ended. Duplicate proposals name the state already recorded for that id; changed details under the same id do not create a new payment.

After a crash, both duplicate history and waiting approvals are gone unless the host saves them. Replay reconstructs decisions in fresh state with **non-paying collectors**; it is not a recovery protocol for real payments. The in-memory map is unbounded and is suitable only for this small example. A deployed service needs durable state, retention, authentication, authorisation and a reconciliation procedure appropriate to its business.
