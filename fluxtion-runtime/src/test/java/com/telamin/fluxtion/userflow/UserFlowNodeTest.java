/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.userflow;

import com.telamin.fluxtion.runtime.annotations.OnParentUpdate;
import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.callback.CallbackDispatcherImpl;
import com.telamin.fluxtion.runtime.callback.DirtyStateMonitor;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.IntFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.AggregateFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.AggregateFlowFunctionWrapper;
import com.telamin.fluxtion.runtime.flowfunction.function.AbstractFlowFunction;
import com.telamin.fluxtion.runtime.node.MutableDataFlowContext;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import static org.junit.Assert.assertEquals;

/**
 * Flow nodes written outside the runtime, in a package of their own. A subclass of a runtime flow function that does
 * not override {@code defersReset()} keeps the immediate reset, whatever its own input callback does, and a node that
 * overrides its input callback still answers an update trigger.
 */
public class UserFlowNodeTest {

    private MutableDataFlowContext context;

    @Before
    public void setUp() {
        context = new MutableDataFlowContext(null, new CallbackDispatcherImpl(), null, new DirtyStateMonitor() {
            @Override
            public boolean isDirty(Object node) {
                return false;
            }

            @Override
            public BooleanSupplier dirtySupplier(Object node) {
                return () -> false;
            }

            @Override
            public void markDirty(Object node) {
            }
        });
    }

    /**
     * Each style of user subclass of the built-in aggregate, with publish and reset on one signal, gives the rows of
     * the immediate reset: the reset clears the aggregate and the user's count together, before the publication.
     */
    @Test
    public void aSubclassOfTheBuiltInAggregateKeepsTheImmediateReset() {
        List<CountingAggregate> nodes = new ArrayList<>();
        nodes.add(new CountAfterSuper(new Source()));
        nodes.add(new CountBeforeSuper(new Source()));
        nodes.add(new CountWithoutSuper(new Source()));
        for (CountingAggregate node : nodes) {
            node.setPublishTriggerNode(new Object());
            node.setResetTriggerNode(new Object());
            node.setDataFlowContext(context);
            node.initialiseEventStream();
            Source in = (Source) node.getInputEventStream();
            List<String> out = new ArrayList<>();
            for (String token : "1 2 P 5 6 P".split(" ")) {
                if (token.equals("P")) {
                    node.publishTriggerNodeUpdated(null);
                    node.resetTriggerNodeUpdated(null);
                } else {
                    in.value = Integer.parseInt(token);
                    node.inputUpdated(in);
                }
                out.add(node.map() ? node.get() : "·");
            }
            assertEquals(node.getClass().getSimpleName(), "[1]#1 [1,2]#3 []#0 [5]#5 [5,6]#11 []#0",
                    String.join(" ", out));
        }
    }

    /** A node over a primitive input that overrides its input callback answers its update trigger. */
    @Test
    public void aPrimitiveInputNodeWithItsOwnInputCallbackAnswersAnUpdateTrigger() {
        IntSource in = new IntSource();
        Doubler node = new Doubler(in);
        node.setUpdateTriggerNode(new Object());
        node.setDataFlowContext(context);
        node.initialiseEventStream();
        List<String> out = new ArrayList<>();
        for (String token : "1 U 2 U".split(" ")) {
            if (token.equals("U")) {
                node.updateTriggerNodeUpdated(null);
            } else {
                in.value = Integer.parseInt(token);
                node.inputUpdated(in);
            }
            out.add(node.triggered() ? String.valueOf(node.get()) : "·");
        }
        assertEquals("· 2 · 4", String.join(" ", out));
    }

    /** An aggregate showing its inputs in order. */
    public static class Cat implements AggregateFlowFunction<Integer, String, Cat> {
        private final List<Integer> xs = new ArrayList<>();

        @Override
        public String aggregate(Integer i) {
            xs.add(i);
            return get();
        }

        @Override
        public String get() {
            return xs.toString().replace(" ", "");
        }

        @Override
        public String reset() {
            xs.clear();
            return get();
        }

        @Override
        public boolean deductSupported() {
            return false;
        }
    }

    /** A subclass of the built-in aggregate that also sums its inputs; its value is the list, then {@code #sum}. */
    public abstract static class CountingAggregate extends AggregateFlowFunctionWrapper<Integer, String, Source, Cat> {
        protected int count;

        CountingAggregate(Source in) {
            super(in, Cat::new);
        }

        @Override
        protected void resetOperation() {
            count = 0;
            super.resetOperation();
        }

        @Override
        public String get() {
            String s = super.get();
            return s == null ? null : s + "#" + count;
        }
    }

    public static class CountAfterSuper extends CountingAggregate {
        CountAfterSuper(Source in) {
            super(in);
        }

        @Override
        @OnParentUpdate
        public void inputUpdated(Source in) {
            super.inputUpdated(in);
            count += in.get();
        }
    }

    public static class CountBeforeSuper extends CountingAggregate {
        CountBeforeSuper(Source in) {
            super(in);
        }

        @Override
        @OnParentUpdate
        public void inputUpdated(Source in) {
            count += in.get();
            super.inputUpdated(in);
        }
    }

    public static class CountWithoutSuper extends CountingAggregate {
        CountWithoutSuper(Source in) {
            super(in);
        }

        @Override
        @OnParentUpdate
        public void inputUpdated(Source in) {
            count += in.get();
            inputStreamTriggered = true;
            inputStreamTriggered_1 = true;
        }
    }

    /** A node over a primitive input, written the way the runtime's windows are: its own input callback. */
    public static class Doubler extends AbstractFlowFunction<Integer, Integer, IntFlowFunction> {
        private int value;

        public Doubler(IntFlowFunction in) {
            super(in, null);
        }

        @OnParentUpdate
        public void inputUpdated(IntFlowFunction in) {
            inputStreamTriggered = true;
            inputStreamTriggered_1 = true;
        }

        @OnTrigger
        public boolean triggered() {
            if (executeUpdate()) {
                value = getInputEventStream().getAsInt() * 2;
            }
            return fireEventUpdateNotification();
        }

        @Override
        public Integer get() {
            return value;
        }
    }

    public static final class Source implements FlowFunction<Integer> {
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

    public static final class IntSource implements IntFlowFunction {
        int value;

        @Override
        public int getAsInt() {
            return value;
        }

        @Override
        public Integer get() {
            return value;
        }

        @Override
        public boolean hasChanged() {
            return true;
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
