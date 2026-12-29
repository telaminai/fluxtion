/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.audit;

import java.io.Closeable;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;

/**
 * Writes {@link BinaryLogRecord}s to a stream in the {@link BinaryLogFile} framing.
 *
 * <p>Install it as the audit sink and the log becomes readable by {@link BinaryLogReader}:
 * <pre>
 *   eventLogManager.setLogSink(new BinaryLogWriter(
 *           new BufferedOutputStream(Files.newOutputStream(path), 1 &lt;&lt; 16)));
 * </pre>
 *
 * <p><b>Buffer the stream.</b> The writer does not buffer: each record frame is encoded into a reused
 * array and handed to the stream in ONE {@code write(byte[], int, int)}, so an unbuffered file stream
 * costs one system call per record. What the writer guarantees is the other half: in the steady state
 * - the same record instance, no new dictionary names - it allocates nothing and makes one bulk write
 * per record. A record that introduces names also writes their {@code DICT} frames, and may allocate.
 * The array is reused for the next record, so a stream must not keep a reference to it past the call -
 * none of the JDK's do.
 *
 * <p>The record is reused and cleared after publish, so everything needed is taken during the callback
 * — a sink that keeps a reference and reads it later sees an empty record.
 *
 * <p>Dictionary entries are emitted the first time an id appears, so a reader never meets an id it has
 * not been told about, and the file stays self-describing without repeating names per entry.
 *
 * <p><b>What a refusal guarantees.</b> Every SEMANTIC refusal - an overflowed record, too many entries
 * for the count field, a name too long for its length field - is decided before the first byte of the
 * record is written, so the stream and the writer's dictionary are exactly as they were. That is
 * validation, not transaction: an {@link IOException} from the stream mid-frame leaves a partial frame,
 * which a reader reports as an unreadable tail.
 *
 * <p><b>Running out of ids is not a refusal.</b> Two limits are easy to confuse: this writer's FILE
 * dictionary holds 65,534 names; a {@link BinaryLogRecord}'s own intern table holds 32,766, so one record
 * can never exhaust the file alone, but several record instances can. Each keeps one more id for
 * {@link BinaryLogFile#NOT_RECORDED}. A name or value that cannot be given an id is written as that
 * marker, the record is written, and the loss is counted ({@link #notRecorded()}); see
 * {@link BinaryLogFile#NOT_RECORDED} for exactly what a reader then sees.
 *
 * <p><b>Not thread-safe.</b> One writer thread: the encode buffer, dictionary and cache are unguarded.
 */
public final class BinaryLogWriter implements LogRecordListener, Closeable {

    private final OutputStream out;
    /**
     * One record frame is encoded here and written with one bulk write. Grown only when a record has
     * more entries than any before it, so the steady state allocates nothing.
     */
    private byte[] scratch = new byte[BinaryLogFile.RECORD_FIXED_BYTES + 16 * 64];
    private int dictionaryWritten;
    private long recordsWritten;

    private final int timeUnit;

    /** Writes epoch-millisecond timestamps — Java's default clock — and says so in the header. */
    public BinaryLogWriter(OutputStream out) {
        this(out, BinaryLogFile.TIME_UNIT_EPOCH_MILLIS);
    }

    /**
     * @param timeUnit one of the {@code BinaryLogFile.TIME_UNIT_*} codes. The writer cannot know the
     *                 installed clock's unit - a strategy is a bare {@code long} supplier by design -
     *                 so whoever installs a non-default strategy states the unit here, and the file
     *                 carries it to every reader. Before this field existed the analyser labelled every
     *                 file milliseconds while the C++ runtime wrote nanoseconds into the same fields.
     *                 The unit is stated ONCE, here, for the whole file: the clock strategy is a
     *                 process-wide singleton chosen before the processor is built, and changing it
     *                 while a writer is open produces a file whose header is wrong for every record
     *                 after the change. Start a new writer with the new unit instead.
     *                 See {@link BinaryLogFile#TIME_UNIT_EPOCH_MILLIS} for which fields the unit
     *                 governs - an {@link com.telamin.fluxtion.runtime.event.Event}'s own time is
     *                 not one of them.
     * @throws IllegalArgumentException for a code the format does not define; nothing is written
     */
    public BinaryLogWriter(OutputStream out, int timeUnit) {
        // Before the header. The field is a u16: 65,537 wrapped to 1 and the file claimed
        // milliseconds; 3 was written as 3 and a reader took it for whatever it liked.
        BinaryLogFile.checkTimeUnit(timeUnit);
        this.timeUnit = timeUnit;
        this.out = out;
        try {
            byte[] header = scratch;
            System.arraycopy(BinaryLogFile.MAGIC, 0, header, 0, BinaryLogFile.MAGIC.length);
            int pos = putShort(header, BinaryLogFile.MAGIC.length, BinaryLogFile.FORMAT_VERSION);
            pos = putShort(header, pos, timeUnit);  // was the reserved u16, always 0; 0 still means "unspecified"
            out.write(header, 0, pos);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot write audit log header", e);
        }
    }


    /** The file's dictionary: name -> the id this FILE uses for it. Authoritative over any record. */
    private final java.util.Map<String, Integer> fileIdByName = new java.util.HashMap<>();
    private int nextFileId = 1;

    /**
     * Cache so the common case - one record instance, reused - does no per-record work. The record's ids
     * {@code 1 .. translatedLimit-1}, and its marker if {@code translatedMarker} is set, are translated.
     */
    private BinaryLogRecord lastRecord;
    private int translatedLimit;
    private int translatedMarker;
    private int[] translation = new int[0];

    /**
     * The file id of {@link BinaryLogFile#NOT_RECORDED}, 0 until the file defines it. Ordinary names take file ids
     * 1 to 65,534; 65,535 is kept for the marker, so there is always an id to say "not recorded" with.
     */
    private int fileMarker;
    /** Entries and event types this writer has written as the marker, for any reason. */
    private long notRecorded;

    /** Slot 0 packs nodeId in bits 48-63 and keyId in 32-47; both are record-scoped ids. */
    private static long translateEntry(long slot0, int[] translate) {
        long node = mapped(slot0 >>> 48, translate);
        long key = mapped((slot0 >>> 32) & 0xFFFFL, translate);
        return (node << 48) | ((key & 0xFFFFL) << 32) | (slot0 & 0xFFFFFFFFL);
    }

    /** Id 0 is "none" and stays 0; an id the record never described passes through unchanged. */
    private static long mapped(long id, int[] translate) {
        return id > 0 && id < translate.length && translate[(int) id] != 0 ? translate[(int) id] : id;
    }

    private static final long TAG_CHARSEQ = 5, TAG_OBJECT = 6, TAG_FAILURE = BinaryRecordDecoder.TAG_FAILURE;

    @Override
    public void processLogRecord(LogRecord logRecord) {
        if (!(logRecord instanceof BinaryLogRecord)) {
            throw new IllegalArgumentException("BinaryLogWriter needs a BinaryLogRecord, got "
                    + logRecord.getClass().getName()
                    + " — build with addLowLatencyEventLog(level, AuditRecordFormat.BINARY)");
        }
        BinaryLogRecord record = (BinaryLogRecord) logRecord;
        // ONE representability rule, owned by the record and shared with encodeTo(). An overflowed
        // record is not a record (its tail was dropped), and more entries than the u16 count field
        // holds would wrap the count and corrupt the file. Both are refused before any RECORD byte -
        // and before any DICTIONARY byte, so a refused record leaves the file exactly as it was.
        record.checkEncodable();
        try {
            int[] translate = translationFor(record);
            int entries = record.length() / 16;
            int frameBytes = BinaryLogFile.RECORD_FIXED_BYTES + entries * 16;
            // Geometric growth: a stream of slowly widening records reallocates O(log n) times, not once
            // per new maximum.
            byte[] frame = scratch.length >= frameBytes ? scratch
                    : (scratch = new byte[Math.max(frameBytes, 2 * scratch.length)]);
            frame[0] = (byte) BinaryLogFile.FRAME_RECORD;
            int pos = putShort(frame, 1, entries);
            // TRANSLATED. eventTypeId is allocated by the record's own tableId(), so it is exactly as
            // record-scoped as the node, key and value ids below - and it was the one id left out. A
            // replacement record allocated B into the id A held in the first record, and the file went
            // on calling that id A: a B event silently recorded as A, integrity counter clean. The
            // highest-risk polarity an audit system has.
            int eventType = (int) mapped(record.eventTypeId(), translate);
            pos = putShort(frame, pos, eventType);
            pos = putLong(frame, pos, record.eventTime());
            pos = putLong(frame, pos, record.logTime());
            pos = putLong(frame, pos, record.endTime());
            long[] slots = record.slots();
            final int m = fileMarker;
            if (m == 0) {
                // the file has never run out: nothing can be the marker, so nothing is checked
                for (int i = 0; i < entries * 2; i += 2) {
                    pos = putLong(frame, pos, translateEntry(slots[i], translate));
                    // A CharSequence/Object VALUE, and a failure's class name, is a dictionary id too, so it needs
                    // the same mapping.
                    long tag = slots[i] & 0xFFL;
                    pos = putLong(frame, pos, tag == TAG_CHARSEQ || tag == TAG_OBJECT || tag == TAG_FAILURE
                            ? mapped(slots[i + 1], translate)
                            : slots[i + 1]);
                }
            } else {
                if (eventType == m) {
                    notRecorded++;
                }
                for (int i = 0; i < entries * 2; i += 2) {
                    long slot0 = translateEntry(slots[i], translate);
                    long tag = slot0 & 0xFFL;
                    boolean dictionaryValue = tag == TAG_CHARSEQ || tag == TAG_OBJECT || tag == TAG_FAILURE;
                    long value = dictionaryValue ? mapped(slots[i + 1], translate) : slots[i + 1];
                    int node = (int) (slot0 >>> 48) & 0xFFFF;
                    int key = (int) (slot0 >>> 32) & 0xFFFF;
                    if (node == m || key == m) {
                        // The record's own rule, for names the FILE could not give an id: the value is not shown
                        // under a name it was not logged with, and an unnamed node's trace is not a trace.
                        slot0 = ((long) node << 48) | ((long) m << 32) | TAG_OBJECT;
                        value = m;
                        notRecorded++;
                    } else if (dictionaryValue && value == m) {
                        notRecorded++;
                    }
                    pos = putLong(frame, pos, slot0);
                    pos = putLong(frame, pos, value);
                }
            }
            // ONE write per record. The frame used to be written a byte at a time - 93 single-byte
            // writes for a four-entry record - which on an unbuffered file stream is a system call per
            // byte, and through a BufferedOutputStream still a synchronized call per byte.
            out.write(frame, 0, pos);
            recordsWritten++;
        } catch (IOException e) {
            throw new UncheckedIOException("cannot write audit record", e);
        }
    }

    /**
     * Maps this record's ids onto the FILE's ids, emitting any name the file has not described yet.
     *
     * <p><b>Why a translation and not a high-water mark.</b> A dictionary id is scoped to the RECORD
     * that allocated it; the file's dictionary is scoped to the writer. Those coincide only while one
     * record instance is reused, which is what the runtime normally does — but not what the API
     * promises: {@code EventLogControlEvent} can replace the {@code LogRecord} at runtime without
     * replacing the sink, and {@code EventLogManager} documents that swap as supported. On replacement
     * the new record allocates its own ids, so the same graph can allocate the same ids to different names.
     *
     * <p>Assuming the mark was enough produced a cleanly-parsed file with every entry after the swap
     * attributed to the wrong node. Refusing the swap instead, as an earlier fix did, was honest but
     * rejected a published contract. Translating honours it: names are the identity, ids are an
     * encoding detail of whoever allocated them.
     *
     * <p><b>Incremental.</b> A record's ids only grow and are never reassigned, so for the same record instance
     * only the ids allocated since the last call are new, and only they are translated: the record hands them
     * over by id ({@code nameOf}) without building its dictionary. The steady state - same instance, no new ids -
     * costs two int compares and allocates nothing (pinned by {@code BinaryLogWriterSteadyStateTest}); a record
     * that adds one name costs that name, not a walk of every name before it. A new record instance is
     * translated from its first id.
     *
     * <p><b>When the file runs out.</b> Ordinary names take file ids 1 to 65,534. A name past that is mapped to
     * the file's marker, {@link BinaryLogFile#NOT_RECORDED}, defined at id 65,535 the first time it is needed
     * (or at the id the marker's text already has), and the record is written: refusing it threw from inside
     * the event cycle. An id is never defined twice and never reused.
     */
    private int[] translationFor(BinaryLogRecord record) throws IOException {
        final int limit = record.idLimit();
        final int recordMarker = record.markerIdOrZero();
        final boolean sameRecord = record == lastRecord;
        if (sameRecord && limit == translatedLimit && recordMarker == translatedMarker) {
            return translation;
        }
        final int from = sameRecord ? translatedLimit : 1;
        final boolean markerIsNew = recordMarker >= limit && (!sameRecord || translatedMarker != recordMarker);
        // PREFLIGHT, then emit. A review found the oversize-name refusal firing AFTER earlier names
        // of the same record had been written as DICT frames: the stream was well-formed but not
        // unchanged, and the writer's id table had advanced for a record that was never written. So
        // every semantic refusal - a name too long for its length field - is decided over the whole
        // record before the first byte of it.
        for (int id = from; id < limit; id++) {
            String name = record.nameOf(id);
            if (name != null && !fileIdByName.containsKey(name)) {
                checkNameLength(name);
            }
        }
        int[] map = sameRecord ? translation : new int[0];
        int needed = Math.max(limit, markerIsNew ? recordMarker + 1 : 0);
        if (map.length < needed) {
            map = java.util.Arrays.copyOf(map, Math.max(needed, Math.min(2 * map.length, Short.MAX_VALUE + 1)));
        }
        for (int id = from; id < limit; id++) {
            String name = record.nameOf(id);
            if (name != null) {
                map[id] = fileIdFor(name);
            }
        }
        if (markerIsNew) {
            map[recordMarker] = fileIdFor(BinaryLogFile.NOT_RECORDED);
        }
        lastRecord = record;
        translatedLimit = limit;
        translatedMarker = recordMarker;
        translation = map;
        return map;
    }

    /** The file id for {@code name}, defining it if the file has an id left, else the file's marker. */
    private int fileIdFor(String name) throws IOException {
        Integer fileId = fileIdByName.get(name);
        if (fileId != null) {
            return fileId;
        }
        if (nextFileId < BinaryLogFile.MAX_DICTIONARY_ID) {
            int id = nextFileId++;
            emitDictionaryEntry(id, name);
            if (BinaryLogFile.NOT_RECORDED.equals(name)) {
                fileMarker = id;
            }
            return id;
        }
        if (fileMarker == 0) {
            fileMarker = BinaryLogFile.MAX_DICTIONARY_ID;
            emitDictionaryEntry(fileMarker, BinaryLogFile.NOT_RECORDED);
        }
        return fileMarker;
    }

    /**
     * The length field is u16. Without this check a longer name wrote a TRUNCATED length followed by
     * every byte, so the reader resumed mid-string and read payload as frame tags. Reachable from a
     * public API: audit VALUES are interned as dictionary names. Run in the preflight, before any byte.
     */
    private static void checkNameLength(String name) {
        int utf8Length = utf8Length(name);
        if (utf8Length > BinaryLogFile.MAX_DICTIONARY_NAME_BYTES) {
            throw new IllegalStateException(
                    "audit dictionary name is " + utf8Length + " UTF-8 bytes; the record format's "
                            + "length field holds at most " + BinaryLogFile.MAX_DICTIONARY_NAME_BYTES
                            + ". Writing it would corrupt the file rather than truncate the name. "
                            + "Nothing was written. This is almost always a long String VALUE being "
                            + "logged as an audit entry; log an identifier instead.");
        }
    }

    /**
     * UTF-8 length without allocating the bytes - the preflight runs once per NEW name only. Must agree
     * with {@code getBytes(UTF_8).length}, which is what {@link #emitDictionaryEntry} writes; a test pins
     * that for pairs and lone surrogates. Package-visible for that test.
     */
    static int utf8Length(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 0x80) n += 1;
            else if (c < 0x800) n += 2;
            else if (Character.isHighSurrogate(c) && i + 1 < s.length() && Character.isLowSurrogate(s.charAt(i + 1))) { n += 4; i++; }
            else if (Character.isSurrogate(c)) n += 1;   // a lone surrogate: getBytes(UTF_8) writes '?'
            else n += 3;
        }
        return n;
    }

    private void emitDictionaryEntry(int id, String name) throws IOException {
        byte[] utf8 = name.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] head = scratch;      // at least RECORD_FIXED_BYTES long; a DICT head is 5
        head[0] = (byte) BinaryLogFile.FRAME_DICT;
        int pos = putShort(head, 1, id);
        pos = putShort(head, pos, utf8.length);
        out.write(head, 0, pos);
        out.write(utf8);
        fileIdByName.put(name, id);
    }

    /**
     * How many entries, and event types, this writer has written as {@link BinaryLogFile#NOT_RECORDED}: those the
     * record could not give an id ({@link BinaryLogRecord#notRecorded()}) and those the FILE could not. Zero for a
     * file in which every value was recorded. {@code AuditLogTool --stats} reads the same count back from the file.
     */
    public long notRecorded() {
        return notRecorded;
    }

    public long recordsWritten() {
        return recordsWritten;
    }

    /** Big-endian u16 at {@code pos}; returns the next position. */
    private static int putShort(byte[] b, int pos, int v) {
        b[pos] = (byte) (v >>> 8);
        b[pos + 1] = (byte) v;
        return pos + 2;
    }

    /** Big-endian i64 at {@code pos}; returns the next position. */
    private static int putLong(byte[] b, int pos, long v) {
        for (int shift = 56; shift >= 0; shift -= 8) {
            b[pos++] = (byte) (v >>> shift);
        }
        return pos;
    }

    @Override
    public void close() throws IOException {
        out.close();
    }
}
