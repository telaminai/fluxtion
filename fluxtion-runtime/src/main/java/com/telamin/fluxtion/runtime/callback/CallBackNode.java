/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.callback;

import com.telamin.fluxtion.runtime.CloneableDataFlow;
import com.telamin.fluxtion.runtime.context.DataFlowContext;
import com.telamin.fluxtion.runtime.context.DataFlowContextListener;
import com.telamin.fluxtion.runtime.annotations.builder.FluxtionIgnore;
import com.telamin.fluxtion.runtime.node.EventHandlerNode;
import lombok.SneakyThrows;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Extend this node to expose instance callback outside the {@link CloneableDataFlow}.
 * Use the protected fireCallback methods to trigger child nodes. Data can be optionally passed into a fireCallback method
 */
public class CallBackNode<R>
        implements
        Callback<R>,
        EventHandlerNode<InstanceCallbackEvent>,
        DataFlowContextListener,
        QueuedPayloadOwner,
        ChildCallback<R> {

    private final InstanceCallbackEvent event;
    protected R data;
    @FluxtionIgnore
    private final List<R> dataQueue = new ArrayList<>();
    /** The dispatcher this node registered with to have its payloads discarded with a failed cycle's queue (#36). */
    @FluxtionIgnore
    private transient Object payloadRegistry;
    private EventDispatcher dispatcher;
    /** The item a child batch hands to its next cycle of this node, kept apart from {@link #dataQueue}. */
    @FluxtionIgnore
    private transient R childItem;
    @FluxtionIgnore
    private transient boolean childItemSet;
    /** Hands a batch item to this node's next cycle; made once. */
    @FluxtionIgnore
    private transient Consumer<Object> childItemSetter;
    /** This node's wake, kept for {@link #childWakeDispatcher} and queued again for each wake. */
    @FluxtionIgnore
    private transient BooleanSupplier childWake;
    @FluxtionIgnore
    private transient Object childWakeDispatcher;

    public CallBackNode(InstanceCallbackEvent event) {
        this.event = event;
    }

    @SneakyThrows
    public CallBackNode() {
        event = InstanceCallbackEvent.nextCallBackEvent();
    }

    @Override
    public void currentContext(DataFlowContext currentContext) {
        dispatcher = currentContext.getEventDispatcher();
    }

    @Override
    public Class<? extends InstanceCallbackEvent> eventClass() {
        return event.getClass();
    }

    @Override
    public <E extends InstanceCallbackEvent> boolean onEvent(E e) {
        if (childItemSet) {
            data = childItem;
            childItem = null;
            childItemSet = false;
        } else {
            data = dataQueue.isEmpty() ? null : dataQueue.remove(0);
        }
        return true;
    }

    /**
     * Trigger a callback calculation with this node as the root of the event cycle. The value of {@link #data} will be
     * null when this node triggers
     */
    @Override
    public void fireCallback() {
        fireCallback((R) null);
    }

    /**
     * Trigger a callback calculation with this node as the root of the event cycle. The value of {@link #data}
     * will be the value passed in when this node triggers
     *
     * @param data the data to pass into the callback
     */
    @Override
    public void fireCallback(R data) {
        registerPayloadOwner();
        dataQueue.add(data);
        dispatcher.processReentrantEvent(event);
    }

    /**
     * Trigger a callback calculation with this node as the root of the event cycle. Fires for every data item present in
     * the iterator. The value of {@link #data} when triggering will be the value {@link Iterator#next()} returns
     *
     * @param dataIterator
     */
    @Override
    public void fireCallback(Iterator<R> dataIterator) {
        while (dataIterator.hasNext()) {
            R nextItem = dataIterator.next();
            fireCallback(nextItem);
        }
    }

    /**
     * Fires a new event cycle, with this callback executed after any queued events have completed. The value of {@link #data}
     * will be the value passed in when this node triggers
     *
     * @param data
     */
    @Override
    public void fireNewEventCycle(R data) {
        registerPayloadOwner();
        dataQueue.add(data);
        dispatcher.processAsNewEventCycle(event);
    }

    @Override
    public boolean fireChildBatch(Iterator<R> items, Object completionEvent, boolean fedByMerge, int declaredOrder) {
        if (!(dispatcher instanceof CallbackDispatcherImpl)) {
            return false;
        }
        registerPayloadOwner();
        ((CallbackDispatcherImpl) dispatcher).fireChildBatch(items, completionEvent, childItemSetter(), event, fedByMerge,
                declaredOrder);
        return true;
    }

    @Override
    public boolean fireChildWake() {
        if (!(dispatcher instanceof CallbackDispatcherImpl)) {
            return false;
        }
        registerPayloadOwner();
        CallbackDispatcherImpl callbackDispatcher = (CallbackDispatcherImpl) dispatcher;
        if (childWakeDispatcher != callbackDispatcher) {
            childWake = callbackDispatcher.childWake(childItemSetter(), event);
            childWakeDispatcher = callbackDispatcher;
        }
        callbackDispatcher.fireChildWake(childWake);
        return true;
    }

    private Consumer<Object> childItemSetter() {
        if (childItemSetter == null) {
            childItemSetter = this::setChildItem;
        }
        return childItemSetter;
    }

    @SuppressWarnings("unchecked")
    private void setChildItem(Object item) {
        childItem = (R) item;
        childItemSet = true;
    }

    @Override
    public R get() {
        return data;
    }

    /**
     * Discards the payloads of callbacks queued but not yet dispatched: called when a failed cycle's queued work is
     * discarded, so the next callback never receives a payload of the failed cycle.
     */
    @Override
    public void discardQueuedPayloads() {
        dataQueue.clear();
        childItem = null;
        childItemSet = false;
    }

    private void registerPayloadOwner() {
        Object current = dispatcher;
        if (payloadRegistry != current) {
            payloadRegistry = QueuedPayloadRegistry.reRegister(payloadRegistry, current, this);
        }
    }
}
