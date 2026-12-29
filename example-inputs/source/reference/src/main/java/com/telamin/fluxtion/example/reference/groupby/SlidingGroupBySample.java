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

// docs:start example-sliding-group-by-sample
public class SlidingGroupBySample {
    public record Trade(String symbol, String client, int amountTraded) {}

    public static void main(String[] args) {
        String example = args.length == 0 ? "symbol" : args[0];
        DataFlow processor;
        if (example.equals("compound")) {
            processor = DataFlowBuilder.subscribe(Trade.class)
                    .groupBySliding(GroupByKey.build(Trade::client, Trade::symbol),
                            Trade::amountTraded, Aggregates.intSumFactory(), 250, 4)
                    .map(SlidingGroupBySample::formatCompound).console("volume:{}").build();
        } else if (example.equals("symbol")) {
            processor = DataFlowBuilder.subscribe(Trade.class)
                    .groupBySliding(Trade::symbol, Trade::amountTraded, Aggregates.intSumFactory(), 250, 4)
                    .map(group -> new TreeMap<>(group.toMap())).console("volume:{}").build();
        } else { throw new IllegalArgumentException("Use symbol or compound"); }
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
        clock.set(1250);
        processor.onEvent(new Object());
        processor.tearDown();
    }

    private static TreeMap<String, Integer> formatCompound(GroupBy<GroupByKey<Trade>, Integer> group) {
        TreeMap<String, Integer> result = new TreeMap<>();
        group.toMap().forEach((key, value) -> result.put(key.getKey(), value));
        return result;
    }
}
// docs:end example-sliding-group-by-sample
