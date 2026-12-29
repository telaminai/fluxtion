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
import com.telamin.fluxtion.runtime.callback.ChildCallback;
import com.telamin.fluxtion.runtime.callback.DirtyStateMonitor;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.event.Signal;
import com.telamin.fluxtion.runtime.flowfunction.TriggeredFlowFunction;
import com.telamin.fluxtion.runtime.node.BaseNode;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableFunction;
import com.telamin.fluxtion.runtime.partition.MethodReferenceInfo;
import lombok.Getter;
import lombok.Setter;

import java.util.Iterator;

/**
 * Flatmap stream node
 *
 * @param <T> Incoming type
 * @param <R> Output type
 * @param <S> Previous {@link FlowFunction} type
 */
public class FlatMapFlowFunction<T, R, S extends FlowFunction<T>> extends BaseNode implements TriggeredFlowFunction<R> {

    @NoTriggerReference
    private final S inputEventStream;
    @NoTriggerReference
    private final transient Object streamFunctionInstance;
    /** Set only on the closed-world path; kept so the node can report how it was built. */
    private transient MethodReferenceInfo methodReferenceInfo;
    private final SerializableFunction<T, Iterable<R>> iterableFunction;
    private transient R value;
    @Inject
    public Callback<R> callback;
    @Inject
    public DirtyStateMonitor dirtyStateMonitor;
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

    public FlatMapFlowFunction(S inputEventStream, SerializableFunction<T, Iterable<R>> iterableFunction) {
        this.inputEventStream = inputEventStream;
        this.iterableFunction = iterableFunction;
        if (iterableFunction.captured().length > 0) {
            streamFunctionInstance = ReceiverRegistration.register(iterableFunction);
        } else {
            streamFunctionInstance = null;
        }
    }

    /**
     * The closed-world constructor: the generator resolved the method reference, so nothing here needs
     * to look it up.
     *
     * <p><b>This is what makes a flatMap graph work as a native image.</b> The constructor above calls
     * {@code captured()}, which calls {@code serialized()}, which does
     * {@code getDeclaredMethod("writeReplace")} — and GraalVM does not emit {@code writeReplace} for
     * lambda classes unless serialization is registered, so a generated processor containing a flatMap
     * could not be CONSTRUCTED under native-image. It failed at startup; the event path never ran. A
     * method reference does not avoid it: that is a lambda class too.
     *
     * <p>Every other flow node already had this treatment — {@code MapRef2ToIntFlowFunction} is emitted
     * with a {@code MethodReferenceInfo} and never reflects. flatMap did not participate, for two
     * reasons that both had to be fixed: it had no such constructor, and it {@code extends BaseNode}
     * rather than {@code AbstractFlowFunction}, so the extractor's gate rejected it before looking.
     *
     * <p>{@code streamFunctionInstance} is deliberately left null. The field is WRITE-ONLY — nothing
     * reads it — and its assignment above exists for the side effect of registering the captured
     * instance as a node. That is builder work, done while the graph is BUILT through the constructor
     * above; by the time generated source runs, the node is already registered and wired. Re-running it
     * is exactly what the closed-world path exists to avoid.
     */
    public FlatMapFlowFunction(S inputEventStream, SerializableFunction<T, Iterable<R>> iterableFunction,
                               MethodReferenceInfo methodReferenceInfo) {
        this.inputEventStream = inputEventStream;
        this.iterableFunction = iterableFunction;
        this.streamFunctionInstance = null;
        this.methodReferenceInfo = methodReferenceInfo;
    }

    @OnParentUpdate("inputEventStream")
    public void inputUpdatedAndFlatMap(S inputEventStream) {
        T input = inputEventStream.get();
        Iterable<R> iterable = iterableFunction.apply(input);
        if (fireBatch(callback, iterable.iterator(), flatMapCompleteSignal, fedByMerge, declaredOrder)) {
            return;
        }
        callback.fireCallback(iterable.iterator());
        if (flatMapCompleteSignal != null) {
            getContext().getParentDataFlow().publishSignal(flatMapCompleteSignal, flatMapCompleteSignal);
        }
    }

    /**
     * Hand the items to the callback as one batch, taken now, with the end marker straight after them. False when
     * the callback cannot order a batch; the caller then queues the items and publishes the marker as before.
     */
    @SuppressWarnings("unchecked")
    static <R> boolean fireBatch(Callback<R> callback, Iterator<R> items, String completeSignal, Boolean fedByMerge,
                                 Integer declaredOrder) {
        if (!(callback instanceof ChildCallback)) {
            return false;
        }
        return ((ChildCallback<R>) callback).fireChildBatch(items,
                completeSignal == null ? null : new Signal<>(completeSignal, completeSignal),
                Boolean.TRUE.equals(fedByMerge), declaredOrder == null ? 0 : declaredOrder);
    }

    @OnTrigger
    public void callbackReceived() {
        value = callback.get();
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
