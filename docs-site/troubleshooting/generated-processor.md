# Generated processor does not build or run

## Check the generated artifact first

Confirm that the package and class named by the application are the ones the build generated. Compare graph inputs and the saved fingerprint. Do not patch generated dispatch to make a stale processor compile; follow [generation and reuse](../build/compile.md).

The starter's prepare/scan/compile/promote sequence is deliberate. If adapting an existing project, retain the [complete Maven ordering](../build/existing-maven.md). `-DskipFluxtion` skips generation and its check; it cannot fix a changed graph. Sign in before a forced regeneration, inspect promoted changes even if later tests fail, and clean after a rename to remove stale packaged classes/resources.

## Check runtime dependencies and the launcher

Generated code needs every node and auditor it instantiates. An optional class placed in a build-only artifact can therefore break construction even when the processor itself needs only the core runtime. Inspect the resolved runtime classpath and generated imports; do not fix this by indiscriminately shipping the whole compiler toolchain.

A public investigation dated **14 September 2026**, on runtimes 1.0.13 and 1.0.15, found this with `YamlReplayRecordWriter` from the builder API. It also found a hosted jar whose manifest did not supply the required JVM access behaviour. Those are historical observations; the published investigation does not close every packaging combination on 1.2.0. Use the project's supported launcher and verify the packaged artifact actually runs.

## Check behaviour after it starts

Initialise the processor once, bind services and sinks at their documented points, and send a small input with a hand-checkable result. A successful boot is not a behavioural test. Pair runtime/compiler versions from [versions](../reference/versions.md), follow [lifecycle](../run/lifecycle.md), and retain the input/output/audit from the failing case.

For named build refusals, use [diagnostics](../reference/diagnostics.md). For a partial failure after output was sent, use [state and replay](../run/state-replay.md): regeneration cannot undo external work.
