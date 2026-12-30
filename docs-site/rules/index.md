# The thirteen execution rules

<div class="rules-page"></div>

<p class="lead">The contract for which methods run, what runs first, and what happens next.</p>

A **node** is a component in the graph; a **handler** receives an event; a **trigger** reacts after an eligible parent update.

The rules below explain the calls. Each links to Java and recorded output on this page. Rule numbers organise the contract; example numbers identify the existing public examples.

## R1. All matching handlers receive the event {#r1}

A handler takes subtypes too. Filters select matching inputs; every matching handler runs once. The order of one node’s matching handlers is not promised across builds.

[Java and recorded output →](#example-6)

## R2. An unknown event type does no node work {#r2}

An event no node takes runs nothing. A known type whose filters do not match is a different case: do not infer the same cleanup behaviour from an empty handler trace.

[Java and recorded output →](#example-9) · [Pending batches and window ticks](extensions.md#delivery-reference)

## R3. Each method runs at most once in its role {#r3}

Within one event cycle, each eligible handler or trigger runs at most once. A shared descendant does not run once per path. A method serving both an exported-service role and a trigger role can run once in each role.

[Java and recorded output →](#example-1)

## R4. Parents come before children {#r4}

Declared dependencies determine precedence. A dependent component follows its parents; that does not mean every parent must report a change before it can run.

[Java and recorded output →](#example-1)

## R5. Unrelated nodes have no promised order {#r5}

A build fixes one order followed by its supported forms. Another build may choose a different order for unrelated nodes. Declare a reference when your application needs precedence.

[Java and recorded output →](#example-7)

## R6. Answers control propagation {#r6}

`true` means “I changed”; `false` means “I didn’t”. A normal return without a value counts as true. A handler marked `propagate = false` or `@NoPropagateFunction` still runs, but its answer counts as neither yes nor no. See [R9](#r9): one false answer does not cancel another true answer, and a trigger can have the last word. Inverted triggers and propagation settings are extensions to this basic case.

[Java and recorded output →](#example-3)

## R7. A node’s handlers run before its trigger {#r7}

Where a node has both roles, its handler runs first, then its eligible trigger. Parent-update notifications have their own rules and are not an extra visit in the middle of another node’s work.

[Java and recorded output →](#example-5)

## R8. A triggering parent can activate a child {#r8}

For a normal trigger, a direct triggering parent’s final yes is enough. Read-only references retain precedence without causing activation through that reference.

[Java and recorded output →](#example-4)

## R9. The trigger has the final say {#r9}

When triggers run, the node answers yes if any [counted trigger](#r6) that ran answers yes; if no trigger runs, its handlers supply the answer. A handler returning true does not override a later trigger returning false.

[Java and recorded output →](#example-5)

## R10. Cleanup has its own phases {#r10}

After-trigger callbacks run according to their mode, then after-event callbacks run children first. After-event is not limited to nodes that ran. Lifecycle and batch calls also have after-event behaviour; failures follow R12.

[Java and recorded output →](#example-9)

## R11. Raised events wait for their turn {#r11}

An event raised by a node runs after the current event, as its own event. processReentrantEvent queues at the front; queueReentrantEvent queues at the back. Buffered events are a separate API: handlers run immediately and triggers wait for triggerCalculation().

[Java and recorded output →](#example-10) · [Dispatcher methods and initialisation](extensions.md#raise-follow-on-work)

## R12. A throw stops the event; it does not undo effects {#r12}

The remaining event work and after-event cleanup do not run; after-failed-event cleanup does. Pending events are dropped, but stops requested before a node failure are retained. This does not cover a host action that requests a stop and then throws; see the [host-action limit](../reference/limits.md). State and effects already performed are not rolled back. A later event can run normally. Host actions through runInEventCycle have a separately documented failure boundary.

[Java and recorded output →](#example-13)

## R13. One build agrees across its supported forms {#r13}

The published examples report the same output in every supported form for runtime 1.2.0 and compiler 1.1.0. This does not promise the same order between unrelated nodes across different builds, or establish arbitrary application correctness.

[Java and recorded output →](#example-7)

## Java and recorded outputs

These examples are reproduced from the public [How events run](https://github.com/telaminai/fluxtion/blob/3441c8aff42c706152cd8c9543d0ac0811c1cc65/docs/how-events-run.md) page, which reports checks on runtime 1.2.0 and compiler 1.1.0. Imports are omitted. Shared types, used by the examples below:

```java
public record Src(String name) {
    @OnEventHandler public boolean on(String s) {
        System.out.println(name + " got " + s);
        return !s.equals("no");
    }
}
public record Kid(String name, Object... parents) {
    @OnTrigger public boolean go() {
        System.out.println(name);
        return true;
    }
}
public static class Limit {
    public int max;
    @OnEventHandler public boolean on(Integer i) {
        max = i;
        System.out.println("limit " + i);
        return true;
    }
}
```

### Example 1. Parents before children {#example-1}

```java
Src a = new Src("a");
var flow = Fluxtion.compile(c -> c.addNode(new Kid("d", a, new Kid("c", new Kid("b", a)))));
flow.init();
flow.onEvent("x");
```

```text
a got x
b
c
d
```

Myth: `d` runs once per path.

### Example 2. Which nodes run {#example-2}

Any changed parent triggers a node.

```java
var flow = Fluxtion.compile(c -> c.addNode(new Kid("c", new Kid("b", new Src("a")))));
flow.init();
flow.onEvent("x");
flow.onEvent("no");
```

```text
a got x
b
c
a got no
```

Myth: every node runs on every event.

### Example 3. Void counts as changed {#example-3}

```java
public static class Log {
    @OnEventHandler(failBuildIfMissingBooleanReturn = false)
    public void on(String s) {
        System.out.println("log " + s);
    }
}
var flow = Fluxtion.compile(c -> c.addNode(new Kid("k", new Log())));
flow.init();
flow.onEvent("no");
```

```text
log no
k
```

Myth: `void` means no change.

### Example 4. Read-only references {#example-4}

```java
public record Check(Src orders, @NoTriggerReference Limit limit) {
    @OnTrigger public boolean go() {
        System.out.println("check, max " + limit.max);
        return true;
    }
}
var flow = Fluxtion.compile(c -> c.addNode(new Check(new Src("order"), new Limit())));
flow.init();
flow.onEvent(5);
flow.onEvent("x");
```

```text
limit 5
order got x
check, max 5
```

Myth: a reference is just a read.

### Example 5. A node with a handler and a trigger {#example-5}

The handler runs first, then the trigger, which has the final say; if no trigger runs, the handler answers.

```java
public record Both(Src src) {
    @OnEventHandler public boolean on(String s) {
        System.out.println("both got " + s);
        return true;
    }
    @OnTrigger public boolean go() {
        System.out.println("both triggered");
        return false;
    }
}
var flow = Fluxtion.compile(c -> c.addNode(new Kid("k", new Both(new Src("s")))));
flow.init();
flow.onEvent("x");
```

```text
s got x
both got x
both triggered
```

Myth: the handler's `true` always reaches the children.

### Example 6. Several handlers, supertypes and filters {#example-6}

A handler takes subtypes too; filters match `filterString()` or `filterId()`. Every matching handler runs once; the node answers yes if any did. The order of one node's handlers among themselves isn't promised; every form runs the same one.

```java
public static class Text {
    @OnEventHandler public boolean on(CharSequence s) {
        System.out.println("text " + s);
        return true;
    }
    @OnEventHandler public boolean str(String s) {
        System.out.println("string " + s);
        return true;
    }
    @OnEventHandler(filterString = "red") public boolean red(Signal<Integer> s) {
        System.out.println("red " + s.getValue());
        return true;
    }
}
var flow = Fluxtion.compile(c -> c.addNode(new Text()));
flow.init();
flow.onEvent("x");
flow.onEvent(new Signal<>("red", 1));
flow.onEvent(new Signal<>("blue", 2));
```

```text
text x
string x
red 1
```

Myth: handlers match exact classes.

### Example 7. Unreferenced nodes {#example-7}

The build fixes one order that every form follows; any build may change it. Need one? Declare a reference (`@NoTriggerReference` without a trigger).

```java
Src a = new Src("a");
var flow = Fluxtion.compile(c -> c.addNode(new Kid("second", a, new Kid("first", a))));
flow.init();
flow.onEvent("x");
```

```text
a got x
first
second
```

### Example 8. `@OnParentUpdate` {#example-8}

`fromSrc` has `guarded = false`, so it also runs when `Src` said `false`.

```java
public record Watch(Src src, Limit limit) {
    @OnParentUpdate(guarded = false) public void fromSrc(Src s) {
        System.out.println("from src");
    }
    @OnParentUpdate public void fromLimit(Limit l) {
        System.out.println("from limit");
    }
    @OnTrigger public boolean go() {
        System.out.println("watch");
        return true;
    }
}
var flow = Fluxtion.compile(c -> c.addNode(new Watch(new Src("s"), new Limit())));
flow.init();
flow.onEvent("x");
flow.onEvent(7);
flow.onEvent("no");
```

```text
s got x
from src
watch
limit 7
from limit
watch
s got no
from src
```

Myth: it runs after the trigger.

### Example 9. After-trigger and after-event {#example-9}

`@AfterTrigger` runs on a node that ran, whatever it answered (the default mode; see [callbacks](../run/lifecycle.md)). `init()` runs `@AfterEvent` too; an event no node takes runs nothing.

```java
public record Tidy(String name, Object parent, boolean answer) {
    @OnTrigger public boolean go() {
        System.out.println(name);
        return answer;
    }
    @AfterTrigger public void done() {
        System.out.println(name + " after trigger");
    }
    @AfterEvent public void end() {
        System.out.println(name + " after event");
    }
}
var flow = Fluxtion.compile(c -> c.addNode(new Tidy("t2", new Tidy("t1", new Src("s"), true), false)));
flow.init();
flow.onEvent("x");
flow.onEvent("no");
flow.onEvent(1.5);
```

```text
t2 after event
t1 after event
s got x
t1
t2
t2 after trigger
t1 after trigger
t2 after event
t1 after event
s got no
t2 after event
t1 after event
```

Myth: parents first, or `@AfterEvent` only on nodes that ran.

### Example 10. Raising events {#example-10}

`processReentrantEvent` queues at the front, `queueReentrantEvent` at the back.

```java
public static class Raise {
    @Inject public EventDispatcher dispatcher;
    @OnEventHandler public boolean on(String s) {
        dispatcher.queueReentrantEvent(1);
        dispatcher.queueReentrantEvent(2);
        dispatcher.processReentrantEvent(3);
        return true;
    }
    @AfterEvent public void end() {
        System.out.println("end");
    }
}
var flow = Fluxtion.compile(c -> {
    c.addNode(new Raise()); c.addNode(new Limit());
});
flow.init();
flow.onEvent("x");
```

```text
end
end
limit 3
end
limit 1
end
limit 2
end
```

Myth: it runs at once.

### Example 11. Exported services {#example-11}

Use nothing else: every build refuses it, interpreted included (FLX-1002).

```java
public interface Prices {
    void set(int p);
    boolean maybe(int p);
}
public static class Book implements @ExportService Prices {
    public void set(int p) {
        System.out.println("set " + p);
    }
    public boolean maybe(int p) {
        System.out.println("maybe " + p);
        return p > 0;
    }
}
static Prices own;
public static class Caller {
    @OnEventHandler public boolean on(Double d) {
        own.set(5);
        return true;
    }
}
var flow = Fluxtion.compile(c -> {
    c.addNode(new Kid("k", new Book())); c.addNode(new Caller());
});
flow.init();
Prices p = flow.getExportedService(Prices.class);
p.set(1);
p.maybe(-1);
p.maybe(2);
own = p;
try {
    flow.onEvent(1.0);
} catch (IllegalStateException e) {
    System.out.println(e.getMessage().split(";")[0]);
}
```

```text
set 1
k
maybe -1
maybe 2
k
Prices.set(int) called inside an event cycle of this processor
```

Calling your own service inside an event is refused.

Myth: exported methods must be `void`.

### Example 12. Buffered events {#example-12}

```java
var flow = Fluxtion.compile(c -> c.addNode(new Kid("k", new Src("s"))));
flow.init();
flow.bufferEvent("a");
flow.bufferEvent("no");
System.out.println("calc");
flow.triggerCalculation();
```

```text
s got a
s got no
calc
k
```

A batch answers yes if any event's handler did.

Myth: each buffered event triggers.

### Example 13. When a node throws {#example-13}

The rest of the event and `@AfterEvent` do not run; `@AfterFailedEvent` does. State is not rolled back.

```java
public static class Boom {
    @Inject public EventDispatcher dispatcher;
    @OnEventHandler public boolean on(String s) {
        dispatcher.queueReentrantEvent(9);
        if (s.equals("bad")) throw new IllegalStateException("bad");
        System.out.println("ok " + s);
        return true;
    }
    @AfterFailedEvent public void failed() {
        System.out.println("failed: tidy up");
    }
}
var flow = Fluxtion.compile(c -> {
    c.addNode(new Kid("k", new Boom())); c.addNode(new Limit());
});
flow.init();
try {
    flow.onEvent("bad");
} catch (IllegalStateException e) {
    System.out.println("caught " + e.getMessage());
}
flow.onEvent("good");
```

```text
failed: tidy up
caught bad
ok good
k
limit 9
```

The caller gets the node's own exception. A `stop()` asked for during the failed event still runs, once for each time it was asked for, and the events it raises are delivered, in the order they would be without the failure; a `start()`, `startComplete()` or `tearDown()` asked for is dropped.

Myth: one throw breaks the processor.

!!! info "Versions and evidence"
    Fluxtion is **[tested against more than 300 worked cases on version 1.2.0](../test/evidence.md#worked-case-results)**. See the [known limits](../reference/limits.md). The public examples above report the same output across supported forms for runtime 1.2.0 / compiler 1.1.0; this page reuses those recorded results. Testing these cases does not establish arbitrary application correctness.

## Apply the rules

[Mongoose and the Analyser](../understand/our-products.md) use these ideas in their own components. The [extensions page](extensions.md) explains filters, parent notifications, services, buffered delivery and initialisation boundaries. For failures, read [R12](#r12) and the [host’s responsibilities](../reference/limits.md#embedding-checklist).
