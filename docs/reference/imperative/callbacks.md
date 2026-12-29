# Callbacks
---

An event is processed in two phases:

1. **Event in**, parents first (topological order): `@OnParentUpdate`, `@OnEventHandler` and `@OnTrigger` methods.
2. **After event**, children first (reverse topological order): first every `@AfterTrigger` method that is due, then
   every `@AfterEvent` method.

By the after-event phase every decision of the event has been made, so it is the place for a side effect that must see
the event's final state: flushing a batch of output, clearing per-event state, publishing a summary. Use something
outside the graph only when the result must come back as an event of its own, or the effect is asynchronous. An event a
node raises runs after both phases; see [Events raised during an event](triggering.md#events-raised-during-an-event).

## After event callback
Register for a post event method callback with the `@AfterEvent` annotation. The method runs on every node that has
one, at the end of every call of the processor that does work: an event that a handler of the graph takes, `init`,
`start`, `startComplete`, `stop`, `tearDown`, `batchPause`, `batchEnd`, an exported service call, a buffered batch (once,
at its calculation) and a `runInEventCycle` action. Unlike `@AfterTrigger`, it does not depend on whether the node ran.

`@AfterEvent` is not a trigger. A node whose only methods are `@AfterEvent` (or `@AfterTrigger`) never runs in the
event-in phase and never tells a child it changed, so a child's `@OnTrigger` below it never runs. To pass a value on,
give the node an `@OnEventHandler` or an `@OnTrigger`.

A failed event (a node's method throws) does not run `@AfterEvent`; it runs the
[`@AfterFailedEvent`](../../runtime/failed-event-cycles.md) methods instead. A `runInEventCycle` action that throws is
the host's failure, not a node's, so `@AfterEvent` still runs.

An event of a type no node handles is not a call of the processor: no `@AfterEvent` or `@AfterTrigger` method runs, and
only the unknown-event handler, when one is set, receives it. An event of a type the graph handles is a call even when
no handler's filter takes it, so `@AfterEvent` methods run. From runtime 1.2.0 the interpreter follows this rule too;
before, it ran the `@AfterEvent` methods for an event no node handles, and told its auditors that the event arrived
and completed. Now no form writes an audit record for such an event:

```console
labels.afterEvent
audit record: Init
-- onEvent("a")
labels.on a
labels.afterEvent
audit record: a
-- onEvent(1.5), no node takes a Double
-- onEvent("b")
labels.on b
labels.afterEvent
audit record: b
```

Here `labels` handles `String` and has an `@AfterEvent` method; the graph has an event audit, and its log sink prints
each record's event.

See sample - [AfterEventCallback.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/bindnode/callback/AfterEventCallback.java)

```java
public class AfterEventCallback {
    public static class MyNode {
        @Initialise
        public void init(){
            System.out.println("MyNode::init");
        }

        @OnEventHandler
        public boolean handleStringEvent(String stringToProcess) {
            System.out.println("MyNode::handleStringEvent received:" + stringToProcess);
            return true;
        }

        @AfterEvent
        public void afterEvent(){
            System.out.println("MyNode::afterEvent");
        }
    }

    public static void main(String[] args) {
        var processor = DataFlowBuilder
                .subscribeToNode(new MyNode())
                .build();

        System.out.println();
        processor.onEvent("TEST");
        System.out.println();
        processor.onEvent(23);
    }
}
```

Output
```console
MyNode::init
MyNode::afterEvent

MyNode::handleStringEvent received:TEST
MyNode::afterEvent

```

`init()` runs `@AfterEvent` after the `@Initialise` methods (`DataFlowBuilder...build()` calls `init()`). The `Integer`
23 runs nothing: no node handles it.

## After trigger callback
Register for a post trigger method callback with the `@AfterTrigger` annotation. The callback is only executed if this
node ran in the event: one of its event handlers, exported methods or triggers was called. Unlike `@AfterEvent`, which
runs on every node.

See sample - [AfterTriggerCallback.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/bindnode/callback/AfterTriggerCallback.java)

```java
public class AfterTriggerCallback {
    public static class MyNode {
        @Initialise
        public void init(){
            System.out.println("MyNode::init");
        }

        @OnEventHandler
        public boolean handleStringEvent(String stringToProcess) {
            System.out.println("MyNode::handleStringEvent received:" + stringToProcess);
            return true;
        }

        @AfterTrigger
        public void afterTrigger(){
            System.out.println("MyNode::afterTrigger");
        }
    }

    public static void main(String[] args) {
        var processor = DataFlowBuilder
                .subscribeToNode(new MyNode())
                .build();

        System.out.println();
        processor.onEvent("TEST");
        System.out.println();
        processor.onEvent(23);
    }
}
```

Output
```console
MyNode::init

MyNode::handleStringEvent received:TEST
MyNode::afterTrigger
```

### When an `@AfterTrigger` method runs

From runtime 1.2.0, generated and interpreted processors follow one rule. A node's `@AfterTrigger` method can run only
when the node **ran** in the call: one of its event handlers, its triggers or its exported methods was called (in an
event, an exported service call, or a buffered batch and its `triggerCalculation`). A node only told of a parent's
change through `@OnParentUpdate` did not run, and neither did a node marked dirty through `DataFlowContext.markDirty`.

Whether it then runs depends on the method's mode, `@AfterTrigger(AfterTriggerMode.…)`:

| mode | the method runs when the node ran and |
|---|---|
| `ALWAYS` (the default) | always, whatever its methods answered |
| `TRIGGERED` | at least one of its methods said yes |
| `NO_CHANGE` | at least one of its methods said no, and none said yes |

- **Yes** is a method that returned `true`, or returned nothing and finished normally. **No** is a method that returned
  `false`. A processor used as a node answers with its change report.
- A method marked not to propagate (`@OnEventHandler(propagate = false)`, `@NoPropagateFunction`, or an exported
  service with `propagate = false`) runs the node, but answers neither yes nor no.
- A handler's yes is a yes even when a trigger of the same node then says no and holds the change back from its
  dependants: a `TRIGGERED` method runs, a `NO_CHANGE` method does not.
- Answers are gathered over the whole call: a node that runs more than once in it (its handler and its trigger, or
  several buffered events of one batch) is called back once, from everything it answered.
- A node may have several `@AfterTrigger` methods. Each follows its own mode, and each runs at most once per call. The
  methods run in an order that isn't promised; every form runs them in the same order, but do not rely on it: if one must
  run before another, make them one method.
- The methods run after every handler and trigger of the call, children first, before any `@AfterEvent` method.
- A node with no handler, exported method or trigger never runs, so its `@AfterTrigger` methods are never called, even
  when a parent changed. Put such clean-up in `@AfterEvent`.

```java
public class Limit {
    @OnEventHandler
    public boolean price(Double price) { return price > 100; }

    @AfterTrigger(AfterTriggerMode.TRIGGERED)
    public void breached() { }   // only after a price above the limit

    @AfterTrigger(AfterTriggerMode.NO_CHANGE)
    public void withinLimit() { } // only after a price within it
}
```

### Example: the three modes

`price` answers yes to a positive price and no otherwise. `limit` runs when `price` said yes, and always answers no.
`bridge` has only clean-up methods, and `belowBridge` holds a reference to it. Constructors are omitted.

```java
public static class Price {
    @OnEventHandler
    public boolean onPrice(Integer price) {
        System.out.println("price.onPrice " + price + " -> " + (price > 0));
        return price > 0;
    }

    @AfterTrigger
    public void always() { System.out.println("price.always"); }

    @AfterTrigger(AfterTriggerMode.TRIGGERED)
    public void changed() { System.out.println("price.changed"); }

    @AfterTrigger(AfterTriggerMode.NO_CHANGE)
    public void unchanged() { System.out.println("price.unchanged"); }

    @AfterEvent
    public void afterEvent() { System.out.println("price.afterEvent"); }
}

public static class Limit {
    public Price price;

    @OnTrigger
    public boolean check() {
        System.out.println("limit.check -> false");
        return false;
    }

    // always(), changed(), unchanged() and afterEvent() as in Price, printing "limit..."
}

/** No handler and no trigger: only clean-up methods. */
public static class Bridge {
    public Price price;

    @AfterTrigger
    public void afterTrigger() { System.out.println("bridge.afterTrigger"); }

    @AfterEvent
    public void afterEvent() { System.out.println("bridge.afterEvent"); }
}

public static class BelowBridge {
    public Bridge bridge;

    @OnTrigger
    public boolean run() {
        System.out.println("belowBridge.run");
        return true;
    }
}

Price price = config.addNode(new Price(), "price");
config.addNode(new Limit(price), "limit");
config.addNode(new BelowBridge(new Bridge(price)), "belowBridge");

processor.init();
processor.onEvent(5);
processor.onEvent(-1);
```

Output, the same for generated and interpreted processors:

```console
limit.afterEvent
bridge.afterEvent
price.afterEvent
-- onEvent(5)
price.onPrice 5 -> true
limit.check -> false
limit.unchanged
limit.always
price.changed
price.always
limit.afterEvent
bridge.afterEvent
price.afterEvent
-- onEvent(-1)
price.onPrice -1 -> false
price.unchanged
price.always
limit.afterEvent
bridge.afterEvent
price.afterEvent
```

- On `5`, `limit` ran and said no: `always` and `unchanged` run, `changed` does not. `price` said yes: `always` and
  `changed` run.
- On `-1`, `limit` did not run, so none of its `@AfterTrigger` methods run; its `@AfterEvent` still does.
- `bridge` never runs, so `bridge.afterTrigger` and `belowBridge.run` never appear.

A builder used beside a runtime that does not have the modes refuses to build with
[FLX-1061](../../troubleshooting/errors/FLX-1061.md); it does not fall back to an older rule.