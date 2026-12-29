# Annotation index

Lookup for runtime **1.2.0**, paired with compiler **1.1.0**. This is an index to the contract owners, not a second set of execution rules. See the [versioned annotation Javadoc](https://javadoc.io/doc/com.telamin.fluxtion/fluxtion-runtime/1.2.0/com/telamin/fluxtion/runtime/annotations/package-summary.html) for all attributes.

| Annotation | Target and callback shape | Contract owner |
|---|---|---|
| `@OnEventHandler` | Method, one event argument; Boolean answer, or explicitly permitted void | [R1](../rules/index.md#r1), [R6](../rules/index.md#r6) |
| `@OnTrigger` | Method, no event argument; Boolean answer, or `failBuildIfMissingBooleanReturn = false` for void | [R7–R9](../rules/index.md#r7) |
| `@OnParentUpdate` | Method, one parent argument; optional parent field name and `guarded` | [Extensions](../rules/extensions.md#parent-update-is-a-separate-role) |
| `@AfterTrigger` | No-argument cleanup method; `AfterTriggerMode` defaults to `ALWAYS` | [R10](../rules/index.md#r10) |
| `@AfterEvent` | No-argument cleanup method | [R10](../rules/index.md#r10), [lifecycle](../run/lifecycle.md) |
| `@AfterFailedEvent` | Public, non-static void method; zero arguments or one `Throwable` | [R12](../rules/index.md#r12), [FLX-1055](../troubleshooting/errors/FLX-1055.md) |
| `@Initialise`, `@Start`, `@Stop`, `@TearDown` | Lifecycle callback methods | [Lifecycle](../run/lifecycle.md) |
| `@OnBatchPause`, `@OnBatchEnd` | Batch callback methods | [Lifecycle](../run/lifecycle.md), [events](../run/events.md) |
| `@NoTriggerReference` | Field | [References](../rules/extensions.md#references-select-ordering-and-triggering) |
| `@TriggerEventOverride` | Field | [References](../rules/extensions.md#references-select-ordering-and-triggering) |
| `@PushReference` | Field | [References](../rules/extensions.md#references-select-ordering-and-triggering) |
| `@ExportService` | Type use on an implemented interface, not the class declaration | [Services](../build/services.md) |
| `@NoPropagateFunction` | Implementing exported method | [Services](../build/services.md) |
| `@ServiceRegistered`, `@ServiceDeregistered` | Method taking service type, optionally a second String name | [Services](../rules/extensions.md#service-reference) |

Void handler/trigger support is explicit; a void return then counts as yes. `parallelExecution = true` is accepted but runs sequentially in this release and warns. Failure hooks and cleanup modes require the matching runtime API; a build refuses a missing API rather than silently using older semantics. See [versions](versions.md) and [diagnostics](diagnostics.md).

`@AfterFailedEvent` applies to the documented failing calls, not `init()` or `tearDown()`. A host action throwing from `runInEventCycle` has a distinct close path. Follow [event delivery](../rules/extensions.md#delivery-reference) before treating that annotation as a general exception interceptor.
