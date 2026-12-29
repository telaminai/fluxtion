/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.function;

import com.telamin.fluxtion.runtime.annotations.NoTriggerReference;
import com.telamin.fluxtion.runtime.annotations.OnParentUpdate;
import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.annotations.builder.Inject;
import com.telamin.fluxtion.runtime.callback.Callback;
import com.telamin.fluxtion.runtime.callback.DirtyStateMonitor;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.TriggeredFlowFunction;
import com.telamin.fluxtion.runtime.node.BaseNode;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableFunction;
import lombok.Getter;
import lombok.Setter;

import java.util.Arrays;

/**
 * Flatmap stream node
 *
 * @param <T> Incoming type
 * @param <R> Output type
 * @param <S> Previous {@link FlowFunction} type
 */
public class FlatMapArrayFlowFunction<T, R, S extends FlowFunction<T>> extends BaseNode implements TriggeredFlowFunction<R> {

    @NoTriggerReference
    private final S inputEventStream;
    @NoTriggerReference
    private final transient Object streamFunctionInstance;
    @Inject
    public DirtyStateMonitor dirtyStateMonitor;
    private final SerializableFunction<T, R[]> iterableFunction;
    private transient R value;
    @Inject
    public Callback<R> callback;
    @Getter
    @Setter
    private String flatMapCompleteSignal;
    /**
     * TRUE when a merge is upstream of this flat map, set when the graph is built; its batches then run before the
     * merge values waiting in the same cycle. Left null otherwise, so a graph with no merge before a flat map
     * generates the same source as before.
     */
    @Getter
    @Setter
    private Boolean fedByMerge;
    /**
     * This flat map's position among the graph's flat maps, in declared order, set when the graph is built; its
     * batches run before those of later flat maps raised in the same cycle. Left null for the first flat map, so a
     * graph with one flat map generates the same source as before.
     */
    @Getter
    @Setter
    private Integer declaredOrder;

    public FlatMapArrayFlowFunction(S inputEventStream, SerializableFunction<T, R[]> iterableFunction) {
        this.inputEventStream = inputEventStream;
        this.iterableFunction = iterableFunction;
        if (iterableFunction.captured().length > 0) {
            streamFunctionInstance = ReceiverRegistration.register(iterableFunction);
        } else {
            streamFunctionInstance = null;
        }
    }

    @OnParentUpdate("inputEventStream")
    public void inputUpdatedAndFlatMap(S inputEventStream) {
        T input = inputEventStream.get();
        Iterable<R> iterable = Arrays.asList(iterableFunction.apply(input));
        if (FlatMapFlowFunction.fireBatch(callback, iterable.iterator(), flatMapCompleteSignal, fedByMerge, declaredOrder)) {
            return;
        }
        callback.fireCallback(iterable.iterator());
        if (flatMapCompleteSignal != null) {
            getContext().getParentDataFlow().publishSignal(flatMapCompleteSignal, flatMapCompleteSignal);
        }
    }

    @Override
    public void parallel() {

    }

    @Override
    public boolean parallelCandidate() {
        return false;
    }

    @Override
    public boolean hasChanged() {
        return dirtyStateMonitor.isDirty(this);
    }

    @OnTrigger
    public void callbackReceived() {
        value = callback.get();
    }

    @Override
    public R get() {
        return value;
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
}
