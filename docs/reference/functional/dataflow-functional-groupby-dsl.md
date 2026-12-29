
# DataFlow functional GroupBy DSL
---

Fluxtion dsl offers many groupBy operations that partition based on a key function and then apply and aggregate operation
to the partition.

`GroupBy.toMap()` lists the keys in the order they were first added. A compound key built from several fields, as
`groupByFields` and `groupByFieldsAggregate` build it, prints as its field values joined by `_`, such as
`2013_Female`.

## GroupBy core functions

### GroupBy and aggregate

See sample - [GroupBySample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/groupby/GroupBySample.java)

```java
public class GroupBySample {
    public record ResetList() {}

    public static void main(String[] args) {
        var resetSignal = DataFlowBuilder
                .subscribe(ResetList.class)
                .console("\n--- RESET ---");

        DataFlow processor = DataFlowBuilder
                .subscribe(Integer.class)
                .groupBy(i -> i % 2 == 0 ? "evens" : "odds", Aggregates.countFactory())
                .resetTrigger(resetSignal)
                .map(GroupBy::toMap)
                .console("ODD/EVEN map:{}")
                .build();

        processor.onEvent(1);
        processor.onEvent(2);

        processor.onEvent(new ResetList());
        processor.onEvent(5);
        processor.onEvent(7);

        processor.onEvent(new ResetList());
        processor.onEvent(2);
    }
}
```

Running the example code above logs to console

```console
ODD/EVEN map:{odds=1}
ODD/EVEN map:{odds=1, evens=1}

--- RESET ---
ODD/EVEN map:{}
ODD/EVEN map:{odds=1}
ODD/EVEN map:{odds=2}

--- RESET ---
ODD/EVEN map:{}
ODD/EVEN map:{evens=1}
```


### GroupBy to list

Collect items in group to a list with this call.

`groupByToList(i -> i % 2 == 0 ? "evens" : "odds")`

This is shorthand for:

`.groupBy(i -> i % 2 == 0 ? "evens" : "odds", Collectors.listFactory())`

See sample - [GroupByToListSample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/groupby/GroupByToListSample.java)

```java
public class GroupByToListSample {
    public record ResetList() {}

    public static void main(String[] args) {
        var resetSignal = DataFlowBuilder
                .subscribe(ResetList.class)
                .console("\n--- RESET ---");

        DataFlow processor = DataFlowBuilder
                .subscribe(Integer.class)
                .groupByToList(i -> i % 2 == 0 ? "evens" : "odds")
                .resetTrigger(resetSignal)
                .map(GroupBy::toMap)
                .console("ODD/EVEN map:{}")
                .build();

        processor.onEvent(1);
        processor.onEvent(2);
        processor.onEvent(5);
        processor.onEvent(7);
        processor.onEvent(2);
        processor.onEvent(new ResetList());
    }
}
```

Running the example code above logs to console

```console
ODD/EVEN map:{odds=[1]}
ODD/EVEN map:{odds=[1], evens=[2]}
ODD/EVEN map:{odds=[1, 5], evens=[2]}
ODD/EVEN map:{odds=[1, 5, 7], evens=[2]}
ODD/EVEN map:{odds=[1, 5, 7], evens=[2, 2]}

--- RESET ---
ODD/EVEN map:{}
```


### GroupBy to set

See sample - [GroupByToSetSample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/groupby/GroupByToSetSample.java)

```java
public class GroupByToSetSample {
    public record ResetList() {}

    public static void main(String[] args) {
        var resetSignal = DataFlowBuilder.
                subscribe(ResetList.class)
                .console("\n--- RESET ---");

        DataFlow processor = DataFlowBuilder
                .subscribe(Integer.class)
                .groupByToSet(i -> i % 2 == 0 ? "evens" : "odds")
                .resetTrigger(resetSignal)
                .map(GroupBy::toMap)
                .console("ODD/EVEN map:{}")
                .build();

        processor.onEvent(1);
        processor.onEvent(2);
        processor.onEvent(2);
        processor.onEvent(5);
        processor.onEvent(5);
        processor.onEvent(5);
        processor.onEvent(7);
        processor.onEvent(2);
        processor.onEvent(new ResetList());
    }
}
```

Running the example code above logs to console

```console
ODD/EVEN map:{odds=[1]}
ODD/EVEN map:{odds=[1], evens=[2]}
ODD/EVEN map:{odds=[1], evens=[2]}
ODD/EVEN map:{odds=[1, 5], evens=[2]}
ODD/EVEN map:{odds=[1, 5], evens=[2]}
ODD/EVEN map:{odds=[1, 5], evens=[2]}
ODD/EVEN map:{odds=[1, 5, 7], evens=[2]}
ODD/EVEN map:{odds=[1, 5, 7], evens=[2]}

--- RESET ---
ODD/EVEN map:{}
```

### GroupBy with compound key

See sample - [GroupByFieldsSample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/groupby/GroupByFieldsSample.java)

```java
public class GroupByFieldsSample {

    public record Pupil(int year, String sex, String name) {}

    public static void main(String[] args) {
        DataFlow processor = DataFlowBuilder
                .subscribe(Pupil.class)
                .groupByFieldsAggregate(Aggregates.countFactory(), Pupil::year, Pupil::sex)
                .map(GroupByFieldsSample::formatGroupBy)
                .console("Pupil count by year/sex \n----\n{}----\n")
                .build();

        processor.onEvent(new Pupil(2015, "Female", "Bob"));
        processor.onEvent(new Pupil(2013, "Male", "Ashkay"));
        processor.onEvent(new Pupil(2013, "Male", "Channing"));
        processor.onEvent(new Pupil(2013, "Female", "Chelsea"));
        processor.onEvent(new Pupil(2013, "Female", "Tamsin"));
        processor.onEvent(new Pupil(2013, "Female", "Ayola"));
        processor.onEvent(new Pupil(2015, "Female", "Sunita"));
    }

    private static String formatGroupBy(GroupBy<GroupByKey<Pupil>, Integer> groupBy) {
        Map<GroupByKey<Pupil>, Integer> groupByMap = groupBy.toMap();
        StringBuilder stringBuilder = new StringBuilder();
        groupByMap.forEach((k, v) -> stringBuilder.append(k.getKey() + ": " + v + "\n"));
        return stringBuilder.toString();
    }
}
```

Running the example code above logs to console

```console
Pupil count by year/sex 
----
2015_Female: 1
----

Pupil count by year/sex 
----
2015_Female: 1
2013_Male: 1
----

Pupil count by year/sex 
----
2015_Female: 1
2013_Male: 2
----

Pupil count by year/sex 
----
2015_Female: 1
2013_Male: 2
2013_Female: 1
----

Pupil count by year/sex 
----
2015_Female: 1
2013_Male: 2
2013_Female: 2
----

Pupil count by year/sex 
----
2015_Female: 1
2013_Male: 2
2013_Female: 3
----

Pupil count by year/sex 
----
2015_Female: 2
2013_Male: 2
2013_Female: 3
----
```

###Delete elements
Elements can be deleted from a groupBy data structure either by key or by value. When deleting by value a stateful predicate
function is used that can be dynamically updated by the client code. Unlike filtering the groupBy data structure is 
mutated and elements are removed. 

In this example we are grouping pupils by graduation year, a delete by value predicate function removes students if 
there gradutaion year is too old. The predicate is subscribing to live data, so when it updates the elements in the 
collection are removed.

```java
public class GroupByDeleteSample {

    public record Pupil(long pupilId, int year, String name) {}

    public static void main(String[] args) {
        DataFlow processor = DataFlowBuilder
                .groupByToList(Pupil::year)
                .deleteByValue(new DeleteFilter()::leftSchool)
                .map(GroupBy::toMap)
                .console()
                .build();

        processor.onEvent(new Pupil(1, 2025, "A"));
        processor.onEvent(new Pupil(2, 2025, "B"));
        processor.onEvent(new Pupil(3, 2022, "A_2022"));
        processor.onEvent(new Pupil(1, 2021, "A_2021"));

        //graduate
        System.out.println("\ngraduate 2021");
        processor.onEvent(2022);

        System.out.println("\ngraduate 2022");
        processor.onEvent(2022);

        System.out.println("\ngraduate 2023");
        processor.onEvent(2023);
    }

    public static class DeleteFilter {

        private int currentGraduationYear = Integer.MIN_VALUE;

        @OnEventHandler
        public boolean currentGraduationYear(int currentGraduationYear) {
            this.currentGraduationYear = currentGraduationYear;
            return true;
        }

        public boolean leftSchool(List<Pupil> pupil) {
            return !pupil.isEmpty() && pupil.getFirst().year() < this.currentGraduationYear;
        }
    }
}
```

Running the example code above logs to console

```console
{2025=[Pupil[pupilId=1, year=2025, name=A]]}
{2025=[Pupil[pupilId=1, year=2025, name=A], Pupil[pupilId=2, year=2025, name=B]]}
{2025=[Pupil[pupilId=1, year=2025, name=A], Pupil[pupilId=2, year=2025, name=B]], 2022=[Pupil[pupilId=3, year=2022, name=A_2022]]}
{2025=[Pupil[pupilId=1, year=2025, name=A], Pupil[pupilId=2, year=2025, name=B]], 2022=[Pupil[pupilId=3, year=2022, name=A_2022]], 2021=[Pupil[pupilId=1, year=2021, name=A_2021]]}

graduate 2021
{2025=[Pupil[pupilId=1, year=2025, name=A], Pupil[pupilId=2, year=2025, name=B]], 2022=[Pupil[pupilId=3, year=2022, name=A_2022]]}

graduate 2022
{2025=[Pupil[pupilId=1, year=2025, name=A], Pupil[pupilId=2, year=2025, name=B]], 2022=[Pupil[pupilId=3, year=2022, name=A_2022]]}

graduate 2023
{2025=[Pupil[pupilId=1, year=2025, name=A], Pupil[pupilId=2, year=2025, name=B]]}
```

### Delete by key

`deleteByKey(ids, remove)` deletes the keys a flow of ids supplies. With `remove` set to `true` the ids are cleared
at the end of the event, so several grouped flows can delete by the same ids; the collection of ids must be
modifiable. Two `deleteByKey` steps with the same ids and the same `remove` flag are one node of the graph, shared
by both grouped flows; each flow still publishes its own map.

The example counts the delete functions with an auditor, which is told of every node.

```java
import com.telamin.fluxtion.FluxtionInterpreter;
import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.flowfunction.FlowBuilder;
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.audit.Auditor;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupBy;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByDeleteByKeyFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Aggregates;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Two grouped flows delete by the same ids: the two equal deleteByKey steps are one node. */
public class SharedDelete {

    public record Trade(String symbol, int quantity) {}

    public record Delete(List<String> symbols) {}

    public static Collection<String> symbols(Delete delete) {
        return delete.symbols();
    }

    /** Counts the delete functions registered in the processor: an auditor is told of every node. */
    public static class DeleteNodeCounter implements Auditor {
        public int count;

        @Override
        public void nodeRegistered(Object node, String nodeName) {
            if (node instanceof GroupByDeleteByKeyFlowFunction) {
                count++;
            }
        }
    }

    public static void graph(EventProcessorConfig config) {
        FlowBuilder<Collection<String>> ids = DataFlowBuilder.subscribe(Delete.class).map(SharedDelete::symbols);
        DataFlowBuilder.subscribe(Trade.class)
                .groupBy(Trade::symbol, Trade::quantity, Aggregates.intSumFactory())
                .deleteByKey(ids, true)
                .map(GroupBy::toMap)
                .sink("volume");
        DataFlowBuilder.subscribe(Trade.class)
                .groupBy(Trade::symbol, Aggregates.countFactory())
                .deleteByKey(ids, true)
                .map(GroupBy::toMap)
                .sink("trades");
        config.addAuditor(new DeleteNodeCounter(), "deleteNodeCounter");
    }

    public static void run(DataFlow processor) throws Exception {
        processor.init();
        DeleteNodeCounter counter = processor.getNodeById("deleteNodeCounter");
        System.out.println("delete functions in the graph: " + counter.count);
        processor.addSink("volume", v -> System.out.println("  volume " + v));
        processor.addSink("trades", v -> System.out.println("  trades " + v));
        System.out.println("-- Trade(A, 10)");
        processor.onEvent(new Trade("A", 10));
        System.out.println("-- Trade(B, 5)");
        processor.onEvent(new Trade("B", 5));
        System.out.println("-- Delete([A])");
        processor.onEvent(new Delete(new ArrayList<>(List.of("A"))));
        System.out.println("-- Trade(A, 1)");
        processor.onEvent(new Trade("A", 1));
    }

    public static void main(String[] args) throws Exception {
        run(FluxtionInterpreter.interpret(SharedDelete::graph));
    }
}
```

```console
delete functions in the graph: 1
-- Trade(A, 10)
  volume {A=10}
  trades {A=1}
-- Trade(B, 5)
  volume {A=10, B=5}
  trades {A=1, B=1}
-- Delete([A])
  volume {B=5}
  trades {B=1}
-- Trade(A, 1)
  volume {B=5, A=11}
  trades {B=1, A=2}
```

### Dataflow shortcut groupBy methods

The DataFlow class offers a set of shortcut methods for groupBy functions that do not require the 
subscription method to be declared as it is called implicitly. Some examples below

| shortcut method                                       | Full method                                                                     |
|-------------------------------------------------------|---------------------------------------------------------------------------------|
| `DataFlow.groupByFields(Function<T, ?>... accessors)` | `DataFlow.subscribe(Class<T> clazz).groupByFields(Function<T, ?>... accessors)` |
| `DataFlow.groupByToList(Function<T, ?>... accessors)` | `DataFlow.subscribe(Class<T> clazz).groupByToList(Function<T, ?>... accessors)` |
| `DataFlow.groupByToSet(Function<T, ?>... accessors)`  | `DataFlow.subscribe(Class<T> clazz).groupByToSet(Function<T, ?>... accessors)`  |
