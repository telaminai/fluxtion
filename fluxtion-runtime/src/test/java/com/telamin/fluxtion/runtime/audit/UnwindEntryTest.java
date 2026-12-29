/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.audit;

import com.telamin.fluxtion.runtime.audit.EventLogControlEvent.LogLevel;
import com.telamin.fluxtion.runtime.time.Clock;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * {@code unwindStarted()}: where the direction turns, the next value written starts a new node entry, even for the
 * node that wrote last, so a node's forward values and the values its after-methods write are never in one entry.
 * In a text record the open entry is closed; in a binary record a trace entry is put before the first value written
 * after the turn when it would otherwise follow an entry of the same node. Nothing else changes.
 */
public class UnwindEntryTest {

    private static Clock clock() {
        Clock clock = new Clock();
        clock.init();
        return clock;
    }

    private static LogRecord text() {
        LogRecord r = new LogRecord(clock(), LogLevel.INFO);
        r.triggerObject(new Object());
        return r;
    }

    private static BinaryLogRecord binary() {
        BinaryLogRecord r = new BinaryLogRecord(clock(), 4096);
        r.updateLogLevel(LogLevel.INFO);
        r.triggerObject(new Object());
        return r;
    }

    private static EventLogger logger(LogRecord record, String node) {
        EventLogger logger = record instanceof BinaryLogRecord
                ? new BinaryEventLogger((BinaryLogRecord) record, node)
                : new EventLogger(record, node);
        logger.setLevel(LogLevel.INFO);
        return logger;
    }

    /** The {@code - node: { ... }} lines of a closed text record. */
    private static List<String> entries(LogRecord r) {
        List<String> out = new ArrayList<>();
        for (String line : r.asCharSequence().toString().split("\n")) {
            if (line.startsWith("        - ")) {
                out.add(line.substring("        - ".length()));
            }
        }
        return out;
    }

    /** A closed binary record's entries, one per wire entry: {@code node key=value}, or {@code node TRACE}. */
    private static List<String> wire(BinaryLogRecord r) {
        String[] dictionary = r.dictionary();
        List<String> out = new ArrayList<>();
        long[] slots = r.slots();
        for (int i = 0; i < r.length() / 8; i += 2) {
            String node = dictionary[BinaryRecordDecoder.nodeId(slots[i])];
            int tag = BinaryRecordDecoder.tag(slots[i]);
            if (tag == BinaryRecordDecoder.TAG_TRACE) {
                out.add(node + " TRACE");
            } else {
                int value = (int) slots[i + 1];
                out.add(node + " " + dictionary[BinaryRecordDecoder.keyId(slots[i])] + "="
                        + (tag == BinaryRecordDecoder.TAG_INT ? String.valueOf(value) : dictionary[value]));
            }
        }
        return out;
    }

    private static List<String> list(String... s) {
        return java.util.Arrays.asList(s);
    }

    // ------------------------------------------------------------------------------------------------- text

    @Test
    public void text_sameNodeAfterTheTurnStartsANewEntry() {
        LogRecord r = text();
        EventLogger c = logger(r, "c");
        c.info("fwd", "c");
        r.unwindStarted();
        c.info("afterTrigger", "c");
        assertTrue(r.terminateRecord());
        assertEquals(list("c: { fwd: c}", "c: { afterTrigger: c}"), entries(r));
    }

    @Test
    public void text_withoutTheTurnOneEntry() {
        LogRecord r = text();
        EventLogger c = logger(r, "c");
        c.info("fwd", "c");
        c.info("afterTrigger", "c");
        r.terminateRecord();
        assertEquals(list("c: { fwd: c, afterTrigger: c}"), entries(r));
    }

    @Test
    public void text_aTurnWithNoOpenEntryChangesNothing() {
        LogRecord r = text();
        EventLogger c = logger(r, "c");
        r.unwindStarted();
        c.info("afterEvent", "c");
        r.terminateRecord();
        assertEquals(list("c: { afterEvent: c}"), entries(r));
    }

    @Test
    public void text_anotherNodeAfterTheTurnAsBefore() {
        LogRecord r = text();
        logger(r, "c").info("fwd", "c");
        r.unwindStarted();
        logger(r, "b").info("afterTrigger", "b");
        r.terminateRecord();
        assertEquals(list("c: { fwd: c}", "b: { afterTrigger: b}"), entries(r));
    }

    @Test
    public void text_twoTurnsInARowAreOne() {
        LogRecord r = text();
        EventLogger c = logger(r, "c");
        c.info("fwd", "c");
        r.unwindStarted();
        r.unwindStarted();
        c.info("afterEvent", "c");
        r.terminateRecord();
        assertEquals(list("c: { fwd: c}", "c: { afterEvent: c}"), entries(r));
    }

    @Test
    public void text_eachTurnStartsAnEntry() {
        LogRecord r = text();
        EventLogger c = logger(r, "c");
        c.info("fwd", "c");
        r.unwindStarted();
        c.info("afterTrigger", "c");
        r.unwindStarted();
        c.info("afterEvent", "c");
        r.terminateRecord();
        assertEquals(list("c: { fwd: c}", "c: { afterTrigger: c}", "c: { afterEvent: c}"), entries(r));
    }

    /** A record whose only values were written before the turn is still a record with values, and closes once. */
    @Test
    public void text_closedRightAfterTheTurn() {
        LogRecord r = text();
        logger(r, "c").info("fwd", "c");
        r.unwindStarted();
        assertTrue("the record logged a value", r.terminateRecord());
        String s = r.asCharSequence().toString();
        assertTrue(s, s.contains("\n        - c: { fwd: c}\n    endTime: "));
    }

    @Test
    public void text_aTraceAfterTheTurnClosesTheEntryOnce() {
        LogRecord r = text();
        EventLogger c = logger(r, "c");
        c.info("fwd", "c");
        r.unwindStarted();
        c.logNodeInvocation(LogLevel.INFO);
        c.info("afterTrigger", "c");
        r.terminateRecord();
        assertEquals(list("c: { fwd: c}", "c: { afterTrigger: c}"), entries(r));
    }

    @Test
    public void text_clearForgetsTheTurn() {
        LogRecord r = text();
        EventLogger c = logger(r, "c");
        c.info("fwd", "c");
        r.unwindStarted();
        r.clear();
        r.triggerObject(new Object());
        c.info("fwd", "c");
        c.info("more", "c");
        r.terminateRecord();
        assertEquals(list("c: { fwd: c, more: c}"), entries(r));
    }

    // ----------------------------------------------------------------------------------------------- binary

    @Test
    public void binary_sameNodeAfterTheTurnGetsATraceEntryFirst() {
        BinaryLogRecord r = binary();
        EventLogger c = logger(r, "c");
        c.info("fwd", 1);
        r.unwindStarted();
        c.info("afterTrigger", 2);
        assertTrue(r.terminateRecord());
        assertEquals(list("c fwd=1", "c TRACE", "c afterTrigger=2"), wire(r));
    }

    @Test
    public void binary_withoutTheTurnNothingAdded() {
        BinaryLogRecord r = binary();
        EventLogger c = logger(r, "c");
        c.info("fwd", 1);
        c.info("afterTrigger", 2);
        r.terminateRecord();
        assertEquals(list("c fwd=1", "c afterTrigger=2"), wire(r));
    }

    @Test
    public void binary_anotherNodeAfterTheTurnNothingAdded() {
        BinaryLogRecord r = binary();
        logger(r, "c").info("fwd", 1);
        r.unwindStarted();
        logger(r, "b").info("afterTrigger", 2);
        r.terminateRecord();
        assertEquals(list("c fwd=1", "b afterTrigger=2"), wire(r));
    }

    @Test
    public void binary_aTraceAlreadyThereNothingAdded() {
        BinaryLogRecord r = binary();
        EventLogger c = logger(r, "c");
        c.info("fwd", 1);
        r.unwindStarted();
        c.logNodeInvocation(LogLevel.INFO);
        c.info("afterTrigger", 2);
        r.terminateRecord();
        assertEquals(list("c fwd=1", "c TRACE", "c afterTrigger=2"), wire(r));
    }

    @Test
    public void binary_aTurnWithNothingBeforeOrAfterAddsNothing() {
        BinaryLogRecord r = binary();
        EventLogger c = logger(r, "c");
        r.unwindStarted();
        c.info("afterEvent", 1);
        r.unwindStarted();
        r.terminateRecord();
        assertEquals(list("c afterEvent=1"), wire(r));
    }

    @Test
    public void binary_eachTurnIsKept() {
        BinaryLogRecord r = binary();
        EventLogger c = logger(r, "c");
        c.info("fwd", 1);
        r.unwindStarted();
        c.info("afterTrigger", 2);
        r.unwindStarted();
        c.info("afterEvent", 3);
        r.terminateRecord();
        assertEquals(list("c fwd=1", "c TRACE", "c afterTrigger=2", "c TRACE", "c afterEvent=3"), wire(r));
    }

    @Test
    public void binary_closingTwiceAddsOneTrace() {
        BinaryLogRecord r = binary();
        EventLogger c = logger(r, "c");
        c.info("fwd", 1);
        r.unwindStarted();
        c.info("afterEvent", 2);
        r.terminateRecord();
        r.terminateRecord();
        assertEquals(list("c fwd=1", "c TRACE", "c afterEvent=2"), wire(r));
    }

    @Test
    public void binary_clearForgetsTheTurn() {
        BinaryLogRecord r = binary();
        EventLogger c = logger(r, "c");
        c.info("fwd", 1);
        r.unwindStarted();
        r.clear();
        r.triggerObject(new Object());
        c.info("fwd", 1);
        c.info("more", 2);
        r.terminateRecord();
        assertEquals(list("c fwd=1", "c more=2"), wire(r));
    }

    /** Each reset forgets the turn on its own: clear() without a new header, then the same node twice. */
    @Test
    public void binary_clearAloneForgetsTheTurn() {
        BinaryLogRecord r = binary();
        EventLogger c = logger(r, "c");
        c.info("fwd", 1);
        r.unwindStarted();
        r.clear();
        c.info("fwd", 1);
        c.info("more", 2);
        r.terminateRecord();
        assertEquals(list("c fwd=1", "c more=2"), wire(r));
    }

    /** A new header without clear() forgets the turn too. */
    @Test
    public void binary_aHeaderAloneForgetsTheTurn() {
        BinaryLogRecord r = binary();
        EventLogger c = logger(r, "c");
        c.info("fwd", 1);
        r.unwindStarted();
        r.triggerObject(new Object());
        c.info("fwd", 1);
        c.info("more", 2);
        r.terminateRecord();
        assertEquals(list("c fwd=1", "c more=2"), wire(r));
    }

    /** The failure marker stays the last entry of a failed record. */
    @Test
    public void binary_failureMarkerStaysLast() {
        BinaryLogRecord r = binary();
        EventLogger c = logger(r, "c");
        c.info("fwd", 1);
        r.unwindStarted();
        c.info("afterEvent", 2);
        r.failed(IllegalStateException.class.getName());
        r.terminateRecord();
        List<String> wire = wire(r);
        assertEquals(list("c fwd=1", "c TRACE", "c afterEvent=2"), wire.subList(0, 3));
        assertEquals(BinaryRecordDecoder.FAILURE_NODE + " " + BinaryRecordDecoder.FAILURE_KEY + "="
                + IllegalStateException.class.getName(), wire.get(3));
    }

    /** A record with no room for the trace entry is refused as any other full record is, never written short. */
    @Test
    public void binary_noRoomForTheTraceIsAnOverflow() {
        BinaryLogRecord r = new BinaryLogRecord(clock(), 16); // four slots: two entries
        r.updateLogLevel(LogLevel.INFO);
        r.triggerObject(new Object());
        EventLogger c = logger(r, "c");
        c.info("fwd", 1);
        r.unwindStarted();
        c.info("afterEvent", 2);
        assertFalse(r.overflowed());
        r.terminateRecord();
        assertTrue(r.overflowed());
    }

    // ------------------------------------------------------------------------------------- the event log

    @Test
    public void eventLogManager_startsANewEntryAtTheTurn() {
        List<String> published = new ArrayList<>();
        EventLogManager manager = new EventLogManager(r -> published.addAll(entries(r))).tracingOff();
        manager.clock = clock();
        manager.init();
        Node node = new Node();
        manager.nodeRegistered(node, "c");
        manager.eventReceived(new Object());
        node.logger.info("fwd", "c");
        manager.unwindStarted();
        node.logger.info("afterEvent", "c");
        manager.processingComplete();
        assertEquals(list("c: { fwd: c}", "c: { afterEvent: c}"), published);
    }

    /** An auditor written before the callback existed is untouched by it. */
    @Test
    public void auditorDefaultDoesNothing() {
        Auditor auditor = (node, name) -> {
        };
        auditor.unwindStarted();
    }

    static final class Node implements EventLogSource {
        EventLogger logger = NullEventLogger.INSTANCE;

        @Override
        public void setLogger(EventLogger log) {
            logger = log;
        }
    }
}
