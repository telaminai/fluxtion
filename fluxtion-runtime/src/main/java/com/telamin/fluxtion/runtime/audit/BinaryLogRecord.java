/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.audit;

import com.telamin.fluxtion.runtime.event.Event;
import com.telamin.fluxtion.runtime.time.Clock;

import java.util.HashMap;

/**
 * A {@link LogRecord} that writes <b>bits, not characters</b>.
 *
 * <p>Installed through the seam that already exists — {@code new EventLogControlEvent(record)} — so no
 * core change is needed to measure it. Every one of the seven {@code addRecord} overloads is
 * overridden; none of them touches the inherited {@code StringBuilder}.
 *
 * <h2>Wire shape</h2>
 * Names are not written. A node name or property key is interned once to a {@code short} id, and only
 * the id goes on the wire; the id table is written out separately (it is fixed after warm-up, being
 * generated code passing String constants). A value is a 1-byte type tag plus its raw bits.
 *
 * <pre>
 *   record  := header, entry*, terminator
 *   header  := 0x01, eventTime:long, logTime:long, eventTypeId:short
 *   entry   := nodeId:short, keyId:short, tag:byte, bits
 *   term    := 0x00, endTime:long
 * </pre>
 *
 * <p>The dictionary is what buys the compression: a 17-character double becomes 8 bytes, and
 * {@code "        - notional: { value: "} becomes 4.
 */
public final class BinaryLogRecord extends LogRecord {

    private static final byte TAG_DOUBLE = 1, TAG_LONG = 2, TAG_INT = 3, TAG_CHAR = 4,
            TAG_CHARSEQ = 5, TAG_OBJECT = 6, TAG_BOOL = 7, TAG_TRACE = 8,
            TAG_FAILURE = (byte) BinaryRecordDecoder.TAG_FAILURE;
    /** Whether a header was written since the last {@link #clear()}: only a started record can be marked failed. */
    private boolean started;

    /**
     * Retained only so existing harnesses that set {@code -Dclock=...} still start. It no longer selects
     * anything: this record now takes its times the way {@link LogRecord} documents them, which is the
     * only correct behaviour and was never one of the three modes this switch offered.
     *
     * @deprecated the clock mode was a benchmark switch that reached production code. It will be
     *             removed; nothing should read it.
     */
    @Deprecated
    public static String clockMode = "fixed";




    /**
     * Open-addressed identity table — the fix for interning, Round 63 §19.5.
     *
     * <p>The map version cost 30.7 ns/event on JIT and 27.5 on native, because a one-slot-per-role
     * cache misses whenever two nodes alternate and every miss falls through to
     * {@code IdentityHashMap.get}. Generated code passes interned String constants, so identity is the
     * right comparison and a power-of-two table with linear probing resolves a name in one array read
     * and one reference compare on the hit path — no hashing of characters, no Map call.
     *
     * <p>Sized generously and never resized: the name set is fixed after warm-up because it comes from
     * constants in generated source. A full table falls back to the map rather than looping.
     *
     * <p>A miss is resolved by EQUALITY ({@link #intern}), so a name built at run time - equal to a literal but
     * another instance - gets the literal's id, never a new one. The table holds at most {@code TBL} references.
     */
    private static final int TBL = 256, MASK = TBL - 1;
    private final String[] tblKey = new String[TBL];
    private final short[] tblVal = new short[TBL];

    private short tableId(String name) {
        int i = System.identityHashCode(name) & MASK;
        for (int probe = 0; probe < 8; probe++) {
            String k = tblKey[i];
            if (k == name) { cacheHits++; return tblVal[i]; }
            if (k == null) {
                cacheMisses++;
                short id = intern(name);
                tblKey[i] = name;
                tblVal[i] = id;
                return id;
            }
            i = (i + 1) & MASK;
        }
        cacheMisses++;
        return intern(name);
    }

    /**
     * Entries are written as <b>two aligned {@code long} stores</b>, not thirteen bounds-checked byte
     * stores: the header packs {@code nodeId | keyId | tag} into one slot and the value occupies the
     * next.
     *
     * <p>Measured on a 30-node converging graph, 11.75 entries per event, against the byte loop this
     * replaces: <b>native −51.4 ns</b>, JIT unchanged. It also beats a {@code VarHandle} byte-array
     * view by 19.7 ns on native — and unlike {@code VarHandle} it is <b>pure Java 8</b>, so it ships
     * here rather than needing a multi-release jar or a generated writer.
     *
     * <p>Two aligned array stores are the simplest thing either compiler can emit: no unaligned access,
     * no byte assembly, nothing that has to be recognised and folded. HotSpot folds the byte loop
     * already, which is why it gains nothing; native-image does not, which is why it gains 51 ns.
     */
    private final long[] slots;
    private int slot;

    /**
     * The record header. Held as fields rather than written into the slot array so that entries stay
     * uniformly two slots each — the property a reader relies on to skip an entry without decoding it.
     *
     * <p>An earlier version wrote the header into the byte buffer while entries went to slots, and
     * {@link #length()} reported only the slots. The header was therefore built and then silently
     * discarded: no sink could see the event time, the log time, the event type or the end time.
     */
    private long eventTime;
    private long logTime;
    private long endTime;
    private int eventTypeId;

    private final byte[] buf;
    private int pos;
    private boolean overflow;

    /**
     * Interning by EQUALITY: the identity table above is the fast path, this map is what an identity miss consults,
     * so a name or value built at run time resolves to the id its equal text already holds. It used to be an
     * {@code IdentityHashMap}, and every new String instance of the same text took a new id - a boxed number logged
     * as an Object made a new String per event, and 32,767 events of one value exhausted the dictionary.
     */
    private final HashMap<String, Short> ids = new HashMap<>();
    /** The same dictionary indexed by id, so a reader of this record can take new names without a map walk. */
    private String[] names = new String[64];
    private short nextId = 1;

    /** The id kept for {@link BinaryLogFile#NOT_RECORDED}: the one a signed short has past the ordinary ids. */
    static final short MARKER_ID = Short.MAX_VALUE;
    /** The marker's id once the dictionary has run out; 0 until then, so a record that never does pays nothing. */
    private short marker;
    /** Entries and event types written as the marker, over this record's life. */
    private long notRecorded;
    /** How far {@link #sealNotRecorded()} has looked: slots below this are final; the header is counted. */
    private int sealedSlots;
    private boolean headerSealed;
    /** Two slots, not one: {@code head()} alternates node then key, so a single slot never hits. */
    private long cacheHits, cacheMisses;

    /** Default capacity — 8 KB holds ~600 entries, well beyond any single event's record. */
    public BinaryLogRecord(Clock clock) {
        this(clock, 8192);
    }

    public BinaryLogRecord(Clock clock, int capacity) {
        super(clock);
        this.buf = new byte[capacity];
        this.slots = new long[capacity / 4];
    }

    private short nodeId(String name) {
        return tableId(name);
        /*        if (name == lastNode) {          // reference equality — generated code passes constants
            cacheHits++;
            return lastNodeId;
        }
        cacheMisses++;
        lastNode = name;
        return lastNodeId = intern(name);
        */
    }

    private short keyId(String name) {
        return tableId(name);
        /*        if (name == lastKey) {
            cacheHits++;
            return lastKeyId;
        }
        cacheMisses++;
        lastKey = name;
        return lastKeyId = intern(name);
        */
    }

    /**
     * Interns a name to a dictionary id; once the ids are exhausted, returns the id of
     * {@link BinaryLogFile#NOT_RECORDED} instead.
     *
     * <p>Ids are a signed {@code short} because that is what the record format writes. Without a bound
     * {@code nextId++} wrapped at 32767 to -32768, and the next {@link #dictionary()} call then
     * did {@code new String[-32768]} and threw {@code NegativeArraySizeException} from inside the
     * publish path. Reachable without an enormous graph: String and Object audit VALUES are interned
     * here too, so a node logging distinct strings consumes the space dynamically.
     *
     * <p>Ordinary names take ids 1 to 32,766; 32,767 ({@link #MARKER_ID}) is kept from the start for the marker,
     * so there is always an id to say "not recorded" with. This used to throw, from inside the event cycle, and
     * every later event that logged a new text failed the same way. The audit must not stop the processor: the
     * entry is written with the marker and counted ({@link #notRecorded()}); {@link #sealNotRecorded()} makes sure
     * an entry whose node or key is the marker does not show its value under it.
     *
     * <p>Never reused or wrapped: a reused id relabels every earlier entry that held it, which corrupts a log in
     * a way no reader can detect.
     *
     * <p>Looked up by EQUALITY, so equal text is one id however many String instances carry it. The callers keep
     * an identity table in front of this ({@link #tableId}, {@link #textId}), so a literal resolves in one probe
     * and only a miss pays for hashing the characters - once per String instance, since a String caches its hash.
     */
    private short intern(String name) {
        Short existing = ids.get(name);
        if (existing != null) {
            return existing;
        }
        if (nextId == MARKER_ID) {
            return markerId();
        }
        short id = nextId++;
        ids.put(name, id);
        if (id >= names.length) {
            names = java.util.Arrays.copyOf(names, Math.min(Short.MAX_VALUE + 1, names.length * 2));
        }
        names[id] = name;
        return id;
    }

    /**
     * A text VALUE's id. Like {@link #tableId}, an identity hit is one probe; unlike it, a miss is cached only
     * when the text took a NEW id. Values are often built at run time - a {@code toString()} per event - and
     * caching every instance would fill the table with Strings that are never seen again, crowding out the names
     * it exists for. A null text (a {@code toString()} that returned null) is id 0, as a null value is.
     */
    private short textId(String text) {
        if (text == null) {
            return 0;
        }
        int i = System.identityHashCode(text) & MASK;
        for (int probe = 0; probe < 8; probe++) {
            String k = tblKey[i];
            if (k == text) { cacheHits++; return tblVal[i]; }
            if (k == null) {
                break;
            }
            i = (i + 1) & MASK;
        }
        cacheMisses++;
        short before = nextId;
        short id = intern(text);
        if (nextId != before) {
            cacheInTable(text, id);
        }
        return id;
    }

    /**
     * The marker's id, allocated the first time the dictionary runs out: {@link #MARKER_ID}, unless the marker's
     * text already holds an ordinary id. Not defined before it is needed, so a record that never runs out has the
     * same dictionary, and writes the same file, as before the marker existed.
     */
    private short markerId() {
        if (marker == 0) {
            Short existing = ids.get(BinaryLogFile.NOT_RECORDED);
            if (existing != null) {
                marker = existing;
            } else {
                marker = MARKER_ID;
                ids.put(BinaryLogFile.NOT_RECORDED, MARKER_ID);
                if (names.length <= MARKER_ID) {
                    names = java.util.Arrays.copyOf(names, MARKER_ID + 1);
                }
                names[MARKER_ID] = BinaryLogFile.NOT_RECORDED;
            }
        }
        return marker;
    }

    /**
     * Applies the not-recorded rule to the entries written since the last call, and counts them. Run when the
     * record closes and before either emission path writes it, and nowhere else, so every consumer - the writer, {@link #encodeTo},
     * a sink reading {@link #slots()} after the close - sees the same entries.
     *
     * <ul>
     * <li>An entry whose NODE or KEY is the marker becomes {@code node, marker, OBJECT, marker}: the value it
     * carried - typed or not - is not shown under a name it was not logged with, and a trace of an unnamed node is
     * not a trace of anything. The node stays when it is known.</li>
     * <li>An entry whose text VALUE is the marker keeps its node and key. A failure entry's class name is such a
     * value.</li>
     * <li>A record whose event type is the marker is counted once.</li>
     * </ul>
     *
     * <p>Kept off the per-entry path on purpose: {@code writeSlots} is unchanged, and until the dictionary runs
     * out this costs one field read per record.
     */
    private void sealNotRecorded() {
        final int m = marker;
        if (m == 0) {
            return;
        }
        if (!headerSealed) {
            headerSealed = true;
            if (eventTypeId == m) {
                notRecorded++;
            }
        }
        for (int i = sealedSlots; i + 1 < slot; i += 2) {
            long s0 = slots[i];
            int node = (int) (s0 >>> 48) & 0xFFFF;
            int key = (int) (s0 >>> 32) & 0xFFFF;
            int tag = (int) (s0 & 0xFF);
            if (node == m || key == m) {
                slots[i] = ((long) node << 48) | ((long) m << 32) | TAG_OBJECT;
                slots[i + 1] = m;
                notRecorded++;
            } else if ((tag == TAG_CHARSEQ || tag == TAG_OBJECT || tag == TAG_FAILURE) && slots[i + 1] == m) {
                notRecorded++;
            }
        }
        sealedSlots = slot;
    }

    /** Puts {@code name -> id} in the identity table if its probe run has room; a full run is left alone. */
    private void cacheInTable(String name, short id) {
        int i = System.identityHashCode(name) & MASK;
        for (int probe = 0; probe < 8; probe++) {
            if (tblKey[i] == null) {
                tblKey[i] = name;
                tblVal[i] = id;
                return;
            }
            i = (i + 1) & MASK;
        }
    }

    private void u8(int v) {
        if (pos < buf.length) { buf[pos++] = (byte) v; } else { overflow = true; }
    }

    private void u16(int v) {
        if (pos + 2 <= buf.length) {
            buf[pos++] = (byte) (v >>> 8); buf[pos++] = (byte) v;
        } else { overflow = true; }
    }

    /**
     * Written a byte at a time because {@code fluxtion-runtime} targets <b>Java 8</b> and
     * animal-sniffer enforces it, so {@code VarHandle} byte-array views are unavailable here.
     *
     * <p>That is not purely a loss. Measured on a 30-node graph logging 11.75 entries per event, a
     * single unaligned {@code VarHandle} store against this loop: <b>native 115.8 → 81.3 ns</b> but
     * <b>JIT 54.6 → 63.2</b>. HotSpot already folds this loop and pays for the {@code VarHandle}
     * indirection; native-image does not fold it and gains 34 ns. So the byte loop is the better choice
     * on a JIT and the worse one on native, and a native deployment wanting the 34 ns needs a
     * multi-release jar or a separate module — recorded as a known gap, not a defect.
     */
    private void i64(long v) {
        if (pos + 8 <= buf.length) {
            buf[pos++] = (byte) (v >>> 56); buf[pos++] = (byte) (v >>> 48);
            buf[pos++] = (byte) (v >>> 40); buf[pos++] = (byte) (v >>> 32);
            buf[pos++] = (byte) (v >>> 24); buf[pos++] = (byte) (v >>> 16);
            buf[pos++] = (byte) (v >>> 8);  buf[pos++] = (byte) v;
        } else { overflow = true; }
    }

    private void i32(int v) {
        if (pos + 4 <= buf.length) {
            buf[pos++] = (byte) (v >>> 24); buf[pos++] = (byte) (v >>> 16);
            buf[pos++] = (byte) (v >>> 8);  buf[pos++] = (byte) v;
        } else { overflow = true; }
    }

    /**
     * The time processing BEGAN — {@link Clock#getProcessTime()}, the reading {@code Clock.eventReceived}
     * already took for this event. Not a fresh wall-clock call: {@link LogRecord#logTime()} documents
     * why, and this subclass previously ignored it.
     */
    private long logTimeNow() {
        return clock.getProcessTime();
    }

    /**
     * The time processing COMPLETED — deliberately a live reading, because {@code endTime - logTime} is
     * the processing duration and a cached value would report every event as taking zero time.
     *
     * <p>Only called when {@link #recordEndTime} is set. It is ON by default: it is the second clock
     * read on an audited event path, and a deployment that does not consume the duration is paying for
     * a field nothing looks at.
     */
    private long endTimeNow() {
        return clock.getWallClockTime();
    }

    // ---- the id path: EventLogger resolved these once per node, so nothing is looked up here ----


    @Override
    public int internName(String name) {
        return intern(name);
    }

    private void headById(int sourceRef, int keyRef) {
        u16(sourceRef);
        u16(keyRef);
    }

    @Override
    public void addRecord(int sourceRef, int keyRef, double value) {
        writeSlots(sourceRef, keyRef, TAG_DOUBLE, Double.doubleToRawLongBits(value));
    }

    /** Two aligned stores: the packed header, then the raw value bits. */
    private void writeSlots(int sourceRef, int keyRef, byte tag, long bits) {
        if (terminated) {
            // a write after a close that kept the record reopens it; see LogRecord#terminateRecord
            resetTermination();
        }
        if (slot + 2 <= slots.length) {
            slots[slot] = ((long) sourceRef << 48) | ((long) (keyRef & 0xFFFF) << 32) | (tag & 0xFFL);
            slots[slot + 1] = bits;
            slot += 2;
            // firstProp is deliberately NOT written here. It exists so terminateRecord can answer
            // "did anything get logged", and on this path `slot` already answers it — so the store
            // was pure repetition, 11.75 times per event on the measured graph.
        } else {
            overflow = true;
        }
    }

    @Override
    public void addRecord(int sourceRef, int keyRef, long value) {
        writeSlots(sourceRef, keyRef, TAG_LONG, value);
    }

    @Override
    public void addRecord(int sourceRef, int keyRef, int value) {
        writeSlots(sourceRef, keyRef, TAG_INT, value);
    }

    @Override
    public void addRecord(int sourceRef, int keyRef, boolean value) {
        writeSlots(sourceRef, keyRef, TAG_BOOL, value ? 1L : 0L);
    }

    /**
     * char was the one primitive with no id/slot path, so it went to the byte buffer this record
     * abandons: {@code length()} describes only the slot array, so the record reported itself
     * publishable while the file declared zero entries and the value was gone with nothing said.
     */
    @Override
    public void addRecord(int sourceRef, int keyRef, char value) {
        writeSlots(sourceRef, keyRef, TAG_CHAR, value);
    }

    private void head(String sourceId, String propertyKey) {
        u16(nodeId(sourceId));
        u16(propertyKey == null ? 0 : keyId(propertyKey));
    }

    /**
     * The STRING-KEY overloads, routed to slots like their indexed twins.
     *
     * <p>These wrote node id, key id, tag and value into {@code buf} — the byte buffer this record
     * does not publish. {@code length()} reports {@code slots * 8} and the writer reads only slots, so
     * {@code addRecord("node", "price", 1.25)} produced a record that called itself publishable and a
     * file declaring zero entries. Every primitive on this family was affected, not just char: the
     * indexed path was fixed for char and this one was left behind.
     *
     * <p>Interning the names here costs a map lookup that the indexed path avoids by caching ids in
     * the logger. That is the correct trade: this overload exists for callers who have names rather
     * than ids, and a slower entry is worth more than a silently discarded one.
     */
    @Override
    public void addRecord(String sourceId, String propertyKey, double value) {
        writeSlots(nodeId(sourceId), keyRefOf(propertyKey), TAG_DOUBLE,
                Double.doubleToRawLongBits(value));
        firstProp = false;
    }

    @Override
    public void addRecord(String sourceId, String propertyKey, long value) {
        writeSlots(nodeId(sourceId), keyRefOf(propertyKey), TAG_LONG, value);
        firstProp = false;
    }

    @Override
    public void addRecord(String sourceId, String propertyKey, int value) {
        writeSlots(nodeId(sourceId), keyRefOf(propertyKey), TAG_INT, value);
        firstProp = false;
    }

    @Override
    public void addRecord(String sourceId, String propertyKey, char value) {
        writeSlots(nodeId(sourceId), keyRefOf(propertyKey), TAG_CHAR, value);
        firstProp = false;
    }

    @Override
    public void addRecord(String sourceId, String propertyKey, boolean value) {
        writeSlots(nodeId(sourceId), keyRefOf(propertyKey), TAG_BOOL, value ? 1L : 0L);
        firstProp = false;
    }

    /** A null key keeps id 0, as {@link #head} did, rather than interning the string "null". */
    private int keyRefOf(String propertyKey) {
        return propertyKey == null ? 0 : keyId(propertyKey);
    }

    /**
     * A string value, written as a normal two-slot entry with the value INTERNED.
     *
     * <p>It used to write a length and then the characters into the byte buffer, and that buffer is
     * not the structure {@code length()} describes — so every string-valued entry was silently dropped
     * from the record. Not a rendering problem: the reader parses two-slot entries and there was no
     * entry to parse, so {@code auditLog.info("mapFunction", auditInfo)} produced nothing at all. This
     * is the same defect that hid {@code addTrace}, in the one overload family it was not fixed for.
     *
     * <p>Found by comparing the audit log a Java data flow writes against the log the C++ target writes
     * for the same graph: the C++ side had six entries per event the Java side did not, and all six
     * were the string-valued ones naming WHICH function ran.
     *
     * <p>Interning rather than inlining the characters is what makes it fit: a value slot is 64 bits,
     * and an audit string is nearly always a constant — a method reference's audit name, an event type
     * — so the dictionary already holds it and the id costs nothing to repeat. Text built at run time is
     * interned by equality ({@link #textId}), so equal text repeats one id too.
     */
    @Override
    public void addRecord(String sourceId, String propertyKey, CharSequence value) {
        writeSlots(tableId(sourceId), propertyKey == null ? 0 : keyId(propertyKey),
                TAG_CHARSEQ, value == null ? 0 : textId(value.toString()));
    }

    /**
     * Text the producer declared to be a String. The CHARSEQ tag already says "string" on the wire, so
     * this is the CharSequence entry unchanged; text renderers (AuditLogTool) type CHARSEQ as a String.
     */
    @Override
    public void addTextRecord(String sourceId, String propertyKey, CharSequence value) {
        addRecord(sourceId, propertyKey, value);
    }

    /**
     * An arbitrary object. A boxed primitive is written as the VALUE it is, in its primitive's tag; anything
     * else is rendered once with {@code toString()} and interned by equality as text.
     *
     * <ul>
     * <li>{@code Integer}, {@code Short}, {@code Byte}: INT. {@code Long}: LONG. {@code Double}: DOUBLE, raw bits,
     * so a NaN payload and a negative zero survive. {@code Boolean}: BOOL. {@code Character}: CHAR. Each renders
     * exactly as the wrapper's {@code toString()}, so text output is unchanged, and the type now reaches a reader
     * that types by tag: as OBJECT text, the format says a boxed {@code 3.4} was the String "3.4".</li>
     * <li>{@code Float} stays text. The format has no float tag, and widened to a DOUBLE {@code 1.1f} would read
     * {@code 1.100000023841858}: the value is the same number, but not the figure that was logged.</li>
     * <li>Every other type - {@code AtomicLong}, {@code BigDecimal}, an enum, a user type - stays text: a
     * {@code BigDecimal} has no lossless primitive, and a mutable holder or an enum is not a boxed value.</li>
     * </ul>
     *
     * <p>The test is the exact class, and every wrapper is final, so no subclass with its own {@code toString()}
     * can be typed by mistake. Before this, a boxed number logged per event was a new String per event, and with
     * identity interning a new dictionary id per event: the processor stopped after 32,767 of them.
     *
     * <p>A deployment aiming at the latency profile should not be logging Objects — boxing and
     * {@code toString()} allocate. It is here so the record is complete, not because it is fast.
     */
    @Override
    public void addRecord(String sourceId, String propertyKey, Object value) {
        int node = tableId(sourceId);
        int key = propertyKey == null ? 0 : keyId(propertyKey);
        if (value != null) {
            Class<?> type = value.getClass();
            if (type == Integer.class) {
                writeSlots(node, key, TAG_INT, (Integer) value);
                return;
            } else if (type == Long.class) {
                writeSlots(node, key, TAG_LONG, (Long) value);
                return;
            } else if (type == Double.class) {
                writeSlots(node, key, TAG_DOUBLE, Double.doubleToRawLongBits((Double) value));
                return;
            } else if (type == Boolean.class) {
                writeSlots(node, key, TAG_BOOL, (Boolean) value ? 1L : 0L);
                return;
            } else if (type == Character.class) {
                writeSlots(node, key, TAG_CHAR, (Character) value);
                return;
            } else if (type == Short.class || type == Byte.class) {
                writeSlots(node, key, TAG_INT, ((Number) value).intValue());
                return;
            }
        }
        // Id 0 for null, as the CharSequence path does - rather than interning the literal "NULL", which burned
        // a dictionary id. The text record's Object path wrote "NULL" too until both were aligned to the
        // lowercase literal the analyser reads as a null value.
        writeSlots(node, key, TAG_OBJECT, value == null ? 0 : textId(value.toString()));
    }

    /**
     * A node invocation, written as a normal two-slot entry with {@link #TAG_TRACE}: node id, no key,
     * no value.
     *
     * <p>It previously went to the byte buffer via {@code head()}, which {@link #length()} does not
     * describe — {@code length()} sizes the slot region — so a trace produced no visible bytes and,
     * because nothing marked the record as having content, a trace-only record was never published at
     * all. Tracing is off under {@code LOW_LATENCY_AUDIT}, which is why it went unnoticed.
     *
     * <p>{@code tableId} rather than {@code intern}: the caller passes its own {@code logSourceId},
     * a stable reference, so the identity table resolves it in one probe.
     */
    @Override
    public void addTrace(String sourceId) {
        writeSlots(tableId(sourceId), 0, TAG_TRACE, 0L);
    }

    /**
     * The slot at which the direction last turned ({@link #unwindStarted()}), or -1. Kept, not acted on, until the next
     * turn or the close: only then is the first entry after the turn known.
     */
    private int unwindSlot = -1;

    /**
     * Where the direction turns: the first entry written after this point starts a new node entry for a reader, even
     * when it is of the node written last. A reader groups consecutive entries of one node into one node entry and
     * starts a new one at a TRACE entry, so when the first entry after the turn would continue the entry before it, a
     * TRACE entry of that node is put in front of it (at the next turn or at the close, when that entry is known).
     * Cost: one store here; at the next turn or the close, one comparison, and the copy of the entries written since
     * the turn only when a TRACE entry is put in.
     */
    @Override
    public void unwindStarted() {
        splitAtUnwind();
        unwindSlot = slot;
    }

    private void splitAtUnwind() {
        int at = unwindSlot;
        unwindSlot = -1;
        if (at <= 0 || at >= slot) {
            return;
        }
        long first = slots[at];
        if ((first >>> 48) != (slots[at - 2] >>> 48) || (first & 0xFFL) == TAG_TRACE) {
            return;
        }
        if (slot + 2 > slots.length) {
            overflow = true;
            return;
        }
        System.arraycopy(slots, at, slots, at + 2, slot - at);
        slots[at] = (first & 0xFFFF_0000_0000_0000L) | TAG_TRACE;
        slots[at + 1] = 0L;
        slot += 2;
        if (sealedSlots > at) {
            // entries already sealed moved up by the trace entry: they stay sealed, and are not counted again
            sealedSlots += 2;
        }
    }

    @Override
    public void triggerEvent(Event event) { header(event.getClass()); }

    @Override
    public void triggerObject(Object event) { header(event.getClass()); }

    private void header(Class<?> type) {
        resetTermination();
        started = true;
        pos = 0;
        slot = 0;
        unwindSlot = -1;
        overflow = false;
        sealedSlots = 0;
        headerSealed = false;
        eventTime = clock.getEventTime();
        logTime = logTimeNow();
        endTime = 0;
        // tableId, NOT intern. intern() is an IdentityHashMap lookup, and this line runs once per
        // EVENT — a profile of the audited graph put IdentityHashMap.get at 19% of samples, reached
        // only from here. Class.getName() returns the same cached String reference every call, so the
        // identity table that already exists for node and key names resolves it in one probe.
        eventTypeId = tableId(type.getName());
    }

    /** Time the event was created. */
    public long eventTime() { return eventTime; }

    /** Time processing began — {@code Clock.getProcessTime()}, see {@link LogRecord#logTime()}. */
    public long logTime() { return logTime; }

    /**
     * This record's own RECORD frame, so a sink can take the bytes without downcasting (M52.3).
     *
     * <p>Deliberately NOT the dictionary or the file header. Which names a stream has already
     * described is the WRITER's state - two sinks reading the same records need their own answers - so
     * {@link BinaryLogWriter} still owns that framing. This is the record.
     */
    @Override
    public void encodeTo(java.io.OutputStream out) throws java.io.IOException {
        // The SAME check the writer runs. This path skipped it: an overflowed record wrote a
        // well-formed but silently short frame, and 65,536 entries wrote a count of 0 followed by a
        // megabyte of slots. Two emission paths, one representability rule, before any RECORD byte.
        checkEncodable();
        final int entries = length() / 16;
        out.write(BinaryLogFile.FRAME_RECORD);
        writeShort(out, entries);
        writeShort(out, eventTypeId());
        writeLong(out, eventTime());
        writeLong(out, logTime());
        writeLong(out, endTime());
        long[] slotArray = slots();
        for (int i = 0; i < entries * 2; i++) {
            writeLong(out, slotArray[i]);
        }
    }

    private static void writeShort(java.io.OutputStream out, int value) throws java.io.IOException {
        out.write((value >>> 8) & 0xFF);
        out.write(value & 0xFF);
    }

    private static void writeLong(java.io.OutputStream out, long value) throws java.io.IOException {
        for (int shift = 56; shift >= 0; shift -= 8) {
            out.write((int) ((value >>> shift) & 0xFF));
        }
    }

    /**
     * Refuses a record the wire format cannot carry faithfully. Every emission path — {@link
     * BinaryLogWriter} and {@link #encodeTo} — runs this before writing a RECORD byte, so there is
     * one rule and no path around it.
     *
     * <p>A record that overflowed is not a record: {@code writeSlots} drops the entries it cannot fit,
     * and writing the prefix produces a file that looks complete and is not. A record whose entry
     * count exceeds the u16 count field would wrap the count and corrupt every frame after it.
     *
     * <p>It also applies the not-recorded rule ({@link #sealNotRecorded()}) to anything written since the record
     * closed, so both paths emit the same entries.
     *
     * @throws IllegalStateException when the record cannot be written faithfully
     */
    public void checkEncodable() {
        sealNotRecorded();
        if (overflow) {
            throw new IllegalStateException(
                    "audit record overflowed its buffer - " + (length() / 16)
                            + " entries fit and the rest were dropped. Writing it would produce a file "
                            + "that looks complete and is not. Reduce entries logged per event, or raise "
                            + "the record buffer, and re-run.");
        }
        int entries = length() / 16;
        if (entries > BinaryLogFile.MAX_ENTRIES_PER_RECORD) {
            throw new IllegalStateException(
                    "audit record holds " + entries + " entries; the record format's count field "
                            + "holds at most " + BinaryLogFile.MAX_ENTRIES_PER_RECORD
                            + ". Writing it would corrupt the file. Log fewer entries per event.");
        }
    }

    /** Time processing completed; 0 until {@link #terminateRecord()} has run. */
    public long endTime() { return endTime; }

    /** Interned id of the event type. Resolve through {@link #dictionary()}. */
    public int eventTypeId() { return eventTypeId; }

    @Override
    public boolean terminateRecord() {
        if (terminated) {
            return terminatedWithProperties;
        }
        splitAtUnwind();
        // slot > 0 covers the id path, where writeSlots no longer touches firstProp; !firstProp
        // covers the String and trace paths, which still do.
        boolean logged = slot > 0 || !firstProp;
        sealNotRecorded();
        endTime = recordEndTime ? endTimeNow() : 0L;
        firstProp = true;
        sourceId = null;
        terminatedWithProperties = logged;
        terminated = true;
        return logged;
    }

    @Override
    boolean hasContent() {
        return slot > 0 || pos > 0 || !firstProp;
    }

    @Override
    public void clear() {
        resetTermination();
        firstProp = true;
        sourceId = null;
        pos = 0;
        slot = 0;
        unwindSlot = -1;
        started = false;
        sealedSlots = 0;
    }

    /**
     * Marks the open record as closed by a failed call: one entry under {@code _cycle} with the FAILURE tag and the
     * cause's class name as a dictionary id. A record already closed, or cleared after a publication, is not marked.
     */
    @Override
    void failed(String className) {
        if (started && !terminated && loggingEnabled()) {
            writeSlots(tableId(BinaryRecordDecoder.FAILURE_NODE), keyId(BinaryRecordDecoder.FAILURE_KEY), TAG_FAILURE,
                    className == null ? 0 : tableId(className));
        }
    }

    /**
     * The byte buffer used by the {@code String}-key and trace paths only. On the id path — the one the
     * latency profile takes — nothing is written here, and {@link #length()} describes {@link #slots()}
     * rather than this array. {@code BinaryLogWriter} reads the slots; so should any other sink.
     */
    public byte[] buffer() { return buf; }

    /** Size of the entry region, in bytes. A sink reads {@link #slots()}, not {@link #buffer()}. */
    public int length() { return slot * 8; }

    /** The entry slots. A reader consumes {@code slots()[0 .. length()/8)}. */
    public long[] slots() { return slots; }

    public boolean overflowed() { return overflow; }

    public long cacheHits() { return cacheHits; }

    public long cacheMisses() { return cacheMisses; }

    public int dictionarySize() { return ids.size(); }

    /**
     * How many entries, and event types, this record has written as {@link BinaryLogFile#NOT_RECORDED} because its
     * dictionary was full - over the record's life, not per event. Zero for a record that never ran out. An
     * application reads it from the sink it installed, which is handed this record on every publish; the
     * {@link BinaryLogWriter} keeps the same count for its file, including names the FILE had no id for.
     *
     * <p>This count is taken as the record closes, once per event cycle; the writer, the reader and
     * {@code AuditLogTool --stats} count what was written, once per record written. For records each written once
     * they are equal. They differ when an event type has no id and a cycle logged nothing (counted here, never
     * written) or was published twice ({@code publishLastRecord} mid-cycle: once here, twice in the file), and when
     * the sink refuses a record (counted here, not in the file).
     *
     * <p>A plain read: it does not change the record. Entries are counted when the record closes or is written,
     * so a record still being filled is not in the count yet. Not synchronized; a monitor on another thread
     * should read {@link BinaryLogWriter#notRecorded()} or take this from the sink.
     */
    public long notRecorded() {
        return notRecorded;
    }

    /** True once this record's dictionary has run out of ids, and new text is written as the marker. */
    public boolean dictionaryFull() {
        return marker != 0;
    }

    /**
     * The id table, so a reader can resolve ids back to names. Index 0 is unused. Allocates a copy. Once the
     * dictionary has run out it also holds the marker, at {@link #MARKER_ID} unless its text already had an id.
     */
    public String[] dictionary() {
        return java.util.Arrays.copyOf(names, marker == MARKER_ID ? MARKER_ID + 1 : nextId);
    }

    /** The marker's id once the dictionary has run out, else 0. */
    int markerIdOrZero() {
        return marker;
    }

    /** One past the highest id this record has allocated to a name; ids {@code 1 .. idLimit()-1} are in use. */
    int idLimit() {
        return nextId;
    }

    /** The name an id stands for, or null for an id this record never allocated. No allocation. */
    String nameOf(int id) {
        return id > 0 && id < names.length ? names[id] : null;
    }

    @Override
    public CharSequence asCharSequence() {
        throw new UnsupportedOperationException("binary record - use buffer()/length()");
    }
}
