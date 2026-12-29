# How events run in Fluxtion

Checked against fluxtion-runtime 1.2.0 and fluxtion-compiler 1.1.0. Every output is real and the same in every form.

## The whole thing in ten lines

1. An event runs each `@OnEventHandler` taking its type, then the `@OnTrigger`s below them: parents first, each method at most once.
2. `true` means "I changed" and lets children run; `false` stops the change there, except for a `dirty = false` trigger, which runs on exactly that.
3. A `void` handler or trigger counts as changed.
4. A field holding a node, or a collection or array of nodes, makes them its parents, unless marked `@NoTriggerReference`.
5. `@OnParentUpdate` runs after the parent and before the node's own handlers and trigger, once per parent that changed (once per parent that ran, with `guarded = false`). A read-only parent tells it too. It is never called in the middle of another node's visit, and always before clean-up.
6. Then `@AfterTrigger` on nodes that ran, as its mode says, then `@AfterEvent` on every node, children first. `@AfterEvent` runs only after an event some handler takes, and after `init()`, the other lifecycle calls and batch calls.
7. An event a node raises runs after the current event, as its own event.
8. An exported service call from outside the processor runs like an event: `void` is a change, `boolean` decides. A node calling another node's exported method is an ordinary Java call: no triggers and no clean-up follow from it. A method that is both an exported method and a trigger runs at most once in each role.
9. Buffered events run handlers at once and triggers once, at `triggerCalculation()`.
10. A throw ends the event: `@AfterFailedEvent` runs, each failure drops the events still waiting and keeps the stops asked for, the next event runs normally.

Unrelated nodes have no promised order.

Imports omitted. Shared nodes:

```java
public record Src(String name) {
    @OnEventHandler public boolean on(String s) { System.out.println(name + " got " + s); return !s.equals("no"); }
}
public record Kid(String name, Object... parents) {
    @OnTrigger public boolean go() { System.out.println(name); return true; }
}
public static class Limit {
    public int max;
    @OnEventHandler public boolean on(Integer i) { max = i; System.out.println("limit " + i); return true; }
}
```

## 1. Parents before children

```java
Src a = new Src("a");
var flow = Fluxtion.compile(c -> c.addNode(new Kid("d", a, new Kid("c", new Kid("b", a)))));
flow.init(); flow.onEvent("x");
```

```text
a got x
b
c
d
```

Myth: `d` runs once per path.

## 2. Which nodes run

Any changed parent triggers a node.

```java
var flow = Fluxtion.compile(c -> c.addNode(new Kid("c", new Kid("b", new Src("a")))));
flow.init(); flow.onEvent("x"); flow.onEvent("no");
```

```text
a got x
b
c
a got no
```

Myth: every node runs on every event.

## 3. Void counts as changed

```java
public static class Log {
    @OnEventHandler(failBuildIfMissingBooleanReturn = false)
    public void on(String s) { System.out.println("log " + s); }
}
var flow = Fluxtion.compile(c -> c.addNode(new Kid("k", new Log())));
flow.init(); flow.onEvent("no");
```

```text
log no
k
```

Myth: `void` means no change.

## 4. Read-only references

```java
public record Check(Src orders, @NoTriggerReference Limit limit) {
    @OnTrigger public boolean go() { System.out.println("check, max " + limit.max); return true; }
}
var flow = Fluxtion.compile(c -> c.addNode(new Check(new Src("order"), new Limit())));
flow.init(); flow.onEvent(5); flow.onEvent("x");
```

```text
limit 5
order got x
check, max 5
```

Myth: a reference is just a read.

## 5. A node with a handler and a trigger

The handler runs first, then the trigger, which has the final say; if no trigger runs, the handler answers.

```java
public record Both(Src src) {
    @OnEventHandler public boolean on(String s) { System.out.println("both got " + s); return true; }
    @OnTrigger public boolean go() { System.out.println("both triggered"); return false; }
}
var flow = Fluxtion.compile(c -> c.addNode(new Kid("k", new Both(new Src("s")))));
flow.init(); flow.onEvent("x");
```

```text
s got x
both got x
both triggered
```

Myth: the handler's `true` always reaches the children.

## 6. Several handlers, supertypes and filters

A handler takes subtypes too; filters match `filterString()` or `filterId()`. Every matching handler runs once; the node answers yes if any did. The order of one node's handlers among themselves isn't promised; every form runs the same one.

```java
public static class Text {
    @OnEventHandler public boolean on(CharSequence s) { System.out.println("text " + s); return true; }
    @OnEventHandler public boolean str(String s) { System.out.println("string " + s); return true; }
    @OnEventHandler(filterString = "red") public boolean red(Signal<Integer> s) { System.out.println("red " + s.getValue()); return true; }
}
var flow = Fluxtion.compile(c -> c.addNode(new Text()));
flow.init(); flow.onEvent("x"); flow.onEvent(new Signal<>("red", 1)); flow.onEvent(new Signal<>("blue", 2));
```

```text
text x
string x
red 1
```

Myth: handlers match exact classes.

## 7. Unreferenced nodes

The build fixes one order that every form follows; any build may change it. Need one? Declare a reference (`@NoTriggerReference` without a trigger).

```java
Src a = new Src("a");
var flow = Fluxtion.compile(c -> c.addNode(new Kid("second", a, new Kid("first", a))));
flow.init(); flow.onEvent("x");
```

```text
a got x
first
second
```

## 8. `@OnParentUpdate`

`fromSrc` has `guarded = false`, so it also runs when `Src` said `false`.

```java
public record Watch(Src src, Limit limit) {
    @OnParentUpdate(guarded = false) public void fromSrc(Src s) { System.out.println("from src"); }
    @OnParentUpdate public void fromLimit(Limit l) { System.out.println("from limit"); }
    @OnTrigger public boolean go() { System.out.println("watch"); return true; }
}
var flow = Fluxtion.compile(c -> c.addNode(new Watch(new Src("s"), new Limit())));
flow.init(); flow.onEvent("x"); flow.onEvent(7); flow.onEvent("no");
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

## 9. After-trigger and after-event

`@AfterTrigger` runs on a node that ran, whatever it answered (the default mode; see [callbacks](reference/imperative/callbacks.md)). `init()` runs `@AfterEvent` too; an event no node takes runs nothing.

```java
public record Tidy(String name, Object parent, boolean answer) {
    @OnTrigger public boolean go() { System.out.println(name); return answer; }
    @AfterTrigger public void done() { System.out.println(name + " after trigger"); }
    @AfterEvent public void end() { System.out.println(name + " after event"); }
}
var flow = Fluxtion.compile(c -> c.addNode(new Tidy("t2", new Tidy("t1", new Src("s"), true), false)));
flow.init(); flow.onEvent("x"); flow.onEvent("no"); flow.onEvent(1.5);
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

## 10. Raising events

`processReentrantEvent` queues at the front, `queueReentrantEvent` at the back.

```java
public static class Raise {
    @Inject public EventDispatcher dispatcher;
    @OnEventHandler public boolean on(String s) {
        dispatcher.queueReentrantEvent(1); dispatcher.queueReentrantEvent(2); dispatcher.processReentrantEvent(3);
        return true;
    }
    @AfterEvent public void end() { System.out.println("end"); }
}
var flow = Fluxtion.compile(c -> { c.addNode(new Raise()); c.addNode(new Limit()); });
flow.init(); flow.onEvent("x");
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

## 11. Exported services

Use nothing else: every build refuses it, interpreted included (FLX-1002).

```java
public interface Prices { void set(int p); boolean maybe(int p); }
public static class Book implements @ExportService Prices {
    public void set(int p) { System.out.println("set " + p); }
    public boolean maybe(int p) { System.out.println("maybe " + p); return p > 0; }
}
static Prices own;
public static class Caller {
    @OnEventHandler public boolean on(Double d) { own.set(5); return true; }
}
var flow = Fluxtion.compile(c -> { c.addNode(new Kid("k", new Book())); c.addNode(new Caller()); });
flow.init();
Prices p = flow.getExportedService(Prices.class); p.set(1); p.maybe(-1); p.maybe(2);
own = p;
try { flow.onEvent(1.0); } catch (IllegalStateException e) { System.out.println(e.getMessage().split(";")[0]); }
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

## 12. Buffered events

```java
var flow = Fluxtion.compile(c -> c.addNode(new Kid("k", new Src("s"))));
flow.init(); flow.bufferEvent("a"); flow.bufferEvent("no");
System.out.println("calc"); flow.triggerCalculation();
```

```text
s got a
s got no
calc
k
```

A batch answers yes if any event's handler did.

Myth: each buffered event triggers.

## 13. When a node throws

The rest of the event and `@AfterEvent` do not run; `@AfterFailedEvent` does. State is not rolled back.

```java
public static class Boom {
    @Inject public EventDispatcher dispatcher;
    @OnEventHandler public boolean on(String s) {
        dispatcher.queueReentrantEvent(9);
        if (s.equals("bad")) throw new IllegalStateException("bad");
        System.out.println("ok " + s); return true;
    }
    @AfterFailedEvent public void failed() { System.out.println("failed: tidy up"); }
}
var flow = Fluxtion.compile(c -> { c.addNode(new Kid("k", new Boom())); c.addNode(new Limit()); });
flow.init();
try { flow.onEvent("bad"); } catch (IllegalStateException e) { System.out.println("caught " + e.getMessage()); }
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
