/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.audit;

import com.telamin.fluxtion.runtime.audit.EventLogControlEvent.LogLevel;
import com.telamin.fluxtion.runtime.time.Clock;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Text is interned by equality: a value, node name or key built at run time resolves to the id its equal text
 * already holds. It was interned by identity, so equal text in a new String instance - a {@code toString()} per
 * event - took a new id every time, and after 32,767 the record threw from inside the event cycle.
 */
public class BinaryAuditTextInterningTest {

    private static Clock clock() {
        Clock clock = new Clock();
        clock.init();
        return clock;
    }

    private static BinaryLogRecord record() {
        BinaryLogRecord r = new BinaryLogRecord(clock(), 8192);
        r.updateLogLevel(LogLevel.INFO);
        r.triggerObject(new Object());
        return r;
    }

    /**
     * The store case for a boxed value that stays text - a Float, see
     * {@link BinaryAuditBoxedValueTest#everyBoxedTypeIsWrittenAsItsValue}: equal text is one dictionary id however
     * many String instances carry it, so 100,000 events of two readings cost two ids.
     */
    @Test
    public void anObjectLoggedFloatHundredThousandTimesIsOneDictionaryName() throws Exception {
        BinaryLogRecord r = record();
        int before = r.dictionarySize();
        for (int i = 0; i < 100_000; i++) {
            r.triggerObject(new Object());
            r.addRecord("node", "reading", (Object) Float.valueOf((i & 1) == 0 ? 3.4f : 4.4f));
            r.terminateRecord();
            r.clear();
        }
        assertEquals("node, key and the two texts", before + 4, r.dictionarySize());
    }

    // ---- strings built at run time -------------------------------------------------------------------------------

    private static int valueId(BinaryLogRecord r, int entry) {
        return (int) r.slots()[entry * 2 + 1];
    }

    private static int nodeIdOf(BinaryLogRecord r, int entry) {
        return BinaryRecordDecoder.nodeId(r.slots()[entry * 2]);
    }

    private static int keyIdOf(BinaryLogRecord r, int entry) {
        return BinaryRecordDecoder.keyId(r.slots()[entry * 2]);
    }

    @Test
    public void equalStringValuesBuiltAtRunTimeShareOneId_differentOnesDoNot() {
        BinaryLogRecord r = record();
        r.addRecord("node", "k", (CharSequence) new String("same"));
        r.addRecord("node", "k", (CharSequence) new StringBuilder("sa").append("me"));
        r.addRecord("node", "k", (Object) new String("same"));
        r.addRecord("node", "k", (CharSequence) ("diff" + 1));
        r.addRecord("node", "k", (CharSequence) ("diff" + 2));
        r.addRecord("node", "k", (Object) new StringBuilder("diff1"));
        r.addRecord("node", "k", (CharSequence) "");
        r.addRecord("node", "k", (CharSequence) new String(""));
        String[] dict = r.dictionary();
        assertEquals("same", dict[valueId(r, 0)]);
        assertEquals("equal text, CharSequence path", valueId(r, 0), valueId(r, 1));
        assertEquals("equal text, Object path", valueId(r, 0), valueId(r, 2));
        assertEquals("diff1", dict[valueId(r, 3)]);
        assertEquals("diff2", dict[valueId(r, 4)]);
        assertNotEquals(valueId(r, 3), valueId(r, 4));
        assertEquals(valueId(r, 3), valueId(r, 5));
        assertEquals("the empty string is one id too", valueId(r, 6), valueId(r, 7));
        assertNotEquals(0, valueId(r, 6));
    }

    @Test
    public void manyEqualValuesBuiltAtRunTimeCostOneId() {
        BinaryLogRecord r = new BinaryLogRecord(clock(), 64);
        r.updateLogLevel(LogLevel.INFO);
        int before = -1;
        for (int i = 0; i < 50_000; i++) {
            r.triggerObject(new Object());
            r.addRecord("node", "k", (CharSequence) ("v" + (i % 10)));
            r.addRecord("node", "k", (Object) Integer.toString(i % 7));
            r.terminateRecord();
            if (i == 0) before = r.dictionarySize();
            r.clear();
        }
        assertEquals("ten texts and seven more, past the first record's two", before + 9 + 6, r.dictionarySize());
    }

    /**
     * Node names and keys keep the identity fast path, and on an identity miss find the equal name: a name built at
     * run time is the literal's id, not a new one.
     */
    @Test
    public void aNodeNameOrKeyBuiltAtRunTimeIsTheLiteralsId() {
        BinaryLogRecord r = record();
        r.addRecord("node", "key", 1);
        int size = r.dictionarySize();
        for (int i = 0; i < 1_000; i++) {
            r.addRecord(new String("node"), new String("key"), i);
            r.addRecord(new StringBuilder("no").append("de").toString(), "key", 2.0);
            r.addTrace(new String("node"));
            r.clear();
            r.triggerObject(new Object());
        }
        r.addRecord(new String("node"), new String("key"), 7);
        r.addRecord("node", "key", 8);
        assertEquals("no new ids for equal names", size, r.dictionarySize());
        assertEquals(nodeIdOf(r, 0), nodeIdOf(r, 1));
        assertEquals(keyIdOf(r, 0), keyIdOf(r, 1));
        // and through the id path the logger uses
        assertEquals(nodeIdOf(r, 0), r.internName(new String("node")));
        assertEquals(keyIdOf(r, 0), r.internName(new String("key")));
    }
}
