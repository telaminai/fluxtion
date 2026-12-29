/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.function;

import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.annotations.builder.AssignToField;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.AbstractFlowFunction.AbstractBinaryEventStream;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableBiFunction;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableFunction;
import com.telamin.fluxtion.runtime.partition.MethodReferenceInfo;

public class FilterByPropertyDynamicFlowFunction<T, P, A, S extends FlowFunction<T>, B extends FlowFunction<A>>
        extends AbstractBinaryEventStream<T, A, T, S, B> {

    /** Every input callback this class declares or inherits applies an owed reset first. */
    @Override
    protected boolean defersReset() {
        return true;
    }

    private final SerializableFunction<T, P> propertyAccessor;
    private final SerializableBiFunction<P, A, Boolean> filterFunction;
    private transient final String auditInfo;

    public FilterByPropertyDynamicFlowFunction(@AssignToField("inputEventStream") S inputEventStream,
                                               SerializableFunction<T, P> propertyAccessor,
                                               @AssignToField("inputEventStream_2") B inputEventStream_2,
                                               SerializableBiFunction<P, A, Boolean> filterFunction) {
        super(inputEventStream, inputEventStream_2, filterFunction);
        this.propertyAccessor = propertyAccessor;
        this.filterFunction = filterFunction;
        auditInfo = filterFunction.method().getDeclaringClass().getSimpleName() + "->" + filterFunction.method().getName();
    }

    public FilterByPropertyDynamicFlowFunction(@AssignToField("inputEventStream") S inputEventStream,
                                               SerializableFunction<T, P> propertyAccessor,
                                               @AssignToField("inputEventStream_2") B inputEventStream_2,
                                               SerializableBiFunction<P, A, Boolean> filterFunction,
                                               MethodReferenceInfo methodReferenceInfo) {
        super(inputEventStream, inputEventStream_2, filterFunction, methodReferenceInfo);
        this.propertyAccessor = propertyAccessor;
        this.filterFunction = filterFunction;
        auditInfo = methodReferenceInfo.getAuditName();
    }


    /** The last input that passed, published by a publish trigger and read by children. */
    private transient T passed;

    /** A filter holds the last value that passed, which a reset clears. */
    @Override
    public boolean isStatefulFunction() {
        return true;
    }

    @Override
    protected void resetOperation() {
        passed = null;
    }

    /** Tests the input's property as {@link FilterDynamicFlowFunction#filter()} tests the input. */
    @OnTrigger
    public boolean filter() {
        boolean triggered = publishTriggered | publishOverrideTriggered;
        boolean filter = false;
        if (executeUpdate() && inputHasValue() && input2HasValue()) {
            T in = getInputEventStream().get();
            if (filterFunction.apply(propertyAccessor.apply(in), secondArgument())) {
                passed = in;
                filter = true;
            }
        }
        boolean fireNotification = fireEventUpdateNotification() & (filter | triggered);
        auditLog.info("filterFunction", auditInfo);
        auditLog.info("filterPass", filter);
        auditLog.info("publishToChild", fireNotification);
        return fireNotification;
    }

    @Override
    public T get() {
        return passed;
    }

    private A secondArgument() {
        return getInputEventStream_2().get();
    }
}