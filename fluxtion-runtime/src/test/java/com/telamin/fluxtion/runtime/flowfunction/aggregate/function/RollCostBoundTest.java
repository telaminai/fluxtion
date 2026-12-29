/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.aggregate.function;

import com.telamin.fluxtion.runtime.flowfunction.aggregate.AggregateFlowFunction;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Rolling a sliding window by many buckets at once costs at most the bucket count plus one bucket rolls, and gives
 * the same result as rolling one bucket at a time: after that many rolls every bucket is empty.
 */
public class RollCostBoundTest {

    /** Sum of the inputs, as a list so that a stale bucket is visible; counts every combine. */
    public static final class CountingSum implements AggregateFlowFunction<Integer, String, CountingSum> {
        static long combines;
        private final List<Integer> values = new ArrayList<>();
        private final boolean invertible;

        CountingSum(boolean invertible) {
            this.invertible = invertible;
        }

        @Override public String reset() { values.clear(); return get(); }
        @Override public String get() { return values.toString(); }
        @Override public String aggregate(Integer input) { values.add(input); return get(); }
        @Override public void combine(CountingSum add) { combines++; values.addAll(add.values); }
        @Override public void deduct(CountingSum add) {
            values.subList(0, Math.min(add.values.size(), values.size())).clear();
        }
        @Override public boolean deductSupported() { return invertible; }
    }

    private static BucketedSlidingWindow<Integer, String, CountingSum> window(int buckets, boolean invertible) {
        return new BucketedSlidingWindow<>(() -> new CountingSum(invertible), buckets);
    }

    @Test
    public void aLongGapCostsAtMostTheBucketCountPlusOneRolls() {
        for (boolean invertible : new boolean[]{false, true}) {
            int buckets = 3;
            BucketedSlidingWindow<Integer, String, CountingSum> window = window(buckets, invertible);
            window.aggregate(5);
            window.roll();
            CountingSum.combines = 0;
            window.roll(10_000_000);
            long bound = (long) (buckets + 1) * (buckets + 2);
            assertTrue((invertible ? "invertible" : "non-invertible") + ": " + CountingSum.combines
                       + " combines for one roll of 10^7 buckets, bound " + bound, CountingSum.combines <= bound);
            assertEquals("[]", window.get());
            assertTrue(window.isAllBucketsFilled());
        }
    }

    /** Guard: rolling n buckets at once equals rolling one bucket n times, for n around the bucket count. */
    @Test
    public void aMultiBucketRollEqualsSingleRolls() {
        for (boolean invertible : new boolean[]{false, true}) {
            for (int buckets = 1; buckets <= 4; buckets++) {
                for (int n = 0; n <= buckets + 3; n++) {
                    BucketedSlidingWindow<Integer, String, CountingSum> once = window(buckets, invertible);
                    BucketedSlidingWindow<Integer, String, CountingSum> single = window(buckets, invertible);
                    for (int v = 1; v <= buckets; v++) {
                        once.aggregate(v);
                        once.roll();
                        single.aggregate(v);
                        single.roll();
                    }
                    once.aggregate(9);
                    single.aggregate(9);
                    once.roll(n);
                    for (int i = 0; i < n; i++) {
                        single.roll();
                    }
                    String what = (invertible ? "invertible" : "non-invertible") + ", " + buckets + " buckets, roll " + n;
                    assertEquals(what, single.get(), once.get());
                    assertEquals(what, single.isAllBucketsFilled(), once.isAllBucketsFilled());
                    once.aggregate(7);
                    single.aggregate(7);
                    once.roll();
                    single.roll();
                    assertEquals(what + ", then one more", single.get(), once.get());
                }
            }
        }
    }
}
