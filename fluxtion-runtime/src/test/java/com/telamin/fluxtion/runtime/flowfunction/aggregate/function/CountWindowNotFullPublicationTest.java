/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.aggregate.function;

import com.telamin.fluxtion.runtime.flowfunction.DoubleFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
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
import java.util.Arrays;
import java.util.List;
import java.util.function.LongConsumer;

import static org.junit.Assert.assertEquals;

/**
 * A count window that is not full publishes nothing at all: not on input, not at a reset, and not on a publish or
 * update trigger. It is not full before its first fill and again after every reset until it holds as many new
 * values as its size. Once full it publishes as before.
 *
 * <p>While not full, a primitive window's value is 0, which for a maximum or minimum is a value that never
 * arrived; an object window's value is empty. Holding back every publication makes the two alike.
 *
 * <p>Suppressing a publication must still consume the cycle's trigger flags. Otherwise a publish or reset seen
 * while not full would fire a later cycle that should not publish; a window with an update trigger shows it,
 * because there input alone does not publish.
 *
 * <p>Events are driven as a generated graph drives them: the parent callbacks of one cycle, then
 * {@code triggered()}. A cycle that fails after a callback and before {@code triggered()} is driven as the
 * callback, then the processor's discard of the failed cycle.
 */
public class CountWindowNotFullPublicationTest {

    private static final int SIZE = 3;

    enum Kind {INT, LONG, DOUBLE, OBJECT}

    enum Agg {SUM, MAX}

    /** One window behind a uniform driver; records what each cycle publishes. */
    static final class Window {
        private final FixSizedSlidingWindow<?, ?, ?, ?> window;
        private final LongConsumer input;
        private final FailedCycles cycles = new FailedCycles();
        final List<Long> published = new ArrayList<>();

        Window(Kind kind, Agg agg, boolean updateTrigger) {
            switch (kind) {
                case INT: {
                    IntSource s = new IntSource();
                    FixSizedSlidingIntWindow<?> w = agg == Agg.SUM
                            ? new FixSizedSlidingIntWindow<IntSumFlowFunction>(s, IntSumFlowFunction::new, SIZE) {{
                        overrideUpdateTrigger = updateTrigger;
                    }}
                            : new FixSizedSlidingIntWindow<IntMaxFlowFunction>(s, IntMaxFlowFunction::new, SIZE) {{
                        overrideUpdateTrigger = updateTrigger;
                    }};
                    window = w;
                    input = v -> {
                        s.value = (int) v;
                        w.inputUpdated(s);
                    };
                    break;
                }
                case LONG: {
                    LongSource s = new LongSource();
                    FixSizedSlidingLongWindow<?> w = agg == Agg.SUM
                            ? new FixSizedSlidingLongWindow<LongSumFlowFunction>(s, LongSumFlowFunction::new, SIZE) {{
                        overrideUpdateTrigger = updateTrigger;
                    }}
                            : new FixSizedSlidingLongWindow<LongMaxFlowFunction>(s, LongMaxFlowFunction::new, SIZE) {{
                        overrideUpdateTrigger = updateTrigger;
                    }};
                    window = w;
                    input = v -> {
                        s.value = v;
                        w.inputUpdated(s);
                    };
                    break;
                }
                case DOUBLE: {
                    DoubleSource s = new DoubleSource();
                    FixSizedSlidingDoubleWindow<?> w = agg == Agg.SUM
                            ? new FixSizedSlidingDoubleWindow<DoubleSumFlowFunction>(s, DoubleSumFlowFunction::new, SIZE) {{
                        overrideUpdateTrigger = updateTrigger;
                    }}
                            : new FixSizedSlidingDoubleWindow<DoubleMaxFlowFunction>(s, DoubleMaxFlowFunction::new, SIZE) {{
                        overrideUpdateTrigger = updateTrigger;
                    }};
                    window = w;
                    input = v -> {
                        s.value = v;
                        w.inputUpdated(s);
                    };
                    break;
                }
                default: {
                    ObjectSource s = new ObjectSource();
                    FixSizedSlidingWindow<Integer, Integer, FlowFunction<Integer>, ?> w = agg == Agg.SUM
                            ? new FixSizedSlidingWindow<Integer, Integer, FlowFunction<Integer>, IntSumFlowFunction>(
                            s, IntSumFlowFunction::new, SIZE) {{
                        overrideUpdateTrigger = updateTrigger;
                    }}
                            : new FixSizedSlidingWindow<Integer, Integer, FlowFunction<Integer>, IntMaxFlowFunction>(
                            s, IntMaxFlowFunction::new, SIZE) {{
                        overrideUpdateTrigger = updateTrigger;
                    }};
                    window = w;
                    input = v -> {
                        s.value = (int) v;
                        w.inputUpdated(s);
                    };
                }
            }
            if (updateTrigger) {
                window.setUpdateTriggerNode(new Object());
            }
            cycles.init(window);
        }

        Window data(long... values) {
            for (long v : values) {
                input.accept(v);
                trigger();
            }
            return this;
        }

        Window reset() {
            window.resetTriggerNodeUpdated(new Object());
            return trigger();
        }

        /** One cycle in which the input callback runs before the reset callback. */
        Window inputThenReset(long value) {
            input.accept(value);
            window.resetTriggerNodeUpdated(new Object());
            return trigger();
        }

        /** One cycle in which the reset callback runs before the input callback. */
        Window resetThenInput(long value) {
            window.resetTriggerNodeUpdated(new Object());
            input.accept(value);
            return trigger();
        }

        Window resetThenFail() {
            window.resetTriggerNodeUpdated(new Object());
            cycles.fail();
            return this;
        }

        Window publish() {
            window.publishTriggerNodeUpdated(new Object());
            return trigger();
        }

        Window update() {
            window.updateTriggerNodeUpdated(new Object());
            return trigger();
        }

        private Window trigger() {
            if (window.triggered()) {
                published.add(((Number) window.get()).longValue());
            }
            return this;
        }

        void expect(String what, long... values) {
            List<Long> expected = new ArrayList<>();
            for (long v : values) {
                expected.add(v);
            }
            assertEquals(what, expected, published);
        }
    }

    abstract static class TestSource {
        public boolean hasChanged() {
            return true;
        }

        public void parallel() {
        }

        public boolean parallelCandidate() {
            return false;
        }
    }

    static final class IntSource extends TestSource implements IntFlowFunction {
        int value;

        @Override
        public int getAsInt() {
            return value;
        }

        @Override
        public Integer get() {
            return value;
        }
    }

    static final class LongSource extends TestSource implements LongFlowFunction {
        long value;

        @Override
        public long getAsLong() {
            return value;
        }

        @Override
        public Long get() {
            return value;
        }
    }

    static final class DoubleSource extends TestSource implements DoubleFlowFunction {
        double value;

        @Override
        public double getAsDouble() {
            return value;
        }

        @Override
        public Double get() {
            return value;
        }
    }

    static final class ObjectSource extends TestSource implements FlowFunction<Integer> {
        Integer value;

        @Override
        public Integer get() {
            return value;
        }
    }

    private interface Scenario {
        void run(Kind kind);
    }

    /** Runs a scenario for every kind and reports every kind that fails. */
    private static void forEachKind(Scenario scenario) {
        List<String> failures = new ArrayList<>();
        for (Kind kind : Kind.values()) {
            try {
                scenario.run(kind);
            } catch (AssertionError e) {
                failures.add(kind + ": " + e.getMessage());
            }
        }
        assertEquals("kinds that failed", Arrays.asList(), failures);
    }

    @Test
    public void afterAResetNothingIsPublishedUntilTheWindowIsFullAgain() {
        forEachKind(kind -> new Window(kind, Agg.SUM, false)
                .data(1, 2, 3).reset().publish().data(100, 100).publish().data(100).publish()
                .expect("1, 2, 3, reset, p, 100, 100, p, 100, p", 6, 300, 300));
    }

    @Test
    public void beforeTheFirstFillAPublishTriggerPublishesNothing() {
        forEachKind(kind -> new Window(kind, Agg.SUM, false)
                .publish().data(1).publish().data(2, 3)
                .expect("p, 1, p, 2, 3", 6));
    }

    @Test
    public void aMaximumAfterAResetPublishesOnlyValuesThatArrived() {
        forEachKind(kind -> new Window(kind, Agg.MAX, false)
                .data(-1, -2, -3).reset().data(-5).publish().data(-6, -7, -8)
                .expect("-1, -2, -3, reset, -5, p, -6, -7, -8", -1, -5, -6));
    }

    @Test
    public void anUpdateTriggerWhileNotFullPublishesNothing() {
        forEachKind(kind -> new Window(kind, Agg.SUM, true)
                .update().data(1).update().data(2, 3).update().reset().update().data(4).update()
                .expect("u, 1, u, 2, 3, u, reset, u, 4, u", 6));
    }

    @Test
    public void aPublishHeldBackWhileNotFullDoesNotFireALaterCycle() {
        forEachKind(kind -> new Window(kind, Agg.SUM, true)
                .publish().data(1, 2, 3).update()
                .expect("p, 1, 2, 3, u (input alone does not publish under an update trigger)", 6));
    }

    /**
     * A reset left set by a failed cycle does not publish from a later cycle that leaves the window not full. A
     * later cycle that refills the window is not covered here.
     */
    @Test
    public void aResetLeftSetByAFailedCycleDoesNotFireALaterCycleWhileTheWindowIsNotFull() {
        forEachKind(kind -> new Window(kind, Agg.SUM, true)
                .data(1, 2, 3).update().resetThenFail().data(4, 5, 6).update()
                .expect("1, 2, 3, u, reset then failure, 4, 5, 6, u", 6, 15));
    }

    /** A reset requested in a cycle that failed before the window's trigger ran is dropped with the cycle. */
    @Test
    public void aResetInACycleThatFailedBeforeTheWindowRanIsDropped() {
        forEachKind(kind -> new Window(kind, Agg.SUM, false)
                .data(1, 2, 3).resetThenFail().data(4).publish().data(5, 6)
                .expect("1, 2, 3, reset then failure, 4, p, 5, 6", 6, 9, 9, 12, 15));
    }

    @Test
    public void twoResetsInARowPublishNothing() {
        forEachKind(kind -> new Window(kind, Agg.SUM, false)
                .data(1, 2, 3).reset().reset().publish().data(4, 5, 6)
                .expect("1, 2, 3, reset, reset, p, 4, 5, 6", 6, 15));
    }

    @Test
    public void inputThatFillsTheWindowThenAResetInOneCyclePublishesNothing() {
        forEachKind(kind -> new Window(kind, Agg.SUM, false)
                .data(1, 2).inputThenReset(3).publish().data(4, 5, 6)
                .expect("1, 2, {3 then reset}, p, 4, 5, 6", 15));
    }

    /** A reset-only cycle discards its input whichever callback runs first, as when the input runs first. */
    @Test
    public void aResetThenInputInOneCycleDiscardsTheInput() {
        forEachKind(kind -> new Window(kind, Agg.SUM, false)
                .data(1, 2, 3).resetThenInput(4).publish().data(5, 6, 7)
                .expect("1, 2, 3, {reset then 4}, p, 5, 6, 7", 6, 18));
    }

    /** Control: a full window publishes on input and re-publishes on a publish trigger, as before. */
    @Test
    public void aFullWindowPublishesOnInputAndOnAPublishTrigger() {
        forEachKind(kind -> new Window(kind, Agg.SUM, false)
                .data(1, 2, 3).publish().data(4).publish()
                .expect("1, 2, 3, p, 4, p", 6, 6, 9, 9));
    }
}
