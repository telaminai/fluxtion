# DataFlow API index

Use the guide for meaning and the [runtime 1.2.0 Javadoc](https://javadoc.io/doc/com.telamin.fluxtion/fluxtion-runtime/1.2.0/index.html) or [builder API 1.2.0 Javadoc](https://javadoc.io/doc/com.telamin.fluxtion/fluxtion-builder-api/1.2.0/index.html) for exact overloads and types. Generation uses `DataFlowBuilder`; the resulting runtime object is a `DataFlow`.

| Operation family | Entry points to look up | Guide |
|---|---|---|
| Subscription | `subscribe`, primitive subscriptions, `subscribeToNode` | [Build a flow](../build/dataflow.md), [combine](../build/combine.md) |
| Transform and observe | `map`, primitive mappings, `push`, `peek`, `console`, `sink` | [Build a flow](../build/dataflow.md), [console tokens](console.md) |
| Select | `filter`, `hasChangedFilter`, `hasMapChanged` | [Trigger controls](../build/trigger-controls.md), [limits](limits.md) |
| Stateful reduction | `aggregate`, `Aggregates`, `Collectors` | [Group and aggregate](../build/groups.md) |
| Keyed values | `groupBy`, `groupByToList`, `groupByToSet`, `mapValues`, `filterValues`, `changedKeyValues`, `changes` | [Group and aggregate](../build/groups.md) |
| Join | `JoinFlowBuilder`, inner/left/right/outer join | [Group and aggregate](../reference/dataflow.md#keyed-operations) |
| Window | `tumblingAggregate`, `slidingAggregate`, `slidingAggregateByCount`, grouped windows | [Windows](../build/windows.md) |
| Timing controls | `updateTrigger`, `publishTrigger`, `publishTriggerOverride`, `resetTrigger` | [Trigger controls](../build/trigger-controls.md) |
| Bridge to a node | `flowSupplier`, `mapFromSupplier`, `subscribeToNode` | [Combine](../build/combine.md) |
| Runtime entry | `onEvent`, `bufferEvent`, `triggerCalculation`, `runInEventCycle` | [Events](../run/events.md) |
| Host bindings | `addSink`, exported and registered services | [Services](../build/services.md), [embedding](../run/embedding.md) |

A null map result stops propagation down that path. Method-reference receivers can become graph nodes and equal receivers can share one node; capturing lambdas are a different construction. Avoid assuming two equal mutable collections remain independent graph components. [Declare nodes](../build/nodes.md) owns identity and dependency construction.

The [1.2.0 upgrade note](../releases/upgrade-1.2.0.md) covers changes to mutable collection filters, joins, trigger placement, merge and flatMap ordering. Use the [example catalogue](../test/examples.md) for executable examples rather than treating signature notation as a runnable program.

---


## Keyed operations {#keyed-operations}

| Operation | Meaning |
|---|---|
| `groupBy` with an aggregate | Keep an aggregate for each key |
| `groupByToList` / `groupByToSet` | Keep repeated values / distinct values |
| Reduce | Combine keyed results into a further aggregate |
| Inner join | Keys represented on both sides |
| Left / right join | Keep the selected side, with the other side when present |
| Full outer join | Keys represented on either side |

A join's pair holds the left and right values. Use a mapping function to produce your application's result, and decide explicitly how absent values are represented. The current join change check compares with the value last emitted for that key, including supported mutable collections. Custom mutable objects cannot be copied generically; a sliding window can therefore emit them again on each roll. See [current limitations](limits.md) and the [1.2.0 migration guide](../releases/upgrade-1.2.0.md).

## Control update, publish and reset — reference detail {#trigger-control-reference}


These are DSL operator controls. Node triggers and their Boolean answers are defined once in [R6–R9](../rules/index.md#r6).

| Control | Effect |
|---|---|
| `publishTrigger(signal)` | Adds a notification alongside ordinary publication |
| `publishTriggerOverride(signal)` | Replaces ordinary publication; the signal publishes the current value |
| `updateTrigger(signal)` | Makes the signal control computation, using the current input; it does not queue every missed input |
| `resetTrigger(signal)` | Resets the stateful operation according to its reset contract |

### When reset shares a cycle

If reset coincides with publish, publish override or update, the operation first computes and publishes what it would without reset, including the current input or window roll. It then resets before the next input. Until that next input, `get()` still gives the published value.

Reset alone discards an input from the same cycle, regardless of callback order, clears the state and publishes the reset value when there is one. An aggregate may publish zero or an empty collection; a null value and a not-yet-full count window publish nothing. A stateless operation retains its current value. A time-window reset starts its grid from the reset time, except a grouped tumbling window keeps its grid.

The checked [odd/even count example](../build/groups.md) demonstrates an empty map after reset. Use it as one concrete operator contract, not as a rule for every DSL step.

### Filters remember the last value that passed

A filter evaluates its predicate on input, or on update when it has a value. Publication uses its last passing value. With an update or publication override, input alone does not publish. Reset clears that value and sends no notification below the filter; downstream functions are not called until a value passes again.

A downstream step can still retain its own last value and publish it on its own trigger. The filter keeps a reference, not a deep copy: a later mutation of that object can be visible. Test mutable values explicitly.

### Unsupported placements

Runtime 1.2.0 rejects trigger overrides on `merge`, `flatMap` and subscription entry points where they cannot implement the advertised contract. `peek` and `auditLog` support only `publishTrigger`. Use the [diagnostic index](../reference/diagnostics.md) to follow the exact build error, and the [API index](../reference/dataflow.md) to select a supported operator.
