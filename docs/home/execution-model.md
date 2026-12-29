# Execution model
---

Fluxtion processes events through a directed acyclic graph (DAG) of nodes. The engine moves coordination from **runtime → compile time** by analyzing dependencies at build time and generating an optimized execution plan.

## The Spreadsheet analogy

A DataFlow is like a **spreadsheet on steroids**.
- **Nodes** are formula cells.
- **Dependencies** are cell references.
- **Events** are cell updates.

In a spreadsheet, you don't tell the engine *how* to recompute; you just define the formulas and their relationships. The engine calculates the global set of relationships and manages recalculation when any cell is updated. This delegating of the mechanical but difficult task of calculating global dependencies to an algorithm allows for systems that are complex but very predictable.

## Core concepts

- **Event**: An input object delivered to the graph via `DataFlow.onEvent(...)` or a bound source.
- **Node**: A unit of computation with inputs (dependencies) and optional outputs. Nodes can be stateless or stateful.
- **DAG**: The dependency graph built by the builder; edges indicate that downstream nodes depend on upstream results.
- **Dispatch**: On each event, Fluxtion schedules only nodes impacted by that event and runs them in a precomputed topological order.
- **Sink**: A terminal node that publishes results (e.g., to logs, collections, metrics, or external systems).

## The Specialist Execution Graph (SEG)

Fluxtion builds a **Specialist Execution Graph (SEG)** by analyzing your object graph at construction time. This pre-calculated dispatch logic provides several guarantees:

- **Topological dispatch**: Nodes are invoked in a strict upstream-to-downstream order. Between nodes that do not
  depend on each other the build fixes one order and every form follows it; it is not promised and may change with any
  build, so declare a reference if you need one. See [Order of nodes that do not depend on each other](../reference/imperative/triggering.md#order-of-nodes-that-do-not-depend-on-each-other).
- **At-most-once per node per event**: Each handler and trigger method of a node is invoked at most once per event
  cycle, however many parents changed, eliminating duplicate work and glitches. A method that is both an exported
  method and a trigger runs at most once in each role.
- **Incremental recomputation**: Only nodes connected to the executing root event handler are triggered. Unaffected subgraphs do not run.
- **Deterministic order**: Repeated runs over the same graph and event sequence are bit-for-bit identical.

```mermaid
flowchart LR
    subgraph Input
        E[Event]
    end
    subgraph Graph
        A[Node A]
        B[Node B]
        C[Node C]
        D[Node D 'sink']
    end
    E --> A
    E --> B
    A --> C
    B --> C
    C --> D
```

## The life of a single event

One call of `onEvent(event)`, in order:

1. **Waiting work first.** If buffered events wait for a calculation, that batch is finished first, as a call of its
   own. If the processor is already handling an event (the call comes from a node, or from a `runInEventCycle`
   action), the event is queued instead and step 6 runs it.
2. **The audit record opens** for the event, and the clock takes the event's time.
3. **Event-in phase, parents first.** Node by node in the graph's order:
    - a node's `@OnParentUpdate` methods are told as soon as that parent has finished: guarded ones when the parent's
      final answer was yes, `guarded = false` ones whenever it ran;
    - its `@OnEventHandler` methods for the event run;
    - its `@OnTrigger` methods run if a parent that can trigger it ran and said yes (`dirty = false`: said no).
    A `true` (or a `void` method) means "I changed"; `false` stops the change there.
4. **After-event phase, children first.** First each `@AfterTrigger` method that is due on a node that ran (by its
   mode: `ALWAYS`, `TRIGGERED` or `NO_CHANGE`), then every `@AfterEvent` method. Every decision of the event has been
   made by now, so this is the place for side effects that need the event's final state.
5. **The audit record closes**, and the change flags are reset.
6. **Raised events run.** Events raised during the event, and `stop()`, `start()`, `startComplete()` or `tearDown()`
   called by a node, run now, one by one, each as an event of its own with its own record and its own after-event
   phase.

An event of a type no node handles runs nothing, not even `@AfterEvent`. If a node's method throws, the rest of the
event is skipped, the `@AfterFailedEvent` methods run, the raised events are dropped (a requested `stop()` still runs)
and the caller gets the node's exception; see [Failed event cycles](../runtime/failed-event-cycles.md).

`init`, `start`, `startComplete`, `stop`, `tearDown`, `batchPause`, `batchEnd` and an exported service call each end
with the same after-event phase. `@OnBatchEnd` runs only when the host calls `batchEnd()`, so it marks the end of a
group of events the host chooses.

Each step, with an example and its output:
[How events run](../how-events-run.md),
[callbacks](../reference/imperative/callbacks.md),
[triggering](../reference/imperative/triggering.md),
[buffering](../runtime/buffer-and-trigger.md).

## Interpreted vs Compiled graphs

Fluxtion supports two execution styles to balance development speed with production performance.

### Interpreted graph
Built at runtime using the **DataFlow-Builder**. It runs in an interpreted mode for local development, prototyping, and fast iteration.

### Compiled (AOT) graph
The **DataFlow-Compiler** takes the output from the builder and generates specialized Java source code or bytecode. This **Ahead-Of-Time (AOT)** container removes runtime interpretation overhead, reflection, and proxying. Compiled DataFlows typically deliver **10x performance gains** over interpreted mode.

## Thread safety and concurrency

Fluxtion is designed for **single-threaded deterministic execution** within a single processor.

- **EventProcessors are not thread-safe**: A single event should be processed to completion before the next event is delivered.
- **Parallelism via partitioning**: Scale-out is achieved by running multiple independent DataFlow instances (e.g., one per partition/shard), managed by a runtime like [Mongoose](fluxtion-with-mongoose.md).

## Related reading

- [Deterministic coordination](../reference/deterministic-coordination.md)
- [Why Fluxtion exists](why-fluxtion.md)
- [Event Processor Model](../reference/event-processor-model.md)
