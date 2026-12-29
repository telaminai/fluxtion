/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.function;

import com.telamin.fluxtion.runtime.annotations.OnParentUpdate;
import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.callback.CallbackDispatcherImpl;
import com.telamin.fluxtion.runtime.callback.DirtyStateMonitor;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.AggregateFlowFunctionWrapper;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.FixSizedSlidingWindow;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.TumblingWindow;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.IntSumFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByTimedSlidingWindow;
import com.telamin.fluxtion.runtime.time.FixedRateTrigger;
import com.telamin.fluxtion.runtime.node.MutableDataFlowContext;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * A reset in the same cycle as a publish, publish-override or update trigger comes after the publication: the cycle
 * publishes what it would publish without the reset, and the reset is applied before the node's next input. A reset
 * on its own clears the node first. Every flow function of the runtime defers its reset this way; a subclass written
 * elsewhere keeps the immediate reset unless it says it defers. Each cycle is driven as a generated processor drives
 * it, the parent callbacks first, in both orders where two of them fire together, then the node's trigger.
 */
public class PublishAndResetSameCycleTest {

    private MutableDataFlowContext context;

    @Before
    public void setUp() {
        context = new MutableDataFlowContext(null, new CallbackDispatcherImpl(), null, new DirtyStateMonitor() {
            @Override
            public boolean isDirty(Object node) {
                return false;
            }

            @Override
            public java.util.function.BooleanSupplier dirtySupplier(Object node) {
                return () -> false;
            }

            @Override
            public void markDirty(Object node) {
            }
        });
    }

    private <N extends AbstractFlowFunction<?, ?, ?>> N init(N node) {
        node.setPublishTriggerNode(new Object());
        node.setResetTriggerNode(new Object());
        node.setDataFlowContext(context);
        node.initialiseEventStream();
        return node;
    }

    /** Drives one node: an integer is an input, {@code P} a publish with a reset, {@code R} a reset alone. */
    private static String drive(AbstractFlowFunction<Integer, ?, ?> node, IntSource in, java.util.function.BooleanSupplier trigger,
                                boolean resetFirst, String script) {
        List<String> out = new ArrayList<>();
        for (String cycle : script.split(" ")) {
            for (String token : cycle.split("\\+")) {
                if (token.equals("P")) {
                    if (resetFirst) {
                        node.resetTriggerNodeUpdated(null);
                        node.publishTriggerNodeUpdated(null);
                    } else {
                        node.publishTriggerNodeUpdated(null);
                        node.resetTriggerNodeUpdated(null);
                    }
                } else if (token.equals("R")) {
                    node.resetTriggerNodeUpdated(null);
                } else {
                    in.value = Integer.parseInt(token);
                    if (node instanceof FixSizedSlidingWindow) {
                        ((FixSizedSlidingWindow<Integer, ?, IntSource, ?>) node).inputUpdated(in);
                    } else if (node instanceof MySum) {
                        ((MySum) node).inputUpdated(in);
                    } else {
                        ((AbstractFlowFunction<Integer, ?, IntSource>) node).inputUpdated(in);
                    }
                }
            }
            out.add(trigger.getAsBoolean() ? String.valueOf(node.get()) : "·");
        }
        return String.join(" ", out);
    }

    @Test
    public void anAggregatePublishesItsTotalThenResets() {
        for (boolean resetFirst : new boolean[]{false, true}) {
            IntSource in = new IntSource();
            AggregateFlowFunctionWrapper<Integer, Integer, IntSource, IntSumFlowFunction> sum =
                    init(new AggregateFlowFunctionWrapper<>(in, IntSumFlowFunction::new));
            assertEquals("reset callback first: " + resetFirst, "1 3 3 3 6 0",
                    drive(sum, in, sum::map, resetFirst, "1 2 P 3 3+P R"));
        }
    }

    @Test
    public void aCountWindowPublishesTheFullWindowThenResets() {
        for (boolean resetFirst : new boolean[]{false, true}) {
            IntSource in = new IntSource();
            FixSizedSlidingWindow<Integer, Integer, IntSource, IntSumFlowFunction> window =
                    init(new FixSizedSlidingWindow<>(in, IntSumFlowFunction::new, 2));
            assertEquals("reset callback first: " + resetFirst, "· 3 3 · 7 · 11 11 ·",
                    drive(window, in, window::triggered, resetFirst, "1 2 P 3 P+4 5 6 P 7+P"));
        }
    }

    @Test
    public void aResetOnItsOwnDiscardsTheCycleInput() {
        IntSource in = new IntSource();
        AggregateFlowFunctionWrapper<Integer, Integer, IntSource, IntSumFlowFunction> sum =
                init(new AggregateFlowFunctionWrapper<>(in, IntSumFlowFunction::new));
        assertEquals("1 3 0 4", drive(sum, in, sum::map, false, "1 2 R+5 4"));
    }

    /**
     * A subclass written elsewhere that sums in its own input callback, without applying an owed reset there, keeps
     * the immediate reset: each batch is its own, as before, and the publish-and-reset cycle publishes the reset
     * value.
     */
    @Test
    public void aSubclassThatDoesNotDeferKeepsTheImmediateReset() {
        for (boolean resetFirst : new boolean[]{false, true}) {
            IntSource in = new IntSource();
            MySum sum = init(new MySum(in));
            assertEquals("reset callback first: " + resetFirst, "1 3 0 5 11 0",
                    drive(sum, in, sum::triggered, resetFirst, "1 2 P 5 6 P"));
        }
    }

    /** A publish trigger publishes a two-input node's value without calling its function again. */
    @Test
    public void aPublishTriggerDoesNotComputeATwoInputNode() {
        IntSource in1 = new IntSource();
        IntSource in2 = new IntSource();
        JOINS.clear();
        BinaryMapFlowFunction.BinaryMapToRefFlowFunction<Integer, Integer, String, IntSource, IntSource> bi =
                init(new BinaryMapFlowFunction.BinaryMapToRefFlowFunction<>(in1, in2,
                        PublishAndResetSameCycleTest::join));
        in1.value = 1;
        bi.inputUpdated(in1);
        assertEquals(false, bi.map());
        in2.value = 2;
        bi.input2Updated(in2);
        assertTrue(bi.map());
        bi.publishTriggerNodeUpdated(null);
        assertTrue("a publish trigger publishes", bi.map());
        assertEquals("1,2", bi.get());
        assertEquals("the function is called once, for the input", "[1,2]", JOINS.toString());
    }

    private static final List<String> JOINS = new ArrayList<>();

    public static String join(Integer a, Integer b) {
        JOINS.add(a + "," + b);
        return a + "," + b;
    }

    /** An update trigger samples a tumbling window after the cycle's input, whichever callback runs first. */
    @Test
    public void anUpdateTriggerSamplesTheWindowAfterTheCycleInput() {
        for (boolean updateFirst : new boolean[]{false, true}) {
            IntSource in = new IntSource();
            TumblingWindow<Integer, Integer, IntSource, AggregateIntSum> window =
                    new TumblingWindow<>(in, AggregateIntSum::new, 100);
            window.setUpdateTriggerNode(new Object());
            init(window);
            in.value = 5;
            if (updateFirst) {
                window.updateTriggerNodeUpdated(null);
                window.inputUpdated(in);
            } else {
                window.inputUpdated(in);
                window.updateTriggerNodeUpdated(null);
            }
            assertTrue(window.triggered());
            assertEquals("update callback first: " + updateFirst, Integer.valueOf(5), window.get());
        }
    }

    /**
     * An update trigger samples a grouped timed sliding window after the cycle's roll, whichever callback runs first:
     * a roll that closes the bucket holding 1 and an update in one cycle publish {@code k=1}, before the window is
     * full as after.
     */
    @Test
    public void anUpdateTriggerSamplesTheGroupedSlidingWindowAfterTheCycleRoll() {
        for (boolean updateFirst : new boolean[]{false, true}) {
            IntSource in = new IntSource();
            GroupByTimedSlidingWindow<Integer, String, Integer, Integer, IntSource, IntSumFlowFunction> window =
                    new GroupByTimedSlidingWindow<>(in, IntSumFlowFunction::new, PublishAndResetSameCycleTest::key,
                            PublishAndResetSameCycleTest::value, 100, 2);
            window.setUpdateTriggerNode(new Object());
            init(window);
            window.rollTrigger = new FixedRateTrigger(100) {
                @Override
                public int getTriggerCount() {
                    return 1;
                }
            };
            in.value = 1;
            window.inputUpdated(in);
            window.triggered();
            if (updateFirst) {
                window.updateTriggerNodeUpdated(null);
                window.timeTriggerFired(window.rollTrigger);
            } else {
                window.timeTriggerFired(window.rollTrigger);
                window.updateTriggerNodeUpdated(null);
            }
            assertTrue(window.triggered());
            assertEquals("update callback first: " + updateFirst, "{k=1}", window.get().toMap().toString());
        }
    }

    public static String key(Integer i) {
        return "k";
    }

    public static Integer value(Integer i) {
        return i;
    }

    /** An object int sum, so the window's value is the open window's sum. */
    public static final class AggregateIntSum
            implements com.telamin.fluxtion.runtime.flowfunction.aggregate.AggregateFlowFunction<Integer, Integer, AggregateIntSum> {
        private int sum;

        @Override
        public Integer aggregate(Integer input) {
            sum += input;
            return sum;
        }

        @Override
        public Integer get() {
            return sum;
        }

        @Override
        public Integer reset() {
            sum = 0;
            return sum;
        }

        @Override
        public boolean deductSupported() {
            return false;
        }
    }

    /** Every concrete or abstract flow function of the runtime defers its reset. */
    @Test
    public void everyRuntimeFlowFunctionDefersResets() throws Exception {
        URL base = AbstractFlowFunction.class.getResource("AbstractFlowFunction.class");
        Path functionDir = Paths.get(base.toURI()).getParent();
        Path runtimeRoot = functionDir.getParent().getParent();
        Path classesRoot = runtimeRoot.getParent().getParent().getParent().getParent();
        List<String> notDeferring = new ArrayList<>();
        int checked = 0;
        try (Stream<Path> files = Files.walk(runtimeRoot)) {
            for (Path file : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".class"))::iterator) {
                String name = classesRoot.relativize(file).toString().replace(File.separatorChar, '.');
                name = name.substring(0, name.length() - ".class".length());
                Class<?> type;
                try {
                    type = Class.forName(name, false, getClass().getClassLoader());
                } catch (Throwable notLoadable) {
                    continue;
                }
                boolean flowFunction = AbstractFlowFunction.class.isAssignableFrom(type)
                        || BaseFlowNode.class.isAssignableFrom(type);
                if (!flowFunction || type == AbstractFlowFunction.class || type == BaseFlowNode.class
                        || type == AbstractFlowFunction.AbstractBinaryEventStream.class || type.isAnonymousClass()) {
                    continue;
                }
                checked++;
                Class<?> declaring = declaringClassOfDefersReset(type);
                if (declaring == null || declaring == AbstractFlowFunction.class || declaring == BaseFlowNode.class) {
                    notDeferring.add(type.getName());
                }
            }
        }
        assertTrue("found only " + checked, checked > 40);
        assertEquals("runtime flow functions that reset at once", new ArrayList<>(), notDeferring);
    }

    private static Class<?> declaringClassOfDefersReset(Class<?> type) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (m.getName().equals("defersReset") && m.getParameterCount() == 0
                        && !Modifier.isStatic(m.getModifiers())) {
                    return c;
                }
            }
        }
        return null;
    }

    /** A subclass written the way the windows are: it sums in its own input callback. */
    static class MySum extends AbstractFlowFunction<Integer, Integer, FlowFunction<Integer>> {
        private int sum;

        MySum(FlowFunction<Integer> in) {
            super(in, null);
        }

        @Override
        public boolean isStatefulFunction() {
            return true;
        }

        @OnParentUpdate
        public void inputUpdated(FlowFunction<Integer> in) {
            sum += in.get();
            inputStreamTriggered = true;
            inputStreamTriggered_1 = true;
        }

        @Override
        protected void resetOperation() {
            sum = 0;
        }

        @OnTrigger
        public boolean triggered() {
            return fireEventUpdateNotification();
        }

        @Override
        public Integer get() {
            return sum;
        }
    }

    static final class IntSource implements FlowFunction<Integer> {
        Integer value;

        @Override
        public Integer get() {
            return value;
        }

        @Override
        public void parallel() {
        }

        @Override
        public boolean parallelCandidate() {
            return false;
        }
    }
}
