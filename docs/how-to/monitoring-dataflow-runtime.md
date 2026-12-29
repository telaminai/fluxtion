# How to monitor a DataFlow at runtime with Auditors
---

Monitoring a DataFlow at runtime is essential for understanding system behavior, troubleshooting issues, and meeting
SLOs. Fluxtion’s auditing framework provides non-intrusive hooks into the execution lifecycle, enabling you to:

- Capture metrics such as per-event latency, per-node invocation counts, and error rates
- Integrate with global monitoring systems (OpenTelemetry, Prometheus, statsd, custom HTTP services, etc.)
- Log event traversal for diagnostics and replay
- Implement persistence, tracing, and profiling strategies without changing the graph logic

This guide describes what an Auditor is, how it plugs into a DataFlow at runtime, and how to enable and use it, with
links to source, examples, and Javadocs.

## What is an Auditor?

An Auditor is a runtime observer that receives lifecycle callbacks as events are processed by the DataFlow graph. It can
monitor:

- Node registrations during initialization
- Incoming events (strongly-typed and Object variants)
- Node invocations on the execution path per event
- Completion of event processing

API: see the interface and docs:

- Auditor interface
  source: [Auditor.java]({{fluxtion_src_runtime}}/audit/Auditor.java)
- Audit package (all key
  classes): [com.telamin.fluxtion.runtime.audit]({{fluxtion_src_runtime}}/audit)
- API Javadoc:
  [Fluxtion-runtime Javadoc]({{fluxtion_javadoc}})

Key callbacks (simplified):

```java
public interface Auditor extends Lifecycle {
    void nodeRegistered(Object node, String nodeName);

    default void eventReceived(com.telamin.fluxtion.runtime.event.Event event) {
    }

    default void eventReceived(Object event) {
    }

    default void nodeInvoked(Object node, String nodeName, String methodName, Object event) {
    }

    // since 1.1.1: also names the dispatching annotation, e.g. "OnTrigger"; defaults to the form above
    default void nodeInvoked(Object node, String nodeName, String methodName, String annotation, Object event) {
        nodeInvoked(node, nodeName, methodName, event);
    }

    // before each run of after-methods: @AfterTrigger, @AfterEvent, and @AfterFailedEvent of a failed call
    default void unwindStarted() {
    }

    default void processingComplete() {
    }

    // in place of processingComplete when the call failed; the default calls processingComplete()
    default void processingFailed(Throwable cause) {
        processingComplete();
    }

    default boolean auditInvocations() {
        return false;
    } // true => get nodeInvoked callbacks

    default boolean auditEventReceipt() {
        return true;
    } // false => no eventReceived, unwindStarted or processingComplete calls are generated
}
```

Set auditInvocations() to true if you want per-node traversal callbacks for every event, enabling fine-grained
metrics/tracing. If false, you still receive the other lifecycle callbacks.

## Why auditors are useful

- General-purpose monitoring: counters, timers, gauges per node or per event
- Seamless integration: forward telemetry to your global monitoring pipeline
- Deep visibility: with auditInvocations=true, trace the exact execution path of each event
  - A processor generated to supply it also names the annotation that dispatched each callback. The
    built-in `EventLogManager` writes it as `annotation`, after `method` (after `asyncMethod` for a forked
    node): `- quoteHandler: { thread: main, method: onQuote, annotation: OnEventHandler}` (`thread` is
    omitted with `printThreadName(false)`). The generator passes it as a string constant, so nothing is
    looked up at runtime.
  - An auditor that overrides only the four-argument form still receives every call, without the
    annotation. An auditor that wants the annotation overrides both forms, the four-argument one forwarding
    with a `null` annotation: a processor generated before the annotation existed calls only the
    four-argument form. A subclass of `EventLogManager` is different: its five-argument form forwards to
    the four-argument form, which writes the entry. A subclass that overrides the four-argument form and
    calls `super` sees every call, and the annotation is still written; one that wants the annotation
    overrides the five-argument form and calls `super` with the same form. It never forwards its
    four-argument override to the five-argument form, because the two would recurse.
- Alerting and SLOs: export latency histograms and error counters for alerting
- Persistence and replay: implement auditors that write reproducible traces
- Profiling and diagnostics: measure hotspots and call sequences without changing business code

## Example: Auditor-based monitoring demo

A complete runnable demo that publishes counters and timers (via a simple OpenTelemetry-like publisher) is available
here:

- Module: [auditor-monitoring-demo]({{ config.extra.fluxtion_example_src }}/compiler/auditor-monitoring-demo)
- Key sources:
    - [MonitoringAuditor.java]({{ config.extra.fluxtion_example_src }}/compiler/auditor-monitoring-demo/src/main/java/com/telamin/fluxtion/example/sampleapps/auditmon/MonitoringAuditor.java)
    - [SimpleOtelPublisher.java]({{ config.extra.fluxtion_example_src }}/compiler/auditor-monitoring-demo/src/main/java/com/telamin/fluxtion/example/sampleapps/auditmon/SimpleOtelPublisher.java)
    - [AuditorMonitoringAOTGraphBuilder.java]({{ config.extra.fluxtion_example_src }}/compiler/auditor-monitoring-demo/src/main/java/com/telamin/fluxtion/example/sampleapps/auditmon/AuditorMonitoringAOTGraphBuilder.java)
    - [AuditorMonitoringDemoRunner.java]({{ config.extra.fluxtion_example_src }}/compiler/auditor-monitoring-demo/src/main/java/com/telamin/fluxtion/example/sampleapps/auditmon/AuditorMonitoringDemoRunner.java)
- Demo
  README: [auditor-monitoring-demo/README.md]({{ config.extra.fluxtion_example_src }}/compiler/auditor-monitoring-demo/README.md)

The demo auditor tracks per-node invocation counts and per-event duration (micros), then publishes to a logging-backed
“Otel” publisher.

For a logging-focused variant, also see:

- [audit-logging-demo]({{ config.extra.fluxtion_example_src }}/compiler/audit-logging-demo)
    - README: [audit-logging-demo/README.md]({{ config.extra.fluxtion_example_src }}/compiler/audit-logging-demo/README.md)

## How an Auditor plugs into the DataFlow

Auditors are registered with the generated event processor during build/compile time. The compiler wires the auditor so
it receives lifecycle callbacks at runtime.

With the AOT builder API (imperative registration), use EventProcessorConfig.addAuditor to add your auditor, and
optionally enable event audit log records to see traversal in logs:

```java
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
import com.telamin.fluxtion.runtime.audit.EventLogControlEvent;

public class AuditorMonitoringAOTGraphBuilder implements FluxtionGraphBuilder {
    @Override
    public void buildGraph(EventProcessorConfig processorConfig) {
        // Register your nodes
        CalcNode calc = new CalcNode();
        processorConfig.addNode(calc);

        // Register your monitoring auditor (implements Auditor)
        processorConfig.addAuditor(new MonitoringAuditor(new SimpleOtelPublisher()), "monitoringAuditor");

        // Optional: enable traversal logging (levels: TRACE/DEBUG/INFO)
        processorConfig.addEventAudit(EventLogControlEvent.LogLevel.INFO);
    }
}
```

At runtime your Auditor receives these callbacks:

- nodeRegistered for each node, framework nodes included. A generated processor calls it when the processor is
  constructed; an interpreted processor calls it in `init()`
- eventReceived before processing each event; an exported-service call arrives as an `ExportFunctionAuditEvent`
  through `eventReceived(Event)`, named like `Limits.setLimit(int)`
- nodeInvoked for each node method on the execution path, and for each `@AfterTrigger`, `@AfterEvent` and
  `@AfterFailedEvent` call (if auditInvocations=true)
- unwindStarted before the `@AfterTrigger` methods, before the `@AfterEvent` methods, and before the
  `@AfterFailedEvent` methods of a failed call, when the graph has them
- processingComplete after all nodes complete for an event, or processingFailed in its place when the call failed

An event of a type no node handles reaches no auditor: there is no `eventReceived` and no `processingComplete`.

### The callbacks in order

`price` handles `Integer`, answers whether it is positive, throws over its limit, and exports `Limits.setLimit(int)`;
`signal` is triggered by `price` and has `@AfterTrigger`, `@AfterEvent` and `@AfterFailedEvent` methods. The auditor
prints every callback, and its four-argument `nodeInvoked` forwards to the five-argument one:

```java
public static class PrintingAuditor implements Auditor {
    @Override
    public void nodeRegistered(Object node, String nodeName) {
        System.out.println("  nodeRegistered " + nodeName);
    }

    @Override
    public void eventReceived(Event event) {
        System.out.println("  eventReceived(Event) " + event);
    }

    @Override
    public void eventReceived(Object event) {
        System.out.println("  eventReceived(Object) " + event);
    }

    @Override
    public boolean auditInvocations() {
        return true;
    }

    @Override
    public void nodeInvoked(Object node, String nodeName, String methodName, Object event) {
        nodeInvoked(node, nodeName, methodName, null, event);
    }

    @Override
    public void nodeInvoked(Object node, String nodeName, String methodName, String annotation, Object event) {
        System.out.println("  nodeInvoked " + nodeName + "." + methodName + " " + annotation);
    }

    @Override
    public void unwindStarted() {
        System.out.println("  unwindStarted");
    }

    @Override
    public void processingComplete() {
        System.out.println("  processingComplete");
    }

    @Override
    public void processingFailed(Throwable cause) {
        System.out.println("  processingFailed " + cause.getClass().getSimpleName());
    }
}

config.addNode(new Signal(config.addNode(new Price(), "price")), "signal");
config.addAuditor(new PrintingAuditor(), "printer");
```

Output of a generated processor (example `AuditorCallbacks`; the `nodeRegistered` calls happened at construction,
before the first line):

```console
init():
  eventReceived(Object) Init
  unwindStarted
  nodeInvoked signal.afterEvent AfterEvent
  processingComplete
onEvent(5):
  eventReceived(Object) 5
  nodeInvoked price.onPrice OnEventHandler
  nodeInvoked signal.update OnTrigger
  unwindStarted
  nodeInvoked signal.afterTrigger AfterTrigger
  unwindStarted
  nodeInvoked signal.afterEvent AfterEvent
  processingComplete
onEvent(-1):
  eventReceived(Object) -1
  nodeInvoked price.onPrice OnEventHandler
  unwindStarted
  unwindStarted
  nodeInvoked signal.afterEvent AfterEvent
  processingComplete
onEvent("no handler"):
setLimit(10):
  eventReceived(Event) Limits.setLimit(int)
  nodeInvoked price.setLimit ExportService
  nodeInvoked signal.update OnTrigger
  unwindStarted
  nodeInvoked signal.afterTrigger AfterTrigger
  unwindStarted
  nodeInvoked signal.afterEvent AfterEvent
  processingComplete
onEvent(50):
  eventReceived(Object) 50
  nodeInvoked price.onPrice OnEventHandler
  unwindStarted
  nodeInvoked signal.afterFailedEvent AfterFailedEvent
  processingFailed IllegalStateException
  caller caught the failure
```

All seven generated forms print this. The interpreted processor differs in two lines only: `init()` prints
`nodeRegistered callbackDispatcher`, `subscriptionManager`, `context`, `price` and `signal` first, and a second
`unwindStarted` before `nodeInvoked signal.afterEvent`. `unwindStarted` is called before each run of after-methods
whether or not any of them then runs, as the `onEvent(-1)` lines show. Do not count on the number of
`unwindStarted` calls; use it to mark that the forward pass is over.

## Implementing your own Auditor

A minimal Auditor that counts invocations and measures event latency might look like:

```java
import com.telamin.fluxtion.runtime.audit.Auditor;
import com.telamin.fluxtion.runtime.event.Event;

public class MonitoringAuditor implements Auditor {
    private final MetricsPublisher publisher;
    private long startNanos;

    public MonitoringAuditor(MetricsPublisher publisher) {
        this.publisher = publisher;
    }

    @Override
    public void nodeRegistered(Object node, String nodeName) {
        publisher.counter("node.registered").inc();
    }

    @Override
    public void eventReceived(Event event) {        // events that implement Event, and exported-service calls
        startNanos = System.nanoTime();
    }

    @Override
    public void eventReceived(Object event) {       // every other event object
        startNanos = System.nanoTime();
    }

    @Override
    public boolean auditInvocations() {
        return true; // enable per-node traversal callbacks
    }

    @Override
    public void nodeInvoked(Object node, String nodeName, String methodName, Object event) {
        publisher.counter("node.invoked." + nodeName).inc();
    }

    @Override
    public void processingComplete() {
        long durationMicros = (System.nanoTime() - startNanos) / 1_000;
        publisher.timer("event.duration.micros").record(durationMicros);
    }

    @Override
    public void processingFailed(Throwable cause) {   // a failed call: processingComplete is not called
        publisher.counter("event.failed").inc();
        processingComplete();
    }
}
```

You are free to map these callbacks into your preferred telemetry system (OpenTelemetry, Prometheus, statsd, etc.).

## Tips for integrating with global monitoring systems

- Use stable metric names and tags (nodeName, methodName, event type). Node names are the names given to `addNode`
  (or generated ones); framework nodes such as `callbackDispatcher` and `context` are registered too
- Consider sampling for very high-throughput graphs
- Use histogram/timer instruments to capture latency quantiles
- Combine Auditor callbacks with event audit logs for easy debugging
- For replayability, pair an Auditor with a recorder that writes traces (e.g., YAML/JSON)

## References

- Auditor interface
  source: [Auditor.java]({{fluxtion_src_runtime}}/audit/Auditor.java)
- Audit package
  sources: [com.telamin.fluxtion.runtime.audit]({{fluxtion_src_runtime}}/audit)
- API Javadoc:
  [Fluxtion-runtime Javadoc]({{ config.extra.fluxtion_javadoc }})
- Example module: [auditor-monitoring-demo]({{ config.extra.fluxtion_example_src }}/compiler/auditor-monitoring-demo)
    - [MonitoringAuditor.java]({{ config.extra.fluxtion_example_src }}/compiler/auditor-monitoring-demo/src/main/java/com/telamin/fluxtion/example/sampleapps/auditmon/MonitoringAuditor.java)
    - [AuditorMonitoringAOTGraphBuilder.java]({{ config.extra.fluxtion_example_src }}/compiler/auditor-monitoring-demo/src/main/java/com/telamin/fluxtion/example/sampleapps/auditmon/AuditorMonitoringAOTGraphBuilder.java)
    - [AuditorMonitoringDemoRunner.java]({{ config.extra.fluxtion_example_src }}/compiler/auditor-monitoring-demo/src/main/java/com/telamin/fluxtion/example/sampleapps/auditmon/AuditorMonitoringDemoRunner.java)
- Logging variant: [audit-logging-demo]({{ config.extra.fluxtion_example_src }}/compiler/audit-logging-demo)
