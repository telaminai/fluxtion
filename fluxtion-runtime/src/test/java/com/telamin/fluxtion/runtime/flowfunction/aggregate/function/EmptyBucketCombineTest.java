/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.aggregate.function;

import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.BucketedSlidingWindow.BucketedSlidingWindowedDoubleFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.BucketedSlidingWindow.BucketedSlidingWindowedIntFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.BucketedSlidingWindow.BucketedSlidingWindowedLongFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.DoubleIdentityFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.DoubleMaxFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.DoubleMinFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.IntIdentityFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.IntMaxFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.IntMinFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.LongIdentityFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.LongMaxFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.LongMinFlowFunction;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

/**
 * An empty bucket of a sliding window contributes nothing: minimum, maximum and latest value come only from values
 * that arrived. A window of 3 buckets gets one value, then rolls four times with no input; the value is reported
 * for three rolls and then expires. A window with no values at all reports 0 for int and long and NaN for double. A
 * NaN that arrives is a value for the latest-value function; double max and min ignore NaN input.
 */
public class EmptyBucketCombineTest {

    private static final int BUCKETS = 3;

    /** One value, then four rolls with no input: what the window reports after each roll. */
    private static List<Integer> intAfterQuietRolls(BucketedSlidingWindowedIntFunction<?> window, int value) {
        window.aggregateInt(value);
        List<Integer> reported = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            window.roll();
            reported.add(window.getAsInt());
        }
        return reported;
    }

    private static List<Long> longAfterQuietRolls(BucketedSlidingWindowedLongFunction<?> window, long value) {
        window.aggregateLong(value);
        List<Long> reported = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            window.roll();
            reported.add(window.getAsLong());
        }
        return reported;
    }

    private static List<Double> doubleAfterQuietRolls(BucketedSlidingWindowedDoubleFunction<?> window, double... bucket) {
        for (double v : bucket) {
            window.aggregateDouble(v);
        }
        List<Double> reported = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            window.roll();
            reported.add(window.getAsDouble());
        }
        return reported;
    }

    /** The boxed route an object window over Integer uses. */
    private static List<Integer> boxedAfterQuietRolls(BucketedSlidingWindow<Integer, Integer, ?> window, int value) {
        window.aggregate(value);
        List<Integer> reported = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            window.roll();
            reported.add(window.get());
        }
        return reported;
    }

    // ---------------------------------------------------------------------------------------------
    // Fail before the fix: an empty bucket fed 0 (int, long) or NaN (double latest value)
    // ---------------------------------------------------------------------------------------------

    @Test
    public void intMaxIgnoresEmptyBuckets() {
        assertEquals(Arrays.asList(-5, -5, -5, 0),
                intAfterQuietRolls(new BucketedSlidingWindowedIntFunction<>(IntMaxFlowFunction::new, BUCKETS), -5));
        assertEquals(Arrays.asList(-5, -5, -5, 0),
                boxedAfterQuietRolls(new BucketedSlidingWindow<>(IntMaxFlowFunction::new, BUCKETS), -5));
    }

    @Test
    public void intMinIgnoresEmptyBuckets() {
        assertEquals(Arrays.asList(5, 5, 5, 0),
                intAfterQuietRolls(new BucketedSlidingWindowedIntFunction<>(IntMinFlowFunction::new, BUCKETS), 5));
        assertEquals(Arrays.asList(5, 5, 5, 0),
                boxedAfterQuietRolls(new BucketedSlidingWindow<>(IntMinFlowFunction::new, BUCKETS), 5));
    }

    @Test
    public void longMaxAndMinIgnoreEmptyBuckets() {
        assertEquals(Arrays.asList(-5L, -5L, -5L, 0L),
                longAfterQuietRolls(new BucketedSlidingWindowedLongFunction<>(LongMaxFlowFunction::new, BUCKETS), -5));
        assertEquals(Arrays.asList(5L, 5L, 5L, 0L),
                longAfterQuietRolls(new BucketedSlidingWindowedLongFunction<>(LongMinFlowFunction::new, BUCKETS), 5));
    }

    @Test
    public void intAndLongLatestValueIgnoreEmptyBuckets() {
        assertEquals(Arrays.asList(5, 5, 5, 0),
                intAfterQuietRolls(new BucketedSlidingWindowedIntFunction<>(IntIdentityFlowFunction::new, BUCKETS), 5));
        assertEquals(Arrays.asList(5, 5, 5, 0),
                boxedAfterQuietRolls(new BucketedSlidingWindow<>(IntIdentityFlowFunction::new, BUCKETS), 5));
        assertEquals(Arrays.asList(5L, 5L, 5L, 0L),
                longAfterQuietRolls(new BucketedSlidingWindowedLongFunction<>(LongIdentityFlowFunction::new, BUCKETS), 5));
    }

    @Test
    public void doubleLatestValueIgnoresEmptyBuckets() {
        assertEquals(Arrays.asList(5.0, 5.0, 5.0, Double.NaN), doubleAfterQuietRolls(
                new BucketedSlidingWindowedDoubleFunction<>(DoubleIdentityFlowFunction::new, BUCKETS), 5.0));
    }

    /** Buckets that never held a value are empty too; a fresh double bucket held 0.0, not NaN. */
    @Test
    public void aWindowWithNoValuesReportsTheEmptyValue() {
        BucketedSlidingWindowedIntFunction<IntMaxFlowFunction> intMax =
                new BucketedSlidingWindowedIntFunction<>(IntMaxFlowFunction::new, BUCKETS);
        BucketedSlidingWindowedIntFunction<IntIdentityFlowFunction> intLatest =
                new BucketedSlidingWindowedIntFunction<>(IntIdentityFlowFunction::new, BUCKETS);
        BucketedSlidingWindowedDoubleFunction<DoubleIdentityFlowFunction> doubleLatest =
                new BucketedSlidingWindowedDoubleFunction<>(DoubleIdentityFlowFunction::new, BUCKETS);
        BucketedSlidingWindowedDoubleFunction<DoubleMaxFlowFunction> doubleMax =
                new BucketedSlidingWindowedDoubleFunction<>(DoubleMaxFlowFunction::new, BUCKETS);
        for (int i = 0; i < 4; i++) {
            intMax.roll();
            intLatest.roll();
            doubleLatest.roll();
            doubleMax.roll();
            assertEquals(0, intMax.getAsInt());
            assertEquals(0, intLatest.getAsInt());
            assertEquals(Double.NaN, doubleLatest.getAsDouble(), 0.0);
            assertEquals(Double.NaN, doubleMax.getAsDouble(), 0.0);
        }
    }

    /** While the window fills, the buckets not yet written are empty and must not feed 0 into max. */
    @Test
    public void maxWhileTheWindowFills() {
        BucketedSlidingWindowedIntFunction<IntMaxFlowFunction> window =
                new BucketedSlidingWindowedIntFunction<>(IntMaxFlowFunction::new, BUCKETS);
        List<Integer> reported = new ArrayList<>();
        for (int v : new int[]{-3, -1, -7, -8, -9}) {
            window.aggregateInt(v);
            window.roll();
            reported.add(window.getAsInt());
        }
        assertEquals(Arrays.asList(-3, -1, -1, -1, -7), reported);
    }

    // ---------------------------------------------------------------------------------------------
    // Guards: pass before and after
    // ---------------------------------------------------------------------------------------------

    /** A NaN that arrives is the latest value; a later value in the same bucket replaces it. */
    @Test
    public void aNaNThatArrivesIsALatestValue() {
        assertEquals(Arrays.asList(Double.NaN, Double.NaN, Double.NaN, Double.NaN), doubleAfterQuietRolls(
                new BucketedSlidingWindowedDoubleFunction<>(DoubleIdentityFlowFunction::new, BUCKETS), 5.0, Double.NaN));
        assertEquals(5.0, doubleAfterQuietRolls(
                new BucketedSlidingWindowedDoubleFunction<>(DoubleIdentityFlowFunction::new, BUCKETS), Double.NaN, 5.0)
                .get(0), 0.0);
    }


    @Test
    public void doubleMaxAndMinAlreadyIgnoreEmptyBuckets() {
        assertEquals(Arrays.asList(-5.0, -5.0, -5.0, Double.NaN), doubleAfterQuietRolls(
                new BucketedSlidingWindowedDoubleFunction<>(DoubleMaxFlowFunction::new, BUCKETS), -5.0));
        assertEquals(Arrays.asList(5.0, 5.0, 5.0, Double.NaN), doubleAfterQuietRolls(
                new BucketedSlidingWindowedDoubleFunction<>(DoubleMinFlowFunction::new, BUCKETS), 5.0));
    }

    /** Every bucket holds a value: the latest value is the newest input. */
    @Test
    public void latestValueWithoutAnEmptyBucket() {
        BucketedSlidingWindowedIntFunction<IntIdentityFlowFunction> window =
                new BucketedSlidingWindowedIntFunction<>(IntIdentityFlowFunction::new, BUCKETS);
        List<Integer> reported = new ArrayList<>();
        for (int v = 1; v <= 5; v++) {
            window.aggregateInt(v);
            window.roll();
            reported.add(window.getAsInt());
        }
        assertEquals(Arrays.asList(1, 2, 3, 4, 5), reported);
    }

}
