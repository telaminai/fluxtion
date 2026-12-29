/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.audit;

import com.telamin.fluxtion.runtime.audit.EventLogControlEvent.LogLevel;
import com.telamin.fluxtion.runtime.time.Clock;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

/**
 * A boxed primitive logged through the {@code Object} overload is written as the value it is, in its primitive's
 * tag. It was written as its {@code toString()}, interned by identity: every event made a new String, so equal
 * values each took a new dictionary id, and after 32,767 of them the record threw from inside the event cycle.
 */
public class BinaryAuditBoxedValueTest {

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

    /** One entry as the reader delivers it. */
    static final class Entry {
        final String node, key;
        final int tag;
        final long bits;
        final String value;

        Entry(String node, String key, int tag, long bits, String value) {
            this.node = node;
            this.key = key;
            this.tag = tag;
            this.bits = bits;
            this.value = value;
        }

        @Override
        public String toString() {
            return node + "." + key + "=" + value + "(tag " + tag + ")";
        }
    }

    static List<Entry> entries(byte[] file) throws Exception {
        List<String> names = new ArrayList<>();
        List<Entry> out = new ArrayList<>();
        BinaryLogReader.read(file, new BinaryLogReader.Visitor() {
            @Override
            public void onDictionaryEntry(int id, String name) {
                while (names.size() <= id) names.add(null);
                names.set(id, name);
            }

            @Override
            public boolean onRecord(int a, String b, long c, long d, long e, int f) {
                return true;
            }

            @Override
            public void onEntry(int nodeId, String node, int keyId, String key, int tag, long bits) {
                out.add(new Entry(node, key, tag, bits, BinaryRecordDecoder.renderValue(tag, bits,
                        id -> id < names.size() ? names.get(id) : null)));
            }
        });
        return out;
    }

    // ---- the store case ------------------------------------------------------------------------------------------

    /**
     * The fault as it was found: a node logging a boxed reading through {@code info(String, Object)}, 100,000
     * events, two alternating values. Every event made a new String for the same value, and the 32,767th stopped
     * the processor. Driven through the manager, the logger and the writer, as a generated processor drives them.
     */
    @Test
    public void anObjectLoggedNumberHundredThousandTimesKeepsTheProcessorRunning() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int events = 100_000;
        try (BinaryLogWriter writer = new BinaryLogWriter(out)) {
            EventLogManager manager = new EventLogManager(writer).tracingOff().binaryRecord(true);
            manager.clock = clock();
            manager.init();
            EventLogger[] logger = new EventLogger[1];
            manager.nodeRegistered((EventLogSource) l -> logger[0] = l, "temperatureNode");
            for (int i = 0; i < events; i++) {
                manager.eventReceived("reading");
                Object reading = Double.valueOf((i & 1) == 0 ? 3.4 : 4.4);   // boxed afresh, as a generic T is
                logger[0].info("celsius", reading);
                manager.processingComplete();
            }
            assertEquals(events, writer.recordsWritten());
        }
        List<Entry> read = entries(out.toByteArray());
        assertEquals(events, read.size());
        for (int i = 0; i < events; i++) {
            Entry e = read.get(i);
            assertEquals("temperatureNode", e.node);
            assertEquals("celsius", e.key);
            assertEquals("a boxed Double is written as a DOUBLE", BinaryRecordDecoder.TAG_DOUBLE, e.tag);
            assertEquals((i & 1) == 0 ? "3.4" : "4.4", e.value);
        }
    }

    // ---- every boxed type ----------------------------------------------------------------------------------------

    /** The tag each case must be written with; everything not listed is text (OBJECT). */
    private static int expectedTag(Object value) {
        if (value == null) return BinaryRecordDecoder.TAG_OBJECT;
        Class<?> c = value.getClass();
        if (c == Integer.class || c == Short.class || c == Byte.class) return BinaryRecordDecoder.TAG_INT;
        if (c == Long.class) return BinaryRecordDecoder.TAG_LONG;
        if (c == Double.class) return BinaryRecordDecoder.TAG_DOUBLE;
        if (c == Boolean.class) return BinaryRecordDecoder.TAG_BOOL;
        if (c == Character.class) return BinaryRecordDecoder.TAG_CHAR;
        return BinaryRecordDecoder.TAG_OBJECT;   // Float, AtomicLong, BigDecimal, enums, ...
    }

    /** The exact bits a typed case must carry: the primitive's own, so nothing is widened or rounded. */
    private static long expectedBits(Object value) {
        Class<?> c = value.getClass();
        if (c == Integer.class || c == Short.class || c == Byte.class) return ((Number) value).intValue();
        if (c == Long.class) return (Long) value;
        if (c == Double.class) return Double.doubleToRawLongBits((Double) value);
        if (c == Boolean.class) return ((Boolean) value) ? 1 : 0;
        if (c == Character.class) return (Character) value;
        throw new AssertionError("not a typed case: " + c);
    }

    @Test
    public void everyBoxedTypeIsWrittenAsItsValue() throws Exception {
        Object[][] cases = AuditValueCases.boxedValues();
        BinaryLogRecord r = record();
        AuditValueCases.logBoxed(r);
        r.terminateRecord();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (BinaryLogWriter w = new BinaryLogWriter(out)) {
            w.processLogRecord(r);
        }
        List<Entry> read = entries(out.toByteArray());
        assertEquals(cases.length, read.size());
        for (int i = 0; i < cases.length; i++) {
            Object value = cases[i][1];
            Entry e = read.get(i);
            assertEquals(cases[i][0], e.key);
            assertEquals("tag of " + e, expectedTag(value), e.tag);
            if (value == null) {
                assertEquals("null", e.value);
                assertEquals(0L, e.bits);
            } else if (e.tag == BinaryRecordDecoder.TAG_OBJECT) {
                assertEquals("text is the value's own toString, unchanged", value.toString(), e.value);
            } else {
                assertEquals("bits of " + e, expectedBits(value), e.bits);
                assertEquals("rendering of " + e, value.toString(), e.value);
            }
        }
    }

    /** The figures that a lossy conversion would change, checked by value rather than by rendering. */
    @Test
    public void noTypedValueChangesOrLosesDigits() throws Exception {
        BinaryLogRecord r = record();
        r.addRecord("n", "longMax", (Object) Long.MAX_VALUE);
        r.addRecord("n", "long2pow53plus1", (Object) 9_007_199_254_740_993L);
        r.addRecord("n", "nanPayload", (Object) Double.longBitsToDouble(0x7ff8_0000_0000_0123L));
        r.addRecord("n", "negZero", (Object) (-0.0d));
        r.addRecord("n", "float", (Object) 0.1f);
        r.addRecord("n", "bigDecimal", (Object) new BigDecimal("0.10000000000000000000001"));
        r.terminateRecord();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (BinaryLogWriter w = new BinaryLogWriter(out)) {
            w.processLogRecord(r);
        }
        List<Entry> read = entries(out.toByteArray());
        assertEquals(Long.MAX_VALUE, read.get(0).bits);
        assertEquals(9_007_199_254_740_993L, read.get(1).bits);
        assertEquals("a NaN keeps its payload", 0x7ff8_0000_0000_0123L, read.get(2).bits);
        assertEquals(Double.doubleToRawLongBits(-0.0d), read.get(3).bits);
        assertEquals("a Float stays its own text: widened it would read 0.10000000149011612",
                "0.1", read.get(4).value);
        assertEquals(BinaryRecordDecoder.TAG_OBJECT, read.get(4).tag);
        assertEquals("0.10000000000000000000001", read.get(5).value);
    }

    /**
     * Against the text record: for every case, what {@code AuditLogTool} prints for the binary entry is what the text
     * record wrote for the same call. The one case that differed before was a lone surrogate {@code Character}, which
     * as dictionary text was encoded to UTF-8 as '?'.
     */
    @Test
    public void everyBoxedTypeReadsAsTheTextRecordWroteIt() throws Exception {
        Object[][] cases = AuditValueCases.boxedValues();
        BinaryLogRecord r = record();
        AuditValueCases.logBoxed(r);
        r.terminateRecord();
        Path file = Files.createTempFile("boxed", ".flxa");
        try (BinaryLogWriter w = new BinaryLogWriter(Files.newOutputStream(file))) {
            w.processLogRecord(r);
        }
        String tool = AuditValueCases.toolOutput(file);
        Files.delete(file);
        Map<String, String> binary = new LinkedHashMap<>();
        for (String line : tool.split("\n")) {
            int open = line.indexOf("- boxed: { ");
            if (open >= 0) {
                String kv = line.substring(open + "- boxed: { ".length(), line.lastIndexOf('}'));
                binary.put(kv.substring(0, kv.indexOf(": ")), kv.substring(kv.indexOf(": ") + 2));
            }
        }
        Clock clock = clock();
        for (Object[] kv : cases) {
            LogRecord text = new LogRecord(clock);
            text.updateLogLevel(LogLevel.INFO);
            text.triggerObject(new Object());
            text.addRecord("boxed", (String) kv[0], kv[1]);
            text.terminateRecord();
            String s = text.asCharSequence().toString();
            String marker = "- boxed: { " + kv[0] + ": ";
            int at = s.indexOf(marker) + marker.length();
            String textValue = s.substring(at, s.indexOf('}', at));
            assertEquals("AuditLogTool against the text record for " + kv[0], textValue, binary.get((String) kv[0]));
        }
        assertEquals(cases.length, binary.size());
        assertTrue(new String(tool.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8).contains("--- exit 0"));
    }
}
