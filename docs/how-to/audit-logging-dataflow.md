# How-to: Audit logging in a DataFlow (structured logs and tracing)
---

Fluxtion provides a built-in structured audit logging subsystem for DataFlow graphs. Nodes can emit key/value pairs
(KV) that are aggregated into per-node records and published in the order the graph executes, giving you a clear,
readable, and machine-parseable trace of what happened for each event.

This guide explains:

- How the audit logging subsystem works (EventLogger, EventLogManager, LogRecordListener) and the audit contract (EventLogSource)
- Structured logging: machine- and human-readable output
- Topological ordering of records to show the execution path
- Method tracing versus entry levels (what `addEventAudit(level)` and `setAuditLogLevel` each change)
- Zero-GC behavior (buffer reuse)
- How to enable it at build time and configure it at runtime
- A runnable example you can study and run

This logging subsystem is implemented as an Auditor in the sense described in the guide:

- See: Monitoring and metrics with Auditors: [monitoring-dataflow-runtime.md](monitoring-dataflow-runtime.md)

## What is emitted and why it’s useful

- Per-node log records composed of KV pairs that the node writes while handling an event
- Records are emitted in the order things ran: the forward pass in topological order, then the `@AfterTrigger`
  methods and the `@AfterEvent` methods on the way back (see [Reading nodeLogs](#reading-nodelogs))
- Results are both human-readable in logs and safe for downstream machine parsing
- With method tracing on, a record also names every node method that ran, even when the node wrote no KV pairs

This gives you a simple, low-friction way to:

- Diagnose why a particular decision was made
- Reconstruct the path taken for a given event
- Feed structured data into your log aggregator or SIEM

## How it works

Key runtime components (source code links):

- EventLogManager (auditor that aggregates and emits
  records): [EventLogManager.java]({{fluxtion_src_runtime}}/audit/EventLogManager.java)
- EventLogger (node-local KV writer): [EventLogger.java]({{fluxtion_src_runtime}}/audit/EventLogger.java)
- EventLogSource (nodes that can log): [EventLogSource.java]({{fluxtion_src_runtime}}/audit/EventLogSource.java)
- EventLogNode convenience base: [EventLogNode.java]({{fluxtion_src_runtime}}/audit/EventLogNode.java)
- Control event for level/time
  formatting: [EventLogControlEvent.java]({{fluxtion_src_runtime}}/audit/EventLogControlEvent.java)

## The audit contract

**A node's appearance is automatic; its values are not.** Two different things put a node in a record:

- *Method traces.* The generated processor tells every auditor of each node method it calls (`Auditor.nodeInvoked`).
  With method tracing on, `EventLogManager` writes that call as an entry (`method`, `annotation`), whatever the node
  is. With tracing off, nothing is written for it.
- *Values.* A node's own key/value pairs are written only through an `EventLogger`, and a node gets one only if it is
  an `EventLogSource`. The processor registers every node with each auditor (`Auditor.nodeRegistered`; a generated
  processor does this when it is constructed, an interpreted one in `init()`), and `EventLogManager` calls
  `setLogger(EventLogger)` on each node that implements `EventLogSource`. A node that
  is not one records nothing of its own, however it is written.

**The contract is one interface method**, `void setLogger(EventLogger log)` on `EventLogSource`. There are three equal
ways to meet it:

1. implement `EventLogSource` and keep the logger in a field (use this when the class already extends a domain base
   class);
2. extend `EventLogNode`, which implements it and gives a protected `auditLog` field;
3. extend a Fluxtion base class that already extends `EventLogNode`, such as `BaseNode`, `NamedBaseNode` or
   `SingleNamedNode`.

```java
public static class Keyed implements EventLogSource {
    private EventLogger auditLog = NullEventLogger.INSTANCE;

    @Override
    public void setLogger(EventLogger log) {
        auditLog = log;
    }

    @OnEventHandler(filterString = "x")
    public boolean onX(Tick tick) {
        auditLog.info("cb", "onX").info("v", tick.value);
        return true;
    }
}
```

**`EventLogger` is fluent and typed.** Each of `error`, `warn`, `info`, `debug` and `trace` takes a `String` key and a
`String`, `boolean`, `int`, `long`, `double`, `char` or `Object` value, and returns the same logger, so calls chain.
Prefer the typed overload: numbers stay numbers in the record and in the binary format. Repeated calls append; they
never overwrite an earlier pair (see [Reading nodeLogs](#reading-nodelogs)). `infoText` and its siblings keep a value
a String however it looks (see `textEncoding` below).

**Calling it when audit is off is safe.** The logger field starts as `NullEventLogger.INSTANCE`, which discards
writes, so a node in a graph with no event audit, or used outside any graph, logs without a check and without a
`NullPointerException`. Do not guard the calls. The build warns with
[FLX-1008](../troubleshooting/errors/FLX-1008.md) when a graph has `EventLogSource` nodes and no event audit.

**Audit is off by default.** A graph records nothing until it is built with an event audit (below). A build that
passes therefore proves nothing about what is recorded: read a record.


Lifecycle:

1. When nodes are registered (see [The audit contract](#the-audit-contract)), EventLogManager injects an EventLogger
   into each EventLogSource.
2. During event processing, nodes write KV pairs to their EventLogger (info/debug/warn/error, plus typed KV helpers).
3. EventLogManager aggregates the KV pairs per node into a structured LogRecord.
4. After processing, the record is published, in the order things ran, to a LogRecordListener that you can attach
   (e.g., to Log4j2). With tracing off, a record in which nothing was written is not published.

Mermaid sketch of dataflow and logging path:

```mermaid
flowchart LR
    subgraph DataFlow
        O[OrderEvent] --> E[EnricherNode]
        E --> R[RiskCheckNode]
    end
    E -- KV pairs --> L[EventLogManager]
    R -- KV pairs --> L
    L -- LogRecord_topological_order --> P[LogRecordListener_Log4j2]
```

Zero-GC note: LogRecord buffers are reused per event cycle and reset after emission, avoiding per-event allocations.

## Node code: writing structured KV pairs

Nodes implement EventLogSource directly or extend EventLogNode (or a base class such as NamedBaseNode that extends
it) so an EventLogger is available.
Excerpt adapted from the demo Enricher node:

```java
public class EnricherNode extends NamedBaseNode {

    private EnrichedOrder lastEnriched;

    @OnEventHandler
    public boolean onOrder(OrderEvent order) {
        double notional = order.qty() * order.price();
        lastEnriched = new EnrichedOrder(order, notional);
        // Structured logging: node-local KV pairs aggregated by EventLogManager
        auditLog.info("event", order.toString())
                .debug("calc", "enrich")
                .info("symbol", order.symbol())
                .info("notional", String.valueOf(notional))
                .info("enrichedNotional", lastEnriched.notional);
        return true;
    }
}
```

Notes:

- The node name found in the record corresponds to the instance name in generated code. You can set it for readability.
- Typed KV helpers exist (boolean/int/long/double/char) to avoid conversions.

## Sample YAML log output and topological order

Below is the actual YAML-style record structure captured in the audit-logging-demo (trimmed to a single event). It matches the fields emitted by the demo:

```yaml
eventLogRecord:
    textEncoding: QUOTED_SCALARS
    eventTime: 2025-10-10T12:28:20.572+01:00
    logTime: 2025-10-10T12:28:20.572+01:00
    groupingId: null
    event: OrderEvent
    eventToString: OrderEvent{id='o1', symbol='AAPL', qty=100, price=210.5}
    thread: main
    nodeLogs:
        - enricher: { event: "OrderEvent{id='o1', symbol='AAPL', qty=100, price=210.5}", symbol: AAPL, notional: 21050.0, enrichedNotional: 21050.0}
        - riskChecker: { calc: risk, orderId: o1, notional: 21050.0, limit.ok: true}
        - simulatedFailer: { calc: fail-check, orderId: o1}
    endTime: 2025-10-10T12:28:20.573+01:00
```

How to read this YAML:

- eventLogRecord: Root object for one processed event’s audit data.
- textEncoding: Present, as the first line, only on a record holding a double-quoted value. A string value that a YAML reader would misread written bare — here the enricher's `event`, whose commas would split the entry — is written as a YAML double-quoted scalar (escapes `\\` `\x22` `\n` `\r` `\t` `\0` `\uXXXX`), and the marker tells a reader to decode it. Typed-looking strings (`5000`, `true`, `null`, a date, a time such as `12:30:00`, an ISO timestamp) are written bare and read with YAML/Analyser typing, as before; only structurally unsafe text is quoted. A `:` breaks structure only before a space or at the end, so times, timestamps and URLs stay bare. To log a value that must stay a String however it looks — an id such as `472.1`, which as a number would equal `472.10` — use `auditLog.infoText("opId", id)` (also `errorText`, `warnText`, `debugText`, `traceText`, `logText`); don't pre-quote it. Libraries supporting runtimes from before this API can detect it with `EventLogger.class.getMethod("infoText", String.class, CharSequence.class)`. Records with no quoted value omit the line and are unchanged from earlier releases. Header fields such as `eventToString` run to the end of their line, so commas and braces there stay plain.
- eventTime: Timestamp near the start of processing for this event (format depends on the configured time formatter).
- logTime: Timestamp when the record was written by the logging pipeline.
- groupingId: Optional correlation/group id if provided by your application; null when not set.
- event: Short event type label.
- eventToString: Full string form of the event for quick human inspection. For a call of an exported service it names
  the method as `OrderService.submit(int)` (see [How a call is named](../reference/service/service-export.md#how-a-call-is-named)).
- thread: The processing thread name.
- nodeLogs: Ordered list of node outputs in the order they were written. Each list item is a mapping where the key is the node name and the value is that node’s flat KV map. A node can have more than one item; see below.
- endTime: Timestamp at the end of processing for this event — a second clock reading, taken by every profile
  except `LOW_LATENCY_AUDIT`, which elects not to collect it (see [performance profiles](../reference/performance-profiles.md#what-each-profile-costs)).

## Reading nodeLogs

One list, in the order things ran:

1. the forward pass: event handlers, triggers and parent-update callbacks, in topological order;
2. the `@AfterTrigger` methods, dependants first;
3. the `@AfterEvent` methods, dependants first.

A new item starts where the direction turns, before the first after-method of steps 2 and 3, so a node's
forward values and the values its after-methods write are never in one item. When the event fails, the
`@AfterFailedEvent` methods run in place of what is left, and a new item starts before them too. With tracing
off, a node that logs in its handler and again in its `@AfterTrigger` method has two items:

```yaml
    nodeLogs:
        - pricer: { mid: 101.5}
        - pricer: { afterTrigger: reset}
```

**An item does not mean the node reacted to the event.** `@AfterEvent` methods run on every event, whether
or not the event reached the node, so a node that logs there has an item on every record. With tracing on,
every `@AfterTrigger` and `@AfterEvent` call is traced like any other, with `method` and `annotation`, and
the `@AfterEvent` traces are on every record too. To tell whether a node reacted, look for its forward items
(an `annotation` of `OnEventHandler`, `OnTrigger`, `OnParentUpdate` or `ExportService` when tracing is on),
not for any item of the node.

**An item is one run of consecutive writes by one node.** Within the forward pass, a node whose callbacks run one
after another, with no other node writing between them, writes into one item, so a key can appear twice in an item.
`AuditEntries` has a node `keyed` with a filtered handler `onX` and an unfiltered handler `onAny` for the same event
type, and an `@AfterTrigger` method; a dependant `silent` that logs nothing; and a node `closer` that logs in `@Start`
and `@AfterEvent`. Built with `addEventAudit(LogLevel.DEBUG)`, so tracing is off at the default entry level INFO:

```yaml
start():
  event: LifecycleEvent
  eventToString: Start
      - closer: { cb: start}
      - closer: { cb: afterEvent}
onEvent(Tick x 1):
  event: Tick
  eventToString: Tick x 1
      - keyed: { cb: onX, v: 1, cb: onAny, v: 1}
      - keyed: { cb: afterTrigger}
      - closer: { cb: afterEvent}
```

The two handlers share one item with the keys `cb` and `v` repeated; the `@AfterTrigger` and `@AfterEvent` values are
items of their own, because the direction turned. A YAML 1.2 parser that rejects duplicate keys rejects such an item,
and a lenient one keeps only the last pair of each key. Read an item as an ordered list of pairs, or log a distinct key
per callback (`onX.v`, `onAny.v`). With tracing on, each method call starts its own item, so the handlers are two
items:

```yaml
setAuditLogLevel(DEBUG), onEvent(Tick x 5):
  event: Tick
  eventToString: Tick x 5
      - keyed: { thread: main, method: onX, annotation: OnEventHandler, cb: onX, v: 5}
      - keyed: { thread: main, method: onAny, annotation: OnEventHandler, cb: onAny, v: 5}
      - silent: { thread: main, method: triggered, annotation: OnTrigger}
      - keyed: { thread: main, method: afterTrigger, annotation: AfterTrigger, cb: afterTrigger}
      - closer: { thread: main, method: afterEvent, annotation: AfterEvent, cb: afterEvent}
```

`silent` appears only with tracing on: it is not an `EventLogSource`.

**An event no handler takes still has a record when something writes.** `Quote` is handled only by
`keyed.onQuote`, filtered on `"x"`. A `Quote` with key `y` runs no handler, and its record holds the `@AfterEvent`
entries, buffered or not. In a buffered batch each buffered event has its own record with its handlers' entries, and
the triggers, `@AfterTrigger` and `@AfterEvent` methods that run at `triggerCalculation()` are in the record of the
last buffered event:

```yaml
onEvent(Quote y 2), no handler takes key y:
  event: Quote
  eventToString: Quote y 2
      - closer: { cb: afterEvent}
bufferEvent(Quote x 3), bufferEvent(Quote y 4), triggerCalculation():
  event: Quote
  eventToString: Quote x 3
      - keyed: { cb: onQuote, v: 3}
  event: Quote
  eventToString: Quote y 4
      - keyed: { cb: afterTrigger}
      - closer: { cb: afterEvent}
```

Every record above is the same in all eight processor forms. Lifecycle calls (`init`, `start`, ...) and a
`setAuditLogLevel` call have records of their own, with event `LifecycleEvent` or `EventLogControlEvent`.

Processors generated before this release do not mark the turn; their records group as before, so a node's
forward values and the first values of its after-methods can share an item.

## Enabling and configuring logging

Build-time wiring: `EventProcessorConfig.addEventAudit(...)` adds the `EventLogManager`. The overloads differ in
method tracing, which is chosen at build time:

| call | records | method tracing |
|---|---|---|
| `addEventAudit()` | on, entry level INFO | off |
| `addEventAudit(level)` | on, entry level INFO | on, written at `level`: shown while the entry level is `level` or finer |
| `addEventAudit(level, printEventToString, printThreadName)` | as above, with those two header options | as above |

So `addEventAudit(LogLevel.INFO)` traces every method from the first event, and `addEventAudit(LogLevel.DEBUG)` traces
only after `setAuditLogLevel(LogLevel.DEBUG)` (or `TRACE`). You register nodes as usual, then enable audit logging.
For example:

```java
public class AuditLoggingAOTGraphBuilder implements FluxtionGraphBuilder {
    @Override
    public void buildGraph(EventProcessorConfig processorConfig) {
        EnricherNode enricher = new EnricherNode();
        RiskCheckNode risk = new RiskCheckNode(enricher);
        FailWhenIdNode failer = new FailWhenIdNode("FAIL");

        // set instance names to make logs easier to read
        enricher.setName("enricher");
        risk.setName("riskChecker");
        failer.setName("simulatedFailer");

        processorConfig.addNode(enricher);
        processorConfig.addNode(risk);
        processorConfig.addNode(failer);

        // records, with method tracing written at INFO (shown from the first event)
        processorConfig.addEventAudit(EventLogControlEvent.LogLevel.INFO);
    }
}
```

Runtime configuration via DataFlow methods (examples):

```
# Assume df is your generated and initialised DataFlow instance
# Attach a LogRecordListener (here using Log4j2)
Logger logger = LogManager.getLogger("dataflow.order");
df.setAuditLogProcessor(logger::info);

# Change the entry level of every node's EventLogger (ERROR, WARN, INFO, DEBUG, TRACE)
# It shows method traces only if the build turned tracing on (addEventAudit(level))

df.setAuditLogLevel(EventLogControlEvent.LogLevel.TRACE);

# Optional: customize timestamp formatter used in records
df.setAuditTimeFormatter((sb, epochMillis) ->
        sb.append(DateTimeFormatter.ISO_OFFSET_DATE_TIME
                .format(Instant.ofEpochMilli(epochMillis)
                        .atZone(ZoneId.systemDefault()))));
```

## Logging vs tracing

- Logging: a record holds the KV pairs nodes wrote at or above the entry level. With tracing off, an event in which
  nothing was written has no record.
- Tracing: built with `addEventAudit(level)`, a record also has an entry for every node method that ran in the event,
  even if the node did not log, and for every `@AfterTrigger` and `@AfterEvent` call; the after-event calls are on
  every event (see above). The entries are shown while the entry level is `level` or finer.
- `setAuditLogLevel` changes the entry level only. On a processor built with `addEventAudit()`, `TRACE` shows every
  KV pair, and still no method traces; `WARN` drops the `info` pairs (example `AuditLevels`):

```yaml
onEvent(1), entry level INFO:
  eventToString: 1
  - pricer: { price: 1}
setAuditLogLevel(TRACE), onEvent(2):
  eventToString: 2
  - pricer: { price: 2, detail: debug entry, fine: trace entry}
setAuditLogLevel(WARN), onEvent(3):
```

  Each `setAuditLogLevel` call also prints a line `updating event log config:EventLogConfig{...}` to standard output.
- Use tracing to see the full traversal; turn it off, or raise its level, in normal operation

## Machine and human readability

- Records are emitted as ordered blocks per event, one item per run of a node's writes, so humans can follow the
  path and KVs
- KVs are unambiguous for machines to parse and index
- With a suitable appender/encoder pattern, downstream systems (ELK, OpenSearch, Splunk) can ingest the KVs directly

## Example: audit-logging-demo

A runnable example demonstrating all of the above is available in the examples repository:

- Module: [audit-logging-demo]({{ config.extra.fluxtion_example_src }}/compiler/audit-logging-demo)
- README: [audit-logging-demo/README.md]({{ config.extra.fluxtion_example_src }}/compiler/audit-logging-demo/README.md)
- Key sources:
    - [EnricherNode.java]({{ config.extra.fluxtion_example_src
      }}/compiler/audit-logging-demo/src/main/java/com/telamin/fluxtion/example/sampleapps/audit/EnricherNode.java)
    - [RiskCheckNode.java]({{ config.extra.fluxtion_example_src
      }}/compiler/audit-logging-demo/src/main/java/com/telamin/fluxtion/example/sampleapps/audit/RiskCheckNode.java)
    - [FailWhenIdNode.java]({{ config.extra.fluxtion_example_src
      }}/compiler/audit-logging-demo/src/main/java/com/telamin/fluxtion/example/sampleapps/audit/FailWhenIdNode.java)
    - [AuditLoggingAOTGraphBuilder.java]({{ config.extra.fluxtion_example_src
      }}/compiler/audit-logging-demo/src/main/java/com/telamin/fluxtion/example/sampleapps/audit/AuditLoggingAOTGraphBuilder.java)
    - [AuditLoggingDemoRunner.java]({{ config.extra.fluxtion_example_src
      }}/compiler/audit-logging-demo/src/main/java/com/telamin/fluxtion/example/sampleapps/audit/AuditLoggingDemoRunner.java)
    - Log4j2 config: [log4j2.yaml]({{ config.extra.fluxtion_example_src
      }}/compiler/audit-logging-demo/src/main/resources/log4j2.yaml)

The demo shows how to wire LogRecordListener to Log4j2, how to switch levels at runtime, and how records appear in
execution order with structured KVs.

## Relation to the Auditor framework

The audit logging subsystem is built as an implementation of the Auditor concept. See the companion guide for the
Auditor model, callbacks, and another monitoring example:

- Guide: [How to monitor a DataFlow at runtime with Auditors](monitoring-dataflow-runtime.md)
- Auditor API (Javadoc): [Fluxtion-runtime Javadoc]({{ config.extra.fluxtion_javadoc }})
- Auditor sources: [com.telamin.fluxtion.runtime.audit]({{fluxtion_src_runtime}}/audit)

## Tips and best practices

- Prefer stable, meaningful node names to make records easier to read and filter
- Use typed KV methods for performance and clarity
- Start with method tracing in dev to validate traversal; build without it, or at a finer level, in prod
- Route records to your existing logging pipeline (Log4j2, then to your aggregator)
- Pair with replay/recording for incident analysis

## Troubleshooting

- Not seeing any records? Ensure you called addEventAudit(...) in the builder and attached a LogRecordListener
- A node's values missing? It must be an EventLogSource (see [The audit contract](#the-audit-contract))
- Timestamps not in your desired format? Set a custom time formatter via setAuditTimeFormatter
- Want every node method recorded? Build with addEventAudit(level), and set the entry level to `level` or finer

## References

- Runtime sources:
    - [EventLogManager.java]({{fluxtion_src_runtime}}/audit/EventLogManager.java)
    - [EventLogger.java]({{fluxtion_src_runtime}}/audit/EventLogger.java)
    - [EventLogSource.java]({{fluxtion_src_runtime}}/audit/EventLogSource.java)
    - [EventLogNode.java]({{fluxtion_src_runtime}}/audit/EventLogNode.java)
    - [EventLogControlEvent.java]({{fluxtion_src_runtime}}/audit/EventLogControlEvent.java)
- Example module: [audit-logging-demo]({{ config.extra.fluxtion_example_src }}/compiler/audit-logging-demo)
- Related how-to: [Log4j2 setup](logging-setup.md)
- Monitoring with auditors: [monitoring-dataflow-runtime.md](monitoring-dataflow-runtime.md)
