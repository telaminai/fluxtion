# Deployment and resilience

**A Fluxtion processor runs your decisions. Your infrastructure keeps the application alive.** These responsibilities are separate, so the processor can run inside your existing Java application or in Mongoose.

## Who does what

| The processor | What surrounds it |
|---|---|
| Calls your components in the order fixed for its build | Delivers events serially on the owning thread |
| Holds application state in its node objects | Chooses what is saved, where and when |
| Calls configured outputs | Carries out database writes, messages and other effects |
| Emits the audit records enabled by its configuration | Retains those records and their matching build |
| Runs as a Java object in its host | Owns connections, threads, restart and replication policies |

The processor does not require its own server or a hosted-compiler call for each event. This does **not** mean that an application cannot open connections: your components and configured services can do so. Generating or interpreting a graph has a separate [compiler boundary](../build/sign-in.md#what-compilation-sends).

With the same build, starting state and ordered events, and consistent component behaviour, replay can reconstruct the same calls. Recovery must also control clocks, randomness and external answers. It must decide which effects to suppress or reconcile during replay.

## Where it can run

| Where | Good for | Start here |
|---|---|---|
| HTTP request/reply | A request that waits for a graph decision | [Receive requests over HTTP](http-requests.md) |
| Your Java application | An existing service, batch job or desktop program | [Embed in an application](embedding.md) |
| Mongoose | Configured feeds, sinks, lifecycle and operational controls | [Host with Mongoose](mongoose.md) |
| A consumer in your messaging or streaming system | Keeping that platform's delivery and recovery policies | Deliver with [`onEvent`](events.md) on the owning thread. This guide does not provide a broker-specific recovery example. |
| Native program | A command-line tool or short job without a JVM at run time | [Native build example](native-and-webassembly.md#native-program) |
| WebAssembly | Target-compatible logic in a browser or Node | [Developer example and limits](native-and-webassembly.md#webassembly) |

For an HTTP request that needs a response from the graph, see [Receive requests over HTTP](http-requests.md): the request thread waits while one owner runs the processor. A timeout does not undo work already started.

## Choose a recovery design

Choose by what may be lost and what may happen twice. None of these policies is automatically applied to every graph.

| Design | After a crash | What the application must arrange |
|---|---|---|
| Start empty | In-memory state is lost | Inputs that can rebuild it, or a requirement that permits the loss |
| Save application state and input position | Restore the last saved state; later inputs may be delivered again | A store, a compatible state format and a duplicate guard; see `PersistentNode` below |
| Retain and replay inputs | Rebuild from a known starting state | Ordered inputs, matching build, controlled external answers and a policy for outputs during replay |
| Commit state and effect in one database transaction | Both commit or neither does | All affected state and effects inside that transaction; plain Java object changes are not rolled back by the database |

An external payment or email is a different boundary. A crash between sending it and recording the outcome can leave an uncertain result. Use a stable effect identifier, receiver-side duplicate handling where available, and a way to reconcile uncertain outcomes. Fluxtion does not promise exactly-once external effects.

## The starter's optional PersistentNode

The Java starter has a ready component for the second design, `PersistentNode`. You say which state to save; after a restart it puts that back and skips deliveries it has already saved. **It survives an ordinary restart; it is not built to survive a power cut.**

Start each state-changing or publishing handler with `if (replayed()) return false;`. Use one `PersistentNode` per processor, or independent nodes: dependent nodes saved separately can restore inconsistent positions after a crash.

??? info "Details and limits"

    The Java starter includes the `svc-cache` dependency. Its node tool can create a subclass of `PersistentNode<State>` with `tools/new-node.sh Name --persist appState`. The subclass supplies `state()`, `restore(saved)` and `stateKey()`, and registers the named cache service. It saves **the state you return**, not every field or the whole graph.

    For Mongoose **1.4.0** with plugins **1.4.1**, the saved record contains the JSON state plus each feed's source epoch and position. With a positioned delivery, `@AfterEvent` registers a completion callback: the write happens when the delivery, including queued events, finishes, before acknowledgement. It is not a write after each nested event. Without a positioned delivery, it saves in the event-cycle cleanup instead.

    Start each state-changing or publishing handler with `if (replayed()) return false;`. The guard recognises a delivery whose feed, epoch and position are already covered by the saved state. It does not compare event contents or undo an external effect. A new source epoch or an event without a source position is not skipped. Queued work within a new delivery still runs. Restoring an older state format without trusted epoch information does not enable the skip guard.

    Use synchronous `JsonFileCache` writes (`asyncWrite: false`) without moving the cache onto an agent group. Each node writes its own record. Use one `PersistentNode` per processor, or independent nodes: a crash between dependent nodes' saves can otherwise restore inconsistent positions and skip work a downstream node still needs.

    The cache writes a temporary file and replaces the destination. It falls back to a non-atomic replacement if the filesystem does not support atomic moves; this code does not force the file or directory to stable storage. Do not infer a power-loss guarantee from a successful return. Test the actual filesystem and failure policy you intend to use.

    Generated and interpreted processors are the supported hosts for this pattern. The source explicitly excludes reliable persistence after a partial failure retried through a handwritten wrapper. Read the [released PersistentNode contract](https://github.com/telaminai/mongoose-plugins/blob/4c945d1617fbdc570593ba305af25ae269faaa7d/service/svc-cache/src/main/java/com/telamin/mongoose/plugin/svc/cache/PersistentNode.java) and [cache implementation](https://github.com/telaminai/mongoose-plugins/blob/4c945d1617fbdc570593ba305af25ae269faaa7d/service/svc-cache/src/main/java/com/telamin/mongoose/plugin/svc/cache/JsonFileCache.java) before relying on this pattern.

## Before relying on recovery

Stop the application before saving, after saving and after an effect. Deliver duplicates. Try damaged, partial and incompatible saved state. Compare the resulting outputs with expectations written beforehand. Test power loss separately if it matters: ending a process does not test what the disk retained.

Fluxtion and Mongoose do not automatically save an arbitrary graph, replicate its state to other machines or fail it over. They provide components on which an application can build its policy. Continue with the [checkpoint example](state-replay.md), [recovery responsibilities](../reference/limits.md#recovery-reference) and [current limitations](../reference/limits.md).
