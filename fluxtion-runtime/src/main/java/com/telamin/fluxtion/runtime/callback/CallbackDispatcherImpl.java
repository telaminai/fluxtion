/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.callback;

import com.telamin.fluxtion.runtime.node.NamedNode;
import lombok.ToString;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

@ToString
public class CallbackDispatcherImpl implements EventProcessorCallbackInternal, NamedNode, DirtyStateMonitor,
        QueuedPayloadRegistry {

    public InternalEventProcessor eventProcessor;
    // W2: declared as the concrete type — an interface-typed field on this path is not
    // devirtualised by closed-world AOT without profiles (M50 §3.3).
    // W3: BooleanSupplier, not Supplier<Boolean> — every wrapper's dispatch() already
    // returns primitive boolean, so the generic queue boxed on every callback.
    ArrayDeque<BooleanSupplier> myStack = new ArrayDeque<>();
    private boolean dispatching = false;
    /** Batches raised by the cycle now running for flat maps with a merge upstream: placed first when it returns. */
    @ToString.Exclude
    private final transient ArrayList<ChildBatch> cycleFedBatches = new ArrayList<>();
    /** Wakes raised by the cycle now running: placed after its fed batches. */
    @ToString.Exclude
    private final transient ArrayList<BooleanSupplier> cycleWakes = new ArrayList<>();
    /** The other batches raised by the cycle now running: placed after its wakes. */
    @ToString.Exclude
    private final transient ArrayList<ChildBatch> cycleBatches = new ArrayList<>();
    /** True while any of the three lists above holds work. */
    private transient boolean cycleWorkRaised;
    /** Nodes that hold the payloads of the callbacks they queue (#36): discarded with the queue. Few, so a list. */
    @ToString.Exclude
    private final transient List<QueuedPayloadOwner> payloadOwners = new ArrayList<>();
    /** Reused to take a batch's items; a batch raised while items are being taken uses a list of its own. */
    @ToString.Exclude
    private final transient ArrayList<Object> takenItems = new ArrayList<>();
    private transient boolean takingItems;
    private static final Object[] NO_ITEMS = new Object[0];
    /** Front events sent while merge work runs: they go to the front once that work is finished. */
    @ToString.Exclude
    private final transient ArrayList<BooleanSupplier> deferredFront = new ArrayList<>();
    private transient boolean runningMergeWork;

    /**
     * M50/W1 — every queueing path funnels through here so the processor's flag cannot drift from the
     * queue. Adding a queueing method without calling this is the one way to break the optimisation,
     * and {@code CallbackDispatcherPendingTest} fails if a public queueing method does not mark.
     */
    private void markPending() {
        if (eventProcessor != null) {
            eventProcessor.callbacksPending(true);
        }
    }

    @Override
    public void dispatchQueuedCallbacks() {
        // W2: the common case is an empty queue on every event. Return before touching
        // `dispatching`, which can only be true while the loop below is running, so the
        // unconditional store it replaces was always redundant here.
        if (eventProcessor == null || (myStack.isEmpty() && !cycleWorkRaised)) {
            return;
        }
        placeCycleWork();
        while (!myStack.isEmpty() || !deferredFront.isEmpty()) {
            releaseDeferredFront();
            dispatching = true;
            BooleanSupplier callBackItem = myStack.peekFirst();
            boolean outer = runningMergeWork;
            runningMergeWork = isMergeWork(callBackItem);
            try {
                if (!callBackItem.getAsBoolean()) {
                    myStack.remove(callBackItem);
                }
            } finally {
                runningMergeWork = outer;
            }
            placeCycleWork();
        }
        dispatching = false;
        eventProcessor.callbacksPending(false);
    }

    @Override
    public void discardQueuedCallbacks() {
        myStack.clear();
        deferredFront.clear();
        cycleFedBatches.clear();
        cycleWakes.clear();
        cycleBatches.clear();
        cycleWorkRaised = false;
        // a payload a node stored for a discarded trigger would otherwise be consumed by its next, unrelated trigger;
        // every owner is called, a throwing one does not keep the payloads of the owners after it
        Throwable first = null;
        for (int i = 0; i < payloadOwners.size(); i++) {
            try {
                payloadOwners.get(i).discardQueuedPayloads();
            } catch (Throwable t) {
                if (first == null) {
                    first = t;
                } else if (t != first) {
                    first.addSuppressed(t);
                }
            }
        }
        // a throw inside the drain above leaves dispatching set, which would put later iterator callbacks at the front
        dispatching = false;
        if (eventProcessor != null) {
            eventProcessor.callbacksPending(false);
        }
        if (first != null) {
            throwUnchecked(first);
        }
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable> void throwUnchecked(Throwable t) throws E {
        throw (E) t;
    }

    @Override
    public void registerPayloadOwner(QueuedPayloadOwner owner) {
        for (int i = 0; i < payloadOwners.size(); i++) {
            if (payloadOwners.get(i) == owner) {
                return;
            }
        }
        payloadOwners.add(owner);
    }

    @Override
    public void unregisterPayloadOwner(QueuedPayloadOwner owner) {
        for (int i = 0; i < payloadOwners.size(); i++) {
            if (payloadOwners.get(i) == owner) {
                payloadOwners.remove(i);
                return;
            }
        }
    }

    /**
     * Deliver {@code items}, one cycle each, then dispatch {@code completionEvent} if it is not null. The batch runs
     * when the cycle now running returns, ahead of everything queued before that cycle: after the batches the cycle
     * raised with {@code fedByMerge} true, and the wakes it raised, if {@code fedByMerge} is false. Among the batches
     * of its group it runs in {@code declaredOrder}, then in the order raised. The items are taken from the iterator
     * before this method returns. Before each item's cycle {@code beforeEach} receives the item, then {@code event} is
     * dispatched.
     */
    public <R> void fireChildBatch(Iterator<R> items, Object completionEvent, Consumer<? super R> beforeEach,
                                   Object event, boolean fedByMerge, int declaredOrder) {
        Object[] taken = take(items);
        if (taken.length == 0 && completionEvent == null) {
            return;
        }
        ArrayList<ChildBatch> group = fedByMerge ? cycleFedBatches : cycleBatches;
        int at = group.size();
        while (at > 0 && group.get(at - 1).declaredOrder > declaredOrder) {
            at--;
        }
        group.add(at, new ChildBatch(taken, completionEvent, beforeEach, event, fedByMerge, declaredOrder));
        cycleWorkRaised = true;
        markPending();
    }

    private Object[] take(Iterator<?> items) {
        if (!items.hasNext()) {
            return NO_ITEMS;
        }
        boolean shared = !takingItems;
        ArrayList<Object> list = shared ? takenItems : new ArrayList<>();
        takingItems = true;
        try {
            while (items.hasNext()) {
                list.add(items.next());
            }
            return list.toArray();
        } finally {
            list.clear();
            if (shared) {
                takingItems = false;
            }
        }
    }

    /**
     * One cycle of {@code event}, with {@code beforeEach} given null first, when the cycle now running returns: after
     * the batches it raised with {@code fedByMerge} true, before its other batches, ahead of everything queued before
     * that cycle.
     */
    public void fireChildWake(Consumer<Object> beforeEach, Object event) {
        fireChildWake(childWake(beforeEach, event));
    }

    /**
     * A wake for {@link #fireChildWake(BooleanSupplier)}: one cycle of {@code event}, with {@code beforeEach} given
     * null first. It holds no state, so a callback can keep one and queue it again, even while it is still queued.
     */
    public BooleanSupplier childWake(Consumer<Object> beforeEach, Object event) {
        return new ChildWake(beforeEach, event);
    }

    /** Queue {@code wake}, made by {@link #childWake}, as {@link #fireChildWake(Consumer, Object)} does. */
    public void fireChildWake(BooleanSupplier wake) {
        cycleWakes.add(wake);
        cycleWorkRaised = true;
        markPending();
    }

    /** Put the work the cycle that just returned raised in front of the queue: fed batches, wakes, other batches. */
    private void placeCycleWork() {
        if (!cycleWorkRaised) {
            return;
        }
        cycleWorkRaised = false;
        placeFirst(cycleBatches);
        placeFirst(cycleWakes);
        placeFirst(cycleFedBatches);
    }

    /** A wake, or a batch fed by a merge: the work a merge's waiting values cause. */
    private static boolean isMergeWork(BooleanSupplier work) {
        return work instanceof ChildWake || (work instanceof ChildBatch && ((ChildBatch) work).fedByMerge);
    }

    /** Puts the deferred front events at the front once the head of the queue is no longer merge work. */
    private void releaseDeferredFront() {
        if (deferredFront.isEmpty() || (!myStack.isEmpty() && isMergeWork(myStack.peekFirst()))) {
            return;
        }
        placeFirst(deferredFront);
    }

    private void placeFirst(ArrayList<? extends BooleanSupplier> work) {
        for (int i = work.size() - 1; i >= 0; i--) {
            myStack.addFirst(work.get(i));
        }
        work.clear();
    }

    @Override
    public void fireCallback(int id) {
        SingleCallBackWrapper<Object> callBackWrapper = new SingleCallBackWrapper<>();
        callBackWrapper.setFilterId(id);
        myStack.add(callBackWrapper::dispatch);
        markPending();
    }

    @Override
    public <T> void fireCallback(int id, T item) {
        //System.out.println("firing callback id:" + id + " item:" + item);
        SingleCallBackWrapper<T> callBackWrapper = new SingleCallBackWrapper<>();
        callBackWrapper.setFilterId(id);
        callBackWrapper.setData(item);
        myStack.add(callBackWrapper::dispatch);
        markPending();
    }

    @Override
    public <R> void fireIteratorCallback(int callbackId, Iterator<R> dataIterator) {
        IteratingCallbackWrapper<R> callBackWrapper = new IteratingCallbackWrapper<>();
        callBackWrapper.setFilterId(callbackId);
        callBackWrapper.dataIterator = dataIterator;
        if (dispatching) {
            //System.out.println("DISPATCHING adding iterator to FRONT of callback queue id:" + callbackId);
            myStack.addFirst(callBackWrapper::dispatch);
        } else {
            //System.out.println("adding iterator to BACK of callback queue id:" + callbackId);
            myStack.add(callBackWrapper::dispatch);
        }
        markPending();
    }

    /**
     * Runs {@code event} next. Sent while merge work runs (a merge's wake, or the items and marker of a flat map with
     * a merge upstream), it runs once all of that work is finished, still before anything queued earlier.
     */
    @Override
    public void processReentrantEvent(Object event) {
        SingleEventPublishWrapper<Object> callBackWrapper = new SingleEventPublishWrapper<>();
        callBackWrapper.data = event;
        addFront(callBackWrapper::dispatch);
    }

    /** Runs the events next, in order, as {@link #processReentrantEvent(Object)} runs one. */
    @Override
    public void processReentrantEvents(Iterable<Object> iterable) {
        IteratingEventPublishWrapper publishingWrapper = new IteratingEventPublishWrapper();
        publishingWrapper.dataIterator = iterable.iterator();
        addFront(publishingWrapper::dispatch);
    }

    private void addFront(BooleanSupplier work) {
        if (runningMergeWork) {
            deferredFront.add(work);
        } else {
            myStack.addFirst(work);
        }
        markPending();
    }

    @Override
    public void queueReentrantEvent(Object event) {
        SingleEventPublishWrapper<Object> callBackWrapper = new SingleEventPublishWrapper<>();
        callBackWrapper.data = event;
        myStack.add(callBackWrapper::dispatch);
        markPending();
    }

    /**
     * Runs {@code call} in turn with the queued events, at the back, as {@link #queueReentrantEvent(Object)} queues an
     * event: a processor's lifecycle call made by one of its nodes while it handles an event waits here until that
     * event is complete, its clean-up included.
     */
    public void queueCall(Runnable call) {
        myStack.add(() -> {
            call.run();
            return false;
        });
        markPending();
    }

    @Override
    public void processAsNewEventCycle(Object event) {
        eventProcessor.onEvent(event);
    }

    @Override
    public String getName() {
        return CallbackDispatcher.DEFAULT_NODE_NAME;
    }

    @Override
    public boolean isDirty(Object node) {
        return node != null && eventProcessor.isDirty(node);
    }

    @Override
    public BooleanSupplier dirtySupplier(Object node) {
        return eventProcessor.dirtySupplier(node);
    }

    @Override
    public void markDirty(Object node) {
        eventProcessor.setDirty(node, true);
    }

    //    @Override
    public <T> T getNodeById(String id) throws NoSuchFieldException {
        return eventProcessor.getNodeById(id);
    }

    @Override
    public void setEventProcessor(InternalEventProcessor eventProcessor) {
        this.eventProcessor = eventProcessor;
    }

    @ToString(callSuper = true)
    private class SingleCallBackWrapper<T> extends CallbackEvent<T> {

        private final CallbackEvent<T> callbackEvent = new CallbackEvent<>();

        boolean dispatch() {
            //System.out.println("dispatching this id:" + filterId);
            callbackEvent.setData(getData());
            callbackEvent.setFilterId(getFilterId());
            eventProcessor.onEventInternal(callbackEvent);
            setData(null);
            setFilterId(Integer.MAX_VALUE);
            return false;
        }
    }

    @ToString(callSuper = true)
    private class SingleEventPublishWrapper<T> {

        T data;

        boolean dispatch() {
            eventProcessor.onEventInternal(data);
            return false;
        }
    }

    @ToString(callSuper = true)
    private class IteratingCallbackWrapper<T> extends CallbackEvent<T> {
        Iterator<T> dataIterator;
        private final CallbackEvent<T> callbackEvent = new CallbackEvent<>();

        boolean dispatch() {
            //System.out.println("dispatching this id:" + filterId);
            if (dataIterator.hasNext()) {
                callbackEvent.setData(dataIterator.next());
                callbackEvent.setFilterId(getFilterId());
                eventProcessor.onEventInternal(callbackEvent);
                return true;
            }
            return false;
        }
    }

    /** One cycle of an event with no item; stateless, so one instance can be queued more than once. */
    private final class ChildWake implements BooleanSupplier {
        private final Consumer<Object> beforeEach;
        private final Object event;

        ChildWake(Consumer<Object> beforeEach, Object event) {
            this.beforeEach = beforeEach;
            this.event = event;
        }

        @Override
        public boolean getAsBoolean() {
            beforeEach.accept(null);
            eventProcessor.onEventInternal(event);
            return false;
        }
    }

    /** Items owned by one batch, delivered one cycle each, then the completion event. */
    private final class ChildBatch implements BooleanSupplier {
        private final Object[] items;
        private final Consumer<Object> beforeEach;
        private final Object event;
        private final boolean fedByMerge;
        private final int declaredOrder;
        private Object completionEvent;
        private int next;

        @SuppressWarnings("unchecked")
        ChildBatch(Object[] items, Object completionEvent, Consumer<?> beforeEach, Object event, boolean fedByMerge,
                   int declaredOrder) {
            this.fedByMerge = fedByMerge;
            this.declaredOrder = declaredOrder;
            this.items = items;
            this.completionEvent = completionEvent;
            this.beforeEach = (Consumer<Object>) beforeEach;
            this.event = event;
        }

        @Override
        public boolean getAsBoolean() {
            if (next < items.length) {
                Object item = items[next];
                items[next++] = null;
                beforeEach.accept(item);
                eventProcessor.onEventInternal(event);
                return next < items.length || completionEvent != null;
            }
            if (completionEvent != null) {
                Object completion = completionEvent;
                completionEvent = null;
                eventProcessor.onEventInternal(completion);
            }
            return false;
        }
    }

    private class IteratingEventPublishWrapper {
        Iterator<Object> dataIterator;

        boolean dispatch() {
            if (dataIterator.hasNext()) {
                eventProcessor.onEventInternal(dataIterator.next());
                return true;
            }
            return false;
        }
    }

}
