/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.audit;

import com.telamin.fluxtion.runtime.audit.EventLogControlEvent.LogLevel;
import com.telamin.fluxtion.runtime.time.Clock;
import com.telamin.fluxtion.runtime.time.ClockStrategy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The values the binary audit's Object and CharSequence overloads must handle, written through the public record
 * API only, so the same calls can be replayed against any release and against the text record.
 *
 * <p>{@link #main} writes {@code <dir>/values.flxa} with a deterministic clock, plus the reader's view of it and
 * {@code AuditLogTool}'s text and {@code --stats} output. Run against an earlier release it produces the fixtures
 * under {@code src/test/resources/.../audit/legacy/}, which {@code LegacyAuditFileTest} reads with the current
 * reader and tool and compares byte for byte.
 */
public final class AuditValueCases {

    /** An enum whose toString is not its name, and contains characters YAML treats as structure. */
    public enum Side {
        BUY, SELL;

        @Override
        public String toString() {
            return "side: " + name().toLowerCase();
        }
    }

    /** Key and value of every boxed or Object-logged case, in the order they are logged. */
    public static Object[][] boxedValues() {
        return new Object[][]{
                {"anInteger", Integer.valueOf(42)},
                {"anIntegerMin", Integer.MIN_VALUE},
                {"aLong", Long.valueOf(-7L)},
                {"aLongMax", Long.MAX_VALUE},
                {"aLongMin", Long.MIN_VALUE},
                {"aLongPast2pow53", 9_007_199_254_740_993L},
                {"aShort", Short.valueOf((short) -5)},
                {"aByte", Byte.valueOf((byte) 127)},
                {"aDouble", Double.valueOf(3.4)},
                {"aDoubleNaN", Double.NaN},
                {"aDoubleInf", Double.POSITIVE_INFINITY},
                {"aDoubleNegInf", Double.NEGATIVE_INFINITY},
                {"aDoubleNegZero", -0.0d},
                {"aDoubleMinSub", Double.MIN_VALUE},
                {"aDoubleBig", 1.0E300},
                {"aFloat", Float.valueOf(1.1f)},
                {"aFloatNaN", Float.NaN},
                {"aFloatMax", Float.MAX_VALUE},
                {"aBooleanTrue", Boolean.TRUE},
                {"aBooleanFalse", Boolean.FALSE},
                {"aCharacter", Character.valueOf('x')},
                {"aCharacterDigit", Character.valueOf('7')},
                {"aCharacterColon", Character.valueOf(':')},
                {"aCharacterQuote", Character.valueOf('"')},
                {"aCharacterSpace", Character.valueOf(' ')},
                {"aCharacterHighSurrogate", Character.valueOf('\uD83D')},
                {"aCharacterNonAscii", Character.valueOf('\u00e9')},
                {"anAtomicLong", new AtomicLong(5)},
                {"anAtomicInteger", new AtomicInteger(-3)},
                {"aBigDecimal", new BigDecimal("1.10")},
                {"aBigInteger", new BigInteger("123456789012345678901234567890")},
                {"anEnum", TimeUnit.SECONDS},
                {"anEnumWithToString", Side.BUY},
                {"aNull", null},
        };
    }

    /** Every boxed case through the Object overload, under one node. */
    public static void logBoxed(LogRecord r) {
        for (Object[] kv : boxedValues()) {
            r.addRecord("boxed", (String) kv[0], kv[1]);
        }
    }

    /**
     * Strings built at run time: equal values in distinct instances, different values, and node names and keys
     * that are equal to literals but are not the same reference.
     */
    public static void logRuntimeStrings(LogRecord r) {
        for (int i = 0; i < 3; i++) {
            r.addRecord("text", "equalValue", (CharSequence) new String("same"));
            r.addRecord("text", "equalObject", (Object) Double.toString(2.5));
            r.addRecord("text", "differentValue", (CharSequence) ("v" + i));
            r.addRecord(new String("text"), new String("runtimeKey"), i);
        }
        r.addRecord("text", "builder", new StringBuilder("sb").append(1));
        r.addRecord("text", "empty", (CharSequence) "");
        r.addRecord("text", "nonAscii", (CharSequence) "caf\u00e9 \uD83D\uDE00");
    }

    private static Clock countingClock() {
        long[] next = {1_700_000_000_000L};
        Clock clock = new Clock();
        clock.init();
        clock.setClockStrategy(new ClockStrategy.ClockStrategyEvent(() -> next[0]++));
        return clock;
    }

    /** One event per case group; then a second record instance, as a record swap leaves the writer. */
    public static byte[] writeBinary() throws IOException {
        Clock clock = countingClock();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (BinaryLogWriter w = new BinaryLogWriter(out)) {
            BinaryLogRecord first = new BinaryLogRecord(clock, 8192);
            first.updateLogLevel(LogLevel.INFO);
            write(clock, first, w, 1);
            BinaryLogRecord second = new BinaryLogRecord(clock, 8192);
            second.updateLogLevel(LogLevel.INFO);
            write(clock, second, w, 2);
        }
        return out.toByteArray();
    }

    /** The same calls into the text record, for comparison. */
    public static String writeText() {
        Clock clock = countingClock();
        StringBuilder all = new StringBuilder();
        for (int round = 1; round <= 2; round++) {
            LogRecord text = new LogRecord(clock);
            text.updateLogLevel(LogLevel.INFO);
            text.setRecordEndTime(true);
            for (int phase = 0; phase < 2; phase++) {
                clock.eventReceived("round" + round);
                text.triggerObject("round" + round);
                if (phase == 0) {
                    logBoxed(text);
                } else {
                    logRuntimeStrings(text);
                }
                text.terminateRecord();
                all.append(text.asCharSequence()).append('\n');
                text.clear();
            }
        }
        return all.toString();
    }

    private static void write(Clock clock, BinaryLogRecord r, BinaryLogWriter w, int round) {
        clock.eventReceived("round" + round);
        r.triggerObject("round" + round);
        logBoxed(r);
        r.terminateRecord();
        w.processLogRecord(r);
        clock.eventReceived("round" + round);
        r.triggerObject("round" + round);
        logRuntimeStrings(r);
        r.terminateRecord();
        w.processLogRecord(r);
    }

    /** What the reader delivers, one line per callback, with the raw tag and bits of every entry. */
    public static String readerView(byte[] file) throws IOException {
        StringBuilder sb = new StringBuilder();
        BinaryLogReader.Result result = BinaryLogReader.read(file, new BinaryLogReader.Visitor() {
            @Override
            public void onHeader(int formatVersion, int timeUnit) {
                sb.append("header ").append(formatVersion).append(' ').append(timeUnit).append('\n');
            }

            @Override
            public void onDictionaryEntry(int id, String name) {
                sb.append("dict ").append(id).append(' ').append(escape(name)).append('\n');
            }

            @Override
            public boolean onRecord(int eventTypeId, String eventType, long eventTime, long logTime, long endTime,
                                    int entryCount) {
                sb.append("record ").append(eventTypeId).append(' ').append(eventType).append(' ').append(eventTime)
                        .append(' ').append(logTime).append(' ').append(endTime).append(' ').append(entryCount)
                        .append('\n');
                return true;
            }

            @Override
            public void onEntry(int nodeId, String node, int keyId, String key, int tag, long rawBits) {
                sb.append("entry ").append(nodeId).append(' ').append(escape(node)).append(' ').append(keyId)
                        .append(' ').append(escape(key)).append(' ').append(tag).append(' ').append(rawBits)
                        .append('\n');
            }
        });
        sb.append("result ").append(result).append('\n');
        return sb.toString();
    }

    private static String escape(String s) {
        if (s == null) {
            return "<null>";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 0x20 || c > 0x7e) {
                sb.append(String.format("\\u%04x", (int) c));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /** {@code AuditLogTool} output for {@code file}: stdout, then stderr, then the exit code. */
    public static String toolOutput(Path file, String... options) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        String[] args = new String[options.length + 1];
        System.arraycopy(options, 0, args, 0, options.length);
        args[options.length] = file.toString();
        int exit;
        try (PrintStream o = new PrintStream(out, true, "UTF-8"); PrintStream e = new PrintStream(err, true, "UTF-8")) {
            exit = com.telamin.fluxtion.runtime.audit.tools.AuditLogToolAccess.run(args, o, e);
        }
        return "--- stdout\n" + new String(out.toByteArray(), StandardCharsets.UTF_8)
                + "\n--- stderr\n" + new String(err.toByteArray(), StandardCharsets.UTF_8)
                + "--- exit " + exit + "\n";
    }

    /** Writes the file and the three views of it into {@code args[0]}. */
    public static void main(String[] args) throws IOException {
        Path dir = Paths.get(args[0]);
        Files.createDirectories(dir);
        Path file = dir.resolve("values.flxa");
        Files.write(file, writeBinary());
        Files.write(dir.resolve("values.reader.txt"), readerView(Files.readAllBytes(file)).getBytes(StandardCharsets.UTF_8));
        Files.write(dir.resolve("values.tool.txt"), toolOutput(file).getBytes(StandardCharsets.UTF_8));
        Files.write(dir.resolve("values.stats.txt"), toolOutput(file, "--stats", "--sink", "null").getBytes(StandardCharsets.UTF_8));
        Files.write(dir.resolve("values.text-record.txt"), writeText().getBytes(StandardCharsets.UTF_8));
    }
}
