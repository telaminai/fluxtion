/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.audit;

import org.junit.Test;

import static com.telamin.fluxtion.runtime.audit.BinaryLogFile.NOT_RECORDED;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * A failed call after the record's dictionary is full. The failure entry's class name is a dictionary value like a
 * text value: when it has no id the entry keeps its node, key and FAILURE tag and its value is the marker, and the
 * record, the writer and the reader each count it once. A failure entry whose node has no id follows the rule for
 * any entry with an unnamed node.
 */
public class BinaryAuditFailureWhenFullTest {

    private static final int RECORD_IDS = Short.MAX_VALUE - 1;

    private static void fill(BinaryAuditDictionaryFullTest.Processor p, int from) {
        for (int i = from; i < from + RECORD_IDS; i++) {
            final int n = i;
            p.event("tick", () -> p.log("source").info("order", "order-" + n));
        }
    }

    @Test
    public void aFailureNameWithNoIdIsTheMarkerUnderTheFailureTag() throws Exception {
        BinaryAuditDictionaryFullTest.Processor p = new BinaryAuditDictionaryFullTest.Processor("source");
        // a first failure gives the failure entry's node and key their ids
        p.manager.eventReceived("tick");
        p.manager.processingFailed(new IllegalStateException("first"));
        fill(p, 0);
        long lostBefore = p.lastPublished.notRecorded();
        assertTrue("the fixture filled the record", lostBefore > 0);
        long writerBefore = p.writer.notRecorded();

        p.manager.eventReceived("tick");
        p.manager.processingFailed(new UnsupportedOperationException("second"));

        assertEquals("the record counts the class name it could not name", lostBefore + 1,
                p.lastPublished.notRecorded());
        assertEquals("the writer counts it too", writerBefore + 1, p.writer.notRecorded());
        BinaryAuditDictionaryFullTest.Read read = BinaryAuditDictionaryFullTest.read(p.out.toByteArray());
        assertEquals(p.writer.notRecorded(), read.result.notRecorded);
        assertEquals(0, read.result.unresolvedIds);
        BinaryAuditDictionaryFullTest.Rec first = read.records.get(0);
        assertArrayEquals(new String[]{BinaryRecordDecoder.FAILURE_NODE, BinaryRecordDecoder.FAILURE_KEY,
                        "java.lang.IllegalStateException", Integer.toString(BinaryRecordDecoder.TAG_FAILURE)},
                first.entry(first.entries.size() - 1));
        BinaryAuditDictionaryFullTest.Rec last = read.records.get(read.records.size() - 1);
        assertArrayEquals(new String[]{BinaryRecordDecoder.FAILURE_NODE, BinaryRecordDecoder.FAILURE_KEY,
                        NOT_RECORDED, Integer.toString(BinaryRecordDecoder.TAG_FAILURE)},
                last.entry(last.entries.size() - 1));
    }

    @Test
    public void aFailureEntryWhoseNodeHasNoIdIsANotRecordedEntry() throws Exception {
        BinaryAuditDictionaryFullTest.Processor p = new BinaryAuditDictionaryFullTest.Processor("source");
        fill(p, 0);
        long lostBefore = p.lastPublished.notRecorded();
        long writerBefore = p.writer.notRecorded();

        p.manager.eventReceived("tick");
        p.manager.processingFailed(new IllegalStateException("boom"));

        assertEquals(lostBefore + 1, p.lastPublished.notRecorded());
        assertEquals(writerBefore + 1, p.writer.notRecorded());
        BinaryAuditDictionaryFullTest.Read read = BinaryAuditDictionaryFullTest.read(p.out.toByteArray());
        assertEquals(p.writer.notRecorded(), read.result.notRecorded);
        BinaryAuditDictionaryFullTest.Rec last = read.records.get(read.records.size() - 1);
        assertArrayEquals(new String[]{NOT_RECORDED, NOT_RECORDED, NOT_RECORDED,
                        Integer.toString(BinaryRecordDecoder.TAG_OBJECT)},
                last.entry(last.entries.size() - 1));
    }
}
