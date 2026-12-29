/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.function;

import com.telamin.fluxtion.runtime.callback.CallbackDispatcherImpl;
import com.telamin.fluxtion.runtime.callback.DirtyStateMonitor;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.TumblingWindow;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.IntSumFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.MapFlowFunction.MapRef2RefFlowFunction;
import com.telamin.fluxtion.runtime.node.MutableDataFlowContext;
import org.junit.Before;
import org.junit.Test;

import java.util.function.BooleanSupplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * A cycle that fails after a trigger callback and before the node's own trigger leaves no flag behind: when the
 * processor discards the failed cycle's queued work ({@code discardQueuedCallbacks()}), every flow node clears the
 * flags that cycle set, so they never fire a later cycle. A failed cycle is driven as a generated processor drives
 * it: the parent callbacks that ran, then the dispatcher's discard, without the node's trigger.
 */
public class FailedCycleTriggerFlagsTest {

    private CallbackDispatcherImpl dispatcher;
    private MutableDataFlowContext context;

    @Before
    public void setUp() {
        dispatcher = new CallbackDispatcherImpl();
        context = new MutableDataFlowContext(null, dispatcher, null, new DirtyStateMonitor() {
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
        node.setDataFlowContext(context);
        node.initialiseEventStream();
        return node;
    }

    @Test
    public void anUpdateTriggerOfAFailedCycleDoesNotFireTheNextInput() {
        Source in = new Source();
        MapRef2RefFlowFunction<String, String, Source> map = new MapRef2RefFlowFunction<>(in, String::trim);
        map.setUpdateTriggerNode(new Object());
        init(map);
        in.value = "a";
        map.inputUpdated(in);
        map.updateTriggerNodeUpdated(null);
        dispatcher.discardQueuedCallbacks();
        in.value = "b";
        map.inputUpdated(in);
        assertFalse("input alone does not publish with an update trigger", map.map());
        map.updateTriggerNodeUpdated(null);
        assertTrue(map.map());
        assertEquals("b", map.get());
    }

    @Test
    public void aPublishAndAResetOfAFailedCycleDoNotFireTheNextCycle() {
        Source in = new Source();
        MapRef2RefFlowFunction<String, String, Source> map = new MapRef2RefFlowFunction<>(in, String::trim);
        map.setPublishTriggerOverrideNode(new Object());
        map.setPublishTriggerNode(new Object());
        map.setResetTriggerNode(new Object());
        init(map);
        map.publishTriggerOverrideNodeUpdated(null);
        map.publishTriggerNodeUpdated(null);
        map.resetTriggerNodeUpdated(null);
        dispatcher.discardQueuedCallbacks();
        in.value = "a";
        map.inputUpdated(in);
        assertFalse("input alone does not publish with a publish override", map.map());
        assertEquals("the input was computed, not discarded by a leaked reset", "a", map.get());
    }

    @Test
    public void aTwoInputNodeKeepsWhatItsInputsDeliveredBeforeTheFailure() {
        Source in1 = new Source();
        Source in2 = new Source();
        BinaryMapFlowFunction.BinaryMapToRefFlowFunction<String, String, String, Source, Source> bi =
                new BinaryMapFlowFunction.BinaryMapToRefFlowFunction<>(in1, in2, String::concat);
        bi.setUpdateTriggerNode(new Object());
        init(bi);
        in1.value = "a";
        bi.inputUpdated(in1);
        in2.value = "b";
        bi.input2Updated(in2);
        bi.updateTriggerNodeUpdated(null);
        dispatcher.discardQueuedCallbacks();
        in1.value = "c";
        bi.inputUpdated(in1);
        assertFalse(bi.map());
        bi.updateTriggerNodeUpdated(null);
        assertTrue("both inputs still count as delivered", bi.map());
        assertEquals("cb", bi.get());
    }

    @Test
    public void aWindowsOwnRollInAFailedCycleDoesNotPublishTheNextInput() {
        IntSource in = new IntSource();
        TumblingWindow<Integer, Integer, IntSource, IntSumFlowFunction> window =
                new TumblingWindow<>(in, IntSumFlowFunction::new, 100);
        init(window);
        window.inputUpdated(in);
        window.timeTriggerFired(window.rollTrigger);
        dispatcher.discardQueuedCallbacks();
        window.inputUpdated(in);
        assertFalse("a plain input does not publish a tumbling window", window.triggered());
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

    static final class IntSource implements FlowFunction<Integer> {
        @Override
        public Integer get() {
            return 1;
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
