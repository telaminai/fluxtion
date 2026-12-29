/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.audit;

import com.telamin.fluxtion.runtime.audit.EventLogControlEvent.LogLevel;
import com.telamin.fluxtion.runtime.time.Clock;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.telamin.fluxtion.runtime.audit.BinaryLogFile.NOT_RECORDED;
import static org.junit.Assert.*;

/**
 * When the ids really run out - unbounded DIFFERENT text values - the audit must not fail the event.
 *
 * <p>Both dictionaries are covered: the record's (ids 1 to 32,766, with 32,767 kept for the marker) and the file's
 * (ids 1 to 65,534, with 65,535 kept for the marker). Text that cannot be given an id is written as
 * {@link BinaryLogFile#NOT_RECORDED}; an entry whose node or key cannot be named carries the marker as key and
 * value, so its value is never shown under a name it was not logged with. Each lost entry is counted, by the record,
 * the writer and the reader alike; a lost event type is counted per event cycle by the record and per record written
 * by the writer and the reader. An id is never reused for another text.
 */
public class BinaryAuditDictionaryFullTest {

    private static final int RECORD_IDS = Short.MAX_VALUE - 1;   // 32,766 names a record can allocate

    private static Clock clock() {
        Clock clock = new Clock();
        clock.init();
        return clock;
    }

    /** One record as the reader delivers it. */
    static final class Rec {
        final String eventType;
        final List<String[]> entries = new ArrayList<>();   // node, key, value, tag

        Rec(String eventType) {
            this.eventType = eventType;
        }

        String[] entry(int i) {
            return entries.get(i);
        }
    }

    static final class Read {
        final List<Rec> records = new ArrayList<>();
        final Map<Integer, String> defined = new HashMap<>();
        BinaryLogReader.Result result;
    }

    static Read read(byte[] file) throws Exception {
        Read read = new Read();
        List<String> names = new ArrayList<>();
        read.result = BinaryLogReader.read(file, new BinaryLogReader.Visitor() {
            @Override
            public void onDictionaryEntry(int id, String name) {
                assertNull("id " + id + " defined twice", read.defined.put(id, name));
                while (names.size() <= id) names.add(null);
                names.set(id, name);
            }

            @Override
            public boolean onRecord(int a, String type, long c, long d, long e, int f) {
                read.records.add(new Rec(type));
                return true;
            }

            @Override
            public void onEntry(int nodeId, String node, int keyId, String key, int tag, long bits) {
                String value = BinaryRecordDecoder.renderValue(tag, bits, id -> id < names.size() ? names.get(id) : null);
                read.records.get(read.records.size() - 1).entries.add(
                        new String[]{node, key, value, Integer.toString(tag)});
            }
        });
        return read;
    }

    /** A manager wired as a generated processor wires it, with the sink captured so the record can be asked. */
    static final class Processor {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        final BinaryLogWriter writer = new BinaryLogWriter(out);
        final EventLogManager manager;
        final Map<String, EventLogger> loggers = new HashMap<>();
        BinaryLogRecord lastPublished;

        Processor(String... nodes) {
            manager = new EventLogManager(record -> {
                lastPublished = (BinaryLogRecord) record;
                writer.processLogRecord(record);
            }).tracingOff().binaryRecord(true);
            manager.clock = clock();
            manager.init();
            for (String node : nodes) {
                manager.nodeRegistered((EventLogSource) l -> loggers.put(node, l), node);
            }
        }

        EventLogger log(String node) {
            return loggers.get(node);
        }

        void event(Object event, Runnable body) {
            manager.eventReceived(event);
            body.run();
            manager.processingComplete();
        }
    }

    // ---- the record's dictionary ---------------------------------------------------------------------------------

    /**
     * 40,000 events, each logging a different text value and a number. The processor keeps running; every value
     * that got an id reads as logged; after that the text value reads as the marker and the number is still right;
     * the record, the writer, the reader and AuditLogTool all count the same losses.
     */
    @Test
    public void differentValuesPastTheRecordsIdsKeepEventsRunning() throws Exception {
        Processor p = new Processor("source");
        int events = 40_000;
        for (int i = 0; i < events; i++) {
            final int n = i;
            p.event("tick", () -> {
                p.log("source").info("order", ("order-" + n));
                p.log("source").info("qty", n);
            });
        }
        assertEquals(events, p.writer.recordsWritten());
        Read read = read(p.out.toByteArray());
        assertEquals(events, read.records.size());
        int recorded = 0;
        for (int i = 0; i < events; i++) {
            Rec r = read.records.get(i);
            assertEquals("java.lang.String", r.eventType);
            String[] order = r.entry(0);
            assertEquals("source", order[0]);
            assertEquals("order", order[1]);
            if (order[2].equals(NOT_RECORDED)) {
                assertTrue("once full, every later new value is the marker", recorded > 0);
            } else {
                assertEquals("an id is never reused: entry " + i, "order-" + i, order[2]);
                assertEquals("values get ids in order until they run out", i, recorded);
                recorded++;
            }
            assertArrayEquals(new String[]{"source", "qty", Integer.toString(i), "3"}, r.entry(1));
        }
        // node, two keys and the event type took four of the record's ids
        assertEquals(RECORD_IDS - 4, recorded);
        long lost = events - recorded;
        assertEquals(lost, p.lastPublished.notRecorded());
        assertEquals(lost, p.writer.notRecorded());
        assertEquals(lost, read.result.notRecorded);
        assertEquals(0, read.result.unresolvedIds);
        assertEquals(0, read.result.redefinedIds);

        Path file = Files.createTempFile("full", ".flxa");
        Files.write(file, p.out.toByteArray());
        String stats = AuditValueCases.toolOutput(file, "--stats", "--sink", "null");
        Files.delete(file);
        assertTrue(stats, stats.contains("not recorded      : " + lost));
    }

    /** The same through the Object overload: different texts, as a toString() of a mutable holder produces. */
    @Test
    public void differentObjectTextPastTheRecordsIdsIsTheMarker() throws Exception {
        BinaryLogRecord r = new BinaryLogRecord(clock(), 64);
        r.updateLogLevel(LogLevel.INFO);
        java.util.concurrent.atomic.AtomicLong counter = new java.util.concurrent.atomic.AtomicLong();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        BinaryLogWriter w = new BinaryLogWriter(out);
        for (int i = 0; i < 33_000; i++) {
            r.triggerObject("tick");
            counter.incrementAndGet();
            r.addRecord("node", "count", (Object) counter);   // the holder: its toString() changes
            r.terminateRecord();
            w.processLogRecord(r);
            r.clear();
        }
        Read read = read(out.toByteArray());
        assertEquals("1", read.records.get(0).entry(0)[2]);
        assertEquals(NOT_RECORDED, read.records.get(32_999).entry(0)[2]);
        assertEquals(Integer.toString(BinaryRecordDecoder.TAG_OBJECT), read.records.get(32_999).entry(0)[3]);
        assertTrue(r.notRecorded() > 0);
        assertEquals(r.notRecorded(), read.result.notRecorded);
    }

    /**
     * A key, a node name and an event type first seen after the record's ids ran out: nothing is attributed to the
     * wrong name. A new key under a known node keeps the node and loses the key and the value; a new node loses all
     * three; a new event type is the marker and its entries are still right. Entries of known names in the same
     * record are untouched, on the String path and on the id path a generated processor takes.
     */
    @Test
    public void aKeyANodeNameAndAnEventTypeFirstSeenAfterExhaustion() throws Exception {
        Processor p = new Processor("source");
        for (int i = 0; i < RECORD_IDS; i++) {
            final int n = i;
            p.event("tick", () -> p.log("source").info("order", ("order-" + n)));
        }
        long lostBefore = p.lastPublished.notRecorded();
        assertTrue("the fixture filled the record", lostBefore > 0);
        // a node registered now resolves its id on the full record, as a node added at run time would
        p.manager.nodeRegistered((EventLogSource) l -> p.loggers.put("lateNode", l), "lateNode");
        p.event("tick", () -> {
            p.log("source").info("qty", 7);                 // known node, new key, id path
            p.log("source").info("order", "order-0");   // known node, known key, known value
            p.log("lateNode").info("order", 9.5);           // new node, known key, id path
            p.log("lateNode").info("order", "x");   // new node, String path
        });
        p.event(new LateEvent(), () -> p.log("source").info("order", "order-1"));

        BinaryLogRecord direct = new BinaryLogRecord(clock(), 64);
        direct.updateLogLevel(LogLevel.INFO);
        direct.triggerObject("tick");
        for (int i = 0; i < RECORD_IDS; i++) {
            direct.addRecord("n", "k", (CharSequence) ("v" + i));
            direct.clear();
        }
        direct.addRecord("n", "k", 1);
        direct.addRecord("n", "newKey", 2.5);
        direct.addRecord("newNode", "k", true);
        direct.addTrace("newNode");
        direct.addTrace("n");
        direct.terminateRecord();

        Read read = read(p.out.toByteArray());
        Rec late = read.records.get(read.records.size() - 2);
        assertArrayEquals(new String[]{"source", NOT_RECORDED, NOT_RECORDED, "6"}, late.entry(0));
        assertArrayEquals(new String[]{"source", "order", "order-0", "5"}, late.entry(1));
        assertArrayEquals(new String[]{NOT_RECORDED, NOT_RECORDED, NOT_RECORDED, "6"}, late.entry(2));
        assertArrayEquals(new String[]{NOT_RECORDED, NOT_RECORDED, NOT_RECORDED, "6"}, late.entry(3));
        Rec lateEvent = read.records.get(read.records.size() - 1);
        assertEquals(NOT_RECORDED, lateEvent.eventType);
        assertArrayEquals(new String[]{"source", "order", "order-1", "5"}, lateEvent.entry(0));
        assertEquals("three entries and one event type", lostBefore + 4, p.lastPublished.notRecorded());
        assertEquals(p.lastPublished.notRecorded(), read.result.notRecorded);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new BinaryLogWriter(out).processLogRecord(direct);
        Rec d = read(out.toByteArray()).records.get(0);
        assertArrayEquals(new String[]{"n", "k", "1", "3"}, d.entry(0));
        assertArrayEquals(new String[]{"n", NOT_RECORDED, NOT_RECORDED, "6"}, d.entry(1));
        assertArrayEquals(new String[]{NOT_RECORDED, NOT_RECORDED, NOT_RECORDED, "6"}, d.entry(2));
        assertArrayEquals("a trace of an unnamed node is not a trace of anything",
                new String[]{NOT_RECORDED, NOT_RECORDED, NOT_RECORDED, "6"}, d.entry(3));
        assertArrayEquals(new String[]{"n", null, "", "8"}, d.entry(4));
    }

    public static final class LateEvent { }

    /**
     * A graph with more node names than the record has ids fills the record at registration: the nodes registered
     * first keep their names, every key first used after that is the marker, and so is that entry's value. The
     * processor runs, nothing is attributed to the wrong name, and every loss is counted.
     */
    @Test
    public void moreNodeNamesThanTheRecordHasIds() throws Exception {
        String[] nodes = new String[RECORD_IDS + 4];
        for (int i = 0; i < nodes.length; i++) {
            nodes[i] = "node-" + i;
        }
        Processor p = new Processor(nodes);
        String last = nodes[nodes.length - 1];
        p.event("tick", () -> {
            p.log("node-0").info("qty", 7);
            p.log(last).info("qty", 8);
        });
        Rec r = read(p.out.toByteArray()).records.get(0);
        assertEquals(NOT_RECORDED, r.eventType);
        assertArrayEquals(new String[]{"node-0", NOT_RECORDED, NOT_RECORDED, "6"}, r.entry(0));
        assertArrayEquals(new String[]{NOT_RECORDED, NOT_RECORDED, NOT_RECORDED, "6"}, r.entry(1));
        assertEquals("two entries and the event type", 3, p.writer.notRecorded());
        assertEquals(3, p.lastPublished.notRecorded());
    }

    /** No id is reused: every id the record allocated still names its first text, and the marker has its own. */
    @Test
    public void anIdIsNeverReusedForAnotherText() {
        BinaryLogRecord r = new BinaryLogRecord(clock(), 64);
        r.updateLogLevel(LogLevel.INFO);
        r.triggerObject("tick");
        for (int i = 0; i < RECORD_IDS + 100; i++) {
            r.addRecord("n", "k", (CharSequence) ("v" + i));
            r.clear();
        }
        String[] dict = r.dictionary();
        assertEquals(Short.MAX_VALUE + 1, dict.length);
        assertEquals(NOT_RECORDED, dict[Short.MAX_VALUE]);
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int id = 1; id < dict.length; id++) {
            assertNotNull("id " + id, dict[id]);
            assertTrue("id " + id + " names a text no other id names", seen.add(dict[id]));
        }
        assertEquals("v0", dict[4]);
        assertEquals("tick's class, n, k, then the values", "v" + (RECORD_IDS - 4), dict[RECORD_IDS]);
    }

    /** Ids running out in the middle of a record: the entries before the boundary keep their values. */
    @Test
    public void idsRunningOutMidRecordKeepTheEntriesBeforeTheBoundary() throws Exception {
        BinaryLogRecord r = new BinaryLogRecord(clock(), (RECORD_IDS + 10) * 16 + 64);
        r.updateLogLevel(LogLevel.INFO);
        r.triggerObject("tick");
        for (int i = 0; i < RECORD_IDS + 10; i++) {
            r.addRecord("n", "k", (CharSequence) ("v" + i));
        }
        r.terminateRecord();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new BinaryLogWriter(out).processLogRecord(r);
        Rec rec = read(out.toByteArray()).records.get(0);
        int ids = RECORD_IDS - 3;
        for (int i = 0; i < ids; i++) {
            assertEquals("v" + i, rec.entry(i)[2]);
        }
        for (int i = ids; i < RECORD_IDS + 10; i++) {
            assertEquals(NOT_RECORDED, rec.entry(i)[2]);
        }
        assertEquals(13, r.notRecorded());
    }

    /**
     * A record checked for writing ({@code checkEncodable}) after a turn of direction and before it closes: closing
     * puts a trace entry in front of the entries written since the turn, which moves them; an entry already counted
     * as not recorded is not counted again.
     */
    @Test
    public void anEntryCountedBeforeATurnIsSplitIsCountedOnce() {
        long[] counts = new long[2];
        for (int checkedEarly = 0; checkedEarly < 2; checkedEarly++) {
            BinaryLogRecord r = new BinaryLogRecord(clock(), (RECORD_IDS + 10) * 16 + 64);
            r.updateLogLevel(LogLevel.INFO);
            r.triggerObject("tick");
            for (int i = 0; i < RECORD_IDS + 2; i++) {
                r.addRecord("n", "k", (CharSequence) ("v" + i));
            }
            r.unwindStarted();
            r.addRecord("n", "k", (CharSequence) "after the turn");
            if (checkedEarly == 1) {
                r.checkEncodable();
            }
            r.terminateRecord();
            r.checkEncodable();
            counts[checkedEarly] = r.notRecorded();
        }
        assertEquals("the same entries lost, however often the record is checked", counts[0], counts[1]);
    }

    // ---- the file's dictionary -----------------------------------------------------------------------------------

    private static BinaryLogRecord recordOf(String prefix, int keys, int capacity) {
        BinaryLogRecord r = new BinaryLogRecord(clock(), capacity);
        r.updateLogLevel(LogLevel.INFO);
        r.triggerObject(new Object());
        for (int i = 0; i < keys; i++) {
            r.addRecord("n", prefix + i, i);
        }
        r.terminateRecord();
        return r;
    }

    /**
     * Three record instances, more names than the file's 65,534: the third record is written, not refused. Names
     * that fit get ids; the rest are the marker, defined once at id 65,535; nothing earlier changes, no id is
     * defined twice, and the writer and the reader count the same losses.
     */
    @Test
    public void namesPastTheFilesIdsAreTheMarkerAndTheRecordIsWritten() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        BinaryLogWriter w = new BinaryLogWriter(out);
        w.processLogRecord(recordOf("a", 32_000, 32_000 * 16 + 64));
        w.processLogRecord(recordOf("b", 32_000, 32_000 * 16 + 64));
        // java.lang.Object, n, 64,000 keys: 64,002 ids used, 1,532 ordinary ids left
        BinaryLogRecord third = new BinaryLogRecord(clock(), 4_000 * 16 + 64);
        third.updateLogLevel(LogLevel.INFO);
        third.triggerObject(new Object());
        for (int i = 0; i < 2_000; i++) {
            third.addRecord("n", "c" + i, (CharSequence) ("value-" + i));
        }
        third.addRecord("n", "a0", -1);   // a key the file already holds still writes
        third.terminateRecord();
        w.processLogRecord(third);
        assertEquals(3, w.recordsWritten());

        Read read = read(out.toByteArray());
        assertEquals(3, read.records.size());
        assertEquals(NOT_RECORDED, read.defined.get(BinaryLogFile.MAX_DICTIONARY_ID));
        assertEquals(BinaryLogFile.MAX_DICTIONARY_ID, read.defined.size());
        assertEquals(0, read.result.redefinedIds);
        assertEquals(0, read.result.unresolvedIds);
        assertArrayEquals(new String[]{"n", "a0", "0", "3"}, read.records.get(0).entry(0));
        assertArrayEquals(new String[]{"n", "b31999", "31999", "3"}, read.records.get(1).entry(31_999));
        Rec r3 = read.records.get(2);
        // record ids, in order: c0, value-0, c1, value-1, ... 1,532 fit
        int fitted = 0;
        for (int i = 0; i < 2_000; i++) {
            String[] e = r3.entry(i);
            assertEquals("n", e[0]);
            if (fitted < 1_532) {
                assertEquals("c" + i, e[1]);
                fitted++;
                if (fitted < 1_532) {
                    assertEquals("value-" + i, e[2]);
                    fitted++;
                } else {
                    assertEquals(NOT_RECORDED, e[2]);
                }
            } else {
                assertArrayEquals("entry " + i, new String[]{"n", NOT_RECORDED, NOT_RECORDED, "6"}, e);
            }
        }
        assertArrayEquals(new String[]{"n", "a0", "-1", "3"}, r3.entry(2_000));
        long lost = 2_000 - 766;
        assertEquals(lost, w.notRecorded());
        assertEquals(lost, read.result.notRecorded);
        assertEquals("the record itself had ids for all of them", 0, third.notRecorded());

        // and the file keeps going: a later record with old names writes them, new ones are the marker
        BinaryLogRecord fourth = new BinaryLogRecord(clock(), 4096);
        fourth.updateLogLevel(LogLevel.INFO);
        fourth.triggerObject(new Object());
        fourth.addRecord("n", "b5", 5);
        fourth.addRecord("n", "brandNew", 6);
        fourth.terminateRecord();
        w.processLogRecord(fourth);
        Read again = read(out.toByteArray());
        Rec r4 = again.records.get(3);
        assertArrayEquals(new String[]{"n", "b5", "5", "3"}, r4.entry(0));
        assertArrayEquals(new String[]{"n", NOT_RECORDED, NOT_RECORDED, "6"}, r4.entry(1));
        assertEquals(lost + 1, w.notRecorded());
        assertEquals(lost + 1, again.result.notRecorded);
    }

    /** The marker id is reserved from the start: ordinary names fill 65,534 ids, never the 65,535th. */
    @Test
    public void theFilesLastIdIsKeptForTheMarker() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        BinaryLogWriter w = new BinaryLogWriter(out);
        w.processLogRecord(recordOf("a", 32_000, 32_000 * 16 + 64));
        w.processLogRecord(recordOf("b", 32_000, 32_000 * 16 + 64));
        w.processLogRecord(recordOf("c", 1_532, 1_532 * 16 + 64));   // exactly 65,534 ordinary names
        Read full = read(out.toByteArray());
        assertEquals(BinaryLogFile.MAX_DICTIONARY_ID - 1, full.defined.size());
        assertNull("not defined until used", full.defined.get(BinaryLogFile.MAX_DICTIONARY_ID));
        assertEquals(0, w.notRecorded());
        w.processLogRecord(recordOf("d", 1, 4096));
        Read after = read(out.toByteArray());
        assertEquals(NOT_RECORDED, after.defined.get(BinaryLogFile.MAX_DICTIONARY_ID));
        assertArrayEquals(new String[]{"n", NOT_RECORDED, NOT_RECORDED, "6"}, after.records.get(3).entry(0));
        assertEquals(1, w.notRecorded());
    }

    /**
     * A full file and a full record together: the record's marker and the file's are one text, so the file
     * defines it once, and a new event type the file cannot name is the marker too.
     */
    @Test
    public void aFullRecordIntoAFullFileDefinesTheMarkerOnce() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        BinaryLogWriter w = new BinaryLogWriter(out);
        w.processLogRecord(recordOf("a", 32_000, 32_000 * 16 + 64));
        w.processLogRecord(recordOf("b", 32_000, 32_000 * 16 + 64));
        BinaryLogRecord r = new BinaryLogRecord(clock(), 64);
        r.updateLogLevel(LogLevel.INFO);
        for (int i = 0; i < RECORD_IDS + 5; i++) {
            r.triggerObject(i < RECORD_IDS ? (Object) "tick" : new LateEvent());
            r.addRecord("n", "a1", (CharSequence) ("text" + i));
            r.terminateRecord();
            w.processLogRecord(r);
            r.clear();
        }
        Read read = read(out.toByteArray());
        assertEquals(0, read.result.redefinedIds);
        long markers = read.defined.values().stream().filter(NOT_RECORDED::equals).count();
        assertEquals(1, markers);
        Rec last = read.records.get(read.records.size() - 1);
        assertEquals(NOT_RECORDED, last.eventType);
        assertArrayEquals(new String[]{"n", "a1", NOT_RECORDED, "5"}, last.entry(0));
        assertEquals(w.notRecorded(), read.result.notRecorded);
    }

    // ---- swapping the record on a running processor --------------------------------------------------------------

    /**
     * A full record swapped for a new one through the control event, as a running processor allows: the new record
     * has its own ids, so new values are recorded again (the file still has ids); the old record's losses stay
     * counted against it; equal text in the two records is one file name.
     */
    @Test
    public void swappingAFullRecordOnARunningProcessor() throws Exception {
        Processor p = new Processor("source");
        for (int i = 0; i < RECORD_IDS + 50; i++) {
            final int n = i;
            p.event("tick", () -> p.log("source").info("order", ("order-" + n)));
        }
        BinaryLogRecord first = p.lastPublished;
        long firstLost = first.notRecorded();
        assertTrue(firstLost > 0);
        p.manager.calculationLogConfig(new EventLogControlEvent(new BinaryLogRecord(p.manager.clock, 4096)));
        for (int i = 0; i < 100; i++) {
            final int n = i;
            p.event("tick", () -> {
                p.log("source").info("order", ("after-" + n));
                p.log("source").info("again", ("order-" + n));
            });
        }
        BinaryLogRecord second = p.lastPublished;
        assertNotSame(first, second);
        assertEquals(0, second.notRecorded());
        assertEquals(firstLost, first.notRecorded());
        Read read = read(p.out.toByteArray());
        Rec last = read.records.get(read.records.size() - 1);
        assertArrayEquals(new String[]{"source", "order", "after-99", "5"}, last.entry(0));
        assertArrayEquals(new String[]{"source", "again", "order-99", "5"}, last.entry(1));
        assertEquals(0, read.result.redefinedIds);
        assertEquals(firstLost, read.result.notRecorded);
        assertEquals(firstLost, p.writer.notRecorded());
        long orderNames = read.defined.values().stream().filter("order-99"::equals).count();
        assertEquals("equal text in two records is one file name", 1, orderNames);
    }

    // ---- the record's own rule, read without a writer --------------------------------------------------------------

    /**
     * A sink that reads the record itself - {@link BinaryLogRecord#encodeTo} or {@link BinaryLogRecord#slots()} -
     * gets the not-recorded rule from the record, not from a writer: an entry whose key has no id is
     * {@code node, marker, OBJECT, marker} on both, for a typed value on the id path and on the String path.
     */
    @Test
    public void aSinkReadingTheRecordDirectlySeesTheMarkerNotTheValue() throws Exception {
        List<byte[]> frames = new ArrayList<>();
        List<long[]> slotCopies = new ArrayList<>();
        Map<String, EventLogger> loggers = new HashMap<>();
        EventLogManager manager = new EventLogManager(record -> {
            BinaryLogRecord r = (BinaryLogRecord) record;
            try {
                ByteArrayOutputStream frame = new ByteArrayOutputStream();
                r.encodeTo(frame);
                frames.add(frame.toByteArray());
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            slotCopies.add(Arrays.copyOf(r.slots(), r.length() / 8));
        }).tracingOff().binaryRecord(true);
        manager.clock = clock();
        manager.init();
        manager.nodeRegistered((EventLogSource) l -> loggers.put("source", l), "source");
        for (int i = 0; i < RECORD_IDS; i++) {
            manager.eventReceived("tick");
            loggers.get("source").info("order", "order-" + i);
            manager.processingComplete();
        }
        frames.clear();
        slotCopies.clear();
        manager.eventReceived("tick");
        loggers.get("source").info("lateKey", 5);                   // id path, typed value
        loggers.get("source").info("otherLateKey", (Object) 2.5);   // String path, typed value
        manager.processingComplete();

        int m = BinaryLogRecord.MARKER_ID;
        long[] slots = slotCopies.get(0);
        assertEquals(4, slots.length);
        DataInputStream frame = new DataInputStream(new ByteArrayInputStream(frames.get(0)));
        assertEquals(BinaryLogFile.FRAME_RECORD, frame.readUnsignedByte());
        assertEquals(2, frame.readUnsignedShort());
        frame.readUnsignedShort();
        frame.readLong();
        frame.readLong();
        frame.readLong();
        for (int i = 0; i < 2; i++) {
            long[] encoded = {frame.readLong(), frame.readLong()};
            for (long[] entry : new long[][]{{slots[2 * i], slots[2 * i + 1]}, encoded}) {
                assertNotEquals("the node is kept", m, (int) (entry[0] >>> 48) & 0xFFFF);
                assertEquals("entry " + i + " key", m, (int) (entry[0] >>> 32) & 0xFFFF);
                assertEquals("entry " + i + " tag", BinaryRecordDecoder.TAG_OBJECT, (int) (entry[0] & 0xFF));
                assertEquals("entry " + i + " value", m, entry[1]);
            }
        }
    }

    /**
     * Text the application logged as the marker before the record ran out keeps its id, and that id is the marker
     * from then on: the dictionary names the marker once, and {@link BinaryLogRecord#MARKER_ID} is not defined.
     */
    @Test
    public void theMarkersTextLoggedEarlierKeepsItsIdAsTheMarker() throws Exception {
        BinaryLogRecord r = new BinaryLogRecord(clock(), 64);
        r.updateLogLevel(LogLevel.INFO);
        r.triggerObject("tick");
        r.addRecord("n", "k", (CharSequence) NOT_RECORDED);
        int earlier = (int) r.slots()[1];
        r.clear();
        for (int i = 0; i < RECORD_IDS; i++) {
            r.addRecord("n", "k", (CharSequence) ("v" + i));
            r.clear();
        }
        assertTrue(r.dictionaryFull());
        assertEquals("the marker reuses the id its text already had", earlier, r.markerIdOrZero());
        r.addRecord("n", "lateKey", 1);
        r.terminateRecord();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new BinaryLogWriter(out).processLogRecord(r);
        Read read = read(out.toByteArray());
        assertArrayEquals(new String[]{"n", NOT_RECORDED, NOT_RECORDED, "6"}, read.records.get(0).entry(0));
        assertEquals(1, read.defined.values().stream().filter(NOT_RECORDED::equals).count());
        assertEquals(RECORD_IDS, r.dictionary().length - 1);
    }

    /**
     * {@link BinaryLogRecord#notRecorded()} is a read: it does not apply the not-recorded rule itself, so calling
     * it - from a monitor, mid-event - leaves the record as it was. The count moves when the record closes.
     */
    @Test
    public void readingTheCountDoesNotChangeTheRecord() {
        BinaryLogRecord r = new BinaryLogRecord(clock(), 64);
        r.updateLogLevel(LogLevel.INFO);
        r.triggerObject("tick");
        for (int i = 0; i < RECORD_IDS; i++) {
            r.addRecord("n", "k", (CharSequence) ("v" + i));
            r.clear();
        }
        r.terminateRecord();
        long before = r.notRecorded();
        r.triggerObject("tick");
        r.addRecord("n", "lateKey", 2.5);
        long[] open = Arrays.copyOf(r.slots(), r.length() / 8);
        assertEquals(before, r.notRecorded());
        assertArrayEquals("reading the count left the open record alone", open, Arrays.copyOf(r.slots(), r.length() / 8));
        r.terminateRecord();
        assertEquals(before + 1, r.notRecorded());
        assertEquals(BinaryRecordDecoder.TAG_OBJECT, (int) (r.slots()[0] & 0xFF));
    }

    /**
     * The record counts a lost event type once per event cycle; the writer and the reader count it once per record
     * written. They differ for a new event type after the record ran out when a cycle publishes nothing, or more
     * than once.
     */
    @Test
    public void theRecordCountsAnEventTypePerCycleTheFilePerRecordWritten() throws Exception {
        Processor p = new Processor("source");
        for (int i = 0; i < RECORD_IDS; i++) {
            final int n = i;
            p.event("tick", () -> p.log("source").info("order", ("order-" + n)));
        }
        BinaryLogRecord record = p.lastPublished;
        long recordBefore = record.notRecorded();
        long writerBefore = p.writer.notRecorded();
        assertEquals(recordBefore, writerBefore);
        for (int i = 0; i < 10; i++) {
            p.event(new LateEvent(), () -> { });                        // logs nothing: not published
        }
        for (int i = 0; i < 5; i++) {
            p.event(new LateEvent(), () -> {
                p.log("source").info("order", 1);
                p.manager.publishLastRecord();                         // published mid-cycle ...
                p.log("source").info("order", 2);                      // ... and again at the end
            });
        }
        assertEquals("15 cycles of a lost event type", recordBefore + 15, record.notRecorded());
        assertEquals("10 records written with a lost event type", writerBefore + 10, p.writer.notRecorded());
        assertEquals(p.writer.notRecorded(), read(p.out.toByteArray()).result.notRecorded);
    }

    // ---- refusals that are not dictionary limits -----------------------------------------------------------------

    /**
     * A text too long for the file's name length field is refused - and stays in the record's dictionary, so every
     * later record of that record instance is refused too, until a new record is used. Nothing is written for any
     * refused record.
     */
    @Test
    public void anOversizeTextRefusesEveryLaterRecordOfThatInstance() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        BinaryLogWriter w = new BinaryLogWriter(out);
        int header = out.size();
        BinaryLogRecord r = new BinaryLogRecord(clock(), 4096);
        r.updateLogLevel(LogLevel.INFO);
        char[] big = new char[65_536];
        Arrays.fill(big, 'x');
        r.triggerObject("tick");
        r.addRecord("n", "k", (CharSequence) new String(big));
        r.terminateRecord();
        try {
            w.processLogRecord(r);
            fail("an oversize text is refused");
        } catch (IllegalStateException expected) {
        }
        for (int i = 0; i < 3; i++) {
            r.clear();
            r.triggerObject("tick");
            r.addRecord("n", "k", i);
            r.terminateRecord();
            try {
                w.processLogRecord(r);
                fail("a later record of the same instance is refused too: " + i);
            } catch (IllegalStateException expected) {
            }
        }
        assertEquals("nothing past the file header", header, out.size());
        BinaryLogRecord fresh = recordOf("k", 1, 4096);
        w.processLogRecord(fresh);
        assertEquals(1, w.recordsWritten());
        assertArrayEquals(new String[]{"n", "k0", "0", "3"}, read(out.toByteArray()).records.get(0).entry(0));
    }
}
