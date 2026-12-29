/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.function;

import com.telamin.fluxtion.runtime.annotations.Initialise;
import com.telamin.fluxtion.runtime.annotations.OnParentUpdate;
import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.callback.QueuedPayloadOwner;
import com.telamin.fluxtion.runtime.callback.QueuedPayloadRegistry;
import com.telamin.fluxtion.runtime.flowfunction.FlowSupplier;
import com.telamin.fluxtion.runtime.flowfunction.TriggeredFlowFunction;
import com.telamin.fluxtion.runtime.node.BaseNode;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

@Getter
@Setter
public abstract class BaseFlowNode<T> extends BaseNode implements TriggeredFlowFunction<T> {

    protected transient boolean overrideUpdateTrigger;
    protected transient boolean overridePublishTrigger;
    protected transient boolean inputStreamTriggered;
    protected transient boolean overrideTriggered;
    protected transient boolean publishTriggered;
    protected transient boolean publishOverrideTriggered;
    protected transient boolean resetTriggered;
    private Object updateTriggerNode;
    private Object publishTriggerNode;
    private Object publishTriggerOverrideNode;
    private Object resetTriggerNode;
    private BooleanSupplier dirtySupplier;
    protected List<FlowSupplier<?>> inputs = new ArrayList<>();
    private final transient Set<FlowSupplier<?>> requiredSet = new HashSet<>();
    private transient boolean allTriggersUpdated = false;
    /** Clears this node's cycle flags when the processor discards a failed cycle; created once, at the first init. */
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private transient QueuedPayloadOwner failedCycleCleanUp;
    /** The dispatcher {@link #failedCycleCleanUp} is registered with, or null. */
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private transient Object failedCycleRegistry;
    /** The inputs that have delivered to this node at least once; a primitive input has a value only from then on. */
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private final transient Set<FlowSupplier<?>> deliveredSet = new HashSet<>();
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private transient boolean allInputsDelivered;
    /** {@link #executeUpdate()} has let this node compute, or a reset has given it its reset value. */
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private transient boolean hasComputed;
    /** An update, publish or publish-override trigger fired this cycle: a reset in it comes after the publication. */
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private transient boolean publicationTriggered;
    /** A reset owed by a cycle that published first; applied before this node takes its next input or trigger. */
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private transient boolean resetPending;
    /** This node defers its resets; decided once at init, see {@link #defersReset()}. */
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private transient boolean deferring;

    @Initialise
    public final void initialiseEventStream() {
        overrideUpdateTrigger = updateTriggerNode != null;
        overridePublishTrigger = publishTriggerOverrideNode != null;
        deferring = ResetDeferral.defers(this, defersReset());
        dirtySupplier = getContext().getDirtyStateMonitor().dirtySupplier(this);
        requiredSet.addAll(inputs);
        if (failedCycleCleanUp == null) {
            failedCycleCleanUp = this::clearCycleFlags;
        }
        failedCycleRegistry = QueuedPayloadRegistry.reRegister(
                failedCycleRegistry, getContext().getEventDispatcher(), failedCycleCleanUp);
        initialise();
    }

    /**
     * Clears the flags a cycle sets, when the processor discards a cycle that failed before this node's trigger ran.
     * A flag of a failed cycle then never fires a later one; the node's state is not rolled back.
     */
    private void clearCycleFlags() {
        overrideTriggered = false;
        publishTriggered = false;
        publishOverrideTriggered = false;
        resetTriggered = false;
        inputStreamTriggered = false;
        publicationTriggered = false;
    }

    /**
     * Whether a reset that fires together with an update, publish or publish-override trigger is applied after the
     * cycle's publication instead of at once. False here: a subclass keeps the immediate reset unless it overrides
     * this, which is only safe when every input callback it declares calls {@link #applyPendingReset()} first.
     * The runtime's multi-argument push returns true. A class outside the runtime defers only when it, or one of its
     * own superclasses, overrides this. Read once, when the node initialises.
     */
    protected boolean defersReset() {
        return false;
    }

    /** Applies a reset owed by an earlier cycle that published before resetting; call before taking new input. */
    protected final void applyPendingReset() {
        if (resetPending) {
            resetPending = false;
            applyReset();
        }
    }

    private void applyReset() {
        if (isStatefulFunction()) {
            resetOperation();
            hasComputed = true;
        }
        requiredSet.addAll(inputs);
    }

    protected void initialise() {
        //NO-OP
    }

    protected abstract boolean isStatefulFunction();

    @Override
    public boolean parallelCandidate() {
        return false;
    }

    @OnParentUpdate("inputs")
    public void inputUpdated(FlowSupplier<?> inputEventStream) {
        applyPendingReset();
        if (!allInputsDelivered) {
            deliveredSet.add(inputEventStream);
            allInputsDelivered = deliveredSet.containsAll(inputs);
        }
        if (!allTriggersUpdated) {
            requiredSet.remove(inputEventStream);
            allTriggersUpdated = requiredSet.isEmpty();
        }
        inputStreamTriggered = (deferring || !resetTriggered) & allTriggersUpdated;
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
        }
    }

    protected abstract void resetOperation();

    /**
     * Runs the operation when an input updates, once every input has delivered, or on an update trigger once every
     * input has a value. Publishes nothing until the operation has run or a reset has given the node its reset value.
     */
    @OnTrigger
    public final boolean trigger() {
        if (executeUpdate()) {
            auditLog.info("invokeTriggerOperation", true);
            triggerOperation();
        } else {
            auditLog.info("invokeTriggerOperation", false);
        }
        return fireEventUpdateNotification();
    }

    protected abstract void triggerOperation();

    /**
     * Checks whether an event notification should be fired to downstream nodes. This can be due to any upstream trigger
     * firing including:
     * <ul>
     *     <li>upstream nodes firing a notification</li>
     *     <li>publish trigger firing</li>
     *     <li>update override firing</li>
     * </ul>
     *
     * @return flag indicating fire a notification to child nodes for any upstream change
     */
    protected boolean fireEventUpdateNotification() {
        boolean resetOnly = resetTriggered && (!deferring || !publicationTriggered);
        if (resetOnly && deferring) {
            applyReset();
            inputStreamTriggered = false;
        }
        boolean fireNotification = (!overridePublishTrigger && !overrideUpdateTrigger && inputStreamTriggered)
                | (!overridePublishTrigger && overrideTriggered)
                | publishOverrideTriggered
                | publishTriggered
                | resetOnly;
        resetPending = resetTriggered && !resetOnly;
        clearCycleFlags();
        auditLog.info("fireNotification", fireNotification);
        return fireNotification && get() != null && (hasComputed || hasDefaultValue());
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
        if (deferring) {
            applyPendingReset();
            if (resetTriggered && !publicationTriggered) {
                return false;
            }
        }
        boolean update = (!overrideUpdateTrigger && inputStreamTriggered && inputsHaveValues())
                | (overrideTriggered && inputsHaveValues());
        hasComputed |= update;
        return update;
    }

    /**
     * Whether every input has a value: a reference input when it is not null, a primitive one once it delivered, and
     * a flow function of the runtime only while it has a value now. A node that does not defer resets may record its
     * inputs in its own input callback, so for it a primitive input counts as delivered.
     */
    private boolean inputsHaveValues() {
        boolean assumeDelivered = allInputsDelivered || !deferring;
        for (FlowSupplier<?> input : inputs) {
            if (!AbstractFlowFunction.hasValue(input, assumeDelivered || deliveredSet.contains(input))) {
                return false;
            }
        }
        return true;
    }

    /** Whether this node has a value for a reader now: once it has computed, holds its reset value or has a default. */
    final boolean hasValueNow() {
        return hasComputed || hasDefaultValue();
    }

    @Override
    public void parallel() {

    }

    @Override
    public boolean hasChanged() {
        return dirtySupplier.getAsBoolean();
    }
}
