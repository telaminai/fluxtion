/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.audit;

import com.telamin.fluxtion.runtime.audit.EventLogControlEvent.LogLevel;
import com.telamin.fluxtion.runtime.time.Clock;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The failure marker: a record closed by a failed call says so and names the cause's class, in text and in binary;
 * a successful record is what it always was.
 */
public class FailureMarkerTest {

    static final class Source implements EventLogSource {
        EventLogger logger = NullEventLogger.INSTANCE;

        @Override
        public void setLogger(EventLogger log) {
            logger = log;
        }
    }

    private final List<String> text = new ArrayList<>();
    private final Source source = new Source();

    private EventLogManager textManager() {
        EventLogManager manager = new EventLogManager(r -> text.add(
                r.asCharSequence().toString()
                        .replaceAll("(eventTime|logTime|endTime): -?\\d+", "$1: T")
                        .replaceAll("\n    (eventToString|thread): [^\n]*", ""))).tracingOff();
        manager.clock = clock();
        manager.init();
        manager.nodeRegistered(source, "pricer");
        return manager;
    }

    private static Clock clock() {
        Clock clock = new Clock();
        clock.init();
        return clock;
    }

    /** With entries, the two header lines come first and the entries are kept. */
    @Test
    public void failedRecordWithEntries() {
        EventLogManager manager = textManager();
        manager.eventReceived(new Tick());
        source.logger.info("price", 1.25);
        manager.processingFailed(new IllegalStateException("boom"));
        assertEquals(1, text.size());
        assertEquals("eventLogRecord: \n"
                + "    failed: true\n"
                + "    failure: java.lang.IllegalStateException\n"
                + "    eventTime: T\n"
                + "    logTime: T\n"
                + "    groupingId: null\n"
                + "    event: Tick\n"
                + "    nodeLogs: \n"
                + "        - pricer: { price: 1.25}\n"
                + "    endTime: T", text.get(0));
    }

    /** A record with no entries is still closed and published when the call failed. */
    @Test
    public void failedRecordWithNoEntries() {
        EventLogManager manager = textManager();
        manager.eventReceived(new Tick());
        manager.processingFailed(new IllegalArgumentException());
        assertEquals(1, text.size());
        assertTrue(text.get(0), text.get(0).startsWith("eventLogRecord: \n"
                + "    failed: true\n"
                + "    failure: java.lang.IllegalArgumentException\n"
                + "    eventTime: T\n"));
    }

    /** Every entry filtered by the level: the failed record is still published, marked. */
    @Test
    public void failedRecordWithEveryEntryFiltered() {
        EventLogManager manager = textManager();
        manager.eventReceived(new Tick());
        source.logger.debug("price", 1.25);
        manager.processingFailed(new IllegalStateException());
        assertEquals(1, text.size());
        assertTrue(text.get(0), text.get(0).contains("\n    failed: true\n"));
        assertFalse(text.get(0), text.get(0).contains("price"));
    }

    /** The encoding line stays first when the failed record also holds a quoted value. */
    @Test
    public void encodingLineStaysFirst() {
        EventLogManager manager = textManager();
        manager.eventReceived(new Tick());
        source.logger.info("reason", "a, b");
        manager.processingFailed(new IllegalStateException());
        assertTrue(text.get(0), text.get(0).startsWith("eventLogRecord: \n"
                + "    textEncoding: QUOTED_SCALARS\n"
                + "    failed: true\n"
                + "    failure: java.lang.IllegalStateException\n"
                + "    eventTime: T\n"));
    }

    /** A successful record is byte for byte what it was, before and after a failed one. */
    @Test
    public void successfulRecordUnchanged() {
        EventLogManager manager = textManager();
        String expected = "eventLogRecord: \n"
                + "    eventTime: T\n"
                + "    logTime: T\n"
                + "    groupingId: null\n"
                + "    event: Tick\n"
                + "    nodeLogs: \n"
                + "        - pricer: { price: 2.5}\n"
                + "    endTime: T";
        manager.eventReceived(new Tick());
        source.logger.info("price", 2.5);
        manager.processingComplete();
        manager.eventReceived(new Tick());
        source.logger.info("price", 1.0);
        manager.processingFailed(new IllegalStateException());
        manager.eventReceived(new Tick());
        source.logger.info("price", 2.5);
        manager.processingComplete();
        assertEquals(3, text.size());
        assertEquals(expected, text.get(0));
        assertTrue(text.get(1).contains("failed: true"));
        assertEquals(expected, text.get(2));
    }

    /** The text reader: getFailure gives the class name of a failed record and null for any other. */
    @Test
    public void structuredRecordGetFailure() {
        Map<String, Object> failed = new HashMap<>();
        failed.put("failed", Boolean.TRUE);
        failed.put("failure", "java.lang.IllegalStateException");
        assertEquals("java.lang.IllegalStateException", new StructuredLogRecord(failed).getFailure());
        assertNull(new StructuredLogRecord(new HashMap<>()).getFailure());
        Map<String, Object> userField = new HashMap<>();
        userField.put("failure", "x");
        assertNull("only a record that says failed: true is failed", new StructuredLogRecord(userField).getFailure());
    }

    static final class Recording implements BinaryLogReader.Visitor {
        final List<String> dictionary = new ArrayList<>();
        final List<List<String>> records = new ArrayList<>();

        @Override
        public void onDictionaryEntry(int id, String name) {
            while (dictionary.size() <= id) {
                dictionary.add(null);
            }
            dictionary.set(id, name);
        }

        @Override
        public boolean onRecord(int typeId, String type, long ev, long log, long end, int n) {
            records.add(new ArrayList<>());
            return true;
        }

        @Override
        public void onEntry(int nodeId, String node, int keyId, String key, int tag, long bits) {
            records.get(records.size() - 1).add(node + "." + key + " tag=" + tag + " "
                    + BinaryRecordDecoder.renderValue(tag, bits, id -> id < dictionary.size() ? dictionary.get(id) : null));
        }
    }

    private byte[] binaryRun(Throwable failure) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (BinaryLogWriter w = new BinaryLogWriter(out)) {
            EventLogManager manager = new EventLogManager(w).tracingOff().binaryRecord(true);
            manager.clock = clock();
            manager.init();
            manager.nodeRegistered(source, "pricer");
            manager.eventReceived(new Tick());
            source.logger.info("price", 1.25);
            manager.processingFailed(failure);
            manager.eventReceived(new Tick());
            source.logger.info("price", 2.5);
            manager.processingComplete();
        }
        return out.toByteArray();
    }

    /** Binary round trip: one entry under _cycle with the FAILURE tag; the next healthy record has none. */
    @Test
    public void binaryRoundTrip() throws Exception {
        Recording r = new Recording();
        BinaryLogReader.Result result = BinaryLogReader.read(binaryRun(new IllegalStateException("boom")), r);
        assertEquals(0, result.unresolvedIds);
        assertEquals(2, r.records.size());
        assertEquals("[pricer.price tag=1 1.25, _cycle.failure tag=10 java.lang.IllegalStateException]",
                r.records.get(0).toString());
        assertEquals("[pricer.price tag=1 2.5]", r.records.get(1).toString());
        assertTrue(BinaryRecordDecoder.knownTag(BinaryRecordDecoder.TAG_FAILURE));
        assertEquals(10, BinaryRecordDecoder.TAG_FAILURE);
        assertFalse("9 stays unknown", BinaryRecordDecoder.knownTag(9));
    }

    /** A message holding a secret: the text and binary output name the class only. */
    @Test
    public void messageIsNeverWritten() throws Exception {
        String secret = "account 4111-1111 password hunter2";
        EventLogManager manager = textManager();
        manager.eventReceived(new Tick());
        manager.processingFailed(new IllegalStateException(secret, new RuntimeException(secret)));
        assertFalse(text.get(0), text.get(0).contains("hunter2"));
        assertTrue(text.get(0), text.get(0).contains("failure: java.lang.IllegalStateException"));

        String bytes = new String(binaryRun(new IllegalStateException(secret)), StandardCharsets.ISO_8859_1);
        assertFalse(bytes.contains("hunter2"));
        assertTrue(bytes.contains("java.lang.IllegalStateException"));
    }

    private static BinaryLogRecord binaryRecord() {
        BinaryLogRecord r = new BinaryLogRecord(clock(), 4096);
        r.updateLogLevel(LogLevel.INFO);
        return r;
    }

    /**
     * A failed record written by a second record instance, whose ids differ from the file's: the class name is
     * translated to the file's id like any other dictionary value.
     */
    @Test
    public void binaryFailureNameIsTranslatedToTheFilesIds() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (BinaryLogWriter w = new BinaryLogWriter(out)) {
            BinaryLogRecord first = binaryRecord();
            first.triggerObject(new Tick());
            first.addRecord("z", "k", 1);
            first.terminateRecord();
            w.processLogRecord(first);

            BinaryLogRecord second = binaryRecord();
            second.triggerObject(new Tick());
            second.failed(IllegalStateException.class.getName());
            second.terminateRecord();
            w.processLogRecord(second);
        }
        Recording r = new Recording();
        BinaryLogReader.Result result = BinaryLogReader.read(out.toByteArray(), r);
        assertEquals(0, result.unresolvedIds);
        assertEquals("[_cycle.failure tag=10 java.lang.IllegalStateException]", r.records.get(1).toString());
    }

    /** A FAILURE value whose dictionary id the file never defines is counted as unresolved, as a String value is. */
    @Test
    public void undefinedFailureNameIsCountedUnresolved() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (BinaryLogWriter w = new BinaryLogWriter(out)) {
            BinaryLogRecord r = binaryRecord();
            r.triggerObject(new Tick());
            r.failed(IllegalStateException.class.getName());
            r.terminateRecord();
            w.processLogRecord(r);
        }
        byte[] bytes = out.toByteArray();
        // the FAILURE entry is the file's last entry: its value slot is the last eight bytes
        long undefined = 65000;
        for (int i = 0; i < 8; i++) {
            bytes[bytes.length - 1 - i] = (byte) (undefined >>> (8 * i));
        }
        Recording rec = new Recording();
        BinaryLogReader.Result result = BinaryLogReader.read(bytes, rec);
        assertEquals("[_cycle.failure tag=10 #65000]", rec.records.get(0).toString());
        assertEquals(1, result.unresolvedIds);
    }

    /** A FAILURE value is text, like a String value; a null one (id 0) is not. */
    @Test
    public void failureValueIsText() {
        assertTrue(BinaryRecordDecoder.isTextValue(BinaryRecordDecoder.TAG_FAILURE, 5));
        assertFalse(BinaryRecordDecoder.isTextValue(BinaryRecordDecoder.TAG_FAILURE, 0));
    }

    /** A binary record cleared after its publication is not marked: there is no open record. */
    @Test
    public void clearedBinaryRecordIsNotMarked() {
        BinaryLogRecord r = binaryRecord();
        r.triggerObject(new Tick());
        r.addRecord("pricer", "price", 1.25);
        r.terminateRecord();
        r.clear();
        r.failed(IllegalStateException.class.getName());
        assertEquals(0, r.length());
        assertFalse(r.terminateRecord());
    }

    /** A text record with no header is not marked, and stays a record with nothing to publish. */
    @Test
    public void textRecordWithNoHeaderIsNotMarked() {
        LogRecord r = new LogRecord(clock(), LogLevel.INFO);
        r.failed(IllegalStateException.class.getName());
        assertFalse(r.terminateRecord());
        assertFalse(r.asCharSequence().toString(), r.asCharSequence().toString().contains("failed"));
    }

    /** With logging off, a text record is not marked, even when it holds text, and has nothing to publish. */
    @Test
    public void textRecordWithLoggingOffIsNotMarked() {
        LogRecord r = new LogRecord(clock(), LogLevel.NONE);
        r.replaceBuffer("eventLogRecord: ");
        r.failed(IllegalStateException.class.getName());
        assertFalse(r.terminateRecord());
        assertFalse(r.asCharSequence().toString(), r.asCharSequence().toString().contains("failed"));
    }

    /**
     * A call that fails before this manager receives its event (an auditor ahead of it threw) still closes a marked
     * record, whose header says the event did not reach the log.
     */
    @Test
    public void failedCallWhoseEventNeverReachedTheLogIsStillMarked() {
        EventLogManager manager = textManager();
        manager.processingFailed(new IllegalStateException());
        assertEquals(1, text.size());
        assertTrue(text.get(0), text.get(0).startsWith("eventLogRecord: \n"
                + "    failed: true\n"
                + "    failure: java.lang.IllegalStateException\n"
                + "    eventTime: T\n"));
        assertTrue(text.get(0), text.get(0).contains("\n    event: EventNotReceived\n"));
        text.clear();
        // and after a healthy call, closed as before
        manager.eventReceived(new Tick());
        source.logger.info("price", 2.5);
        manager.processingComplete();
        assertEquals(1, text.size());
        assertFalse(text.get(0), text.get(0).contains("failed"));
        text.clear();
        manager.processingFailed(new IllegalArgumentException());
        assertEquals(1, text.size());
        assertTrue(text.get(0), text.get(0).contains("\n    failure: java.lang.IllegalArgumentException\n"));
        assertTrue(text.get(0), text.get(0).contains("\n    event: EventNotReceived\n"));
    }

    /** Content published inside the call before it failed is not marked afterwards, and no record is added. */
    @Test
    public void failureAfterAnExplicitPublicationAddsNoRecord() {
        EventLogManager manager = textManager();
        manager.eventReceived(new Tick());
        source.logger.info("price", 1.25);
        manager.publishLastRecord();
        manager.processingFailed(new IllegalStateException());
        assertEquals(1, text.size());
        assertFalse(text.get(0), text.get(0).contains("failed"));
    }

    static final class Tick {
    }
}
