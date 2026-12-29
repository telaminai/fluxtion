/*
 * SPDX-File Copyright: © 2025.  Gregory Higgins
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.telamin.fluxtion.example.tutorial;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupBy;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Aggregates;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicLong;

// docs:start example-tutorial-part2
public class TutorialPart2 {
    public record Tick(String symbol, double price) {}
    public record CarTracker(String make, double speed) {}

    public static void main(String[] args) {
        String example = args.length == 0 ? "alerts" : args[0];
        DataFlow flow;
        if (example.equals("average")) {
            flow = DataFlowBuilder.subscribe(CarTracker.class)
                    .groupBySliding(CarTracker::make, CarTracker::speed,
                            Aggregates.doubleAverageFactory(), 500, 4)
                    .mapValues(value -> "avgSpeed-" + value.intValue() + " km/h")
                    .map(GroupBy::toMap).sink("average car speed").build();
            flow.addSink("average car speed", (Map<String, String> values) ->
                    System.out.println("speed=" + new TreeMap<>(values)));
        } else if (example.equals("alerts")) {
            var averages = DataFlowBuilder.subscribe(Tick.class)
                    .groupBySliding(Tick::symbol, Tick::price, Aggregates.doubleAverageFactory(), 500, 4)
                    .mapValues(avg -> Math.round(avg * 100.0) / 100.0);
            averages.map(GroupBy::toMap).sink("avgBySymbol");
            flow = averages.mapValues(avg -> avg > 150 ? "ALERT: avg>150" : null)
                    .filterValues(message -> message != null)
                    .map(GroupBy::toMap).sink("alerts").build();
            flow.addSink("avgBySymbol", (Map<String, Double> values) ->
                    System.out.println("avg=" + new TreeMap<>(values)));
            flow.addSink("alerts", (Map<String, String> values) ->
                    System.out.println("alerts=" + new TreeMap<>(values)));
        } else { throw new IllegalArgumentException("Use alerts or average"); }
        AtomicLong clock = new AtomicLong();
        flow.setClockStrategy(clock::get);
        String[] keys = {"DEMO_A", "DEMO_B", "DEMO_A", "DEMO_B"};
        double[] prices = {140, 180, 160, 160}; // A=150 (no alert), B=170 (alert)
        for (int i = 0; i < prices.length; i++) {
            clock.set(i * 500L);
            flow.onEvent(new Object());
            if (example.equals("average")) flow.onEvent(new CarTracker(keys[i], prices[i]));
            else flow.onEvent(new Tick(keys[i], prices[i]));
        }
        clock.set(2000);
        flow.onEvent(new Object());
        clock.set(2500); // A's 140 expires: its average becomes 160 and now alerts
        flow.onEvent(new Object());
        flow.tearDown();
    }
}
// docs:end example-tutorial-part2
