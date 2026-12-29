# Trigger control
---

Fluxtion offers a way to override the triggering of a flow node in the event processor. There are four trigger controls
available for client code to customise:

* **Flow.publishTrigger** - Notifies a child node when triggered, adds a notification to the normal publish
* **Flow.publishTriggerOverride** - Notifies a child node when triggered, removes all other publish notifications
* **Flow.updateTrigger** - Overrides when the flow node runs its functional operation
* **Flow.resetTrigger** - If the functional operation is stateful calls the reset function

In the trigger examples we are using the `DataFlow.subscribeToSignal` and `processor.publishSignal` to drive the trigger
controls on the flow node.

## PublishTrigger
In this example the publishTrigger control enables multiple publish calls for the flow node. Child notifications are in 
addition to the normal triggering operation of the flow node. The values in the parent node are unchanged when publishing.

`publishTrigger(DataFlow.subscribeToSignal("publishMe"))`

Child DataFlow nodes are notified when publishTrigger fires or the map function executes in a calculation cycle.

See sample - [TriggerPublishSample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/trigger/TriggerPublishSample.java)

```java
public class TriggerPublishSample {
    public static void main(String[] args) {
        DataFlow processor = DataFlowBuilder
                .subscribeToNode(new SubscribeToNodeSample.MyComplexNode())
                .console("node triggered -> {}")
                .map(SubscribeToNodeSample.MyComplexNode::getIn)
                .aggregate(Collectors.listFactory(4))
                .publishTrigger(DataFlowBuilder.subscribeToSignal("publishMe"))
                .console("last 4 elements:{}")
                .build();

        processor.onEvent("A");
        processor.onEvent("B");
        processor.onEvent("C");
        processor.onEvent("D");
        processor.onEvent("E");
        processor.onEvent("F");

        processor.publishSignal("publishMe");
        processor.publishSignal("publishMe");
        processor.publishSignal("publishMe");
    }
}
```

Running the example code above logs to console
```console
node triggered -> SubscribeToNodeSample.MyComplexNode(in=A)
last 4 elements:[A]
node triggered -> SubscribeToNodeSample.MyComplexNode(in=B)
last 4 elements:[A, B]
node triggered -> SubscribeToNodeSample.MyComplexNode(in=C)
last 4 elements:[A, B, C]
node triggered -> SubscribeToNodeSample.MyComplexNode(in=D)
last 4 elements:[A, B, C, D]
node triggered -> SubscribeToNodeSample.MyComplexNode(in=E)
last 4 elements:[B, C, D, E]
node triggered -> SubscribeToNodeSample.MyComplexNode(in=F)
last 4 elements:[C, D, E, F]
last 4 elements:[C, D, E, F]
last 4 elements:[C, D, E, F]
last 4 elements:[C, D, E, F]

```

## PublishTriggerOverride
In this example the publishTrigger control overrides the normal triggering operation of the flow node. The child is notified
only when publishTriggerOverride fires, changes due to recalculation are swallowed and not published downstream.
The values in the parent node are unchanged when publishing.

`publishTriggerOverride(DataFlow.subscribeToSignal("publishMe"))`

Child DataFlow nodes are notified when publishTriggerOverride fires.

See sample - [TriggerPublishOverrideSample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/trigger/TriggerPublishOverrideSample.java)

```java
public class TriggerPublishOverrideSample {
    public static void main(String[] args) {
        DataFlow processor = DataFlowBuilder
                .subscribeToNode(new SubscribeToNodeSample.MyComplexNode())
                .console("node triggered -> {}")
                .map(SubscribeToNodeSample.MyComplexNode::getIn)
                .aggregate(Collectors.listFactory(4))
                .publishTriggerOverride(DataFlowBuilder.subscribeToSignal("publishMe"))
                .console("last 4 elements:{}\n")
                .build();

        processor.onEvent("A");
        processor.onEvent("B");
        processor.onEvent("C");
        processor.onEvent("D");

        processor.publishSignal("publishMe");
        processor.onEvent("E");
        processor.onEvent("F");
        processor.onEvent("G");
        processor.onEvent("H");

        processor.publishSignal("publishMe");
    }
}
```

Running the example code above logs to console

```console
node triggered -> SubscribeToNodeSample.MyComplexNode(in=A)
node triggered -> SubscribeToNodeSample.MyComplexNode(in=B)
node triggered -> SubscribeToNodeSample.MyComplexNode(in=C)
node triggered -> SubscribeToNodeSample.MyComplexNode(in=D)
last 4 elements:[A, B, C, D]

node triggered -> SubscribeToNodeSample.MyComplexNode(in=E)
node triggered -> SubscribeToNodeSample.MyComplexNode(in=F)
node triggered -> SubscribeToNodeSample.MyComplexNode(in=G)
node triggered -> SubscribeToNodeSample.MyComplexNode(in=H)
last 4 elements:[E, F, G, H]
```

## UpdateTrigger
In this example the updateTrigger controls when the functional mapping operation of the flow node is invoked. The values 
are only aggregated when the update trigger is called. Notifications from the parent node are ignored and do not trigger
a mapping operation.

`updateTrigger(DataFlow.subscribeToSignal("updateMe"))`

A map operation only occurs when the update trigger fires. 

See sample - [TriggerUpdateSample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/trigger/TriggerUpdateSample.java)

```java
public class TriggerUpdateSample {
    public static void main(String[] args) {
        var processor = DataFlowBuilder
                .subscribeToNode(new SubscribeToNodeSample.MyComplexNode())
                .console("node triggered -> {}")
                .map(SubscribeToNodeSample.MyComplexNode::getIn)
                .aggregate(Collectors.listFactory(4))
                .updateTrigger(DataFlowBuilder.subscribeToSignal("updateMe"))
                .console("last 4 elements:{}\n")
                .build();

        processor.onEvent("A");
        processor.onEvent("B");
        processor.onEvent("C");
        processor.publishSignal("updateMe");

        processor.onEvent("D");
        processor.onEvent("E");
        processor.onEvent("F");
        processor.publishSignal("updateMe");
    }
}
```

Running the example code above logs to console

```console
node triggered -> SubscribeToNodeSample.MyComplexNode(in=A)
node triggered -> SubscribeToNodeSample.MyComplexNode(in=B)
node triggered -> SubscribeToNodeSample.MyComplexNode(in=C)
last 4 elements:[C]

node triggered -> SubscribeToNodeSample.MyComplexNode(in=D)
node triggered -> SubscribeToNodeSample.MyComplexNode(in=E)
node triggered -> SubscribeToNodeSample.MyComplexNode(in=F)
last 4 elements:[C, F]
```

### ResetTrigger
In this example the resetTrigger controls when the functional mapping operation of the flow node is reset. The aggregate
operation is stateful so all the values in the list are removed when then reset trigger fires. The reset operation causes 
trigger a notification to children of the flow node.

See sample - [TriggerResetSample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/trigger/TriggerResetSample.java)

`resetTrigger(DataFlow.subscribeToSignal("resetMe"))`

The reset trigger notifies the stateful function to clear its state.

```java
public class TriggerResetSample {
    public static void main(String[] args) {
        DataFlow processor = DataFlowBuilder
                .subscribeToNode(new SubscribeToNodeSample.MyComplexNode())
                .console("node triggered -> {}")
                .map(SubscribeToNodeSample.MyComplexNode::getIn)
                .aggregate(Collectors.listFactory(4))
                .resetTrigger(DataFlowBuilder.subscribeToSignal("resetMe").console("\n--- resetTrigger ---"))
                .console("last 4 elements:{}")
                .build();

        processor.onEvent("A");
        processor.onEvent("B");
        processor.onEvent("C");
        processor.onEvent("D");

        processor.publishSignal("resetMe");
        processor.onEvent("E");
        processor.onEvent("F");
    }
}
```

Running the example code above logs to console

```console
node triggered -> SubscribeToNodeSample.MyComplexNode(in=A)
last 4 elements:[A]
node triggered -> SubscribeToNodeSample.MyComplexNode(in=B)
last 4 elements:[A, B]
node triggered -> SubscribeToNodeSample.MyComplexNode(in=C)
last 4 elements:[A, B, C]
node triggered -> SubscribeToNodeSample.MyComplexNode(in=D)
last 4 elements:[A, B, C, D]

--- resetTrigger ---
last 4 elements:[]
node triggered -> SubscribeToNodeSample.MyComplexNode(in=E)
last 4 elements:[E]
node triggered -> SubscribeToNodeSample.MyComplexNode(in=F)
last 4 elements:[E, F]
```

### Publish and reset on one signal

**A reset in the same cycle as a publish, publish-override or update trigger.** The node first publishes what the
cycle would publish without the reset, with the cycle's input and any window roll applied, then the reset takes
effect before the node's next input. So `publishTrigger(done).resetTrigger(done)` on an aggregate publishes the total
and starts again from empty; until the next input, `get()` still returns the published value. A window's time grid
restarts at the reset's own time (a grouped tumbling window keeps its grid).

**A reset alone** (no publish, publish-override or update trigger in the cycle) clears the state, discards the
cycle's input whichever callback runs first, and publishes the reset value: an empty or zero aggregate, nothing for a
null value or a count window that is not full, and the current value for a stateless node.

**Filters.** A filter's value is the last input that passed. The predicate runs on an input, or on an update trigger
against the current input, and only when the input has a value. A publish or publish-override trigger publishes the
last value that passed; with an update or publish-override trigger input alone does not publish. A reset clears the
value, so a reset alone publishes nothing. A child reading the filter, through a publication or `get()`, never sees a
rejected value. The filter keeps the reference that passed, not a copy: an object changed in place after it passed is
read as it is now. After a reset the steps after the filter call no function of yours until a value passes again,
whether through another input or an update trigger; until then each keeps, and on its own trigger republishes, its
own last value.

**Resetting a filter tells nothing to the steps below it.** A reset on its own runs no step and no trigger below the
filter, and publishes nothing. The next value that passes reaches them as before.

The example gives an aggregate one signal, `done`, as both its publish and its reset trigger. A second flow resets a
filter with the signal `clear`; a node below it, `watcher`, is triggered by the step after the filter.

```java
import com.telamin.fluxtion.FluxtionInterpreter;
import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.flowfunction.FlowSupplier;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Aggregates;

/**
 * Publish and reset on one signal: the step publishes first, then starts again from empty.
 * Resetting a filter tells nothing to the steps below it.
 */
public class PublishAndReset {

    public static boolean positive(Long value) {
        System.out.println("  filter(" + value + ")");
        return value > 0;
    }

    public static Long below(Long value) {
        System.out.println("  map(" + value + ")");
        return value;
    }

    /** A node triggered by the step below the filter. */
    public static class Watcher {
        public FlowSupplier<Long> in;

        @OnTrigger
        public boolean seen() {
            System.out.println("  watcher(" + in.get() + ")");
            return true;
        }
    }

    public static void graph(EventProcessorConfig config) {
        // Integer events: a sum published and reset by one signal, "done"
        DataFlowBuilder.subscribe(Integer.class)
                .aggregate(Aggregates.intSumFactory())
                .publishTrigger(DataFlowBuilder.subscribeToSignal("done"))
                .resetTrigger(DataFlowBuilder.subscribeToSignal("done"))
                .sink("total");

        // Long events: a filter reset by the signal "clear"
        Watcher watcher = new Watcher();
        watcher.in = DataFlowBuilder.subscribe(Long.class)
                .filter(PublishAndReset::positive)
                .resetTrigger(DataFlowBuilder.subscribeToSignal("clear"))
                .map(PublishAndReset::below)
                .sink("passed")
                .flowSupplier();
        config.addNode(watcher, "watcher");
    }

    public static void run(DataFlow processor) {
        processor.init();
        processor.addSink("total", v -> System.out.println("  total " + v));
        processor.addSink("passed", v -> System.out.println("  passed " + v));
        for (Object event : new Object[]{1, 2, "done", 3, "done", "done", 5L, -1L, "clear", 6L}) {
            System.out.println("-- " + (event instanceof Long ? event + "L" : event));
            if (event instanceof String signal) {
                processor.publishSignal(signal);
            } else {
                processor.onEvent(event);
            }
        }
    }

    public static void main(String[] args) {
        run(FluxtionInterpreter.interpret(PublishAndReset::graph));
    }
}
```

```console
-- 1
  total 1
-- 2
  total 3
-- done
  total 3
-- 3
  total 3
-- done
  total 3
-- done
  total 0
-- 5L
  filter(5)
  map(5)
  passed 5
  watcher(5)
-- -1L
  filter(-1)
-- clear
-- 6L
  filter(6)
  map(6)
  passed 6
  watcher(6)
```

- The first `done` publishes the total, `3`, then the sum starts again from empty: `3` alone gives `3`, and the
  second `done` publishes it.
- The third `done` comes with no value since the reset: it publishes the empty sum, `0`.
- `clear` resets the filter. Nothing below it runs: no `map`, no `watcher`, no `passed`.

A flow node written outside the runtime keeps the immediate reset unless it opts in. This includes a subclass of a
runtime flow function, such as an aggregate or a window, even though the runtime class itself defers. To opt in,
override `defersReset()` in your own class to return `true`, only if every input callback of the node calls
`applyPendingReset()` first, and publish through `fireEventUpdateNotification()`.

### peek and auditLog

`peek` and `auditLog` take a publish trigger: on the signal the tap runs its call again and passes its value on.
Before the input has a value the tap calls nothing and passes nothing on. A tap's trigger answers whether its input
has a value, so the steps after it are not reached without one. The triggers a tap ignores are refused at build
time: update, publish override and reset.

```java
import com.telamin.fluxtion.FluxtionInterpreter;
import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
import com.telamin.fluxtion.runtime.DataFlow;

/** peek takes a publish trigger: on the signal the tap runs again and passes its value on. */
public class TapTrigger {

    public static void tap(Integer value) {
        System.out.println("  peek " + value);
    }

    public static int doubled(Integer value) {
        return value * 2;
    }

    public static void intTap(int value) {
        System.out.println("  int peek " + value);
    }

    public static void graph(EventProcessorConfig config) {
        DataFlowBuilder.subscribe(Integer.class)
                .peek(TapTrigger::tap)
                .publishTrigger(DataFlowBuilder.subscribeToSignal("P"))
                .sink("out");
        DataFlowBuilder.subscribe(Integer.class)
                .mapToInt(TapTrigger::doubled)
                .peek(TapTrigger::intTap)
                .publishTrigger(DataFlowBuilder.subscribeToSignal("P"))
                .box()
                .sink("intOut");
    }

    public static void run(DataFlow processor) {
        processor.init();
        processor.addSink("out", v -> System.out.println("  out " + v));
        processor.addSink("intOut", v -> System.out.println("  intOut " + v));
        for (Object event : new Object[]{"P", 1, "P"}) {
            System.out.println("-- " + event);
            if (event instanceof String signal) {
                processor.publishSignal(signal);
            } else {
                processor.onEvent(event);
            }
        }
    }

    public static void main(String[] args) {
        run(FluxtionInterpreter.interpret(TapTrigger::graph));
    }
}
```

```console
-- P
-- 1
  int peek 2
  peek 1
  out 1
  intOut 2
-- P
  int peek 2
  peek 1
  out 1
  intOut 2
```

- The first `P` comes before any value: neither tap runs and nothing reaches the sinks.
- After `1`, each `P` runs both taps again and passes their values on.

Building a tap with each of the other triggers, and an `auditLog` with a publish trigger and a reset trigger,
gives these results. A refused trigger fails the build with a message that names the step:

```console
peek(..).updateTrigger(U): refused
  updateTrigger is not supported on peek (PeekFlowFunction), which ignores it; apply it to a step that honours it, for example after this one with .map(identity) or .aggregate(...), then .updateTrigger(...)
peek(..).publishTriggerOverride(O): refused
  publishTriggerOverride is not supported on peek (PeekFlowFunction), which ignores it; apply it to a step that honours it, for example after this one with .map(identity) or .aggregate(...), then .publishTriggerOverride(...)
peek(..).resetTrigger(R): refused
  resetTrigger is not supported on peek (PeekFlowFunction), which ignores it; apply it to a step that honours it, for example after this one with .map(identity) or .aggregate(...), then .resetTrigger(...)
auditLog(..).publishTrigger(P): built
auditLog(..).resetTrigger(R): refused
  resetTrigger is not supported on auditLog (AuditLogFlowFunction), which ignores it; apply it to a step that honours it, for example after this one with .map(identity) or .aggregate(...), then .resetTrigger(...)
```

### Stateful function reset
Stateful functions can be reset by implementing the [Stateful]({{fluxtion_src_runtime}}/flowfunction/Stateful.java) interface with a reset 
method. Configuring the resetTrigger will automatically route calls to the reset method of the stateful function.

See sample - [ResetFunctionSample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/trigger/ResetFunctionSample.java)

```java
public class ResetFunctionSample {
    public static void main(String[] args) {
        DataFlow processor = DataFlowBuilder
                .subscribe(String.class)
                .map(new MyResetSum()::increment)
                .resetTrigger(DataFlowBuilder.subscribeToSignal("resetMe"))
                .console("count:{}")
                .build();

        processor.onEvent("A");
        processor.onEvent("B");
        processor.onEvent("C");
        processor.onEvent("D");

        processor.publishSignal("resetMe");
        processor.onEvent("E");
        processor.onEvent("F");
    }

    public static class MyResetSum implements Stateful<Integer> {
        public int count = 0;

        public int increment(Object o) {
            return ++count;
        }

        @Override
        public Integer reset() {
            System.out.println("--- RESET CALLED ---");
            count = 0;
            return count;
        }
    }
}
```

Running the example code above logs to console

```console
count:1
count:2
count:3
count:4
--- RESET CALLED ---
count:0
count:1
count:2
```