/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.builder.flowfunction;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.generation.context.GenerationContextHolder;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByKey;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Predicates;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Tuples;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupBy;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.Tuple;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableFunction;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.MethodReferenceReflection;
import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The DSL's own helpers bind a method reference to a receiver they create ({@code sink}, {@code defaultValue},
 * comparison predicates, ...). Those receivers compare by value, so two flows using the same helper with the same
 * value would hold two equal instances, of which the graph can keep only one. Each helper therefore binds to the
 * receiver registered in the graph: two flows share it.
 */
public class SharedHelperReceiverTest {

    @After
    public void clearContext() {
        GenerationContextHolder.clearInlineContext();
    }

    public static String tag(String s) {
        return s;
    }

    public static int length(String s) {
        return s.length();
    }

    public static String join(String a, String b) {
        return a + b;
    }

    public static boolean always() {
        return true;
    }

    public static Collection<String> none() {
        return new ArrayList<>();
    }

    /** The receiver of the first bound method reference held by the step, searching its class hierarchy. */
    static Object receiver(Object step) {
        for (Class<?> c = step.getClass(); c != null; c = c.getSuperclass()) {
            for (Field field : c.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())
                        || !MethodReferenceReflection.class.isAssignableFrom(field.getType())) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    MethodReferenceReflection ref = (MethodReferenceReflection) field.get(step);
                    if (ref != null && ref.captured().length > 0) {
                        return ref.captured()[0];
                    }
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
        throw new IllegalStateException("no bound method reference in " + step.getClass().getName());
    }

    static Object step(Object builder) {
        if (builder instanceof FlowFunction) {
            return builder;
        }
        if (builder instanceof AbstractFlowBuilder) {
            return ((AbstractFlowBuilder<?, ?>) builder).eventStream;
        }
        if (builder instanceof IntFlowBuilder) {
            return ((IntFlowBuilder) builder).eventStream;
        }
        if (builder instanceof LongFlowBuilder) {
            return ((LongFlowBuilder) builder).eventStream;
        }
        if (builder instanceof DoubleFlowBuilder) {
            return ((DoubleFlowBuilder) builder).eventStream;
        }
        if (builder instanceof FlowBuilderBase) {
            return ((FlowBuilderBase<?>) builder).eventStream;
        }
        throw new IllegalArgumentException(builder.getClass().getName());
    }

    /** The input step of a single-input flow function. */
    static Object input(Object step) {
        for (Class<?> c = step.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField("inputEventStream");
                field.setAccessible(true);
                return field.get(step);
            } catch (NoSuchFieldException e) {
                // keep looking up the hierarchy
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        throw new IllegalStateException("no input on " + step.getClass().getName());
    }

    private static final GroupBy<String, String> EMPTY = new GroupBy.EmptyGroupBy<>();

    private static IntFlowBuilder ints() {
        return DataFlowBuilder.subscribe(String.class).mapToInt(SharedHelperReceiverTest::length);
    }

    /** Each helper, used once per call with the same value. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Map<String, Supplier<Object>> helpers() {
        Map<String, Supplier<Object>> helpers = new LinkedHashMap<>();
        helpers.put("sink", () -> DataFlowBuilder.subscribe(String.class).sink("out"));
        helpers.put("int sink", () -> ints().sink("out"));
        helpers.put("long sink", () -> ints().mapToLong(i -> i).sink("out"));
        helpers.put("double sink", () -> ints().mapToDouble(i -> i).sink("out"));
        helpers.put("defaultValue", () -> DataFlowBuilder.subscribe(String.class).defaultValue("x"));
        helpers.put("FlowBuilderBase defaultValue", () -> new FlowBuilderBase<>(
                DataFlowBuilder.subscribe(String.class).eventStream).defaultValue("x"));
        helpers.put("groupBy defaultValue", () -> DataFlowBuilder.subscribe(String.class)
                .groupBy(SharedHelperReceiverTest::tag)
                .defaultValue(EMPTY));
        helpers.put("mapFromSupplier", () -> DataFlowBuilder.subscribe(String.class)
                .mapFromSupplier(SharedHelperReceiverTest::always));
        helpers.put("filter on a supplier", () -> DataFlowBuilder.subscribe(String.class)
                .filter(SharedHelperReceiverTest::always));
        helpers.put("Predicates.gt int", () -> ints().filter(Predicates.gt(3)));
        helpers.put("Predicates.lt int", () -> ints().filter(Predicates.lt(3)));
        helpers.put("Predicates.gt long", () -> ints().mapToLong(i -> i).filter(Predicates.gt(3L)));
        helpers.put("Predicates.lt long", () -> ints().mapToLong(i -> i).filter(Predicates.lt(3L)));
        helpers.put("Predicates.gt double", () -> ints().mapToDouble(i -> i).filter(Predicates.gt(3.0)));
        helpers.put("Predicates.lt double", () -> ints().mapToDouble(i -> i).filter(Predicates.lt(3.0)));
        helpers.put("Predicates.greaterThanBoxed", () -> DataFlowBuilder.subscribe(Integer.class)
                .filter(Predicates.greaterThanBoxed(3)));
        helpers.put("Predicates.greaterThanBoxed long", () -> DataFlowBuilder.subscribe(Long.class)
                .filter(Predicates.greaterThanBoxed(3L)));
        helpers.put("Tuples.mapTuple", () -> DataFlowBuilder.subscribe(Tuple.class)
                .map((SerializableFunction) Tuples.mapTuple(SharedHelperReceiverTest::join)));
        helpers.put("GroupByKey.build", () -> DataFlowBuilder.subscribe(String.class)
                .map(GroupByKey.build(SharedHelperReceiverTest::tag)));
        helpers.put("GroupByKey.build varargs", () -> DataFlowBuilder.subscribe(String.class)
                .map(GroupByKey.build(SharedHelperReceiverTest::tag, SharedHelperReceiverTest::tag)));
        return helpers;
    }

    @Test
    public void twoFlowsUsingOneHelperWithOneValueShareTheReceiver() {
        List<String> failures = new ArrayList<>();
        Map<String, Supplier<Object>> helpers = helpers();
        for (Map.Entry<String, Supplier<Object>> helper : helpers.entrySet()) {
            GenerationContextHolder.clearInlineContext();
            try {
                Object first = receiver(step(helper.getValue().get()));
                Object second = receiver(step(helper.getValue().get()));
                if (first != second) {
                    failures.add(helper.getKey() + ": two equal receivers, " + first + " and " + second);
                }
            } catch (RuntimeException e) {
                failures.add(helper.getKey() + ": " + e);
            }
        }
        if (!failures.isEmpty()) {
            Assert.fail(failures.size() + " of " + helpers.size() + " helpers:\n  " + String.join("\n  ", failures));
        }
    }

    /**
     * Two deleteByKey steps on one flow of ids are equal, so their delete function is one node, shared, as equal nodes
     * are one node. The function keeps the map it publishes per grouped flow,
     * so each flow still publishes its own (DeleteByKeySharedIdsTest in the compiler, every form).
     */
    @Test
    public void twoDeleteByKeyStepsOnOneIdFlowShareOneFunction() {
        FlowBuilder<Collection<String>> ids = DataFlowBuilder.subscribe(Integer.class).map(i -> none());
        // deleteByKey ends with a defaultValue step; the delete function is the step before it
        Object first = receiver(input(step(DataFlowBuilder.subscribe(String.class)
                .groupBy(SharedHelperReceiverTest::tag)
                .deleteByKey(ids, false))));
        Object second = receiver(input(step(DataFlowBuilder.subscribe(String.class)
                .groupBy(SharedHelperReceiverTest::tag)
                .deleteByKey(ids, false))));
        Assert.assertSame(first, second);
        List<Object> nodes = GenerationContextHolder.ensureInlineContext().getNodeList();
        Assert.assertEquals("the delete function is one node", 1, nodes.stream().filter(n -> n == first).count());
    }

    /** Control: different values keep different receivers. */
    @Test
    public void differentValuesKeepTheirOwnReceivers() {
        Object a = receiver(step(DataFlowBuilder.subscribe(String.class).sink("a")));
        Object b = receiver(step(DataFlowBuilder.subscribe(String.class).sink("b")));
        Assert.assertNotSame(a, b);
        Object five = receiver(step(ints().filter(Predicates.gt(5))));
        Object six = receiver(step(ints().filter(Predicates.gt(6))));
        Assert.assertNotSame(five, six);
        Object x = receiver(step(DataFlowBuilder.subscribe(String.class).defaultValue("x")));
        Object y = receiver(step(DataFlowBuilder.subscribe(String.class).defaultValue("y")));
        Assert.assertNotSame(x, y);
    }

    /** Control: the shared sink receiver is the node registered in the graph. */
    @Test
    public void theSharedReceiverIsTheRegisteredNode() {
        Object sink = receiver(step(DataFlowBuilder.subscribe(String.class).sink("out")));
        boolean registered = GenerationContextHolder.ensureInlineContext().getNodeList().stream()
                .anyMatch(n -> n == sink);
        Assert.assertTrue("the sink's publisher is a registered node", registered);
    }
}
