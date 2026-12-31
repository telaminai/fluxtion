# Current limitations

Read these limits with the [runtime 1.3.0 and compiler 1.2.0 upgrade guide](../releases/upgrade-1.3.0.md). Older observations are labelled with the versions tested. A workaround belongs to the named case, not every graph of a similar shape.

| Limit | Practical response |
|---|---|
| <span id="parent-update-by-type"></span>Two parent-update methods finding one parent by type: only one is called | Name the parent's field explicitly in each; [extensions](../rules/extensions.md#parent-update-is-a-separate-role) |
| Configured node values may be lost or transformed in generated execution | Use the tested configuration forms and check the generated processor; [configured values](#preserve-configured-values) |
| A join after a sliding window of a custom mutable aggregate emits unchanged values on each full-window roll | Prefer immutable result values or supported JDK collections; [groups](../build/groups.md) |
| Change filters cannot deep-copy arbitrary mutable objects, custom collections or every JDK wrapper/view | Test the exact value type; use immutable values when changes must be compared |
| A quiet feed skips two or more tumbling periods: the last closed bucket is empty and the earlier values are not published | Deliver a tick at least once per period on the owning thread; [windows and clocks](../build/windows.md) |
| A host action in `runInEventCycle` requests `stop()` and then throws | Do not rely on that queued stop; the host must arrange cleanup. Retained stops in R12 concern node failures |
| Older generated code combines service and trigger roles under a parent offering the same service | Regenerate with compiler 1.2.0 or use two separate methods; [combined roles](#combined-service-trigger) |
| Parallel trigger hints run sequentially | Remove the hint to silence FLX-1048; use separate host-owned processors for concurrency |
| `@NoPropagateFunction` on an interface method differs between generated and interpreted forms | Put it on the implementation; [services](../build/services.md) |
| Reading dirty state after calculation differs between forms | Read at the documented point or assert an explicit output; [context](../run/context.md) |
| Nested processors have queue, cleanup, sink and change-report boundaries | Do not assume flattening equivalence; [processors as nodes](../build/processors-as-nodes.md) |
| Analyser 1.42.3 misdisplays 1.2.0 binary failures and consecutive calls | Use Analyser **1.43.0 or later**; [1.43.0 fixes](https://github.com/telaminai/fluxtionauditlog-analyser/releases/tag/v1.43.0). Retain the original bytes; [audit](../observe/audit.md) |
| Generated method/class size is bounded by JVM limits | Follow [FLX-1059](../troubleshooting/errors/FLX-1059.md); smaller parts need their own composition tests |
| Binary records omit some source identity and callback detail, and have bounded dictionaries | Keep provenance beside the file; inspect loss/damage; [FLXA](flxa-format.md) |

Execution rules do not supply thread safety, durable transactions, rollback, exactly-once effects or deterministic external services. [Embedding](../run/embedding.md), [state and replay](../run/state-replay.md) and [application tests](../test/own-application.md) describe those responsibilities.

The public execution contract was **[tested against more than 300 worked cases on version 1.2.0](../test/evidence.md#worked-case-results)**. That is versioned evidence for those cases, not proof of arbitrary application correctness. For the earlier changes see the [1.2.0 upgrade guide](../releases/upgrade-1.2.0.md).

## Check the service and trigger roles after upgrading {#combined-service-trigger}

A method that is both an exported service method and the node's `@OnTrigger` can give the wrong final answer when a parent exports the same service method and the service is called. Use two methods, one for each role; both may call the same private method. This was observed with runtime **1.2.0** and compiler **1.1.0**. After regeneration with compiler **1.2.0**, the service runs before the trigger when both apply. The trigger determines propagation.

## Preserve configured values when generating a processor {#preserve-configured-values}

**Use a public assignable field, a plain JavaBean setter or a matching constructor that assigns the supplied value unchanged. Then test the generated processor with non-default configuration.** The generated processor is Java you can open: look for the configured value there as well. A test of the builder's live object alone does not show that the generated processor keeps those values.

Builder **1.2.0** stops when it detects that a configured value would be lost. It does not catch every loss or a second transformation. [Check the remedies and remaining limits](../releases/upgrade-1.3.0.md).

With runtime **1.2.0** and builder/compiler **1.1.0**, local checks found that ordinary private configuration without a matching setter could be lost: a number became its default, lists and maps became empty, and another-node reference became null. A setter or constructor that transforms its input could transform an already configured value again. No warning appeared in captured output. Separate diagnostic captures for the private-value and transforming-setter/constructor examples were also empty.

The public-field and plain-setter workarounds were tested for a scalar in interpretation, dispatcher-only execution and the default compiled form. A plain matching constructor preserved that scalar in all eight tested forms. **Equivalent workarounds for lists, maps and node references have not been tested in these checks.** This is not a guarantee for arbitrary constructors or setters.

Do not put required build-time configuration in transient fields or fields marked `@FluxtionIgnore`: those are deliberately excluded. A configured value can be sent to the compiler without being preserved in the resulting processor, so the [warning about secrets in node values](../build/sign-in.md#what-compilation-sends) still applies.

### Check non-default audit settings too {#audit-configuration}

After regeneration with compiler **1.2.0** and runtime **1.3.0**, the configured entry threshold is preserved. This does not copy later live changes.

Runtime **1.2.0** and compiler **1.1.0** were checked with non-default business-entry thresholds set through `addLowLatencyEventLog(...)` or `EventLogManager.logLevel(...)`. Compiled execution used the default INFO threshold: ERROR and WARN configurations admitted INFO entries, while DEBUG configurations lost DEBUG entries. This was observed for the tested text and binary routes.

The argument to `addEventAudit(level)` or `addAuditedEventLog(level)` is a **tracing level**, a different setting. Those calls were not failures in these checks. Test the entries your application relies on after generation; do not treat tracing and entry admission as the same choice.

If you supply a custom publisher to the example `MonitoringAuditor`, test that it receives the expected event and node callbacks from the generated processor. A supplied custom publisher received callbacks in interpretation but none after compilation; the shipped example uses the same stateless publisher as its default, so that check does not establish changed output for the shipped example.

---


## Test your own application — reference detail {#test-criteria}


### Make the criterion observable

State the inputs, starting state, scope, identifying keys and expected outputs. For the [thermostat example](../observe/audit.md), two inputs to sensor `hall`, 21.5 and 16.0, should produce decisions false and true under the rule `celsius < 18`. The threshold equality case, other sensors and missing data need their own cases; two passing values do not cover them.

For “one acknowledgement for every request,” record a request identifier and correlate each request with its responses. Equal total counts are insufficient: one missing response and one duplicate can cancel. A predicate over an empty set of matched records is not evidence that the application exercised the required case.

### Keep the expected answer independent

Compute expected values by hand for small examples, or with a separately justified model. Do not create the expected file by copying the implementation's first output. Check application outputs directly as well as useful audit values, so a logging error cannot make a wrong result look right.

Pin the generated build, runtime, input sequence and initial state. Supply deterministic clocks and test services; set a synthetic clock after initialisation. State how effects are observed or substituted. The [examples catalogue](../test/examples.md) links executable examples to their checks, including the small [group/reset example](../build/groups.md).

### Establish coverage before interpreting silence

Confirm that the relevant events were delivered, that the expected nodes/keys could be captured at the selected levels, and that the record set is complete enough for the question. Check parse errors, dropped/truncated data, filters and reader compatibility. A value absent from an untraced or filtered log means it was not observed there; it does not prove a callback was skipped.

The Analyser's [criteria workflow](https://telaminai.github.io/fluxtionauditlog-analyser/build/validate-intent/) explains counts, series, coverage and record references. Use its current query tools and a written conclusion; a future criteria-entry/evaluation form is not presented here as an existing feature.

### Include the boundaries that can change behaviour

| Boundary | Useful check |
|---|---|
| Handler matching | Subtypes, filters and known-type filter misses; [R1–R2](../rules/index.md#r1) |
| Answers and triggers | True/false, handler plus trigger, normal/inverted; [R6–R9](../rules/index.md#r6) |
| Cleanup and raised work | Callback mode, queued event order and lifecycle requests; [R10–R11](../rules/index.md#r10) |
| Failure | Partial state/effects, failure hook, retained stops and next input; [R12](../rules/index.md#r12) |
| Time and reset | Exact boundary, empty window, reset plus publish and long gap |
| Deployment | Actual generated artifact, dependency versions, host sinks and restart |

Record pass, fail or cannot tell for each criterion, with the inputs and evidence references. Agreement between processor forms checks the supported execution contract; it does not choose the right business rule or prove all future inputs correct.

## Embed in an application — reference detail {#embedding-checklist}


Package the generated class with `fluxtion-runtime` and the application's dependencies. The builder is a build dependency; [generation and reuse](../build/compile.md) explains how to keep it out of execution. Inspect runtime dependency resolution as part of packaging rather than assuming a build scope alone proves it.

### The host's responsibilities

1. Construct the processor and install anything needed before initialisation, including a binary audit sink if used.
2. Initialise it, register required services and sinks, then start it. Set a controlled clock after initialisation for a repeatable test.
3. Deliver events or exported service calls serially on the owning thread. Route results to the chosen consumers.
4. Handle errors using the application's effect and retry policy. A failed event does not roll back completed Java writes or external effects.
5. Stop and tear down, flush and close owned resources, and retain the matching build, input and audit evidence needed for investigation.

[Lifecycle](../run/lifecycle.md), [events](../run/events.md), [services](../build/services.md) and [auditing](../observe/audit.md) define those APIs. Avoid having both the host and a containing processor drive the same part's lifecycle.

### Start with a concrete integration

`FileFeedSinkDemo` in the [examples catalogue](../test/examples.md) shows an in-process file feed and sink. Its file handling is an example integration, not a general delivery or durability guarantee. Test partial input, malformed input, sink failure, restart and duplicate delivery in your own application.

Choose [Mongoose](../run/mongoose.md) if you want its feed, scheduling and operational host instead. An embedded processor neither allocates a dedicated process nor supplies a general concurrency boundary by itself.

## State, restart and replay — reference detail {#recovery-reference}


Nodes, aggregates and windows can all hold state. Fluxtion's graph does not automatically persist or restore it. A checkpoint service is one way to give persistence its own boundary; [registering a service](../build/services.md) lets a test substitute an in-memory implementation.

Choosing a recovery design and assigning its responsibilities: [Deployment and resilience](../run/deployment-and-resilience.md).

### Decide what a checkpoint means

Record the processor/build version, relevant application state, input position and any effect acknowledgements your recovery design needs. Decide when they become durable together. Saving an input offset before an effect can lose work; saving it after an effect can repeat work after a crash. A `peek` or cleanup callback alone does not solve that coordination.

The `StateCheckpointDemo` in the [catalogue](../test/examples.md) filters already-seen file positions using a saved checkpoint. It demonstrates that application pattern. It is not a transaction spanning a file, output and checkpoint, nor evidence of exactly-once effects.

### Reproduce a recorded scenario

Keep the same generated build and dependency versions, restore the stated starting state, and supply inputs in the recorded order. Control clocks, random values and service responses. Set a replay clock after `init()`. Stub, record or deliberately suppress effects that must not happen twice.

An ordinary audit record is not necessarily a complete serialisation of an input. It may omit values, contain textual renderings or have missing records. Choose an input recording format that can reconstruct the events your replay needs; keep it distinct from [audit evidence](../observe/audit.md).

### Test recovery, not just steady state

Exercise a crash before and after persistence, a missing or partial checkpoint, incompatible saved state after a release, repeated input, and a sink that fails after accepting work. Compare outputs and durable effects against independent expectations. Use [R12](../rules/index.md#r12) for failed-cycle cleanup; it promises no rollback.

Use a recorder supported by the selected product and version. The older replay guide describes a specialised recorder and commercial packaging; check availability separately from the replay assumptions above.
