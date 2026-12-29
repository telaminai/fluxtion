# Filtering
---

## Filtering events
User events can implement [Event]({{fluxtion_src_runtime}}/event/Event.java), which provides an optional filtering 
field. Event handlers can specify the filter value, so they only see events with matching filters

See sample - [StaticFiltering.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/bindnode/filtering/StaticFiltering.java)

```java
public class StaticFiltering {

    public static class MyNode {
        @OnEventHandler(filterString = "CLEAR_SIGNAL")
        public boolean allClear(Signal<String> signalToProcess) {
            System.out.println("allClear [" + signalToProcess + "]");
            return true;
        }

        @OnEventHandler(filterString = "ALERT_SIGNAL")
        public boolean alertSignal(Signal<String> signalToProcess) {
            System.out.println("alertSignal [" + signalToProcess + "]");
            return true;
        }

        @OnEventHandler()
        public boolean anySignal(Signal<String> signalToProcess) {
            System.out.println("anySignal [" + signalToProcess + "]");
            return true;
        }
    }

    public static void main(String[] args) {
        var processor = DataFlowBuilder
                .subscribeToNode(new MyNode())
                .build();

        processor.onEvent(new Signal<>("ALERT_SIGNAL", "power failure"));
        System.out.println();
        processor.onEvent(new Signal<>("CLEAR_SIGNAL", "power restored"));
        System.out.println();
        processor.onEvent(new Signal<>("HEARTBEAT_SIGNAL", "heartbeat message"));
    }
}
```

Output
```console
alertSignal [Signal: {filterString: ALERT_SIGNAL, value: power failure}]
anySignal [Signal: {filterString: ALERT_SIGNAL, value: power failure}]

allClear [Signal: {filterString: CLEAR_SIGNAL, value: power restored}]
anySignal [Signal: {filterString: CLEAR_SIGNAL, value: power restored}]

anySignal [Signal: {filterString: HEARTBEAT_SIGNAL, value: heartbeat message}]
```

### An event with both an int and a string filter
An event can return both a `filterId()` and a `filterString()`. A number match wins: text filters are only looked at
when no number matches. So if a handler is filtered on the event's id, the handlers for that id run and the string is not used; if no handler has that id, the
handlers filtered on the event's string run; if neither matches, only the unfiltered handlers run. Unfiltered handlers
for the event's type run in every case. Generated and interpreted processors dispatch the same way.

The filters are decided over every type the event is an instance of, its class, superclasses and interfaces: a handler
for a supertype filtered on the event's id receives it, and a handler marked `@OnEventHandler(FilterType.defaultCase)`
runs only when no filtered handler of any of those types matched.

```java
public record Order(int filterId, String filterString) implements Event {
    @Override
    public String toString() {
        return "Order(" + filterId + ", " + filterString + ")";
    }
}

public static class Router {
    @OnEventHandler(filterId = 1)
    public boolean byId(Order order) {
        System.out.println("byId " + order);
        return true;
    }

    @OnEventHandler(filterString = "fx")
    public boolean byString(Order order) {
        System.out.println("byString " + order);
        return true;
    }

    @OnEventHandler(FilterType.defaultCase)
    public boolean noMatch(Order order) {
        System.out.println("noMatch " + order);
        return true;
    }

    @OnEventHandler
    public boolean every(Order order) {
        System.out.println("every " + order);
        return true;
    }
}
```

Sending `Order(1, "fx")`, `Order(2, "fx")` and `Order(2, "rates")` prints, in every form:

```console
byId Order(1, fx)
every Order(1, fx)
byString Order(2, fx)
every Order(2, fx)
every Order(2, rates)
noMatch Order(2, rates)
```

Several handlers of one node for one event run in an order that isn't promised: the build fixes one order, every form
follows it, and it may change with any build.

## Filter variables
The filter value on the event handler method can be extracted from an instance field in the class. Annotate the event
handler method with an attribute that points to the filter variable `@OnEventHandler(filterVariable = "[class variable]")`

See sample - [VariableFiltering.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/bindnode/filtering/VariableFiltering.java)

```java
public class VariableFiltering {
    public static class MyNode {
        private final String name;

        public MyNode(String name) {
            this.name = name;
        }


        @OnEventHandler(filterVariable = "name")
        public boolean handleIntSignal(Signal.IntSignal intSignal) {
            System.out.printf("MyNode-%s::handleIntSignal - %s%n", name, intSignal.getValue());
            return true;
        }
    }

    public static void main(String[] args) {
        DataFlowBuilder.subscribeToNode(new MyNode("A"));
        var processor = DataFlowBuilder
                .subscribeToNode(new MyNode("B"))
                .build();

        processor.publishIntSignal("A", 22);
        processor.publishIntSignal("B", 45);
        processor.publishIntSignal("C", 100);
    }
}
```

Output
```console
MyNode-A::handleIntSignal - 22
MyNode-B::handleIntSignal - 45
```

### A `long` filter variable
An event's number filter is an `int`, so a filter variable of type `long` or `Long` must hold a value that fits an
`int`. One that does not is refused when the processor is built, generated or interpreted,
with [FLX-1063](../../troubleshooting/errors/FLX-1063.md); it is never cut down to a smaller number. A `long` that fits
filters as its `int` value, and `Integer.MAX_VALUE` still means no filter.

```java
public record Order(int account) implements Event {
    @Override
    public int filterId() {
        return account;
    }
}

public static class Account {
    public long id;

    @OnEventHandler(filterVariable = "id")
    public boolean onOrder(Order order) {
        System.out.println("account " + id + " received order for " + order.account());
        return true;
    }
}

// builds; sending Order(5) and Order(6)
config.addNode(new Account(5L), "account5");
// refused
config.addNode(new Account(4294967301L), "accountLarge");
```

```console
-- id = 5L
account 5 received order for 5
-- id = 4294967301L
refused
  FLX-1063 node 'accountLarge': the filter value 4294967301 of field 'id' does not fit an int, so no event's filter can equal it.
```
