/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.builder.flowfunction;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.generation.context.GenerationContextHolder;
import com.telamin.fluxtion.runtime.output.SinkPublisher;
import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A graph keeps one node per equal value, so a method-reference receiver that equals a node already in the graph,
 * but is a different instance, is not a node itself: the flow is built, and the builder binds the method reference
 * to the graph's node, as equal nodes are one node. It used to be refused.
 */
public class EqualButDistinctReceiverRefusedTest {

    /** A receiver with value equality, as Lombok's {@code @Data} gives. */
    public static class Counter {
        public int count;
        public final String name;

        public Counter(String name) {
            this.name = name;
        }

        public int inc(String in) {
            return ++count;
        }

        public void accept(String in) {
            count++;
        }

        public void acceptInt(int in) {
            count++;
        }

        public void acceptLong(long in) {
            count++;
        }

        public void acceptDouble(double in) {
            count++;
        }

        public void both(String a, Integer b) {
            count++;
        }

        public String bi(String a, String b) {
            return a + b;
        }

        public List<String> split(String in) {
            return Arrays.asList(in.split(","));
        }

        public Iterator<String> splitIterator(String in) {
            return split(in).iterator();
        }

        public String[] splitArray(String in) {
            return in.split(",");
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Counter && ((Counter) o).name.equals(name) && ((Counter) o).count == count;
        }

        @Override
        public int hashCode() {
            return Objects.hash(name, count);
        }

        @Override
        public String toString() {
            return "Counter(" + name + ")";
        }
    }

    @After
    public void clearContext() {
        GenerationContextHolder.clearInlineContext();
    }

    private interface Build {
        void with(Counter counter);
    }

    private static Map<String, Build> builds() {
        Map<String, Build> builds = new LinkedHashMap<>();
        builds.put("map", c -> DataFlowBuilder.subscribe(String.class).map(c::inc));
        builds.put("push", c -> DataFlowBuilder.subscribe(String.class).push(c::accept));
        builds.put("int push", c -> DataFlowBuilder.subscribe(String.class).mapToInt(String::length)
                .push(c::acceptInt));
        builds.put("long push", c -> DataFlowBuilder.subscribe(String.class).mapToInt(String::length)
                .mapToLong(i -> i).push(c::acceptLong));
        builds.put("double push", c -> DataFlowBuilder.subscribe(String.class).mapToInt(String::length)
                .mapToDouble(i -> i).push(c::acceptDouble));
        builds.put("mapBiFunction", c -> DataFlowBuilder.subscribe(String.class)
                .mapBiFunction(c::bi, DataFlowBuilder.subscribe(String.class)));
        builds.put("flatMap", c -> DataFlowBuilder.subscribe(String.class).flatMap(c::split));
        builds.put("flatMapFromIterator", c -> DataFlowBuilder.subscribe(String.class)
                .flatMapFromIterator(c::splitIterator));
        builds.put("flatMapFromArray", c -> DataFlowBuilder.subscribe(String.class).flatMapFromArray(c::splitArray));
        builds.put("multi-argument push", c -> DataFlowBuilder.push(c::both,
                DataFlowBuilder.subscribe(String.class), DataFlowBuilder.subscribe(Integer.class)));
        return builds;
    }

    @Test
    public void anEqualButDistinctReceiverIsAccepted() {
        List<String> failures = new ArrayList<>();
        for (Map.Entry<String, Build> build : builds().entrySet()) {
            GenerationContextHolder.clearInlineContext();
            build.getValue().with(new Counter("a"));
            try {
                build.getValue().with(new Counter("a"));
            } catch (RuntimeException e) {
                failures.add(build.getKey() + ": refused with " + e.getMessage());
            }
        }
        if (!failures.isEmpty()) {
            Assert.fail(failures.size() + " of " + builds().size() + ":\n  " + String.join("\n  ", failures));
        }
    }

    /**
     * A capturing lambda calls the values it captured itself; it has no receiver for the graph to hold, so values
     * that are equal (two empty lists) are not a reason to refuse it.
     */
    @Test
    public void capturingLambdasOverEqualValuesAreNotRefused() {
        List<String> a = new ArrayList<>();
        List<String> b = new ArrayList<>();
        DataFlowBuilder.subscribe(String.class).push(x -> a.add(x));
        DataFlowBuilder.subscribe(String.class).push(x -> b.add(x));
        DataFlowBuilder.subscribe(String.class).map(x -> a.add(x));
        DataFlowBuilder.subscribe(String.class).map(x -> b.add(x));
    }

    /** A sink publisher built by hand, not through sink(id), is a user receiver like any other: accepted. */
    @Test
    public void aSecondHandBuiltSinkPublisherWithTheSameIdIsAccepted() {
        DataFlowBuilder.subscribe(String.class).push(new SinkPublisher<String>("out")::publish);
        DataFlowBuilder.subscribe(String.class).push(new SinkPublisher<String>("out")::publish);
    }

    @Test
    public void oneSharedInstanceIsAccepted() {
        for (Map.Entry<String, Build> build : builds().entrySet()) {
            GenerationContextHolder.clearInlineContext();
            Counter shared = new Counter("a");
            build.getValue().with(shared);
            build.getValue().with(shared);
        }
    }

    @Test
    public void unequalReceiversAreAccepted() {
        for (Map.Entry<String, Build> build : builds().entrySet()) {
            GenerationContextHolder.clearInlineContext();
            build.getValue().with(new Counter("a"));
            build.getValue().with(new Counter("b"));
        }
    }
}
