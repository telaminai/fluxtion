# When to use Fluxtion

Read this if you are deciding whether Fluxtion suits your application’s responsibilities and constraints.

<p class="lead">Consider Fluxtion when keeping dependent calculations in the right order has become a recurring part of changing your application.</p>

## A useful fit

You have components that receive events, hold values and make decisions from other components' results. You can declare those dependencies, want the compiler to arrange their calls, and can check the outcome against concrete examples. Mixing existing Java classes with DSL transformations is useful when some logic is stateful or domain-specific.

The [price/position example](../build/index.md) and [gym investigation](../from-words-to-system.md) show that shape. The [three benefits](benefits.md) explain automated order, repeatable calls and ahead-of-time generation; the [rules](../rules/index.md) state the execution contract.

## Match the responsibility to the tool

| Requirement | What to consider |
|---|---|
| A small fixed sequence of a few calls | Ordinary Java may already make the order clear, with less build setup |
| Interdependent state and decisions inside a JVM | Fluxtion's declared dependencies and generated processor |
| Subscription composition and asynchronous stream APIs | Evaluate a reactive library against the specific flow and backpressure needs |
| Broker-managed partitioned streams and durable state/recovery | Evaluate the stream-processing platform's actual delivery and state contracts; see [Deployment and resilience](../run/deployment-and-resilience.md) |
| Feeds, lifecycle, threads and operational management around a processor | [Mongoose](../run/mongoose.md) or your own [embedding host](../run/embedding.md) |
| An externally recoverable business transaction | Application/storage/effect design; Fluxtion's [failure rules](../rules/index.md#r12) do not supply it |

These are different responsibilities, not a universal ranking. Compare required behaviour, deployment and operational cost on the same use case. A one-line stream and a broker-backed service do not make a useful unqualified speed comparison.

For target-compatible components outside the JVM, see the [native and WebAssembly examples and limits](../run/native-and-webassembly.md).

## Costs to accept

Check [licence and cost](../start/licence-and-cost.md) for runtime licensing, generation credits and the public terms.

Graph generation introduces a build step and the published compiler's [sign-in/data boundary](../build/sign-in.md). Dependency declarations and callback answers must match your intent. Your host still owns serial delivery, concurrency outside a processor, persistence and external effects. You need tests for those boundaries and for your business rules.

If generation must run inside your own infrastructure, establish availability before choosing that deployment. [Telamin's licensing page](https://telamin.com/licensing/) lists customer-deployed private generation under a production licence as **in development**. The published builder uses hosted generation today; setting a compiler URL is not an offer of an available private generator. [Sign-in and endpoints](../build/sign-in.md#in-ci) explains the distinction.

Use [performance evidence](../reference/performance.md) for the dated workloads it actually covers, then measure your application. Read [current limits](../reference/limits.md) before choosing a profile or composing processors. Start with a small representative test of speed, replay and correctness.

[Start with Claude on a Mac →](../start/with-claude.md) · [Start with Java and Maven →](../start/by-hand.md)
