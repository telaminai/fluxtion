/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.callback;

import com.telamin.fluxtion.runtime.annotations.Initialise;
import com.telamin.fluxtion.runtime.annotations.builder.Inject;
import com.telamin.fluxtion.runtime.flowfunction.TriggeredFlowFunction;
import com.telamin.fluxtion.runtime.node.AbstractEventHandlerNode;
import com.telamin.fluxtion.runtime.node.NamedNode;
import lombok.ToString;

import java.util.Iterator;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

@ToString
public class CallbackImpl<R, T extends CallbackEvent<?>> extends AbstractEventHandlerNode<CallbackEvent>
        implements TriggeredFlowFunction<R>, NamedNode, Callback<R>, EventDispatcher, ChildCallback<R> {
    private final int callbackId;
    @Inject
    public DirtyStateMonitor dirtyStateMonitor;
    @Inject
    private final CallbackDispatcher callBackDispatcher;
    private CallbackEvent<R> event;
    private BooleanSupplier dirtyStateSupplier;
    /**
     * The event this callback's batch items and wakes are delivered with, made once: each delivery sets its data
     * straight before its cycle, so one event serves every batch and wake.
     */
    @ToString.Exclude
    private transient CallbackEvent<Object> childEvent;
    @ToString.Exclude
    private transient Consumer<Object> childEventSetter;
    @ToString.Exclude
    private transient BooleanSupplier childWake;

    public CallbackImpl(int callbackId, CallbackDispatcher callBackDispatcher) {
        super(callbackId);
        this.callbackId = callbackId;
        this.callBackDispatcher = callBackDispatcher;
    }

    public CallbackImpl(int callbackId) {
        this(callbackId, null);
    }

    @Override
    public Class<CallbackEvent> eventClass() {
        return CallbackEvent.class;
    }

    @Override
    public boolean onEvent(CallbackEvent e) {
        event = e;
        return true;
    }

    @Override
    public boolean hasChanged() {
        return dirtyStateSupplier.getAsBoolean();
    }

    @Initialise
    public void init() {
        dirtyStateSupplier = dirtyStateMonitor.dirtySupplier(this);
    }

    @Override
    public void parallel() {

    }

    @Override
    public boolean parallelCandidate() {
        return false;
    }

    @Override
    public String getName() {
        return null;
    }

    @Override
    public R get() {
        return event.getData();
    }

    @Override
    public void setUpdateTriggerNode(Object updateTriggerNode) {
    }

    @Override
    public void setPublishTriggerNode(Object publishTriggerNode) {
    }

    @Override
    public void setResetTriggerNode(Object resetTriggerNode) {
    }

    @Override
    public void setPublishTriggerOverrideNode(Object publishTriggerOverrideNode) {
    }

    @Override
    public void fireCallback() {
        callBackDispatcher.fireCallback(callbackId);
    }

    @Override
    public void fireCallback(R data) {
        callBackDispatcher.fireCallback(callbackId, data);
    }

    @Override
    public void fireCallback(Iterator<R> dataIterator) {
        callBackDispatcher.fireIteratorCallback(callbackId, dataIterator);
    }

    @Override
    public boolean fireChildBatch(Iterator<R> items, Object completionEvent, boolean fedByMerge, int declaredOrder) {
        if (!(callBackDispatcher instanceof CallbackDispatcherImpl)) {
            return false;
        }
        prepareChildEvent();
        ((CallbackDispatcherImpl) callBackDispatcher).fireChildBatch(items, completionEvent, childEventSetter, childEvent,
                fedByMerge, declaredOrder);
        return true;
    }

    @Override
    public boolean fireChildWake() {
        if (!(callBackDispatcher instanceof CallbackDispatcherImpl)) {
            return false;
        }
        CallbackDispatcherImpl dispatcher = (CallbackDispatcherImpl) callBackDispatcher;
        if (childWake == null) {
            prepareChildEvent();
            childWake = dispatcher.childWake(childEventSetter, childEvent);
        }
        dispatcher.fireChildWake(childWake);
        return true;
    }

    private void prepareChildEvent() {
        if (childEvent == null) {
            childEvent = new CallbackEvent<>();
            childEvent.setFilterId(callbackId);
            childEventSetter = childEvent::setData;
        }
    }

    @Override
    public void fireNewEventCycle(R data) {
        callBackDispatcher.processAsNewEventCycle(event);
    }

    @Override
    public void processReentrantEvent(Object event) {
        callBackDispatcher.processReentrantEvent(event);
    }

    @Override
    public void processReentrantEvents(Iterable<Object> iterator) {
        callBackDispatcher.processReentrantEvents(iterator);
    }

    @Override
    public void queueReentrantEvent(Object event) {
        callBackDispatcher.queueReentrantEvent(event);
    }

    @Override
    public void processAsNewEventCycle(Object event) {
        callBackDispatcher.processAsNewEventCycle(event);
    }
}
