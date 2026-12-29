# Use windows and clocks

<p class="lead">Choose what fills a window and what makes it publish. Control the clock when you test it.</p>

| Window | Contents | Publication |
|---|---|---|
| Tumbling time | One fixed time bucket | The last closed bucket when delivered work observes expiry |
| Sliding time | A fixed number of time buckets | Once all buckets have closed, then on each bucket close |
| Sliding count | The latest N values | On each input once N values are present |
| Trigger-controlled aggregate | Values since reset | According to explicit update, publish and reset signals |

## Time advances when work is delivered

There is no window timer thread inside the graph. Its `FixedRateTrigger` has an `@OnEventHandler` for `Object`, so it receives a string `"tick"` or any other delivered event and checks the processor's clock. That input is not an unknown event under [R2](../rules/index.md#r2).

**A quiet feed can lose a tumbling result.** If the next event arrives two or more periods later, the window publishes the last closed, empty bucket; values from the earlier bucket are never published. Deliver a tick at least once per period on the processor's owning thread. Host delays can still miss a boundary: this is not a timer or delivery guarantee.

Windows roll as buffered events arrive, and publish at `triggerCalculation()`. If a batch crosses several boundaries, only the last closed window is published. A value arriving in the cycle that closes a bucket belongs to the next bucket.

Use `setClockStrategy` **after each `init()`**: initialisation restores the wall clock. The builder's `build()` initialises for you. Ordinary time windows read that processor clock, not the event's timestamp. `groupByTumblingEventTime` is the event-time alternative; `Event.getEventTime()` defaults to `-1` unless an event supplies a value. Application code that reads another clock still owns that choice.

### Schedule a host tick

For a 250 ms window, this host fragment schedules a tick every 100 ms. `processor` is an already generated and initialised processor; its graph includes the window. Use the same executor for business events so calls stay serial.

```java
ScheduledExecutorService owner = Executors.newSingleThreadScheduledExecutor();
ScheduledFuture<?> ticks = owner.scheduleAtFixedRate(
        () -> processor.onEvent(new Object()), 100, 100, TimeUnit.MILLISECONDS);
```

Submit business inputs with `owner.execute(() -> processor.onEvent(trade))`. Import these scheduling types from `java.util.concurrent`. On shutdown, cancel the tick, arrange `stop()` and `tearDown()` on the owning thread, then shut down the executor and wait for it to finish. Handle delivery failures according to the host's policy: an exception escaping a scheduled task stops that task's future executions. This is a scheduling fragment, not a measured timing guarantee.

## A deterministic window example

The published `TimeWindows` example supplies times explicitly. At 110 ms the tumbling bucket publishes `[1, 2]`. At 210 ms the two-bucket sliding sum first publishes `10`; after another bucket closes it is `12`. The empty 300–400 ms tumbling bucket publishes an empty list. These are the source's recorded expectations, not measurements of timer accuracy.

??? info "Open the published TimeWindows source"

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

## Empty, reset and late observations

Count windows publish nothing before filling, or after reset until they fill again. A publish signal does not make a partially filled count window publish. Sliding windows combine values oldest first; empty time buckets contribute no values. With no values, an int aggregate window reports zero. A long gap expires values outside the window's span; it does not recreate events that never arrived. A zero bucket size is rejected at build time.

For simultaneous publish and reset, and reset's effect on the time grid, use [trigger controls](trigger-controls.md). Do not infer wall-clock deadlines or out-of-order event-time correction from these APIs.

## Grouped windows

`groupByTumbling` sums or otherwise aggregates separately for each key in a time bucket. [The complete `TumblingGroupBySample`](groups.md#sum-each-key-over-a-time-window) uses 250 ms buckets; use `5_000` for five seconds. `groupByTumblingEventTime` is the event-time variant; `groupBySliding` provides grouped sliding windows.

The checked example advances an `AtomicLong` clock, delivers an `Object` tick to roll the prior bucket, and then delivers the trade:

<!-- checked:tumbling-clock -->

Tumbling grouped windows publish only keys present in the closed bucket. Sliding grouped windows publish after all their buckets have closed and then each bucket close. The [catalogue](../test/examples.md) has tumbling, sliding and compound-key examples. [Group and aggregate](groups.md) owns keys and joins; window boundaries work as described here.
