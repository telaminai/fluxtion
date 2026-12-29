# We build our own products with it

Read this if you want to see how Mongoose and the Analyser use Fluxtion in real products.

<p class="lead">A server’s control plane. A desktop application’s state. Two uses of the same approach.</p>

Mongoose uses Fluxtion to coordinate decisions inside each processor group. The Analyser uses it to manage the state of its running desktop application. Both keep decision-making visible, and perform requested effects at an explicit host boundary.

<div class="workflow" role="img" aria-label="Application workflow: facts, decisions, record, effects, then result facts"><span>Facts</span><b>→</b><span>Decisions</span><b>→</b><span>Record</span><b>→</b><span>Effects</span><b>→</b><span>Result facts</span></div>
<p class="diagram-caption">The shared application workflow. This is not a dependency graph or an automatic transaction guarantee.</p>

## Mongoose: decisions inside a server

Each processor group has a control processor for adding and stopping processors, service changes and audit capture. Business events go to their application processor through a separate path.

The control graph is authored in **Spring XML**, with Java classes implementing the rules. Generated source is committed, so an ordinary build can reuse it. This summary uses Mongoose **v1.3.1**, source `ce6b20c9e`; it does not describe a new runtime 1.2.0 generation.

### Declare what must come first

<div class="dependency-strip"><code>controlInputs</code><span>→</span><code>effectOutcomes</code><span>→</span><code>captureRules</code><span>→</span><code>lifecycleRules</code></div>

This selected dependency path is part of a larger graph. Other declared edges are omitted from the picture. **R4** explains the precedence; **R1** explains typed event delivery. The control rule classes use event handlers, so these arrows are not a chain of triggers.

The following excerpt declares that `effectOutcomes` depends on the state and recorded inputs:

```xml
<bean id="effectOutcomes" class="com.telamin.mongoose.control.node.EffectOutcomes">
    <constructor-arg ref="controlState"/>
    <constructor-arg ref="controlInputs"/>
</bean>
```

[Read the complete public XML](https://github.com/telaminai/mongoose/blob/ce6b20c9eee62b19a63897303fd53bf3a47a2b63/src/main/fluxtion/control/control-processor.xml). Inputs and outcomes are recorded before dependent rules decide. Rules request effects; the host calls `batchEnd()` to perform them after the decision record. That batch boundary is an application/lifecycle choice, not R10 cleanup or a promise of durable transactions.

### Follow a recorded decision

A published **synthetic qualification run** requested audit capture, stopped it before the open completed, then received the late completion. The control graph requested closure of the returned resource instead of installing it; the final record reports closure.

The selected evidence contains eight audit documents and fourteen structured control records. It demonstrates that recorded cancellation path, not every possible failure or independent proof that an operating-system resource closed.

[Open the Mongoose case study](https://github.com/telaminai/mongoose/blob/ce6b20c9eee62b19a63897303fd53bf3a47a2b63/docs/case-studies/control-audit-investigation.md) · [Read its control architecture](https://github.com/telaminai/mongoose/blob/ce6b20c9eee62b19a63897303fd53bf3a47a2b63/docs/architecture/built-with-fluxtion.md)

### What the graph does not solve

The host still manages concurrency, resource ownership and physical cleanup, and a plugin callback can block or fail. The bounded diagnostic audit is not a durable transaction log: publishing a decision record does not mean it was fsynced before an effect. Business processing remains separate from this control graph.


## The Analyser: state inside a desktop application

The session processor holds which log and graph are open, the assistant’s state and how a saved walk is playing. Windows render the published `SessionSnapshot`. Here the authoring surface is a **Java graph builder**, rather than Mongoose’s XML.

At **v1.42.3**, source `594de3ce`, the node folder contains **39 Java classes** and `SessionEvents.java` declares **224 records**. These are source counts, not a count of graph vertices or a correctness measure.

The generated header records API **1.1.0**, analyser **1.0.91**, and target generator **1.0.92**. This is an earlier generation, not a newly executed 1.2.0 example.

### Decide, request, report

`SessionEffects` describes requested work. Adapters perform it and return result facts. `EffectQueue` uses `@OnBatchEnd`; its source comment records that this replaced an external hand-written drain. Result events use the event-cycle API, whose queueing rules are described in **R11**.

`WalkPlayback` refuses a response with an old ticket; preparation results also check the generation. That is application logic in the node, not a universal promise that Fluxtion recognises every stale response.

The session has its **own bounded audit log**, separate from the log being investigated. `SessionAuditSink` counts dropped records and sink failures and exports a fixed snapshot, so opening an investigation does not mix its evidence with the Analyser’s own decisions.

[Java graph builder](https://github.com/telaminai/fluxtionauditlog-analyser/blob/594de3ce7766679f3e65dae76e0582792ace5613/src/graph/java/telamin/fluxtion/audit/analyser/analyser/session/graph/SessionProcessorBuilder.java) · [WalkPlayback](https://github.com/telaminai/fluxtionauditlog-analyser/blob/594de3ce7766679f3e65dae76e0582792ace5613/src/main/java/telamin/fluxtion/audit/analyser/analyser/session/node/WalkPlayback.java) · [Own audit sink](https://github.com/telaminai/fluxtionauditlog-analyser/blob/594de3ce7766679f3e65dae76e0582792ace5613/src/main/java/telamin/fluxtion/audit/analyser/analyser/session/SessionAuditSink.java)

### What the project taught us

The project’s rule dated **27 September 2026** describes defects caused by hand-placed dispatch—refresh calls or state recomputed at a second call site:

> Every defect of 2026-09-26/27 was one of those and none was inside the generated processor

This is the project’s account of those two days, not a measurement or a general proof. [Read the exact statement and context](https://github.com/telaminai/fluxtionauditlog-analyser/blob/594de3ce7766679f3e65dae76e0582792ace5613/CLAUDE.md#L120-L126).

[Explore the execution rules →](../rules/index.md) · [Build from supplier components →](../build/vendor-components.md)
