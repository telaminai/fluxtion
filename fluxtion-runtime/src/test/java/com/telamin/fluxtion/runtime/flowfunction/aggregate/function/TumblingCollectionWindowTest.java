/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.aggregate.function;

import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.AggregateFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Collectors;
import com.telamin.fluxtion.runtime.time.Clock;
import com.telamin.fluxtion.runtime.time.ClockStrategy;
import com.telamin.fluxtion.runtime.time.FixedRateTrigger;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

/**
 * A tumbling window over a collection publishes the content of the window that closed, and the object it published
 * at a roll stays unchanged until the window's next roll publication. An aggregate whose result is not its own
 * container keeps one instance for every window, so state it carries across {@code reset()} reaches the next window.
 *
 * <p>Each cycle runs as a generated graph runs it: the roll, when the clock has passed the window's edge, then the
 * input, then {@code triggered()}. A cycle that publishes nothing reads {@code ·}.
 */
public class TumblingCollectionWindowTest {

    static final class Source<T> implements FlowFunction<T> {
        T value;
        @Override public T get() { return value; }
        @Override public void parallel() { }
        @Override public boolean parallelCandidate() { return false; }
    }

    private final long[] now = {0};
    private Source<Integer> source;
    private TumblingWindow<Integer, List<Integer>, Source<Integer>, AggregateToListFlowFunction<Integer>> window;
    private final List<List<Integer>> publishedObjects = new ArrayList<>();

    @Before
    public void setUp() {
        source = new Source<>();
        window = new TumblingWindow<>(source, Collectors.listFactory(), 100);
        Clock clock = new Clock();
        clock.init();
        clock.setClockStrategy(new ClockStrategy.ClockStrategyEvent(() -> now[0]));
        window.rollTrigger = new FixedRateTrigger(clock, 100);
        window.rollTrigger.init();
    }

    /** One cycle at time {@code t}; {@code input} null means the cycle carries no input, {@code reset} a reset trigger. */
    private String cycle(long t, Integer input, boolean reset) {
        now[0] = t;
        boolean rolled = window.rollTrigger.hasExpired(new Object());
        if (rolled) {
            window.timeTriggerFired(window.rollTrigger);
        }
        if (input != null) {
            source.value = input;
            window.inputUpdated(source);
        }
        if (reset) {
            window.resetTriggerNodeUpdated(new Object());
        }
        if (window.triggered()) {
            publishedObjects.add(window.get());
            return String.valueOf(window.get());
        }
        return "·";
    }

    private String cycle(long t, Integer input) {
        return cycle(t, input, false);
    }

    @Test
    public void aRollCarriedByAnInputPublishesTheWindowThatClosed() {
        List<String> out = new ArrayList<>();
        out.add(cycle(10, 1));
        out.add(cycle(20, 2));
        out.add(cycle(120, 3));
        out.add(cycle(130, 4));
        out.add(cycle(250, 5));
        assertEquals(Arrays.asList("·", "·", "[1, 2]", "·", "[3, 4]"), out);
    }

    @Test
    public void aRollWithoutInputPublishesTheWindowThatClosed() {
        List<String> out = new ArrayList<>();
        out.add(cycle(10, 1));
        out.add(cycle(20, 2));
        out.add(cycle(120, null));
        out.add(cycle(130, 3));
        out.add(cycle(220, null));
        assertEquals(Arrays.asList("·", "·", "[1, 2]", "·", "[3]"), out);
    }

    @Test
    public void aGapOfTwoPeriodsPublishesAnEmptyWindowThenTheNextOne() {
        List<String> out = new ArrayList<>();
        out.add(cycle(10, 1));
        out.add(cycle(20, 2));
        out.add(cycle(110, null));
        out.add(cycle(330, 3));
        out.add(cycle(340, 4));
        out.add(cycle(420, null));
        assertEquals(Arrays.asList("·", "·", "[1, 2]", "[]", "·", "[3, 4]"), out);
    }

    @Test
    public void thePublishedObjectIsUnchangedUntilTheNextRoll() {
        cycle(10, 1);
        cycle(20, 2);
        cycle(120, 3);
        List<Integer> kept = publishedObjects.get(0);
        cycle(130, 4);
        cycle(140, 5);
        assertEquals(Arrays.asList(1, 2), kept);
        cycle(220, null);
        assertEquals(Arrays.asList(3, 4, 5), publishedObjects.get(1));
    }

    @Test
    public void aResetTriggerEmptiesTheOpenWindow() {
        List<String> out = new ArrayList<>();
        out.add(cycle(10, 1));
        out.add(cycle(120, 2));
        out.add(cycle(130, 3, true));
        out.add(cycle(240, null));
        assertEquals(Arrays.asList("·", "[1]", "·", "[]"), out);
    }
    @Test
    public void aTopNWindowPublishesTheWindowThatClosed() {
        Source<Integer> input = new Source<>();
        TumblingWindow<Integer, List<Integer>, Source<Integer>, RankedTopNFlowFunction<Integer>> topTwo =
                new TumblingWindow<>(input, RankedTopNFlowFunction.topN(Integer::intValue, 2), 100);
        Clock clock = new Clock();
        clock.init();
        clock.setClockStrategy(new ClockStrategy.ClockStrategyEvent(() -> now[0]));
        topTwo.rollTrigger = new FixedRateTrigger(clock, 100);
        topTwo.rollTrigger.init();
        List<String> out = new ArrayList<>();
        long[][] script = {{10, 1}, {20, 5}, {30, 3}, {120, 2}, {130, 4}, {220, 9}};
        for (long[] step : script) {
            now[0] = step[0];
            if (topTwo.rollTrigger.hasExpired(new Object())) {
                topTwo.timeTriggerFired(topTwo.rollTrigger);
            }
            input.value = (int) step[1];
            topTwo.inputUpdated(input);
            out.add(topTwo.triggered() ? String.valueOf(topTwo.get()) : "·");
        }
        assertEquals(Arrays.asList("·", "·", "·", "[5, 3]", "·", "[4, 2]"), out);
    }

    /** An aggregate that opens each window at the previous window's close, a state it keeps across reset(). */
    static final class OpenAtLastClose implements AggregateFlowFunction<Integer, String, OpenAtLastClose> {
        Integer open;
        Integer last;
        int windows;

        @Override public String aggregate(Integer input) {
            if (open == null) {
                open = input;
            }
            last = input;
            return get();
        }

        @Override public String get() { return "w" + windows + ":" + open + "->" + last; }

        @Override public String reset() {
            windows++;
            open = last;
            return get();
        }

        @Override public boolean deductSupported() { return false; }
    }

    static OpenAtLastClose openAtLastClose() {
        return new OpenAtLastClose();
    }

    @Test
    public void anAggregateKeepingStateAcrossResetCarriesItToTheNextWindow() {
        Source<Integer> input = new Source<>();
        TumblingWindow<Integer, String, Source<Integer>, OpenAtLastClose> carried =
                new TumblingWindow<>(input, TumblingCollectionWindowTest::openAtLastClose, 100);
        Clock clock = new Clock();
        clock.init();
        clock.setClockStrategy(new ClockStrategy.ClockStrategyEvent(() -> now[0]));
        carried.rollTrigger = new FixedRateTrigger(clock, 100);
        carried.rollTrigger.init();
        List<String> out = new ArrayList<>();
        long[][] script = {{10, 1}, {20, 2}, {120, 3}, {130, 4}, {250, 5}, {480, -1}, {490, 6}, {520, -1}};
        for (long[] step : script) {
            now[0] = step[0];
            if (carried.rollTrigger.hasExpired(new Object())) {
                carried.timeTriggerFired(carried.rollTrigger);
            }
            if (step[1] >= 0) {
                input.value = (int) step[1];
                carried.inputUpdated(input);
            }
            out.add(carried.triggered() ? carried.get() : "·");
        }
        assertEquals(Arrays.asList("·", "·", "w0:1->2", "·", "w1:2->4", "w3:5->5", "·", "w3:5->6"), out);
    }
}
