/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.function;

import com.telamin.fluxtion.runtime.annotations.NoTriggerReference;
import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.annotations.builder.AssignToField;
import com.telamin.fluxtion.runtime.flowfunction.DoubleFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.IntFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.LongFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.AbstractFlowFunction.AbstractBinaryEventStream;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableBiDoublePredicate;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableBiFunction;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableBiIntPredicate;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableBiLongPredicate;
import com.telamin.fluxtion.runtime.partition.MethodReferenceInfo;

public class FilterDynamicFlowFunction<T, A, S extends FlowFunction<T>, B extends FlowFunction<A>>
        extends AbstractBinaryEventStream<T, A, T, S, B> {

    /** Every input callback this class declares or inherits applies an owed reset first. */
    @Override
    protected boolean defersReset() {
        return true;
    }

    final SerializableBiFunction<T, A, Boolean> filterFunction;
    transient final String auditInfo;

    public FilterDynamicFlowFunction(@AssignToField("inputEventStream") S inputEventStream,
                                     @AssignToField("inputEventStream_2") B inputEventStream_2,
                                     SerializableBiFunction<T, A, Boolean> filterFunction) {
        super(inputEventStream, inputEventStream_2, filterFunction);
        this.filterFunction = filterFunction;
        auditInfo = filterFunction.method().getDeclaringClass().getSimpleName() + "->" + filterFunction.method().getName();
    }

    public FilterDynamicFlowFunction(@AssignToField("inputEventStream") S inputEventStream,
                                     @AssignToField("inputEventStream_2") B inputEventStream_2,
                                     SerializableBiFunction<T, A, Boolean> filterFunction,
                                     MethodReferenceInfo methodReferenceInfo) {
        super(inputEventStream, inputEventStream_2, filterFunction, methodReferenceInfo);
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
     * Tests the input against the second input when the filter computes and both have a value, keeping it if it
     * passes. Input publishes only a value that passed; a publish or publish-override trigger publishes the last value
     * that passed.
     */
    @OnTrigger
    public boolean filter() {
        boolean triggered = publishTriggered | publishOverrideTriggered;
        boolean filter = false;
        if (executeUpdate() && inputHasValue() && input2HasValue()) {
            T in = getInputEventStream().get();
            if (filterFunction.apply(in, secondArgument())) {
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

    public static class IntFilterDynamicFlowFunction
            extends AbstractBinaryEventStream<Integer, Integer, Integer, IntFlowFunction, IntFlowFunction>
            implements IntFlowFunction {

        /** Every input callback this class declares or inherits applies an owed reset first. */
        @Override
        protected boolean defersReset() {
            return true;
        }

        transient final String auditInfo;
        private final SerializableBiIntPredicate filterFunction;

        public IntFilterDynamicFlowFunction(@AssignToField("inputEventStream") IntFlowFunction inputEventStream,
                                            @AssignToField("inputEventStream_2") IntFlowFunction inputEventStream_2,
                                            SerializableBiIntPredicate filterFunction) {
            super(inputEventStream, inputEventStream_2, filterFunction);
            this.filterFunction = filterFunction;
            auditInfo = filterFunction.method().getDeclaringClass().getSimpleName() + "->" + filterFunction.method().getName();
        }

        public IntFilterDynamicFlowFunction(@AssignToField("inputEventStream") IntFlowFunction inputEventStream,
                                            @AssignToField("inputEventStream_2") IntFlowFunction inputEventStream_2,
                                            SerializableBiIntPredicate filterFunction,
                                            MethodReferenceInfo methodReferenceInfo) {
            super(inputEventStream, inputEventStream_2, filterFunction, methodReferenceInfo);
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
            if (executeUpdate() && inputHasValue() && input2HasValue()) {
                int in = getInputEventStream().getAsInt();
                if (filterFunction.apply(in, getInputEventStream_2().getAsInt())) {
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


    public static class DoubleFilterDynamicFlowFunction
            extends AbstractBinaryEventStream<Double, Double, Double, DoubleFlowFunction, DoubleFlowFunction>
            implements DoubleFlowFunction {

        /** Every input callback this class declares or inherits applies an owed reset first. */
        @Override
        protected boolean defersReset() {
            return true;
        }

        transient final String auditInfo;
        @NoTriggerReference
        private final SerializableBiDoublePredicate filterFunction;

        public DoubleFilterDynamicFlowFunction(@AssignToField("inputEventStream") DoubleFlowFunction inputEventStream,
                                               @AssignToField("inputEventStream_2") DoubleFlowFunction inputEventStream_2,
                                               SerializableBiDoublePredicate filterFunction) {
            super(inputEventStream, inputEventStream_2, filterFunction);
            this.filterFunction = filterFunction;
            auditInfo = filterFunction.method().getDeclaringClass().getSimpleName() + "->" + filterFunction.method().getName();
        }

        public DoubleFilterDynamicFlowFunction(@AssignToField("inputEventStream") DoubleFlowFunction inputEventStream,
                                               @AssignToField("inputEventStream_2") DoubleFlowFunction inputEventStream_2,
                                               SerializableBiDoublePredicate filterFunction,
                                               MethodReferenceInfo methodReferenceInfo) {
            super(inputEventStream, inputEventStream_2, filterFunction, methodReferenceInfo);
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
            if (executeUpdate() && inputHasValue() && input2HasValue()) {
                double in = getInputEventStream().getAsDouble();
                if (filterFunction.apply(in, getInputEventStream_2().getAsDouble())) {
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

    public static class LongFilterDynamicFlowFunction
            extends AbstractBinaryEventStream<Long, Long, Long, LongFlowFunction, LongFlowFunction>
            implements LongFlowFunction {

        /** Every input callback this class declares or inherits applies an owed reset first. */
        @Override
        protected boolean defersReset() {
            return true;
        }

        transient final String auditInfo;
        private final SerializableBiLongPredicate filterFunction;

        public LongFilterDynamicFlowFunction(@AssignToField("inputEventStream") LongFlowFunction inputEventStream,
                                             @AssignToField("inputEventStream_2") LongFlowFunction inputEventStream_2,
                                             SerializableBiLongPredicate filterFunction) {
            super(inputEventStream, inputEventStream_2, filterFunction);
            this.filterFunction = filterFunction;
            auditInfo = filterFunction.method().getDeclaringClass().getSimpleName() + "->" + filterFunction.method().getName();
        }

        public LongFilterDynamicFlowFunction(@AssignToField("inputEventStream") LongFlowFunction inputEventStream,
                                             @AssignToField("inputEventStream_2") LongFlowFunction inputEventStream_2,
                                             SerializableBiLongPredicate filterFunction,
                                             MethodReferenceInfo methodReferenceInfo) {
            super(inputEventStream, inputEventStream_2, filterFunction, methodReferenceInfo);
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
            if (executeUpdate() && inputHasValue() && input2HasValue()) {
                long in = getInputEventStream().getAsLong();
                if (filterFunction.apply(in, getInputEventStream_2().getAsLong())) {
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
