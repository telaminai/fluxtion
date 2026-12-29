# Basics
---

## Handle event input 
Sends an incoming event to the EventProcessor to trigger a new stream calculation. Any method annotated with
`@OnEventHandler` whose parameter type the event is an instance of receives the event from the event processor.

See sample - [WrapNode.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/bindnode/subscribe/WrapNode.java)

```java
public class WrapNode {
    public static class MyNode {
        @OnEventHandler
        public boolean handleStringEvent(String stringToProcess) {
            System.out.println("received:" + stringToProcess);
            return true;
        }
    }

    public static void main(String[] args) {
        var processor = DataFlowBuilder
                .subscribeToNode(new MyNode())
                .build();

        processor.onEvent("TEST");
    }
}
```

Output
```console
received:TEST
```

## Handle multiple event types
An event handler class can handle multiple event types. Add as many handler methods as required and annotate each method
with an `@OnEventHandler` annotation.

See sample - [MultipleEventTypes.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/bindnode/subscribe/MultipleEventTypes.java)

```java
public class MultipleEventTypes {

    public static class MyNode {
        @OnEventHandler
        public boolean handleStringEvent(String stringToProcess) {
            System.out.println("String received:" + stringToProcess);
            return true;
        }

        @OnEventHandler
        public boolean handleIntEvent(int intToProcess) {
            System.out.println("Int received:" + intToProcess);
            return true;
        }
    }

    public static void main(String[] args) {
        var processor = DataFlowBuilder
                .subscribeToNode(new MyNode())
                .build();

        processor.onEvent("TEST");
        processor.onEvent(16);
    }
}
```

Output
```console
String received:TEST
Int received:16
```

## A primitive handler and its wrapper's handler
A handler of a primitive type and a handler of its wrapper both receive the boxed value: `on(int)` and `on(Integer)`
each run once, and so do the nodes below each, whether the event is sent as `onEvent((Object) 5)` or through the
`onEvent(int)` overload. The same holds for the other seven primitives.

```java
public static class Primitive {
    @OnEventHandler
    public boolean on(int value) {
        System.out.println("primitive.on(int) " + value);
        return true;
    }
}

public static class Wrapper {
    @OnEventHandler
    public boolean on(Integer value) {
        System.out.println("wrapper.on(Integer) " + value);
        return true;
    }
}

// Below has one @OnTrigger that prints its name and ".run"
config.addNode(new Below(new Primitive(), "belowPrimitive"), "belowPrimitive");
config.addNode(new Below(new Wrapper(), "belowWrapper"), "belowWrapper");
```

Output of `onEvent((Object) 5)` then `onEvent(6)`, in every form:

```console
-- onEvent((Object) 5)
primitive.on(int) 5
belowPrimitive.run
wrapper.on(Integer) 5
belowWrapper.run
-- onEvent(6), the int overload
primitive.on(int) 6
belowPrimitive.run
wrapper.on(Integer) 6
belowWrapper.run
```

Earlier releases called only one of the two.

## Handlers for a supertype or an interface
A handler receives every event that is an instance of its parameter type: the exact class, a superclass, an interface
the event implements, or `Object`. When an event is an instance of several handler types, every one of those handlers
receives it, once, in one event cycle, whether or not any handler takes the event's exact class. Handlers run in the
graph's order, parents before children, the same order as for an event whose exact class has a handler, and a trigger
below several of them runs once.

```java
public class SupertypeHandlers {
    public interface Trade {}
    public interface Priced {}

    public static class FxTrade implements Trade, Priced {
        @Override
        public String toString() {
            return "FxTrade";
        }
    }

    public static class Booking {
        @OnEventHandler
        public boolean onTrade(Trade trade) {
            System.out.println("booking received " + trade);
            return true;
        }
    }

    public static class Pricing {
        @OnEventHandler
        public boolean onPriced(Priced priced) {
            System.out.println("pricing received " + priced);
            return true;
        }
    }

    public static class Audit {
        @OnEventHandler
        public boolean onAny(Object event) {
            System.out.println("audit received " + event);
            return true;
        }
    }

    public static void main(String[] args) {
        DataFlowBuilder.subscribeToNode(new Booking());
        DataFlowBuilder.subscribeToNode(new Pricing());
        var processor = DataFlowBuilder
                .subscribeToNode(new Audit())
                .build();
        processor.onEvent(new FxTrade());
    }
}
```

Output
```console
audit received FxTrade
booking received FxTrade
pricing received FxTrade
```

Generated and interpreted processors dispatch the same way, including for classes the build never saw: a class loaded
later, a lambda or a proxy implementing a handled interface. Filters are decided over every type the event is an
instance of; see [Filtering](filtering.md). The build names graphs where this differs from earlier releases with [FLX-1060](../../troubleshooting/errors/FLX-1060.md).

The C++ target (`fluxtion-generator-cpp`) dispatches statically on the event types the graph names, as before: an
event of a type the graph never named reaches no handler there, and an `Object` handler runs for the graph's own event
types. It refuses application classes it cannot map, so supertype and interface handlers of application types do not
reach it.

!!! note "Earlier releases"
    Up to 1.0.92, when no handler took the event's exact class, the event went to one of the matching types only: in
    the example above an interpreted processor ran `audit` and `pricing`, a generated one ran `audit` alone. The build
    log names graphs where this changes with an INFO line, once per graph:
    `FLX-1060: an event can be accepted by handlers of more than one type, and earlier releases delivered it to one of
    them only; from this version each of them receives it: Object [audit_5] with Priced [pricing_4]; Object [audit_5]
    with Trade [booking_3]; Priced [pricing_4] with Trade [booking_3].`
    With a released version, add one node with a handler for the event's exact class that passes the event on: with a
    handler for the exact class every matching handler already receives it.

## Handling unknown event types
An unknown event handler can be registered at runtime with the event processor, to catch any event types that are not handled
by the processor. Register the unKnownEventHandler with:

`[processor].setUnKnownEventHandler(Consumer<T> consumer)`

See sample - [UnknownEventHandling.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/bindnode/subscribe/UnknownEventHandling.java)

```java
public class UnknownEventHandling {

    public static void main(String[] args) {
        var processor = DataFlowBuilder
                .subscribeToNode(new MyNode())
                .build();

        //set an unknown event handler
        processor.setUnKnownEventHandler(e -> System.out.println("Unregistered event type -> " + e.getClass().getName()));
        processor.onEvent("TEST");

        //handled by unKnownEventHandler
        processor.onEvent(Collections.emptyList());
    }

    public static class MyNode {
        @OnEventHandler
        public boolean handleStringEvent(String stringToProcess) {
            System.out.println("received:" + stringToProcess);
            return true;
        }
    }
}
```

Output
```console
received:TEST
Unregistered event type -> java.util.Collections$EmptyList
```
