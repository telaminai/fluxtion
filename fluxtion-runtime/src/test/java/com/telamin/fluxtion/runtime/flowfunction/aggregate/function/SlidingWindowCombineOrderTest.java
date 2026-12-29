/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.aggregate.function;

import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.IntFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.AggregateFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.FixSizedSlidingWindow.FixSizedSlidingIntWindow;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.IntIdentityFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupBy;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByFlowFunctionWrapper;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByTimedSlidingWindow;
import com.telamin.fluxtion.runtime.time.Clock;
import com.telamin.fluxtion.runtime.time.ClockStrategy;
import com.telamin.fluxtion.runtime.time.FixedRateTrigger;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * A sliding window must combine its buckets oldest first.
 *
 * <p>{@link BucketedSlidingWindow} keeps its buckets in a ring: {@code writePointer} is the next bucket to
 * overwrite, so it is also the OLDEST live bucket. Both recompute loops in {@code roll} — the
 * non-invertible branch and the non-finite recovery on the invertible branch — combined from index 0, so
 * once the ring had wrapped the buckets were combined out of order. A count window of 3 over a list
 * published [4, 2, 3] after 1, 2, 3, 4, not [2, 3, 4]. Sums, minimums and maximums cannot see the order;
 * a list, a latest value, a first-to-last change or per-key order can.
 *
 * <p>Every case checks each publish against the values a correct window holds, oldest first, across
 * several wraps of the ring. Window size 1 cannot be out of order and is a guard.
 */
public class SlidingWindowCombineOrderTest {

    private static final int[] SIZES = {1, 2, 3, 5};

    /** Minimal reference-typed source a window can read. */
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

    /** Last value minus first value in the window: order-sensitive and non-invertible. */
    public static final class FirstToLastChange
            implements AggregateFlowFunction<Integer, Integer, FirstToLastChange> {
        private boolean empty = true;
        private int first;
        private int last;

        @Override public Integer reset() { empty = true; first = 0; last = 0; return get(); }
        @Override public Integer get() { return empty ? null : last - first; }
        @Override public Integer aggregate(Integer input) {
            if (empty) {
                first = input;
            }
            last = input;
            empty = false;
            return get();
        }
        @Override public void combine(FirstToLastChange add) {
            if (add.empty) {
                return;
            }
            if (empty) {
                first = add.first;
            }
            last = add.last;
            empty = false;
        }
        @Override public boolean deductSupported() { return false; }
    }

    /**
     * Invertible, order-recording aggregate on the {@code deduct} branch: a running sum plus the values in
     * arrival order, where {@code deduct} drops the oldest entries (exact when buckets expire oldest first).
     * A non-finite value sends {@code roll} to its recompute loop, which is where the order is rebuilt.
     */
    public static final class OrderedSum implements AggregateFlowFunction<Double, Double, OrderedSum> {
        final List<Double> values = new ArrayList<>();
        private double sum;

        @Override public Double reset() { values.clear(); sum = 0; return sum; }
        @Override public Double get() { return sum; }
        @Override public Double aggregate(Double input) { values.add(input); sum += input; return sum; }
        @Override public void combine(OrderedSum add) { values.addAll(add.values); sum += add.sum; }
        @Override public void deduct(OrderedSum add) {
            values.subList(0, Math.min(add.values.size(), values.size())).clear();
            sum -= add.sum;
        }
        @Override public boolean deductSupported() { return true; }
    }

    /** Keyed tick for the grouped window. */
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

    /** Runs a check for window sizes 1, 2, 3 and 5 and reports every size that fails. */
    private static void forEachSize(IntConsumer check) {
        List<String> failures = new ArrayList<>();
        for (int size : SIZES) {
            try {
                check.accept(size);
            } catch (AssertionError e) {
                failures.add(e.getMessage());
            }
        }
        if (!failures.isEmpty()) {
            fail(failures.size() + " of " + SIZES.length + " sizes failed:\n  " + String.join("\n  ", failures));
        }
    }

    private static List<Integer> range(int fromInclusive, int toInclusive) {
        List<Integer> list = new ArrayList<>();
        for (int i = fromInclusive; i <= toInclusive; i++) {
            list.add(i);
        }
        return list;
    }

    private static Clock dataDrivenClock(final long[] now) {
        Clock clock = new Clock();
        clock.init();
        clock.setClockStrategy(new ClockStrategy.ClockStrategyEvent(() -> now[0]));
        return clock;
    }

    // ---------------------------------------------------------------------------------------------
    // Count windows
    // ---------------------------------------------------------------------------------------------

    /** The reported case: window of 3 over 1..6 must publish [1,2,3], [2,3,4], [3,4,5], [4,5,6]. */
    @Test
    public void countWindowListMatchesTheReportedCase() {
        Source<Integer> source = new Source<>();
        FixSizedSlidingWindow<Integer, List<Integer>, Source<Integer>, AggregateToListFlowFunction<Integer>> window =
                new FixSizedSlidingWindow<>(source, AggregateToListFlowFunction::new, 3);
        List<List<Integer>> published = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            source.value = i;
            window.inputUpdated(source);
            if (window.triggered()) {
                published.add(new ArrayList<>(window.get()));
            }
        }
        assertEquals(Arrays.asList(
                Arrays.asList(1, 2, 3), Arrays.asList(2, 3, 4), Arrays.asList(3, 4, 5), Arrays.asList(4, 5, 6)),
                published);
    }

    @Test
    public void countWindowListIsOldestFirstForEverySizeAcrossSeveralWraps() {
        forEachSize(size -> {
            Source<Integer> source = new Source<>();
            FixSizedSlidingWindow<Integer, List<Integer>, Source<Integer>, AggregateToListFlowFunction<Integer>> window =
                    new FixSizedSlidingWindow<>(source, AggregateToListFlowFunction::new, size);
            for (int i = 1; i <= 4 * size + 2; i++) {
                source.value = i;
                window.inputUpdated(source);
                boolean published = window.triggered();
                if (i >= size) {
                    assertTrue("size " + size + " after " + i + " must publish", published);
                    assertEquals("size " + size + " after " + i, range(i - size + 1, i), window.get());
                }
            }
        });
    }

    /** A bounded list keeps the newest elements; out-of-order combining kept the wrong ones. */
    @Test
    public void countWindowBoundedListKeepsTheNewestElements() {
        Source<Integer> source = new Source<>();
        FixSizedSlidingWindow<Integer, List<Integer>, Source<Integer>, AggregateToListFlowFunction<Integer>> window =
                new FixSizedSlidingWindow<>(source, () -> new AggregateToListFlowFunction<Integer>(2), 3);
        for (int i = 1; i <= 10; i++) {
            source.value = i;
            window.inputUpdated(source);
            if (window.triggered()) {
                assertEquals("after " + i, range(i - 1, i), window.get());
            }
        }
    }

    @Test
    public void countWindowOrderSensitiveAggregateForEverySizeAcrossSeveralWraps() {
        forEachSize(size -> {
            Source<Integer> source = new Source<>();
            FixSizedSlidingWindow<Integer, Integer, Source<Integer>, FirstToLastChange> window =
                    new FixSizedSlidingWindow<>(source, FirstToLastChange::new, size);
            for (int i = 1; i <= 4 * size + 2; i++) {
                source.value = i * i;
                window.inputUpdated(source);
                if (window.triggered() && i >= size) {
                    int first = (i - size + 1) * (i - size + 1);
                    assertEquals("size " + size + " after " + i, Integer.valueOf(i * i - first), window.get());
                }
            }
        });
    }

    /** Built-in primitive "latest value": a count window over it must report the newest input. */
    @Test
    public void primitiveCountWindowOfIdentityReportsTheNewestValue() {
        forEachSize(size -> {
            IntSource source = new IntSource();
            FixSizedSlidingIntWindow<IntIdentityFlowFunction> window =
                    new FixSizedSlidingIntWindow<>(source, IntIdentityFlowFunction::new, size);
            for (int i = 1; i <= 4 * size + 2; i++) {
                source.value = i;
                window.inputUpdated(source);
                if (window.triggered() && i >= size) {
                    assertEquals("size " + size + " after " + i, i, window.getAsInt());
                }
            }
        });
    }

    // ---------------------------------------------------------------------------------------------
    // Rolls of several buckets
    // ---------------------------------------------------------------------------------------------

    @Test
    public void rollOfSeveralBucketsKeepsTheLiveBucketsOldestFirst() {
        BucketedSlidingWindow<Integer, List<Integer>, AggregateToListFlowFunction<Integer>> window =
                new BucketedSlidingWindow<>(AggregateToListFlowFunction::new, 3);
        for (int i = 1; i <= 4; i++) {
            window.aggregate(i);
            window.roll();
        }
        assertEquals(Arrays.asList(2, 3, 4), window.get());
        window.aggregate(5);
        window.roll(2);                      // 5 closes its bucket, one empty bucket follows
        assertEquals(Arrays.asList(4, 5), window.get());
        window.aggregate(6);
        window.roll();
        assertEquals(Arrays.asList(5, 6), window.get());
        window.aggregate(7);
        window.aggregate(8);
        window.roll(2);
        assertEquals(Arrays.asList(6, 7, 8), window.get());
        window.aggregate(9);
        window.roll(3);                      // 9 is now the oldest bucket, two empty buckets follow
        assertEquals(Collections.singletonList(9), window.get());
        window.aggregate(10);
        window.roll(4);                      // more buckets than the window holds: everything expires
        assertEquals(Collections.<Integer>emptyList(), window.get());
    }

    // ---------------------------------------------------------------------------------------------
    // Timed sliding window
    // ---------------------------------------------------------------------------------------------

    @Test
    public void timedSlidingWindowListIsOldestFirstIncludingAMultiBucketRoll() {
        final long[] now = {0};
        Clock clock = dataDrivenClock(now);
        Source<Integer> source = new Source<>();
        TimedSlidingWindow<Integer, List<Integer>, Source<Integer>, AggregateToListFlowFunction<Integer>> window =
                new TimedSlidingWindow<>(source, AggregateToListFlowFunction::new, 3);
        window.rollTrigger = new FixedRateTrigger(clock, 10);
        window.rollTrigger.init();

        List<List<Integer>> published = new ArrayList<>();
        int[] gaps = {10, 10, 10, 10, 10, 10, 20, 10, 10, 30, 10, 10, 10};
        for (int i = 0; i < gaps.length; i++) {
            source.value = i + 1;
            window.inputUpdated(source);
            now[0] += gaps[i];
            window.rollTrigger.hasExpired(new Object());
            window.timeTriggerFired(window.rollTrigger);
            if (window.triggered()) {
                published.add(new ArrayList<>(window.get()));
            }
        }
        assertEquals(Arrays.asList(
                Arrays.asList(1, 2, 3),
                Arrays.asList(2, 3, 4),
                Arrays.asList(3, 4, 5),
                Arrays.asList(4, 5, 6),
                Arrays.asList(6, 7),          // 7 closed a bucket and an empty one followed
                Arrays.asList(7, 8),
                Arrays.asList(8, 9),
                Arrays.asList(10),            // 10 closed its bucket and two empty buckets followed
                Arrays.asList(11),
                Arrays.asList(11, 12),
                Arrays.asList(11, 12, 13)),
                published);
    }

    // ---------------------------------------------------------------------------------------------
    // Grouped sliding window
    // ---------------------------------------------------------------------------------------------

    @Test
    public void groupedSlidingWindowKeepsEachKeysValuesAndKeyOrderOldestFirst() {
        final long[] now = {0};
        Clock clock = dataDrivenClock(now);
        Source<Tick> source = new Source<>();
        GroupByTimedSlidingWindow<Tick, String, Integer, List<Integer>, Source<Tick>,
                AggregateToListFlowFunction<Integer>> window = new GroupByTimedSlidingWindow<>(
                source, AggregateToListFlowFunction::new, Tick::key, Tick::value, 10, 3);
        window.rollTrigger = new FixedRateTrigger(clock, 10);
        window.rollTrigger.init();

        String[] keys = {"A", "B", "A", "B", "A", "A", "B", "B"};
        List<Tick> live = new ArrayList<>();
        for (int i = 0; i < keys.length; i++) {
            Tick tick = new Tick(keys[i], i + 1);
            source.value = tick;
            window.inputUpdated(source);
            live.add(tick);
            if (live.size() > 3) {
                live.remove(0);
            }
            now[0] += 10;
            window.rollTrigger.hasExpired(new Object());
            window.timeTriggerFired(window.rollTrigger);
            boolean published = window.triggered();
            if (i >= 2) {
                Map<String, List<Integer>> expected = new LinkedHashMap<>();
                for (Tick t : live) {
                    List<Integer> values = expected.get(t.key);
                    if (values == null) {
                        values = new ArrayList<>();
                        expected.put(t.key, values);
                    }
                    values.add(t.value);
                }
                assertTrue("after tick " + (i + 1) + " must publish", published);
                Map<String, List<Integer>> actual = window.get().toMap();
                assertEquals("after tick " + (i + 1), expected, actual);
                assertEquals("key order after tick " + (i + 1),
                        new ArrayList<>(expected.keySet()), new ArrayList<>(actual.keySet()));
            }
        }
    }

    /** The same grouping through the bare bucket window, sizes 1, 2, 3 and 5. */
    @Test
    public void groupedBucketWindowPerKeyListsAreOldestFirstForEverySize() {
        forEachSize(size -> {
            BucketedSlidingWindow<Tick, GroupBy<String, List<Integer>>, GroupByFlowFunctionWrapper<Tick, String, Integer, List<Integer>,
                    AggregateToListFlowFunction<Integer>>> window = new BucketedSlidingWindow<>(
                    () -> new GroupByFlowFunctionWrapper<Tick, String, Integer, List<Integer>,
                            AggregateToListFlowFunction<Integer>>(
                            Tick::key, Tick::value, AggregateToListFlowFunction::new), size);
            for (int i = 1; i <= 4 * size + 2; i++) {
                window.aggregate(new Tick(i % 2 == 0 ? "even" : "odd", i));
                window.roll();
                if (i >= size) {
                    Map<String, List<Integer>> expected = new LinkedHashMap<>();
                    for (int j = i - size + 1; j <= i; j++) {
                        String key = j % 2 == 0 ? "even" : "odd";
                        if (!expected.containsKey(key)) {
                            expected.put(key, new ArrayList<Integer>());
                        }
                        expected.get(key).add(j);
                    }
                    assertEquals("size " + size + " after " + i, expected,
                            window.aggregatedFunction.toMap());
                }
            }
        });
    }

    // ---------------------------------------------------------------------------------------------
    // Non-finite recompute on the invertible branch
    // ---------------------------------------------------------------------------------------------

    @Test
    public void nonFiniteRecomputeRebuildsTheWindowOldestFirst() {
        forEachSize(size -> {
            BucketedSlidingWindow<Double, Double, OrderedSum> window =
                    new BucketedSlidingWindow<>(OrderedSum::new, size);
            List<Double> inputs = new ArrayList<>();
            for (int i = 1; i <= 4 * size + 2; i++) {
                double value = i == 2 * size ? Double.NaN : i;
                window.aggregate(value);
                window.roll();
                inputs.add(value);
                if (i >= size) {
                    assertEquals("size " + size + " after " + inputs,
                            inputs.subList(i - size, i), window.aggregatedFunction.values);
                }
            }
            assertTrue("size " + size + " must recover once NaN expires", Double.isFinite(window.get()));
        });
    }

    /** Guard: without a non-finite value the invertible branch was already in order. */
    @Test
    public void invertibleBranchStaysOldestFirst() {
        BucketedSlidingWindow<Double, Double, OrderedSum> window =
                new BucketedSlidingWindow<>(OrderedSum::new, 3);
        for (int i = 1; i <= 10; i++) {
            window.aggregate((double) i);
            window.roll();
            if (i >= 3) {
                assertEquals(Arrays.asList(i - 2.0, i - 1.0, (double) i), window.aggregatedFunction.values);
                assertEquals(3.0 * i - 3.0, window.get(), 0.0);
            }
        }
    }
}
