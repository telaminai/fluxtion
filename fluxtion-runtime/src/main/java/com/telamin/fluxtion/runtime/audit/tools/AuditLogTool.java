/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.audit.tools;

import com.telamin.fluxtion.runtime.audit.BinaryLogReader;
import com.telamin.fluxtion.runtime.audit.BinaryRecordDecoder;
import com.telamin.fluxtion.runtime.audit.LogRecord;
import com.telamin.fluxtion.runtime.audit.YamlScalar;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Reads a binary Fluxtion audit log — {@code grep} and {@code tail} for audit trails.
 *
 * <pre>
 * audit-log [options] &lt;file&gt;
 *   --from &lt;millis&gt;        logTime lower bound
 *   --to &lt;millis&gt;          logTime upper bound
 *   --event &lt;glob&gt;         event type
 *   --node &lt;glob&gt;          node name
 *   --key &lt;glob&gt;           property key
 *   --limit &lt;n&gt;            stop after n matching records
 *   --sink text|null       default text
 *   --stats                counts, unresolved ids, unreadable bytes, values not recorded
 *   --declare-unit millis|nanos --out &lt;copy&gt;
 *                          write a copy whose header states the unit (for a file written before
 *                          the header carried one); nothing else is changed, and no other option applies
 * </pre>
 *
 * <p><b>{@code --from}/{@code --to} are milliseconds whatever the file's unit.</b> The filter reads the
 * header first and scales the bounds to the file's unit; a file whose header states no unit, or an
 * undefined one, refuses a time query rather than compare milliseconds to something else.
 *
 * <p><b>Output is for people and {@code grep}; prefer the {@code .flxa} file for the analyser.</b> It
 * has the YAML shape the text {@code LogRecord} produces, including its quoting: a value logged as
 * text is written as a YAML string scalar (double-quoted when bare would misread, e.g.
 * {@code "ok, invented: 42.0"}), and such a record carries the {@code textEncoding: QUOTED_SCALARS}
 * marker. The analyser's binary reader still keeps more - the wire's types, identity and units.
 *
 * <p><b>{@code --stats} reports the silent data-loss conditions</b> — ids the dictionary never
 * described, a tail too damaged to parse, and (when there are any) values or names written as
 * {@code NOT_RECORDED-audit-dictionary-full} because a dictionary was full. A reader that hides those is worse than one that refuses
 * to run, because the usual reason to open an audit log is that something went wrong.
 */
public final class AuditLogTool {

    /**
     * The default output: the YAML shape the text record produces.
     *
     * <p>The record header is <b>held until the first entry survives the filter</b>. Emitting it
     * eagerly means a {@code --node} pattern matching nothing still prints a header per record, so a
     * filter that excluded everything looks like a log full of empty events. Entry-level filters are
     * the common case, and this is what makes their output readable.
     *
     * <p>Values logged as text are written through {@link YamlScalar}, and a record holding
     * a quoted value carries the same {@code textEncoding: QUOTED_SCALARS} first line. A record is
     * therefore buffered until it closes, since the marker precedes entries not yet seen. Numbers,
     * booleans and nulls stay bare. The binary tag decides how text is typed:
     * <ul>
     * <li>CHARSEQ is a String on the wire, so it is written to read back as a String
     * ({@link YamlScalar#appendText}): {@code 472.1} or {@code 5000} logged as a CharSequence is
     * quoted. The wire does not record whether it came through {@code infoText} or {@code info}, and
     * a String is a String; this is where the inspection output differs from the text record, which
     * writes an {@code info} value of {@code 5000} bare as 1.1.3 did.
     * <li>OBJECT (a {@code toString()}, which may be a boxed number) and CHAR are written as the text
     * record writes them: bare unless structurally unsafe.
     * </ul>
     */
    static final class TextSink implements AuditLogFilter.Sink {
        private final PrintStream out;
        private String pending;
        private boolean anyPrinted;
        private long pendingEndTime;
        /** A record whose header was started and whose endTime line has not been written. */
        private boolean recordOpen;
        /** The open record's text, written out when it closes. */
        private final StringBuilder record = new StringBuilder();
        private boolean quoted;

        TextSink(PrintStream out) {
            this.out = out;
        }

        @Override
        public void record(String eventType, long eventTime, long logTime, long endTime) {
            // endTime is emitted after nodeLogs, where the text record puts it - the callback supplied
            // it and this output claimed the text record's shape while dropping it.
            closeRecord();
            pendingEndTime = endTime;
            StringBuilder header = new StringBuilder("eventLogRecord: \n")
                    .append("    eventTime: ").append(eventTime).append('\n')
                    .append("    logTime: ").append(logTime).append('\n')
                    .append("    event: ");
            quoted = YamlScalar.append(header, eventType);
            pending = header.append("\n    nodeLogs: ").toString();
        }

        @Override
        public void entry(String node, String key, String value) {
            entry(node, key, value, 0, 0L);
        }

        @Override
        public void entry(String node, String key, String value, int tag, long rawBits) {
            if (pending != null) {
                record.setLength(0);
                record.append(pending).append('\n');
                pending = null;
                recordOpen = true;
            }
            record.append("        - ").append(node).append(": { ").append(key).append(": ");
            if (tag == BinaryRecordDecoder.TAG_CHARSEQ && rawBits != 0) {
                // the wire says String: typed as one even when it looks like a number
                quoted |= YamlScalar.appendText(record, value);
            } else if (BinaryRecordDecoder.isTextValue(tag, rawBits)) {
                // OBJECT (a toString, possibly of a boxed number) and CHAR: as the text record writes them
                quoted |= YamlScalar.append(record, value);
            } else {
                record.append(value);
            }
            record.append("}\n");
        }

        /** Writes the open record, with its endTime line and, if needed, the encoding marker. */
        private void closeRecord() {
            if (recordOpen) {
                record.append("    endTime: ").append(pendingEndTime).append('\n');
                if (quoted) {
                    record.insert("eventLogRecord: ".length(), LogRecord.TEXT_ENCODING_MARKER);
                }
                if (anyPrinted) {
                    out.println();
                }
                out.print(record.toString().replace("\n", System.lineSeparator()));
                anyPrinted = true;
                recordOpen = false;
                record.setLength(0);
            }
        }

        @Override
        public void close() {
            closeRecord();
            out.flush();
        }
    }

    /**
     * The header's time unit, by name. Every timestamp this tool prints is a bare number; without
     * this line a nanosecond file and a millisecond one are indistinguishable in its output, which is
     * the confusion the header field was added to end.
     */
    static String timeUnitName(int code) {
        switch (code) {
            case com.telamin.fluxtion.runtime.audit.BinaryLogFile.TIME_UNIT_EPOCH_MILLIS: return "epoch milliseconds";
            case com.telamin.fluxtion.runtime.audit.BinaryLogFile.TIME_UNIT_EPOCH_NANOS:  return "epoch nanoseconds";
            case com.telamin.fluxtion.runtime.audit.BinaryLogFile.TIME_UNIT_UNSPECIFIED:
                return "unspecified (the writer stated none) - declare it with --declare-unit";
            default: return "unknown code " + code;
        }
    }

    /** Counts and discards — for measuring read cost without output in the way. */
    static final class NullSink implements AuditLogFilter.Sink {
        @Override public void record(String e, long a, long b, long c) { }
        @Override public void entry(String node, String key, String value) { }
    }

    public static void main(String[] args) throws IOException {
        System.exit(run(args, System.out, System.err));
    }

    static int run(String[] args, PrintStream out, PrintStream err) throws IOException {
        String event = null, node = null, key = null, sinkName = "text", file = null;
        String declareUnit = null, outFile = null;
        Long from = null, to = null;   // presence, not a magic value: an explicit extreme is a real bound
        long limit = Long.MAX_VALUE;
        boolean stats = false;

        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            try {
                switch (a) {
                    case "--from":  from = Long.parseLong(args[++i]); break;
                    case "--to":    to = Long.parseLong(args[++i]); break;
                    case "--event": event = args[++i]; break;
                    case "--node":  node = args[++i]; break;
                    case "--key":   key = args[++i]; break;
                    case "--limit": limit = Long.parseLong(args[++i]); break;
                    case "--sink":  sinkName = args[++i]; break;
                    case "--stats": stats = true; break;
                    case "--declare-unit": declareUnit = args[++i]; break;
                    case "--out": outFile = args[++i]; break;
                    case "-h": case "--help": usage(out); return 0;
                    default:
                        if (a.startsWith("--")) {
                            err.println("unknown option: " + a);
                            usage(err);
                            return 2;
                        }
                        file = a;
                }
            } catch (ArrayIndexOutOfBoundsException e) {
                err.println(a + " needs a value");
                return 2;
            } catch (NumberFormatException e) {
                err.println(a + " needs a number, got " + args[i]);
                return 2;
            }
        }
        if (file == null) {
            err.println("no file given");
            usage(err);
            return 2;
        }
        Path path = Paths.get(file);
        if (!Files.isReadable(path)) {
            err.println("cannot read " + file);
            return 2;
        }

        if (declareUnit != null || outFile != null) {
            return declareUnit(path, declareUnit, outFile, out, err);
        }

        AuditLogFilter.Sink sink = "null".equals(sinkName) ? new NullSink() : new TextSink(out);
        AuditLogFilter filter = new AuditLogFilter(event, node, key, from, to, limit, sink);

        BinaryLogReader.Result result;
        try {
            result = BinaryLogReader.read(path, filter);
        } catch (IOException e) {
            err.println(e.getMessage());
            return 3;
        } catch (IllegalArgumentException refusedQuery) {
            // The filter refused the time query at the header: the bounds are milliseconds and the
            // file's unit cannot honour them. Nothing was printed, and the exit code says so.
            err.println(refusedQuery.getMessage());
            return 2;
        }
        sink.close();

        String unmatchable = filter.unmatchableWithinSelection();
        if (unmatchable != null) {
            // SCOPED TO THE SELECTION, and says so. Entries are only seen for records the event and
            // time filters admitted, so a node present only under another event is not observed - and
            // the old wording, "no name in this log matches", then stated something false.
            err.println("nothing matching " + unmatchable
                    + " appears in the records this query selected — so the empty result is the "
                    + "pattern, not the data. Note the scope: a name used only under another --event, "
                    + "or outside the time range, is not counted here. Widen the other filters to ask "
                    + "whether it exists in the file at all.");
        }
        if (stats) {
            err.println("records read      : " + result.records);
            err.println("records matched   : " + filter.matchedRecords());
            err.println("entries read      : " + result.entries);
            err.println("entries matched   : " + filter.matchedEntries());
            err.println("time unit         : " + timeUnitName(result.timeUnit));
            err.println("dictionary names  : " + result.dictionary.size());
            err.println("unresolved ids    : " + result.unresolvedIds
                    + (result.unresolvedIds > 0 ? "   <- names the log never described" : ""));
            if (result.notRecorded > 0) {
                // Printed only when present, so the stats of a file with nothing lost are what they always were.
                err.println("not recorded      : " + result.notRecorded
                        + "   <- written as " + com.telamin.fluxtion.runtime.audit.BinaryLogFile.NOT_RECORDED
                        + ": a dictionary was full");
            }
            err.println("unreadable bytes  : " + result.truncatedBytes
                    + (result.truncatedBytes > 0 ? "   <- damaged tail, the rest was read" : ""));
        }
        return 0;
    }

    /**
     * Writes a copy of {@code path} whose header states {@code unitName}. Only a file whose header
     * states NO unit is accepted: a stated unit is the producer's claim, and this tool does not
     * overwrite one claim with another. The copy is byte-identical past the header, so the records
     * are the evidence they were; what changes is that the unit now travels with them, where every
     * reader looks, instead of in whoever remembered which runtime wrote the file.
     */
    static int declareUnit(Path path, String unitName, String outFile, PrintStream out, PrintStream err)
            throws IOException {
        if (unitName == null || outFile == null) {
            err.println("--declare-unit needs both a unit (millis|nanos) and --out <copy>");
            return 2;
        }
        int unit;
        switch (unitName) {
            case "millis": unit = com.telamin.fluxtion.runtime.audit.BinaryLogFile.TIME_UNIT_EPOCH_MILLIS; break;
            case "nanos":  unit = com.telamin.fluxtion.runtime.audit.BinaryLogFile.TIME_UNIT_EPOCH_NANOS; break;
            default:
                err.println("--declare-unit takes millis or nanos, got " + unitName);
                return 2;
        }
        Path target = Paths.get(outFile);
        if (Files.exists(target)) {
            err.println("refusing to overwrite " + outFile);
            return 2;
        }
        byte[] bytes = Files.readAllBytes(path);
        int headerBytes = com.telamin.fluxtion.runtime.audit.BinaryLogFile.HEADER_BYTES;
        byte[] magic = com.telamin.fluxtion.runtime.audit.BinaryLogFile.MAGIC;
        if (bytes.length < headerBytes || !java.util.Arrays.equals(magic, java.util.Arrays.copyOf(bytes, magic.length))) {
            err.println("not an audit log: " + path);
            return 3;
        }
        int existing = ((bytes[6] & 0xFF) << 8) | (bytes[7] & 0xFF);
        if (existing != com.telamin.fluxtion.runtime.audit.BinaryLogFile.TIME_UNIT_UNSPECIFIED) {
            err.println("this file's header already states its unit (" + timeUnitName(existing)
                    + "); --declare-unit only fills in a header that states none");
            return 2;
        }
        bytes[6] = (byte) (unit >>> 8);
        bytes[7] = (byte) unit;
        Files.write(target, bytes);
        out.println("wrote " + target + " declaring " + timeUnitName(unit) + " (" + bytes.length + " bytes)");
        return 0;
    }

    private static void usage(PrintStream out) {
        out.println("audit-log [options] <file>          raw inspection: text values are YAML-quoted as the text log does; open the .flxa in the analyser for typed reading");
        out.println("  --from <millis>   --to <millis>     logTime bounds (scaled to the file's declared unit)");
        out.println("  --event <glob>    --node <glob>     --key <glob>");
        out.println("  --limit <n>       --sink text|null  --stats");
        out.println("  --declare-unit millis|nanos --out <copy>   state the unit of a file whose header has none");
    }

    private AuditLogTool() {
    }
}
