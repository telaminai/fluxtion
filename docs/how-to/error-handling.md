# Error Handling in Fluxtion
---

Fluxtion is designed for deterministic execution, which means error handling is both predictable and critical. This guide explains how to manage exceptions, monitor failures, and implement recovery strategies in your DataFlow applications.

---

## The Determinism of Failure

In a Fluxtion DataFlow, an exception thrown during event processing has a deterministic impact:

1.  **Immediate Halt**: an uncaught exception in any node or DSL operator ends the event. The nodes after it do not
    run, and the `@AfterEvent` methods do not run; the `@AfterFailedEvent` methods run in their place, then the
    exception leaves `onEvent` (or the exported-service call) to the caller. The next event runs normally. What
    happens to events raised during the failed event is in [Failed event cycles](../runtime/failed-event-cycles.md).
2.  **No Partial State Glitches**: Because Fluxtion executes in a fixed topological order, you can precisely identify which nodes completed and which one failed.
3.  **Process Integrity**: If running inside `DataFlowConnector`, the exception is caught by the runner thread and passed to a centralized error handler, preventing the entire application from crashing silently.

`Limit` throws for a quantity over 100; `Orders`, its parent, and `Status`, which handles another event type, each
have an `@AfterFailedEvent` method (the method may take the `Throwable`). Output of the example `FailedEvent`, the same
in every processor form:

```console
-- onEvent(5)
Orders.onOrder 5 received=1 pending=[5]
Limit.check ok
Orders.afterEvent: clear [5]
-- onEvent(500)
Orders.onOrder 500 received=2 pending=[500]
Status.afterFailedEvent
Limit.afterFailedEvent: java.lang.IllegalStateException: limit exceeded: 500
Orders.afterFailedEvent: clear [500], received stays 2
caller caught: java.lang.IllegalStateException: limit exceeded: 500
-- onEvent(7)
Orders.onOrder 7 received=3 pending=[7]
Limit.check ok
Orders.afterEvent: clear [7]
```

Every `@AfterFailedEvent` method of the processor runs, in reverse topological order, whether or not its node ran in the
failed event, so write each one to be safe to repeat ("make the pending state empty"). With an event audit, the record
of the failed event is still published and is marked `failed: true` with `failure:` naming the exception class. The
full contract is in [Failed event cycles](../runtime/failed-event-cycles.md).

---

## Centralized Error Handling

When using **`DataFlowConnector`** to run your DataFlows, you can give it a global error handler for uncaught
exceptions. The handler is a constructor argument; without one the connector prints the stack trace to standard error.

### Setting an Error Handler

```java
DataFlowConnector connector = new DataFlowConnector(
        new BackoffIdleStrategy(10, 10, 1_000_000, 1_000_000_000),
        throwable -> {
            log.error("Unhandled exception in DataFlow execution loop", throwable);

            if (throwable instanceof FatalException) {
                System.exit(1); // Critical failure: shut down
            }
            // Otherwise: log and continue to the next event
        });
connector.addDataFlow(myDataFlow);

connector.start();
```

### Why use a centralized handler?
- **Logging**: Ensure every failure is recorded with full stack traces.
- **Alerting**: Trigger external monitoring systems (e.g., PagerDuty, Slack).
- **Graceful Shutdown**: Close resources or flush state before exiting on fatal errors.

---

## In-Node Error Handling

For expected failures (e.g., I/O issues, parsing errors), it is often better to handle the exception directly within your node logic.

### Defensive Try-Catch

```java
public class PriceValidator extends EventLogNode {

    @OnEventHandler
    public boolean onPrice(PriceUpdate price) {
        try {
            validate(price);
            return true; // Continue propagation
        } catch (ValidationException e) {
            auditLog.error("validationFailed", price.symbol())
                    .error("reason", e.getMessage());
            return false; // Stop propagation for THIS event path
        }
    }
}
```

By returning `false` from an `@OnEventHandler`, you stop the event from propagating further down that branch of the graph, effectively "dropping" the invalid event while keeping the processor running. The event is not a failed event: `@AfterEvent` methods run as usual and no `@AfterFailedEvent` method runs.

---

## Resilience Patterns

### 1. Dead Letter Queues (DLQ)
Instead of just logging an error, you can route invalid events to a dedicated **Error Sink**. This allows you to inspect and reprocess them later. A sink only receives what a flow publishes to it, so give the invalid events a flow of their own:

```java
public static boolean isValid(Integer quantity) {
    return quantity > 0;
}

public static boolean isInvalid(Integer quantity) {
    return quantity <= 0;
}

DataFlowBuilder.subscribe(Integer.class).filter(ErrorRouting::isValid).sink("validOrders");
DataFlowBuilder.subscribe(Integer.class).filter(ErrorRouting::isInvalid).sink("invalidOrders");

// after init()
flow.addSink("validOrders", q -> System.out.println("validOrders received " + q));
flow.addSink("invalidOrders", q -> System.out.println("invalidOrders received " + q));
flow.onEvent(10);
flow.onEvent(0);
flow.onEvent(-3);
```

```console
validOrders received 10
invalidOrders received 0
invalidOrders received -3
```

Use method references, not inline lambdas, for filters in a graph you generate ahead of time.

### 2. Validation Filters
Use DSL `filter()` operators early in your pipeline to "clean" the data before it reaches complex business logic. This keeps your stateful nodes simple and focused on valid data.

### 3. Audit Logging
Fluxtion’s **Audit Logging** system is ideal for recording error context without GC overhead. Use `EventLogger` to record the state of the node at the moment of failure.

```java
public class TradeChecker extends EventLogNode {
    @OnEventHandler
    public boolean handle(Trade trade) {
        if (trade.price() < 0) {
            auditLog.error("negativePrice", trade.price()).error("sym", trade.symbol());
            return false;
        }
        return true;
    }
}
```

The node must be an `EventLogSource` (here through `EventLogNode`) for its values to be recorded; see
[The audit contract](audit-logging-dataflow.md#the-audit-contract).
*See the [Audit Logging Guide](audit-logging-dataflow.md) for more details.*

---

## Recovery and Debugging

The greatest advantage of Fluxtion's deterministic model is how it handles recovery:

1.  **Forensic Replay**: If an error occurs in production, you can replay the exact input stream (from a Kafka log or file) through a local debugger. Because the execution is deterministic, the error will reproduce exactly as it did in production.
2.  **State Reconstruction**: If a processor crashes, you can rebuild its state by replaying events from the last known good checkpoint.
3.  **Build-Time Validation**: Many "errors" in traditional systems (like missing dependencies or circular references) are caught by the Fluxtion compiler at **build time**, preventing them from ever reaching production.

---

## Best Practices

-   **Don't swallow fatal errors**: If a node enters an inconsistent state, it's often better to let the exception propagate to the `DataFlowConnector` and stop the process.
-   **Use Sinks for Side Effects**: Perform I/O (database writes, network calls) inside Sinks. This keeps the core DataFlow logic pure and makes error handling easier to isolate.
-   **Monitor Tail Latency**: Errors in downstream systems (like a slow database) often manifest as "jitter" or high tail latency in your DataFlow. Use the [Monitoring Guide](monitoring-dataflow-runtime.md) to detect these early.

---

## Related Resources

-   **[State and Recovery](state-and-recovery.md)**: Managing checkpoints and restart logic.
-   **[Deterministic Replay](replay-functionality.md)**: Using replay to debug production failures.
-   **[Audit Logging](audit-logging-dataflow.md)**: Recording high-context error logs.
-   **[DataFlow Connector](../integration/dataflow-connector.md)**: Configuring global error handlers.
