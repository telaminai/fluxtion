# Windowing
---

Fluxtion supports windowing operations in a DataFlow to aggregate data. There are four types of windows supported:

- Tumbling window with custom start/stop triggers
- Tumbling time based windows: a bucket of fixed time, published when it closes
- Sliding time based windows: a fixed number of time buckets, published each time a bucket closes
- Sliding count windows: the last N values, published on each value once the window holds N values

Fluxtion does not run threads, it is an event driven data structure. On a calculation cycle the window monitors read 
the time of the clock and expire windows if necessary.

!!! info "advancing time"
    To advance time in an event processor send any event regularly, this causes the window expiry calculation to run.
    An event passed to `bufferEvent` advances time when `triggerCalculation()` runs.


### Tumbling windows

Imagine tumbling windows as distinct buckets collecting data for a fixed size window. Once a bucket fills up, it's closed and 
published downstream. A new, empty bucket is created to collect the next batch of data. Tumbling windows never overlap, 
ensuring all data points are processed exactly once. This is good for capturing complete snapshots of the data at regular intervals.

### Sliding windows

Think of sliding window as a constantly moving window on the data stream. The window has a fixed size, but it advances 
by a set increment (called the slide). As the window slides forward, new data enters at the front, and old data falls 
out the back. Unlike tumbling windows, sliding windows can overlap significantly, with data points contributing to 
multiple windows. This is useful for capturing trends and changes happening over time. As each slide occurs downstream
nodes are triggered.

### Diagram comparing tumbling and sliding windows

![](../../images/tumbling_vs_sliding_windows.png)

### Tumbling time window

Fluxtion supports a tumbling time window for any DataFlow node with this call:

`tumblingAggregate(Supplier<AggregateFlowFunction> aggregateFunction, int bucketSizeMillis)`

The lifecycle of the AggregateFlowFunction is managed by the event processor, tracking the current time and firing 
notifications to child nodes when the timer expires. Reset calls to the stateful function are also handled by the event 
processor.

An automatically added [FixedRateTrigger]({{fluxtion_src_runtime}}/time/FixedRateTrigger.java) monitors the tumbling
window for expiry when an event is received. If the window has expired, the following actions occur:

* The window aggregate is calculated and cached for inspection
* The aggregate function is reset
* Downstream nodes are triggered with the cached value

This example publishes a random Integer every 10 milliseconds, the int sum calculates the current sum for the window. 
Every 300 milliseconds the cumulative sum for the window just expired is logged to console.

See sample - [TumblingWindowSample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/windowing/TumblingWindowSample.java)

```java
public class TumblingWindowSample {
    public static void main(String[] args) throws InterruptedException {
        DataFlow processor = DataFlowBuilder
                .subscribe(Integer.class)
                .tumblingAggregate(Aggregates.intSumFactory(), 300)
                .console("current tumble sum:{} timeDelta:%dt")
                .build();
        Random rand = new Random();

        try (ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor()) {
            executor.scheduleAtFixedRate(
                    () -> processor.onEvent(rand.nextInt(100)),
                    10, 10, TimeUnit.MILLISECONDS);
            Thread.sleep(4_000);
        }
    }
}
```

Running the example code above logs to console

```console
current tumble sum:1679 timeDelta:305
current tumble sum:1398 timeDelta:604
current tumble sum:1404 timeDelta:904
current tumble sum:1518 timeDelta:1204
current tumble sum:1619 timeDelta:1504
current tumble sum:1282 timeDelta:1804
current tumble sum:1303 timeDelta:2103
current tumble sum:1285 timeDelta:2403
current tumble sum:1614 timeDelta:2704
current tumble sum:1167 timeDelta:3004
current tumble sum:1483 timeDelta:3304
current tumble sum:1631 timeDelta:3603
current tumble sum:1161 timeDelta:3905
```

### Tumbling trigger based window

To create a tumbling cart that is none-time based we use the trigger overrides to control resetting and publishing the
values in the tumbling window:

```java
resetTrigger(resetSignal)
publishTriggerOverride(publishSignal)
```

In this example we have a shopping cart that can have at the most three items. The cart can be cleared with a ClearCart
event. A GoToCheckout event publishes the contents of the cart down stream if the number of items > 0;

See sample - [TumblingTriggerSample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/windowing/TumblingTriggerSample.java)

```java
public class TumblingTriggerSample {
    public record ClearCart() {}

    public record GoToCheckout() {}

    public static void main(String[] args) {
        var resetSignal = DataFlowBuilder
                .subscribe(ClearCart.class)
                .console("\n--- CLEAR CART ---");
        
        var publishSignal = DataFlowBuilder
                .subscribe(GoToCheckout.class)
                .console("\n--- CHECKOUT CART ---");

        DataFlow processor = DataFlowBuilder
                .subscribe(String.class)
                .aggregate(Collectors.listFactory(3))
                .resetTrigger(resetSignal)
                .publishTriggerOverride(publishSignal)
                .filter(l -> !l.isEmpty())
                .console("CURRENT CART: {}")
                .build();

        processor.onEvent("Gloves");
        processor.onEvent("Toothpaste");
        processor.onEvent("Towel");
        processor.onEvent("Plug");
        processor.onEvent("Mirror");
        processor.onEvent("Drill");
        processor.onEvent("Salt");

        processor.onEvent(new ClearCart());
        processor.onEvent("Apples");
        processor.onEvent("Camera");

        processor.onEvent(new GoToCheckout());
    }
}
```

Running the example code above logs to console

```console

--- CLEAR CART ---

--- CHECKOUT CART ---
CURRENT CART: [Apples, Camera]
```

### Sliding time window

Fluxtion supports a sliding time window for any DataFlow node with this call:

`slidingAggregate(Supplier<AggregateFlowFunction> aggregateFunction, int bucketSizeMillis, int bucketsPerWindow)`

The lifecycle of the AggregateFlowFunction is managed by the event processor, tracking the current time and firing
notifications to child nodes when the timer expires. 

An automatically added [FixedRateTrigger]({{fluxtion_src_runtime}}/time/FixedRateTrigger.java) monitors the sliding
window for expiry when an event is received. If the window has expired, the following actions occur:

* The aggregate for the current window is calculated and combined with the aggregate for the whole sliding window
* The aggregate for the oldest window is deducted from the aggregate for the whole sliding window
* The aggregate for the whole sliding window is cached and stored for inspection
* Downstream nodes are triggered with the cached value

This example publishes a random Integer every 10 milliseconds, the int sum calculates the current sum for the window.
There are 4 buckets each of 300 milliseconds in size, once every 300 milliseconds the aggregate sum for the past 1.2 
seconds is logged to console.

As the effective window size is 1.2 seconds the sliding window values are approximately 4 times larger than the tumbling
window example that resets the sum every 300 milliseconds.

See sample - [SlidingWindowSample.java]({{fluxtion_example_src}}/reference/src/main/java/com/telamin/fluxtion/example/reference/windowing/SlidingWindowSample.java)

```java
public class SlidingWindowSample {
    public static void main(String[] args) throws InterruptedException {
        DataFlow processor = DataFlowBuilder
                .subscribe(Integer.class)
                .slidingAggregate(Aggregates.intSumFactory(), 300, 4)
                .console("current sliding 1.2 second sum:{} timeDelta:%dt")
                .build();

        Random rand = new Random();

        try (ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor()) {
            executor.scheduleAtFixedRate(
                    () -> processor.onEvent(rand.nextInt(100)),
                    10, 10, TimeUnit.MILLISECONDS);
            Thread.sleep(4_000);
        }
    }
}
```

Running the example code above logs to console

```console
current sliding 1.2 second sum:5929 timeDelta:1207
current sliding 1.2 second sum:6021 timeDelta:1507
current sliding 1.2 second sum:6240 timeDelta:1805
current sliding 1.2 second sum:6211 timeDelta:2107
current sliding 1.2 second sum:5945 timeDelta:2407
current sliding 1.2 second sum:6260 timeDelta:2707
current sliding 1.2 second sum:6158 timeDelta:3006
current sliding 1.2 second sum:6071 timeDelta:3307
current sliding 1.2 second sum:6073 timeDelta:3605
current sliding 1.2 second sum:5903 timeDelta:3905
```

### Windows on a clock you set

The examples below set the processor's clock with `setClockStrategy`, so the output is the same on every run. Any
event moves a time window on; here it is the string `"tick"`. A tumbling window publishes the bucket that has just
closed. A sliding window publishes once all its buckets have closed, and then each time a bucket closes. An event
passed to `bufferEvent` moves the windows on when `triggerCalculation()` runs, as an event sent with `onEvent` does.

```java
import com.telamin.fluxtion.FluxtionInterpreter;
import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Aggregates;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Collectors;

import java.util.concurrent.atomic.AtomicLong;

/** A tumbling and a sliding window of 100 ms buckets, on a clock the example sets. */
public class TimeWindows {

    public static void graph(EventProcessorConfig config) {
        DataFlowBuilder.subscribe(Integer.class)
                .tumblingAggregate(Collectors.listFactory(), 100)
                .sink("tumbling");
        DataFlowBuilder.subscribe(Integer.class)
                .slidingAggregate(Aggregates.intSumFactory(), 100, 2)
                .sink("sliding");
    }

    public static void run(DataFlow processor) {
        AtomicLong time = new AtomicLong(0);
        processor.init();
        processor.setClockStrategy(time::get);
        processor.addSink("tumbling", v -> System.out.println("  tumbling " + v));
        processor.addSink("sliding", v -> System.out.println("  sliding sum " + v));
        Object[][] script = {{10, 1}, {50, 2}, {110, 3}, {150, 4}, {210, 5}, {320, "tick"}, {430, "tick"}};
        for (Object[] step : script) {
            time.set((Integer) step[0]);
            System.out.println("-- t=" + step[0] + " " + step[1]);
            processor.onEvent(step[1]);
        }
        time.set(530);
        System.out.println("-- t=530 bufferEvent(6), triggerCalculation()");
        processor.bufferEvent(6);
        processor.triggerCalculation();
        time.set(640);
        System.out.println("-- t=640 bufferEvent(\"tick\"), triggerCalculation()");
        processor.bufferEvent("tick");
        processor.triggerCalculation();
    }

    public static void main(String[] args) {
        run(FluxtionInterpreter.interpret(TimeWindows::graph));
    }
}
```

```console
-- t=10 1
-- t=50 2
-- t=110 3
  tumbling [1, 2]
-- t=150 4
-- t=210 5
  sliding sum 10
  tumbling [3, 4]
-- t=320 tick
  sliding sum 12
  tumbling [5]
-- t=430 tick
  sliding sum 5
  tumbling []
-- t=530 bufferEvent(6), triggerCalculation()
  sliding sum 0
  tumbling []
-- t=640 bufferEvent("tick"), triggerCalculation()
  sliding sum 6
  tumbling [6]
```

- `t=110`: the first 100 ms bucket closes. The tumbling window publishes the list it held, `[1, 2]`; a value that
  arrives in the cycle that closes a bucket goes into the next bucket.
- `t=210`: the sliding window has two closed buckets and publishes their sum, `1 + 2 + 3 + 4 = 10`. From then on
  each closed bucket drops the oldest one: `12`, then `5`.
- `t=430`: the bucket from 300 to 400 ms held nothing. The tumbling window publishes an empty list.
- `t=530` and `t=640`: buffered events roll the windows in the same way.

### Count window

`slidingAggregateByCount(aggregateFunction, size)` aggregates the last `size` values. It publishes only while it
holds `size` values: nothing before it first fills, and nothing after a reset until it is full again. A publish
trigger while it is not full publishes nothing.

```java
import com.telamin.fluxtion.FluxtionInterpreter;
import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Aggregates;

/** A sum over the last 3 values. It publishes only while it holds 3 values. */
public class CountWindow {

    public static void graph(EventProcessorConfig config) {
        DataFlowBuilder.subscribe(Integer.class)
                .slidingAggregateByCount(Aggregates.intSumFactory(), 3)
                .resetTrigger(DataFlowBuilder.subscribeToSignal("reset"))
                .publishTrigger(DataFlowBuilder.subscribeToSignal("publish"))
                .sink("sum");
    }

    public static void run(DataFlow processor) {
        processor.init();
        processor.addSink("sum", sum -> System.out.println("  sum " + sum));
        for (Object event : new Object[]{1, 2, 3, 4, "publish", "reset", "publish", 10, 20, 30}) {
            System.out.println("-- " + event);
            if (event instanceof String signal) {
                processor.publishSignal(signal);
            } else {
                processor.onEvent(event);
            }
        }
    }

    public static void main(String[] args) {
        run(FluxtionInterpreter.interpret(CountWindow::graph));
    }
}
```

```console
-- 1
-- 2
-- 3
  sum 6
-- 4
  sum 9
-- publish
  sum 9
-- reset
-- publish
-- 10
-- 20
-- 30
  sum 60
```

- `1` and `2` publish nothing: the window is not full.
- `publish` publishes the full window again, `9`.
- `reset` empties the window and publishes nothing. So does `publish` straight after it, and so do `10` and `20`.
  `30` fills it again: `60`.

### Order of values in a sliding window

A sliding window combines its values oldest first, in the order they arrived. This matters for aggregates that
depend on order, such as a list.

```java
import com.telamin.fluxtion.FluxtionInterpreter;
import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Collectors;

/** A list of the last 3 values, oldest first. */
public class WindowOrder {

    public static void graph(EventProcessorConfig config) {
        DataFlowBuilder.subscribe(Integer.class)
                .slidingAggregateByCount(Collectors.listFactory(), 3)
                .sink("last3");
    }

    public static void run(DataFlow processor) {
        processor.init();
        processor.addSink("last3", list -> System.out.println("last3 " + list));
        for (int i = 1; i <= 5; i++) {
            processor.onEvent(i);
        }
    }

    public static void main(String[] args) {
        run(FluxtionInterpreter.interpret(WindowOrder::graph));
    }
}
```

```console
last3 [1, 2, 3]
last3 [2, 3, 4]
last3 [3, 4, 5]
```

### Buckets with no values

In a sliding time window, a bucket in which no value arrived takes no part in the result. Minimum, maximum and latest
value are those of the values that did arrive. When no bucket holds a value, an int window reports `0`.

The window below has three buckets of 100 ms.

```java
import com.telamin.fluxtion.FluxtionInterpreter;
import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Aggregates;

import java.util.concurrent.atomic.AtomicLong;

/** The maximum over three 100 ms buckets. Buckets in which no value arrived take no part. */
public class QuietBuckets {

    public static void graph(EventProcessorConfig config) {
        DataFlowBuilder.subscribe(Integer.class)
                .slidingAggregate(Aggregates.intMaxFactory(), 100, 3)
                .sink("max");
    }

    public static void run(DataFlow processor) {
        AtomicLong time = new AtomicLong(0);
        processor.init();
        processor.setClockStrategy(time::get);
        processor.addSink("max", max -> System.out.println("  max " + max));
        Object[][] script = {{10, -5}, {120, "tick"}, {220, "tick"}, {320, "tick"}, {420, "tick"}, {520, "tick"}};
        for (Object[] step : script) {
            time.set((Integer) step[0]);
            System.out.println("-- t=" + step[0] + " " + step[1]);
            processor.onEvent(step[1]);
        }
    }

    public static void main(String[] args) {
        run(FluxtionInterpreter.interpret(QuietBuckets::graph));
    }
}
```

```console
-- t=10 -5
-- t=120 tick
-- t=220 tick
-- t=320 tick
  max -5
-- t=420 tick
  max 0
-- t=520 tick
  max 0
```

- The window first publishes at `t=320`, once its three buckets have closed: the maximum is `-5`, from the one
  bucket that holds a value.
- From `t=420` the bucket holding `-5` has left the window. No bucket holds a value, so the int window reports `0`.

### Long pauses

After a pause of any length, a time window holds only the values that arrived within its span.

```java
import com.telamin.fluxtion.FluxtionInterpreter;
import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Aggregates;

import java.util.concurrent.atomic.AtomicLong;

/** A sum over three 1 ms buckets, then a pause of 30 days. */
public class ClockGap {

    public static void graph(EventProcessorConfig config) {
        DataFlowBuilder.subscribe(Integer.class)
                .slidingAggregate(Aggregates.intSumFactory(), 1, 3)
                .sink("sum");
    }

    public static void run(DataFlow processor) {
        AtomicLong time = new AtomicLong(0);
        processor.init();
        processor.setClockStrategy(time::get);
        processor.addSink("sum", sum -> System.out.println("  sum " + sum));
        long thirtyDays = 30L * 24 * 60 * 60 * 1000;
        long[] times = {1, 2, 3, 4, 4 + thirtyDays, 5 + thirtyDays};
        Object[] events = {5, 5, 5, "tick", "tick", "tick"};
        for (int i = 0; i < times.length; i++) {
            time.set(times[i]);
            System.out.println("-- t=" + times[i] + " " + events[i]);
            processor.onEvent(events[i]);
        }
    }

    public static void main(String[] args) {
        run(FluxtionInterpreter.interpret(ClockGap::graph));
    }
}
```

```console
-- t=1 5
-- t=2 5
-- t=3 5
  sum 10
-- t=4 tick
  sum 15
-- t=2592000004 tick
  sum 0
-- t=2592000005 tick
  sum 0
```

- At `t=3` three 1 ms buckets have closed, `0-1`, `1-2` and `2-3`, and the two that hold a value give `10`.
  At `t=4` the window is `1-4`: `15`.
- After 30 days every bucket in the window is empty: `0`.

### Edge cases

- **A bucket size of 0** is refused when the processor is built, in every form.
- **Publish and reset on one signal.** A window given the same signal as its publish trigger and its reset trigger
  publishes first, then starts again from empty. See [Trigger control](trigger-control.md).
