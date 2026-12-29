/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.function;

import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.annotations.builder.AssignToField;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.partition.LambdaReflection;

/**
 * Lookup a value from a memeber variable on the source
 *
 * @param <R> Type of input stream
 * @param <T> Output type of this stream
 * @param <S> The type of {@link FlowFunction} that wraps R
 */
public class LookupFlowFunction<R, T, S extends FlowFunction<R>, I, L> extends AbstractFlowFunction<R, T, S> {

    /** Every input callback this class declares or inherits applies an owed reset first. */
    @Override
    protected boolean defersReset() {
        return true;
    }

    private final LambdaReflection.SerializableBiFunction<R, L, T> mapFunction;
    private final LambdaReflection.SerializableFunction<I, L> lookupFunction;
    private final LambdaReflection.SerializableFunction<R, I> lookupKeyFunction;
    private T streamOutputValue;

    public LookupFlowFunction(S inputEventStream,
                              @AssignToField("lookupKeyFunction")
                              LambdaReflection.SerializableFunction<R, I> lookupKeyFunction,
                              @AssignToField("lookupFunction")
                              LambdaReflection.SerializableFunction<I, L> lookupFunction,
                              @AssignToField("mapFunction")
                              LambdaReflection.SerializableBiFunction<R, L, T> methodReferenceReflection
    ) {
        super(inputEventStream, methodReferenceReflection);
        this.mapFunction = methodReferenceReflection;
        this.lookupKeyFunction = lookupKeyFunction;
        this.lookupFunction = lookupFunction;
    }

    /**
     * Applies the key, lookup and map functions when the input updates, or on an update trigger, and the input has a
     * value. Publishes what a found key produced, or the last value on a publish or publish-override trigger.
     */
    @OnTrigger
    public boolean applyLookup() {
        I lookupKey = null;
        if (executeUpdate() && inputHasValue()) {
            R streamValue = getInputEventStream().get();
            lookupKey = lookupKeyFunction.apply(streamValue);
            if (lookupKey != null) {
                L lookupValue = lookupFunction.apply(lookupKey);
                streamOutputValue = mapFunction.apply(streamValue, lookupValue);
            }
        }
        boolean filter = isPublishTriggered() || publishOverrideTriggered || lookupKey != null;
        boolean fireNotification = filter & fireEventUpdateNotification();
//        auditLog.info("filterFunction", auditInfo);
        auditLog.info("foundLookupValue", filter);
        auditLog.info("publishToChild", fireNotification);
        return fireNotification;
    }

    @Override
    public T get() {
        return streamOutputValue;
    }
}
