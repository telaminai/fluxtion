/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.builder.flowfunction;

import com.telamin.fluxtion.builder.generation.context.GenerationContextHolder;
import com.telamin.fluxtion.runtime.context.buildtime.GeneratorNodeCollection;
import com.telamin.fluxtion.runtime.flowfunction.TriggeredFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.MapFlowFunction.MapRef2RefFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.MapFlowFunction.MapRef2ToDoubleFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.MapFlowFunction.MapRef2ToIntFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.MapFlowFunction.MapRef2ToLongFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.NotifyFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.helpers.InternalEventDispatcher;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Peekers;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Predicates.PredicateWrapper;
import com.telamin.fluxtion.runtime.output.SinkPublisher;
import com.telamin.fluxtion.runtime.partition.LambdaReflection;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableBiFunction;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableConsumer;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableFunction;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableSupplier;
import lombok.Getter;

public abstract class AbstractFlowBuilder<T, B extends AbstractFlowBuilder<T, B>> {

    @Getter
    final TriggeredFlowFunction<T> eventStream;

    public AbstractFlowBuilder(TriggeredFlowFunction<T> eventStream) {
        GenerationContextHolder.ensureInlineContext();
        this.eventStream = eventStream;
    }

    protected abstract B connect(TriggeredFlowFunction<T> stream);

    /**
     * Marks the current node as a candidate for parallel execution. <b>Not honoured in this release:</b> the node
     * runs in sequence on the event thread, exactly as without this call, and the build warns with FLX-1048 naming
     * it. To run work at the same time, put it in a separate processor on its own thread and connect the processors
     * with events.
     *
     * @return this builder
     */
    public B parallel() {
        eventStream.parallel();
        return identity();
    }

    protected abstract <R> AbstractFlowBuilder<R, ?> connectMap(TriggeredFlowFunction<R> stream);

    protected abstract B identity();

    //TRIGGERS - START
    public B updateTrigger(Object updateTrigger) {
        TriggerSupport.requireHonoured(eventStream, TriggerSupport.UPDATE);
        eventStream.setUpdateTriggerNode(StreamHelper.getSource(updateTrigger));
        return identity();
    }

    public B updateTrigger(Object... publishTrigger) {
        TriggerSupport.requireHonoured(eventStream, TriggerSupport.UPDATE);
        eventStream.setUpdateTriggerNode(PredicateBuilder.anyTriggered(publishTrigger));
        return identity();
    }

    public B publishTrigger(Object publishTrigger) {
        TriggerSupport.requireHonoured(eventStream, TriggerSupport.PUBLISH);
        eventStream.setPublishTriggerNode(StreamHelper.getSource(publishTrigger));
        return identity();
    }

    public B publishTrigger(Object... publishTrigger) {
        TriggerSupport.requireHonoured(eventStream, TriggerSupport.PUBLISH);
        eventStream.setPublishTriggerNode(PredicateBuilder.anyTriggered(publishTrigger));
        return identity();
    }

    public B publishTriggerOverride(Object publishTrigger) {
        TriggerSupport.requireHonoured(eventStream, TriggerSupport.PUBLISH_OVERRIDE);
        eventStream.setPublishTriggerOverrideNode(StreamHelper.getSource(publishTrigger));
        return identity();
    }

    public B publishTriggerOverride(Object... publishTrigger) {
        TriggerSupport.requireHonoured(eventStream, TriggerSupport.PUBLISH_OVERRIDE);
        eventStream.setPublishTriggerOverrideNode(PredicateBuilder.anyTriggered(publishTrigger));
        return identity();
    }

    /**
     * Resets this node's state when {@code resetTrigger} fires. In a cycle that also has a publish, publish-override
     * or update trigger, the node publishes the cycle's value first and is reset before its next input; until then
     * {@code get()} returns the published value. A reset alone discards the cycle's input and publishes the reset
     * value.
     */
    public B resetTrigger(Object resetTrigger) {
        TriggerSupport.requireHonoured(eventStream, TriggerSupport.RESET);
        eventStream.setResetTriggerNode(StreamHelper.getSource(resetTrigger));
        return identity();
    }

    public B resetTrigger(Object... publishTrigger) {
        TriggerSupport.requireHonoured(eventStream, TriggerSupport.RESET);
        eventStream.setResetTriggerNode(PredicateBuilder.anyTriggered(publishTrigger));
        return identity();
    }

    //FILTERS - START
    public B filter(SerializableFunction<T, Boolean> filterFunction) {
        return connect(new com.telamin.fluxtion.runtime.flowfunction.function.FilterFlowFunction<>(eventStream, filterFunction));
    }

    public B filter(SerializableSupplier<Boolean> filterFunction) {
        PredicateWrapper predicate = GeneratorNodeCollection.service().addOrReuse(new PredicateWrapper(filterFunction));
        return filter(predicate::test);
    }

    public <P> B filterByProperty(SerializableFunction<T, P> accessor, SerializableFunction<P, Boolean> filterFunction) {
        return connect(new com.telamin.fluxtion.runtime.flowfunction.function.FilterByPropertyFlowFunction<>(eventStream, accessor, filterFunction));
    }

    public <S> B filter(
            SerializableBiFunction<T, S, Boolean> predicate,
            FlowBuilder<S> secondArgument) {
        return connect(
                new com.telamin.fluxtion.runtime.flowfunction.function.FilterDynamicFlowFunction<>(eventStream, secondArgument.eventStream, predicate));
    }

    public <S> B filter(
            SerializableBiFunction<T, Integer, Boolean> predicate,
            IntFlowBuilder secondArgument) {
        return connect(
                new com.telamin.fluxtion.runtime.flowfunction.function.FilterDynamicFlowFunction<>(eventStream, secondArgument.eventStream, predicate));
    }

    public <S> B filter(
            SerializableBiFunction<T, Double, Boolean> predicate,
            DoubleFlowBuilder secondArgument) {
        return connect(
                new com.telamin.fluxtion.runtime.flowfunction.function.FilterDynamicFlowFunction<>(eventStream, secondArgument.eventStream, predicate));
    }

    public <S> B filter(
            SerializableBiFunction<T, Long, Boolean> predicate,
            LongFlowBuilder secondArgument) {
        return connect(
                new com.telamin.fluxtion.runtime.flowfunction.function.FilterDynamicFlowFunction<>(eventStream, secondArgument.eventStream, predicate));
    }

    public <P, S> B filterByProperty(
            SerializableBiFunction<P, S, Boolean> predicate,
            SerializableFunction<T, P> accessor,
            FlowBuilder<S> secondArgument) {
        return connect(
                new com.telamin.fluxtion.runtime.flowfunction.function.FilterByPropertyDynamicFlowFunction<>(eventStream, accessor, secondArgument.eventStream, predicate));
    }

    public <P, S> B filterByProperty(
            SerializableBiFunction<P, Integer, Boolean> predicate,
            SerializableFunction<T, P> accessor,
            IntFlowBuilder secondArgument) {
        return connect(
                new com.telamin.fluxtion.runtime.flowfunction.function.FilterByPropertyDynamicFlowFunction<>(eventStream, accessor, secondArgument.eventStream, predicate));
    }

    public <P, S> B filterByProperty(
            SerializableBiFunction<P, Double, Boolean> predicate,
            SerializableFunction<T, P> accessor,
            DoubleFlowBuilder secondArgument) {
        return connect(
                new com.telamin.fluxtion.runtime.flowfunction.function.FilterByPropertyDynamicFlowFunction<>(eventStream, accessor, secondArgument.eventStream, predicate));
    }

    public <P, S> B filterByProperty(
            SerializableBiFunction<P, Long, Boolean> predicate,
            SerializableFunction<T, P> accessor,
            LongFlowBuilder secondArgument) {
        return connect(
                new com.telamin.fluxtion.runtime.flowfunction.function.FilterByPropertyDynamicFlowFunction<>(eventStream, accessor, secondArgument.eventStream, predicate));
    }


    //MAPPING
    protected <R, E> E mapOnNotifyBase(R target) {
        return (E) connectMap(new com.telamin.fluxtion.runtime.flowfunction.function.MapOnNotifyFlowFunction<>(eventStream, target));
    }

    protected <R, E> E mapBase(SerializableFunction<T, R> mapFunction) {
        return (E) connectMap(new MapRef2RefFlowFunction<>(eventStream, mapFunction));
    }


    //MAP TO PRIMITIVES

    //OUTPUTS - START
    @SafeVarargs
    public final B push(SerializableConsumer<T>... pushFunctions) {
        B target = null;
        for (SerializableConsumer<T> pushFunction : pushFunctions) {
            target = connect(new com.telamin.fluxtion.runtime.flowfunction.function.PushFlowFunction<>(eventStream, pushFunction));
        }
        return target;
    }

    public B sink(String sinkId) {
        SinkPublisher<T> publisher = GeneratorNodeCollection.service().addOrReuse(new SinkPublisher<>(sinkId));
        return push(publisher::publish);
    }

    public B notify(Object target) {
        GeneratorNodeCollection.service().add(target);
        return connect(new NotifyFlowFunction<>(eventStream, target));
    }

    public B processAsNewGraphEvent() {
        return connect(new com.telamin.fluxtion.runtime.flowfunction.function.PeekFlowFunction<>(
                eventStream, new InternalEventDispatcher()::dispatchToGraph));
    }

    public B peek(SerializableConsumer<T> peekFunction) {
        return connect(new com.telamin.fluxtion.runtime.flowfunction.function.PeekFlowFunction<>(eventStream, peekFunction));
    }

    public <R> B console(String in, SerializableFunction<T, R> transformFunction) {
        peek(Peekers.console(in, transformFunction));
        return identity();
    }

    public B console(String in) {
        return console(in, null);
    }

    public B console() {
        return console("{}");
    }

    /**
     * Pass-through tap that emits structured key/value entries to the graph audit log on each trigger.
     * The {@code auditEmitter} receives this tap's injected {@link com.telamin.fluxtion.runtime.audit.EventLogger}
     * plus the streamed value and writes the desired keys at the desired severity, e.g.
     * {@code (log, t) -> log.info("symbol", t.symbol())}. Observation only — the value flows downstream
     * unchanged. The entry severity is the emitter's choice ({@code log.info/debug/…}); the host-configured
     * audit level is the filter. Use a named method reference so the construct regenerates under AOT.
     */
    public B auditLog(LambdaReflection.SerializableBiConsumer<com.telamin.fluxtion.runtime.audit.EventLogger, T> auditEmitter) {
        return connect(new com.telamin.fluxtion.runtime.flowfunction.function.AuditLogFlowFunction<>(
                eventStream, auditEmitter));
    }

    public IntFlowBuilder mapToInt(LambdaReflection.SerializableToIntFunction<T> mapFunction) {
        return new IntFlowBuilder(new MapRef2ToIntFlowFunction<>(eventStream, mapFunction));
    }

    public DoubleFlowBuilder mapToDouble(LambdaReflection.SerializableToDoubleFunction<T> mapFunction) {
        return new DoubleFlowBuilder(new MapRef2ToDoubleFlowFunction<>(eventStream, mapFunction));
    }

    public LongFlowBuilder mapToLong(LambdaReflection.SerializableToLongFunction<T> mapFunction) {
        return new LongFlowBuilder(new MapRef2ToLongFlowFunction<>(eventStream, mapFunction));
    }

    //META-DATA
    public B id(String nodeId) {
        GeneratorNodeCollection.service().add(eventStream, nodeId);
        return identity();
    }
}
