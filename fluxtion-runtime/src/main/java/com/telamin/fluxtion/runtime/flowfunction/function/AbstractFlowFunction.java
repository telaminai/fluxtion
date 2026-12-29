/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.function;

import com.telamin.fluxtion.runtime.annotations.Initialise;
import com.telamin.fluxtion.runtime.annotations.NoTriggerReference;
import com.telamin.fluxtion.runtime.annotations.OnParentUpdate;
import com.telamin.fluxtion.runtime.annotations.builder.AssignToField;
import com.telamin.fluxtion.runtime.annotations.builder.Inject;
import com.telamin.fluxtion.runtime.audit.EventLogNode;
import com.telamin.fluxtion.runtime.callback.QueuedPayloadOwner;
import com.telamin.fluxtion.runtime.callback.QueuedPayloadRegistry;
import com.telamin.fluxtion.runtime.context.DataFlowContext;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.FlowSupplier;
import com.telamin.fluxtion.runtime.flowfunction.Stateful;
import com.telamin.fluxtion.runtime.flowfunction.TriggeredFlowFunction;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.MethodReferenceReflection;
import com.telamin.fluxtion.runtime.partition.MethodReferenceInfo;
import lombok.ToString;

import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;

/**
 * @param <T> Type of input stream
 * @param <R> Output type of this stream
 * @param <S> The type of incoming {@link FlowFunction} that wraps
 */
@ToString
public abstract class AbstractFlowFunction<T, R, S extends FlowFunction<T>> extends EventLogNode
        implements TriggeredFlowFunction<R>, FlowSupplier<R> {

    private final S inputEventStream;
    @NoTriggerReference
    private final transient MethodReferenceReflection streamFunction;
    @Inject
    private DataFlowContext dataFlowContext;
    private transient final boolean statefulFunction;
    protected transient boolean overrideUpdateTrigger;
    protected transient boolean overridePublishTrigger;
    protected transient boolean inputStreamTriggered;
    protected transient boolean inputStreamTriggered_1;
    protected transient boolean overrideTriggered;
    protected transient boolean publishTriggered;
    protected transient boolean publishOverrideTriggered;
    protected transient boolean resetTriggered;
    @NoTriggerReference
    protected transient Stateful<R> resetFunction;
    private Object updateTriggerNode;
    private Object publishTriggerNode;
    private Object publishTriggerOverrideNode;
    private Object resetTriggerNode;
    private BooleanSupplier dirtySupplier;
    private transient boolean parallelCandidate = false;
    /** Clears this node's cycle flags when the processor discards a failed cycle; created once, at the first init. */
    private transient QueuedPayloadOwner failedCycleCleanUp;
    /** The dispatcher {@link #failedCycleCleanUp} is registered with, or null. */
    private transient Object failedCycleRegistry;
    /** The input has delivered to this node at least once; a primitive input has a value only from then on. */
    private transient boolean inputDelivered;
    /** This node computes through {@link #executeUpdate()}, so it publishes only once it has a value. */
    private transient boolean computesOnUpdate;
    /** {@link #executeUpdate()} has let this node compute, or a reset has given it its reset value. */
    private transient boolean hasComputed;
    /** An update, publish or publish-override trigger fired this cycle: a reset in it comes after the publication. */
    private transient boolean publicationTriggered;
    /** A reset owed by a cycle that published first; applied before this node takes its next input or trigger. */
    private transient boolean resetPending;
    /** This node defers its resets; decided once at init, see {@link #defersReset()}. */
    private transient boolean deferring;
    /** What kind of value check the input needs, from its type: see {@link #kindOf(Object)}. */
    @ToString.Exclude
    private transient byte inputKind;

    @SuppressWarnings("unchecked")
    public AbstractFlowFunction(
            @AssignToField("inputEventStream") S inputEventStream,
            MethodReferenceReflection methodReferenceReflection) {
        this.inputEventStream = inputEventStream;
        this.inputKind = kindOf(inputEventStream);
        streamFunction = methodReferenceReflection;
        if (methodReferenceReflection != null && methodReferenceReflection.captured().length > 0 && !methodReferenceReflection.isDefaultConstructor()) {
            Object streamFunctionInstance = ReceiverRegistration.register(methodReferenceReflection);
            statefulFunction = Stateful.class.isAssignableFrom(streamFunctionInstance.getClass());
            if (statefulFunction) {
                resetFunction = (Stateful<R>) methodReferenceReflection.captured()[0];
            }
        } else {
            statefulFunction = false;
        }
    }

    /**
     * Closed-world constructor. The {@link MethodReferenceInfo} metadata is
     * resolved by the generator at build time, so this path performs no
     * {@link MethodReferenceReflection#serialized()} reflection (and no
     * {@code GeneratorNodeCollection} / {@code ServiceLoader} access) — making
     * the generated artefact compatible with native-image and TeaVM/WASM.
     */
    @SuppressWarnings("unchecked")
    public AbstractFlowFunction(
            @AssignToField("inputEventStream") S inputEventStream,
            MethodReferenceReflection methodReferenceReflection,
            MethodReferenceInfo methodReferenceInfo) {
        this.inputEventStream = inputEventStream;
        this.inputKind = kindOf(inputEventStream);
        this.streamFunction = methodReferenceReflection;
        this.statefulFunction = methodReferenceInfo.isStateful();
        if (methodReferenceInfo.isStateful()) {
            this.resetFunction = (Stateful<R>) methodReferenceInfo.getResetReference();
        }
    }

    /**
     * Checks whether an event notification should be fired to downstream nodes. This can be due to any upstream trigger
     * firing including:
     * <ul>
     *     <li>upstream nodes firing a notification</li>
     *     <li>publish trigger firing</li>
     *     <li>update override firing</li>
     * </ul>
     * A node publishes through this method. When it {@link #defersReset() defers resets}, a reset in the same cycle as
     * an update, publish or publish-override trigger is applied after the publication, before the node's next input;
     * a reset on its own clears the node first, discards the cycle's input and publishes the reset value. A time
     * window restarts its grid in the reset's own cycle either way.
     *
     * @return flag indicating fire a notification to child nodes for any upstream change
     */
    protected boolean fireEventUpdateNotification() {
        boolean resetOnly = beginPublication();
        boolean fireNotification = (!overridePublishTrigger && !overrideUpdateTrigger && inputStreamTriggered)
                | (!overridePublishTrigger && overrideTriggered)
                | publishOverrideTriggered
                | publishTriggered
                | resetOnly;
        endPublication(resetOnly);
        auditLog.info("fireNotification", fireNotification);
        return fireNotification && get() != null && hasValueToPublish();
    }

    /**
     * The reset step before a publication is decided: in a reset's cycle a node that defers resets restarts its time
     * grid and, when no publication trigger fired, applies the reset and discards the cycle's input.
     *
     * @return whether the cycle has a reset and no publication trigger, or any reset for a node that resets at once
     */
    final boolean beginPublication() {
        boolean resetOnly = resetTriggered && (!deferring || !publicationTriggered);
        if (resetTriggered && deferring) {
            restartTimeGrid();
            if (resetOnly) {
                applyReset();
                inputStreamTriggered = false;
            }
        }
        return resetOnly;
    }

    /** Clears the cycle's flags once the publication is decided; a reset that came with a publication is owed. */
    final void endPublication(boolean resetOnly) {
        resetPending = resetTriggered && !resetOnly;
        clearCycleFlags();
    }

    /**
     * Whether a reset that fires together with an update, publish or publish-override trigger is applied after the
     * cycle's publication instead of at once. False here: a subclass keeps the immediate reset unless it overrides
     * this, which is only safe when every input callback it declares calls {@link #applyPendingReset()} first and it
     * publishes through {@link #fireEventUpdateNotification()}. Every flow function of the runtime returns true. A
     * class outside the runtime defers only when it, or one of its own superclasses, overrides this: a subclass of a
     * runtime flow function that does not keeps the immediate reset. Read once, when the node initialises.
     */
    protected boolean defersReset() {
        return false;
    }

    /**
     * Applies a reset owed by an earlier cycle that published before resetting. Every input callback of a class that
     * {@link #defersReset() defers resets} calls this first, so the reset comes before the next input.
     */
    protected final void applyPendingReset() {
        if (resetPending) {
            resetPending = false;
            applyReset();
        }
    }

    private void applyReset() {
        inputStreamTriggered_1 = false;
        if (isStatefulFunction()) {
            resetOperation();
            hasComputed = true;
        }
    }

    /** Restarts a time window's grid in the cycle of a reset, with the reset itself when the node resets at once. */
    protected void restartTimeGrid() {
        //NO-OP
    }

    /**
     * Whether this node has a value to publish. A node that computes through {@link #executeUpdate()} has none
     * until it has computed, holds its reset value or has a default value: a primitive node's 0 before then never
     * arrived.
     */
    final boolean hasValueToPublish() {
        return !computesOnUpdate || hasComputed || hasDefaultValue();
    }

    /**
     * Notes the decision of {@link #executeUpdate()}: the node computes through it, and has a value once it computes.
     */
    final boolean noteUpdate(boolean update) {
        computesOnUpdate = true;
        hasComputed |= update;
        return update;
    }

    /**
     * Whether the input has a value: a reference input when it is not null, a primitive one once it delivered, and a
     * flow function of the runtime only while it {@link #hasValueNow() has a value now}. A node that does not
     * {@link #defersReset() defer resets} may set its input flags in its own input callback, so for it a primitive
     * input counts as delivered.
     */
    final boolean inputHasValue() {
        return hasValue(inputKind, inputEventStream, inputDelivered || !deferring);
    }

    final boolean inputDelivered() {
        return inputDelivered;
    }

    /** Whether this node defers its resets, as decided at init. */
    final boolean deferring() {
        return deferring;
    }


    /** Not yet worked out, as in a node made without a constructor: the check tests the input's type each time. */
    private static final byte UNKNOWN = 0;
    private static final byte NO_INPUT = 1;
    /** A primitive supplier that is no flow function. */
    private static final byte PRIMITIVE = 2;
    private static final byte PRIMITIVE_FLOW = 3;
    private static final byte PRIMITIVE_FLOW_NODE = 4;
    private static final byte PRIMITIVE_BASE_NODE = 5;
    private static final byte REFERENCE = 6;
    private static final byte REFERENCE_FLOW_NODE = 7;
    private static final byte REFERENCE_BASE_NODE = 8;

    /**
     * The kind of an input for {@link #hasValue(byte, Object, boolean)}. An input's type never changes, so its kind is
     * worked out once, when the node is built and again at each init, and an event's check reads only the kind and
     * the flags. The kinds follow {@link #hasValue(Object, boolean)} test by test: a primitive supplier first, and of
     * the runtime's flow nodes a flow function before a base node.
     */
    static byte kindOf(Object input) {
        if (input == null) {
            return NO_INPUT;
        }
        if (input instanceof IntSupplier || input instanceof LongSupplier || input instanceof DoubleSupplier) {
            if (input instanceof AbstractFlowFunction) {
                return PRIMITIVE_FLOW_NODE;
            }
            if (input instanceof BaseFlowNode) {
                return PRIMITIVE_BASE_NODE;
            }
            return input instanceof FlowFunction ? PRIMITIVE_FLOW : PRIMITIVE;
        }
        if (input instanceof AbstractFlowFunction) {
            return REFERENCE_FLOW_NODE;
        }
        if (input instanceof BaseFlowNode) {
            return REFERENCE_BASE_NODE;
        }
        return REFERENCE;
    }

    /** {@link #hasValue(Object, boolean)} for an input of the given {@link #kindOf(Object) kind}. */
    static boolean hasValue(byte kind, Object input, boolean delivered) {
        switch (kind) {
            case NO_INPUT:
                return true;
            case PRIMITIVE:
                return delivered;
            case PRIMITIVE_FLOW:
                return delivered || ((FlowFunction<?>) input).hasDefaultValue();
            case PRIMITIVE_FLOW_NODE: {
                AbstractFlowFunction<?, ?, ?> node = (AbstractFlowFunction<?, ?, ?>) input;
                return (delivered || node.hasDefaultValue()) && node.hasValueNow();
            }
            case PRIMITIVE_BASE_NODE: {
                BaseFlowNode<?> node = (BaseFlowNode<?>) input;
                return (delivered || node.hasDefaultValue()) && node.hasValueNow();
            }
            case REFERENCE:
                return ((java.util.function.Supplier<?>) input).get() != null;
            case REFERENCE_FLOW_NODE: {
                AbstractFlowFunction<?, ?, ?> node = (AbstractFlowFunction<?, ?, ?>) input;
                return node.get() != null && node.hasValueNow();
            }
            case REFERENCE_BASE_NODE: {
                BaseFlowNode<?> node = (BaseFlowNode<?>) input;
                return node.get() != null && node.hasValueNow();
            }
            default:
                return hasValue(input, delivered);
        }
    }

    static boolean hasValue(Object input, boolean delivered) {
        if (input == null) {
            return true;
        }
        boolean present;
        if (input instanceof IntSupplier || input instanceof LongSupplier || input instanceof DoubleSupplier) {
            present = delivered || (input instanceof FlowFunction && ((FlowFunction<?>) input).hasDefaultValue());
        } else {
            present = ((java.util.function.Supplier<?>) input).get() != null;
        }
        if (present && input instanceof AbstractFlowFunction) {
            return ((AbstractFlowFunction<?, ?, ?>) input).hasValueNow();
        }
        if (present && input instanceof BaseFlowNode) {
            return ((BaseFlowNode<?>) input).hasValueNow();
        }
        return present;
    }

    /**
     * Whether this node has a value for a reader now. A node that computes has one once it computed, holds its reset
     * value or has a default; a filter only while a value that passed is held; a step that passes its input on only
     * while its input has a value. A reset that clears the value publishes nothing, so a reader asks here instead of
     * relying on what was last delivered.
     */
    boolean hasValueNow() {
        return hasValueToPublish();
    }

    /**
     * Whether the function is called on an update trigger even when the input has no value. True for a function that
     * supplies a default value, which exists to receive a missing value.
     */
    protected boolean callsWithoutInputValue() {
        return false;
    }

    /**
     * Checks whether an event notification should be fired to downstream nodes due to:
     * <ul>
     *     <li>upstream nodes firing a notification</li>
     *     <li>update override firing</li>
     * </ul>
     * Requests from publish trigger are not included in this flag
     *
     * @return flag indicating fire a notification to child nodes for an upstream update change, not publish trigger
     */
    protected boolean executeUpdate() {
        if (resetOnlyCycle()) {
            return noteUpdate(false);
        }
        return noteUpdate((!overrideUpdateTrigger && inputStreamTriggered)
                | (overrideTriggered && (callsWithoutInputValue() || inputHasValue())));
    }

    /**
     * Applies an owed reset, and tells whether this cycle has a reset and no publication trigger, in which case the
     * cycle's input is discarded before anything is computed. Always false for a node that resets at once.
     */
    final boolean resetOnlyCycle() {
        if (!deferring) {
            return false;
        }
        applyPendingReset();
        return resetTriggered && !publicationTriggered;
    }

    protected final boolean reset() {
        return resetTriggered && statefulFunction;
    }

    @Override
    public void parallel() {
        parallelCandidate = true;
    }

    @Override
    public boolean parallelCandidate() {
        return parallelCandidate;
    }

    @Override
    public boolean hasChanged() {
        return dirtySupplier.getAsBoolean();
    }

    @OnParentUpdate("inputEventStream")
    public void inputUpdated(S inputEventStream) {
        applyPendingReset();
        inputDelivered = true;
        boolean record = deferring || !resetTriggered;
        inputStreamTriggered_1 = record;
        inputStreamTriggered = record;
    }

    @OnParentUpdate("updateTriggerNode")
    public void updateTriggerNodeUpdated(Object triggerNode) {
        applyPendingReset();
        overrideTriggered = true;
        publicationTriggered = true;
    }

    @OnParentUpdate("publishTriggerNode")
    public final void publishTriggerNodeUpdated(Object triggerNode) {
        applyPendingReset();
        publishTriggered = true;
        publicationTriggered = true;
    }

    @OnParentUpdate("publishTriggerOverrideNode")
    public final void publishTriggerOverrideNodeUpdated(Object triggerNode) {
        applyPendingReset();
        publishOverrideTriggered = true;
        publicationTriggered = true;
    }

    @OnParentUpdate("resetTriggerNode")
    public final void resetTriggerNodeUpdated(Object triggerNode) {
        applyPendingReset();
        resetTriggered = true;
        if (!deferring) {
            inputStreamTriggered = false;
            applyReset();
            if (isStatefulFunction()) {
                restartTimeGrid();
            }
        }
    }

    @Initialise
    public final void initialiseEventStream() {
        classifyInputs();
        overrideUpdateTrigger = updateTriggerNode != null;
        overridePublishTrigger = publishTriggerOverrideNode != null;
        deferring = ResetDeferral.defers(this, defersReset());
        dirtySupplier = dataFlowContext.getDirtyStateMonitor().dirtySupplier(this);
        if (failedCycleCleanUp == null) {
            failedCycleCleanUp = this::clearCycleFlags;
        }
        failedCycleRegistry = QueuedPayloadRegistry.reRegister(
                failedCycleRegistry, dataFlowContext.getEventDispatcher(), failedCycleCleanUp);
        initialise();
    }

    /** Works out the kind of each input again, for a node made without its constructor. */
    void classifyInputs() {
        inputKind = kindOf(inputEventStream);
    }

    /**
     * Clears the flags a cycle sets, when the processor discards a cycle that failed before this node's trigger ran.
     * A flag of a failed cycle then never fires a later one. The sticky input flags of a two-input node, which say an
     * input has delivered, are kept, and so is the node's state: nothing else is rolled back.
     */
    private void clearCycleFlags() {
        overrideTriggered = false;
        publishTriggered = false;
        publishOverrideTriggered = false;
        resetTriggered = false;
        inputStreamTriggered = false;
        publicationTriggered = false;
    }

    protected void initialise() {
        //NO-OP
    }

    protected void resetOperation() {
        //NO-OP
    }

    public Object getUpdateTriggerNode() {
        return updateTriggerNode;
    }

    public void setUpdateTriggerNode(Object updateTriggerNode) {
        this.updateTriggerNode = updateTriggerNode;
    }

    public Object getPublishTriggerNode() {
        return publishTriggerNode;
    }

    public void setPublishTriggerNode(Object publishTriggerNode) {
        this.publishTriggerNode = publishTriggerNode;
    }

    public Object getPublishTriggerOverrideNode() {
        return publishTriggerOverrideNode;
    }

    public void setPublishTriggerOverrideNode(Object publishTriggerOverrideNode) {
        this.publishTriggerOverrideNode = publishTriggerOverrideNode;
    }

    public Object getResetTriggerNode() {
        return resetTriggerNode;
    }

    public void setResetTriggerNode(Object resetTriggerNode) {
        this.resetTriggerNode = resetTriggerNode;
    }

    public S getInputEventStream() {
        return inputEventStream;
    }

    public boolean isOverrideTriggered() {
        return overrideTriggered;
    }

    public boolean isPublishTriggered() {
        return publishTriggered;
    }

    public MethodReferenceReflection getStreamFunction() {
        return streamFunction;
    }

    public boolean isStatefulFunction() {
        return statefulFunction;
    }

    public DataFlowContext getDataFlowContext() {
        return dataFlowContext;
    }

    public void setDataFlowContext(DataFlowContext dataFlowContext) {
        this.dataFlowContext = dataFlowContext;
    }

    /**
     * @param <R> Type of input stream for first argument
     * @param <Q> Type of input stream for second argument
     * @param <T> Output type of this stream
     * @param <S> The type of {@link FlowFunction} that wraps R
     * @param <U> The type of {@link FlowFunction} that wraps Q
     */
    public static abstract class AbstractBinaryEventStream<R, Q, T, S extends FlowFunction<R>, U extends FlowFunction<Q>>
            extends AbstractFlowFunction<R, T, S> {

        private final U inputEventStream_2;
        protected boolean inputStreamTriggered_2;
        /** Input 2 has delivered to this node at least once. */
        private transient boolean input2Delivered;
        /** What kind of value check input 2 needs, as for input 1. */
        @ToString.Exclude
        private transient byte input2Kind;

        public AbstractBinaryEventStream(
                S inputEventStream,
                @AssignToField("inputEventStream_2") U inputEventStream_2,
                MethodReferenceReflection methodReferenceReflection) {
            super(inputEventStream, methodReferenceReflection);
            this.inputEventStream_2 = inputEventStream_2;
            this.input2Kind = kindOf(inputEventStream_2);
        }

        public AbstractBinaryEventStream(
                S inputEventStream,
                @AssignToField("inputEventStream_2") U inputEventStream_2,
                MethodReferenceReflection methodReferenceReflection,
                MethodReferenceInfo methodReferenceInfo) {
            super(inputEventStream, methodReferenceReflection, methodReferenceInfo);
            this.inputEventStream_2 = inputEventStream_2;
            this.input2Kind = kindOf(inputEventStream_2);
        }

        protected boolean executeUpdate() {
            if (resetOnlyCycle()) {
                return noteUpdate(false);
            }
            // an input of this cycle drives the compute; the two input flags only say each input has a value
            return noteUpdate((!overrideUpdateTrigger && inputStreamTriggered && inputStreamTriggered_1
                    && inputStreamTriggered_2 && inputHasValue() && input2HasValue())
                    | (overrideTriggered && (callsWithoutInputValue()
                    || (inputHasValue() && input2HasValue()))));
        }

        protected boolean fireEventUpdateNotification() {
            boolean resetOnly = beginPublication();
            // an input publishes only a value computed from two inputs that both have one now
            boolean fireNotification = (!overridePublishTrigger && !overrideUpdateTrigger
                    && inputStreamTriggered_1 && inputStreamTriggered_2 && inputHasValue() && input2HasValue())
                    | (!overridePublishTrigger && overrideTriggered)
                    | publishOverrideTriggered
                    | publishTriggered
                    | resetOnly;
            endPublication(resetOnly);
            auditLog.info("fireNotification", fireNotification);
            return fireNotification && get() != null && hasValueToPublish();
        }

        @Override
        void classifyInputs() {
            super.classifyInputs();
            input2Kind = kindOf(inputEventStream_2);
        }

        /** Whether input 2 has a value, as {@link #inputHasValue()} tells for input 1. */
        final boolean input2HasValue() {
            return hasValue(input2Kind, inputEventStream_2, input2Delivered || !deferring());
        }

        public S getInputEventStream_1() {
            return getInputEventStream();
        }

        public U getInputEventStream_2() {
            return inputEventStream_2;
        }

        @OnParentUpdate("inputEventStream_2")
        public final void input2Updated(Object inputEventStream) {
            applyPendingReset();
            input2Delivered = true;
            boolean record = deferring() || !resetTriggered;
            inputStreamTriggered_2 = record;
            inputStreamTriggered = record;
        }

        @Override
        protected void initialise() {
            inputStreamTriggered_1 = getInputEventStream_1().hasDefaultValue();
            inputStreamTriggered_2 = getInputEventStream_2().hasDefaultValue();
        }
    }
}
