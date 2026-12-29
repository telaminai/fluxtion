#  DataFlow
---

A DataFlow is a live structure where new events trigger a set of dispatch operations. We create a DataFlow with:

```java
DataFlowBuilder.[subscribe operation].build()
```


### Subscribe to event

To create a flow for String events, call  `DataFlowBuilder.subscribe(String.class)`, any call to processor.onEvent("myString") will be 
routed to this flow.

See sample - [SubscribeToEventSample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/functional/SubscribeToEventSample.java)

```java
DataFlow.subscribe(String.class);
```

Once a flow has been created map, filter, groupBy, etc. functions can be applied as chained calls.

```java
public static void main(String[] args) {
    DataFlow processor = DataFlowBuilder
            .subscribe(String.class)
            .console("string in {}")
            .build();

    processor.onEvent("AAA");
    processor.onEvent("BBB");
}
```

Running the example code above logs to console

```console
string in AAA
string in BBB
```

###Map
A map operation takes the output from a parent node and then applies a function to it. If the return of the
function is null then the event notification no longer propagates down that path.

See sample - [MapSample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/functional/MapSample.java)

```java
DataFlow.subscribe(String.class)
        .map(String::toLowerCase);
```

**Map supports**

- Stateless functions
- Stateful functions
- Primitive specialisation
- Method references

The object a method reference is bound to, such as `counter` in `map(counter::inc)` or `list` in `push(list::add)`,
becomes a node of the graph. The graph keeps one node per value that is `equals`. Two flows bound to different
objects that are equal to each other share one node: every call goes to the graph's node, in every form, and when
one of the equal objects is a node you added, as `counter` below, it is that node. Collections compare by content:
two empty lists used as receivers are equal, so they are one node. To keep two receivers apart, make them unequal.
A capturing lambda, such as `push(x -> list.add(x))`, has no receiver and makes no node.

```java
import com.telamin.fluxtion.FluxtionInterpreter;
import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
import com.telamin.fluxtion.runtime.DataFlow;

import java.util.Objects;

/** Two flows bound to equal receivers, and a node equal to them: every call goes to the graph's one node. */
public class EqualReceivers {

    /** Two counters with the same name are equal. */
    public static class Counter {
        public final String name;
        public int count;

        public Counter(String name) {
            this.name = name;
        }

        public int inc(Integer value) {
            return ++count;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Counter other && other.name.equals(name);
        }

        @Override
        public int hashCode() {
            return Objects.hash(name);
        }
    }

    public static void graph(EventProcessorConfig config) {
        config.addNode(new Counter("c"), "counter");
        DataFlowBuilder.subscribe(Integer.class).map(new Counter("c")::inc).sink("first");
        DataFlowBuilder.subscribe(Integer.class).map(new Counter("c")::inc).sink("second");
    }

    public static void run(DataFlow processor) throws Exception {
        processor.init();
        processor.addSink("first", v -> System.out.println("  first " + v));
        processor.addSink("second", v -> System.out.println("  second " + v));
        System.out.println("-- 1");
        processor.onEvent(1);
        System.out.println("-- 2");
        processor.onEvent(2);
        Counter counter = processor.getNodeById("counter");
        System.out.println("counter.count = " + counter.count);
    }

    public static void main(String[] args) throws Exception {
        run(FluxtionInterpreter.interpret(EqualReceivers::graph));
    }
}
```

```console
-- 1
  first 1
  second 2
-- 2
  first 3
  second 4
counter.count = 4
```

The two flows count on one counter, the node named `counter`: four calls in all.

```java
public static void main(String[] args) {
    DataFlow processor = DataFlowBuilder
            .subscribe(String.class)
            .map(String::toLowerCase)
            .console("string mapped {}")
            .build();

    processor.onEvent("AAA");
    processor.onEvent("BBB");
}
```

Running the example code above logs to console

```console
string mapped aaa
string mapped bbb
```

### BiMap
Two data flows can be mapped with a bi map function. Both flows must have triggered at least once for the bimap function
to be invoked

See sample - [BiMapSample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/functional/BiMapSample.java)

```java
public static void main(String[] args) {
    var strings = DataFlowBuilder.subscribe(String.class);
    
    var ints = DataFlowBuilder.subscribe(Integer.class);
    
    DataFlow processor = DataFlowBuilder
            .mapBiFunction((a, b) -> Integer.parseInt(a) + b, strings, ints)
            .console("biMap ans: {}")
            .build();

    processor.onEvent("500");
    processor.onEvent(55);
}
```

Running the example code above logs to console

```console
biMap ans: 555
```

### Default value
A default value can be assigned to any flow. This can be useful when calculating a bi map function and one data flow
argument is optional

See sample - [DefaultValueSample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/functional/DefaultValueSample.java)

```java
public static void main(String[] args) {
    var strings = DataFlowBuilder
            .subscribe(String.class)
            .defaultValue("200");
    
    var ints = DataFlowBuilder.subscribe(Integer.class);
    
    DataFlow processor = DataFlowBuilder
            .mapBiFunction((a, b) -> Integer.parseInt(a) + b, strings, ints)
            .console("biMap with default value ans: {}")
            .build();
    processor.onEvent(55);
}
```

Running the example code above logs to console

```console
biMap with default value ans: 255
```

### Filter
A filter predicate can be applied to a node to control event propagation, true continues the propagation and false swallows
the notification. If the predicate returns true then the input to the predicate is passed to the next operation in the
event processor.

See sample - [FilterSample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/functional/FilterSample.java)

```java
DataFlow
    .subscribe(Integer.class)
    .filter(i -> i > 10);
```

**Filter supports**

- Stateless functions
- Stateful functions
- Primitive specialisation
- Method references
- Inline lambdas - **interpreted mode only support, AOT mode will not serialise the inline lambda**

```java
public static void main(String[] args) {
    DataFlow processor = DataFlowBuilder
            .subscribe(Integer.class)
            .filter(i -> i > 10)
            .console("int {} > 10 ")
            .build();

    processor.onEvent(1);
    processor.onEvent(17);
    processor.onEvent(4);
}
```

Running the example code above logs to console

```console
int 17 > 10
```

#### Passing only changes

`Predicates.hasChangedFilter()` passes a value that is not `equals` to the last value it passed or blocked; the first
value passes. `Predicates.hasMapChanged()` does the same for a map. Both keep the last value to compare with:

- A `List`, `Set` or `Map` of a JDK kind whose copy has the same equality is kept as a copy, with copies of such
  Lists, Sets and Maps a map holds as values (as `groupByToList` makes). So a collection the step before changed in
  place is seen as changed, and one left as it was is no change. That is a `List` of `java.util` or
  `java.util.concurrent`; the hash, linked, enum, concurrent and immutable sets and maps of the JDK, and the empty and
  single-element ones of `Collections`; and a `TreeMap`, `TreeSet` or concurrent skip-list map or set, which is copied
  with the same comparator, with or without one of its own. A sorted copy compares keys as the value does: a `TreeMap`
  keyed by `new BigDecimal("1.00")` is equal to one keyed by `new BigDecimal("1.0")`, so it is no change.
- Any other `List`, `Set` or `Map` is kept as before, with no copy: an `IdentityHashMap`, a set backed by a map, a
  `WeakHashMap`, a view of another collection (a key set, a sub-map), a wrapper such as `Collections.unmodifiableMap`
  or `Collections.synchronizedList` whose backing collection cannot be seen, and a collection class of your own,
  including a subclass of a JDK one. Its own equality decides, so a change made to it in place is not seen.
  `hasMapChanged()` given such a map keeps a plain copy of it with its values as they are, as before.
- A `GroupBy` is compared by its map, kept the same way; a joined tuple holding a collection is copied too.
- Any other value is kept as it is, with no copy. An object of your own that is changed in place is equal to itself,
  so its change is not seen: give the filter a new object, or a value that `equals` can tell apart.
- Nothing deeper is copied: a list inside a list, or inside a map that is itself a value of a map, is not.

The copy costs one pass over the collection for each value the filter sees. What is reused: the list, set or map of
the last copy when the next value is of the same kind (a sorted one with the same comparator); a list's copy is
refilled in place: an `ArrayList`, `Vector`, `Stack`, `Arrays.asList` or `List.of` list in one bulk copy, with its
`toArray`, into an array the copy keeps and grows, the slots past the list's length cleared; any other list element by
element, the slots left over removed; in a hash map's copy the entries of the
non-null keys it already holds, with the copies of their values; a null key and the copy of its value are made again
each time. A list that gives fast access by index (`ArrayList`, `Vector`, `List.of`, `Arrays.asList`) is therefore
copied without allocating once the copy has grown to its size; a `LinkedList`, or a list of `java.util.concurrent`
such as `CopyOnWriteArrayList`, is walked with its iterator, one small object per copy unless the JIT removes it. What
may allocate: a set copy, sorted or not, is cleared and refilled, a new entry per element each time; a sorted map's
copy is cleared and refilled, a new entry per key and new copies of its values each time; a hash map's copy takes a new
entry and a new value copy for a new key and for a null key; storage grows with the value; walking a set or map may
take an iterator; and a value of another kind gets a new copy. Sets and maps through these filters are not free of
allocation; a value that is not copied costs nothing extra.
`hasIntChanged()`, `hasLongChanged()` and `hasDoubleChanged()` compare primitives and keep no copy.

### Reduce
There is no reduce function required in Fluxtion, stateful map functions perform the role of reduce. In a classic batch
environment the reduce operation combines a collection of items into a single value. In a streaming environment
the set of values is never complete, we can view the current value of a stateful map operation which is equivalent to the
reduce operation. The question is rather, when is the value of the stateful map published and reset.

### FlatMap

A Flatmap operation flattens a collection in a data flow. Any operations applied after the flatmap operation are 
performed on each element in the collection. 

See sample - [FlatMapSample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/functional/FlatMapSample.java)

```java
public static void main(String[] args) {
    DataFlow processor = DataFlowBuilder
            .subscribe(String.class)
            .console("\ncsv in [{}]")
            .flatMap(s -> Arrays.asList(s.split(",")))
            .console("flattened item [{}]")
            .build();

    processor.onEvent("A,B,C");
    processor.onEvent("2,3,5,7,11");
}
```

A flat map can publish an end-of-batch marker after the last item of each input:
`[data flow].flatMap(Function<T, Iterable<R>> iterableFunction, String markerName)`. The marker is an ordinary
`Signal` with that name, so `subscribeToSignal(markerName)` can trigger a downstream step, for example
`publishTriggerOverride`, once per input. Any `Signal` with the same name has the same effect, whether another flat
map or your own code publishes it. Use a unique marker name per flat map; building a graph where two flat maps share
a name logs a warning.

**Order of items and markers.** A flat map takes all the items of an input when it runs, then delivers them one
cycle each, and its marker straight after the last of them, at every sink. When flat maps are nested, each inner
batch's marker follows that batch's items, and the outer marker comes after all of them: `[[1,2],[3]]` gives
`1 2 inner 3 inner outer`, and `[[1],[],[2]]` gives `1 inner inner 2 inner outer`. Two flat maps fed by the same
event deliver in the order they are declared, however many nodes are between the event and each flat map, each
followed by its own marker. Because the items are taken when the
flat map runs, a re-entrant event that refills the same list does not change the batch already taken; an iterator
that throws fails the event before any of its items is published.

Arrays can be flattened with:


`[data flow].flatMapFromArray(Function<T, R[]> iterableFunction)`


Running the example code above logs to console

```console
csv in [A,B,C]
flattened item [A]
flattened item [B]
flattened item [C]

csv in [2,3,5,7,11]
flattened item [2]
flattened item [3]
flattened item [5]
flattened item [7]
flattened item [11]
```

### Merge flows
Flows can be merged to output a single flow that can be operated on

See sample - [MergeSample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/functional/MergeSample.java)

```java
public static void main(String[] args) {
    DataFlow processor = DataFlowBuilder.merge(
                    DataFlowBuilder.subscribe(Long.class).console("long : {}"),
                    DataFlowBuilder.subscribe(String.class).console("string : {}").map(Mappers::parseLong),
                    DataFlowBuilder.subscribe(Integer.class).console("int : {}").map(Integer::longValue))
            .console("MERGED FLOW -> {}")
            .build();

    processor.onEvent(1234567890835L);
    processor.onEvent("9994567890835");
    processor.onEvent(123);
}
```

Running the example code above logs to console

```console
long : 1234567890835
MERGED FLOW -> 1234567890835
string : 9994567890835
MERGED FLOW -> 9994567890835
int : 123
MERGED FLOW -> 123
```

**Every value is published.** When several merged inputs update from the same event, the merge publishes each of
their values, in the order the inputs were given to `merge`, one per cycle, for any nesting of merges, except where a
merge receives the items of a flat map that follows a merge (see the known limit below): with inputs `a`, `b` and `c`
updating together, `a.merge(b).merge(c)` and `a.merge(b.merge(c))` both publish `a`, then `b`, then `c`. The first
value is published in the event's own cycle; the others in the cycles that follow, after the flat-map items earlier
values caused and before work queued earlier. An input given twice publishes once per update, and an input reached
through two paths (a diamond) publishes once per path, in declared order. So does a merged flow used by more than one
merge: with `x = a.merge(b)`, `x.merge(c).merge(d.merge(x))` publishes `a b c d a b`.

- A trigger fired by the originating event itself, for example an end-of-batch publish and reset, sees only the first
  value.
- A `mapBi` whose other input comes from another branch of the same event pairs that input with each merged value.
- When an input updates twice in one calculation (buffered events), its latest value is kept. An input whose value is
  `null` adds nothing.
- An event a node sends to the front of the queue with `processReentrantEvent` or `processReentrantEvents` runs
  after the merged values raised in the same cycle; an event queued with `queueReentrantEvent` runs after all the work
  of the event that queued it. Sent from a merge's waiting value, or from an item or the marker of a flat map after a
  merge, a front event runs once all the merge work its event started is finished: the merge's waiting values and the
  items and markers they feed. It still runs before anything queued with `queueReentrantEvent`. In
  `a.merge(b).flatMap(...)`, an event sent from `a`'s first item runs after `a`'s and `b`'s items and markers.
- The items of a flat map the event started that no merge feeds are not merge work. A front event sent from the first
  merged value runs after them; sent from a later merged value, before them. With `a.merge(b)` beside
  `s.map(f).flatMap(...)`, an event sent from `a1` gives `a1 b1 f1.1 f1.2` and then the sent event's values, while
  one sent from `b1` gives `a1 b1`, the sent event's values, then `f1.1 f1.2`.
- If an event fails, the merge's waiting values go with it; the next event starts clean.
- A processor generated before this behaviour keeps its earlier behaviour: the last input updated is published, once.

The example merges three inputs that update from one `Integer` event, once flat and once nested, and uses a merged
flow `x` in two merges for `String` events. It then buffers two events and triggers one calculation.

```java
import com.telamin.fluxtion.FluxtionInterpreter;
import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.flowfunction.FlowBuilder;
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
import com.telamin.fluxtion.runtime.DataFlow;

/** Three inputs that update from one event: the merge publishes each value, in the order the inputs were given. */
public class MergeOrder {

    public static String a(Integer v) { return "a" + v; }
    public static String b(Integer v) { return "b" + v; }
    public static String c(Integer v) { return "c" + v; }

    public static String a(String v) { return "a" + v; }
    public static String b(String v) { return "b" + v; }
    public static String c(String v) { return "c" + v; }
    public static String d(String v) { return "d" + v; }

    public static void graph(EventProcessorConfig config) {
        // Integer events: one merge of three inputs, and the same three nested the other way
        FlowBuilder<Integer> ints = DataFlowBuilder.subscribe(Integer.class);
        FlowBuilder<String> a = ints.map(MergeOrder::a);
        FlowBuilder<String> b = ints.map(MergeOrder::b);
        FlowBuilder<String> c = ints.map(MergeOrder::c);
        a.merge(b, c).sink("merged");
        a.merge(b.merge(c)).sink("nested");

        // String events: a merged flow used by two merges
        FlowBuilder<String> strings = DataFlowBuilder.subscribe(String.class);
        FlowBuilder<String> x = strings.map(MergeOrder::a).merge(strings.map(MergeOrder::b));
        x.merge(strings.map(MergeOrder::c)).merge(strings.map(MergeOrder::d).merge(x)).sink("shared");
    }

    public static void run(DataFlow processor) {
        processor.init();
        processor.addSink("merged", v -> System.out.println("  merged " + v));
        processor.addSink("nested", v -> System.out.println("  nested " + v));
        processor.addSink("shared", v -> System.out.println("  shared " + v));
        System.out.println("-- onEvent(1)");
        processor.onEvent(1);
        System.out.println("-- onEvent(\"1\")");
        processor.onEvent("1");
        System.out.println("-- bufferEvent(2), bufferEvent(3)");
        processor.bufferEvent(2);
        processor.bufferEvent(3);
        System.out.println("-- triggerCalculation()");
        processor.triggerCalculation();
        System.out.println("-- onEvent(4)");
        processor.onEvent(4);
    }

    public static void main(String[] args) {
        run(FluxtionInterpreter.interpret(MergeOrder::graph));
    }
}
```

```console
-- onEvent(1)
  merged a1
  nested a1
  merged b1
  merged c1
  nested b1
  nested c1
-- onEvent("1")
  shared a1
  shared b1
  shared c1
  shared d1
  shared a1
  shared b1
-- bufferEvent(2), bufferEvent(3)
-- triggerCalculation()
  merged a3
  nested a3
  merged b3
  merged c3
  nested b3
  nested c3
-- onEvent(4)
  merged a4
  nested a4
  merged b4
  merged c4
  nested b4
  nested c4
```

- Each merge publishes `a`, `b`, `c` in declared order, flat or nested. The two merges interleave: each publishes
  its first value in the event's own cycle.
- `x` reaches the last merge through two paths: `a b c d a b`.
- The buffered `2` and `3` update each input twice in one calculation: the merges keep the latest value, `3`, and
  publish all three before `triggerCalculation()` returns.

**A merge and a flat map on the same event.** The event's merged values come first, in declared order, then the items
and markers of the flat maps the event started, however the merges are nested, except as in the known limit below:
with `F` a flat map of the event,
`a.merge(b, F)` publishes `a1 b1 F11 F12` and then `F`'s marker. A flat map after a merge delivers each merged value's
items, and its marker, before the next merged value: `a.merge(b).flatMap(...)` gives `a`'s items, the marker, then
`b`'s items and the marker. A flat map counts as after a merge when a merge is anywhere upstream of it, even when the
value it receives in a cycle came through another path, for example the other input of a `mapBi`.

```java
import com.telamin.fluxtion.FluxtionInterpreter;
import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.flowfunction.FlowBuilder;
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
import com.telamin.fluxtion.runtime.DataFlow;

import java.util.List;

/** A flat map after a merge, and a merge with a flat map of the same event. */
public class MergeFlatMap {

    public static String a(Integer v) { return "a" + v; }
    public static String b(Integer v) { return "b" + v; }
    public static String a(String v) { return "a" + v; }
    public static String b(String v) { return "b" + v; }

    public static List<String> two(String v) { return List.of(v + ".1", v + ".2"); }

    public static List<String> fItems(String v) { return List.of("F" + v + "1", "F" + v + "2"); }

    public static String marker(Object signal) { return "end"; }

    public static String fMarker(Object signal) { return "F-end"; }

    public static void graph(EventProcessorConfig config) {
        // Integer events: a flat map after a merge, with an end-of-batch marker
        FlowBuilder<Integer> ints = DataFlowBuilder.subscribe(Integer.class);
        ints.map(MergeFlatMap::a).merge(ints.map(MergeFlatMap::b))
                .flatMap(MergeFlatMap::two, "end")
                .sink("out");
        DataFlowBuilder.subscribeToSignal("end").map(MergeFlatMap::marker).sink("out");

        // String events: a merge whose third input is a flat map of the same event
        FlowBuilder<String> strings = DataFlowBuilder.subscribe(String.class);
        FlowBuilder<String> f = strings.flatMap(MergeFlatMap::fItems, "F-end");
        strings.map(MergeFlatMap::a).merge(strings.map(MergeFlatMap::b), f).sink("out");
        DataFlowBuilder.subscribeToSignal("F-end").map(MergeFlatMap::fMarker).sink("out");
    }

    public static void run(DataFlow processor) {
        processor.init();
        processor.addSink("out", v -> System.out.println("  " + v));
        System.out.println("-- onEvent(1)");
        processor.onEvent(1);
        System.out.println("-- onEvent(\"1\")");
        processor.onEvent("1");
    }

    public static void main(String[] args) {
        run(FluxtionInterpreter.interpret(MergeFlatMap::graph));
    }
}
```

```console
-- onEvent(1)
  a1.1
  a1.2
  end
  b1.1
  b1.2
  end
-- onEvent("1")
  a1
  b1
  F11
  F12
  F-end
```

**Buffered calculation.** `triggerCalculation()` publishes every value the merge holds, in input order, before it
returns, and runs the work they start, such as the items of a flat map, with them: with `a.merge(b, c)`, buffering 1,
triggering, then sending 2 gives `a1 b1 c1`, then `a2 b2 c2`. A processor driven only by `bufferEvent` and
`triggerCalculation()` keeps nothing back between calculations.

**Known limit.** A merge that receives the items of a flat map that follows a merge keeps arrival order: values can
leave it out of declared order, and a flat map's end signal can reach a sink before that flat map's items still
waiting in this merge. No value is lost or repeated. For example, with `x = a.merge(b).flatMap(two, "i")`, where `two`
turns `v` into `v.1 v.2`, `x.merge(c, x.merge(d))` gives `c a.1 d a.2 a.1 i b.1 a.2 b.2 b.1 i b.2`: the first marker
`i` arrives before the second copy of `a.2`. Building such a graph logs, for each merge of this kind, the input the
items reach and the merge's number of inputs, in an info-level log message. Most graphs of this shape still give
declared order; a merge whose inputs no such items reach is not affected.

### Merge and map flows

See sample - [MergeAndMapSample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/functional/MergeAndMapSample.java)

Merge multiple streams of different types into a single output, applying a mapping operation to combine the different types.
Only when at least one element from each required flow is received will the data flow publish. The upstream flows are
merged into a user class that is published as the output of the merge flow. The target class is specified with:

`MergeAndMapFlowBuilder.of(Supplier<T> mergeTargetSupplier)`

Upstream flows are set on the merge target class with a Consumer operation on the target class, T:

`[merge and map builder]<T>.required(DataFlow<F> updstreamFlow, BiConsumer<T, F>)`

Merge inputs are supported that do not have to trigger to publish the flow downstream. The value in the merge target 
could be null if the upstream has not triggered and all the required flows have.

`[merge and map builder]<T>.requiredNoTrigger(DataFlow<F> updstreamFlow, BiConsumer<T, F>)`


```java
public static void main(String[] args) {
    DataFlow processor = MergeAndMapFlowBuilder.of(MyData::new)
            .required(DataFlowBuilder.subscribe(String.class), MyData::setCustomer)
            .required(DataFlowBuilder.subscribe(Date.class), MyData::setDate)
            .required(DataFlowBuilder.subscribe(Integer.class), MyData::setId)
            .dataFlow()
            .console("new customer : {}")
            .build();

    processor.onEvent(new Date());
    processor.onEvent("John Doe");
    //only publishes when the last required flow is received
    processor.onEvent(123);
}

@Data
public static class MyData {
    private String customer;
    private Date date;
    private int id;
}
```

Running the example code above logs to console

```console
new customer : MergeAndMapSample.MyData(customer=John Doe, date=Sat May 11 19:17:11 BST 2024, id=123)
```


### Re-entrant events

See sample - [ReEntrantEventSample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/functional/ReEntrantEventSample.java)

Events can be added for processing from inside the graph for processing in the next available cycle. Internal events
are added to LIFO queue for processing in the correct order. The EventProcessor instance maintains the LIFO queue, any
new input events are queued if there is processing currently acting. Support for internal event publishing is built
into the streaming api.

Maps an int signal to a String and republishes to the graph
```java
public static void main(String[] args) {
    DataFlowBuilder
            .subscribeToIntSignal("myIntSignal")
            .mapToObj(d -> "intValue:" + d)
            .console("republish re-entrant [{}]")
            .processAsNewGraphEvent();

    var processor = DataFlowBuilder
            .subscribe(String.class)
            .console("received [{}]")
            .build();

    processor.publishSignal("myIntSignal", 256);
}
```

Output
```console
republish re-entrant [intValue:256]
received [intValue:256]
```

### Sink

See sample - [SinkExample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/functional/SinkExample.java)

An application can register for output from the EventProcessor by supplying a consumer to addSink and removed with a 
call to removeSink. Bound classes can publish to sinks during an event process cycle, any registered sinks will see 
the update as soon as the data is published, not at the end of the cycle. 

* Adding sink - `processor.addSink("mySink", (Consumer<T> t) ->{})`
* Removing sink - `processor.removeSink("mySink")`

Several flows can sink to the same id: they share one sink, and the consumer registered for that id receives what each
flow publishes, when it publishes. A sink id need not be a Java identifier (`"pub.x"` works): the consumer is
registered with the id as given, and the sink node is named after it with every character that cannot appear in a
Java identifier replaced by `_` (a leading `_` is added before a digit, a trailing `_` after a keyword or after
`event` and `typedEvent`, which the generated processor uses as parameter names), so `getNodeById("pub_x")` finds it.
Two different ids that give the same node name, such as `"pub.x"` and `"pub_x"`, are refused when the processor is
built. A name given to a node explicitly, with `id(name)`, `addNode(node, name)` or `addAuditor(auditor, name)`, must
be a Java identifier. `event` and `typedEvent` are accepted: the node keeps its name, and only its field in a
generated processor becomes `event_` (or `typedEvent_`). See [Name your steps](#name-your-steps).


```java
public static void main(String[] args) {
    DataFlow processor = DataFlowBuilder
            .subscribeToIntSignal("myIntSignal")
            .mapToObj(d -> "intValue:" + d)
            .sink("mySink")//CREATE A SINK IN THE PROCESSOR
            .build();

    //ADDING SINK CONSUMER
    processor.addSink("mySink", (Consumer<String>) System.out::println);

    processor.publishSignal("myIntSignal", 10);
    processor.publishSignal("myIntSignal", 256);

    //REMOVING SINK CONSUMER
    processor.removeSink("mySink");
    processor.publishSignal("myIntSignal", 512);
}
```

Running the example code above logs to console

```console
intValue:10
intValue:256
```

### DataFlow node lookup by id

See sample - [GetFlowNodeByIdExample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/functional/GetFlowNodeByIdExample.java)

DataFlow nodes are available for lookup from an event processor instance using their name. In this case the lookup 
returns a reference to the wrapped value and not the wrapping node. The application can then use the reference to 
pull data from the node without requiring an event process cycle to push data to an output.

When building the graph with DSL a call to `id` makes that element addressable for lookup.

```java

public static void main(String[] args) throws NoSuchFieldException {
    DataFlow processor = DataFlowBuilder
            .subscribe(String.class)
            .filter(s -> s.equalsIgnoreCase("monday"))
            //ID START - this makes the wrapped value accessible via the id
            .mapToInt(Mappers.count()).id("MondayChecker")
            //ID END
            .console("Monday is triggered")
            .build();

    processor.onEvent("Monday");
    processor.onEvent("Tuesday");
    processor.onEvent("Wednesday");

    //ACCESS THE WRAPPED VALUE BY ITS ID
    Integer mondayCheckerCount = processor.getStreamed("MondayChecker");
    System.out.println("Monday count:" + mondayCheckerCount + "\n");

    //ACCESS THE WRAPPED VALUE BY ITS ID
    processor.onEvent("Monday");
    mondayCheckerCount = processor.getStreamed("MondayChecker");
    System.out.println("Monday count:" + mondayCheckerCount);
}

```

Running the example code above logs to console

```console
Monday is triggered
Monday count:1

Monday is triggered
Monday count:2
```

### Name your steps

Each DSL step is a node, and `.id("name")` names it. The name is the node's field in a generated processor, the key
for `getNodeById("name")`, the node's name in the audit log and its vertex in the GraphML. Every step takes an id:
subscriptions, maps (to and from each primitive), filters, merges, flat maps, aggregates and windows, group-by and
joins, peek, push, sink, notify, lookup and the trigger methods, on every flow builder. A step without an id gets a
generated name such as `mapRef2RefFlowFunction_1`. Naming a step changes no output. Between independent steps the
build fixes one order that every form follows; it is not promised and may change with any build: declare a reference
if you need one. Naming a step changes no other node's name, except that a step whose generated name is
taken by an id is given the next free one.

```java
DataFlowBuilder.subscribe(Integer.class).id("price")
        .filter(Prices::positive).id("positivePrice")
        .map(Prices::doubled).id("doubledPrice")
        .sink("out").id("publishPrice");
```

The audit record for one event, without the ids:

```console
    nodeLogs: 
        - handlerInteger: { thread: main, method: onEvent, inputEvent: Integer}
        - filterFlowFunction_0: { thread: main, method: inputUpdated, annotation: OnParentUpdate}
        - filterFlowFunction_0: { thread: main, method: filter, annotation: OnTrigger, fireNotification: true, filterFunction: Prices->positive, filterPass: true, publishToChild: true}
        - mapRef2RefFlowFunction_1: { thread: main, method: inputUpdated, annotation: OnParentUpdate}
        - mapRef2RefFlowFunction_1: { thread: main, method: map, annotation: OnTrigger, mapFunction: Prices->doubled, invokeMapFunction: true, fireNotification: true}
        - pushFlowFunction_2: { thread: main, method: inputUpdated, annotation: OnParentUpdate}
        - pushFlowFunction_2: { thread: main, method: push, annotation: OnTrigger, pushTarget: SinkPublisher->publish, fireNotification: true}
```

and with them:

```console
    nodeLogs: 
        - price: { thread: main, method: onEvent, inputEvent: Integer}
        - positivePrice: { thread: main, method: inputUpdated, annotation: OnParentUpdate}
        - positivePrice: { thread: main, method: filter, annotation: OnTrigger, fireNotification: true, filterFunction: Prices->positive, filterPass: true, publishToChild: true}
        - doubledPrice: { thread: main, method: inputUpdated, annotation: OnParentUpdate}
        - doubledPrice: { thread: main, method: map, annotation: OnTrigger, mapFunction: Prices->doubled, invokeMapFunction: true, fireNotification: true}
        - publishPrice: { thread: main, method: inputUpdated, annotation: OnParentUpdate}
        - publishPrice: { thread: main, method: push, annotation: OnTrigger, pushTarget: SinkPublisher->publish, fireNotification: true}
```

The rules:

- `.id` names the step it is called on. After `.sink("out")` it names the push step; the sink keeps the name `out`.
- A flow that two branches share is one step: name it once, where it is built. Calling `.id` again with the same
  name changes nothing; a second, different id for one step is refused.
- A name is used once in a graph. A step given a name another node is given explicitly, including the id of a sink
  or the name of a node added with `addNode`, is refused. A node added with `addNode` under two different names is
  refused too.
- A name must be a Java identifier that is not a keyword or a name the generated processor uses itself, such as
  `processing`. `event` and `typedEvent` are accepted: `getNodeById("event")` finds the node; only the node's field
  in a generated processor becomes `event_`. The C++ target also
  refuses a C++ reserved word, such as `delete` or `union`.

The example names the steps of one flow, adds nodes named `event` and `typedEvent`, and gives sinks the ids
`event`, `2fast` and `class`:

```java
import com.telamin.fluxtion.FluxtionInterpreter;
import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.annotations.OnEventHandler;

/** Names given with id and addNode, nodes named "event" and "typedEvent", and sink ids that are not Java identifiers. */
public class StepNames {

    public static class Handler {
        public int count;

        @OnEventHandler
        public boolean onString(String value) {
            count++;
            return true;
        }
    }

    public static boolean positive(Integer value) {
        return value > 0;
    }

    public static Integer doubled(Integer value) {
        return value * 2;
    }

    public static void graph(EventProcessorConfig config) {
        config.addNode(new Handler(), "event");
        config.addNode(new Handler(), "typedEvent");
        DataFlowBuilder.subscribe(Integer.class).id("price")
                .filter(StepNames::positive).id("positivePrice")
                .map(StepNames::doubled).id("doubledPrice")
                .sink("event").id("publishPrice");
        DataFlowBuilder.subscribe(Integer.class).sink("2fast");
        DataFlowBuilder.subscribe(Integer.class).sink("class");
    }

    public static void run(DataFlow processor) {
        processor.init();
        processor.addSink("event", v -> System.out.println("  sink event: " + v));
        processor.addSink("2fast", v -> System.out.println("  sink 2fast: " + v));
        processor.addSink("class", v -> System.out.println("  sink class: " + v));
        processor.onEvent(21);
        processor.onEvent("hello");
        for (String name : new String[]{"event", "event_", "typedEvent", "price", "positivePrice", "doubledPrice", "publishPrice",
                "_2fast", "class_"}) {
            try {
                Object node = processor.getNodeById(name);
                String what = node instanceof Handler h ? "Handler count=" + h.count : node.getClass().getSimpleName();
                System.out.println("getNodeById(\"" + name + "\"): " + what);
            } catch (Exception e) {
                System.out.println("getNodeById(\"" + name + "\"): " + e.getClass().getSimpleName());
            }
        }
    }

    public static void main(String[] args) {
        run(FluxtionInterpreter.interpret(StepNames::graph));
    }
}
```

```console
  sink event: 42
  sink 2fast: 21
  sink class: 21
getNodeById("event"): Handler count=1
getNodeById("event_"): SinkPublisher
getNodeById("typedEvent"): Handler count=1
getNodeById("price"): DefaultEventHandlerNode
getNodeById("positivePrice"): FilterFlowFunction
getNodeById("doubledPrice"): MapRef2RefFlowFunction
getNodeById("publishPrice"): PushFlowFunction
getNodeById("_2fast"): SinkPublisher
getNodeById("class_"): SinkPublisher
```

The sink `event` is the node `event_`, `2fast` is `_2fast` and `class` is `class_`; the consumers are registered
with the ids as given.

A refused name fails the build with a message that gives the name and the step:

```java
import com.telamin.fluxtion.FluxtionInterpreter;
import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.annotations.OnEventHandler;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableConsumer;

import java.util.function.Function;

/** Repeated names the build refuses. */
public class StepNamesRefused {

    public static class Handler {
        @OnEventHandler
        public boolean onString(String value) {
            return true;
        }
    }

    public static Integer doubled(Integer value) {
        return value * 2;
    }

    /** Two nodes given the name "event". */
    public static void twoNamedEvent(EventProcessorConfig config) {
        config.addNode(new Handler(), "event");
        config.addNode(new Handler(), "event");
    }

    /** One step given two different ids. */
    public static void twoIds(EventProcessorConfig config) {
        DataFlowBuilder.subscribe(Integer.class).map(StepNamesRefused::doubled).id("first").id("second").sink("out");
    }

    /** A step given the id of a sink. */
    public static void idOfASink(EventProcessorConfig config) {
        DataFlowBuilder.subscribe(Integer.class).map(StepNamesRefused::doubled).id("out").sink("out");
    }

    public static void run(Function<SerializableConsumer<EventProcessorConfig>, DataFlow> build) {
        tryBuild("addNode(a, \"event\") and addNode(b, \"event\")", build, StepNamesRefused::twoNamedEvent);
        tryBuild("map(..).id(\"first\").id(\"second\")", build, StepNamesRefused::twoIds);
        tryBuild("map(..).id(\"out\").sink(\"out\")", build, StepNamesRefused::idOfASink);
    }

    static void tryBuild(String what, Function<SerializableConsumer<EventProcessorConfig>, DataFlow> build,
                         SerializableConsumer<EventProcessorConfig> graph) {
        try {
            build.apply(graph);
            System.out.println(what + ": built");
        } catch (Exception e) {
            System.out.println(what + ": refused");
            System.out.println("  " + e.getMessage().replaceAll("@[0-9a-f]+", "@<hash>"));
        }
    }

    public static void main(String[] args) {
        run(FluxtionInterpreter::interpret);
    }
}
```

```console
addNode(a, "event") and addNode(b, "event"): refused
  Variable name:'event' already used for another node:'Handler', cannot add node:Handler
map(..).id("first").id("second"): refused
  The step MapRef2RefFlowFunction is given two ids, 'first' and 'second'. A step has one name: call .id once, on the step it names. A flow that two branches share is one step, so name it once where it is built.
map(..).id("out").sink("out"): refused
  Variable name:'out' already used for another node:'SinkPublisher named 'out'', cannot add node:MapRef2RefFlowFunction
```

### Graph of functions
Fluxtion automatically wraps the function in a node, actually a monad, and binds both into the event processor. The wrapping node
handles all the event notifications, invoking the user function when it is triggered. Each wrapping node can be the
head of multiple child flows forming complex graph structures that obey the dispatch rules. This is in contrast to
classic java streams that have a terminal operation and a pipeline structure.

This example creates a simple graph structure, multiple stateful/stateless functions are bound to a single parent DataFlow.

We are using the `DataFlow.console` operation to print intermediate results to the screen for illustrative purposese. 
The console operation is a specialisation of `DataFlow.peek`.

```java
public static void main(String[] args) {
    //STATEFUL FUNCTIONS
    MyFunctions myFunctions = new MyFunctions();

    var stringFlow = DataFlowBuilder
            .subscribe(String.class)
            .console("input: '{}'");

    var charCount = stringFlow
            .map(myFunctions::totalCharCount)
            .console("charCountAggregate: {}");

    var upperCharCount = stringFlow
            .map(myFunctions::totalUpperCaseCharCount)
            .console("upperCharCountAggregate: {}");

    DataFlowBuilder.mapBiFunction(new SimpleMath()::updatePercentage, upperCharCount, charCount)
            .console("percentage chars upperCase all words:{}");

    //STATELESS FUNCTION
    DataFlow processor = DataFlowBuilder
            .mapBiFunction(MyFunctions::wordUpperCasePercentage,
                    stringFlow.map(MyFunctions::upperCaseCharCount).console("charCourWord:{}"),
                    stringFlow.map(MyFunctions::charCount).console("upperCharCountWord:{}"))
            .console("percentage chars upperCase this word:{}\n")
            .build();

    processor.onEvent("test ME");
    processor.onEvent("and AGAIN");
    processor.onEvent("ALL CAPS");
}
```

Running the above with the strings **'test ME', 'and AGAIN', 'ALL CAPS'** outputs

```console
input: 'test ME'
charCountAggregate: 7
upperCharCountAggregate: 2
percentage chars upperCase all words:0.2857142857142857
charCourWord:2
upperCharCountWord:7
percentage chars upperCase this word:0.2857142857142857

input: 'and AGAIN'
charCountAggregate: 16
upperCharCountAggregate: 7
percentage chars upperCase all words:0.391304347826087
charCourWord:5
upperCharCountWord:9
percentage chars upperCase this word:0.5555555555555556

input: 'ALL CAPS'
charCountAggregate: 24
upperCharCountAggregate: 14
percentage chars upperCase all words:0.48936170212765956
charCourWord:7
upperCharCountWord:8
percentage chars upperCase this word:0.875
```

#### Processing graph
Fluxtion DSL only requires the developer to write functions, any wrapping nodes are automatically added to the event processor.
The compiler automatically selects stateful or stateless map functions, binding user instances if a stateful map 
function is specified.

```mermaid
flowchart TB
    
    EventA><b>InputEvent</b>::String]:::eventHandler 

    HandlerA[<b>Subscriber</b>::String\nid - stringFlow]:::graphNode
    
    MapData1[<b>Map - stateful</b>\nid - charCount\nmyFunctions::totalCharCount]:::graphNode 
    MapData2[<b>Map - stateful</b>\nid - upperCharCount\nmyFunctions::totalUpperCaseCharCount]:::graphNode
    
    BiMapSum[<b>BiMap - stateful</b>\nsimpleMath::updatePercentage]:::graphNode 
    BiMapSum2[<b>BiMap - stateless</b>\nMyFunctions::wordUpperCasePercentage]:::graphNode
    
    EventA --> HandlerA

    
    subgraph EventProcessor
      myFunctions[<b>User object::MyFunctions</b>\nid - myFunctions]  --- MapData1 & MapData2
      simpleMath[<b>User object::SimpleMath</b>\nid - simpleMath] ----- BiMapSum
      HandlerA --> MapData1 & MapData2 ---> BiMapSum
      MapData1 & MapData2 ---> BiMapSum2
    end
    
```

MyFunctions class is a normal java class bound into the event processor.

```java
@Getter
public class MyFunctions {

    private long totalCharCount;
    private long upperCaseCharCount;

    public static long charCount(String s) {
        return s.length();
    }

    public static long upperCaseCharCount(String s) {
        return s.chars().filter(Character::isUpperCase).count();
    }

    public long totalCharCount(String s) {
        totalCharCount += charCount(s);
        return totalCharCount;
    }

    public long totalUpperCaseCharCount(String s) {
        upperCaseCharCount += upperCaseCharCount(s);
        return upperCaseCharCount;
    }

    public static double wordUpperCasePercentage(long longA, long longB) {
        return (double) longA /longB;
    }

    @Getter
    public static class SimpleMath {
        private double a;
        private double b;
        private double percentage;

        public double updatePercentage(long longA, long longB) {
            a += longA;
            b += longB;
            percentage = a / b;
            return percentage;
        }
    }
}
```