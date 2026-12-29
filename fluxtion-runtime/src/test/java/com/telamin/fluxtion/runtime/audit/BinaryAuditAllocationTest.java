/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.audit;

import com.telamin.fluxtion.runtime.time.Clock;
import com.telamin.fluxtion.runtime.time.ClockStrategy;
import org.junit.Assume;
import org.junit.Test;

import java.io.OutputStream;
import java.lang.management.ManagementFactory;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * An audited event that logs only literals and primitives allocates nothing, through the manager, the per-node
 * logger, the record and the writer - before the dictionary is full and after it, including a literal key first
 * seen after it, which is written as the marker on every event.
 */
public class BinaryAuditAllocationTest {

    private static final int EVENTS = 20_000;

    /** Discards bytes, so the measurement is the audit path's and not a buffer's. */
    static final class Discard extends OutputStream {
        long bytes;

        @Override
        public void write(int b) {
            bytes++;
        }

        @Override
        public void write(byte[] b, int off, int len) {
            bytes += len;
        }
    }

    static final class Tick { }

    private static com.sun.management.ThreadMXBean threadBean() {
        java.lang.management.ThreadMXBean bean = ManagementFactory.getThreadMXBean();
        Assume.assumeTrue("needs per-thread allocation accounting",
                bean instanceof com.sun.management.ThreadMXBean
                        && ((com.sun.management.ThreadMXBean) bean).isThreadAllocatedMemorySupported());
        com.sun.management.ThreadMXBean sun = (com.sun.management.ThreadMXBean) bean;
        sun.setThreadAllocatedMemoryEnabled(true);
        return sun;
    }

    private static final class Graph {
        final Discard sink = new Discard();
        final BinaryLogWriter writer = new BinaryLogWriter(sink);
        final EventLogManager manager;
        EventLogger node;
        BinaryLogRecord record;

        Graph() {
            manager = new EventLogManager(r -> {
                record = (BinaryLogRecord) r;
                writer.processLogRecord(r);
            }).tracingOff().binaryRecord(true);
            Clock clock = new Clock();
            clock.init();
            final long[] now = {1_700_000_000_000L};
            clock.setClockStrategy(new ClockStrategy.ClockStrategyEvent(() -> now[0]++));
            manager.clock = clock;
            manager.init();
            manager.nodeRegistered((EventLogSource) l -> node = l, "pricer");
        }

        /** One event: every primitive overload, a char, and a String literal value. Allocates nothing itself. */
        void event(Tick tick, int i, boolean lateKey) {
            manager.eventReceived(tick);
            node.info("price", 1.5 + i);
            node.info("qty", i);
            node.info("notional", (long) i * 1_000_000_007L);
            node.info("live", (i & 1) == 0);
            node.info("side", 'B');
            node.info("venue", "XLON");
            if (lateKey) {
                node.info("lateKey", i);
            }
            manager.processingComplete();
        }

        double bytesPerEvent(com.sun.management.ThreadMXBean bean, Tick tick, boolean lateKey) {
            long before = bean.getThreadAllocatedBytes(Thread.currentThread().getId());
            for (int i = 0; i < EVENTS; i++) {
                event(tick, i, lateKey);
            }
            return (bean.getThreadAllocatedBytes(Thread.currentThread().getId()) - before) / (double) EVENTS;
        }
    }

    @Test
    public void literalsAndPrimitivesAllocateNothingPerEvent() {
        com.sun.management.ThreadMXBean bean = threadBean();
        Graph g = new Graph();
        Tick tick = new Tick();
        g.bytesPerEvent(bean, tick, false);   // warm-up: the first event defines the names
        double perEvent = g.bytesPerEvent(bean, tick, false);
        assertTrue("literals and primitives must allocate nothing; measured " + perEvent + " B/event",
                perEvent < 1.0);
        assertEquals(0, g.record.notRecorded());
    }

    @Test
    public void afterTheDictionaryIsFullLiteralsAndPrimitivesStillAllocateNothing() {
        com.sun.management.ThreadMXBean bean = threadBean();
        Graph g = new Graph();
        Tick tick = new Tick();
        g.bytesPerEvent(bean, tick, false);
        // fill the record's dictionary with different values, as an unbounded producer would
        for (int i = 0; i < Short.MAX_VALUE; i++) {
            g.manager.eventReceived(tick);
            g.node.info("orderId", "o-" + i);
            g.manager.processingComplete();
        }
        assertTrue(g.record.dictionaryFull());
        g.bytesPerEvent(bean, tick, true);    // warm-up of the marker path: the late key resolves once
        long lostBefore = g.record.notRecorded();
        double perEvent = g.bytesPerEvent(bean, tick, true);
        assertTrue("after the dictionary is full, literals and primitives must still allocate nothing; measured "
                + perEvent + " B/event", perEvent < 1.0);
        assertEquals("the late key is written as the marker on every event", lostBefore + EVENTS,
                g.record.notRecorded());
        assertEquals(g.record.notRecorded(), g.writer.notRecorded());
    }
}
