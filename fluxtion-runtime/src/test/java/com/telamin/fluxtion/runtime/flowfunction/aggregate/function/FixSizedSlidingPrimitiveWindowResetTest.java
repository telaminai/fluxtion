/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.aggregate.function;

import com.telamin.fluxtion.runtime.flowfunction.DoubleFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.IntFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.LongFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.FixSizedSlidingWindow.FixSizedSlidingDoubleWindow;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.FixSizedSlidingWindow.FixSizedSlidingIntWindow;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.FixSizedSlidingWindow.FixSizedSlidingLongWindow;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.DoubleMaxFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.DoubleSumFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.IntMaxFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.IntSumFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.LongMaxFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.LongSumFlowFunction;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * A reset must clear a primitive ({@code int}, {@code double}, {@code long}) count window.
 *
 * <p>{@code FixSizedSlidingIntWindow}, {@code FixSizedSlidingDoubleWindow} and
 * {@code FixSizedSlidingLongWindow} aggregate into their own {@code primitiveSlidingFunction}, but each
 * {@code resetOperation()} cleared the inherited object {@code windowFunction}, which a primitive window
 * never fills. The reset therefore cleared nothing: in a window of 3, inputs 1, 2, 3, reset, 100 published
 * 105 (2 + 3 + 100), carrying values from before the reset into the result.
 *
 * <p>The oracle is deliberately independent of WHEN a window publishes after a reset: if it publishes
 * after {@code k} post-reset values, the value must be the aggregate of exactly those values (the last
 * {@code min(k, size)} of them), and once {@code k >= size} it must publish. Nothing from before a reset
 * may contribute. Pre-reset values are large (1000s) and post-reset values small, so a leak shows in a
 * sum (deducting) and in a max (non-deducting, recompute branch) alike.
 *
 * <p>Reset is driven exactly as the generated graph drives it: {@code resetTriggerNodeUpdated} followed by
 * {@code triggered()}. A cycle that fails after the reset callback is driven as the callback, then the processor's
 * discard of the failed cycle.
 */
public class FixSizedSlidingPrimitiveWindowResetTest {

    private static final int SIZE = 3;
    private static final long[] PRE = {1000, 1001, 1002, 1003};
    private static final long[] POST = {1, 2, 3, 4, 5, 6, 7};

    enum Agg { SUM, MAX }

    /** Uniform view over the three primitive windows so one oracle covers int, double and long. */
    interface PrimitiveWindow {
        void push(long value);

        void reset();

        /** The reset reaches the window, then the cycle fails before the window's trigger runs. */
        void resetThenFail();

        boolean triggered();

        long value();
    }

    static final class IntSource implements IntFlowFunction {
        int value;
        @Override public int getAsInt() { return value; }
        @Override public Integer get() { return value; }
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

    static final class LongSource implements LongFlowFunction {
        long value;
        @Override public long getAsLong() { return value; }
        @Override public Long get() { return value; }
        @Override public boolean hasChanged() { return true; }
        @Override public void parallel() { }
        @Override public boolean parallelCandidate() { return false; }
    }

    static PrimitiveWindow intWindow(Agg agg) {
        final IntSource source = new IntSource();
        final FixSizedSlidingIntWindow<?> window;
        if (agg == Agg.SUM) {
            window = new FixSizedSlidingIntWindow<IntSumFlowFunction>(source, IntSumFlowFunction::new, SIZE);
        } else {
            window = new FixSizedSlidingIntWindow<IntMaxFlowFunction>(source, IntMaxFlowFunction::new, SIZE);
        }
        final FailedCycles cycles = new FailedCycles();
        cycles.init(window);
        return new PrimitiveWindow() {
            public void push(long v) { source.value = (int) v; window.inputUpdated(source); }
            public void reset() { window.resetTriggerNodeUpdated(new Object()); window.triggered(); }
            public void resetThenFail() { window.resetTriggerNodeUpdated(new Object()); cycles.fail(); }
            public boolean triggered() { return window.triggered(); }
            public long value() { return window.getAsInt(); }
        };
    }

    static PrimitiveWindow doubleWindow(Agg agg) {
        final DoubleSource source = new DoubleSource();
        final FixSizedSlidingDoubleWindow<?> window;
        if (agg == Agg.SUM) {
            window = new FixSizedSlidingDoubleWindow<DoubleSumFlowFunction>(source, DoubleSumFlowFunction::new, SIZE);
        } else {
            window = new FixSizedSlidingDoubleWindow<DoubleMaxFlowFunction>(source, DoubleMaxFlowFunction::new, SIZE);
        }
        final FailedCycles cycles = new FailedCycles();
        cycles.init(window);
        return new PrimitiveWindow() {
            public void push(long v) { source.value = v; window.inputUpdated(source); }
            public void reset() { window.resetTriggerNodeUpdated(new Object()); window.triggered(); }
            public void resetThenFail() { window.resetTriggerNodeUpdated(new Object()); cycles.fail(); }
            public boolean triggered() { return window.triggered(); }
            public long value() { return (long) window.getAsDouble(); }
        };
    }

    static PrimitiveWindow longWindow(Agg agg) {
        final LongSource source = new LongSource();
        final FixSizedSlidingLongWindow<?> window;
        if (agg == Agg.SUM) {
            window = new FixSizedSlidingLongWindow<LongSumFlowFunction>(source, LongSumFlowFunction::new, SIZE);
        } else {
            window = new FixSizedSlidingLongWindow<LongMaxFlowFunction>(source, LongMaxFlowFunction::new, SIZE);
        }
        final FailedCycles cycles = new FailedCycles();
        cycles.init(window);
        return new PrimitiveWindow() {
            public void push(long v) { source.value = v; window.inputUpdated(source); }
            public void reset() { window.resetTriggerNodeUpdated(new Object()); window.triggered(); }
            public void resetThenFail() { window.resetTriggerNodeUpdated(new Object()); cycles.fail(); }
            public boolean triggered() { return window.triggered(); }
            public long value() { return window.getAsLong(); }
        };
    }

    /** Feeds values and checks every publish against the values seen since the last reset. */
    static final class Driver {
        private final String name;
        private final Agg agg;
        private final PrimitiveWindow window;
        private final List<Long> sinceReset = new ArrayList<>();
        private boolean everReset = false;

        Driver(String name, Agg agg, PrimitiveWindow window) {
            this.name = name;
            this.agg = agg;
            this.window = window;
        }

        Driver feed(long... values) {
            for (long v : values) {
                window.push(v);
                sinceReset.add(v);
                int k = sinceReset.size();
                List<Long> live = sinceReset.subList(Math.max(0, k - SIZE), k);
                long expected = agg == Agg.SUM ? sum(live) : max(live);
                boolean published = window.triggered();
                String where = name + " after " + sinceReset + " (reset seen: " + everReset + ")";
                if (k >= SIZE) {
                    assertTrue(where + ": a full window must publish", published);
                }
                if (published) {
                    assertEquals(where + ": published value must come only from values since the last reset",
                            expected, window.value());
                }
            }
            return this;
        }

        /** A reset in a cycle that failed before the window's trigger ran is dropped with the cycle. */
        Driver resetThenFail() {
            window.resetThenFail();
            return this;
        }

        Driver reset() {
            window.reset();
            sinceReset.clear();
            everReset = true;
            return this;
        }

        private static long sum(List<Long> values) {
            long s = 0;
            for (long v : values) {
                s += v;
            }
            return s;
        }

        private static long max(List<Long> values) {
            long m = Long.MIN_VALUE;
            for (long v : values) {
                m = Math.max(m, v);
            }
            return m;
        }
    }

    /** Runs a scenario on all six windows and reports every one that fails, not just the first. */
    private static void forEachWindow(Consumer<Driver> scenario) {
        List<String> failures = new ArrayList<>();
        List<Driver> drivers = allWindows();
        for (Driver d : drivers) {
            try {
                scenario.accept(d);
            } catch (AssertionError e) {
                failures.add(e.getMessage());
            }
        }
        if (!failures.isEmpty()) {
            fail(failures.size() + " of " + drivers.size() + " windows failed:\n  " + String.join("\n  ", failures));
        }
    }

    private static List<Driver> allWindows() {
        List<Driver> drivers = new ArrayList<>();
        for (Agg agg : Agg.values()) {
            drivers.add(new Driver("int " + agg, agg, intWindow(agg)));
            drivers.add(new Driver("double " + agg, agg, doubleWindow(agg)));
            drivers.add(new Driver("long " + agg, agg, longWindow(agg)));
        }
        return drivers;
    }

    /** The reported case: window of 3, inputs 1, 2, 3, reset, 100, 100, 100 must never publish 105 or 203. */
    @Test
    public void intSumWindowOfThreeMatchesTheReportedCase() {
        PrimitiveWindow window = intWindow(Agg.SUM);
        window.push(1);
        window.triggered();
        window.push(2);
        window.triggered();
        window.push(3);
        assertTrue(window.triggered());
        assertEquals(6, window.value());
        window.reset();
        List<Long> published = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            window.push(100);
            if (window.triggered()) {
                published.add(window.value());
            }
        }
        assertTrue("reset leaked earlier values into the window: " + published,
                !published.contains(105L) && !published.contains(203L));
        assertEquals(Long.valueOf(300), published.get(published.size() - 1));
    }

    @Test
    public void resetBeforeTheFirstFill() {
        forEachWindow(d -> d.reset().feed(POST));
    }

    @Test
    public void resetDuringTheFirstFill() {
        forEachWindow(d -> d.feed(PRE[0], PRE[1]).reset().feed(POST));
    }

    @Test
    public void resetAfterTheFirstFill() {
        forEachWindow(d -> d.feed(PRE).reset().feed(POST));
    }

    @Test
    public void twoResets() {
        forEachWindow(d -> d.feed(PRE).reset().feed(500, 501).reset().feed(POST));
    }

    @Test
    public void twoResetsInARow() {
        forEachWindow(d -> d.feed(PRE).reset().reset().feed(POST));
    }

    @Test
    public void aResetInACycleThatFailedBeforeTheWindowRanIsDropped() {
        forEachWindow(d -> d.feed(PRE).resetThenFail().feed(POST));
    }

    @Test
    public void resetAfterAFailedReset() {
        forEachWindow(d -> d.feed(PRE).resetThenFail().reset().feed(POST));
    }

    /** Control: without a reset every publish is the last three values, before and after the fix. */
    @Test
    public void withoutAResetTheWindowIsTheLastThreeValues() {
        forEachWindow(d -> d.feed(PRE).feed(POST));
    }
}
