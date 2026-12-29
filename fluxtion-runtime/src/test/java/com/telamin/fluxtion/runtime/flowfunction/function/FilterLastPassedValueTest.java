/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.function;

import com.telamin.fluxtion.runtime.callback.CallbackDispatcherImpl;
import com.telamin.fluxtion.runtime.callback.DirtyStateMonitor;
import com.telamin.fluxtion.runtime.flowfunction.IntFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.BinaryMapFlowFunction.BinaryMapToIntFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.BinaryMapFlowFunction.BinaryMapToRefFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.FilterFlowFunction.IntFilterFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.MapFlowFunction.MapInt2ToIntFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.PublishAndResetSameCycleTest.IntSource;
import com.telamin.fluxtion.runtime.node.MutableDataFlowContext;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * A filter's value is the last input that passed: a rejected input never shows through {@code get()} or a publish
 * trigger, the predicate is not called without an input value, and a reset clears the value.
 */
public class FilterLastPassedValueTest {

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

    public static Boolean positive(Integer i) {
        return i > 0;
    }

    public static Boolean positiveInt(int i) {
        return i > 0;
    }

    @Test
    public void aRejectedInputDoesNotReplaceTheLastPassedValue() {
        IntSource in = new IntSource();
        FilterFlowFunction<Integer, IntSource> filter =
                new FilterFlowFunction<>(in, FilterLastPassedValueTest::positive);
        filter.setPublishTriggerNode(new Object());
        filter.setResetTriggerNode(new Object());
        filter.setDataFlowContext(context);
        filter.initialiseEventStream();

        filter.publishTriggerNodeUpdated(null);
        assertFalse("nothing has passed yet", filter.filter());
        in.value = 1;
        filter.inputUpdated(in);
        assertTrue(filter.filter());
        in.value = -1;
        filter.inputUpdated(in);
        assertFalse(filter.filter());
        assertEquals("a child reads the last passed value", Integer.valueOf(1), filter.get());
        filter.publishTriggerNodeUpdated(null);
        assertTrue(filter.filter());
        assertEquals(Integer.valueOf(1), filter.get());
        filter.resetTriggerNodeUpdated(null);
        assertFalse("a reset alone publishes nothing", filter.filter());
        assertNull(filter.get());
    }

    @Test
    public void aPrimitiveFilterKeepsTheLastPassedValue() {
        IntValue in = new IntValue();
        IntFilterFlowFunction filter = new IntFilterFlowFunction(in, FilterLastPassedValueTest::positiveInt);
        filter.setPublishTriggerNode(new Object());
        filter.setDataFlowContext(context);
        filter.initialiseEventStream();

        filter.publishTriggerNodeUpdated(null);
        assertFalse("nothing has passed yet: no 0", filter.filter());
        in.value = 4;
        filter.inputUpdated(in);
        assertTrue(filter.filter());
        in.value = -4;
        filter.inputUpdated(in);
        assertFalse(filter.filter());
        assertEquals(4, filter.getAsInt());
    }

    private static final List<String> CALLS = new ArrayList<>();

    public static int recordInt(int i) {
        CALLS.add("f(" + i + ")");
        return i;
    }

    public static String pair(Integer a, Integer b) {
        CALLS.add("bi(" + a + "," + b + ")");
        return a + "," + b;
    }

    public static int pairInt(int a, int b) {
        CALLS.add("bi(" + a + "," + b + ")");
        return a * 10 + b;
    }

    private <N extends AbstractFlowFunction<?, ?, ?>> N init(N node) {
        node.setDataFlowContext(context);
        node.initialiseEventStream();
        return node;
    }

    /** After a reset of a primitive filter, an update trigger downstream does not call its function with 0. */
    @Test
    public void anUpdateTriggerAfterAPrimitiveFilterResetCallsNothing() {
        CALLS.clear();
        IntValue in = new IntValue();
        IntFilterFlowFunction filter = new IntFilterFlowFunction(in, FilterLastPassedValueTest::positiveInt);
        filter.setResetTriggerNode(new Object());
        init(filter);
        MapInt2ToIntFlowFunction map = new MapInt2ToIntFlowFunction(filter, FilterLastPassedValueTest::recordInt);
        map.setUpdateTriggerNode(new Object());
        init(map);

        in.value = 5;
        filter.inputUpdated(in);
        assertTrue(filter.filter());
        map.inputUpdated(filter);
        map.map();
        map.updateTriggerNodeUpdated(null);
        assertTrue(map.map());
        filter.resetTriggerNodeUpdated(null);
        assertFalse("a reset alone publishes nothing", filter.filter());
        map.updateTriggerNodeUpdated(null);
        map.map();
        assertEquals("no call with the cleared value", Arrays.asList("f(5)"), CALLS);
        in.value = 0;
        filter.inputUpdated(in);
        assertFalse("0 is rejected", filter.filter());
        map.updateTriggerNodeUpdated(null);
        map.map();
        assertEquals(Arrays.asList("f(5)"), CALLS);
    }

    /** After a filter reset, the other input of a two-input step does not call its function without a value. */
    @Test
    public void theOtherInputAfterAFilterResetCallsNothing() {
        CALLS.clear();
        IntSource in = new IntSource();
        IntSource other = new IntSource();
        FilterFlowFunction<Integer, IntSource> filter = new FilterFlowFunction<>(in, FilterLastPassedValueTest::positive);
        filter.setResetTriggerNode(new Object());
        init(filter);
        BinaryMapToRefFlowFunction<Integer, Integer, String, FilterFlowFunction<Integer, IntSource>, IntSource> bi =
                init(new BinaryMapToRefFlowFunction<>(filter, other, FilterLastPassedValueTest::pair));

        other.value = 1;
        bi.input2Updated(other);
        bi.map();
        in.value = 5;
        filter.inputUpdated(in);
        assertTrue(filter.filter());
        bi.inputUpdated(filter);
        assertTrue(bi.map());
        filter.resetTriggerNodeUpdated(null);
        assertFalse(filter.filter());
        other.value = 7;
        bi.input2Updated(other);
        bi.map();
        in.value = 8;
        filter.inputUpdated(in);
        assertTrue(filter.filter());
        bi.inputUpdated(filter);
        assertTrue(bi.map());
        assertEquals(Arrays.asList("bi(5,1)", "bi(8,7)"), CALLS);
    }

    /** As above with primitive inputs: no call with a 0 that the reset left behind. */
    @Test
    public void theOtherPrimitiveInputAfterAFilterResetCallsNothing() {
        CALLS.clear();
        IntValue in = new IntValue();
        IntValue other = new IntValue();
        IntFilterFlowFunction filter = new IntFilterFlowFunction(in, FilterLastPassedValueTest::positiveInt);
        filter.setResetTriggerNode(new Object());
        init(filter);
        BinaryMapToIntFlowFunction<IntFilterFlowFunction, IntValue> bi =
                init(new BinaryMapToIntFlowFunction<>(filter, other, FilterLastPassedValueTest::pairInt));

        other.value = 1;
        bi.input2Updated(other);
        bi.map();
        in.value = 5;
        filter.inputUpdated(in);
        assertTrue(filter.filter());
        bi.inputUpdated(filter);
        assertTrue(bi.map());
        filter.resetTriggerNodeUpdated(null);
        assertFalse(filter.filter());
        other.value = 7;
        bi.input2Updated(other);
        bi.map();
        assertEquals(Arrays.asList("bi(5,1)"), CALLS);
    }

    static final class IntValue implements IntFlowFunction {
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
