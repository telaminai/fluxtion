# Audit latency harness

The published investigation uses the Analyser repository's `tools/bench/latency-kit`. Follow this reproduction protocol to measure your own build; the historical results belong to the versions and machines named in the investigation.

| Script | Purpose |
|---|---|
| `measure.sh` | Measure an arm or refuse an invalid/unrepeatable run |
| `compare-arms.sh` | Compare arms under matching conditions |
| `validate-controls.sh` | Check the machine against recorded controls |
| `describe-control.sh` | Identify the configuration behind a control |
| `index-binaries.sh` | Record which binary produced a result |

Use the scripts from the same pinned revision as `control-bands.tsv` and `RECORDED-BASELINES.md`. Read the command help and workload's runbook there rather than mixing command lines from different versions.

## Conditions the harness checks

The source describes idle-machine checks, repeated batches and variation gates: 2% for its native arm and 6% for its JIT arm. Those are this experiment's acceptance settings, not universal significance thresholds. A result line must identify the actual harness and runtime, and the benchmark must check its resolved clock/record type, nonempty audit capture and expected output checksum.

For native/PGO comparisons, measure repeated batches within each independently built binary, then report the distribution across builds. Averaging within-build minima across builds is the source's estimator; do not confuse it with end-to-end tail latency. If using a statistical test, state its independence assumptions and whether the direction was chosen before seeing the data. Nine pairings from three builds per arm are not nine independent samples.

## Bundle required with a new figure

- Dated machine/OS/JDK/toolchain identity and workload description.
- Source, generated artifact, runtime, harness and PGO-profile revisions/digests.
- Exact build and run commands, JVM arguments before the main class, warmup and iteration counts.
- Actual profile, clock, audit format/level/density and sink; included and excluded work.
- Independent output checks, capture checks, raw batch results and refused runs.
- The estimator, units, repetitions, range and limitations used in the table or graph.

Keep graph inputs and raw results next to the plotting script so a displayed figure can be regenerated. Compare one variable at a time and repeat the control. Checksums establish consistency of the chosen workload, not a proof of general equivalence.

[Performance evidence](performance.md) · [Measurement guide](performance-tuning.md) · [Analyser's audit-cost investigation](https://telaminai.github.io/fluxtionauditlog-analyser/audit-cost/)
