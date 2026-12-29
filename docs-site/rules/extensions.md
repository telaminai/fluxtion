# Extensions to the core rules

<p class="lead">Use these declarations to refine matching, propagation and callback roles. The thirteen core rules remain the starting point.</p>

## Filters select matching handlers

An event implementing `Event` can supply an integer filter and a string filter. Matching integer handlers take precedence; string filters are considered only if no integer handler matches. This decision ranges over the event's class, superclasses and interfaces. Unfiltered handlers still match; `FilterType.defaultCase` runs only if no filtered handler of any accepted type matches. See [R1](index.md#r1).

`filterVariable` names a configured instance field. A `long`/`Long` filter must fit an int or the build refuses it with [FLX-1063](../troubleshooting/errors/FLX-1063.md). `Integer.MAX_VALUE` means no integer filter. Primitive/wrapper handlers cannot carry event filters because those values do not implement `Event`: [FLX-1064](../troubleshooting/errors/FLX-1064.md).

A known event type with no matching filter is distinct from an unknown type; [R2](index.md#r2) owns that boundary. A particular example's ordering of several handlers is not an extra promise between unrelated callbacks.

## References select ordering and triggering

| Declaration | Use |
|---|---|
| Ordinary node field, array or collection | Dependency ordering and ordinary propagation |
| `@NoTriggerReference` on a field | Retain dependency order but do not trigger from that reference |
| `@TriggerEventOverride` on a field | Select the reference that may trigger this node; other references retain ordering |
| `@PushReference` on a field | Reverse the dependency direction so the holder runs before the target it pushes into |

These are graph declarations. They do not intercept every Java field read or method call. Check [R4](index.md#r4) and [R8](index.md#r8), and reject cycles rather than attempting to break one with `@NoTriggerReference`.

## Inverted triggers and suppressed answers

`@OnTrigger(dirty = false)` runs when at least one triggering parent ran and answered no. A parent that did not run, or did not propagate, does not qualify. A yes from another parent neither enables nor cancels that no. A node may have normal and inverted triggers; each follows its own condition. Its own handler's answer does not gate an inverted trigger. [R6–R9](index.md#r6) define the final answer seen below the node.

`@OnEventHandler(propagate = false)` still runs its method but its answer counts as neither yes nor no: it triggers no child and tells no parent-update listener. The default `ALWAYS` cleanup can run; answer-dependent cleanup does not gain a yes/no from that suppressed method. [Services](../build/services.md) owns the analogous export controls.

## Parent update is a separate role

`@OnParentUpdate` takes the parent instance as its one parameter. By default it runs for the parent's final yes; `guarded = false` observes a parent that ran whatever its answer. A suppressed answer reports nothing. A read-only reference can still report parent updates. The callback runs after that parent's work and before this node's handlers/trigger, never in the middle of another node's visit.

Use `@OnParentUpdate("fieldName")` when the type does not identify the intended parent, or when two methods must observe the same parent. In the current release, two callbacks finding one parent only by type do not both run. Collections pass the actual parent member; several members can therefore call the same listener. Buffered batches instead report each handler call; see [buffering](../run/events.md#buffer-a-calculation).

Being notified through this role does not make the node itself “run” for `@AfterTrigger`, or give it a propagated trigger answer. [R10](index.md#r10) owns cleanup modes and [R12](index.md#r12) owns failure. Combining roles requires checking each role's condition, not counting methods once per object.

---


## Deliver and buffer events — reference detail {#delivery-reference}


### Deliver an event

Call `onEvent` on the thread that owns the processor. The [execution rules](../rules/index.md) define matching, propagation, cleanup, raised events and failure. The generated typed `onEvent` entries and `onEvent(Object)` both finish a waiting batch before their own event, including with re-entrancy support disabled. This also applies to an unknown event type: the waiting batch can do work even though that new event itself matches no node. A window’s `FixedRateTrigger` accepts `Object`, so a tick in a graph with that trigger is a known input; see [window ticks](../build/windows.md#time-advances-when-work-is-delivered).

Keep delivery serial within a processor. Concurrency between separately driven processors is a host concern; an API call is not a thread-safety guarantee.

### Buffer a calculation

`bufferEvent` runs matching handlers immediately. `triggerCalculation` then runs dependants and cleanup for the batch. Parent-update callbacks follow each buffered handler call; the final node answer is the OR of its handler answers, so a later false does not erase an earlier true. If the node's own trigger runs in calculation, its trigger answer takes over as [R9](../rules/index.md#r9) defines.

| Next call | Pending batch |
|---|---|
| `triggerCalculation`, `onEvent`, exported service | Calculated first |
| `start`, `startComplete`, `stop`, `batchPause`, `batchEnd` | Calculated first, as a separate cycle |
| `init`, `tearDown` | Answers discarded; handler mutations already made are not undone |

After a discarded batch, its emptied calculation remains open: the next calculation/event/service closes it and runs `@AfterEvent` once. Buffering is not a transaction. The [BufferAndTriggerExample](../test/examples.md) shows handler work before final calculation.

### Run a host action within a cycle

`runInEventCycle(auditEvent, action)` is for an operator action that needs a cycle of its own. The first argument supplies audit context and time; it is **not dispatched to nodes** and marks nothing changed. The action can raise events for subsequent cycles. A pending batch is calculated first.

The action cannot call its own processor's exported service, `bufferEvent`, `triggerCalculation`, `batchPause` or `batchEnd`: those calls throw `IllegalStateException`. Calling `runInEventCycle` inside an existing cycle is also refused. Deferred lifecycle calls follow the lifecycle guide.

If the action itself throws, its queued events and work queued by close are discarded. The cycle normally closes as completed, with `@AfterEvent` and auditor completion, and no `@AfterFailedEvent`; the host exception is returned to the caller. Only a failure during close makes that close a failed cycle, and is suppressed on the action's exception. A queued event that fails during normal draining instead follows [R12](../rules/index.md#r12).

Older processors can inherit an interface default that throws `UnsupportedOperationException` without running the action. Check the generated artifact you deploy. An external administration interface should select an allowed command and arguments, never pass arbitrary code. Audit context is recorded, so keep secrets out of its textual representation.

## Manage processor lifecycle — reference detail {#lifecycle-reference}


| Host call | Node role | Dependency order |
|---|---|---|
| `init()` | `@Initialise` | Parents before children |
| `start()` | `@Start` | Parents before children |
| `startComplete()` | Completion of startup | After the host has started the required components |
| `stop()` | `@Stop` | Children before parents |
| `tearDown()` | `@TearDown` | Children before parents |
| `batchPause()` / `batchEnd()` | `@OnBatchPause` / `@OnBatchEnd` | The documented batch boundary; not an event-delivery API |

Each lifecycle call, including start completion and batch calls, then invokes the graph's `@AfterEvent` methods. Their role is defined by [R10](../rules/index.md#r10). Do not treat every `@AfterEvent` invocation as evidence of a business input.

### Initialisation is a real boundary

Construct a generated processor, configure anything that must exist before its first record, then initialise it. In particular, a binary audit sink must be installed before `init()`. `DataFlowBuilder...build()` initialises for you; avoid an accidental second initialisation. The lifecycle methods are not an idempotent start/stop service.

The generated processor delivers context in its constructor, before `@Initialise`; do not dereference it in a node constructor. Look up runtime nodes after initialisation instead of inspecting the instance passed to a generator: generated code can construct new instances. Set a synthetic clock after every `init()`, which restores the wall clock. See [context](../run/context.md) and [clocks](../build/windows.md).

An infrastructure registration may arrive after initialisation. Arrange [service registration](../build/services.md) explicitly before work that needs it. Graph dependencies constrain lifecycle order too; unrelated nodes have no application-defined sibling order.

### Calls requested during an event

`start`, `startComplete`, `stop` and `tearDown` requested from a node return immediately and run after the current cycle and cleanup, in the queue with raised events. If that event fails, requested stops are retained and run before the error reaches the caller; other deferred work is discarded as [R12](../rules/index.md#r12) specifies. A stop is retained once per request, not coalesced into a guaranteed single cleanup.

The interaction with pending buffered inputs belongs to [deliver and buffer events](../run/events.md#buffer-a-calculation). A [processor used as a node](../build/processors-as-nodes.md) receives lifecycle from its outer processor: do not drive it twice.

`LifecycleCallback` in the [examples catalogue](../test/examples.md) demonstrates these hooks. Test resource acquisition/release and repeated failure paths in your own host.

## Export and register services — reference detail {#service-reference}


| Direction | Declaration | Host API |
|---|---|---|
| Host calls graph | A node declares `implements @ExportService X` (the annotation is on that type use) | `getExportedService()` or `getExportedService(Class)` |
| Graph uses host | `@ServiceRegistered`, optionally `@ServiceDeregistered` | `registerService` and `deRegisterService` after initialisation |

### Export a command interface

Each outside call is one processor cycle. A `void` result reports change; a `boolean` result decides propagation. Only those return types are supported: other types produce [FLX-1002](../troubleshooting/errors/FLX-1002.md). The Boolean returned to the **caller is always true**; read a node value or a sink to obtain a business result.

`@ExportService(propagate = false)` suppresses propagation for the interface. `@NoPropagateFunction` on the implementing method suppresses it for that method. Put it on the implementation: the interface-method placement has a generated/interpreted difference in the current release. The [catalogue's ServiceExportExample](../test/examples.md) is the starting example.

A node calling another node directly makes an ordinary Java call. It does not start another processor cycle. Calling the current processor's exported service from inside its own event is refused with `IllegalStateException`; the method is not entered. A method serving both export and trigger roles is subject to [R3](../rules/index.md#r3) separately for each role. Failure follows [R12](../rules/index.md#r12), not transactional rollback.

### Register infrastructure after initialisation

A one-argument registration callback takes the service type. With no annotation value it receives services registered without an explicit name (the default name is the service class's canonical name); `@ServiceRegistered("hot")` selects that explicit name. Add a second `String` parameter to receive every registration of that type and its actual name. For a two-argument callback, the annotation's name is ignored. The same selection rules apply to `@ServiceDeregistered`.

Callbacks selected by name run before the two-argument callbacks of that type. Registration calls them immediately; it does not need a business event.

Registering another implementation does not deregister the previous one. The node decides what to keep. Use `@ServiceDeregistered` to drop a removed service. This is also the right boundary for supplying a real client in production and a deterministic test double in tests.

Keep credentials in the runtime service rather than graph configuration; see [what compilation sends](../build/sign-in.md#what-compilation-sends).

### Observe the boundary

An exported call is named `SimpleInterfaceName.method(parameterTypes)` in its audit context. Colliding simple interface names use canonical names. A record still depends on [audit configuration](../observe/audit.md); an unlogged, untraced node need not produce one. The display name is evidence about an invocation, not the method's returned business value.

## Use runtime context — reference detail {#runtime-context-reference}


`DataFlowContext` gives nodes access to context parameters, the event dispatcher and dirty-state monitoring. A generated processor delivers it to context listeners in its constructor, before `init()`; save the reference then, and use services after their documented registration boundary. A node constructor runs before that context callback, so it must not dereference the context. [Lifecycle](../run/lifecycle.md) owns the order.

### Parameters and names

The `ContextParamInput` example adds context parameters before `start()`, then reads them in `@Start`. Updating a parameter changes what a subsequent read observes; it is not itself a new business event. The [catalogue](../test/examples.md) contains the source and command.

`lookupInstanceName(node)` returns the graph name: an explicit name supplied to `addNode`, or a generated one. A node may be called `event` or `typedEvent`; generated Java can rename its field while preserving the graph name. Two nodes with the same graph name are refused with [FLX-1005](../troubleshooting/errors/FLX-1005.md).

### Raise follow-on work {#raise-follow-on-work}

`EventDispatcher` exposes three single-event entry points:

| Method | Effect |
|---|---|
| `processReentrantEvent(event)` | Put the event at the front of queued work; current merge work completes first |
| `queueReentrantEvent(event)` | Put the event at the back of queued work |
| `processAsNewEventCycle(event)` | Call the owning processor's `onEvent`: while a cycle is open, the event waits at the back; otherwise it runs immediately |

During ordinary event processing they follow [R11](../rules/index.md#r11): the current cycle finishes before a raised event begins. Splitting one string into several integer events first finishes the string cycle, then processes the integers in their raised order.

`init()` is different: `processAsNewEventCycle` can dispatch immediately from an initialisation callback, before later nodes are initialised. Arrange initial input delivery after the host's `init()` returns; do not assume the event queue makes initialisation safe.

### Explicit dirtiness is a specialised control

`DirtyStateMonitor` can mark a value dirty before a calculation. Read a dirty flag inside the event or before `triggerCalculation`; after calculation the generated and interpreted forms differ in whether a flag is still visible. Do not use a post-calculation dirty flag as an application result. Prefer a named output or explicit value assertion.

Use [registered services](../build/services.md) for host clients and test doubles. [Windows and clocks](../build/windows.md) owns clock replacement, and [event delivery](../run/events.md) owns when a calculation happens. No context API makes mutable application state safe for simultaneous callers.
