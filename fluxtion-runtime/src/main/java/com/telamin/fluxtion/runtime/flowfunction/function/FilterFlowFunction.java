/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.function;

import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.flowfunction.DoubleFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.IntFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.LongFlowFunction;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableDoubleFunction;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableFunction;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableIntFunction;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableLongFunction;
import com.telamin.fluxtion.runtime.partition.MethodReferenceInfo;

public class FilterFlowFunction<T, S extends FlowFunction<T>> extends AbstractFlowFunction<T, T, S> {

    /** Every input callback this class declares or inherits applies an owed reset first. */
    @Override
    protected boolean defersReset() {
        return true;
    }

    final SerializableFunction<T, Boolean> filterFunction;
    transient final String auditInfo;

    public FilterFlowFunction(S inputEventStream, SerializableFunction<T, Boolean> filterFunction) {
        super(inputEventStream, filterFunction);
        this.filterFunction = filterFunction;
        auditInfo = filterFunction.method().getDeclaringClass().getSimpleName() + "->" + filterFunction.method().getName();
    }

    public FilterFlowFunction(S inputEventStream, SerializableFunction<T, Boolean> filterFunction, MethodReferenceInfo methodReferenceInfo) {
        super(inputEventStream, filterFunction, methodReferenceInfo);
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

    /**
     * Tests the input when the filter computes and the input has a value, keeping it if it passes. Input publishes
     * only a value that passed; a publish or publish-override trigger publishes the last value that passed.
     */
    @OnTrigger
    public boolean filter() {
        boolean triggered = publishTriggered | publishOverrideTriggered;
        boolean filter = false;
        if (executeUpdate() && inputHasValue()) {
            T in = getInputEventStream().get();
            if (filterFunction.apply(in)) {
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


    public static class IntFilterFlowFunction extends AbstractFlowFunction<Integer, Integer, IntFlowFunction> implements IntFlowFunction {

        /** Every input callback this class declares or inherits applies an owed reset first. */
        @Override
        protected boolean defersReset() {
            return true;
        }

        final SerializableIntFunction<Boolean> filterFunction;
        transient final String auditInfo;

        public IntFilterFlowFunction(IntFlowFunction inputEventStream, SerializableIntFunction<Boolean> filterFunction) {
            super(inputEventStream, filterFunction);
            this.filterFunction = filterFunction;
            auditInfo = filterFunction.method().getDeclaringClass().getSimpleName() + "->" + filterFunction.method().getName();
        }

        public IntFilterFlowFunction(IntFlowFunction inputEventStream, SerializableIntFunction<Boolean> filterFunction, MethodReferenceInfo methodReferenceInfo) {
            super(inputEventStream, filterFunction, methodReferenceInfo);
            this.filterFunction = filterFunction;
            auditInfo = methodReferenceInfo.getAuditName();
        }


        /** The last input that passed, published by a publish trigger and read by children. */
        private transient int passed;
        private transient boolean hasPassed;

        /** A filter has a value only while a value that passed is held; a reset clears it. */
        @Override
        boolean hasValueNow() {
            return hasPassed;
        }

        /** A filter holds the last value that passed, which a reset clears. */
        @Override
        public boolean isStatefulFunction() {
            return true;
        }

        @Override
        protected void resetOperation() {
            passed = 0;
            hasPassed = false;
        }

        @OnTrigger
        public boolean filter() {
            boolean triggered = publishTriggered | publishOverrideTriggered;
            boolean filter = false;
            if (executeUpdate() && inputHasValue()) {
                int in = getInputEventStream().getAsInt();
                if (filterFunction.apply(in)) {
                    passed = in;
                    hasPassed = true;
                    filter = true;
                }
            }
            boolean fireNotification = fireEventUpdateNotification() & (filter | triggered) & hasPassed;
            auditLog.info("filterFunction", auditInfo);
            auditLog.info("filterPass", filter);
            auditLog.info("publishToChild", fireNotification);
            return fireNotification;
        }

        @Override
        public Integer get() {
            return getAsInt();
        }

        @Override
        public int getAsInt() {
            return passed;
        }
    }


    public static class DoubleFilterFlowFunction extends AbstractFlowFunction<Double, Double, DoubleFlowFunction> implements DoubleFlowFunction {

        /** Every input callback this class declares or inherits applies an owed reset first. */
        @Override
        protected boolean defersReset() {
            return true;
        }

        final SerializableDoubleFunction<Boolean> filterFunction;
        transient final String auditInfo;

        public DoubleFilterFlowFunction(DoubleFlowFunction inputEventStream, SerializableDoubleFunction<Boolean> filterFunction) {
            super(inputEventStream, filterFunction);
            this.filterFunction = filterFunction;
            auditInfo = filterFunction.method().getDeclaringClass().getSimpleName() + "->" + filterFunction.method().getName();
        }

        public DoubleFilterFlowFunction(DoubleFlowFunction inputEventStream, SerializableDoubleFunction<Boolean> filterFunction, MethodReferenceInfo methodReferenceInfo) {
            super(inputEventStream, filterFunction, methodReferenceInfo);
            this.filterFunction = filterFunction;
            auditInfo = methodReferenceInfo.getAuditName();
        }


        /** The last input that passed, published by a publish trigger and read by children. */
        private transient double passed;
        private transient boolean hasPassed;

        /** A filter has a value only while a value that passed is held; a reset clears it. */
        @Override
        boolean hasValueNow() {
            return hasPassed;
        }

        /** A filter holds the last value that passed, which a reset clears. */
        @Override
        public boolean isStatefulFunction() {
            return true;
        }

        @Override
        protected void resetOperation() {
            passed = 0;
            hasPassed = false;
        }

        @OnTrigger
        public boolean filter() {
            boolean triggered = publishTriggered | publishOverrideTriggered;
            boolean filter = false;
            if (executeUpdate() && inputHasValue()) {
                double in = getInputEventStream().getAsDouble();
                if (filterFunction.apply(in)) {
                    passed = in;
                    hasPassed = true;
                    filter = true;
                }
            }
            boolean fireNotification = fireEventUpdateNotification() & (filter | triggered) & hasPassed;
            auditLog.info("filterFunction", auditInfo);
            auditLog.info("filterPass", filter);
            auditLog.info("publishToChild", fireNotification);
            return fireNotification;
        }

        @Override
        public Double get() {
            return getAsDouble();
        }

        @Override
        public double getAsDouble() {
            return passed;
        }
    }


    public static class LongFilterFlowFunction extends AbstractFlowFunction<Long, Long, LongFlowFunction> implements LongFlowFunction {

        /** Every input callback this class declares or inherits applies an owed reset first. */
        @Override
        protected boolean defersReset() {
            return true;
        }

        final SerializableLongFunction<Boolean> filterFunction;
        transient final String auditInfo;

        public LongFilterFlowFunction(LongFlowFunction inputEventStream, SerializableLongFunction<Boolean> filterFunction) {
            super(inputEventStream, filterFunction);
            this.filterFunction = filterFunction;
            auditInfo = filterFunction.method().getDeclaringClass().getSimpleName() + "->" + filterFunction.method().getName();
        }

        public LongFilterFlowFunction(LongFlowFunction inputEventStream, SerializableLongFunction<Boolean> filterFunction, MethodReferenceInfo methodReferenceInfo) {
            super(inputEventStream, filterFunction, methodReferenceInfo);
            this.filterFunction = filterFunction;
            auditInfo = methodReferenceInfo.getAuditName();
        }


        /** The last input that passed, published by a publish trigger and read by children. */
        private transient long passed;
        private transient boolean hasPassed;

        /** A filter has a value only while a value that passed is held; a reset clears it. */
        @Override
        boolean hasValueNow() {
            return hasPassed;
        }

        /** A filter holds the last value that passed, which a reset clears. */
        @Override
        public boolean isStatefulFunction() {
            return true;
        }

        @Override
        protected void resetOperation() {
            passed = 0;
            hasPassed = false;
        }

        @OnTrigger
        public boolean filter() {
            boolean triggered = publishTriggered | publishOverrideTriggered;
            boolean filter = false;
            if (executeUpdate() && inputHasValue()) {
                long in = getInputEventStream().getAsLong();
                if (filterFunction.apply(in)) {
                    passed = in;
                    hasPassed = true;
                    filter = true;
                }
            }
            boolean fireNotification = fireEventUpdateNotification() & (filter | triggered) & hasPassed;
            auditLog.info("filterFunction", auditInfo);
            auditLog.info("filterPass", filter);
            auditLog.info("publishToChild", fireNotification);
            return fireNotification;
        }

        @Override
        public Long get() {
            return getAsLong();
        }

        @Override
        public long getAsLong() {
            return passed;
        }
    }

}
