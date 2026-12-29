/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.audit;

import org.junit.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/**
 * A file written by runtime 1.1.5 reads exactly as 1.1.5 read it.
 *
 * <p>{@code legacy/values.flxa} was written by {@link AuditValueCases#main} on the 1.1.5 runtime: boxed values as
 * {@code toString()} text, equal text built at run time, names built at run time, and a second record instance. The
 * three views beside it are what the 1.1.5 reader and {@code AuditLogTool} produced from it. This test runs the
 * current reader and tool over the same bytes and requires the same output, byte for byte, so a change to how
 * values are written can never change how an existing log reads.
 */
public class LegacyAuditFileTest {

    private static final String DIR = "/com/telamin/fluxtion/runtime/audit/legacy/";

    private static byte[] resource(String name) throws IOException {
        try (InputStream in = LegacyAuditFileTest.class.getResourceAsStream(DIR + name)) {
            assertNotNull("missing fixture " + name, in);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    /** The tool prints with the platform line separator; the fixtures were captured with '\n'. */
    private static String text(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    private static Path legacyFile() throws IOException {
        Path file = Files.createTempFile("legacy-values", ".flxa");
        Files.write(file, resource("values.flxa"));
        return file;
    }

    @Test
    public void theReaderDeliversWhatItDeliveredIn115() throws IOException {
        assertEquals(text(resource("values.reader.txt")), AuditValueCases.readerView(resource("values.flxa")));
    }

    @Test
    public void theToolPrintsWhatItPrintedIn115() throws IOException {
        Path file = legacyFile();
        try {
            assertEquals(text(resource("values.tool.txt")), text(AuditValueCases.toolOutput(file)
                    .getBytes(StandardCharsets.UTF_8)));
        } finally {
            Files.delete(file);
        }
    }

    @Test
    public void theToolStatsAreWhatTheyWereIn115() throws IOException {
        Path file = legacyFile();
        try {
            assertEquals(text(resource("values.stats.txt")), text(AuditValueCases.toolOutput(file, "--stats",
                    "--sink", "null").getBytes(StandardCharsets.UTF_8)));
        } finally {
            Files.delete(file);
        }
    }

    /** Not a binary change, but the comparison the binary output is held to: the text record is unchanged too. */
    @Test
    public void theTextRecordWritesWhatItWroteIn115() throws IOException {
        assertEquals(text(resource("values.text-record.txt")), AuditValueCases.writeText());
    }
}
