/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.function;

import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.callback.CallBackNode;
import com.telamin.fluxtion.runtime.callback.Callback;
import com.telamin.fluxtion.runtime.callback.CallbackDispatcherImpl;
import com.telamin.fluxtion.runtime.callback.CallbackEvent;
import com.telamin.fluxtion.runtime.callback.CallbackImpl;
import com.telamin.fluxtion.runtime.callback.InstanceCallbackEvent;
import com.telamin.fluxtion.runtime.callback.InternalEventProcessor;
import com.telamin.fluxtion.runtime.context.DataFlowContext;
import com.telamin.fluxtion.runtime.event.Signal;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.node.BaseNode;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableFunction;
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
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

/**
 * A flat map hands its items to the dispatcher as one batch, taken when it runs, with its end marker straight after
 * its own items. Run on both built-in callbacks: {@link CallBackNode} (normally injected) and {@link CallbackImpl}
 * (the fallback). The processor here is wired by hand: an input update runs the flat map, each callback cycle
 * publishes the flat map's value to its child, and a marker reaches the processor as a {@link Signal}.
 */
@RunWith(Parameterized.class)
public class FlatMapBatchOrderTest {

    @Parameterized.Parameters(name = "{0}")
    public static Collection<Object[]> routes() {
        return Arrays.asList(new Object[][]{{"CallBackNode"}, {"CallbackImpl"}});
    }

    private final boolean nodeRoute;
    private CallbackDispatcherImpl dispatcher;
    private Processor processor;
    private int nextCallbackId;

    public FlatMapBatchOrderTest(String route) {
        nodeRoute = route.equals("CallBackNode");
    }

    @Before
    public void setUp() {
        dispatcher = new CallbackDispatcherImpl();
        processor = new Processor();
        dispatcher.setEventProcessor(processor);
        nextCallbackId = 0;
    }

    // ---------------- nested flat maps: each inner marker straight after its own items

    @Test
    public void nestedMarkersFollowTheirOwnItems() {
        Graph g = nested(FlatMapBatchOrderTest::lists);
        g.event(Arrays.asList(Arrays.asList(1, 2), Collections.singletonList(3)));
        assertEquals(Arrays.asList("1", "2", "|inner", "3", "|inner", "|outer"), processor.seen);
    }

    @Test
    public void nestedMarkersWithAnEmptyInnerBatch() {
        Graph g = nested(FlatMapBatchOrderTest::lists);
        g.event(Arrays.asList(Collections.singletonList(1), Collections.<Integer>emptyList(), Collections.singletonList(2)));
        assertEquals(Arrays.asList("1", "|inner", "|inner", "2", "|inner", "|outer"), processor.seen);
    }

    @Test
    public void nestedMarkersFromAnIteratorFlatMap() {
        Source<List<List<Integer>>> source = new Source<>();
        FlatMapIteratorFlowFunction<List<List<Integer>>, List<Integer>, Source<List<List<Integer>>>> outer =
                new FlatMapIteratorFlowFunction<>(source, FlatMapBatchOrderTest::listIterator);
        outer.setFlatMapCompleteSignal("outer");
        FlatMapIteratorFlowFunction<List<Integer>, Integer, FlowFunction<List<Integer>>> inner =
                new FlatMapIteratorFlowFunction<>(outer, FlatMapBatchOrderTest::intIterator);
        inner.setFlatMapCompleteSignal("inner");
        wire(outer, outer.callback = callback(), () -> outer.callbackReceived(), () -> inner.inputUpdatedAndFlatMap(outer));
        wire(inner, inner.callback = callback(), () -> inner.callbackReceived(), () -> processor.seen.add(String.valueOf(inner.get())));
        source.value = Arrays.asList(Arrays.asList(1, 2), Collections.singletonList(3));
        processor.cycle(() -> outer.inputUpdatedAndFlatMap(source));
        assertEquals(Arrays.asList("1", "2", "|inner", "3", "|inner", "|outer"), processor.seen);
    }

    @Test
    public void nestedMarkersFromAnArrayFlatMap() {
        Source<Integer[][]> source = new Source<>();
        FlatMapArrayFlowFunction<Integer[][], Integer[], Source<Integer[][]>> outer =
                new FlatMapArrayFlowFunction<>(source, FlatMapBatchOrderTest::rows);
        outer.setFlatMapCompleteSignal("outer");
        FlatMapArrayFlowFunction<Integer[], Integer, FlowFunction<Integer[]>> inner =
                new FlatMapArrayFlowFunction<>(outer, FlatMapBatchOrderTest::row);
        inner.setFlatMapCompleteSignal("inner");
        wire(outer, outer.callback = callback(), () -> outer.callbackReceived(), () -> inner.inputUpdatedAndFlatMap(outer));
        wire(inner, inner.callback = callback(), () -> inner.callbackReceived(), () -> processor.seen.add(String.valueOf(inner.get())));
        source.value = new Integer[][]{{1, 2}, {3}};
        processor.cycle(() -> outer.inputUpdatedAndFlatMap(source));
        assertEquals(Arrays.asList("1", "2", "|inner", "3", "|inner", "|outer"), processor.seen);
    }

    // ---------------- one flat map

    @Test
    public void anEmptyBatchPublishesOnlyItsMarker() {
        Graph g = single(FlatMapBatchOrderTest::itemsOf2, "F");
        g.event(1);
        assertEquals(Collections.singletonList("|F"), processor.seen);
    }

    @Test
    public void aReusedListDoesNotChangeABatchAlreadyTaken() {
        Graph g = single(FlatMapBatchOrderTest::reused, null);
        // item 10 re-enters the flat map, at the front of the queue, with input 2
        processor.onItem("10", () -> dispatcher.processReentrantEvent(2));
        processor.route(Integer.class, e -> g.input((Integer) e));
        g.event(1);
        assertEquals(Arrays.asList("10", "20", "21", "11"), processor.seen);
    }

    @Test
    public void anIteratorThatThrowsPublishesNothing() {
        Source<Integer> source = new Source<>();
        FlatMapIteratorFlowFunction<Integer, Integer, Source<Integer>> flatMap =
                new FlatMapIteratorFlowFunction<>(source, FlatMapBatchOrderTest::failOnSecond);
        flatMap.setFlatMapCompleteSignal("F");
        wire(flatMap, flatMap.callback = callback(), () -> flatMap.callbackReceived(),
                () -> processor.seen.add(String.valueOf(flatMap.get())));
        source.value = 1;
        processor.cycle(() -> flatMap.inputUpdatedAndFlatMap(source));
        source.value = 2;
        processor.cycle(() -> flatMap.inputUpdatedAndFlatMap(source));
        assertEquals(Arrays.asList("!", "21", "22", "|F"), processor.seen);
    }

    @Test
    public void fedByMergeIsUnsetUnlessTheBuilderSetsIt() {
        Source<Integer> source = new Source<>();
        assertNull(new FlatMapFlowFunction<>(source, FlatMapBatchOrderTest::one).getFedByMerge());
        assertNull(new FlatMapIteratorFlowFunction<>(source, FlatMapBatchOrderTest::intIterator1).getFedByMerge());
        assertNull(new FlatMapArrayFlowFunction<>(source, FlatMapBatchOrderTest::pair).getFedByMerge());
    }

    @Test
    public void aBatchFedByAMergeRunsBeforeOtherBatchesOfTheCycle() {
        Source<Integer> source = new Source<>();
        FlatMapFlowFunction<Integer, Integer, Source<Integer>> own = new FlatMapFlowFunction<>(source, FlatMapBatchOrderTest::one);
        own.setFlatMapCompleteSignal("own");
        FlatMapArrayFlowFunction<Integer, Integer, Source<Integer>> fed = new FlatMapArrayFlowFunction<>(source, FlatMapBatchOrderTest::pair);
        fed.setFlatMapCompleteSignal("fed");
        fed.setFedByMerge(Boolean.TRUE);
        wire(own, own.callback = callback(), () -> own.callbackReceived(), () -> processor.seen.add("own" + own.get()));
        wire(fed, fed.callback = callback(), () -> fed.callbackReceived(), () -> processor.seen.add("fed" + fed.get()));
        source.value = 1;
        processor.cycle(() -> {
            own.inputUpdatedAndFlatMap(source);
            fed.inputUpdatedAndFlatMap(source);
        });
        assertEquals(Arrays.asList("fed11", "fed12", "|fed", "own11", "|own"), processor.seen);
    }

    // ---------------- graphs

    private Graph nested(SerializableFunction<List<List<Integer>>, Iterable<List<Integer>>> outerFunction) {
        Source<List<List<Integer>>> source = new Source<>();
        FlatMapFlowFunction<List<List<Integer>>, List<Integer>, Source<List<List<Integer>>>> outer =
                new FlatMapFlowFunction<>(source, outerFunction);
        outer.setFlatMapCompleteSignal("outer");
        FlatMapFlowFunction<List<Integer>, Integer, FlowFunction<List<Integer>>> inner =
                new FlatMapFlowFunction<>(outer, FlatMapBatchOrderTest::itemsOf);
        inner.setFlatMapCompleteSignal("inner");
        wire(outer, outer.callback = callback(), () -> outer.callbackReceived(), () -> inner.inputUpdatedAndFlatMap(outer));
        wire(inner, inner.callback = callback(), () -> inner.callbackReceived(), () -> processor.seen.add(String.valueOf(inner.get())));
        return new Graph() {
            @Override
            void input(Object value) {
                @SuppressWarnings("unchecked") List<List<Integer>> v = (List<List<Integer>>) value;
                source.value = v;
                outer.inputUpdatedAndFlatMap(source);
            }
        };
    }

    private Graph single(SerializableFunction<Integer, Iterable<Integer>> function, String marker) {
        Source<Integer> source = new Source<>();
        FlatMapFlowFunction<Integer, Integer, Source<Integer>> flatMap = new FlatMapFlowFunction<>(source, function);
        flatMap.setFlatMapCompleteSignal(marker);
        wire(flatMap, flatMap.callback = callback(), () -> flatMap.callbackReceived(),
                () -> processor.seen.add(String.valueOf(flatMap.get())));
        return new Graph() {
            @Override
            void input(Object value) {
                source.value = (Integer) value;
                flatMap.inputUpdatedAndFlatMap(source);
            }
        };
    }

    private abstract class Graph {
        abstract void input(Object value);

        void event(Object value) {
            processor.cycle(() -> input(value));
        }
    }

    @SuppressWarnings("unchecked")
    private <R> Callback<R> callback() {
        if (nodeRoute) {
            InstanceCallbackEvent event = nextCallbackId++ == 0
                    ? new InstanceCallbackEvent.InstanceCallbackEvent_0() : new InstanceCallbackEvent.InstanceCallbackEvent_1();
            CallBackNode<R> node = new CallBackNode<>(event);
            node.currentContext(context());
            return node;
        }
        return new CallbackImpl<>(++nextCallbackId, dispatcher);
    }

    /** One callback cycle of {@code flatMap}: the callback's event handler, the flat map's trigger, then its child. */
    private void wire(BaseNode flatMap, Callback<?> callback, Runnable trigger, Runnable child) {
        flatMap.currentContext(context());
        if (callback instanceof CallBackNode) {
            CallBackNode<?> node = (CallBackNode<?>) callback;
            processor.route(node.eventClass(), e -> {
                node.onEvent((InstanceCallbackEvent) e);
                trigger.run();
                child.run();
            });
        } else {
            CallbackImpl<?, ?> impl = (CallbackImpl<?, ?>) callback;
            int id = nextCallbackId;
            processor.callbackRoute(id, e -> {
                impl.onEvent(e);
                trigger.run();
                child.run();
            });
        }
    }

    /** The context a generated processor gives its nodes: the dispatcher, and the processor as the parent data flow. */
    private DataFlowContext context() {
        DataFlow parent = (DataFlow) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{DataFlow.class},
                (p, m, a) -> {
                    if (m.getName().equals("publishSignal") && a != null && a.length == 2) {
                        // an event published from inside a cycle is queued behind the work already queued
                        dispatcher.queueReentrantEvent(new Signal<>((String) a[0], a[1]));
                        return null;
                    }
                    throw new UnsupportedOperationException(m.getName());
                });
        return (DataFlowContext) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{DataFlowContext.class},
                (p, m, a) -> {
                    switch (m.getName()) {
                        case "getEventDispatcher":
                            return dispatcher;
                        case "getParentDataFlow":
                            return parent;
                        default:
                            throw new UnsupportedOperationException(m.getName());
                    }
                });
    }

    // ---------------- functions

    public static Iterable<List<Integer>> lists(List<List<Integer>> in) {
        return in;
    }

    public static Iterable<Integer> itemsOf(List<Integer> in) {
        return in;
    }

    public static Iterable<Integer> one(Integer in) {
        return Arrays.asList(10 * in + 1);
    }

    private static final List<Integer> SHARED = new ArrayList<>();

    /** Returns the same list every time, refilled with 10i and 10i+1. */
    public static Iterable<Integer> reused(Integer in) {
        SHARED.clear();
        SHARED.add(10 * in);
        SHARED.add(10 * in + 1);
        return SHARED;
    }

    public static Iterable<Integer> itemsOf2(Integer in) {
        return Collections.emptyList();
    }

    public static Iterator<List<Integer>> listIterator(List<List<Integer>> in) {
        return in.iterator();
    }

    public static Iterator<Integer> intIterator(List<Integer> in) {
        return in.iterator();
    }

    public static Iterator<Integer> intIterator1(Integer in) {
        return Collections.singletonList(in).iterator();
    }

    public static Integer[][] rows(Integer[][] in) {
        return in;
    }

    public static Integer[] row(Integer[] in) {
        return in;
    }

    public static Integer[] pair(Integer in) {
        return new Integer[]{10 * in + 1, 10 * in + 2};
    }

    /** Items 10i+1, 10i+2, ... but the second call to next() throws on odd inputs. */
    public static Iterator<Integer> failOnSecond(Integer in) {
        return new Iterator<Integer>() {
            int n;

            @Override
            public boolean hasNext() {
                return n < 2;
            }

            @Override
            public Integer next() {
                n++;
                if (n == 2 && in % 2 == 1) {
                    throw new IllegalStateException("next() #2");
                }
                return 10 * in + n;
            }
        };
    }

    // ---------------- the hand-wired processor

    static final class Source<T> implements FlowFunction<T> {
        T value;

        @Override
        public T get() {
            return value;
        }

        @Override
        public void parallel() {
        }

        @Override
        public boolean parallelCandidate() {
            return false;
        }

        public boolean hasChanged() {
            return true;
        }
    }

    private final class Processor implements InternalEventProcessor {
        final List<String> seen = new ArrayList<>();
        private final Map<Class<?>, Consumer<Object>> routes = new HashMap<>();
        private final Map<Integer, Consumer<CallbackEvent>> callbackRoutes = new HashMap<>();
        private final Map<String, Runnable> scripts = new HashMap<>();

        void route(Class<?> eventClass, Consumer<Object> handler) {
            routes.put(eventClass, handler);
        }

        void callbackRoute(int id, Consumer<CallbackEvent> handler) {
            callbackRoutes.put(id, handler);
        }

        void onItem(String item, Runnable script) {
            scripts.put(item, script);
        }

        /** One event: the cycle, then the queue, as a processor does; a failed cycle discards its queued work. */
        void cycle(Runnable cycle) {
            try {
                cycle.run();
                dispatcher.dispatchQueuedCallbacks();
            } catch (RuntimeException e) {
                seen.add("!");
                dispatcher.discardQueuedCallbacks();
            }
        }

        @Override
        public void onEventInternal(Object event) {
            int before = seen.size();
            if (event instanceof Signal) {
                seen.add("|" + ((Signal<?>) event).filterString());
            } else if (event instanceof CallbackEvent) {
                CallbackEvent<?> callbackEvent = (CallbackEvent<?>) event;
                callbackRoutes.get(callbackEvent.getFilterId()).accept(callbackEvent);
            } else {
                routes.get(event.getClass()).accept(event);
            }
            if (seen.size() > before) {
                Runnable script = scripts.remove(seen.get(seen.size() - 1));
                if (script != null) {
                    script.run();
                }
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
