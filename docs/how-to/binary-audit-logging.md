# How-to: Binary audit logging (the low-latency record)
---

The default audit record formats a node name, a property key and a value into text **inside the event
cycle**. That is readable and it is the right default. It is also, on a graph where every node logs,
about nine times the cost of writing the same information as bits.

This guide covers the binary record: when to choose it, how to turn it on, what it costs, and the one
reason it is not the default.

It assumes you have read [Audit logging in a DataFlow](audit-logging-dataflow.md), which explains
`EventLogger`, `EventLogManager` and `LogRecordListener`. Nothing here changes how a node logs.

## When to choose it

Choose the binary record when **audit density is high** — many nodes logging many values per event — and
the event path is latency-sensitive. Audit density, not graph size, is the variable that decides:

| record | JIT | native AOT | bytes/record |
|---|---:|---:|---:|
| text | 42.3 ns · 24 M/s | 50.6 ns · 20 M/s | 404 |
| **binary** | **20.4 ns · 49 M/s** | **18.2 ns · 55 M/s** | 188 |

Measured on the four-node price-ladder graph from [Performance results](../reference/performance.md),
no-op sink, zero allocation, **excluding the disk or network write** — and on a graph whose nodes log
**nothing explicitly**, so this is the cost of the machinery. Binary is **2.1× cheaper on JIT and 2.8× on
native** before a single value is logged.

The gap widens with audit density, because the text record formats a node name, a key and a value
*inside the event cycle* for every entry while the binary record writes two aligned longs. On a graph
where every node logs, the ratio measured around 8×.

## Turning it on

The record format is a **build input**:

`config` here is the `EventProcessorConfig` from the config-builder form of `Fluxtion.compileAot` — see
[Setting a profile in your build](../reference/performance-profiles.md#setting-a-profile-in-your-build).

```java
config.performanceProfile(EventProcessorConfig.PerformanceProfile.LOW_LATENCY_AUDIT);
config.addLowLatencyEventLog(LogLevel.INFO);                           // TEXT — the default
config.addLowLatencyEventLog(LogLevel.INFO, AuditRecordFormat.BINARY); // BINARY
```

**Then install a sink, or the first record refuses.** A binary record has no text form, so the default
sink cannot take it. The window is after construction and before the first event:

```java
DataFlow processor = Fluxtion.compileAot(cfg -> { /* as above */ });
EventLogManager audit = processor.getAuditorById(EventLogManager.NODE_NAME);
audit.setLogSink(new BinaryLogWriter(new BufferedOutputStream(
        Files.newOutputStream(Path.of("audit.flxa")), 1 << 16)));
processor.init();                                   // now events can flow
```

**Buffer the stream; the writer does not.** `BinaryLogWriter` encodes each record into a reused array
and hands it to the stream in **one** `write(byte[], int, int)` call, and in the steady state — the same
record instance, no new names — it allocates nothing. What happens to that call is the stream's
business: a bare `Files.newOutputStream` turns every record into a system call, so wrap it in a
`BufferedOutputStream` as above (or any stream that batches writes), and close the writer at shutdown so
the buffer's tail reaches the file. The writer leaves buffering to you because when bytes reach the disk
is your durability decision, not the audit log's.

Measured on an Apple M4, JDK 21, four entries per record, median of 15 runs (3 JVMs × 5): through a
64 KB `BufferedOutputStream` to a file **88 ns/record**; unbuffered, **1.8 µs/record**. Runtime 1.1.1 and
earlier wrote each record a byte at a time — 93 `write(int)` calls for four entries — and re-read the
record's dictionary on every record: 490 ns/record buffered, 144 µs unbuffered, and 48 B allocated per
record on this graph (more on a larger dictionary). Numbers are machine-specific; the ratios are the point.

`EventLogManager` builds the chosen record at `init()`. Swapping the record on a *running* processor
through `EventLogControlEvent` still works and is still how you change format at runtime; this is how
you start in the right one.

**`LOW_LATENCY_AUDIT` writes `endTime` as `0`.** The profile elects not to take the second clock
reading — measured at a third of the audited event — and the format defines `0` as *not recorded*;
the analyser shows it as absent. Put it back with `EventLogManager.recordEndTime(true)`; the
[profiles page](../reference/performance-profiles.md#what-each-profile-costs) gives the build-time and
runtime routes and the precedence rule.

**The writer states the file's time unit, once.** `new BinaryLogWriter(out)` declares epoch
milliseconds, which is what the default clock writes. If you install `ClockStrategy.nanoEpochClock()`,
construct the writer with `BinaryLogFile.TIME_UNIT_EPOCH_NANOS` so the header tells every reader; an
undefined code is refused before a header byte is written. The unit is fixed for the life of the writer,
so change the strategy before the writer exists, or start a new file. The unit describes the **clock
strategy's readings** — `logTime`, `endTime`, and `eventTime` for a plain event object. An event that
implements `Event` supplies its own `eventTime`, which its contract defines as epoch milliseconds at
construction, and the runtime records it as given: under a nanosecond strategy such a record carries
nanosecond `logTime` and millisecond `eventTime`. The analyser reads millisecond files only and refuses a
file whose header says otherwise, before it delivers a record.

**A file whose header states no unit is refused by the analyser, and by any `--from`/`--to` query.**
Code 0 means the writer stated none: older snapshots wrote it as the reserved value, some of them
under nanosecond readings, and the explicit-unit constructor still accepts it, so nothing assumes.
State the unit yourself, into the evidence:

```bash
java -cp fluxtion-runtime.jar com.telamin.fluxtion.runtime.audit.tools.AuditLogTool \
     old.flxa --declare-unit millis --out old-declared.flxa
```

The copy is byte-identical past the header, the tool fills in only a header that states none, and
every reader then trusts it. The format itself — header, frames, tags, bounds, what a writer must
refuse and a reader must deliver — is specified in [FLXA — the binary audit log format](../reference/flxa-format.md),
with a conformance corpus that ships in the runtime jar. The tool's own `--from`/`--to` are milliseconds whatever the file's unit:
it reads the header first, scales the bounds for a nanosecond file, and refuses a time query over a
file whose unit it cannot honour rather than report zero matches.

**Node code is identical either way.** `auditLog.info("v", v)` is unchanged. There is no binary-specific
logging API, and there was briefly an indexed one that was removed for being slower — see
[Performance results](../reference/performance.md).

## What it writes

Each logged value is **exactly two aligned 64-bit slots**, 16 bytes:

```
slot0 :  bits 63..48   nodeId   (u16)
         bits 47..32   keyId    (u16)
         bits 31..8    reserved, zero
         bits  7..0    tag      (u8)

slot1 :  the value's raw bits
```

Names are never written. A node name or property key is resolved to a `u16` id **once per logger**, and
only the id goes into the record; the dictionary travels with the file so a reader can name them again.

**Text values share that dictionary.** A `String` or `Object` value is written as the id of its text, and
equal text is one id however many `String` instances carry it — a value built at run time, such as
`"order-" + n` or a `toString()` per event, costs an id only the first time that text is seen. A **boxed
primitive** logged through the `Object` overload takes no id at all: it is written as the value it is, in
its primitive's tag.

| logged through `info(key, Object)` | written as | `AuditLogTool` prints | the analyser reads |
|---|---|---|---|
| `Integer`, `Short`, `Byte` | INT | `42` | a number |
| `Long` | LONG, all 64 bits | `9223372036854775807` | a number, exact |
| `Double` | DOUBLE, raw bits | `3.4`, `NaN`, `Infinity`, `-0.0` | a number |
| `Boolean` | BOOL | `true` | a boolean |
| `Character` | CHAR | `x` | a character (text) |
| `Float` | OBJECT text | `1.1` | the String `"1.1"` |
| `AtomicLong`, `BigDecimal`, `BigInteger`, an enum, anything else | OBJECT text, its `toString()` | `5`, `1.10`, `SECONDS` | a String |
| `null` | OBJECT, id 0 | `null` | null |

The last column follows the format's typing rules ([FLXA §6 and §11](../reference/flxa-format.md#6-values)):
a reader takes the type from the tag, and OBJECT, CHARSEQ and CHAR are text whatever they spell.

`Float` stays text because the format has no float tag and widening changes the figure: `1.1f` as a
double reads `1.100000023841858`. To log a `Float` as a number, log `(double) f` yourself and accept that
figure, or log its primitive through the `double` overload where the value is already a double. Runtimes
1.0.15 to 1.1.5 wrote **every** row of this table as OBJECT text, so the analyser read a boxed `42` as the
String `"42"` — not plottable, where the text record writes the number. `AuditLogTool` prints the same
characters either way.

**Entries are in the order they were written**, as in the text record. A reader groups consecutive entries of one node
into one node entry, so the binary record marks the same item boundary as the text record: when the direction turns
before the after-methods and the first entry written after the turn is of the node written last, a TRACE entry of that
node, with no key and no value, is put in front of it. It is there with method tracing off too. A node that logs in its
handler and in `@AfterEvent`, built with `addLowLatencyEventLog(LogLevel.INFO, AuditRecordFormat.BINARY)` and read
back with `BinaryLogReader` (example `BinaryAudit`, the same in every processor form):

```java
public boolean onPrice(Integer price) {
    auditLog.info("price", price.intValue()).info("side", "buy").info("boxed", (Object) price)
            .info("mid", price / 2.0).info("ok", price > 0);
    return true;
}

@AfterEvent
public void afterEvent() {
    auditLog.info("done", true);
}
```

```console
record com.telamin.fluxtion.runtime.lifecycle.Lifecycle$LifecycleEvent entries=1 endTime=0
  pricer.done = true (tag 7)
record java.lang.Integer entries=7 endTime=0
  pricer.price = 42 (tag 3)
  pricer.side = buy (tag 5)
  pricer.boxed = 42 (tag 3)
  pricer.mid = 21.0 (tag 1)
  pricer.ok = true (tag 7)
  pricer.null =  (tag 8)
  pricer.done = true (tag 7)
```

Tag 8 is the TRACE entry (its key prints as `null`); the boxed `Integer` is written as an INT, like the primitive.
The event type is the class's full name, where the text record writes the simple name. `endTime` is `0`: the
low-latency event log does not take the second clock reading.

**Every entry is two slots whatever the value type**, including a method trace, which carries a node id,
no key and no value. That fixed size is the property a reader depends on: it can skip an entry without
decoding it, which is what makes filtering cheap.

Three bytes per entry are unused. That is the cost of whole-`long` alignment, and it bought 51 ns/event
against assembling the same bytes one at a time — a 23% larger record for a much faster write.

## When the dictionary fills

The dictionary is finite: a record holds 32,766 names and texts, a file 65,534. Node names and keys are
bounded by the graph, so it fills when a node logs **unbounded different text** — an order id, a
timestamp as a string, a message — or when a graph has more than 32,766 node names, which fill the
record as the nodes register, so that every key first used after that is lost. When that happens the event is **not** failed. Text that cannot be given
an id is written as the fixed name `NOT_RECORDED-audit-dictionary-full`, and the loss is counted:

- a text value with no id keeps its node and key, with the marker as its value;
- a key or node name first seen after the dictionary filled is written as the marker, **and so is that
  entry's value**, so no value is ever shown under a name it was not logged with;
- an event type first seen after it filled is the marker; its entries are unaffected;
- numbers, booleans and characters never need an id and are always recorded.

Runtimes 1.0.15 to 1.1.5 threw an `IllegalStateException` from inside the event cycle instead, and every
later event that logged a new text failed the same way.

Watch the count, and treat a non-zero value as an incident to fix at the source:

```java
BinaryLogWriter writer = new BinaryLogWriter(out);
audit.setLogSink(writer);
// ... later, from a monitor
long lost = writer.notRecorded();             // everything this file wrote as the marker
```

A sink of your own receives the record itself: `((BinaryLogRecord) record).notRecorded()` and
`dictionaryFull()`. The record counts per event cycle and the file per record written, so the two
differ for a lost event type in a cycle that wrote nothing or was published twice, and for a refused
record. For a file, `AuditLogTool <file> --stats` prints a `not recorded` line when the count is
non-zero. Every reader, including those of earlier releases, shows the marker as the name it is.

To avoid it: log an identifier from a bounded set, or a number, instead of free text; and for a process that
runs for a long time, close the writer and start a new one (a new file, with its own dictionary) on a
schedule. The record's own 32,766 are per record instance, so a very long-lived processor logging
unbounded text fills those too; swapping in a new record through `EventLogControlEvent` gives it a new set.

## What can still fail an event

These are refusals, not dictionary limits, and they still throw from the publish at the end of the event
cycle: a record that **overflowed** its buffer (more entries in one event than it holds — 1,024 at the
default 8 KB), a single text **longer than 65,535 UTF-8 bytes** (it stays in the record's dictionary, so
it fails that event and every later event of the same record instance, until a new record is installed
through `EventLogControlEvent`), an `IOException` from your stream, a
binary record reaching the default sink because none was installed, and a text record reaching a
`BinaryLogWriter` after the record was swapped to text. A value whose `toString()` throws fails the node that logged it, in
either format.

## What it cannot do

- **`Object` values that are not boxed primitives still cost text.** The `Object` overload has to call
  `toString()`; it is encoded as a dictionary id so the record stays complete, not because it is fast. A
  deployment targeting this profile should not be logging such values, and boxing a primitive to log it
  allocates even though the value is then written typed.
- **`asCharSequence()` throws.** A binary record has no text form. A sink written against the text record
  will fail loudly rather than emit something wrong.
- **The analyser opens it** through its `BinaryAuditReader`, as does the `AuditLogTool` command line.
  `TEXT` stays the default only because binary needs the sink step below and text needs nothing.

## Two things that have caught people out

!!! danger "`LOW_LATENCY_AUDIT` can be configured into producing no audit log at all"
    `LOWEST_LATENCY` turns off node-name lookup; `LOW_LATENCY_AUDIT` keeps it, because node registration is what supplies each node its
    `EventLogger`. An early version of this profile disabled registration and therefore the audit log,
    while still reporting excellent numbers — because a benchmark measuring nothing is very fast.

    **Assert `recPerEvent > 0` in any harness**, and count `auditor.nodeRegistered` calls in the
    generated source. The current profile is correct; the failure mode is silent, so check anyway.

!!! warning "`clock.eventReceived` must run before the audit manager sees the event"
    `logTime` is taken from `Clock.getProcessTime()` — the reading `Clock.eventReceived` already took —
    rather than a second, later call. The generator emits them in that order. If they are ever reordered,
    `logTime` quietly becomes the *previous* event's timestamp: wrong, plausible, and silent.

## Cost, in one line

On the measured graph the audit machinery costs **29.2 ns/event on JIT and 39.0 on native** over the same
graph with auditing off — for 11.75 recorded values, timestamps, and a published record. That number was
43.4 / 46.5 until the record's hot path was profiled; see
[Performance results](../reference/performance.md) for what was found and why the profile, not the
benchmark, found it.
