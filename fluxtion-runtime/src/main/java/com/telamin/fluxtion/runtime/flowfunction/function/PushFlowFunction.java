/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.function;

import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.annotations.PushReference;
import com.telamin.fluxtion.runtime.flowfunction.DoubleFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.IntFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.LongFlowFunction;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableConsumer;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableDoubleConsumer;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableIntConsumer;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableLongConsumer;
import com.telamin.fluxtion.runtime.partition.MethodReferenceInfo;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@EqualsAndHashCode(callSuper = true)
@ToString
public class PushFlowFunction<T, S extends FlowFunction<T>> extends AbstractFlowFunction<T, T, S> {

    /** Every input callback this class declares or inherits applies an owed reset first. */
    @Override
    protected boolean defersReset() {
        return true;
    }

    @PushReference
    private final SerializableConsumer<T> eventStreamConsumer;
    private transient final String auditInfo;

    public PushFlowFunction(S inputEventStream, SerializableConsumer<T> eventStreamConsumer) {
        super(inputEventStream, null);
        this.eventStreamConsumer = eventStreamConsumer;
        ReceiverRegistration.registerIfBound(eventStreamConsumer);
        auditInfo = eventStreamConsumer.method().getDeclaringClass().getSimpleName() + "->" + eventStreamConsumer.method().getName();
    }

    public PushFlowFunction(S inputEventStream, SerializableConsumer<T> eventStreamConsumer, MethodReferenceInfo methodReferenceInfo) {
        super(inputEventStream, null, methodReferenceInfo);
        this.eventStreamConsumer = eventStreamConsumer;
        auditInfo = methodReferenceInfo.getAuditName();
    }

    /**
     * Pushes the input's value to the consumer when the node computes. It publishes only while its input has a value,
     * so a reset upstream that cleared the input publishes nothing here.
     */
    @OnTrigger
    public boolean push() {
        auditLog.info("pushTarget", auditInfo);
        if (executeUpdate()) {
            eventStreamConsumer.accept(get());
        }
        return fireEventUpdateNotification() && inputHasValue();
    }

    /** A push passes its input on, so it has a value while its input has one. */
    @Override
    boolean hasValueNow() {
        return inputHasValue();
    }

    @Override
    public T get() {
        return getInputEventStream().get();
    }

    @EqualsAndHashCode(callSuper = true)
    @ToString
    public static class IntPushFlowFunction extends AbstractFlowFunction<Integer, Integer, IntFlowFunction> implements IntFlowFunction {

        /** Every input callback this class declares or inherits applies an owed reset first. */
        @Override
        protected boolean defersReset() {
            return true;
        }

        @PushReference
        private final SerializableIntConsumer intConsumer;
        private transient final String auditInfo;

        public IntPushFlowFunction(IntFlowFunction inputEventStream, SerializableIntConsumer intConsumer) {
            super(inputEventStream, null);
            this.intConsumer = intConsumer;
            ReceiverRegistration.registerIfBound(intConsumer);
            auditInfo = intConsumer.method().getDeclaringClass().getSimpleName() + "->" + intConsumer.method().getName();
        }

        public IntPushFlowFunction(IntFlowFunction inputEventStream, SerializableIntConsumer intConsumer, MethodReferenceInfo methodReferenceInfo) {
            super(inputEventStream, null, methodReferenceInfo);
            this.intConsumer = intConsumer;
            auditInfo = methodReferenceInfo.getAuditName();
        }

        @OnTrigger
        public boolean push() {
            auditLog.info("pushTarget", auditInfo);
            if (executeUpdate()) {
                intConsumer.accept(getAsInt());
            }
            return fireEventUpdateNotification() && inputHasValue();
        }

        /** A push passes its input on, so it has a value while its input has one. */
        @Override
        boolean hasValueNow() {
            return inputHasValue();
        }

        @Override
        public int getAsInt() {
            return getInputEventStream().getAsInt();
        }

        @Override
        public Integer get() {
            return getAsInt();
        }
    }

    @EqualsAndHashCode(callSuper = true)
    @ToString
    public static class DoublePushFlowFunction extends AbstractFlowFunction<Double, Double, DoubleFlowFunction> implements DoubleFlowFunction {

        /** Every input callback this class declares or inherits applies an owed reset first. */
        @Override
        protected boolean defersReset() {
            return true;
        }

        @PushReference
        private final SerializableDoubleConsumer intConsumer;
        private transient final String auditInfo;

        public DoublePushFlowFunction(DoubleFlowFunction inputEventStream, SerializableDoubleConsumer intConsumer) {
            super(inputEventStream, null);
            this.intConsumer = intConsumer;
            ReceiverRegistration.registerIfBound(intConsumer);
            auditInfo = intConsumer.method().getDeclaringClass().getSimpleName() + "->" + intConsumer.method().getName();
        }

        public DoublePushFlowFunction(DoubleFlowFunction inputEventStream, SerializableDoubleConsumer intConsumer, MethodReferenceInfo methodReferenceInfo) {
            super(inputEventStream, null, methodReferenceInfo);
            this.intConsumer = intConsumer;
            auditInfo = methodReferenceInfo.getAuditName();
        }

        @OnTrigger
        public boolean push() {
            auditLog.info("pushTarget", auditInfo);
            if (executeUpdate()) {
                intConsumer.accept(getAsDouble());
            }
            return fireEventUpdateNotification() && inputHasValue();
        }

        /** A push passes its input on, so it has a value while its input has one. */
        @Override
        boolean hasValueNow() {
            return inputHasValue();
        }

        @Override
        public double getAsDouble() {
            return getInputEventStream().getAsDouble();
        }

        @Override
        public Double get() {
            return getAsDouble();
        }
    }

    @EqualsAndHashCode(callSuper = true)
    @ToString
    public static class LongPushFlowFunction extends AbstractFlowFunction<Long, Long, LongFlowFunction> implements LongFlowFunction {

        /** Every input callback this class declares or inherits applies an owed reset first. */
        @Override
        protected boolean defersReset() {
            return true;
        }

        @PushReference
        private final SerializableLongConsumer intConsumer;
        private transient final String auditInfo;

        public LongPushFlowFunction(LongFlowFunction inputEventStream, SerializableLongConsumer intConsumer) {
            super(inputEventStream, null);
            this.intConsumer = intConsumer;
            ReceiverRegistration.registerIfBound(intConsumer);
            auditInfo = intConsumer.method().getDeclaringClass().getSimpleName() + "->" + intConsumer.method().getName();
        }

        public LongPushFlowFunction(LongFlowFunction inputEventStream, SerializableLongConsumer intConsumer, MethodReferenceInfo methodReferenceInfo) {
            super(inputEventStream, null, methodReferenceInfo);
            this.intConsumer = intConsumer;
            auditInfo = methodReferenceInfo.getAuditName();
        }

        @OnTrigger
        public boolean push() {
            auditLog.info("pushTarget", auditInfo);
            if (executeUpdate()) {
                intConsumer.accept(getAsLong());
            }
            return fireEventUpdateNotification() && inputHasValue();
        }

        /** A push passes its input on, so it has a value while its input has one. */
        @Override
        boolean hasValueNow() {
            return inputHasValue();
        }

        @Override
        public long getAsLong() {
            return getInputEventStream().getAsLong();
        }

        @Override
        public Long get() {
            return getAsLong();
        }
    }
}
