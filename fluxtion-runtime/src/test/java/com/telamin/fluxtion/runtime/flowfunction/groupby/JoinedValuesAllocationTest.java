/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.flowfunction.groupby;

import org.junit.Assume;
import org.junit.Test;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * The copy a join keeps of a list side, alone or in a joined pair, allocates nothing once warmed up.
 */
public class JoinedValuesAllocationTest {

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

    private static List<Object> list(int size, int last) {
        List<Object> list = new ArrayList<>(size);
        for (int i = 0; i < size - 1; i++) {
            list.add(i);
        }
        list.add(last);
        return list;
    }

    /** Keeps each value in turn into the last copy; returns the bytes allocated per copy after a warm-up. */
    private static double bytesPerCopy(Object[] values) {
        com.sun.management.ThreadMXBean bean = threadBean();
        Object kept = null;
        for (int i = 0; i < WARM_UP; i++) {
            kept = JoinedValues.keep(values[i % values.length], kept);
        }
        long tid = Thread.currentThread().getId();
        long before = bean.getThreadAllocatedBytes(tid);
        for (int i = 0; i < MEASURED; i++) {
            Object next = JoinedValues.keep(values[i % values.length], kept);
            assertSame("the copy's storage is reused", kept, next);
        }
        long bytes = bean.getThreadAllocatedBytes(tid) - before;
        assertEquals(values[(MEASURED - 1) % values.length], kept);
        return bytes / (double) MEASURED;
    }

    @Test
    public void theCopyOfAListSideAllocatesNothing() {
        for (int size : new int[]{10, 1_000}) {
            Integer other = 9_000;
            double alone = bytesPerCopy(new Object[]{list(size, size - 1), list(size, other)});
            System.out.println("JoinedValuesAllocationTest list side of " + size + ": " + alone + " B/copy");
            assertTrue("a list side of " + size + " must be copied without allocating; measured " + alone
                    + " B/copy", alone < 1.0);
            MutableTuple<Object, Object> first = new MutableTuple<>(list(size, size - 1), "x");
            MutableTuple<Object, Object> second = new MutableTuple<>(list(size, other), "x");
            double pair = bytesPerCopy(new Object[]{first, second});
            System.out.println("JoinedValuesAllocationTest pair with a list side of " + size + ": " + pair
                    + " B/copy");
            assertTrue("a pair with a list side of " + size + " must be copied without allocating; measured " + pair
                    + " B/copy", pair < 1.0);
        }
    }
}
