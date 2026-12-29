# GroupBy window and aggregation support
--- 

### Tumbling GroupBy

See sample - [TumblingGroupBySample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/groupby/TumblingGroupBySample.java)

```java
public class TumblingGroupBySample {
    public record Trade(String symbol, int amountTraded) {}
    private static String[] symbols = new String[]{"GOOG", "AMZN", "MSFT", "TKM"};

    public static void main(String[] args) throws InterruptedException {
        DataFlow processor = DataFlowBuilder
                .subscribe(Trade.class)
                .groupByTumbling(Trade::symbol, Trade::amountTraded, Aggregates.intSumFactory(), 250)
                .map(GroupBy::toMap)
                .console("Trade volume for last 250 millis:{} timeDelta:%dt")
                .build();

        Random rand = new Random();
        try (ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor()) {
            executor.scheduleAtFixedRate(
                    () -> processor.onEvent(new Trade(symbols[rand.nextInt(symbols.length)], rand.nextInt(100))),
                    10, 10, TimeUnit.MILLISECONDS);
            Thread.sleep(4_000);
        }
    }
}
```

Running the example code above logs to console

```console
Trade volume for last 250 millis:{MSFT=364, GOOG=479, AMZN=243, TKM=219} timeDelta:256
Trade volume for last 250 millis:{MSFT=453, GOOG=426, AMZN=288, TKM=259} timeDelta:505
Trade volume for last 250 millis:{MSFT=341, GOOG=317, AMZN=136, TKM=351} timeDelta:755
Trade volume for last 250 millis:{MSFT=569, GOOG=273, AMZN=168, TKM=297} timeDelta:1005
Trade volume for last 250 millis:{MSFT=219, GOOG=436, AMZN=233, TKM=588} timeDelta:1255
Trade volume for last 250 millis:{MSFT=138, GOOG=353, AMZN=296, TKM=382} timeDelta:1505
Trade volume for last 250 millis:{MSFT=227, GOOG=629, AMZN=271, TKM=202} timeDelta:1755
Trade volume for last 250 millis:{MSFT=315, GOOG=370, AMZN=252, TKM=254} timeDelta:2005
Trade volume for last 250 millis:{MSFT=247, GOOG=418, AMZN=336, TKM=275} timeDelta:2254
Trade volume for last 250 millis:{MSFT=314, GOOG=300, AMZN=218, TKM=367} timeDelta:2506
Trade volume for last 250 millis:{MSFT=354, GOOG=132, AMZN=339, TKM=724} timeDelta:2755
Trade volume for last 250 millis:{MSFT=504, GOOG=55, AMZN=548, TKM=243} timeDelta:3006
Trade volume for last 250 millis:{MSFT=348, GOOG=249, AMZN=392, TKM=340} timeDelta:3255
Trade volume for last 250 millis:{MSFT=216, GOOG=276, AMZN=551, TKM=264} timeDelta:3505
Trade volume for last 250 millis:{MSFT=350, GOOG=348, AMZN=196, TKM=228} timeDelta:3756
Trade volume for last 250 millis:{MSFT=263, GOOG=197, AMZN=411, TKM=373} timeDelta:4005
```


### Sliding GroupBy

See sample - [SlidingGroupBySample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/groupby/SlidingGroupBySample.java)

```java
public class SlidingGroupBySample {
    public record Trade(String symbol, int amountTraded) {}

    private static String[] symbols = new String[]{"GOOG", "AMZN", "MSFT", "TKM"};

    public static void main(String[] args) throws InterruptedException {
        DataFlow processor = DataFlowBuilder
                .subscribe(Trade.class)
                .groupBySliding(Trade::symbol, Trade::amountTraded, Aggregates.intSumFactory(), 250, 4)
                .map(GroupBy::toMap)
                .console("Trade volume for last second:{} timeDelta:%dt")
                .build();

        Random rand = new Random();
        try (ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor()) {
            executor.scheduleAtFixedRate(
                    () -> processor.onEvent(new Trade(symbols[rand.nextInt(symbols.length)], rand.nextInt(100))),
                    10, 10, TimeUnit.MILLISECONDS);
            Thread.sleep(4_000);
        }
    }
}
```

Running the example code above logs to console

```console
Trade volume for last second:{MSFT=1458, GOOG=1127, AMZN=789, TKM=1433} timeDelta:1005
Trade volume for last second:{MSFT=1402, GOOG=1025, AMZN=893, TKM=1518} timeDelta:1255
Trade volume for last second:{MSFT=1290, GOOG=1249, AMZN=910, TKM=1278} timeDelta:1505
Trade volume for last second:{MSFT=1125, GOOG=1587, AMZN=1009, TKM=1208} timeDelta:1755
Trade volume for last second:{MSFT=996, GOOG=1487, AMZN=1268, TKM=1353} timeDelta:2005
Trade volume for last second:{MSFT=1016, GOOG=1512, AMZN=1165, TKM=1398} timeDelta:2254
Trade volume for last second:{MSFT=982, GOOG=1711, AMZN=1170, TKM=1388} timeDelta:2504
Trade volume for last second:{MSFT=1188, GOOG=1588, AMZN=931, TKM=1468} timeDelta:2754
Trade volume for last second:{MSFT=1201, GOOG=1757, AMZN=1082, TKM=1210} timeDelta:3005
Trade volume for last second:{MSFT=1375, GOOG=1723, AMZN=1244, TKM=815} timeDelta:3255
Trade volume for last second:{MSFT=1684, GOOG=1507, AMZN=1285, TKM=736} timeDelta:3505
Trade volume for last second:{MSFT=1361, GOOG=1423, AMZN=1466, TKM=811} timeDelta:3754
Trade volume for last second:{MSFT=1384, GOOG=1344, AMZN=1153, TKM=865} timeDelta:4005
```


### Tumbling GroupBy with compound key

See sample - [TumblingGroupByCompoundKeySample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/groupby/TumblingGroupByCompoundKeySample.java)

```java
public class TumblingGroupByCompoundKeySample {
    public record Trade(String symbol, String client, int amountTraded) {}
    private static String[] symbols = new String[]{"GOOG", "AMZN", "MSFT", "TKM"};
    private static String[] clients = new String[]{"client_A", "client_B", "client_D", "client_E"};

    public static void main(String[] args) throws InterruptedException {
        DataFlow processor = DataFlowBuilder
                .subscribe(Trade.class)
                .groupByTumbling(
                        GroupByKey.build(Trade::client, Trade::symbol),
                        Trade::amountTraded,
                        Aggregates.intSumFactory(),
                        250)
                .map(TumblingGroupByCompoundKeySample::formatGroupBy)
                .console("Trade volume tumbling per 250 millis by client and symbol timeDelta:%dt:\n{}----------------------\n")
                .build();
        
        Random rand = new Random();
        try (ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor()) {
            executor.scheduleAtFixedRate(
                    () -> processor.onEvent(new Trade(symbols[rand.nextInt(symbols.length)], clients[rand.nextInt(clients.length)], rand.nextInt(100))),
                    10, 10, TimeUnit.MILLISECONDS);
            Thread.sleep(4_000);
        }
    }

    private static <T> String formatGroupBy(GroupBy<GroupByKey<T>, Integer> groupBy) {
        Map<GroupByKey<T>, Integer> groupByMap = groupBy.toMap();
        StringBuilder stringBuilder = new StringBuilder();
        groupByMap.forEach((k, v) -> stringBuilder.append(k.getKey() + ": " + v + "\n"));
        return stringBuilder.toString();
    }
}
```

The trades are random, so the totals change from run to run. Each key prints as the client and the symbol joined
by `_`, such as `client_A_GOOG`. [Grouped windows on a clock you set](#grouped-windows-on-a-clock-you-set) shows
exact output for a compound key.


### Sliding GroupBy with compound key

See sample - [SlidingGroupByCompoundKeySample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/groupby/SlidingGroupByCompoundKeySample.java)

```java
public class SlidingGroupByCompoundKeySample {
    public record Trade(String symbol, String client, int amountTraded) {}
    private static String[] symbols = new String[]{"GOOG", "AMZN", "MSFT", "TKM"};
    private static String[] clients = new String[]{"client_A", "client_B", "client_D", "client_E"};

    public static void main(String[] args) throws InterruptedException {
        DataFlow processor = DataFlowBuilder
                .subscribe(Trade.class)
                .groupBySliding(
                        GroupByKey.build(Trade::client, Trade::symbol),
                        Trade::amountTraded,
                        Aggregates.intSumFactory(),
                        250, 4)
                .map(SlidingGroupByCompoundKeySample::formatGroupBy)
                .console("Trade volume for last second by client and symbol timeDelta:%dt:\n{}----------------------\n")
                .build();

        Random rand = new Random();
        try (ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor()) {
            executor.scheduleAtFixedRate(
                    () -> processor.onEvent(new Trade(symbols[rand.nextInt(symbols.length)], clients[rand.nextInt(clients.length)], rand.nextInt(100))),
                    10, 10, TimeUnit.MILLISECONDS);
            Thread.sleep(4_000);
        }
    }

    private static <T> String formatGroupBy(GroupBy<GroupByKey<T>, Integer> groupBy) {
        Map<GroupByKey<T>, Integer> groupByMap = groupBy.toMap();
        StringBuilder stringBuilder = new StringBuilder();
        groupByMap.forEach((k, v) -> stringBuilder.append(k.getKey() + ": " + v + "\n"));
        return stringBuilder.toString();
    }
}
```

The trades are random, so the totals change from run to run. Each key prints as the client and the symbol joined
by `_`, such as `client_A_GOOG`. [Grouped windows on a clock you set](#grouped-windows-on-a-clock-you-set) shows
exact output for a compound key.

### Grouped windows on a clock you set

The samples above use random trades and the system clock. The example below sets the clock with `setClockStrategy`,
so its output is the same on every run. A grouped tumbling window publishes the groups of the bucket that has just
closed; a group with no value in that bucket is not in the map. A grouped sliding window publishes once all its
buckets have closed, then each time a bucket closes.

```java
import com.telamin.fluxtion.FluxtionInterpreter;
import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupBy;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByKey;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Aggregates;

import java.util.concurrent.atomic.AtomicLong;

/** Grouped tumbling and sliding windows of 100 ms buckets, and a compound key, on a clock the example sets. */
public class GroupedWindows {

    public record Trade(String symbol, String client, int amountTraded) {}

    public static String byKey(GroupBy<GroupByKey<Trade>, Integer> groupBy) {
        StringBuilder sb = new StringBuilder();
        groupBy.toMap().forEach((k, v) -> sb.append(k.getKey()).append("=").append(v).append(" "));
        return sb.toString().trim();
    }

    public static void graph(EventProcessorConfig config) {
        DataFlowBuilder.subscribe(Trade.class)
                .groupByTumbling(Trade::symbol, Trade::amountTraded, Aggregates.intSumFactory(), 100)
                .map(GroupBy::toMap)
                .sink("tumbling");
        DataFlowBuilder.subscribe(Trade.class)
                .groupBySliding(Trade::symbol, Trade::amountTraded, Aggregates.intSumFactory(), 100, 2)
                .map(GroupBy::toMap)
                .sink("sliding");
        DataFlowBuilder.subscribe(Trade.class)
                .groupByTumbling(GroupByKey.build(Trade::client, Trade::symbol), Trade::amountTraded,
                        Aggregates.intSumFactory(), 100)
                .map(GroupedWindows::byKey)
                .sink("byClientAndSymbol");
    }

    public static void run(DataFlow processor) {
        AtomicLong time = new AtomicLong(0);
        processor.init();
        processor.setClockStrategy(time::get);
        processor.addSink("tumbling", v -> System.out.println("  tumbling " + v));
        processor.addSink("sliding", v -> System.out.println("  sliding  " + v));
        processor.addSink("byClientAndSymbol", v -> System.out.println("  client and symbol " + v));
        Object[][] script = {
                {10, new Trade("GOOG", "client_A", 10)}, {20, new Trade("MSFT", "client_A", 5)},
                {50, new Trade("GOOG", "client_B", 1)}, {120, new Trade("MSFT", "client_B", 7)},
                {210, new Trade("GOOG", "client_A", 2)}, {310, "tick"}};
        for (Object[] step : script) {
            time.set((Integer) step[0]);
            System.out.println("-- t=" + step[0] + " " + step[1]);
            processor.onEvent(step[1]);
        }
    }

    public static void main(String[] args) {
        run(FluxtionInterpreter.interpret(GroupedWindows::graph));
    }
}
```

```console
-- t=10 Trade[symbol=GOOG, client=client_A, amountTraded=10]
-- t=20 Trade[symbol=MSFT, client=client_A, amountTraded=5]
-- t=50 Trade[symbol=GOOG, client=client_B, amountTraded=1]
-- t=120 Trade[symbol=MSFT, client=client_B, amountTraded=7]
  tumbling {GOOG=11, MSFT=5}
  client and symbol client_A_GOOG=10 client_A_MSFT=5 client_B_GOOG=1
-- t=210 Trade[symbol=GOOG, client=client_A, amountTraded=2]
  tumbling {MSFT=7}
  sliding  {MSFT=12, GOOG=11}
  client and symbol client_B_MSFT=7
-- t=310 tick
  tumbling {GOOG=2}
  sliding  {MSFT=7, GOOG=2}
  client and symbol client_A_GOOG=2
```

- `t=120`: the first bucket closes. The tumbling window publishes `GOOG=11` and `MSFT=5`; the trade at `t=120` goes
  into the next bucket. The compound key prints as `client_A_GOOG`.
- `t=210`: the tumbling window publishes only `MSFT=7`, the one trade of the second bucket. The sliding window of two
  buckets publishes for the first time, with the sum of both.
- `t=310`: the first bucket has left the sliding window: `MSFT=7`, `GOOG=2`.
