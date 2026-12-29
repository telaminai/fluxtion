# Service export guide
---

Exported services let a node expose a typed interface that external callers can use to invoke logic inside the dataflow.
The node advertises the interface using @ExportService, and the built processor exposes a type-safe handle via
getExportedService().

## Example: exporting an OrderListener

Source: [ServiceExportExample.java]({{ extra.fluxtion_example_src }}/reference/src/main/java/com/telamin/fluxtion/example/reference/bindnode/service/ServiceExportExample.java)

```java
package com.telamin.fluxtion.example.reference.bindnode.service;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.annotations.ExportService;
import com.telamin.fluxtion.runtime.annotations.OnEventHandler;

public class ServiceExportExample {

    public static class MyNode implements @ExportService OrderListener {

        @OnEventHandler
        public boolean handleStringEvent(String stringToProcess) {
            System.out.println("MyNode::handleStringEvent received:" + stringToProcess);
            return true;
        }

        @Override
        public void newOrder(String order) {
            System.out.println("MyNode::newOrder received:'" + order + "'");
        }

        @Override
        public void orderComplete(String order) {
            System.out.println("MyNode::orderComplete received:'" + order + "'");
        }
    }

    public static void main(String[] args) {
        var processor = DataFlowBuilder
                .subscribeToNode(new ServiceExportExample.MyNode())
                .build();

        OrderListener orderListener = processor.getExportedService();

        orderListener.newOrder("test-order-1");
        orderListener.orderComplete("test-order-2");
    }
}
```

## How it works
- The node MyNode implements OrderListener and annotates that interface with @ExportService.
- After building, processor.getExportedService() returns the exported interface. A generated processor implements
  the interface itself; an interpreted processor returns a proxy.
- External code calls methods on the interface; each call runs as one event cycle of the processor, as an event does.
  See [What a call does](#what-a-call-does).

## What a call does

A call of an exported method from outside the processor is one event cycle of the processor, and counts as the node
running, as a handler does:

1. the call is recorded for the auditors (an `ExportFunctionAuditEvent`, named as below);
2. the method runs on the node;
3. the node's dependants run if the call reports a change;
4. the `@AfterEvent` methods run, as after an event.

What counts as a change:

- A `boolean` method answers for its node: `true` runs the dependants, `false` does not.
- A `void` method always counts as a change.
- `@ExportService(propagate = false)` on the interface: every method of that interface runs, its answer is ignored,
  and no dependant runs.
- `@NoPropagateFunction` on the implementing method: the same, for that method only.

`DataFlow.changedOnLastRun()` after the call says whether the call reported a change.

Only a call from outside counts. When one node calls another node's exported method, that is an ordinary Java call: no
triggers and no clean-up follow from it. A method that is both an exported method and the node's `@OnTrigger` runs at
most once in each role.

**Return types.** An exported method returns `void` or `boolean`. Any other return type is refused at build time with
[FLX-1002](../../troubleshooting/errors/FLX-1002.md), in generated and interpreted builds alike; a `void` method on the
same interface does not change that:

```java
public interface CounterQuery {
    void reset(String reason);
    int countFor(String key);
}
// a node named counter implements @ExportService CounterQuery
```

```console
exported int countFor(String): refused, DiagnosticException
  Exported service method 'examples.services.ServiceRefusals.CounterQuery.countFor' returns int - an exported method must return void, or boolean to control propagation
```

The caller of a `boolean` method always receives `true`: the node's answer
decides propagation and is not passed back. To read a value, call the node directly
(`processor.getNodeById("orders")`) or publish it to a sink.

### Example

`orders` exports `OrderService`, `quiet` exports `Ping` with `propagate = false`, and each has a child that prints when
it is triggered. `orders` extends `EventLogNode`, so its calls appear in the audit record:

```java
public interface OrderService {
    boolean submit(int quantity);
    void cancel(int id);
    void mute(String text);
}

public interface Ping {
    boolean ping(int n);
}

public static class Orders extends EventLogNode implements @ExportService OrderService {
    @Override
    public boolean submit(int quantity) {
        auditLog.info("submit", quantity);
        return quantity > 0;
    }

    @Override
    public void cancel(int id) {
        auditLog.info("cancel", id);
    }

    @Override
    @NoPropagateFunction
    public void mute(String text) {
        auditLog.info("mute", text);
    }
}

public static class Quiet implements @ExportService(propagate = false) Ping {
    @Override
    public boolean ping(int n) {
        System.out.println("  quiet.ping(" + n + ") ran");
        return true;
    }
}

// graph: orders, a Child(orders) named ordersChild, quiet, a Child(quiet) named quietChild, addEventAudit()
OrderService orders = processor.getExportedService();
System.out.println("  caller received " + orders.submit(5) + ", changedOnLastRun " + processor.changedOnLastRun());
```

Output (the audit record trimmed to its `event`, `eventToString` and `nodeLogs` lines):

```console
  orders afterEvent
submit(5):
  ordersChild triggered
  orders afterEvent
  event: ExportFunctionAuditEvent
  eventToString: OrderService.submit(int)
      - orders: { submit: 5}
  caller received true, changedOnLastRun true
submit(0):
  orders afterEvent
  event: ExportFunctionAuditEvent
  eventToString: OrderService.submit(int)
      - orders: { submit: 0}
  caller received true, changedOnLastRun false
cancel(7):
  ordersChild triggered
  orders afterEvent
  event: ExportFunctionAuditEvent
  eventToString: OrderService.cancel(int)
      - orders: { cancel: 7}
  changedOnLastRun true
mute("hi"):
  orders afterEvent
  event: ExportFunctionAuditEvent
  eventToString: OrderService.mute(String)
      - orders: { mute: hi}
  changedOnLastRun false
ping(1):
  quiet.ping(1) ran
  orders afterEvent
  caller received true, changedOnLastRun false
```

The first line is `init()`. `orders` also has an `@AfterEvent` method that prints `orders afterEvent`: it runs at the
end of every call, as at the end of every event, before the record is published.

`quiet` is not an `EventLogSource` and logs nothing, so with tracing off its call writes no record.
The example is `ExportedCalls`; the output above is the same in all eight processor forms. One step of the run, a
call of a method marked on the interface (below), is left out here.

Put `@NoPropagateFunction` on the implementing method, as above. Placed on the interface method instead, it is
followed by a generated processor and not by an interpreted one, which runs the dependants.

### How a call is named

An exported method is named `SimpleInterfaceName.method(parameterTypes)`: the interface's simple name, the method
name, and the simple names of the erased parameter types, for example `OrderService.submit(int)` or
`OrderService.amend(String, List, int[], Detail)`. The same name is used in every form of processor: it is the
`toString()` of the `ExportFunctionAuditEvent` an auditor receives, so it is the audit record's `eventToString`, and
it begins the refusal below. It is on one line.

When two exported interfaces have the same simple name, each is named by its canonical name instead. A node that
exports `examples.services.a.Venue` and `examples.services.b.Venue`:

```java
processor.<a.Venue>getExportedService(a.Venue.class).open(1);
processor.<b.Venue>getExportedService(b.Venue.class).close(2);
```

```console
  event: ExportFunctionAuditEvent
  eventToString: examples.services.a.Venue.open(int)
      - venues: { open: 1}
  event: ExportFunctionAuditEvent
  eventToString: examples.services.b.Venue.close(int)
      - venues: { close: 2}
```

`getExportedService(Class)` picks one interface when a processor exports several; `getExportedService()` infers it
from the assignment.

### A call from inside an event is refused

A node must not call its own processor's exported service while the processor is handling an event. The call throws
`IllegalStateException` and the method does not run. Here `orders` calls `submit(1)` on its own processor from its
`String` handler:

```console
onEvent("go"):
  call from inside an event: OrderService.submit(int) called inside an event cycle of this processor; queue an event from the node instead, which runs after the current one, or call the other node directly if you hold a reference to it (an ordinary Java call, which does not trigger that node's dependants)
  bufferEvent from inside an event: bufferEvent called inside an event cycle of this processor
  orders afterEvent
```

`bufferEvent` and `triggerCalculation` are refused the same way. The refusal is thrown into the node that made the
call; if the node catches it, as here, the event carries on.

## Sequence diagram
```mermaid
sequenceDiagram
  actor Ext as External caller
  participant Proc as DataFlowProcessor
  participant Node as MyNode (export OrderListener)

  Ext->>Proc: getExportedService()
  Proc-->>Ext: OrderListener proxy
  Ext->>Proc: orderListener.newOrder("...")
  Proc->>Node: newOrder("...")
  Node-->>Proc: handled
```

## When to use service export
- Provide a clean API for external components to drive behavior inside the graph without sending raw events.
- Encapsulate the graph’s implementation and expose only the intended operations.

## Tips
- Keep exported interfaces cohesive; prefer small, purpose-specific contracts.
- You can still listen to regular events (@OnEventHandler) inside the same node; export does not preclude event-driven
  processing.
- Use interface types for stability; avoid exposing concrete classes.
- Commands in, queries out: export methods that change state, and read state with `getNodeById` or a sink.
