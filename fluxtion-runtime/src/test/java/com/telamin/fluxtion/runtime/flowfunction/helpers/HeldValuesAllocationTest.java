/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.flowfunction.helpers;

import org.junit.Assume;
import org.junit.Test;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * A change filter keeping a copy of a list allocates nothing per value once warmed up: a list of 10 or of 1,000
 * elements, unchanged, changed, changed in place and changing size. A set and a map given the same keys are measured.
 */
public class HeldValuesAllocationTest {

    private static final int WARM_UP = 30_000;
    private static final int MEASURED = 10_000;

    private static com.sun.management.ThreadMXBean threadBean() {
        java.lang.management.ThreadMXBean bean = ManagementFactory.getThreadMXBean();
        Assume.assumeTrue("needs per-thread allocation accounting",
                bean instanceof com.sun.management.ThreadMXBean
                        && ((com.sun.management.ThreadMXBean) bean).isThreadAllocatedMemorySupported());
        com.sun.management.ThreadMXBean sun = (com.sun.management.ThreadMXBean) bean;
        sun.setThreadAllocatedMemoryEnabled(true);
        return sun;
    }

    /** The values a filter is given in turn, and how many of its answers are "changed". */
    private static final class Feed {
        final Object[] values;
        final Runnable before;

        Feed(Runnable before, Object... values) {
            this.values = values;
            this.before = before;
        }
    }

    /**
     * Gives the filter {@code rounds} values from the feed and counts the "changed" answers.
     */
    private static int run(Predicate<Object> filter, Feed feed, int rounds) {
        int changed = 0;
        Object[] values = feed.values;
        for (int i = 0; i < rounds; i++) {
            if (feed.before != null) {
                feed.before.run();
            }
            if (filter.test(values[i % values.length])) {
                changed++;
            }
        }
        return changed;
    }

    /** Bytes allocated on this thread per value, after a warm-up; checks the number of "changed" answers too. */
    private static double bytesPerValue(Predicate<Object> filter, Feed feed, int expectedChanged) {
        com.sun.management.ThreadMXBean bean = threadBean();
        run(filter, feed, WARM_UP);
        long tid = Thread.currentThread().getId();
        long before = bean.getThreadAllocatedBytes(tid);
        int changed = run(filter, feed, MEASURED);
        long bytes = bean.getThreadAllocatedBytes(tid) - before;
        assertEquals("changed answers", expectedChanged, changed);
        return bytes / (double) MEASURED;
    }

    private static Predicate<Object> hasChangedFilter() {
        Predicates.HasChanged filter = new Predicates.HasChanged();
        return filter::objChanged;
    }

    private static List<Object> list(int size, int offset) {
        List<Object> list = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            list.add(i == size - 1 ? Integer.valueOf(i + offset) : Integer.valueOf(i));
        }
        return list;
    }

    private static void assertNoAllocation(String what, Predicate<Object> filter, Feed feed, int expectedChanged) {
        double perValue = bytesPerValue(filter, feed, expectedChanged);
        System.out.println("HeldValuesAllocationTest " + what + ": " + perValue + " B/value");
        assertTrue(what + " must allocate nothing per value; measured " + perValue + " B/value", perValue < 1.0);
    }

    private static void listCases(int size) {
        List<Object> a = list(size, 0);
        List<Object> b = list(size, 5_000);
        assertNoAllocation("list of " + size + ", unchanged", hasChangedFilter(), new Feed(null, a), 0);
        assertNoAllocation("list of " + size + ", changed", hasChangedFilter(), new Feed(null, a, b), MEASURED);
        Integer x = 7_001;
        Integer y = 7_002;
        List<Object> inPlace = list(size, 0);
        int[] turn = {0};
        Runnable change = () -> inPlace.set(size - 1, (turn[0]++ & 1) == 0 ? x : y);
        assertNoAllocation("list of " + size + ", changed in place", hasChangedFilter(), new Feed(change, inPlace),
                MEASURED);
        List<Object> longer = list(size + 1, 0);
        assertNoAllocation("list of " + size + ", changing size", hasChangedFilter(), new Feed(null, a, longer),
                MEASURED);
    }

    @Test
    public void aListOfTenIsCopiedWithoutAllocating() {
        listCases(10);
    }

    @Test
    public void aListOfAThousandIsCopiedWithoutAllocating() {
        listCases(1_000);
    }

    /**
     * A map given the same keys again: measured and printed, not asserted. Its copy keeps the entries it holds, but
     * whether the iterators it walks with are optimised away depends on the compiler.
     */
    @Test
    public void aMapGivenTheSameKeysIsMeasured() {
        for (int size : new int[]{10, 1_000}) {
            Map<Object, Object> a = new HashMap<>();
            Map<Object, Object> b = new HashMap<>();
            for (int i = 0; i < size; i++) {
                a.put(i, i);
                b.put(i, i == 0 ? Integer.valueOf(9_000) : Integer.valueOf(i));
            }
            System.out.println("HeldValuesAllocationTest map of " + size + ", unchanged: "
                    + bytesPerValue(hasChangedFilter(), new Feed(null, a), 0) + " B/value");
            System.out.println("HeldValuesAllocationTest map of " + size + ", same keys, changed: "
                    + bytesPerValue(hasChangedFilter(), new Feed(null, a, b), MEASURED) + " B/value");
        }
    }

    /** A set's copy is cleared and refilled, an entry per element: measured and printed, not asserted. */
    @Test
    public void aSetGivenTheSameKeysIsMeasured() {
        for (int size : new int[]{10, 1_000}) {
            Set<Object> a = new HashSet<>(list(size, 0));
            Set<Object> b = new HashSet<>(list(size, 5_000));
            System.out.println("HeldValuesAllocationTest set of " + size + ", unchanged: "
                    + bytesPerValue(hasChangedFilter(), new Feed(null, a), 0) + " B/value");
            System.out.println("HeldValuesAllocationTest set of " + size + ", changed: "
                    + bytesPerValue(hasChangedFilter(), new Feed(null, a, b), MEASURED) + " B/value");
        }
    }
}
