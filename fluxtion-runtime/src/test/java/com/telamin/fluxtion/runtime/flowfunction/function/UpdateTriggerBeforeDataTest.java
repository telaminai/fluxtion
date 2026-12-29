/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.function;

import com.telamin.fluxtion.runtime.callback.CallbackDispatcherImpl;
import com.telamin.fluxtion.runtime.callback.DirtyStateMonitor;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.IntFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.AggregateIntFlowFunctionWrapper;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.IntMaxFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.MapFlowFunction.MapRef2RefFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.helpers.DefaultValue;
import com.telamin.fluxtion.runtime.node.MutableDataFlowContext;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * An update trigger that fires before the input has a value calls no user function and publishes nothing: a
 * reference input has a value when it is not null, a primitive input once it has delivered to the node. A
 * {@code defaultValue} step is still called, as it exists to supply a value. Driven as a generated processor drives
 * a node: the parent callbacks of a cycle, then the node's trigger.
 */
public class UpdateTriggerBeforeDataTest {

    private static final List<String> CALLS = new ArrayList<>();
    private MutableDataFlowContext context;

    @Before
    public void setUp() {
        CALLS.clear();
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

    private <N extends AbstractFlowFunction<?, ?, ?>> N init(N node) {
        node.setUpdateTriggerNode(new Object());
        node.setDataFlowContext(context);
        node.initialiseEventStream();
        return node;
    }

    public static String record(String in) {
        CALLS.add("f(" + in + ")");
        return in;
    }

    public static String pair(String a, String b) {
        CALLS.add("bi(" + a + "," + b + ")");
        return a + b;
    }

    @Test
    public void aMapIsNotCalledBeforeItsInputHasAValue() {
        Source in = new Source();
        MapRef2RefFlowFunction<String, String, Source> map =
                init(new MapRef2RefFlowFunction<>(in, UpdateTriggerBeforeDataTest::record));
        map.updateTriggerNodeUpdated(null);
        assertFalse(map.map());
        in.value = "x";
        map.inputUpdated(in);
        assertFalse(map.map());
        map.updateTriggerNodeUpdated(null);
        assertTrue(map.map());
        assertEquals(Arrays.asList("f(x)"), CALLS);
    }

    @Test
    public void aDefaultValueIsCalledWithoutAnInputValue() {
        Source in = new Source();
        MapRef2RefFlowFunction<String, String, Source> map =
                init(new MapRef2RefFlowFunction<>(in, new DefaultValue<>("d")::getOrDefault));
        map.updateTriggerNodeUpdated(null);
        assertTrue(map.map());
        assertEquals("d", map.get());
    }

    @Test
    public void aPrimitiveAggregatePublishesNoZeroThatNeverArrived() {
        IntSource in = new IntSource();
        AggregateIntFlowFunctionWrapper<IntMaxFlowFunction> max =
                init(new AggregateIntFlowFunctionWrapper<>(in, IntMaxFlowFunction::new));
        max.updateTriggerNodeUpdated(null);
        assertFalse("nothing has arrived", max.map());
        in.value = -3;
        max.inputUpdated(in);
        assertFalse(max.map());
        max.updateTriggerNodeUpdated(null);
        assertTrue(max.map());
        assertEquals(-3, max.getAsInt());
    }

    @Test
    public void aTwoInputMapWaitsForBothInputs() {
        Source in1 = new Source();
        Source in2 = new Source();
        BinaryMapFlowFunction.BinaryMapToRefFlowFunction<String, String, String, Source, Source> bi =
                init(new BinaryMapFlowFunction.BinaryMapToRefFlowFunction<>(in1, in2, UpdateTriggerBeforeDataTest::pair));
        bi.updateTriggerNodeUpdated(null);
        assertFalse(bi.map());
        in1.value = "a";
        bi.inputUpdated(in1);
        bi.map();
        bi.updateTriggerNodeUpdated(null);
        assertFalse(bi.map());
        in2.value = "b";
        bi.input2Updated(in2);
        bi.map();
        bi.updateTriggerNodeUpdated(null);
        assertTrue(bi.map());
        assertEquals(Arrays.asList("bi(a,b)"), CALLS);
    }

    @Test
    public void aLookupDoesNotApplyItsKeyFunctionBeforeTheInputHasAValue() {
        Source in = new Source();
        LookupFlowFunction<String, String, Source, String, String> lookup = init(new LookupFlowFunction<>(in,
                UpdateTriggerBeforeDataTest::record, String::toUpperCase, UpdateTriggerBeforeDataTest::pair));
        lookup.updateTriggerNodeUpdated(null);
        assertFalse(lookup.applyLookup());
        in.value = "x";
        lookup.inputUpdated(in);
        assertFalse("input alone does not publish with an update trigger", lookup.applyLookup());
        lookup.updateTriggerNodeUpdated(null);
        assertTrue(lookup.applyLookup());
        assertEquals(Arrays.asList("f(x)", "bi(x,X)"), CALLS);
    }

    @Test
    public void aPeekIsNotCalledBeforeItsInputHasAValue() {
        Source in = new Source();
        PeekFlowFunction<String, Source> peek = new PeekFlowFunction<>(in, UpdateTriggerBeforeDataTest::record);
        peek.setPublishTriggerNode(new Object());
        peek.setDataFlowContext(context);
        peek.initialiseEventStream();
        peek.publishTriggerNodeUpdated(null);
        peek.peek();
        in.value = "x";
        peek.inputUpdated(in);
        peek.peek();
        assertEquals(Arrays.asList("f(x)"), CALLS);
    }

    static class Source implements FlowFunction<String> {
        String value;

        @Override
        public String get() {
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

    static final class IntSource implements IntFlowFunction {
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
