# Buffering events and triggering calculation at runtime
---

This guide shows how to buffer incoming events without immediately completing a calculation, and then explicitly trigger
a calculation pass. It uses live code and the actual console output from the reference example.

Source: [BufferAndTriggerExample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/runtime/buffertrigger/BufferAndTriggerExample.java)

## Example

```java
import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.annotations.OnEventHandler;
import com.telamin.fluxtion.runtime.annotations.OnParentUpdate;
import com.telamin.fluxtion.runtime.annotations.OnTrigger;

public class BufferAndTriggerExample {
    public static class MyNode {
        @OnEventHandler
        public boolean handleStringEvent(String stringToProcess) {
            System.out.println("MyNode event received:" + stringToProcess);
            return true;
        }
    }

    public static class MyNode2 {
        @OnEventHandler
        public boolean handleIntEvent(int intToProcess) {
            boolean propagate = intToProcess > 100;
            System.out.println("MyNode2 conditional propagate:" + propagate);
            return propagate;
        }

        @OnEventHandler
        public boolean handleStringEvent(String stringToProcess) {
            System.out.println("MyNode2 event received:" + stringToProcess);
            return true;
        }
    }

    public static class Child {
        private final MyNode myNode;
        private final MyNode2 myNode2;

        public Child(MyNode myNode, MyNode2 myNode2) {
            this.myNode = myNode;
            this.myNode2 = myNode2;
        }

        @OnParentUpdate
        public void node1Updated(MyNode myNode1) {
            System.out.println("1 - myNode updated");
        }

        @OnParentUpdate
        public void node2Updated(MyNode2 myNode2) {
            System.out.println("2 - myNode2 updated");
        }

        // this will be called when the parent node is updated AND the child node is triggered
        // with triggerCalculation
        @OnTrigger
        public boolean triggered() {
            System.out.println("Child:triggered");
            return true;
        }
    }

    public static void main(String[] args) {
        var processor = DataFlowBuilder
                .subscribeToNode(new Child(new MyNode(), new MyNode2()))
                .build();

        System.out.println("------- start buffering events -----------");
        processor.bufferEvent("test");
        processor.bufferEvent(200);
        processor.bufferEvent(50);
        System.out.println("------- complete buffering events -----------\n");

        System.out.println("------ triggering calculation ------");
        processor.triggerCalculation();
    }
}
```

Console output when running the example:

```console
------- start buffering events -----------
MyNode2 event received:test
2 - myNode2 updated
MyNode event received:test
1 - myNode updated
MyNode2 conditional propagate:true
2 - myNode2 updated
MyNode2 conditional propagate:false
------- complete buffering events -----------

------ triggering calculation ------
Child:triggered
```

What’s happening:

- Events are buffered via processor.bufferEvent(...). The underlying nodes receive and process those events, and
  @OnParentUpdate callbacks fire as parents update, but the child’s @OnTrigger is not invoked yet.
- MyNode2’s integer handler conditionally propagates based on the value (> 100). The buffered 200 propagates and causes
  a second "myNode2 updated"; the buffered 50 does not propagate beyond MyNode2.
- Calling processor.triggerCalculation() executes a calculation pass that invokes the child’s @OnTrigger method exactly
  once, after all buffered updates have been applied.

Tips:

- Use bufferEvent when you want to stage multiple inputs and apply them in one triggered calculation, which can help
  avoid intermediate recomputations.
- Combine @OnParentUpdate for fine-grained reaction to parent changes and @OnTrigger to gate when downstream work
  actually happens.
- Conditional propagation from event handlers lets you control whether upstream changes should influence downstream
  computations before the final trigger.

## What a batch runs, and what closes it

A buffered event runs its handlers at once. The triggers below them, the `@AfterTrigger` methods (once per node for
the whole batch) and the `@AfterEvent` methods run once, when the batch is calculated. `triggerCalculation()` calculates
it, and so does the next event, exported service call, `start`, `startComplete`, `stop`, `batchPause` or `batchEnd`,
each before doing its own work. `tearDown` and `init` drop it.

```java
public static class Tick {
    public int last;

    @OnEventHandler
    public boolean on(Integer tick) {
        last = tick;
        System.out.println("tick.on " + tick + " -> " + (tick > 0));
        return tick > 0;
    }

    @AfterTrigger
    public void afterTrigger() { System.out.println("tick.afterTrigger"); }

    @AfterEvent
    public void afterEvent() { System.out.println("tick.afterEvent"); }

    @Stop
    public void stop() { System.out.println("tick.stop"); }
}

public static class Total {
    public Tick tick;

    @OnTrigger
    public boolean calculate() {
        System.out.println("total.calculate last=" + tick.last);
        return true;
    }
}

config.addNode(new Total(config.addNode(new Tick(), "tick")), "total");
```

After `init()` and `start()`:

```console
-- bufferEvent(1), bufferEvent(-2)
tick.on 1 -> true
tick.on -2 -> false
-- triggerCalculation()
total.calculate last=-2
tick.afterTrigger
tick.afterEvent
-- bufferEvent(-3), then onEvent(4)
tick.on -3 -> false
tick.afterTrigger
tick.afterEvent
tick.on 4 -> true
total.calculate last=4
tick.afterTrigger
tick.afterEvent
-- bufferEvent(5), then stop()
tick.on 5 -> true
total.calculate last=5
tick.afterTrigger
tick.afterEvent
tick.stop
tick.afterEvent
-- bufferEvent(6), then batchEnd()
tick.on 6 -> true
total.calculate last=6
tick.afterTrigger
tick.afterEvent
tick.afterEvent
-- bufferEvent(7), then tearDown() and init()
tick.on 7 -> true
tick.afterEvent
tick.afterEvent
-- onEvent(8)
tick.afterEvent
tick.on 8 -> true
total.calculate last=8
tick.afterTrigger
tick.afterEvent
```

- `1` said yes and `-2` said no: the batch's answer is yes, so `total` runs once.
- The batch of `-3` alone said no: `onEvent(4)` closes it first (no `total`, the default `@AfterTrigger` still runs).
- The batch of `7` is dropped by `tearDown`; the next event first closes the emptied batch (one `@AfterEvent`).
- The output is the same in every form.

### The typed `onEvent`

A generated processor also has an `onEvent` method for each event type it handles. It finishes a waiting batch first,
as `onEvent(Object)` does, also when the processor is built with `setSupportReentrancy(false)`:

```console
-- bufferEvent(new Tick(1)), then the typed onEvent(new Tick(2))
ticks.on 1
belowTicks.run last=1
ticks.on 2
belowTicks.run last=2
-- triggerCalculation()
```

Here `ticks` handles `Tick` and `belowTicks` is triggered by it; `triggerCalculation()` has nothing left to do.

## How a batch decides its dependants (runtime 1.2.0)

- A node's answer over a batch is the OR of its calls' answers: a change earlier in the batch is not lost when a later
  event in the batch reports no change. A node not called in the batch has no answer.
- An object with several event handlers answers once, whichever of its handlers the batch called: true through one
  handler and false through another is true, in either order. Its dependants are decided from that one answer at
  `triggerCalculation()`, so a dependant with `@OnTrigger(dirty = false)` does not run. Before runtime 1.2.0 an
  interpreted processor told the dependants each handler's answer separately, and could run both the plain and the
  inverted dependant.
- In a batch, an `@OnParentUpdate` listener still follows each handler call: a guarded one runs after every call that
  answered true, an unguarded one after every call, before the calculation decides the node's final answer. Outside a batch it follows the final
  answer only, see the link below.
- If the node also has a trigger and the trigger runs in the calculation, the trigger's answer alone decides, whatever
  the batch answer of its handlers was; see
  [A node with its own event handler and a trigger](../reference/imperative/triggering.md#a-node-with-its-own-event-handler-and-a-trigger-runtime-120).

## Lifecycle calls and a pending batch (runtime 1.2.0)

- `start`, `startComplete`, `stop`, `batchPause` and `batchEnd` calculate a pending batch first, as a call of its own,
  then run their lifecycle methods.
- Called inside a call of the processor (from a node, or from a `runInEventCycle` action), `start`, `startComplete`,
  `stop` and `tearDown` return at once and run when that call is complete, as a raised event does; see
  [Events raised during an event](../reference/imperative/triggering.md#events-raised-during-an-event). `batchPause`,
  `batchEnd`, `bufferEvent` and `triggerCalculation` are refused there with
  `IllegalStateException("… called inside an event cycle of this processor")`. Before runtime 1.2.0 such a call ran at
  once, and ended the outer call's processing state early, so the rest of that call could re-enter the processor.
- `init` and `tearDown` discard a pending batch: none of its answers reaches a dependant later, in generated and
  interpreted processors alike. The handlers of the buffered events have already run, and their state is not rolled
  back. The emptied batch is still open: the next event, exported service call or `triggerCalculation()` closes it
  first, which runs the `@AfterEvent` methods once, as any calculation does. Before runtime 1.2.0 an interpreted
  processor kept the batch's answers across `tearDown` and `init`, and calculated them at the next call.
