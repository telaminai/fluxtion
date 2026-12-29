/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.builder.flowfunction;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.generation.context.GenerationContextHolder;
import com.telamin.fluxtion.runtime.flowfunction.function.MergeFlowFunction;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

/**
 * Each merge is given, when the graph is built, the merges upstream of its inputs before the last, earlier inputs
 * first, and how many of them are upstream of the inputs before each position. A merge with none, and a merge that
 * receives the items of a flat map after a merge, are given nothing, so they generate the source they did before.
 */
public class MergeHoldBackTest {

    @Before
    public void freshContext() {
        GenerationContextHolder.clearInlineContext();
    }

    @After
    public void clearContext() {
        GenerationContextHolder.clearInlineContext();
    }

    @Test
    public void aMergeOfLeavesHoldsNothingBack() {
        assertNoHoldBack(leaf("a").merge(leaf("b")));
        assertNoHoldBack(leaf("a").merge(leaf("b"), leaf("c")));
    }

    @Test
    public void aMergeOnlyAtTheLastInputHoldsNothingBack() {
        assertNoHoldBack(leaf("a").merge(leaf("b").merge(leaf("c"))));
    }

    @Test
    public void aMergeAtAnEarlierInputHoldsTheLaterInputsBack() {
        FlowBuilder<String> ab = leaf("a").merge(leaf("b"));
        MergeFlowFunction<?, ?, ?> root = merge(ab.merge(leaf("c")));
        assertEquals(Collections.singletonList(ab.eventStream), root.holdBack);
        assertArrayEquals(new int[]{0, 1}, root.holdBackEnds);
    }

    @Test
    public void aSharedFlowIsListedOnceInDeclaredOrder() {
        // (X+c)+(d+X): both merges upstream of the first input, X listed once
        FlowBuilder<String> x = leaf("a").merge(leaf("b"));
        FlowBuilder<String> xc = x.merge(leaf("c"));
        MergeFlowFunction<?, ?, ?> root = merge(xc.merge(leaf("d").merge(x)));
        assertEquals(Arrays.asList(xc.eventStream, x.eventStream), root.holdBack);
        assertArrayEquals(new int[]{0, 2}, root.holdBackEnds);
    }

    @Test
    public void theWalkGoesThroughMapsAndFiltersAndEveryInputOfAMultiMerge() {
        FlowBuilder<String> ab = leaf("a").merge(leaf("b"));
        FlowBuilder<String> cd = leaf("c").merge(leaf("d"));
        MergeFlowFunction<?, ?, ?> root = merge(ab.map(MergeHoldBackTest::same)
                .merge(leaf("e"), cd.filter(MergeHoldBackTest::notEmpty), leaf("f")));
        assertEquals(Arrays.asList(ab.eventStream, cd.eventStream), root.holdBack);
        assertArrayEquals(new int[]{0, 1, 1, 2}, root.holdBackEnds);
    }

    @Test
    public void theWalkStopsAtAFlatMap() {
        // a flat map's items come in later cycles: a merge behind it is not waited for
        FlowBuilder<String> ab = leaf("a").merge(leaf("b"));
        assertNoHoldBack(ab.map(MergeHoldBackTest::same).flatMap(MergeHoldBackTest::split).merge(leaf("c")));
    }

    @Test
    public void aMergeReceivingTheItemsOfAFlatMapAfterAMergeHoldsNothingBack() {
        FlowBuilder<String> ab = leaf("a").merge(leaf("b"));
        FlowBuilder<String> cd = leaf("c").merge(leaf("d"));
        assertNoHoldBack(ab.merge(cd.flatMap(MergeHoldBackTest::split)));
    }

    @Test
    public void aFlatMapWithNoMergeUpstreamDoesNotStopTheHoldBack() {
        FlowBuilder<String> ab = leaf("a").merge(leaf("b"));
        MergeFlowFunction<?, ?, ?> root = merge(ab.merge(leaf("c").flatMap(MergeHoldBackTest::split)));
        assertEquals(Collections.singletonList(ab.eventStream), root.holdBack);
    }

    @Test
    public void theBaseBuilderMergeHoldsBackToo() {
        FlowBuilder<String> ab = leaf("a").merge(leaf("b"));
        FlowBuilderBase<String> base = new FlowBuilderBase<>(ab.eventStream);
        MergeFlowFunction<?, ?, ?> root = (MergeFlowFunction<?, ?, ?>) base.merge(
                new FlowBuilderBase<>(leaf("c").eventStream)).eventStream;
        assertEquals(Collections.singletonList(ab.eventStream), root.holdBack);
        assertArrayEquals(new int[]{0, 1}, root.holdBackEnds);
    }

    private static void assertNoHoldBack(FlowBuilder<String> builder) {
        MergeFlowFunction<?, ?, ?> merge = merge(builder);
        assertNull(merge.holdBack);
        assertNull(merge.holdBackEnds);
    }

    private static MergeFlowFunction<?, ?, ?> merge(FlowBuilder<String> builder) {
        return (MergeFlowFunction<?, ?, ?>) builder.eventStream;
    }

    private static FlowBuilder<String> leaf(String name) {
        return DataFlowBuilder.subscribe(String.class).map(new Prefix(name)::add);
    }

    public static String same(String s) {
        return s;
    }

    public static boolean notEmpty(String s) {
        return !s.isEmpty();
    }

    public static List<String> split(String s) {
        return Arrays.asList(s.split(","));
    }

    public static class Prefix {
        public final String prefix;

        public Prefix(String prefix) {
            this.prefix = prefix;
        }

        public String add(String s) {
            return prefix + s;
        }
    }
}
