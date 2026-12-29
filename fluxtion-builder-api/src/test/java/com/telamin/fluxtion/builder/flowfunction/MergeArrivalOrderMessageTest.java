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
import java.util.List;

/**
 * A merge that the items of a flat map after a merge can reach keeps arrival order, and says so once at info level
 * when the graph is built. Other merges say nothing.
 */
public class MergeArrivalOrderMessageTest {

    private static final String MESSAGE = "its output keeps arrival order";

    @After
    public void clearContext() {
        GenerationContextHolder.clearInlineContext();
    }

    @Test
    public void aFlatMapAfterASharedMergeReachingTwoMerges() {
        String log = build(() -> {
            FlowBuilder<String> x = leaf("a").merge(leaf("b")).flatMap(MergeArrivalOrderMessageTest::two, "i");
            x.merge(leaf("c"), x.merge(leaf("d")));
        });
        Assert.assertEquals("one message for (X+d) and one for the root:\n" + log, 2, count(log, MESSAGE));
        Assert.assertTrue(log, log.contains("INFO"));
    }

    @Test
    public void aFlatMapAfterAMergeAtTheLastInput() {
        String log = build(() -> leaf("a").merge(leaf("b"), leaf("c"), leaf("d"),
                leaf("e").merge(leaf("f")).flatMap(MergeArrivalOrderMessageTest::two, "i")));
        Assert.assertEquals(log, 1, count(log, MESSAGE));
        Assert.assertTrue("the message names the input:\n" + log, log.contains("input 5 of 5"));
    }

    @Test
    public void aFlatMapAfterAMergeMergedWithLeaves() {
        String log = build(() -> leaf("a").merge(leaf("b")).flatMap(MergeArrivalOrderMessageTest::two, "i")
                .merge(leaf("c"), leaf("d")));
        Assert.assertEquals(log, 1, count(log, MESSAGE));
    }

    @Test
    public void mergesWithNoSuchFlatMapSayNothing() {
        String log = build(() -> {
            leaf("a").merge(leaf("b")).merge(leaf("c").merge(leaf("d")));
            leaf("e").flatMap(MergeArrivalOrderMessageTest::two).merge(leaf("f"));
            leaf("g").merge(leaf("h")).flatMap(MergeArrivalOrderMessageTest::two).map(MergeArrivalOrderMessageTest::same);
        });
        Assert.assertEquals(log, 0, count(log, MESSAGE));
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

    private static FlowBuilder<String> leaf(String name) {
        return DataFlowBuilder.subscribe(String.class).map(new MergeHoldBackTest.Prefix(name)::add);
    }

    public static List<String> two(String s) {
        return Arrays.asList(s + ".1", s + ".2");
    }

    public static String same(String s) {
        return s;
    }
}
