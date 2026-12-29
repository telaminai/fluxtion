# Event Processor Model

Fluxtion is based on DataFlow programming, expressing computations as a graph of values and the dependencies between them. A DataFlow in Fluxtion is a deterministic event processor constructed from a directed acyclic graph (DAG) of stateful components.

Execution order and propagation paths are derived from the dependency structure rather than explicitly defined by the developer. This derivation process is referred to as execution inference, where propagation paths and execution order are computed from the dependency graph at build time. Instead of telling the program when to recompute, you describe how outputs depend on inputs. When inputs change, the runtime updates only what is needed in a single, topologically ordered pass.

!!! warning "Thread safety"
    EventProcessors are not thread safe; a single event should be processed at one time.

### Key ideas

- **Push-based**: Events push changes through the graph; no polling.
- **Incremental updates**: Only affected nodes recompute when an event arrives.
- **Deterministic order**: Execution follows a topological order derived from the graph.
- **Bounded side effects**: State changes occur only within declared nodes, making behavior easier to reason about and test.

### Mental model

A DataFlow behaves like a spreadsheet:

- components are cells
- dependencies are formula references
- updates propagate only to affected components

When an input changes, only the dependent parts of the graph are recomputed, in a fixed and deterministic order.

### Structural model

The processor is represented as a directed acyclic graph (DAG):

- nodes represent stateful components
- edges represent dependencies
- execution order is derived via topological sorting

This ensures that all dependencies of a node are evaluated before the node itself executes.

This guarantees glitch-free propagation: each node observes a fully resolved upstream state.

## Why it matters for streams

- **Minimal work**: DataFlow ensures each event triggers the minimal work to keep outputs correct, which is essential for processing unbounded sequences of events.
- **Predictability**: Determinism reduces race conditions and surprises common in async callback chains.
- **Transparency**: Explicit dependencies make performance and correctness more predictable.

## Event dispatch rules

Event propagation follows these rules:

- Top-level event handlers are invoked with the input event
- A handler returns a boolean indicating whether propagation should continue; a `void` handler or trigger counts as a
  change
- Dependent nodes are notified only after all parent nodes complete
- Each handler and trigger method of a node is invoked at most once per event cycle; a method that is both an
  exported method and a trigger, at most once in each role
- Execution follows strict topological order; between nodes that do not depend on each other the build fixes one
  order that every form follows; it is not promised and may change with any build, so declare a reference if you need one
- Nodes not connected to the active event path are not invoked
- Propagation continues recursively through dependent nodes
- Dependencies may be direct or indirect (via reference chains)
- After the event-in phase, the after-event phase runs children first: `@AfterTrigger` on nodes that ran, then
  `@AfterEvent` on every node
- An event a node raises during an event waits until the event is complete, then runs as an event of its own

The graph's references must not form a cycle. That does not limit what a design can express: a node that needs to see
the result of a node below it raises an event, and the result arrives in the next event. See
[Events raised during an event](imperative/triggering.md#events-raised-during-an-event) and
[The life of a single event](../home/execution-model.md#the-life-of-a-single-event).

## Construction model

The processor is constructed using dependency injection principles:

- components declare dependencies through fields, constructors, or annotations
- the system builds the dependency graph from these relationships
- event handlers and trigger methods define propagation entry points

No separate coordination logic or pipeline definition is required.

## Common patterns

- **Per-key state**: Maintain state per entity (user, device, symbol) and propagate updates only to dependent calculations.
- **Windows and aggregations**: Compute moving averages, counts, or sums; update incrementally.
- **Joins and enrichment**: Merge streams by key and derive new signals.
- **Alerting**: Trigger alerts when derived signals cross thresholds.
