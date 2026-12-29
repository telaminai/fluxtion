# Performance evidence

<p class="lead">Use measured results for a stated workload, then measure the application you intend to run.</p>

## Historical measurements: 9 September 2026

The following Java results are retained from the published four-node price-ladder benchmark. They are **historical**, not measurements of the current runtime 1.2.0 release. Every value is nanoseconds per event; lower is faster within this experiment.

| Configuration | OpenJDK JIT, ns/event | GraalVM native, ns/event |
|---|---:|---:|
| Hand-written Java control, no audit | 6.39 | 4.30 |
| `LOWEST_LATENCY`, no audit | 9.41 | 4.47 |
| No profile configuration, no audit | 15.07 | 14.71 |
| `LOW_LATENCY_AUDIT`, binary | 20.44 | 18.16 |
| `LOW_LATENCY_AUDIT`, text | 42.30 | 50.61 |
| `AUDITED`, tracing | 112.33 | 200.81 |

**Conditions.** Apple M4, one thread, no core pinning or OS isolation; OpenJDK 25.0.2 (C2) and Oracle GraalVM 25.0.4+7.1 with PGO. Native used `--gc=epsilon` and `-H:-SpawnIsolates`. The latter is a historical flag, refused by the later GraalVM 25.3 line; do not paste it into a new build as current advice.

The workload cycles 10,000 fixed-seed price ladders, with four nodes calculating mid, skew, retained levels and publication. The nodes mutate input arrays in place, so state accumulates over passes; iteration counts and checksums must match between arms. Audit uses a no-op sink: **disk and network writes are excluded**. Warmup, interleaved arms, minimum-of-six-batch timing and repeatability gates are part of the source's method.

**Development defaults.** The two low-latency audit rows used that day's projected millisecond clock and omitted the end-time read. The later shipped defaults restored an accurate wall-clock strategy while the low-latency audit profile still omitted end time. These two rows must not be read as timings for current shipped defaults.

Three independent native builds gave 4.299/4.292/4.301 ns for the hand-written arm and 4.511/4.507/4.404 ns for generated code. Their ranges are **0.009 ns** and **0.107 ns** respectively. The earlier public sentence claiming every arm's range was under 0.02 ns is inconsistent with those values and is not repeated here.

## What these results establish

They compare these configurations on one small workload and machine. A checksum checks agreement on the measured inputs; it does not prove arbitrary program equivalence. Profile settings, logging density, application work, allocation, input distribution and the host can change the result. Native compilation and JVM JIT optimisation are separate from Fluxtion's graph generation.

The supplied source does not provide a complete immutable run bundle with every artifact digest and raw batch result. Retain these numbers as attributed history, not as a current release acceptance result or a universal speed claim. New release measurements and graphs await their versioned benchmark evidence.

The Analyser owns its [dated audit-cost investigation](https://telaminai.github.io/fluxtionauditlog-analyser/audit-cost/), with its own graph, versions and exclusions. Do not combine figures across the two workloads. [Choose a profile](performance-profiles.md), [measure your application](performance-tuning.md), and use the [harness protocol](audit-latency-harness.md) when reproducing a result.
