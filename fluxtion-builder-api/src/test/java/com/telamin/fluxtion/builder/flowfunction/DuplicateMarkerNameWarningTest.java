/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.builder.flowfunction;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.generation.context.GenerationContextHolder;
import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;

/**
 * Two flat maps in one graph that use the same end-of-batch marker name log a warning. Distinct names, a single
 * flat map, and one name used once in each of two builds do not.
 */
public class DuplicateMarkerNameWarningTest {

    private static final String WARNING = "end-of-batch marker name 'done'";

    public static List<String> split(String csv) {
        return Arrays.asList(csv.split(","));
    }

    public static Iterator<String> splitIterator(String csv) {
        return split(csv).iterator();
    }

    public static String[] splitArray(String csv) {
        return csv.split(",");
    }

    @After
    public void clearContext() {
        GenerationContextHolder.clearInlineContext();
    }

    /** Runs one build in a fresh inline generation context, returning what was logged. */
    private static String build(Runnable graph) {
        GenerationContextHolder.clearInlineContext();
        PrintStream out = System.out;
        PrintStream err = System.err;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream capture = new PrintStream(bytes, true);
        System.setOut(capture);
        System.setErr(capture);
        try {
            graph.run();
        } finally {
            capture.flush();
            System.setOut(out);
            System.setErr(err);
            GenerationContextHolder.clearInlineContext();
        }
        return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
    }

    private static int count(String log, String text) {
        int count = 0;
        for (int i = log.indexOf(text); i >= 0; i = log.indexOf(text, i + 1)) {
            count++;
        }
        return count;
    }

    @Test
    public void twoFlatMapsWithOneMarkerNameWarn() {
        String log = build(() -> {
            DataFlowBuilder.subscribe(String.class).flatMap(DuplicateMarkerNameWarningTest::split, "done");
            DataFlowBuilder.subscribe(String.class).flatMapFromArray(DuplicateMarkerNameWarningTest::splitArray, "done");
        });
        Assert.assertEquals("one warning for the repeated name:\n" + log, 1, count(log, WARNING));
    }

    @Test
    public void everyFlatMapFormIsChecked() {
        String log = build(() -> {
            DataFlowBuilder.subscribe(String.class).flatMap(DuplicateMarkerNameWarningTest::split, "done");
            DataFlowBuilder.subscribe(String.class)
                    .flatMapFromIterator(DuplicateMarkerNameWarningTest::splitIterator, "done");
            DataFlowBuilder.subscribe(String.class).flatMapFromArray(DuplicateMarkerNameWarningTest::splitArray, "done");
        });
        Assert.assertEquals("a warning for each repeat:\n" + log, 2, count(log, WARNING));
    }

    @Test
    public void distinctMarkerNamesDoNotWarn() {
        String log = build(() -> {
            DataFlowBuilder.subscribe(String.class).flatMap(DuplicateMarkerNameWarningTest::split, "done");
            DataFlowBuilder.subscribe(String.class).flatMap(DuplicateMarkerNameWarningTest::split, "doneB");
            DataFlowBuilder.subscribe(String.class).flatMap(DuplicateMarkerNameWarningTest::split);
            DataFlowBuilder.subscribe(String.class).flatMap(DuplicateMarkerNameWarningTest::split);
        });
        Assert.assertFalse(log, log.contains("end-of-batch marker name"));
    }

    @Test
    public void namesAreNotRememberedBetweenBuilds() {
        Runnable graph = () -> DataFlowBuilder.subscribe(String.class)
                .flatMap(DuplicateMarkerNameWarningTest::split, "done");
        String first = build(graph);
        String second = build(graph);
        Assert.assertFalse(first, first.contains("end-of-batch marker name"));
        Assert.assertFalse(second, second.contains("end-of-batch marker name"));
    }
}
