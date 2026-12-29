/*
 * SPDX-File Copyright: © 2025.  Gregory Higgins
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.telamin.fluxtion.example.reference.groupby;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupBy;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByKey;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Aggregates;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.*;

// docs:start example-tumbling-group-by-sample
public class TumblingGroupBySample {
    public record Trade(String symbol, String client, int amountTraded) {}

    public static void main(String[] args) {
        String example = args.length == 0 ? "symbol" : args[0];
        if (example.equals("five-second")) { fiveSecondWindow(); return; }
        DataFlow processor;
        if (example.equals("compound")) {
            processor = DataFlowBuilder.subscribe(Trade.class)
                    .groupByTumbling(GroupByKey.build(Trade::client, Trade::symbol),
                            Trade::amountTraded, Aggregates.intSumFactory(), 250)
                    .map(TumblingGroupBySample::formatCompound).console("volume:{}").build();
        } else if (example.equals("symbol")) {
            processor = DataFlowBuilder.subscribe(Trade.class)
                    .groupByTumbling(Trade::symbol, Trade::amountTraded, Aggregates.intSumFactory(), 250)
                    .map(group -> new TreeMap<>(group.toMap())).console("volume:{}").build();
        } else { throw new IllegalArgumentException("Use symbol, compound or five-second"); }
        AtomicLong clock = new AtomicLong();
        processor.setClockStrategy(clock::get);
        Trade[] trades = {new Trade("DEMO_A", "A", 10), new Trade("DEMO_A", "B", 20),
                new Trade("DEMO_B", "A", 30), new Trade("DEMO_A", "A", 40)};
        for (int i = 0; i < trades.length; i++) {
            clock.set(i * 250L);
            processor.onEvent(new Object());
            processor.onEvent(trades[i]);
        }
        clock.set(1000);
        processor.onEvent(new Object());
        processor.tearDown();
    }

    // docs:start example-five-second-group-window
    private static void fiveSecondWindow() {
        DataFlow processor = DataFlowBuilder.subscribe(Trade.class)
                .groupByTumbling(Trade::symbol, Trade::amountTraded, Aggregates.intSumFactory(), 5_000)
                .map(group -> new TreeMap<>(group.toMap())).console("volume:{}").build();
        AtomicLong clock = new AtomicLong();
        processor.setClockStrategy(clock::get);
        try {
            // Finish inputs before handing the processor to the scheduler: no concurrent calls.
            processor.onEvent(new Trade("DEMO_A", "A", 10));
            processor.onEvent(new Trade("DEMO_A", "B", 20));
            processor.onEvent(new Trade("DEMO_B", "A", 7));
            try (var scheduler = Executors.newSingleThreadScheduledExecutor()) {
                scheduler.schedule(() -> {
                    clock.set(5_000); // Explicit event time, independent of scheduling jitter.
                    processor.onEvent(new Object()); // An input cycle observes the new time.
                }, 5, TimeUnit.SECONDS).get(15, TimeUnit.SECONDS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("window interrupted", e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("window tick failed", e);
        } finally { processor.tearDown(); }
    }
    // docs:end example-five-second-group-window

    private static TreeMap<String, Integer> formatCompound(GroupBy<GroupByKey<Trade>, Integer> group) {
        TreeMap<String, Integer> result = new TreeMap<>();
        group.toMap().forEach((key, value) -> result.put(key.getKey(), value));
        return result;
    }
}
// docs:end example-tumbling-group-by-sample
