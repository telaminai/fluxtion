# Release note: the binary audit log no longer stops a processor when its dictionary fills

!!! note "Release history"
    This page describes the named release. Use the [version and compatibility page](../reference/versions.md) for the current documentation baseline.

**Applies to:** `fluxtion-runtime` 1.2.0. Runtime 1.1.6 does not have this fix.
**Format:** FLXA version 1, unchanged. Files written by 1.0.15 to 1.1.6 read exactly as before; dictionary entries remain readable by earlier readers. Failure entries added in runtime 1.2.0 have reader-specific limits described below.

## What was wrong

The binary audit record (`AuditRecordFormat.BINARY`, or a `BinaryLogRecord` swapped in through
`EventLogControlEvent`) writes node names, keys and text values as ids in a dictionary of 32,766 entries per
record instance. Two things made that dictionary fill on an ordinary graph, after which the record threw
`IllegalStateException` **from inside the event cycle**:

1. **Text was interned by identity.** Equal text in a new `String` instance took a new id. A value built at
   run time — a `toString()` per event, `"order-" + n`, a String from a parser — took a new id on every event
   even when its text repeated.
2. **Boxed values were written as text.** A number, boolean or character logged through
   `info(key, Object)` — a generic `T`, a boxed field, a DataFlow value — was converted with `toString()`,
   so each event logged a new String, and by (1) a new id.

A node logging one boxed reading per event therefore stopped the processor after about 32,766 events,
whatever the reading was. Every later event that logged such a value failed the same way. The writer had
the same shape of limit for the file (65,535 names, refused when several record instances exceeded it).
The text record has no such limit. Affected releases: **1.0.15 to 1.1.6**.

The exception surfaced from `processor.onEvent(...)` with the message
`binary audit dictionary is full: 32767 distinct names` (record) or
`audit file dictionary would overflow` (writer). Where it was thrown inside a node's audit call, the rest of
that event's handlers did not run.

## What changed

- **Boxed primitives are written as the value they are.** `Integer`, `Short`, `Byte` as INT; `Long` as LONG;
  `Double` as DOUBLE (raw bits); `Boolean` as BOOL; `Character` as CHAR. They take no dictionary id. Each
  prints exactly as before in `AuditLogTool`, and the analyser now reads them as numbers, booleans and
  characters instead of Strings — for numbers and booleans, the same typing the text record has always
  had.
  `Float` is still written as text (there is no float tag, and widening changes the figure: `1.1f` would read
  `1.100000023841858`); so are `AtomicLong`, `BigDecimal`, `BigInteger`, enums and every other type.
- **Text is interned by equality.** Equal text is one id however many `String` instances carry it, for
  values, keys and node names. The identity lookup is still the fast path for literals.
- **When the ids really run out**, which now takes 32,766 *different* texts, the event is not failed. The
  text is written as the dictionary name `NOT_RECORDED-audit-dictionary-full` and counted. A key, node name
  or event type first seen after that point is the marker too; an entry whose key or node is the marker
  carries the marker as its value as well, so no value is ever shown under a name it was not logged with.
  Numbers, booleans and characters are always recorded. The file's dictionary behaves the same way at its
  limit, now 65,534 names plus the marker. No id is ever reused.
- **New read-outs of the loss:** `BinaryLogWriter.notRecorded()`, `BinaryLogRecord.notRecorded()` and
  `dictionaryFull()`, `BinaryLogReader.Result.notRecorded`, and a `not recorded` line in
  `AuditLogTool --stats`, printed only when it is non-zero.

| boxed value logged as `Object` | before: tag, analyser type | after: tag, analyser type | `AuditLogTool` text |
|---|---|---|---|
| `Integer` 42, `Short` -5, `Byte` 127 | OBJECT, String `"42"` | INT, number | unchanged: `42` |
| `Long` 9223372036854775807 | OBJECT, String | LONG, number (all 64 bits) | unchanged |
| `Double` 3.4, `NaN`, `Infinity`, `-0.0` | OBJECT, String | DOUBLE, number | unchanged: `3.4`, `NaN`, … |
| `Boolean` true | OBJECT, String `"true"` | BOOL, boolean | unchanged: `true` |
| `Character` 'x' | OBJECT, String `"x"` | CHAR, character | unchanged: `x` |
| `Character` lone surrogate | OBJECT, `?` (lost when encoded) | CHAR, the code unit | `"\ufffd"`, as the text record |
| `Float` 1.1 | OBJECT, String `"1.1"` | unchanged | unchanged: `1.1` |
| `AtomicLong`, `BigDecimal`, `BigInteger`, enum | OBJECT, String | unchanged | unchanged |

Analyser types follow the format's typing rules (OBJECT and CHAR are text whatever they spell); `AuditLogTool`
text was compared against the text record for every row.

## Who is affected

You are affected if **all** of these hold:

- the processor uses the **binary** audit record on runtime 1.0.15 to 1.1.6 — built with
  `addLowLatencyEventLog(level, AuditRecordFormat.BINARY)`, or switched at run time with
  `new EventLogControlEvent(new BinaryLogRecord(...))`;
- and a node logs, per event, either a **boxed value** through `info/log(key, Object)` (including a generic
  value), or **text built at run time** through any overload — even if the text repeats.

Text-mode audit logs are not affected. A graph that logs only primitives through the primitive overloads,
and only literal strings, is not affected.

## How to check an existing system

1. **Search the application's error logs** for `binary audit dictionary is full` and
   `audit file dictionary would overflow`. Either means an event was failed by the audit.
2. **Measure the headroom on your current runtime before upgrading.** The record's dictionary is not visible in the file
   (the file deduplicates by equality, so `--stats` does not show the problem). Wrap the installed sink and
   sample the record:
   ```java
   BinaryLogWriter writer = new BinaryLogWriter(out);
   long[] count = {0};
   audit.setLogSink(record -> {
       writer.processLogRecord(record);
       if (++count[0] % 10_000 == 0) {
           log.info("audit dictionary size {}", ((BinaryLogRecord) record).dictionarySize());
       }
   });
   ```
   A size that keeps growing with the event count will reach 32,766 and fail an event; the events left are
   roughly `(32,766 - size) / growth per event`.
3. **Or reproduce it in a test**: drive about 35,000 representative events through the processor with the
   binary record on your current runtime. An affected graph throws.
4. **After upgrading**, alert on `BinaryLogWriter.notRecorded() > 0`, or run
   `AuditLogTool <file> --stats` and look for a `not recorded` line. A non-zero count means a node is logging
   unbounded different text; log an identifier from a bounded set instead, or start a new writer (a new
   file) periodically.

## Compatibility

- **Files:** format version 1; this fix adds no tag or frame. A file that never fills its dictionary is byte for
  byte what 1.1.6 would write for the same calls, except that boxed primitives logged through `Object` now carry
  their typed tags, and that runtime 1.2.0 ends the record of a failed call with a FAILURE entry
  ([format, tag 10](../reference/flxa-format.md)). The marker is an ordinary dictionary name, so readers of 1.0.15 to 1.1.6
  show it as written; the conformance corpus is unchanged.
- **Reading old files:** the reader and `AuditLogTool` produce the same output, byte for byte, for files
  written by 1.1.6.
- **API:** additions only. The `IllegalStateException`s above are no longer thrown; a test that expected them
  must expect the marker and the count instead.
- **Cost:** the release changes dictionary accounting. Measure allocation and latency with the exact writer, sink and workload; this note is not a zero-allocation guarantee.

## Still able to fail an event

Unchanged in this release, and still thrown at the end of the event cycle: a record that overflowed its
buffer (more than 1,024 entries in one event at the default size), a single text longer than 65,535 UTF-8
bytes — which fails that event and every later event of the same record instance, until a new record is
installed through `EventLogControlEvent` — an `IOException` from the writer's stream, a binary record reaching the default sink because no sink
was installed, and a text record reaching a `BinaryLogWriter`. A `toString()` that throws fails the node
that logged the value, in either format.

---

Historical release content; versions below belong to that release. [release-note-binary-audit-dictionary.md](https://github.com/telaminai/fluxtion/blob/3441c8aff42c706152cd8c9543d0ac0811c1cc65/docs/reference/release-note-binary-audit-dictionary.md).
