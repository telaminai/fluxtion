/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.callback;

import com.telamin.fluxtion.runtime.context.DataFlowContext;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Work a cycle raises through {@link CallbackDispatcherImpl#fireChildBatch} and {@link CallbackDispatcherImpl#fireChildWake}
 * runs when that cycle returns, ahead of everything queued before it: batches raised as fed by a merge first, then
 * wakes, then the other batches. Batches of a group run in the declared order of their flat maps, then in the order
 * raised; wakes in the order raised. A batch delivers its items one cycle each, then its completion event.
 */
public class CallbackDispatcherCycleWorkTest {

    private CallbackDispatcherImpl dispatcher;
    private ScriptedProcessor processor;

    @Before
    public void setUp() {
        dispatcher = new CallbackDispatcherImpl();
        processor = new ScriptedProcessor();
        dispatcher.setEventProcessor(processor);
    }

    @Test
    public void fedBatchesThenWakesThenOtherBatches() {
        own("o", "o1", "o2");
        wake("w");
        fed("f", "f1");
        dispatcher.dispatchQueuedCallbacks();
        assertEquals(Arrays.asList("f1", "end:f", "w", "o1", "o2", "end:o"), processor.seen);
    }

    @Test
    public void eachGroupKeepsTheOrderRaised() {
        own("o", "o1");
        fed("f", "f1");
        wake("w");
        own("p", "p1");
        fed("g", "g1");
        wake("v");
        dispatcher.dispatchQueuedCallbacks();
        assertEquals(Arrays.asList("f1", "end:f", "g1", "end:g", "w", "v", "o1", "end:o", "p1", "end:p"), processor.seen);
    }

    @Test
    public void batchesOfAGroupRunInDeclaredOrderThenInTheOrderRaised() {
        ownAt("o2", 2, "o2.1");
        ownAt("o0", 0, "o0.1");
        ownAt("o1", 1, "o1.1");
        ownAt("p0", 0, "p0.1");
        wake("w");
        fedAt("f1", 1, "f1.1");
        fedAt("f0", 0, "f0.1");
        dispatcher.dispatchQueuedCallbacks();
        assertEquals(Arrays.asList("f0.1", "end:f0", "f1.1", "end:f1", "w", "o0.1", "end:o0", "p0.1", "end:p0",
                "o1.1", "end:o1", "o2.1", "end:o2"), processor.seen);
    }

    @Test
    public void bothCallbacksPassTheDeclaredOrder() {
        CallbackImpl<String, CallbackEvent<?>> impl = new CallbackImpl<>(7, dispatcher);
        processor.route(CallbackEvent.class, e -> {
            impl.onEvent((CallbackEvent<?>) e);
            processor.seen.add("impl:" + impl.get());
        });
        CallBackNode<String> node = new CallBackNode<>(new InstanceCallbackEvent.InstanceCallbackEvent_0());
        node.currentContext(context(dispatcher));
        processor.route(node.eventClass(), e -> {
            node.onEvent((InstanceCallbackEvent) e);
            processor.seen.add("node:" + node.get());
        });
        assertTrue(impl.fireChildBatch(Arrays.asList("i1").iterator(), null, false, 2));
        assertTrue(node.fireChildBatch(Arrays.asList("n1").iterator(), null, false, 1));
        dispatcher.dispatchQueuedCallbacks();
        assertEquals(Arrays.asList("node:n1", "impl:i1"), processor.seen);
    }

    @Test
    public void workRaisedByACycleRunsBeforeWorkQueuedEarlier() {
        dispatcher.queueReentrantEvent("queued-before");
        own("o", "o1");
        dispatcher.dispatchQueuedCallbacks();
        assertEquals(Arrays.asList("o1", "end:o", "queued-before"), processor.seen);
    }

    @Test
    public void workRaisedByAnItemRunsBeforeTheBatchContinues() {
        processor.onItem("a1", () -> own("x", "x1"));
        own("a", "a1", "a2");
        dispatcher.dispatchQueuedCallbacks();
        assertEquals(Arrays.asList("a1", "x1", "end:x", "a2", "end:a"), processor.seen);
    }

    @Test
    public void workRaisedByTheCompletionEventRunsBeforeLaterWork() {
        processor.onItem("end:a", () -> wake("w"));
        own("a", "a1");
        own("b", "b1");
        dispatcher.dispatchQueuedCallbacks();
        assertEquals(Arrays.asList("a1", "end:a", "w", "b1", "end:b"), processor.seen);
    }

    @Test
    public void aFrontEventRaisedInTheCycleRunsAfterTheCycleWork() {
        dispatcher.queueReentrantEvent("queued-before");
        own("o", "o1");
        dispatcher.processReentrantEvent("front");
        dispatcher.queueReentrantEvent("back");
        dispatcher.dispatchQueuedCallbacks();
        assertEquals(Arrays.asList("o1", "end:o", "front", "queued-before", "back"), processor.seen);
    }

    @Test
    public void userEventsRaisedByAnItemKeepTheirPlaces() {
        processor.onItem("a1", () -> {
            dispatcher.processReentrantEvent("front");
            dispatcher.queueReentrantEvent("back");
        });
        own("a", "a1", "a2");
        dispatcher.dispatchQueuedCallbacks();
        assertEquals(Arrays.asList("a1", "front", "a2", "end:a", "back"), processor.seen);
    }

    @Test
    public void aFrontEventSentFromMergeWorkRunsOnceThatWorkIsFinished() {
        processor.onItem("f1", () -> {
            dispatcher.processReentrantEvent("front");
            dispatcher.queueReentrantEvent("back");
        });
        own("o", "o1");
        wake("w");
        fed("f", "f1", "f2");
        dispatcher.dispatchQueuedCallbacks();
        // the fed batch and the wake are merge work; the other batch is not
        assertEquals(Arrays.asList("f1", "f2", "end:f", "w", "front", "o1", "end:o", "back"), processor.seen);
    }

    @Test
    public void aListOfFrontEventsSentFromAWakeRunsOnceTheMergeWorkIsFinished() {
        processor.onItem("w", () -> dispatcher.processReentrantEvents(Arrays.<Object>asList("x", "y")));
        wake("w");
        wake("v");
        dispatcher.dispatchQueuedCallbacks();
        assertEquals(Arrays.asList("w", "v", "x", "y"), processor.seen);
    }

    @Test
    public void aFrontEventWaitingForMergeWorkIsDiscardedWithAFailedCycle() {
        processor.onItem("f2", () -> {
            throw new IllegalStateException("cycle fails");
        });
        processor.onItem("f1", () -> dispatcher.processReentrantEvent("front"));
        fed("f", "f1", "f2");
        try {
            dispatcher.dispatchQueuedCallbacks();
            fail("the cycle's failure must reach the caller");
        } catch (IllegalStateException expected) {
            dispatcher.discardQueuedCallbacks();
        }
        processor.seen.clear();
        own("b", "b1");
        dispatcher.dispatchQueuedCallbacks();
        assertEquals(Arrays.asList("b1", "end:b"), processor.seen);
    }

    @Test
    public void itemsAreTakenWhenTheBatchIsRaised() {
        List<String> items = new ArrayList<>(Arrays.asList("a1", "a2"));
        dispatcher.fireChildBatch(items.iterator(), null, processor::item, "item", false, 0);
        items.clear();
        items.add("changed");
        dispatcher.dispatchQueuedCallbacks();
        assertEquals(Arrays.asList("a1", "a2"), processor.seen);
    }

    @Test
    public void anIteratorThatThrowsQueuesNothing() {
        Iterator<String> failing = new Iterator<String>() {
            int n;

            @Override
            public boolean hasNext() {
                return true;
            }

            @Override
            public String next() {
                if (++n == 2) {
                    throw new IllegalStateException("second item");
                }
                return "a" + n;
            }
        };
        try {
            dispatcher.fireChildBatch(failing, "end", processor::item, "item", false, 0);
            fail("the iterator's failure must reach the caller");
        } catch (IllegalStateException expected) {
            // the batch was never queued
        }
        dispatcher.dispatchQueuedCallbacks();
        assertEquals(new ArrayList<String>(), processor.seen);
    }

    @Test
    public void anEmptyBatchDeliversOnlyItsCompletionEvent() {
        own("o");
        dispatcher.dispatchQueuedCallbacks();
        assertEquals(Arrays.asList("end:o"), processor.seen);
    }

    @Test
    public void discardDropsTheCycleWork() {
        fed("f", "f1");
        wake("w");
        own("o", "o1");
        dispatcher.discardQueuedCallbacks();
        assertFalse(processor.pending);
        dispatcher.dispatchQueuedCallbacks();
        assertEquals(new ArrayList<String>(), processor.seen);
    }

    @Test
    public void aFailedItemCycleLeavesNothingForTheNextDispatch() {
        processor.onItem("a1", () -> {
            own("x", "x1");
            throw new IllegalStateException("cycle fails");
        });
        own("a", "a1", "a2");
        try {
            dispatcher.dispatchQueuedCallbacks();
            fail("the cycle's failure must reach the caller");
        } catch (IllegalStateException expected) {
            dispatcher.discardQueuedCallbacks();
        }
        processor.seen.clear();
        own("b", "b1");
        dispatcher.dispatchQueuedCallbacks();
        assertEquals(Arrays.asList("b1", "end:b"), processor.seen);
    }

    @Test
    public void raisingWorkMarksPendingAndDrainingClearsIt() {
        own("o", "o1");
        assertTrue("a batch must mark the processor pending", processor.pending);
        dispatcher.dispatchQueuedCallbacks();
        assertFalse(processor.pending);
        wake("w");
        assertTrue("a wake must mark the processor pending", processor.pending);
        dispatcher.dispatchQueuedCallbacks();
        assertFalse(processor.pending);
        fed("f", "f1");
        assertTrue("a fed batch must mark the processor pending", processor.pending);
    }

    // ---------------- the two built-in callbacks

    @Test
    public void callBackNodeDeliversBatchItemsApartFromItsQueuedPayloads() {
        CallBackNode<String> node = new CallBackNode<>(new InstanceCallbackEvent.InstanceCallbackEvent_0());
        node.currentContext(context(dispatcher));
        processor.route(node.eventClass(), e -> {
            node.onEvent((InstanceCallbackEvent) e);
            processor.seen.add("node:" + node.get());
        });
        node.fireCallback("queued");
        assertTrue(node.fireChildBatch(Arrays.asList("i1", "i2").iterator(), "end", false, 0));
        assertTrue(node.fireChildWake());
        dispatcher.dispatchQueuedCallbacks();
        // the cycle's wake, then its batch, then the callback queued before them, each with its own payload
        assertEquals(Arrays.asList("node:null", "node:i1", "node:i2", "end", "node:queued"), processor.seen);
    }

    @Test
    public void callBackNodeDiscardsAnUndeliveredBatchItem() {
        CallBackNode<String> node = new CallBackNode<>(new InstanceCallbackEvent.InstanceCallbackEvent_0());
        node.currentContext(context(dispatcher));
        processor.route(node.eventClass(), e -> {
            node.onEvent((InstanceCallbackEvent) e);
            processor.seen.add("node:" + node.get());
        });
        node.fireChildBatch(Arrays.asList("i1").iterator(), null, false, 0);
        dispatcher.discardQueuedCallbacks();
        node.fireCallback("after");
        dispatcher.dispatchQueuedCallbacks();
        assertEquals(Arrays.asList("node:after"), processor.seen);
    }

    @Test
    public void callbackImplDeliversBatchItemsWithItsId() {
        CallbackImpl<String, CallbackEvent<?>> impl = new CallbackImpl<>(7, dispatcher);
        processor.route(CallbackEvent.class, e -> {
            CallbackEvent<?> event = (CallbackEvent<?>) e;
            impl.onEvent(event);
            processor.seen.add(event.getFilterId() + ":" + impl.get());
        });
        assertTrue(impl.fireChildBatch(Arrays.asList("i1", "i2").iterator(), "end", true, 0));
        assertTrue(impl.fireChildWake());
        dispatcher.dispatchQueuedCallbacks();
        assertEquals(Arrays.asList("7:i1", "7:i2", "end", "7:null"), processor.seen);
    }

    @Test
    public void callBackNodeQueuesOneWakeForEveryWake() {
        CallBackNode<String> node = new CallBackNode<>(new InstanceCallbackEvent.InstanceCallbackEvent_0());
        node.currentContext(context(dispatcher));
        List<BooleanSupplier> running = new ArrayList<>();
        processor.route(node.eventClass(), e -> {
            running.add(dispatcher.myStack.peekFirst());
            node.onEvent((InstanceCallbackEvent) e);
            processor.seen.add("node:" + node.get());
        });
        assertTrue(node.fireChildWake());
        assertTrue(node.fireChildWake());
        dispatcher.dispatchQueuedCallbacks();
        assertTrue(node.fireChildWake());
        dispatcher.dispatchQueuedCallbacks();
        // queued twice at once, the one wake still runs two cycles
        assertEquals(Arrays.asList("node:null", "node:null", "node:null"), processor.seen);
        assertSame(running.get(0), running.get(1));
        assertSame(running.get(0), running.get(2));
    }

    @Test
    public void callbackImplReusesOneEventAndWake() {
        CallbackImpl<String, CallbackEvent<?>> impl = new CallbackImpl<>(7, dispatcher);
        List<Object> events = new ArrayList<>();
        List<BooleanSupplier> running = new ArrayList<>();
        processor.route(CallbackEvent.class, e -> {
            events.add(e);
            running.add(dispatcher.myStack.peekFirst());
            impl.onEvent((CallbackEvent<?>) e);
            processor.seen.add(((CallbackEvent<?>) e).getFilterId() + ":" + impl.get());
        });
        assertTrue(impl.fireChildBatch(Arrays.asList("i1").iterator(), null, false, 0));
        assertTrue(impl.fireChildWake());
        assertTrue(impl.fireChildWake());
        dispatcher.dispatchQueuedCallbacks();
        assertTrue(impl.fireChildBatch(Arrays.asList("j1", "j2").iterator(), null, false, 0));
        dispatcher.dispatchQueuedCallbacks();
        assertEquals(Arrays.asList("7:null", "7:null", "7:i1", "7:j1", "7:j2"), processor.seen);
        for (Object event : events) {
            assertSame(events.get(0), event);
        }
        assertSame(running.get(0), running.get(1));
    }

    @Test
    public void bothCallbacksDeclineAnotherDispatcher() {
        List<String> calls = new ArrayList<>();
        CallbackDispatcher other = (CallbackDispatcher) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{CallbackDispatcher.class}, (p, m, a) -> {
                    calls.add(m.getName());
                    return null;
                });
        CallbackImpl<String, CallbackEvent<?>> impl = new CallbackImpl<>(3, other);
        assertFalse(impl.fireChildBatch(Arrays.asList("i1").iterator(), null, false, 0));
        assertFalse(impl.fireChildWake());
        CallBackNode<String> node = new CallBackNode<>(new InstanceCallbackEvent.InstanceCallbackEvent_0());
        node.currentContext(context(other));
        Iterator<String> items = Arrays.asList("i1").iterator();
        assertFalse(node.fireChildBatch(items, null, false, 0));
        assertFalse(node.fireChildWake());
        assertTrue("nothing may be taken from the items", items.hasNext());
        assertEquals("nothing may be queued", new ArrayList<String>(), calls);
    }

    // ---------------- helpers

    private void own(String name, String... items) {
        dispatcher.fireChildBatch(Arrays.asList(items).iterator(), "end:" + name, processor::item, "item", false, 0);
    }

    private void fed(String name, String... items) {
        dispatcher.fireChildBatch(Arrays.asList(items).iterator(), "end:" + name, processor::item, "item", true, 0);
    }

    private void ownAt(String name, int declaredOrder, String... items) {
        dispatcher.fireChildBatch(Arrays.asList(items).iterator(), "end:" + name, processor::item, "item", false,
                declaredOrder);
    }

    private void fedAt(String name, int declaredOrder, String... items) {
        dispatcher.fireChildBatch(Arrays.asList(items).iterator(), "end:" + name, processor::item, "item", true,
                declaredOrder);
    }

    private void wake(String name) {
        dispatcher.fireChildWake(item -> processor.item(name), "item");
    }

    private static DataFlowContext context(EventDispatcher eventDispatcher) {
        return (DataFlowContext) Proxy.newProxyInstance(CallbackDispatcherCycleWorkTest.class.getClassLoader(),
                new Class<?>[]{DataFlowContext.class}, (p, m, a) -> {
                    if (m.getName().equals("getEventDispatcher")) {
                        return eventDispatcher;
                    }
                    throw new UnsupportedOperationException(m.getName());
                });
    }

    /**
     * Records each cycle: an item cycle records the item handed to it, any other event records itself. A script can
     * run inside the cycle of a given item or event, as a node of the graph would.
     */
    private static final class ScriptedProcessor implements InternalEventProcessor {
        final List<String> seen = new ArrayList<>();
        private final Map<String, Runnable> scripts = new HashMap<>();
        private final Map<Class<?>, Consumer<Object>> routes = new HashMap<>();
        private String pendingItem;
        boolean pending;

        void item(Object item) {
            pendingItem = String.valueOf(item);
        }

        void onItem(String item, Runnable script) {
            scripts.put(item, script);
        }

        void route(Class<?> eventClass, Consumer<Object> handler) {
            routes.put(eventClass, handler);
        }

        @Override
        public void onEventInternal(Object event) {
            String recorded;
            Consumer<Object> route = routes.get(event.getClass());
            if (route != null) {
                route.accept(event);
                return;
            }
            if ("item".equals(event)) {
                recorded = pendingItem;
                pendingItem = null;
            } else {
                recorded = String.valueOf(event);
            }
            seen.add(recorded);
            Runnable script = scripts.remove(recorded);
            if (script != null) {
                script.run();
            }
        }

        @Override
        public void callbacksPending(boolean p) {
            pending = p;
        }

        @Override
        public void onEvent(Object event) {
            onEventInternal(event);
        }

        @Override
        public void bufferEvent(Object event) {/*NoOp*/}

        @Override
        public boolean isDirty(Object node) {
            return false;
        }

        @Override
        public BooleanSupplier dirtySupplier(Object node) {
            return () -> false;
        }

        @Override
        public void setDirty(Object node, boolean dirtyFlag) {/*NoOp*/}

        @Override
        public <T> T getNodeById(String id) {
            return null;
        }
    }
}
