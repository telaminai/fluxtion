/*
 * SPDX-File Copyright: © 2025.  Gregory Higgins
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.telamin.fluxtion.example.reference.windowing;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Aggregates;
import java.util.concurrent.atomic.AtomicLong;

/** Fixed inputs and a synthetic clock keep the window boundaries reproducible. */
// docs:start example-sliding-window-sample
public class SlidingWindowSample {
    public record CarTracker(String id, double speed) {}
    public static void main(String[] args) {
        String example = args.length == 0 ? "sum" : args[0];
        DataFlow processor;
        int period;
        int count;
        if (example.equals("sum")) {
            processor = DataFlowBuilder.subscribe(Integer.class)
                    .slidingAggregate(Aggregates.intSumFactory(), 300, 4)
                    .console("sliding sum:{}").build();
            period = 300;
            count = 4;
        } else if (example.equals("average")) {
            processor = DataFlowBuilder.subscribe(CarTracker::speed)
                    .slidingAggregate(Aggregates.doubleAverageFactory(), 200, 5)
                    .map(value -> "average speed: " + value.intValue() + " km/h")
                    .sink("average car speed").build();
            processor.addSink("average car speed", System.out::println);
            period = 200;
            count = 5;
        } else { throw new IllegalArgumentException("Use sum or average"); }
        AtomicLong clock = new AtomicLong();
        processor.setClockStrategy(clock::get);
        for (int i = 0; i < count; i++) {
            clock.set((long)i * period);
            processor.onEvent(new Object()); // close the previous bucket before adding new data
            if (example.equals("sum")) processor.onEvent((i + 1) * 10);
            else processor.onEvent(new CarTracker("DEMO", (i + 1) * 10.0));
        }
        clock.set((long)count * period);
        processor.onEvent(new Object()); // first complete window
        clock.addAndGet(period);
        processor.onEvent(new Object()); // first bucket expires; no new input
        processor.tearDown();
    }
}
// docs:end example-sliding-window-sample
