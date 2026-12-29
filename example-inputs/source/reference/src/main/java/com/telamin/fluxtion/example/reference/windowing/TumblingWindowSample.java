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
// docs:start example-tumbling-window-sample
public class TumblingWindowSample {
    public static void main(String[] args) {
        DataFlow processor = DataFlowBuilder.subscribe(Integer.class)
                .tumblingAggregate(Aggregates.intSumFactory(), 300)
                .console("tumbling sum:{}").build();
        AtomicLong clock = new AtomicLong();
        processor.setClockStrategy(clock::get);
        for (int i = 1; i <= 4; i++) {
            processor.onEvent(i * 10);
            clock.set(i * 300L);
            processor.onEvent(new Object());
        }
        processor.tearDown();
    }
}
// docs:end example-tumbling-window-sample
