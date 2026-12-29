# Glossary

| Term | Meaning and owner |
|---|---|
| Event | An input object delivered to the processor; [delivery](../run/events.md) |
| Node | An object included in a graph, possibly holding state; [declaration](../build/nodes.md) |
| Dependency | A declared ordering relationship between components; [R4](../rules/index.md#r4) |
| Graph / DAG | The directed, acyclic dependency structure used to arrange calls; [overview](../understand/what-fluxtion-does.md) |
| Handler | An input callback selected by type and filters; [R1](../rules/index.md#r1) |
| Trigger | A callback enabled by the relevant parents' answers; [R8](../rules/index.md#r8) |
| Change answer | A callback's Boolean propagation answer; void can count as yes; [R6](../rules/index.md#r6) |
| Cleanup | After-trigger, after-event or failure callbacks with separate conditions; [R10](../rules/index.md#r10), [R12](../rules/index.md#r12) |
| DataFlow | The runtime processor API, and informally the graph it executes; [API index](dataflow.md) |
| DSL | The Java builder API for connecting stream operations; [build a flow](../build/dataflow.md) |
| Deterministic execution | The scoped repeatability of calls defined on [Home](../index.md#what-deterministic-means-here) |
| AOT | Work performed ahead of execution; Fluxtion graph generation is distinct from a JVM native-image compilation; [why compile](../understand/why-compile.md) |
| Audit record | Configured evidence emitted for a cycle, subject to capture coverage; [audit](../observe/audit.md) |
| Invocation trace | A recorded callback occurrence, distinct from the values a node writes; [audit](../observe/audit.md) |
| Replay | Re-executing reconstructible inputs from a stated initial state with controlled effects/environment; [state and replay](../run/state-replay.md) |
| Processor part | A processor used as a node of an outer processor; [composition limits](../build/processors-as-nodes.md) |
| Ensure build | A generation-input check deciding reuse or regeneration; [compile](../build/compile.md) |

Terms here point to their single explanation. “Changed” is not a universal field-mutation detector, and “deterministic” does not make clocks, randomness or external services repeat by themselves.
