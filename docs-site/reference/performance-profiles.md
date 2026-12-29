# Choose a performance profile

<p class="lead">Choose the capabilities you need before comparing their cost.</p>

A profile is a generation-time bundle on `EventProcessorConfig`. Set it in the config-builder overload, then apply any individual overrides; a later setter wins. Changing a profile requires regeneration. A runtime level change is not a profile switch.

| Profile | Intended capability choice |
|---|---|
| `DEFAULT` | General runtime facilities; audit still requires explicit configuration |
| `AUDITED` | Facilities for detailed audit/tracing; audit still must be added |
| `LOW_LATENCY_AUDIT` | Keeps logger registration and node lookup; drops buffering/subscription facilities and default end-time read; audit must be added |
| `LOWEST_LATENCY` | Drops audit, clock and node-name lookup facilities as well as buffering/subscriptions; unsuitable for operations that require them |

## Audit is an explicit choice

`performanceProfile(AUDITED).addAuditedEventLog(LogLevel.INFO)` and `performanceProfile(LOW_LATENCY_AUDIT).addLowLatencyEventLog(LogLevel.INFO, AuditRecordFormat.BINARY)` are configuration expressions, not complete graph programs. The latter requires a binary sink installed before initialisation. [Audit authoring](../observe/audit.md) owns that setup.

Low-latency audit omits `endTime`; zero means not recorded. `EventLogManager.recordEndTime(true)` restores it for the manager's current record; a supplied replacement record keeps its own setting. A profile does not select a clock strategy. Keep the default epoch-millisecond strategy unless the application and reader explicitly support another unit; the Analyser reader described here refuses nanosecond files.

## Capability refusals protect the build

Many DSL nodes need node-name lookup, so a graph using them is refused under `LOWEST_LATENCY` rather than failing later. `merge` has a documented exception; do not generalise it to `flatMap` or injected callbacks. Select the required flags explicitly and check the generated build's diagnostics.

Both low-latency profiles set `setSupportDirtyFiltering(false)`. Current generation retains guards that affect whether a guarded void node's children run. The older bug that could let children run when their void parent was skipped is fixed; existing processors generated with the bug need regeneration or dirty filtering enabled. The old profile table's contrary current-tense paragraph is obsolete.

No profile sets `setSupportReentrancy(false)`. Choosing that separately changes re-entry from queuing to refusal, so it is a semantic decision. Void triggers likewise require the annotation's explicit opt-in; a profile cannot change your method signature.

Use [application tests](../test/own-application.md) after changing capabilities, then measure with the [actual profile and sink](performance-tuning.md). Historical costs live only on [performance evidence](performance.md).
