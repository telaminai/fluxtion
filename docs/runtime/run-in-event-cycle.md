# Running host code in an event cycle
---

`DataFlow.runInEventCycle(Object auditEvent, Runnable action)` (since 1.1.0) runs a host's own code as one event
cycle of a processor. It is for code that must act on the graph but is not an event the graph handles. The typical
case is an operator command in a server, such as an admin command that resets an alarm or reloads a table. The
command then behaves like an event:

- its node audit-log lines land in a record of their own, named by `auditEvent`, instead of splicing into the next
  event's record;
- the clock gives the command a proper instant;
- anything the command raises through `onEvent` is **queued**, and dispatched after it as its own cycle, never
  re-entered mid-command.

`auditEvent` is the cycle's audit context only. It is **dispatched to no node** and marks nothing dirty, so nothing
downstream runs because of the command itself. If the graph should react, the action raises an event.

## Example

```java
import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.annotations.OnEventHandler;

public class RunInEventCycleExample {

    /** The command's audit context: it names the cycle in the audit log. */
    public record OperatorCommand(String name) { }

    public static class AlarmMonitor {
        public boolean raised;

        @OnEventHandler
        public boolean onReading(Double value) {
            raised = value > 10;
            System.out.println("reading " + value + " raised=" + raised);
            return true;
        }

        /** Not an event handler: the host calls it inside runInEventCycle. */
        public void reset(String by) {
            raised = false;
            System.out.println("reset by " + by);
        }
    }

    public static void main(String[] args) {
        AlarmMonitor monitor = new AlarmMonitor();
        var processor = DataFlowBuilder.subscribeToNode(monitor).build();

        processor.onEvent(12.0);
        processor.runInEventCycle(new OperatorCommand("alarm.reset"), () -> {
            monitor.reset("DEMO-operator");
            processor.onEvent(5.0);             // queued: dispatched after the action, as its own cycle
            System.out.println("action done");
        });
    }
}
```

Console output:

```console
reading 12.0 raised=true
reset by DEMO-operator
action done
reading 5.0 raised=false
```

The reading of 5.0 arrives inside the action, but it runs only after the action has finished and its cycle has
closed. With audit logging on, the command's cycle is a record of its own, named
`OperatorCommand[name=alarm.reset]`, between the records of the two readings. The audit-log lines of any
`EventLogNode` written inside the action are in that record.

## What happens, in order

1. A buffered calculation, if any is pending, runs first as its own cycle, so its record is closed before the
   command's opens.
2. The processor is marked as processing, so events the action raises are queued, as re-entrant events are.
3. Every auditor is told `auditEvent` was received: the clock takes the cycle's instant, and the audit log opens a
   record naming it.
4. The action runs. It runs inside a call of the processor, as a node does. It may not call the processor's own
   exported services, `bufferEvent`, `triggerCalculation`, `batchPause` or `batchEnd`: each throws
   `IllegalStateException("… called inside an event cycle of this processor")` and changes nothing. From runtime
   1.2.0, `start`, `startComplete`, `stop` and `tearDown` called by the action return at once and run after the
   command's cycle has closed, in turn with the events the action raised. The same holds for a node.
5. When the action returns, the cycle closes (event-end methods, the auditors' completion, dirty flags reset) and
   the queued events are dispatched.

   When the action throws, the failure is the host's, not a node's, so the cycle is not a failed one: the queued
   events are discarded, never dispatched, and the cycle is closed as a completed one (the `@AfterEvent` methods and
   the auditors' completion run; no `@AfterFailedEvent` method runs). Work that close queues is discarded too. Only a
   throw from that close fails the cycle, closed once as a failed event is, and it is kept as suppressed on the
   action's exception. Either way the action's exception reaches the caller.
6. The processing mark is cleared innermost, so a throw cannot leave the processor refusing later events.

### Example: a stop and an event raised by the action

```java
processor.runInEventCycle("command", () -> {
    processor.stop();
    processor.onEvent(6);
    try {
        processor.bufferEvent(11);
    } catch (IllegalStateException e) {
        System.out.println("action: bufferEvent refused: " + e.getMessage());
    }
    System.out.println("action returned");
});
```

With the `Commands` and `Below` nodes of
[Events raised during an event](../reference/imperative/triggering.md#events-raised-during-an-event), this prints, in
every form:

```console
action: bufferEvent refused: bufferEvent called inside an event cycle of this processor
action returned
below.afterEvent
commands.afterEvent
commands.stop
below.afterEvent
commands.afterEvent
commands.on 6
below.run
below.afterEvent
commands.afterEvent
```

The command's cycle closes (its `@AfterEvent` calls), then the stop runs, then the raised `6`. When the action raises
`12` and then throws, the cycle still closes as a completed one, `12` is dropped and the caller gets the action's
exception:

```console
below.afterEvent
commands.afterEvent
caller caught java.lang.IllegalStateException: action failed
```

## The clock

The command's cycle follows the same clock contract as the event path (see [Clocks and time](clocks-and-time.md)):

| `auditEvent` | auditors see | `clock.getEventTime()` inside the action | `clock.getProcessTime()` |
|---|---|---|---|
| implements `Event` | `eventReceived(Event)` | the context's own `getEventTime()` | the clock strategy's reading |
| any other object | `eventReceived(Object)` | the process time | the clock strategy's reading |

So a host that knows when a command was issued can say so, by passing an `Event` whose `getEventTime()` returns that
instant. Otherwise the command is timed as it runs.

## Rules

- **Not re-entrant.** Called while the processor is processing, for example from inside a node, it throws
  `IllegalStateException`. A node that wants follow-on work raises an event instead.
- **Not thread-safe**, like `onEvent`. Call it on the thread that drives the processor.
- **No new capability.** Anyone holding the processor can already call `onEvent`, its exported services and its
  nodes. What reaches `runInEventCycle` from outside a process (an admin transport, for example) should be a
  registered command name and its arguments, never code.
- **The audit context is written to the log.** Its `toString` appears in the record, so redact secrets in a
  command's arguments.

## Which processors implement it

- **Generated processors** built with a generator that has this feature implement it. That generated source also
  compiles against runtime 1.0.16: there the method is an ordinary public method on the processor class, and from
  1.1.0 it overrides the interface's default.
- **The interpreted processor and `DefaultEventProcessor`** implement it.
- **A processor that predates the method** gets the interface default, which throws
  `UnsupportedOperationException` without running the action. A host that must support such processors catches it,
  or checks for the override, and falls back to its own handling.

## Known limit

`runInEventCycle` adds no failure handling beyond closing its cycle and clearing the processing mark. A queued event
that throws while the cycle drains is handled as any failed event is; see
[Failed event cycles](failed-event-cycles.md).
