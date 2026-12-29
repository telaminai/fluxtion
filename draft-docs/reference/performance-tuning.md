# Measure and tune your application

<p class="lead">Keep the result correct, change one thing, and retain enough evidence to reproduce the comparison.</p>

## Establish a representative baseline

Pin the generated source, runtime/compiler, JDK/toolchain and application dependencies. Record the machine and OS, graph/workload, input distribution, event count, initial state, clock strategy, profile, sink and output checks. State whether feed decoding, queueing, audit formatting and disk/network writes are included.

Use independent expected outputs or a checksum over known-correct work. Also assert that the intended configuration actually took effect: an audit benchmark must see nonempty records, not merely select a profile with an audit-sounding name. Check failure and dropped-work counters.

## Compare one change at a time

| Change | Check before interpreting a faster result |
|---|---|
| Profile or individual flag | Required runtime capabilities and application results remain correct |
| Text/binary audit | Same recorded information, levels and retention; reader supports the format |
| Clock/end-time policy | Time semantics and observable fields are acceptable |
| Batching | Same inputs and intended intermediate-output contract; buffering intentionally changes when dependants run |
| JIT/native toolchain | Equivalent work, correct arguments, warmup and independent build/profile variation |
| User-code allocation | Measure the whole relevant path; record allocation/GC instead of inferring it from dispatch code |

Interleave controls and candidates to reduce drift. Repeat warmups and measured batches, and rebuild native/PGO candidates independently. Report within-build noise separately from between-build spread. Keep rejected runs and their reasons; selecting only the quickest build makes an unrepresentative result look stable.

## Profile to find a cause

Use a profiler to suggest where time or allocation goes, then use a controlled change to measure the effect. Inlining and sampling attribution can put application work under a library frame. A percentage of samples is not an absolute per-event cost.

Include the host and intended load in a second test: service/queue delays and slow consumers do not appear in a no-op-sink microbenchmark. Publish units, latency distribution or throughput definition, warmup, repetitions and range with any graph. Avoid extrapolating a tiny benchmark's speed to business workloads.

The [historical results](performance.md) retain their original conditions. New graphs need the versioned evidence bundle described in the [harness protocol](audit-latency-harness.md); no current-release speed result is implied by the documentation build.
