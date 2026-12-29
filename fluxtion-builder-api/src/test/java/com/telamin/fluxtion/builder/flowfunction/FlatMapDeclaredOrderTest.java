/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.builder.flowfunction;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.generation.context.GenerationContextHolder;
import com.telamin.fluxtion.runtime.flowfunction.function.FlatMapArrayFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.FlatMapFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.FlatMapIteratorFlowFunction;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.Iterator;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

/**
 * Every flatMap form records its position among the flat maps of the graph being built, in the order declared. The
 * first keeps null, so a graph with one flat map generates the source it did before; positions start again in each
 * build.
 */
public class FlatMapDeclaredOrderTest {

    @Before
    public void freshContext() {
        GenerationContextHolder.clearInlineContext();
    }

    @After
    public void clearContext() {
        GenerationContextHolder.clearInlineContext();
    }

    @Test
    public void everyFormTakesTheNextPosition() {
        FlowBuilder<String> s = DataFlowBuilder.subscribe(String.class);
        assertNull(position(s.flatMap(FlatMapDeclaredOrderTest::split)));
        assertEquals(Integer.valueOf(1), position(s.flatMap(FlatMapDeclaredOrderTest::split, "m1")));
        assertEquals(Integer.valueOf(2), position(s.flatMapFromIterator(FlatMapDeclaredOrderTest::splitIterator)));
        assertEquals(Integer.valueOf(3), position(s.flatMapFromIterator(FlatMapDeclaredOrderTest::splitIterator, "m2")));
        assertEquals(Integer.valueOf(4), position(s.flatMapFromArray(FlatMapDeclaredOrderTest::splitArray)));
        assertEquals(Integer.valueOf(5), position(s.flatMapFromArray(FlatMapDeclaredOrderTest::splitArray, "m3")));
    }

    @Test
    public void positionsStartAgainInEachBuild() {
        FlowBuilder<String> s = DataFlowBuilder.subscribe(String.class);
        s.flatMap(FlatMapDeclaredOrderTest::split);
        assertEquals(Integer.valueOf(1), position(s.flatMapFromArray(FlatMapDeclaredOrderTest::splitArray)));
        GenerationContextHolder.clearInlineContext();
        assertNull(position(DataFlowBuilder.subscribe(String.class).flatMapFromArray(FlatMapDeclaredOrderTest::splitArray)));
    }

    private static Integer position(FlowBuilder<?> builder) {
        Object node = builder.eventStream;
        if (node instanceof FlatMapFlowFunction) {
            return ((FlatMapFlowFunction<?, ?, ?>) node).getDeclaredOrder();
        }
        if (node instanceof FlatMapIteratorFlowFunction) {
            return ((FlatMapIteratorFlowFunction<?, ?, ?>) node).getDeclaredOrder();
        }
        return ((FlatMapArrayFlowFunction<?, ?, ?>) node).getDeclaredOrder();
    }

    public static List<String> split(String csv) {
        return Arrays.asList(csv.split(","));
    }

    public static Iterator<String> splitIterator(String csv) {
        return split(csv).iterator();
    }

    public static String[] splitArray(String csv) {
        return csv.split(",");
    }
}
