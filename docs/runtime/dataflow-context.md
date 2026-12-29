# Using DataFlowContext at runtime
---

This guide shows how to interact with a running DataFlow graph using runtime services from fluxtion‑runtime, with code
excerpts from the reference examples. The console output shown is from running each excerpt, as printed, in every
processor form (generated and interpreted).

Source for all examples [context examples]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/runtime/context)

What you can do at runtime:

- Provide and read contextual parameters for your graph
- Dispatch additional events from inside handlers
- Mark parts of the graph as dirty and drive recomputation
- Look up the name a node has in the graph

## Context parameters

Use DataFlowContext to pass configuration or dynamic values into the graph without changing the event stream.

Example: [ContextParamInput.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/runtime/context/ContextParamInput.java)

Key excerpts:

```java
public static class ContextParamReader {
    @Inject
    public DataFlowContext context;

    @Start
    public void start() {
        System.out.println("myContextParam1 -> " + context.getContextProperty("myContextParam1"));
        System.out.println("myContextParam2 -> " + context.getContextProperty("myContextParam2"));
        System.out.println("lookupInstanceName(this) -> " + context.lookupInstanceName(this));
        System.out.println();
    }
}
```

```java
public static void main(String[] args) {
    var processor = DataFlowBuilder
            .subscribeToNode(new ContextParamReader())
            .build();

    processor.addContextParameter("myContextParam1", "[param1: update 1]");
    processor.start();

    processor.addContextParameter("myContextParam1", "[param1: update 2]");
    processor.addContextParameter("myContextParam2", "[param2: update 1]");
    processor.start();
}
```

Console output when running the example:

```console
myContextParam1 -> [param1: update 1]
myContextParam2 -> null
lookupInstanceName(this) -> reader

myContextParam1 -> [param1: update 2]
myContextParam2 -> [param2: update 1]
lookupInstanceName(this) -> reader
```

(In the run the node was added with the name `reader`.)

What’s happening:

- The application adds context parameters before calling start().
- The node reads them during @Start and prints current values.
- Starting twice shows how updated context is visible on the next start.
- `lookupInstanceName(node)` returns the node's name in the graph: the name given to `addNode`, or a generated one.

### A node named `event`

A node may be given the name `event` (or `typedEvent`), although a generated processor uses that name for the event
parameter of its handler methods. The build succeeds in every form: the generated field is renamed `event_` (more `_`
are added until the name is free), and the node keeps the name `event` everywhere it is looked up or reported.

```java
public static class Handler extends EventLogNode {
    @Inject
    public DataFlowContext context;

    @OnEventHandler
    public boolean onText(String text) {
        auditLog.info("text", text);
        System.out.println("lookupInstanceName(this): " + context.lookupInstanceName(this));
        return true;
    }
}

config.addNode(new Handler(), "event");
config.addEventAudit();
// ...
processor.onEvent("hello");
processor.getNodeById("event");    // the Handler
processor.getNodeById("event_");   // throws NoSuchFieldException
```

```console
lookupInstanceName(this): event
audit entry: - event: { text: hello}
getNodeById("event"): Handler
getNodeById("event_"): NoSuchFieldException
```

Two nodes given the name `event` are refused, as any repeated node name is
([FLX-1005](../troubleshooting/errors/FLX-1005.md)):

```console
two nodes named "event": refused, DiagnosticException
  Variable name:'event' already used for another node:'Handler', cannot add node:Handler
```

## Emitting re-entrant events

Nodes can emit new events from inside handlers. Use EventDispatcher to process items as independent event cycles: an
event passed to `processAsNewEventCycle` runs after the current event has finished,
in the order it was raised, each as its own event cycle.

Example: [CallBackExample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/runtime/context/CallBackExample.java)

Key excerpts:

```java
public static class MyCallbackNode {
    @Inject
    public EventDispatcher eventDispatcher;

    @OnEventHandler
    public boolean processString(String event) {
        System.out.println("MyCallbackNode::processString - " + event);
        for (String item : event.split(",")) {
            eventDispatcher.processAsNewEventCycle(Integer.parseInt(item));
        }
        return true;
    }

    @OnEventHandler
    public boolean processInteger(Integer event) {
        System.out.println("MyCallbackNode::processInteger - " + event);
        return false;
    }
}
```

```java
public static class IntegerHandler {
    public final MyCallbackNode myCallbackNode;

    public IntegerHandler(MyCallbackNode myCallbackNode) {
        this.myCallbackNode = myCallbackNode;
    }

    @OnEventHandler
    public boolean processInteger(Integer event) {
        System.out.println("IntegerHandler::processInteger - " + event);
        return true;
    }

    @OnTrigger
    public boolean triggered() {
        System.out.println("IntegerHandler::triggered");
        return false;
    }
}
```

```java
public static void main(String[] args) {
    MyCallbackNode myCallbackNode = new MyCallbackNode();
    IntegerHandler intHandler = new IntegerHandler(myCallbackNode);

    var processor = DataFlowBuilder
            .subscribeToNode(intHandler)
            .build();

    processor.onEvent("20,45,89");
}
```

Console output when running the example:

```console
MyCallbackNode::processString - 20,45,89
IntegerHandler::triggered
MyCallbackNode::processInteger - 20
IntegerHandler::processInteger - 20
MyCallbackNode::processInteger - 45
IntegerHandler::processInteger - 45
MyCallbackNode::processInteger - 89
IntegerHandler::processInteger - 89
```

What’s happening:

- The String event is split into three integers, and each is raised as a new event cycle. None of them runs yet.
- `processString` answered `true`, so `IntegerHandler`'s `@OnTrigger` runs in the String event, before the raised
  events.
- Each integer then runs as its own event cycle: both handlers run. `MyCallbackNode::processInteger` answers `false`,
  so `IntegerHandler::triggered` does not run in the integer cycles. `IntegerHandler`'s own handler answering `true`
  does not trigger it either: a trigger runs when a parent it depends on reports a change.

## Controlling and monitoring dirty state

Explicitly mark data as dirty and trigger a compute pass so dependent nodes recompute even without new inputs.

Example: [DirtyStateMonitorExample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/runtime/context/DirtyStateMonitorExample.java)

Key excerpts:

```java
public static class TriggeredChild implements NamedNode {
    @Inject
    public DirtyStateMonitor dirtyStateMonitor;
    private final FlowSupplier<Integer> intDataFlow;

    @OnTrigger
    public boolean triggeredChild() {
        System.out.println("TriggeredChild -> " + intDataFlow.get());
        return true;
    }

    public void printDirtyStat() {
        System.out.println("intDataFlow dirtyState:" + dirtyStateMonitor.isDirty(intDataFlow));
    }

    public void markDirty() {
        dirtyStateMonitor.markDirty(intDataFlow);
        System.out.println("mark dirty intDataFlow dirtyState:" + dirtyStateMonitor.isDirty(intDataFlow));
    }

    @Override
    public String getName() {
        return "triggeredChild";
    }
}
```

```java
public static void main(String[] args) throws NoSuchFieldException {
    var intFlow = DataFlowBuilder.subscribe(Integer.class).flowSupplier();

    var processor = DataFlowBuilder
            .subscribeToNode(new TriggeredChild(intFlow))
            .build();

    TriggeredChild triggeredChild = processor.getNodeById("triggeredChild");

    processor.onEvent(2);
    processor.onEvent(4);

    System.out.println("-- triggerCalculation() with nothing changed");
    triggeredChild.printDirtyStat();
    processor.triggerCalculation();

    System.out.println("-- markDirty, then triggerCalculation()");
    triggeredChild.markDirty();
    processor.triggerCalculation();
}
```

Console output when running the example:

```console
TriggeredChild -> 2
TriggeredChild -> 4
-- triggerCalculation() with nothing changed
intDataFlow dirtyState:false
-- markDirty, then triggerCalculation()
mark dirty intDataFlow dirtyState:true
TriggeredChild -> 4
```

What’s happening:

- The child prints values on incoming integer events.
- A manual trigger with no dirty state yields no new output.
- After marking the flow dirty, triggerCalculation causes recomputation; the child runs again with the last value.
- Read `isDirty` inside an event or before `triggerCalculation`, not after it: once the calculation has run, a
  generated processor has cleared the flag and reports `false`, while an interpreted processor still reports `true`.
