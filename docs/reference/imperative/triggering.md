# Triggering
---

## Triggering children
Event notification is propagated to child instances of event handlers. The notification is sent to any method that is
annotated with an `@OnTrigger` annotation. Trigger propagation is in topological order: a node's handlers and triggers
run after those of every node it depends on. A node's `@OnTrigger` methods run at most once per event, however many of
its parents changed, so one trigger is enough for a node with many parents.

See sample - [TriggerChildren.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/bindnode/triggering/TriggerChildren.java)

```java
public class TriggerChildren {
    public static class MyNode {
        @OnEventHandler
        public boolean handleStringEvent(String stringToProcess) {
            System.out.println("received:" + stringToProcess);
            return true;
        }
    }

    public static class MyNode2 {
        @OnEventHandler
        public boolean handleStringEvent(int intToProcess) {
            System.out.println("received:" + intToProcess);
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

        processor.onEvent("test");
        System.out.println();
        processor.onEvent(200);
    }
}
```

Output
```console
received:test
Child:triggered

received:200
Child:triggered
```

## Order of nodes that do not depend on each other

The build fixes one order for the whole graph, and every generated and interpreted form runs it. Between nodes that
do not depend on each other that order is not promised: it may change with any build. If one node must run before
another, say so: a reference makes the order, and `@NoTriggerReference` makes it without a trigger. The event-in phase
runs parents and declared predecessors first; the after-event phase runs them last.

```java
public static class Step {
    public Source source;
    public String name;

    @OnTrigger
    public boolean run() {
        System.out.println(name + ".run");
        return true;
    }

    @AfterTrigger
    public void afterTrigger() { System.out.println(name + ".afterTrigger"); }

    @AfterEvent
    public void afterEvent() { System.out.println(name + ".afterEvent"); }
}

/** Triggered by the source; ordered after {@code first} by a read-only reference. */
public static class After extends Step {
    @NoTriggerReference
    public Step first;
}

Source source = config.addNode(new Source(), "source");   // prints "source.on <tick>"
Step pricer = config.addNode(new Step(source, "pricer"), "pricer");
// both are triggered by source; publisher is declared to run after pricer
config.addNode(new After(source, "publisher", pricer), "publisher");
```

Output of `init()` then `onEvent(1)`, the same in every form:

```console
publisher.afterEvent
pricer.afterEvent
-- onEvent(1)
source.on 1
pricer.run
publisher.run
publisher.afterTrigger
pricer.afterTrigger
publisher.afterEvent
pricer.afterEvent
```

## Conditional triggering children
Event notification is propagated to child instances of event handlers if the event handler method returns a true value. 
A false return value will cause the event processor to swallow the triggering notification.

See sample - [ConditionalTriggerChildren.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/bindnode/triggering/ConditionalTriggerChildren.java)

```java
public class ConditionalTriggerChildren {
    public static class MyNode {
        @OnEventHandler
        public boolean handleStringEvent(String stringToProcess) {
            System.out.println("received:" + stringToProcess);
            return true;
        }
    }

    public static class MyNode2 {
        @OnEventHandler
        public boolean handleStringEvent(int intToProcess) {
            boolean propagate = intToProcess > 100;
            System.out.println("conditional propagate:" + propagate);
            return propagate;
        }
    }

    public static class Child{
        private final MyNode myNode;
        private final MyNode2 myNode2;

        public Child(MyNode myNode, MyNode2 myNode2) {
            this.myNode = myNode;
            this.myNode2 = myNode2;
        }

        @OnTrigger
        public boolean triggered(){
            System.out.println("Child:triggered");
            return true;
        }
    }

    public static void main(String[] args) {
        var processor = DataFlowBuilder
                .subscribeToNode(new Child(new MyNode(), new MyNode2()))
                .build();

        processor.onEvent("test");
        System.out.println();
        processor.onEvent(200);
        System.out.println();
        processor.onEvent(50);
    }
}
```

Output
```console
received:test
Child:triggered

conditional propagate:true
Child:triggered

conditional propagate:false
```

## Identify triggering parent

It is possible to identify the parent that has triggered a change by adding an `@OnParentUpdate` annotation to a child 
instance. The method must accept a single parameter of the type of the parent to observe. The OnParent callback gives
granular detail of which parent has changed, whereas OnTrigger callbacks signify that at least one parent is triggering.

See sample - [IdentifyTriggerParent.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/bindnode/triggering/IdentifyTriggerParent.java)

The OnParent callbacks are guaranteed to be received before the child's own handlers and its OnTrigger callback. Each
is called once per event, as soon as that parent has finished, so in the output below `2 - myNode2 updated` comes
before `MyNode` runs.

```java
public class IdentifyTriggerParent {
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

        processor.onEvent("test");
        System.out.println();
        processor.onEvent(200);
        System.out.println();
        processor.onEvent(50);
    }
}
```

Output
```console
MyNode2 event received:test
2 - myNode2 updated
MyNode event received:test
1 - myNode updated
Child:triggered

MyNode2 conditional propagate:true
2 - myNode2 updated
Child:triggered

MyNode2 conditional propagate:false
```

### Guarded and unguarded

An `@OnParentUpdate` method is guarded by default: it is called only when the parent's final answer was yes. With
`guarded = false` it is called whenever the parent ran, whatever it answered. A parent's method marked not to propagate
(`@OnEventHandler(propagate = false)`, `@NoPropagateFunction`, `@ExportService(propagate = false)`) tells no listener.
The guarded methods for a parent are called before the unguarded ones.

When a method's parent is found by type, a node gets one `@OnParentUpdate` method per parent. To have a guarded and an
unguarded method for the same parent, name the parent's field in both, as below. Constructors are omitted.

**Known limit.** A node with two `@OnParentUpdate` methods for the same parent, both finding it by type, is told
through only one of them, in every form, as in earlier releases. Both should be called; that comes in a later release.
Until then, name the parent's field in each method.

A read-only parent (`@NoTriggerReference`) tells its child through `@OnParentUpdate` too, though it never triggers it.
A node is never told in the middle of another node's visit, and always before clean-up.

```java
public static class Sensor {
    @OnEventHandler
    public boolean onReading(Integer reading) {
        System.out.println("sensor.onReading " + reading + " -> " + (reading > 0));
        return reading > 0;
    }

    /** Runs, but its answer is ignored and it triggers nothing. */
    @OnEventHandler(propagate = false)
    public boolean onLabel(String label) {
        System.out.println("sensor.onLabel " + label + " -> true (propagate = false)");
        return true;
    }
}

public static class Display {
    public Sensor sensor;

    @OnParentUpdate(value = "sensor", guarded = false)
    public void sensorRan(Sensor sensor) { System.out.println("display.sensorRan (guarded = false)"); }

    @OnParentUpdate("sensor")
    public void sensorChanged(Sensor sensor) { System.out.println("display.sensorChanged (guarded)"); }

    @OnTrigger
    public boolean show() {
        System.out.println("display.show");
        return true;
    }
}

/** Only an unguarded listener. */
public static class Logger {
    public Sensor sensor;

    @OnParentUpdate(guarded = false)
    public void sensorRan(Sensor sensor) { System.out.println("logger.sensorRan (guarded = false)"); }

    @OnTrigger
    public boolean log() {
        System.out.println("logger.log");
        return true;
    }
}

public interface Calibration {
    boolean calibrate(int offset);
}

/** An exported method marked not to propagate: it runs, its answer is ignored, it triggers nothing. */
public static class Calibrator implements @ExportService Calibration {
    @Override
    @NoPropagateFunction
    public boolean calibrate(int offset) {
        System.out.println("calibrator.calibrate " + offset + " -> true (@NoPropagateFunction)");
        return true;
    }

    @AfterTrigger
    public void always() { System.out.println("calibrator.always"); }
}

public static class Gauge {
    public Calibrator calibrator;

    @OnParentUpdate(guarded = false)
    public void calibratorRan(Calibrator calibrator) { System.out.println("gauge.calibratorRan (guarded = false)"); }

    @OnTrigger
    public boolean show() {
        System.out.println("gauge.show");
        return true;
    }

    @AfterEvent
    public void afterEvent() { System.out.println("gauge.afterEvent"); }
}

Sensor sensor = config.addNode(new Sensor(), "sensor");
config.addNode(new Display(sensor), "display");
config.addNode(new Logger(sensor), "logger");
config.addNode(new Gauge(new Calibrator()), "gauge");
```

`init()`, then sending `5`, `-1` and `"kitchen"`, then calling `calibrate(3)` on the exported service, prints (the
`sensor.always`, `sensor.changed` and `sensor.unchanged` lines come from `Sensor`'s three `@AfterTrigger` methods, see
[callbacks](callbacks.md#when-an-aftertrigger-method-runs)):

```console
gauge.afterEvent
-- onEvent(5)
sensor.onReading 5 -> true
display.sensorChanged (guarded)
display.sensorRan (guarded = false)
logger.sensorRan (guarded = false)
display.show
logger.log
sensor.changed
sensor.always
gauge.afterEvent
-- onEvent(-1)
sensor.onReading -1 -> false
display.sensorRan (guarded = false)
logger.sensorRan (guarded = false)
sensor.unchanged
sensor.always
gauge.afterEvent
-- onEvent("kitchen")
sensor.onLabel kitchen -> true (propagate = false)
sensor.always
gauge.afterEvent
-- calibrate(3), an exported method marked @NoPropagateFunction
calibrator.calibrate 3 -> true (@NoPropagateFunction)
calibrator.always
gauge.afterEvent
```

- On `-1` the sensor said no: only the unguarded methods are told.
- `"kitchen"` and `calibrate(3)` run a method marked not to propagate: it runs and the node counts as having run (its
  default `@AfterTrigger` runs), but no listener is told and no trigger below runs.
- Mark the implementing method with `@NoPropagateFunction`, as above. Marked only on the interface method, a generated
  processor honours it and an interpreted processor does not.

## Identifying parent by name
When a child has multiple parents of the same type then name resolution can be used to identify the parent that has 
triggered the update. Add the variable name to the `@OnParentyUpdate` annotation to enforce name and type resolution.
The OnParent callback is invoked according to the same rules as conditional triggering. 

See sample - [IdentifyTriggerParentById.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/bindnode/triggering/IdentifyTriggerParentById.java)

```java
public class IdentifyTriggerParentById {
    public static class MyNode {
        private final String name;

        public MyNode(String name) {
            this.name = name;
        }

        @OnEventHandler
        public boolean handleStringEvent(String stringToProcess) {
            System.out.println(name + " event received:" + stringToProcess);
            return stringToProcess.equals("*") | stringToProcess.equals(name);
        }
    }

    public static class Child{
        private final MyNode myNode_a;
        private final MyNode myNode_b;

        public Child(MyNode myNode_a, MyNode myNode_b) {
            this.myNode_a = myNode_a;
            this.myNode_b = myNode_b;
        }

        @OnParentUpdate(value = "myNode_a")
        public void node_a_Updated(MyNode myNode_a){
            System.out.println("Parent A updated");
        }

        @OnParentUpdate("myNode_b")
        public void node_b_Updated(MyNode myNode_b){
            System.out.println("Parent B updated");
        }

        @OnTrigger
        public boolean triggered(){
            System.out.println("Child:triggered");
            return true;
        }
    }

    public static void main(String[] args) {
        var processor = DataFlowBuilder
                .subscribeToNode(new Child(new MyNode("A"), new MyNode("B")))
                .build();

        processor.init();
        processor.onEvent("test");
        System.out.println();
        processor.onEvent("*");
        System.out.println();
        processor.onEvent("A");
        System.out.println();
        processor.onEvent("B");
    }
}
```

Output
```console
A event received:test
B event received:test

A event received:*
Parent A updated
B event received:*
Parent B updated
Child:triggered

A event received:A
Parent A updated
B event received:A
Child:triggered

A event received:B
B event received:B
Parent B updated
Child:triggered
```

## A node with its own event handler and a trigger (runtime 1.2.0)

A node can have its own `@OnEventHandler` methods (or exported service methods) and `@OnTrigger` methods. In one
call of the processor (an event, an exported service call, or a buffered batch and its `triggerCalculation()`), at the
node's place in the order, after every node above it:

1. its `@OnParentUpdate` methods run, as before;
2. then its own event handlers or exported method, if the call reaches them;
3. then its triggers, if one of its parents changed.

If the triggers run, their answer alone decides whether the node's dependants run: a trigger that returns `false` holds
back a change its handler reported, and a trigger that returns `true` passes one on that its handler did not report. If
no trigger runs, the handlers' answer stands. A method that returns nothing answers yes. In a buffered batch the answers
of the node's handlers are ORed over the batch first, and the triggers, if they run in the calculation, have the final
say. Guards, `@OnTrigger(dirty = false)`, `@NoPropagateFunction`, `propagate = false` and `@AfterTrigger`
keep their meaning: a node's `@AfterTrigger` method follows its mode, from the answers of every method of the node
that ran (see [callbacks](callbacks.md#when-an-aftertrigger-method-runs)).

The nodes below that listen to this node with `@OnParentUpdate` are told once per call, after the last of the node's
methods that ran: a guarded listener (the default) only when the node's final answer is yes, the same answer its
dependants' triggers follow; a listener with `guarded = false` whatever the answer. Guarded listeners are told before
unguarded ones. A node none of whose methods ran tells no listener. An exported method counts as an event handler
here, in generated and interpreted processors alike, and one with `propagate = false` tells no listener. In a buffered
batch the listeners follow each handler call instead, before the calculation decides the node's final answer: a guarded
listener after each call that answered yes, an unguarded one after every call.

A node with several handlers of one event, or several `@OnTrigger` methods, answers yes if any of them that ran
returned `true` or returns nothing: its handlers' answer is the OR of the handlers that ran, and its triggers' answer
the OR of the triggers that ran. A handler's yes still does not overrule triggers that all said no.

### Example: a price whose trigger holds back small moves

```java
public record Quote(double price) { }

public static class Market {
    @OnEventHandler
    public boolean onQuote(Quote quote) {
        return true;
    }
}

public static class Price {
    public Market market;
    private double last;
    private double published;

    @OnEventHandler
    public boolean onQuote(Quote quote) {
        last = quote.price();
        return true;
    }

    // publishes only a move of 0.5 or more
    @OnTrigger
    public boolean publish() {
        if (Math.abs(last - published) < 0.5) {
            return false;
        }
        published = last;
        return true;
    }
}

public static class Display {
    public Price price;

    @OnTrigger
    public boolean show() {
        System.out.println("display " + price.published);
        return true;
    }
}
```

Sending `Quote(100.0)`, `Quote(100.2)` and `Quote(101.0)` prints, from runtime 1.2.0:

```console
display 100.0
display 101.0
```

`Price.onQuote` stores the quote, then `publish` sees it and holds back the 0.2 move.

### Changes from earlier releases

Before runtime 1.2.0 the same graph printed:

```console
display 0.0
display 100.0
display 100.0
```

- **Generated processors** ran the trigger of such a node before its handler when both ran for the same event, and the
  later call's answer won. So `publish` worked on the previous quote, and `onQuote`'s `true` let every quote through.
  A node with a handler that returns nothing also passed on every change, even when its trigger returned `false`; and a
  node with a trigger that returns nothing passed on every change, even when its handler returned `false`.
- **Interpreted processors** ran the trigger before the handler too, and passed on a change when either method
  reported one; a dependant with `@OnTrigger(dirty = false)` could run as well. In an exported service call they called
  every implementing node's method before any trigger; now each implementing node is called at its place, after the
  triggers above it, as in a generated processor.
- **Several handlers or triggers.** Generated processors let the last of a node's handlers of one event, or the last of
  its triggers, decide; a node with two triggers also ran its handler after them. Interpreted processors passed on a
  change when any of them reported one, but a dependant with `@OnTrigger(dirty = false)` could run as well when another
  of them reported none. Both now answer as described above.
- **A handler beside a method that returns nothing.** In a generated processor, a node with a method that returns
  nothing (an exported method, or a handler of another event, also one with the same method name) passed on a change
  from every call, even one in which only its boolean handler ran and returned `false`; each call now answers for the
  methods that ran in it, as in an interpreted processor. In the same way, below a node whose only methods are
  triggers, one returning nothing and one a boolean, a guarded `@OnParentUpdate` no longer runs after the boolean
  trigger returned `false`. With `Display` below a `Level`, sending `5` twice and then calling `reset()` prints
  `display 5` and `display 0`, where earlier releases printed `display 5` twice before `display 0`:

  ```java
  public interface Reset { void reset(); }

  public static class Level implements @ExportService Reset {
      public int level;

      @OnEventHandler
      public boolean onReading(Integer reading) {
          boolean changed = reading != level;
          level = reading;
          return changed;
      }

      @Override
      public void reset() {
          level = 0;
      }
  }
  ```
- **Handlers of one name for an event and its supertype.** A node with, say, `on(Integer)` and `on(Number)` is reached
  by an `Integer` through both. A generated processor passed the event uncast, so both calls went to `on(Integer)`: it
  ran twice and `on(Number)` never ran, and a node where one of the two returns nothing and the other a boolean could
  fail to compile. Each is now called once, with the event cast to its parameter type, as in an interpreted processor.
- **Exported services implemented by several nodes.** A generated processor's service call could call a dependant once
  for each implementing node above it. When the call reaches a node with its own handler and a trigger, every callback
  in the call is now called once, as in an interpreted processor.

**Is a graph affected?** Only through nodes that have both their own `@OnEventHandler` (or exported service) method and
an `@OnTrigger` method, nodes with several handlers (or exported methods) or several `@OnTrigger` methods, and, in an
interpreted processor, exported services implemented by several nodes.

- In a generated processor such a node behaves differently when its handler and its trigger can run in the same call
  (the handler takes an event a parent also handles, or an exported method that a node above it also implements), or
  when one of its methods returns nothing and another returns a boolean. The generator names these nodes in an INFO
  message of the build log, for the example above `... Nodes whose calls change: [price_1]`, and a node with several
  handlers or triggers in a second one, `... Nodes with several handlers or triggers whose answers change: [level_1]`,
  and a node with handlers of one name for an event and its supertype in a third, `... Nodes whose handlers of one
  name are called with the event cast: [...]`.
  No message means this rule changes nothing in that generated processor. A builder used beside an older runtime
  refuses to build with [FLX-1061](../../troubleshooting/errors/FLX-1061.md).
- In an interpreted processor such a node can also behave differently in a buffered batch, and an exported service
  implemented by several nodes calls them in a different order when a trigger lies between them.

**Letting the handler's answer decide.** There is no switch, and the exact old output cannot be restored: the handler
now runs first, so the trigger sees what the handler stored. To let the handler's answer decide whether the dependants
run, keep it in a field and return it from the trigger. For the example above, with `publish` returning the answer
`onQuote` kept, every quote reaches `Display` again, but it shows the price `publish` last accepted:

```console
display 100.0
display 100.0
display 101.0
```

To run work before the handler, as the trigger used to, move that work into an `@OnTrigger` method of a node of its own
between the parent and this node.

## A handler that says no, and a trigger

The node's own handler never triggers it. In the example below `quote` handles the same event as its parent `a` and
always answers no; its trigger runs only when `a` said yes, and then the trigger's yes passes the change to
`belowQuote`. When `a` says no, the trigger does not run and the handler's no stands.

## Both kinds of trigger on one node

A node can have an `@OnTrigger` method and an `@OnTrigger(dirty = false)` method. Each follows its own condition:

- the normal trigger runs when at least one parent that can trigger the node ran and said yes;
- the `dirty = false` trigger runs when at least one such parent ran and said no. A yes from another parent neither
  runs it nor stops it. A parent that did not run, or whose method does not propagate, does not count;
- the node's answer is yes if any trigger that ran said yes.

```java
/** Says what each of the two feeds answers. */
public record Answers(boolean a, boolean b) { }

public static class Feed {
    public String name;

    @OnEventHandler
    public boolean on(Answers answers) {
        boolean answer = name.equals("a") ? answers.a() : answers.b();
        System.out.println("feed " + name + " -> " + answer);
        return answer;
    }
}

/** One trigger runs when a parent said yes, the other when a parent said no. */
public static class Both {
    public Feed a;
    public Feed b;

    @OnTrigger
    public boolean onChange() {
        System.out.println("both.onChange -> true");
        return true;
    }

    @OnTrigger(dirty = false)
    public boolean onNoChange() {
        System.out.println("both.onNoChange -> false");
        return false;
    }

    @AfterTrigger
    public void afterTrigger() { System.out.println("both.afterTrigger"); }
}

/** Its own handler says no; its trigger runs when feed a said yes, and its answer decides. */
public static class Quote {
    public Feed a;

    @OnParentUpdate
    public void feedChanged(Feed feed) { System.out.println("quote.feedChanged"); }

    @OnEventHandler
    public boolean on(Answers answers) {
        System.out.println("quote.on -> false");
        return false;
    }

    @OnTrigger
    public boolean publish() {
        System.out.println("quote.publish -> true");
        return true;
    }
}

// BelowBoth and BelowQuote each have one @OnTrigger that prints "belowBoth.run" or "belowQuote.run"
Feed a = config.addNode(new Feed("a"), "a");
Feed b = config.addNode(new Feed("b"), "b");
config.addNode(new BelowBoth(config.addNode(new Both(a, b), "both")), "belowBoth");
config.addNode(new BelowQuote(config.addNode(new Quote(a), "quote")), "belowQuote");
```

Output for `Answers(true, true)`, `Answers(false, false)` and `Answers(true, false)`, the same in every form:

```console
-- a=true b=true
feed a -> true
quote.feedChanged
feed b -> true
both.onChange -> true
belowBoth.run
quote.on -> false
quote.publish -> true
belowQuote.run
both.afterTrigger
-- a=false b=false
feed a -> false
feed b -> false
both.onNoChange -> false
quote.on -> false
both.afterTrigger
-- a=true b=false
feed a -> true
quote.feedChanged
feed b -> false
both.onChange -> true
both.onNoChange -> false
belowBoth.run
quote.on -> false
quote.publish -> true
belowQuote.run
both.afterTrigger
```

- With both feeds yes only `onChange` runs; with both no only `onNoChange` runs, and `belowBoth` does not run because
  the only trigger that ran said no. With one of each, both triggers run and `onChange`'s yes is the node's answer.
- `quote.feedChanged` is called as soon as `a` has finished, before `quote`'s own handler.

## Events raised during an event

A node can raise an event through an injected `EventDispatcher` (or `DataFlowContext.getEventDispatcher()`). The event
is not dispatched at once. It waits until the current event is complete, clean-up included, and then runs as an event
of its own, with its own `@AfterEvent` calls and its own audit record.

| call | where the event goes |
|---|---|
| `queueReentrantEvent(e)` | the back of the waiting events |
| `processAsNewEventCycle(e)` | the back of the waiting events; called when no event is running, it runs one at once |
| `processReentrantEvent(e)` | the front of the waiting events |
| `processReentrantEvents(list)` | the front, in the list's order |

The graph's references must not form a cycle, and the build refuses one. That does not limit the design: "A decides,
B reacts, A sees B's result" is two events, the second raised by B. Check first whether one `@OnTrigger` over several
parents does the job in one event.

A node can also call its own processor's `stop()`, `start()`, `startComplete()` or `tearDown()` during an event. The
call returns at once and runs when the event is complete, in turn with the raised events, as the same call made from
outside would. `bufferEvent`, `triggerCalculation` and the processor's own exported services are refused inside an
event with an `IllegalStateException`.

If the event then fails, the raised events are dropped, but a `stop()` asked for in it still runs: the failed event is
closed (its `@AfterFailedEvent` methods), then the stop runs as it would without the failure, once per request, with
its own `@AfterEvent` calls and delivering the events it raises, in the order it would without the failure (an
event a stop raises at the back waits behind the stops still asked for), then the caller gets the original error. A `start()`, `startComplete()` or `tearDown()` asked for in a failed event is dropped.

```java
public static class Commands {
    @Inject
    public EventDispatcher dispatcher;

    @OnEventHandler
    public boolean on(String command) {
        System.out.println("commands.on " + command);
        switch (command) {
            case "raise" -> {
                dispatcher.processAsNewEventCycle(1);
                dispatcher.processAsNewEventCycle(2);
                dispatcher.queueReentrantEvent(3);
                dispatcher.processReentrantEvent(4);
                System.out.println("commands.on raised 1, 2, 3 at the back, 4 at the front");
            }
            case "stop" -> {
                processor.stop();
                System.out.println("commands.on stop() returned");
            }
            case "stopThenFail" -> {
                dispatcher.queueReentrantEvent(5);
                processor.stop();
                throw new IllegalStateException("event failed after stop()");
            }
            default -> { }
        }
        return true;
    }

    @OnEventHandler
    public boolean on(Integer raised) {
        System.out.println("commands.on " + raised);
        return true;
    }

    @Stop
    public void stop() { System.out.println("commands.stop"); }

    @AfterEvent
    public void afterEvent() { System.out.println("commands.afterEvent"); }

    @AfterFailedEvent
    public void afterFailedEvent() { System.out.println("commands.afterFailedEvent"); }
}
// Below has an @OnTrigger on Commands printing "below.run" and an @AfterEvent printing "below.afterEvent";
// processor is the DataFlow itself, held in a static field.
```

Output of `onEvent("raise")` and `onEvent("stop")`, the same in every form:

```console
-- onEvent("raise")
commands.on raise
commands.on raised 1, 2, 3 at the back, 4 at the front
below.run
below.afterEvent
commands.afterEvent
commands.on 4
below.run
below.afterEvent
commands.afterEvent
commands.on 1
below.run
below.afterEvent
commands.afterEvent
commands.on 2
below.run
below.afterEvent
commands.afterEvent
commands.on 3
below.run
below.afterEvent
commands.afterEvent
-- onEvent("stop")
commands.on stop
commands.on stop() returned
below.run
below.afterEvent
commands.afterEvent
commands.stop
below.afterEvent
commands.afterEvent
```

Then `onEvent("stopThenFail")`, caught by the caller:

```console
-- onEvent("stopThenFail")
commands.on stopThenFail
commands.afterFailedEvent
commands.stop
below.afterEvent
commands.afterEvent
caller caught java.lang.IllegalStateException: event failed after stop()
```

Called by the host when no event is running, `processReentrantEvent(8)` only queues the event, and
`processAsNewEventCycle(9)` runs `9` at once and then the waiting `8`:

```console
-- from the host, outside an event: processReentrantEvent(8)
-- from the host, outside an event: processAsNewEventCycle(9)
commands.on 9
below.run
below.afterEvent
commands.afterEvent
commands.on 8
below.run
below.afterEvent
commands.afterEvent
```

A raised event's audit record looks like the record of the same event sent from outside: nothing in it says it was
raised by a node. Below, `relay` handles `"go"` by raising `7`; the record of the raised `7` and of a `7` sent by the
host are the same, apart from the times, which are left out here:

```console
-- onEvent("go"), which raises 7
record:
eventLogRecord: 
    groupingId: null
    event: String
    eventToString: go
    thread: main
    nodeLogs: 
        - relay: { thread: main, method: on, annotation: OnEventHandler, command: go}
record:
eventLogRecord: 
    groupingId: null
    event: Integer
    eventToString: 7
    thread: main
    nodeLogs: 
        - relay: { thread: main, method: on, annotation: OnEventHandler, value: 7}
-- onEvent(7) from outside
record:
eventLogRecord: 
    groupingId: null
    event: Integer
    eventToString: 7
    thread: main
    nodeLogs: 
        - relay: { thread: main, method: on, annotation: OnEventHandler, value: 7}
```

See [audit logging](../../how-to/audit-logging-dataflow.md).

## Dirty filtering switched off

`setSupportDirtyFiltering(false)` (set by the low-latency profiles) changes how the generated code checks answers, not
which nodes run: a node still runs only when a parent that can trigger it changed. Below a gate that says no, a node
with a `void` trigger does not run, and neither does the node below it.

```java
config.setSupportDirtyFiltering(false);
// reading (handler, yes) -> gate (boolean trigger: value > 10) -> relay (void trigger) -> counter (void trigger)
config.addNode(new Counter(new Relay(new Gate(new Reading()))), "counter");
```

Output for `onEvent(5)` then `onEvent(50)`, the same in every form:

```console
-- onEvent(5)
reading.on 5
gate.open -> false
-- onEvent(50)
reading.on 50
gate.open -> true
relay.relay
counter.count
```

`relay` and `counter` are declared `@OnTrigger(failBuildIfMissingBooleanReturn = false)`: with the builder's
annotation processor on the compile path, javac refuses a `void` `@OnTrigger` without it.
