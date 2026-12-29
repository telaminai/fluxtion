/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.builder.flowfunction;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.generation.context.GenerationContextHolder;
import com.telamin.fluxtion.runtime.flowfunction.FlowSupplier;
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
 * Each flatMap form marks its flat map as fed by a merge, when the graph is built, if a merge is upstream of its
 * input: directly, through maps or a filter, on either side of a mapBi, through a node that keeps its inputs in a
 * list, or inside nested merges. A flat map beside a
 * merge, or with no merge at all, is left unmarked.
 */
public class FlatMapFedByMergeTest {

    @Before
    public void freshContext() {
        GenerationContextHolder.clearInlineContext();
    }

    @After
    public void clearContext() {
        GenerationContextHolder.clearInlineContext();
    }

    @Test
    public void aMergeDirectlyUpstream() {
        FlowBuilder<String> a = strings().map(FlatMapFedByMergeTest::a);
        FlowBuilder<String> b = strings().map(FlatMapFedByMergeTest::b);
        assertEquals(Boolean.TRUE, fedByMerge(a.merge(b).flatMap(FlatMapFedByMergeTest::split)));
    }

    @Test
    public void everyFlatMapFormIsMarked() {
        FlowBuilder<String> merged = strings().merge(strings().map(FlatMapFedByMergeTest::b));
        assertEquals(Boolean.TRUE, fedByMerge(merged.flatMap(FlatMapFedByMergeTest::split)));
        assertEquals(Boolean.TRUE, fedByMerge(merged.flatMap(FlatMapFedByMergeTest::split, "m1")));
        assertEquals(Boolean.TRUE, fedByMerge(merged.flatMapFromIterator(FlatMapFedByMergeTest::splitIterator)));
        assertEquals(Boolean.TRUE, fedByMerge(merged.flatMapFromIterator(FlatMapFedByMergeTest::splitIterator, "m2")));
        assertEquals(Boolean.TRUE, fedByMerge(merged.flatMapFromArray(FlatMapFedByMergeTest::splitArray)));
        assertEquals(Boolean.TRUE, fedByMerge(merged.flatMapFromArray(FlatMapFedByMergeTest::splitArray, "m3")));
    }

    @Test
    public void aMergeOfManyInputsUpstream() {
        FlowBuilder<String> s = strings();
        FlowBuilder<String> merged = s.map(FlatMapFedByMergeTest::a).merge(s.map(FlatMapFedByMergeTest::b), s.map(FlatMapFedByMergeTest::c));
        assertEquals(Boolean.TRUE, fedByMerge(merged.flatMap(FlatMapFedByMergeTest::split, "i")));
    }

    @Test
    public void aMergeUpstreamThroughMapsAndAFilter() {
        FlowBuilder<String> s = strings();
        FlowBuilder<String> merged = s.map(FlatMapFedByMergeTest::a).merge(s.map(FlatMapFedByMergeTest::b));
        assertEquals(Boolean.TRUE, fedByMerge(merged.map(FlatMapFedByMergeTest::c).map(FlatMapFedByMergeTest::a)
                .flatMap(FlatMapFedByMergeTest::split)));
        assertEquals(Boolean.TRUE, fedByMerge(merged.filter(FlatMapFedByMergeTest::notEmpty).flatMap(FlatMapFedByMergeTest::split)));
    }

    @Test
    public void aMergeOnEitherSideOfAMapBi() {
        FlowBuilder<String> s = strings();
        FlowBuilder<String> merged = s.map(FlatMapFedByMergeTest::a).merge(s.map(FlatMapFedByMergeTest::b));
        FlowBuilder<String> other = s.map(FlatMapFedByMergeTest::c);
        assertEquals(Boolean.TRUE, fedByMerge(merged.mapBi(other, FlatMapFedByMergeTest::join).flatMap(FlatMapFedByMergeTest::split)));
        assertEquals(Boolean.TRUE, fedByMerge(other.mapBi(merged, FlatMapFedByMergeTest::join).flatMap(FlatMapFedByMergeTest::split)));
    }

    @Test
    public void nestedMergesAndAFlatMapAfterAFlatMap() {
        FlowBuilder<String> s = strings();
        FlowBuilder<String> inner = s.map(FlatMapFedByMergeTest::b).merge(s.map(FlatMapFedByMergeTest::c));
        FlowBuilder<String> outer = s.map(FlatMapFedByMergeTest::a).merge(inner);
        assertEquals(Boolean.TRUE, fedByMerge(outer.flatMap(FlatMapFedByMergeTest::split)));
        assertEquals(Boolean.TRUE, fedByMerge(inner.flatMap(FlatMapFedByMergeTest::split).flatMap(FlatMapFedByMergeTest::split)));
    }

    @Test
    public void aMergeUpstreamOnlyThroughAListOfInputs() {
        FlowBuilder<String> s = strings();
        FlowBuilder<String> merged = s.map(FlatMapFedByMergeTest::a).merge(s.map(FlatMapFedByMergeTest::b));
        FlowBuilder<String> joined = MergeAndMapFlowBuilder.of(Box::new).required(merged, Box::setValue).dataFlow()
                .map(Box::getValue);
        assertEquals(Boolean.TRUE, fedByMerge(joined.flatMap(FlatMapFedByMergeTest::split, "i")));
    }

    @Test
    public void aFlatMapAsAMergeInputIsNotFedByThatMerge() {
        FlowBuilder<String> s = strings();
        FlowBuilder<String> flat = s.flatMap(FlatMapFedByMergeTest::split, "F");
        s.map(FlatMapFedByMergeTest::a).merge(flat);
        assertNull(fedByMerge(flat));
    }

    @Test
    public void aFlatMapBesideAMergeIsNotMarked() {
        FlowBuilder<String> s = strings();
        FlowBuilder<String> b = s.map(FlatMapFedByMergeTest::b);
        s.map(FlatMapFedByMergeTest::a).merge(b);
        assertNull(fedByMerge(b.flatMap(FlatMapFedByMergeTest::split)));
        assertNull(fedByMerge(b.map(FlatMapFedByMergeTest::c).flatMap(FlatMapFedByMergeTest::split, "S")));
        assertNull(fedByMerge(s.flatMapFromArray(FlatMapFedByMergeTest::splitArray)));
    }

    @Test
    public void aFlatMapWithNoMergeIsNotMarked() {
        FlowBuilder<String> s = strings();
        assertNull(fedByMerge(s.map(FlatMapFedByMergeTest::a).flatMap(FlatMapFedByMergeTest::split, "S")));
        assertNull(fedByMerge(s.flatMapFromIterator(FlatMapFedByMergeTest::splitIterator)));
        assertNull(fedByMerge(s.mapBi(s.map(FlatMapFedByMergeTest::b), FlatMapFedByMergeTest::join).flatMap(FlatMapFedByMergeTest::split)));
    }

    private static FlowBuilder<String> strings() {
        return DataFlowBuilder.subscribe(String.class);
    }

    private static Boolean fedByMerge(FlowBuilder<?> flatMap) {
        FlowSupplier<?> node = flatMap.flowSupplier();
        if (node instanceof FlatMapFlowFunction) {
            return ((FlatMapFlowFunction<?, ?, ?>) node).getFedByMerge();
        }
        if (node instanceof FlatMapIteratorFlowFunction) {
            return ((FlatMapIteratorFlowFunction<?, ?, ?>) node).getFedByMerge();
        }
        return ((FlatMapArrayFlowFunction<?, ?, ?>) node).getFedByMerge();
    }

    public static class Box {
        private String value;

        public String getValue() {
            return value;
        }

        public void setValue(String value) {
            this.value = value;
        }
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

    public static String a(String s) {
        return "a" + s;
    }

    public static String b(String s) {
        return "b" + s;
    }

    public static String c(String s) {
        return "c" + s;
    }

    public static boolean notEmpty(String s) {
        return !s.isEmpty();
    }

    public static String join(String x, String y) {
        return x + y;
    }
}
