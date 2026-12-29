/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.aggregate.function;

import com.telamin.fluxtion.runtime.event.Event;
import com.telamin.fluxtion.runtime.flowfunction.DoubleFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.IntFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.LongFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.FixSizedSlidingWindow.FixSizedSlidingDoubleWindow;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.FixSizedSlidingWindow.FixSizedSlidingIntWindow;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.FixSizedSlidingWindow.FixSizedSlidingLongWindow;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.TimedSlidingWindow.TimedSlidingWindowDoubleStream;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.TimedSlidingWindow.TimedSlidingWindowIntStream;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.TimedSlidingWindow.TimedSlidingWindowLongStream;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.TumblingWindow.TumblingIntWindowStream;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.DoubleSumFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.IntSumFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.LongSumFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByTimedSlidingWindow;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByTumblingEventTimeWindow;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByTumblingWindow;
import com.telamin.fluxtion.runtime.time.Clock;
import com.telamin.fluxtion.runtime.time.ClockStrategy;
import com.telamin.fluxtion.runtime.time.FixedRateTrigger;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * A publish-override request made in a cycle is never cancelled by another part of the same cycle. A window
 * configured with {@code publishTriggerOverride} used to <em>assign</em> the shared request flag when it filled or
 * rolled, so an override that arrived earlier in the cycle than the window's own fill or roll was lost; the same
 * request arriving later in the cycle published. Every case runs the cycle in both callback orders, and a guard
 * checks that the fill or roll alone still publishes nothing while the override is configured.
 */
public class PublishOverrideSameCycleTest {

    /** One window prepared so that its next {@code event} fills or rolls it. */
    interface Case {
        void override();

        void event();

        boolean trigger();
    }

    static final class Source<T> implements FlowFunction<T> {
        T value;
        @Override public T get() { return value; }
        @Override public void parallel() { }
        @Override public boolean parallelCandidate() { return false; }
    }

    static final class IntSource implements IntFlowFunction {
        int value;
        @Override public int getAsInt() { return value; }
        @Override public Integer get() { return value; }
        @Override public boolean hasChanged() { return true; }
        @Override public void parallel() { }
        @Override public boolean parallelCandidate() { return false; }
    }

    static final class LongSource implements LongFlowFunction {
        long value;
        @Override public long getAsLong() { return value; }
        @Override public Long get() { return value; }
        @Override public boolean hasChanged() { return true; }
        @Override public void parallel() { }
        @Override public boolean parallelCandidate() { return false; }
    }

    static final class DoubleSource implements DoubleFlowFunction {
        double value;
        @Override public double getAsDouble() { return value; }
        @Override public Double get() { return value; }
        @Override public boolean hasChanged() { return true; }
        @Override public void parallel() { }
        @Override public boolean parallelCandidate() { return false; }
    }

    public static final class Tick {
        final String key;
        final int value;

        Tick(String key, int value) {
            this.key = key;
            this.value = value;
        }

        public String key() { return key; }

        public int value() { return value; }
    }

    static final class TimedEvent implements Event {
        final long time;

        TimedEvent(long time) {
            this.time = time;
        }

        @Override
        public long getEventTime() {
            return time;
        }
    }

    private static Clock dataDrivenClock(long[] now) {
        Clock clock = new Clock();
        clock.init();
        clock.setClockStrategy(new ClockStrategy.ClockStrategyEvent(() -> now[0]));
        return clock;
    }

    /** Runs both callback orders and the guard for one window, on fresh instances. */
    private static void check(String name, Supplier<Case> window, List<String> failures) {
        Case overrideFirst = window.get();
        overrideFirst.override();
        overrideFirst.event();
        if (!overrideFirst.trigger()) {
            failures.add(name + ": override, then the window fills or rolls, published nothing");
        }
        Case overrideLast = window.get();
        overrideLast.event();
        overrideLast.override();
        if (!overrideLast.trigger()) {
            failures.add(name + ": the window fills or rolls, then override, published nothing");
        }
        Case noOverride = window.get();
        noOverride.event();
        if (noOverride.trigger()) {
            failures.add(name + ": a fill or roll without the override published");
        }
    }

    private static void assertNoFailures(List<String> failures) {
        if (!failures.isEmpty()) {
            fail(failures.size() + " failed:\n  " + String.join("\n  ", failures));
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Count windows: the third input fills a window of 2 for the second time
    // ---------------------------------------------------------------------------------------------

    @Test
    public void countWindows() {
        List<String> failures = new ArrayList<>();
        check("count object", () -> {
            Source<Integer> s = new Source<>();
            FixSizedSlidingWindow<Integer, List<Integer>, Source<Integer>, AggregateToListFlowFunction<Integer>> w =
                    new FixSizedSlidingWindow<Integer, List<Integer>, Source<Integer>, AggregateToListFlowFunction<Integer>>(
                            s, AggregateToListFlowFunction::new, 2) {{
                        overridePublishTrigger = true;
                    }};
            for (int i = 1; i <= 2; i++) {
                s.value = i;
                w.inputUpdated(s);
                assertFalse("count object: input published with the override configured", w.triggered());
            }
            return countCase(w, () -> {
                s.value = 3;
                w.inputUpdated(s);
            });
        }, failures);
        check("count int", () -> {
            IntSource s = new IntSource();
            FixSizedSlidingIntWindow<IntSumFlowFunction> w =
                    new FixSizedSlidingIntWindow<IntSumFlowFunction>(s, IntSumFlowFunction::new, 2) {{
                        overridePublishTrigger = true;
                    }};
            for (int i = 1; i <= 2; i++) {
                s.value = i;
                w.inputUpdated(s);
                w.triggered();
            }
            return countCase(w, () -> {
                s.value = 3;
                w.inputUpdated(s);
            });
        }, failures);
        check("count long", () -> {
            LongSource s = new LongSource();
            FixSizedSlidingLongWindow<LongSumFlowFunction> w =
                    new FixSizedSlidingLongWindow<LongSumFlowFunction>(s, LongSumFlowFunction::new, 2) {{
                        overridePublishTrigger = true;
                    }};
            for (int i = 1; i <= 2; i++) {
                s.value = i;
                w.inputUpdated(s);
                w.triggered();
            }
            return countCase(w, () -> {
                s.value = 3;
                w.inputUpdated(s);
            });
        }, failures);
        check("count double", () -> {
            DoubleSource s = new DoubleSource();
            FixSizedSlidingDoubleWindow<DoubleSumFlowFunction> w =
                    new FixSizedSlidingDoubleWindow<DoubleSumFlowFunction>(s, DoubleSumFlowFunction::new, 2) {{
                        overridePublishTrigger = true;
                    }};
            for (int i = 1; i <= 2; i++) {
                s.value = i;
                w.inputUpdated(s);
                w.triggered();
            }
            return countCase(w, () -> {
                s.value = 3;
                w.inputUpdated(s);
            });
        }, failures);
        assertNoFailures(failures);
    }

    private static Case countCase(FixSizedSlidingWindow<?, ?, ?, ?> w, Runnable event) {
        return new Case() {
            @Override public void override() { w.publishTriggerOverrideNodeUpdated(new Object()); }
            @Override public void event() { event.run(); }
            @Override public boolean trigger() { return w.triggered(); }
        };
    }

    // ---------------------------------------------------------------------------------------------
    // Timed sliding windows: 2 buckets of 10 ms, already full; the next roll publishes
    // ---------------------------------------------------------------------------------------------

    @Test
    public void timedSlidingWindows() {
        List<String> failures = new ArrayList<>();
        check("timed object", () -> {
            long[] now = {0};
            Clock clock = dataDrivenClock(now);
            Source<Integer> s = new Source<>();
            TimedSlidingWindow<Integer, List<Integer>, Source<Integer>, AggregateToListFlowFunction<Integer>> w =
                    new TimedSlidingWindow<Integer, List<Integer>, Source<Integer>, AggregateToListFlowFunction<Integer>>(
                            s, AggregateToListFlowFunction::new, 2) {{
                        overridePublishTrigger = true;
                    }};
            w.rollTrigger = new FixedRateTrigger(clock, 10);
            w.rollTrigger.init();
            Runnable input = () -> {
                s.value = 1;
                w.inputUpdated(s);
            };
            Runnable roll = () -> {
                now[0] += 10;
                w.rollTrigger.hasExpired(new Object());
                w.timeTriggerFired(w.rollTrigger);
            };
            return timedCase(w, input, roll);
        }, failures);
        check("timed int", () -> {
            long[] now = {0};
            Clock clock = dataDrivenClock(now);
            IntSource s = new IntSource();
            TimedSlidingWindowIntStream<IntSumFlowFunction> w =
                    new TimedSlidingWindowIntStream<IntSumFlowFunction>(s, IntSumFlowFunction::new, 2) {{
                        overridePublishTrigger = true;
                    }};
            w.rollTrigger = new FixedRateTrigger(clock, 10);
            w.rollTrigger.init();
            return timedCase(w, () -> {
                s.value = 1;
                w.inputUpdated(s);
            }, () -> {
                now[0] += 10;
                w.rollTrigger.hasExpired(new Object());
                w.timeTriggerFired(w.rollTrigger);
            });
        }, failures);
        check("timed long", () -> {
            long[] now = {0};
            Clock clock = dataDrivenClock(now);
            LongSource s = new LongSource();
            TimedSlidingWindowLongStream<LongSumFlowFunction> w =
                    new TimedSlidingWindowLongStream<LongSumFlowFunction>(s, LongSumFlowFunction::new, 2) {{
                        overridePublishTrigger = true;
                    }};
            w.rollTrigger = new FixedRateTrigger(clock, 10);
            w.rollTrigger.init();
            return timedCase(w, () -> {
                s.value = 1;
                w.inputUpdated(s);
            }, () -> {
                now[0] += 10;
                w.rollTrigger.hasExpired(new Object());
                w.timeTriggerFired(w.rollTrigger);
            });
        }, failures);
        check("timed double", () -> {
            long[] now = {0};
            Clock clock = dataDrivenClock(now);
            DoubleSource s = new DoubleSource();
            TimedSlidingWindowDoubleStream<DoubleSumFlowFunction> w =
                    new TimedSlidingWindowDoubleStream<DoubleSumFlowFunction>(s, DoubleSumFlowFunction::new, 2) {{
                        overridePublishTrigger = true;
                    }};
            w.rollTrigger = new FixedRateTrigger(clock, 10);
            w.rollTrigger.init();
            return timedCase(w, () -> {
                s.value = 1;
                w.inputUpdated(s);
            }, () -> {
                now[0] += 10;
                w.rollTrigger.hasExpired(new Object());
                w.timeTriggerFired(w.rollTrigger);
            });
        }, failures);
        check("grouped timed", () -> {
            long[] now = {0};
            Clock clock = dataDrivenClock(now);
            Source<Tick> s = new Source<>();
            GroupByTimedSlidingWindow<Tick, String, Integer, List<Integer>, Source<Tick>, AggregateToListFlowFunction<Integer>> w =
                    new GroupByTimedSlidingWindow<Tick, String, Integer, List<Integer>, Source<Tick>, AggregateToListFlowFunction<Integer>>(
                            s, AggregateToListFlowFunction::new, Tick::key, Tick::value, 10, 2) {{
                        overridePublishTrigger = true;
                    }};
            w.rollTrigger = new FixedRateTrigger(clock, 10);
            w.rollTrigger.init();
            Runnable input = () -> {
                s.value = new Tick("A", 1);
                w.inputUpdated(s);
            };
            Runnable roll = () -> {
                now[0] += 10;
                w.rollTrigger.hasExpired(new Object());
                w.timeTriggerFired(w.rollTrigger);
            };
            for (int i = 0; i < 3; i++) {
                input.run();
                roll.run();
                w.triggered();
            }
            input.run();
            return new Case() {
                @Override public void override() { w.publishTriggerOverrideNodeUpdated(new Object()); }
                @Override public void event() { roll.run(); }
                @Override public boolean trigger() { return w.triggered(); }
            };
        }, failures);
        assertNoFailures(failures);
    }

    /** Fills the window (three rolls with input), leaves an input pending, and makes the next roll the event. */
    private static Case timedCase(TimedSlidingWindow<?, ?, ?, ?> w, Runnable input, Runnable roll) {
        for (int i = 0; i < 3; i++) {
            input.run();
            roll.run();
            w.triggered();
        }
        input.run();
        return new Case() {
            @Override public void override() { w.publishTriggerOverrideNodeUpdated(new Object()); }
            @Override public void event() { roll.run(); }
            @Override public boolean trigger() { return w.triggered(); }
        };
    }

    // ---------------------------------------------------------------------------------------------
    // Tumbling windows: 10 ms; the roll closes a window holding one input
    // ---------------------------------------------------------------------------------------------

    @Test
    public void tumblingWindows() {
        List<String> failures = new ArrayList<>();
        check("tumbling object", () -> {
            long[] now = {0};
            Clock clock = dataDrivenClock(now);
            Source<Integer> s = new Source<>();
            TumblingWindow<Integer, List<Integer>, Source<Integer>, AggregateToListFlowFunction<Integer>> w =
                    new TumblingWindow<Integer, List<Integer>, Source<Integer>, AggregateToListFlowFunction<Integer>>(
                            s, AggregateToListFlowFunction::new) {{
                        overridePublishTrigger = true;
                    }};
            w.rollTrigger = new FixedRateTrigger(clock, 10);
            w.rollTrigger.init();
            s.value = 1;
            w.inputUpdated(s);
            w.triggered();
            return new Case() {
                @Override public void override() { w.publishTriggerOverrideNodeUpdated(new Object()); }
                @Override public void event() {
                    now[0] += 10;
                    w.rollTrigger.hasExpired(new Object());
                    w.timeTriggerFired(w.rollTrigger);
                }
                @Override public boolean trigger() { return w.triggered(); }
            };
        }, failures);
        check("tumbling int", () -> {
            long[] now = {0};
            Clock clock = dataDrivenClock(now);
            IntSource s = new IntSource();
            TumblingIntWindowStream<IntSumFlowFunction> w =
                    new TumblingIntWindowStream<IntSumFlowFunction>(s, IntSumFlowFunction::new) {{
                        overridePublishTrigger = true;
                    }};
            w.rollTrigger = new FixedRateTrigger(clock, 10);
            w.rollTrigger.init();
            s.value = 1;
            w.inputUpdated(s);
            w.triggered();
            return new Case() {
                @Override public void override() { w.publishTriggerOverrideNodeUpdated(new Object()); }
                @Override public void event() {
                    now[0] += 10;
                    w.rollTrigger.hasExpired(new Object());
                    w.timeTriggerFired(w.rollTrigger);
                }
                @Override public boolean trigger() { return w.triggered(); }
            };
        }, failures);
        check("grouped tumbling", () -> {
            long[] now = {0};
            Clock clock = dataDrivenClock(now);
            Source<Tick> s = new Source<>();
            GroupByTumblingWindow<Tick, String, Integer, List<Integer>, Source<Tick>, AggregateToListFlowFunction<Integer>> w =
                    new GroupByTumblingWindow<Tick, String, Integer, List<Integer>, Source<Tick>, AggregateToListFlowFunction<Integer>>(
                            s, AggregateToListFlowFunction::new, Tick::key, Tick::value, 10) {{
                        overridePublishTrigger = true;
                    }};
            w.rollTrigger = new FixedRateTrigger(clock, 10);
            w.rollTrigger.init();
            s.value = new Tick("A", 1);
            w.inputUpdated(s);
            w.triggered();
            return new Case() {
                @Override public void override() { w.publishTriggerOverrideNodeUpdated(new Object()); }
                @Override public void event() {
                    now[0] += 10;
                    w.rollTrigger.hasExpired(new Object());
                    w.timeTriggerFired(w.rollTrigger);
                }
                @Override public boolean trigger() { return w.triggered(); }
            };
        }, failures);
        assertNoFailures(failures);
    }

    // ---------------------------------------------------------------------------------------------
    // Event-time grouped tumbling window: every input assigned the flag, and a late input cleared it
    // ---------------------------------------------------------------------------------------------

    /**
     * Windows of 100 ms; an input at 10 primes the grid. The event is an input inside the open window (no roll),
     * then a late input. A guard checks that an input crossing the window edge still publishes on its own.
     */
    @Test
    public void eventTimeGroupedTumblingWindow() {
        List<String> failures = new ArrayList<>();
        check("event-time grouped, input inside the window", () -> eventTimeCase(40), failures);
        check("event-time grouped, late input", () -> eventTimeCase(-1), failures);
        assertNoFailures(failures);

        GroupByTumblingEventTimeWindow<Tick, String, Integer, List<Integer>, Source<Tick>, AggregateToListFlowFunction<Integer>> w =
                eventTimeWindow(false);
        Source<Tick> s = source(w);
        input(w, s, 10, 1);
        assertFalse(w.triggered());
        input(w, s, 120, 2);
        assertTrue("an input that crosses the window edge publishes the closed window", w.triggered());
    }

    private static GroupByTumblingEventTimeWindow<Tick, String, Integer, List<Integer>, Source<Tick>, AggregateToListFlowFunction<Integer>>
    eventTimeWindow(boolean override) {
        Source<Tick> s = new Source<>();
        GroupByTumblingEventTimeWindow<Tick, String, Integer, List<Integer>, Source<Tick>, AggregateToListFlowFunction<Integer>> w =
                new GroupByTumblingEventTimeWindow<Tick, String, Integer, List<Integer>, Source<Tick>, AggregateToListFlowFunction<Integer>>(
                        s, AggregateToListFlowFunction::new, Tick::key, Tick::value, 100) {{
                    overridePublishTrigger = override;
                }};
        w.clock = new Clock();
        w.clock.init();
        return w;
    }

    @SuppressWarnings("unchecked")
    private static Source<Tick> source(GroupByTumblingEventTimeWindow<Tick, ?, ?, ?, Source<Tick>, ?> w) {
        return w.getInputEventStream();
    }

    private static void input(GroupByTumblingEventTimeWindow<Tick, ?, ?, ?, Source<Tick>, ?> w, Source<Tick> s,
                              long time, int value) {
        w.clock.eventReceived(new TimedEvent(time));
        s.value = new Tick("A", value);
        w.inputUpdated(s);
    }

    /** @param time event time of the event's input; negative for a late input (before the open window) */
    private static Case eventTimeCase(long time) {
        GroupByTumblingEventTimeWindow<Tick, String, Integer, List<Integer>, Source<Tick>, AggregateToListFlowFunction<Integer>> w =
                eventTimeWindow(true);
        Source<Tick> s = source(w);
        input(w, s, 10, 1);
        w.triggered();
        input(w, s, 120, 2);
        w.triggered();
        return new Case() {
            @Override public void override() { w.publishTriggerOverrideNodeUpdated(new Object()); }
            @Override public void event() { input(w, s, time < 0 ? 50 : 100 + time, 3); }
            @Override public boolean trigger() { return w.triggered(); }
        };
    }
}
