/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.function;

import com.telamin.fluxtion.runtime.callback.CallBackNode;
import com.telamin.fluxtion.runtime.callback.Callback;
import com.telamin.fluxtion.runtime.callback.CallbackDispatcherImpl;
import com.telamin.fluxtion.runtime.callback.CallbackEvent;
import com.telamin.fluxtion.runtime.callback.CallbackImpl;
import com.telamin.fluxtion.runtime.callback.InstanceCallbackEvent;
import com.telamin.fluxtion.runtime.callback.InternalEventProcessor;
import com.telamin.fluxtion.runtime.context.DataFlowContext;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static org.junit.Assert.assertEquals;

/**
 * A merge publishes every value its inputs deliver, in the order the inputs were given, one value per cycle: the
 * first in the cycle of the event, the others in wake cycles straight after it. Run with the dispatcher and each
 * built-in callback as the merge's wake callback; the processor here is wired by hand, as the generator would wire
 * it: the event updates its inputs in the merge, then the merge's trigger runs, and a published value goes to the
 * merge's child.
 */
@RunWith(Parameterized.class)
public class MergeFlowFunctionUnionTest {

    @Parameterized.Parameters(name = "{0}")
    public static Collection<Object[]> routes() {
        return Arrays.asList(new Object[][]{{"CallBackNode"}, {"CallbackImpl"}});
    }

    private final boolean nodeRoute;
    private CallbackDispatcherImpl dispatcher;
    private Processor processor;
    private int callbacks;
    private final Source a = new Source("a");
    private final Source b = new Source("b");
    private final Source c = new Source("c");
    private final Source d = new Source("d");
    private final Source e = new Source("e");

    public MergeFlowFunctionUnionTest(String route) {
        nodeRoute = route.equals("CallBackNode");
    }

    @Before
    public void setUp() {
        dispatcher = new CallbackDispatcherImpl();
        processor = new Processor();
        dispatcher.setEventProcessor(processor);
    }

    @Test
    public void everyInputThatFiresIsPublishedInInputOrder() {
        MergeFlowFunction<String, ?, ?> merge = merge(a, b, c);
        processor.event(1, merge, a, b, c);
        processor.event(2, merge, a, b, c);
        assertEquals(Arrays.asList("a1", "b1", "c1", "|", "a2", "b2", "c2", "|"), processor.seen);
    }

    @Test
    public void onlyTheInputsThatFireArePublished() {
        MergeFlowFunction<String, ?, ?> merge = merge(a, b, c);
        processor.event(1, merge, b, c);
        processor.event(2, merge, a, c);
        processor.event(3, merge, b);
        assertEquals(Arrays.asList("b1", "c1", "|", "a2", "c2", "|", "b3", "|"), processor.seen);
    }

    @Test
    public void inputOrderWinsOverTheOrderTheInputsUpdate() {
        MergeFlowFunction<String, ?, ?> merge = merge(a, b, c);
        processor.event(1, merge, c, a, b);
        assertEquals(Arrays.asList("a1", "b1", "c1", "|"), processor.seen);
    }

    @Test
    public void nestedMergesPublishInDeclaredOrder() {
        // a.merge(b.merge(c)): the inner merge's waiting value queues behind its first value in the outer merge
        MergeFlowFunction<String, ?, ?> inner = merge(b, c);
        MergeFlowFunction<String, ?, ?> outer = merge(a, inner);
        processor.child(inner, () -> processor.update(outer, inner));
        processor.afterWake(inner, () -> processor.runCycleOnly(outer));
        processor.event(1, Arrays.asList(inner, outer), a, b, c);
        assertEquals(Arrays.asList("a1", "b1", "c1", "|"), processor.seen);
    }

    @Test
    public void aMergeTwoLevelsDownPublishesBeforeALaterInputOfTheOuterMerge() {
        // a.merge(b.merge(c).merge(d), e): after the hold-back wake of the outer merge, its remaining value e waits for
        // the wake of the merge that still holds d
        MergeFlowFunction<String, ?, ?> innermost = merge(b, c);
        MergeFlowFunction<String, ?, ?> inner = merge(innermost, d);
        MergeFlowFunction<String, ?, ?> outer = merge(a, inner, e);
        processor.child(innermost, () -> processor.update(inner, innermost));
        processor.child(inner, () -> processor.update(outer, inner));
        processor.afterWake(innermost, () -> {
            processor.runCycleOnly(inner);
            processor.runCycleOnly(outer);
        });
        processor.afterWake(inner, () -> processor.runCycleOnly(outer));
        processor.event(1, Arrays.asList(innermost, inner, outer), a, b, c, d, e);
        processor.event(2, Arrays.asList(innermost, inner, outer), a, b, c, d, e);
        assertEquals(Arrays.asList("a1", "b1", "c1", "d1", "e1", "|", "a2", "b2", "c2", "d2", "e2", "|"),
                processor.seen);
    }

    @Test
    public void anInputListedTwicePublishesOncePerUpdate() {
        MergeFlowFunction<String, ?, ?> merge = merge(a, a);
        processor.event(1, merge, a);
        assertEquals(Arrays.asList("a1", "|"), processor.seen);
    }

    @Test
    public void aSecondUpdateOfAnInputInOneCycleReplacesItsValue() {
        MergeFlowFunction<String, ?, ?> merge = merge(a, b);
        a.value = "a1";
        processor.update(merge, a);
        a.value = "a2";
        processor.update(merge, a);
        b.value = "b2";
        processor.update(merge, b);
        processor.runCycle(merge);
        assertEquals(Arrays.asList("a2", "b2", "|"), processor.seen);
    }

    @Test
    public void aNullUpdateAddsNothing() {
        MergeFlowFunction<String, ?, ?> merge = merge(a, b);
        a.value = null;
        processor.update(merge, a);
        b.value = "b1";
        processor.update(merge, b);
        processor.runCycle(merge);
        a.value = null;
        processor.update(merge, a);
        processor.runCycle(merge);
        assertEquals(Arrays.asList("b1", "|", "|"), processor.seen);
    }

    @Test
    public void aValueArrivingWhileOthersWaitTakesItsPlaceInItsInput() {
        // the event's cycle publishes a1 and leaves b1 waiting; a batch fed by a merge runs before the wake, and its
        // cycle delivers b2 and a3: a3 is first in input order, then b's values in the order they arrived
        MergeFlowFunction<String, ?, ?> merge = merge(a, b);
        a.value = "a1";
        b.value = "b1";
        processor.update(merge, a);
        processor.update(merge, b);
        processor.runCycleOnly(merge);
        dispatcher.fireChildBatch(Collections.singletonList("x").iterator(), null, x -> {
        }, "later", true, 0);
        processor.onCycle("later", () -> {
            b.value = "b2";
            processor.update(merge, b);
            a.value = "a3";
            processor.update(merge, a);
            processor.runCycleOnly(merge);
        });
        dispatcher.dispatchQueuedCallbacks();
        processor.seen.add("|");
        assertEquals(Arrays.asList("a1", "a3", "b1", "b2", "|"), processor.seen);
    }

    @Test
    public void aFailedCycleLeavesNoWaitingValue() {
        MergeFlowFunction<String, ?, ?> merge = merge(a, b);
        processor.failOn("a1");
        processor.event(1, merge, a, b);
        processor.event(2, merge, a);
        assertEquals(Arrays.asList("!", "a2", "|"), processor.seen);
    }

    @Test
    public void aFailedWakeCycleLeavesNoWaitingValue() {
        MergeFlowFunction<String, ?, ?> merge = merge(a, b, c);
        processor.failOn("b1");
        processor.event(1, merge, a, b, c);
        processor.event(2, merge, c);
        assertEquals(Arrays.asList("a1", "!", "c2", "|"), processor.seen);
    }

    @Test
    public void aProcessorGeneratedWithoutTheWakeKeepsTheLastValue() {
        MergeFlowFunction<String, ?, ?> merge = new MergeFlowFunction<>(Arrays.asList(a, b));
        processor.event(1, merge, a, b);
        processor.event(2, merge, a);
        assertEquals(Arrays.asList("b1", "|", "a2", "|"), processor.seen);
    }

    @Test
    public void aCallbackThatCannotOrderTheWakeStillPublishesEveryValue() {
        MergeFlowFunction<String, ?, ?> merge = new MergeFlowFunction<>(Arrays.asList(a, b, c));
        merge.dirtyStateMonitor = dispatcher;
        List<String> fired = new ArrayList<>();
        merge.wakeCallback = plainCallback(fired);
        processor.event(1, merge, a, b, c);
        while (!fired.isEmpty()) {
            fired.remove(0);
            merge.wakeReceived(merge.wakeCallback);
            processor.runCycleOnly(merge);
        }
        assertEquals(Arrays.asList("a1", "|", "b1", "c1"), processor.seen);
    }

    // ---------------- wiring

    @SafeVarargs
    private final MergeFlowFunction<String, ?, ?> merge(FlowFunction<String>... inputs) {
        MergeFlowFunction<String, ?, ?> merge = new MergeFlowFunction<>(new ArrayList<>(Arrays.asList(inputs)));
        merge.dirtyStateMonitor = dispatcher;
        callbacks++;
        if (nodeRoute) {
            CallBackNode<Object> node = new CallBackNode<>(callbacks == 1 ? new InstanceCallbackEvent.InstanceCallbackEvent_0()
                    : callbacks == 2 ? new InstanceCallbackEvent.InstanceCallbackEvent_1()
                    : new InstanceCallbackEvent.InstanceCallbackEvent_2());
            node.currentContext(context());
            merge.wakeCallback = node;
            processor.route(node.eventClass(), e -> {
                node.onEvent((InstanceCallbackEvent) e);
                merge.wakeReceived(node);
                processor.runCycleOnly(merge);
                processor.afterWake(merge);
            });
        } else {
            int id = callbacks;
            CallbackImpl<Object, CallbackEvent<?>> impl = new CallbackImpl<>(id, dispatcher);
            merge.wakeCallback = impl;
            processor.callbackRoute(id, e -> {
                impl.onEvent(e);
                merge.wakeReceived(impl);
                processor.runCycleOnly(merge);
                processor.afterWake(merge);
            });
        }
        return merge;
    }

    private DataFlowContext context() {
        return (DataFlowContext) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{DataFlowContext.class},
                (p, m, args) -> {
                    if (m.getName().equals("getEventDispatcher")) {
                        return dispatcher;
                    }
                    throw new UnsupportedOperationException(m.getName());
                });
    }

    @SuppressWarnings("unchecked")
    private static Callback<Object> plainCallback(List<String> fired) {
        return (Callback<Object>) Proxy.newProxyInstance(MergeFlowFunctionUnionTest.class.getClassLoader(),
                new Class<?>[]{Callback.class}, (p, m, args) -> {
                    if (m.getName().equals("fireCallback")) {
                        fired.add("wake");
                        return null;
                    }
                    throw new UnsupportedOperationException(m.getName());
                });
    }

    static final class Source implements FlowFunction<String> {
        final String name;
        String value;

        Source(String name) {
            this.name = name;
        }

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

        @Override
        public String toString() {
            return name;
        }
    }

    /** Runs cycles as a generated processor does, recording what the merges publish to the sink. */
    private final class Processor implements InternalEventProcessor {
        final List<String> seen = new ArrayList<>();
        private final Map<Class<?>, Consumer<Object>> routes = new HashMap<>();
        private final Map<Integer, Consumer<CallbackEvent>> callbackRoutes = new HashMap<>();
        private final Map<Object, Runnable> children = new LinkedHashMap<>();
        private final Map<Object, Runnable> cycleScripts = new HashMap<>();
        private final Map<Object, Runnable> afterWake = new HashMap<>();
        private String failOn;

        void route(Class<?> eventClass, Consumer<Object> handler) {
            routes.put(eventClass, handler);
        }

        void callbackRoute(int id, Consumer<CallbackEvent> handler) {
            callbackRoutes.put(id, handler);
        }

        void child(Object merge, Runnable child) {
            children.put(merge, child);
        }

        /** Run in a wake cycle of {@code merge} after its trigger: the triggers of the nodes below it. */
        void afterWake(Object merge, Runnable downstream) {
            afterWake.put(merge, downstream);
        }

        void afterWake(Object merge) {
            Runnable downstream = afterWake.get(merge);
            if (downstream != null) {
                downstream.run();
            }
        }

        void onCycle(Object event, Runnable script) {
            cycleScripts.put(event, script);
        }

        void failOn(String value) {
            failOn = value;
        }

        void update(MergeFlowFunction<String, ?, ?> merge, FlowFunction<String> input) {
            merge.inputStreamUpdated(input);
        }

        /** The merge's trigger; a published value goes to its child, or to the sink. */
        void runCycleOnly(MergeFlowFunction<String, ?, ?> merge) {
            if (merge.publishMerge()) {
                Runnable child = children.get(merge);
                if (child != null) {
                    child.run();
                } else {
                    String value = merge.get();
                    if (value.equals(failOn)) {
                        failOn = null;
                        throw new IllegalStateException("sink fails on " + value);
                    }
                    seen.add(value);
                }
            }
        }

        /** The end of an event: the merge's trigger, then the queued callbacks; a failure discards the queue. */
        void runCycle(MergeFlowFunction<String, ?, ?> merge) {
            event(() -> runCycleOnly(merge));
        }

        void event(int n, MergeFlowFunction<String, ?, ?> merge, Source... firing) {
            event(n, Collections.singletonList(merge), firing);
        }

        /** Event {@code n}: each firing source takes the value name+n and updates the first merge that lists it. */
        void event(int n, List<MergeFlowFunction<String, ?, ?>> merges, Source... firing) {
            event(() -> {
                for (Source s : firing) {
                    s.value = s.name + n;
                    for (MergeFlowFunction<String, ?, ?> m : merges) {
                        if (lists(m, s)) {
                            update(m, s);
                            break;
                        }
                    }
                }
                for (MergeFlowFunction<String, ?, ?> m : merges) {
                    runCycleOnly(m);
                }
            });
        }

        private boolean lists(MergeFlowFunction<String, ?, ?> merge, Source s) {
            try {
                java.lang.reflect.Field f = MergeFlowFunction.class.getDeclaredField("mergeList");
                f.setAccessible(true);
                for (Object o : (List<?>) f.get(merge)) {
                    if (o == s) {
                        return true;
                    }
                }
                return false;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        private void event(Runnable cycle) {
            try {
                cycle.run();
                dispatcher.dispatchQueuedCallbacks();
            } catch (RuntimeException e) {
                seen.add("!");
                dispatcher.discardQueuedCallbacks();
                return;
            }
            seen.add("|");
        }

        @Override
        public void onEventInternal(Object event) {
            Runnable script = cycleScripts.remove(event);
            if (script != null) {
                script.run();
            } else if (event instanceof CallbackEvent) {
                CallbackEvent<?> callbackEvent = (CallbackEvent<?>) event;
                callbackRoutes.get(callbackEvent.getFilterId()).accept(callbackEvent);
            } else {
                routes.get(event.getClass()).accept(event);
            }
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
