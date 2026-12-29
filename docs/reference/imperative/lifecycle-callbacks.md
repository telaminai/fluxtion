# Lifecycle callbacks
---

The section documents the lifecycle api and its behaviour. 

Classes bound into an [EventProcessor]({{fluxtion_src_runtime}}/runtime/src/main/java/com/fluxtion/runtime/EventProcessor.java) register for lifecycle callbacks with annotations on methods. 
A [Lifecycle]({{fluxtion_src_runtime}}/lifecycle/Lifecycle.java) interface is implemented by the generated EventProcessor, lifecycle method calls are routed to 
annotated callback methods.

The source project for the examples can be found [here]({{fluxtion_example_src}}/runtime-execution/src/main/java/com/fluxtion/example/reference/lifecycle)


## Lifecycle - init
`EventProcessor#init` Calls init on any node in the graph that has registered for an init callback. The init calls
are invoked in topological order.

## Lifecycle - teardown
`EventProcessor#tearDown` Calls tearDown on any node in the graph that has registered for an tearDown callback.
The tearDown calls are invoked reverse topological order.

## Lifecycle - start
`EventProcessor#start` Calls start on any node in the graph that has registered for an onStart callback. The start calls
are invoked in topological order. Start must be called after init

## Lifecycle - stop
`EventProcessor#stop` Calls stop on any node in the graph that has registered for an onStop callback.
The stop calls are invoked reverse topological order.

## Attaching a user node to lifecycle callback
User nodes that are added to the processing graph can attach to the lifecycle callbacks by annotating methods with 
the relevant annotations.

See sample - [LifecycleCallback.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/bindnode/callback/LifecycleCallback.java)

```java
public class LifecycleCallback {
    public static class MyNode {

        @Initialise
        public void myInitMethod() {
            System.out.println("Initialise");
        }

        @Start
        public void myStartMethod() {
            System.out.println("Start");
        }

        @Stop
        public void myStopMethod() {
            System.out.println("Stop");
        }

        @TearDown
        public void myTearDownMethod() {
            System.out.println("TearDown");
        }
    }

    public static void main(String[] args) {
        var processor = DataFlowBuilder
                .subscribeToNode(new MyNode())
                .build();

        //init is implicitly called
        processor.start();
        processor.stop();
        processor.tearDown();
    }
}
```

Output
```console
Initialise
Start
Stop
TearDown
```

## Order of lifecycle calls, and the after-event phase
`init` and `start` call parents before children; `stop` and `tearDown` call children before parents. Each lifecycle
call, `startComplete`, `batchPause` and `batchEnd` included, then runs the `@AfterEvent` methods of the graph, as an
event does. An event no node handles runs nothing.

```java
public static class Parent {
    @Initialise public void init() { System.out.println("parent init"); }
    @Start public void start() { System.out.println("parent start"); }
    @Stop public void stop() { System.out.println("parent stop"); }
    @TearDown public void tearDown() { System.out.println("parent tearDown"); }
    @OnEventHandler public boolean on(String s) { return true; }
}

public static class Child {
    public Parent parent;

    @Initialise public void init() { System.out.println("child init"); }
    @Start public void start() { System.out.println("child start"); }
    @Stop public void stop() { System.out.println("child stop"); }
    @TearDown public void tearDown() { System.out.println("child tearDown"); }
    @OnTrigger public boolean run() { return true; }
    @AfterEvent public void afterEvent() { System.out.println("child afterEvent"); }
    @OnBatchPause public void batchPause() { System.out.println("child batchPause"); }
    @OnBatchEnd public void batchEnd() { System.out.println("child batchEnd"); }
}

config.addNode(new Child(new Parent()), "child");
```

Calling `init`, `start`, `startComplete`, `batchPause`, `batchEnd`, `onEvent(1.5)`, `stop` and `tearDown` prints, in
every form:

```console
-- init
parent init
child init
child afterEvent
-- start
parent start
child start
child afterEvent
-- startComplete
child afterEvent
-- batchPause
child batchPause
child afterEvent
-- batchEnd
child batchEnd
child afterEvent
-- onEvent(1.5), no node takes a Double
-- stop
child stop
parent stop
child afterEvent
-- tearDown
child tearDown
parent tearDown
child afterEvent
```

## Lifecycle calls from a node during an event
A node can call `stop()`, `start()`, `startComplete()` or `tearDown()` of its own processor while it handles an event.
The call returns at once and runs when the event is complete, its clean-up included, in turn with the events raised
during the event. A `stop()` asked for in an event that then fails still runs, as it would without the failure (once
per request, and the events it raises are delivered, in the same order), after the failed event is closed and before the caller gets the
error; the other calls are dropped with the failed event. See
[Events raised during an event](triggering.md#events-raised-during-an-event) for an example and its output.

`start`, `startComplete`, `stop`, `batchPause` and `batchEnd` called while buffered events wait first calculate the
batch; see [Buffering events](../../runtime/buffer-and-trigger.md).
