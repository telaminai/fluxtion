/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.function;

import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.annotations.builder.AssignToField;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableFunction;
import com.telamin.fluxtion.runtime.partition.MethodReferenceInfo;

public class FilterByPropertyFlowFunction<T, P, S extends FlowFunction<T>> extends AbstractFlowFunction<T, T, S> {

    /** Every input callback this class declares or inherits applies an owed reset first. */
    @Override
    protected boolean defersReset() {
        return true;
    }

    final SerializableFunction<P, Boolean> filterFunction;

    final SerializableFunction<T, P> propertyAccessor;

    transient final String auditInfo;

    public FilterByPropertyFlowFunction(
            S inputEventStream,
            @AssignToField("propertyAccessor") SerializableFunction<T, P> propertyAccessor,
            @AssignToField("filterFunction") SerializableFunction<P, Boolean> filterFunction) {
        super(inputEventStream, filterFunction);
        this.propertyAccessor = propertyAccessor;
        this.filterFunction = filterFunction;
        auditInfo = filterFunction.method().getDeclaringClass().getSimpleName() + "->" + filterFunction.method().getName();
    }

    public FilterByPropertyFlowFunction(
            S inputEventStream,
            @AssignToField("propertyAccessor") SerializableFunction<T, P> propertyAccessor,
            @AssignToField("filterFunction") SerializableFunction<P, Boolean> filterFunction,
            MethodReferenceInfo methodReferenceInfo) {
        super(inputEventStream, filterFunction, methodReferenceInfo);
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

    /** Tests the input's property as {@link FilterFlowFunction#filter()} tests the input. */
    @OnTrigger
    public boolean filter() {
        boolean triggered = publishTriggered | publishOverrideTriggered;
        boolean filter = false;
        if (executeUpdate() && inputHasValue()) {
            T in = getInputEventStream().get();
            if (filterFunction.apply(propertyAccessor.apply(in))) {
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
}