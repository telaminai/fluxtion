/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.audit;

import com.telamin.fluxtion.runtime.time.Clock;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Each event of a buffered batch gets its own well-formed audit record: the batch reports every event before its
 * calculation completes, and the calculation is logged in the last event's record.
 */
public class BufferedEventRecordTest {

    private final List<String> records = new ArrayList<>();
    private EventLogManager manager;
    private Source source;

    private void start(boolean binary) {
        manager = new EventLogManager(record -> records.add(binary ? binaryType((BinaryLogRecord) record)
                : record.asCharSequence().toString()))
                .binaryRecord(binary);
        manager.clock = new Clock();
        manager.clock.init();
        source = new Source();
        manager.init();
        manager.nodeRegistered(source, "source");
    }

    private static String binaryType(BinaryLogRecord record) {
        return "type=" + record.dictionary()[record.eventTypeId()];
    }

    private static int count(String text, String part) {
        return text.split(java.util.regex.Pattern.quote(part), -1).length - 1;
    }

    private static void assertWellFormed(String record) {
        assertEquals(record, 1, count(record, "eventLogRecord:"));
        assertEquals(record, count(record, "{"), count(record, "}"));
    }

    @Test
    public void eachBufferedEventGetsItsOwnTextRecord() {
        start(false);
        manager.eventReceived("first");
        source.log("v", 1);
        manager.eventReceived("second");
        source.log("v", 2);
        manager.processingComplete();

        assertEquals(records.toString(), 2, records.size());
        records.forEach(BufferedEventRecordTest::assertWellFormed);
        assertTrue(records.get(0), records.get(0).contains("first"));
        assertTrue(records.get(1), records.get(1).contains("second"));
        assertTrue(records.get(1), records.get(1).contains("v: 2"));
    }

    @Test
    public void eachBufferedEventGetsItsOwnBinaryRecord() {
        start(true);
        manager.eventReceived("first");
        source.log("v", 1);
        manager.eventReceived(2);
        source.log("v", 2);
        manager.processingComplete();

        assertEquals("[type=java.lang.String, type=java.lang.Integer]", records.toString());
    }

    /** Guard: events sent one at a time are unchanged. */
    @Test
    public void dispatchedEventsAreUnchanged() {
        start(false);
        manager.eventReceived("first");
        source.log("v", 1);
        manager.processingComplete();
        manager.eventReceived("second");
        source.log("v", 2);
        manager.processingComplete();

        assertEquals(records.toString(), 2, records.size());
        records.forEach(BufferedEventRecordTest::assertWellFormed);
    }

    private static final class Source implements EventLogSource {
        private EventLogger logger = NullEventLogger.INSTANCE;

        @Override
        public void setLogger(EventLogger log) {
            logger = log;
        }

        void log(String key, int value) {
            logger.info(key, value);
        }
    }
}
