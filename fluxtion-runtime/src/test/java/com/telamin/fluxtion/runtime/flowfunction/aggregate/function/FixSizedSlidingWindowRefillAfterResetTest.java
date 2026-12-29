/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.aggregate.function;

import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.IntFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.LongFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.FixSizedSlidingWindow.FixSizedSlidingIntWindow;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.FixSizedSlidingWindow.FixSizedSlidingLongWindow;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.IntMaxFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.IntMinFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.IntSumFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.LongMaxFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.LongMinFlowFunction;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

/**
 * After a reset a count window must refill before it publishes, exactly as it does before its first fill.
 *
 * <p>{@link BucketedSlidingWindow#init()} reset the bucket contents but not {@code writePointer} or
 * {@code allBucketsFilled}. A window that had filled once therefore published on the first value after a
 * reset, combining that value with buckets that were merely empty.
 *
 * <p>For a sum an empty bucket is harmless (0 is its identity), which hid the problem. For the built-in
 * {@code int} and {@code long} min and max it is not: an empty bucket reads 0 and {@code combine} feeds that
 * 0 into the result, so a max over negative values published 0 — a value that never arrived. That is why
 * clearing the primitive window on reset is not enough on its own.
 */
public class FixSizedSlidingWindowRefillAfterResetTest {

    private static final int SIZE = 3;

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

    private static void reset(FixSizedSlidingWindow<?, ?, ?, ?> window) {
        window.resetTriggerNodeUpdated(new Object());
        window.triggered();
    }

    /** Values published by an int window for each input; {@code null} where it did not publish. */
    private static List<Integer> feed(FixSizedSlidingIntWindow<?> window, IntSource source, int... values) {
        List<Integer> published = new ArrayList<>();
        for (int v : values) {
            source.value = v;
            window.inputUpdated(source);
            published.add(window.triggered() ? window.getAsInt() : null);
        }
        return published;
    }

    private static List<Long> feed(FixSizedSlidingLongWindow<?> window, LongSource source, long... values) {
        List<Long> published = new ArrayList<>();
        for (long v : values) {
            source.value = v;
            window.inputUpdated(source);
            published.add(window.triggered() ? window.getAsLong() : null);
        }
        return published;
    }

    /**
     * Why clearing the primitive window is not enough: even allowing a window to publish early after a
     * reset, every published max must be the max of values that arrived after the reset. With the fill
     * state surviving the reset it is 0, from the empty buckets.
     */
    @Test
    public void anEarlyPublishAfterAResetIsNotOnlyEarlyItIsWrong() {
        IntSource source = new IntSource();
        FixSizedSlidingIntWindow<IntMaxFlowFunction> window =
                new FixSizedSlidingIntWindow<>(source, IntMaxFlowFunction::new, SIZE);
        feed(window, source, 10, 20, 30, 40);
        reset(window);
        int[] post = {-5, -6, -7};
        List<Integer> published = feed(window, source, post);
        for (int k = 1; k <= post.length; k++) {
            Integer value = published.get(k - 1);
            if (value != null) {
                int expected = Integer.MIN_VALUE;
                for (int i = 0; i < k; i++) {
                    expected = Math.max(expected, post[i]);
                }
                assertEquals("published after " + k + " post-reset values " + published, expected, value.intValue());
            }
        }
    }

    @Test
    public void intMaxOverNegativeValuesAfterAResetNeverPublishesAnEmptyBucket() {
        IntSource source = new IntSource();
        FixSizedSlidingIntWindow<IntMaxFlowFunction> window =
                new FixSizedSlidingIntWindow<>(source, IntMaxFlowFunction::new, SIZE);
        feed(window, source, 10, 20, 30, 40);
        reset(window);
        assertEquals(Arrays.asList(null, null, -5, -6, -7), feed(window, source, -5, -6, -7, -8, -9));
    }

    @Test
    public void intMaxResetDuringTheFirstFillWaitsForAFullWindow() {
        IntSource source = new IntSource();
        FixSizedSlidingIntWindow<IntMaxFlowFunction> window =
                new FixSizedSlidingIntWindow<>(source, IntMaxFlowFunction::new, SIZE);
        feed(window, source, 10, 20);
        reset(window);
        assertEquals(Arrays.asList(null, null, -5, -6), feed(window, source, -5, -6, -7, -8));
    }

    @Test
    public void intMinOverPositiveValuesAfterAResetNeverPublishesAnEmptyBucket() {
        IntSource source = new IntSource();
        FixSizedSlidingIntWindow<IntMinFlowFunction> window =
                new FixSizedSlidingIntWindow<>(source, IntMinFlowFunction::new, SIZE);
        feed(window, source, -10, -20, -30, -40);
        reset(window);
        assertEquals(Arrays.asList(null, null, 5, 6, 7), feed(window, source, 5, 6, 7, 8, 9));
    }

    @Test
    public void longMaxAndMinAfterAResetNeverPublishAnEmptyBucket() {
        LongSource source = new LongSource();
        FixSizedSlidingLongWindow<LongMaxFlowFunction> max =
                new FixSizedSlidingLongWindow<>(source, LongMaxFlowFunction::new, SIZE);
        feed(max, source, 10, 20, 30, 40);
        reset(max);
        assertEquals(Arrays.asList(null, null, -5L, -6L), feed(max, source, -5, -6, -7, -8));

        FixSizedSlidingLongWindow<LongMinFlowFunction> min =
                new FixSizedSlidingLongWindow<>(source, LongMinFlowFunction::new, SIZE);
        feed(min, source, -10, -20, -30, -40);
        reset(min);
        assertEquals(Arrays.asList(null, null, 5L, 6L), feed(min, source, 5, 6, 7, 8));
    }

    /** The reported object case: 1, 2, 3, reset, 100, 100, 100 published 100, 200, 300. */
    @Test
    public void objectCountWindowWaitsForAFullWindowAfterAReset() {
        Source<Integer> source = new Source<>();
        FixSizedSlidingWindow<Integer, Integer, Source<Integer>, IntSumFlowFunction> window =
                new FixSizedSlidingWindow<>(source, IntSumFlowFunction::new, SIZE);
        List<Integer> published = new ArrayList<>();
        for (int v : new int[]{1, 2, 3}) {
            source.value = v;
            window.inputUpdated(source);
            window.triggered();
        }
        reset(window);
        for (int v : new int[]{100, 100, 100, 100}) {
            source.value = v;
            window.inputUpdated(source);
            published.add(window.triggered() ? window.get() : null);
        }
        assertEquals(Arrays.asList(null, null, 300, 300), published);
    }

    @Test
    public void intCountWindowWaitsForAFullWindowAfterEveryReset() {
        IntSource source = new IntSource();
        FixSizedSlidingIntWindow<IntSumFlowFunction> window =
                new FixSizedSlidingIntWindow<>(source, IntSumFlowFunction::new, SIZE);
        feed(window, source, 1, 2, 3);
        reset(window);
        assertEquals(Arrays.asList(null, null, 300), feed(window, source, 100, 100, 100));
        reset(window);
        reset(window);
        assertEquals(Arrays.asList(null, null, 6, 9), feed(window, source, 1, 2, 3, 4));
    }
}
