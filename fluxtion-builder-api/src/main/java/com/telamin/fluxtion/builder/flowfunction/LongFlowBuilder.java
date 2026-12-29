/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.builder.flowfunction;

import com.telamin.fluxtion.builder.generation.context.GenerationContextHolder;
import com.telamin.fluxtion.runtime.context.buildtime.GeneratorNodeCollection;
import com.telamin.fluxtion.runtime.flowfunction.LongFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.LongFlowSupplier;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.AggregateLongFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.FixSizedSlidingWindow;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.TimedSlidingWindow;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.TumblingWindow.TumblingLongWindowStream;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive.AggregateLongFlowFunctionWrapper;
import com.telamin.fluxtion.runtime.flowfunction.function.BinaryMapFlowFunction.BinaryMapToLongFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.FilterDynamicFlowFunction.LongFilterDynamicFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.FilterFlowFunction.LongFilterFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.MapFlowFunction.MapLong2RefFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.MapFlowFunction.MapLong2ToDoubleFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.MapFlowFunction.MapLong2ToIntFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.MapFlowFunction.MapLong2ToLongFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.MapOnNotifyFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.NotifyFlowFunction.LongNotifyFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.PeekFlowFunction.LongPeekFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.PushFlowFunction.LongPushFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.helpers.DefaultValue;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Peekers;
import com.telamin.fluxtion.runtime.output.SinkPublisher;
import com.telamin.fluxtion.runtime.partition.LambdaReflection;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.*;

public class LongFlowBuilder implements FlowDataSupplier<LongFlowSupplier> {

    final LongFlowFunction eventStream;

    LongFlowBuilder(LongFlowFunction eventStream) {
        GenerationContextHolder.ensureInlineContext();
        GeneratorNodeCollection.service().add(eventStream);
        this.eventStream = eventStream;
    }

    public LongFlowSupplier flowSupplier() {
        return eventStream;
    }

    /**
     * Marks the current node as a candidate for parallel execution. <b>Not honoured in this release:</b> the node
     * runs in sequence on the event thread, exactly as without this call, and the build warns with FLX-1048 naming
     * it. To run work at the same time, put it in a separate processor on its own thread and connect the processors
     * with events.
     *
     * @return this builder
     */
    public LongFlowBuilder parallel() {
        eventStream.parallel();
        return this;
    }

    //TRIGGERS - START
    public LongFlowBuilder updateTrigger(Object updateTrigger) {
        TriggerSupport.requireHonoured(eventStream, TriggerSupport.UPDATE).setUpdateTriggerNode(StreamHelper.getSource(updateTrigger));
        return this;
    }

    public LongFlowBuilder publishTrigger(Object publishTrigger) {
        TriggerSupport.requireHonoured(eventStream, TriggerSupport.PUBLISH).setPublishTriggerNode(StreamHelper.getSource(publishTrigger));
        return this;
    }

    public LongFlowBuilder publishTriggerOverride(Object publishTrigger) {
        TriggerSupport.requireHonoured(eventStream, TriggerSupport.PUBLISH_OVERRIDE).setPublishTriggerOverrideNode(StreamHelper.getSource(publishTrigger));
        return this;
    }

    public LongFlowBuilder resetTrigger(Object resetTrigger) {
        TriggerSupport.requireHonoured(eventStream, TriggerSupport.RESET).setResetTriggerNode(StreamHelper.getSource(resetTrigger));
        return this;
    }

    public LongFlowBuilder filter(SerializableLongFunction<Boolean> filterFunction) {
        return new LongFlowBuilder(new LongFilterFlowFunction(eventStream, filterFunction));
    }

    public <S> LongFlowBuilder filter(
            SerializableBiLongPredicate predicate,
            LongFlowBuilder secondArgument) {
        return new LongFlowBuilder(
                new LongFilterDynamicFlowFunction(eventStream, secondArgument.eventStream, predicate));
    }

    public LongFlowBuilder defaultValue(long defaultValue) {
        return map(new DefaultValue.DefaultLong(defaultValue)::getOrDefault);
    }

    //PROCESSING - START
    public LongFlowBuilder map(SerializableLongUnaryOperator int2IntFunction) {
        return new LongFlowBuilder(new MapLong2ToLongFlowFunction(eventStream, int2IntFunction));
    }

    public LongFlowBuilder mapBiFunction(SerializableBiLongFunction int2IntFunction, LongFlowBuilder stream2Builder) {
        return new LongFlowBuilder(
                new BinaryMapToLongFlowFunction<>(
                        eventStream, stream2Builder.eventStream, int2IntFunction)
        );
    }

    public LongFlowBuilder mapBi(LongFlowBuilder stream2Builder, SerializableBiLongFunction int2IntFunction) {
        return mapBiFunction(int2IntFunction, stream2Builder);
    }

    public <F extends AggregateLongFlowFunction<F>> LongFlowBuilder aggregate(
            SerializableSupplier<F> aggregateFunction) {
        return new LongFlowBuilder(new AggregateLongFlowFunctionWrapper<>(eventStream, aggregateFunction));
    }

    public <F extends AggregateLongFlowFunction<F>> LongFlowBuilder tumblingAggregate(
            SerializableSupplier<F> aggregateFunction, int bucketSizeMillis) {
        return new LongFlowBuilder(
                new TumblingLongWindowStream<>(eventStream, aggregateFunction, bucketSizeMillis));
    }

    public <F extends AggregateLongFlowFunction<F>> LongFlowBuilder slidingAggregate(
            SerializableSupplier<F> aggregateFunction, int bucketSizeMillis, int numberOfBuckets) {
        return new LongFlowBuilder(
                new TimedSlidingWindow.TimedSlidingWindowLongStream<>(
                        eventStream,
                        aggregateFunction,
                        bucketSizeMillis,
                        numberOfBuckets));
    }

    public <F extends AggregateLongFlowFunction<F>> LongFlowBuilder slidingAggregateByCount(
            SerializableSupplier<F> aggregateFunction, int elementsInWindow) {
        return new LongFlowBuilder(
                new FixSizedSlidingWindow.FixSizedSlidingLongWindow<>(eventStream, aggregateFunction, elementsInWindow));
    }

    public <T> FlowBuilder<T> mapOnNotify(T target) {
        return new FlowBuilder<>(new MapOnNotifyFlowFunction<>(eventStream, target));
    }

    public FlowBuilder<Long> box() {
        return mapToObj(Long::valueOf);
    }

    public <R> FlowBuilder<R> mapToObj(LambdaReflection.SerializableLongFunction<R> int2IntFunction) {
        return new FlowBuilder<>(new MapLong2RefFlowFunction<>(eventStream, int2IntFunction));
    }

    public IntFlowBuilder mapToInt(LambdaReflection.SerializableLongToIntFunction int2IntFunction) {
        return new IntFlowBuilder(new MapLong2ToIntFlowFunction(eventStream, int2IntFunction));
    }

    public DoubleFlowBuilder mapToDouble(LambdaReflection.SerializableLongToDoubleFunction int2IntFunction) {
        return new DoubleFlowBuilder(new MapLong2ToDoubleFlowFunction(eventStream, int2IntFunction));
    }

    //OUTPUTS - START
    public LongFlowBuilder notify(Object target) {
        GeneratorNodeCollection.service().add(target);
        return new LongFlowBuilder(new LongNotifyFlowFunction(eventStream, target));
    }

    public LongFlowBuilder sink(String sinkId) {
        SinkPublisher<?> publisher = GeneratorNodeCollection.service().addOrReuse(new SinkPublisher<>(sinkId));
        return push(publisher::publishLong);
    }

    public final LongFlowBuilder push(SerializableLongConsumer... pushFunctions) {
        LongFlowBuilder target = null;
        for (SerializableLongConsumer pushFunction : pushFunctions) {
            target = new LongFlowBuilder(new LongPushFlowFunction(eventStream, pushFunction));
        }
        return target;
    }

    public LongFlowBuilder peek(LambdaReflection.SerializableConsumer<Long> peekFunction) {
        return new LongFlowBuilder(new LongPeekFlowFunction(eventStream, peekFunction));
    }

    public LongFlowBuilder console(String in) {
        peek(Peekers.console(in));
        return this;
    }

    public LongFlowBuilder console() {
        return console("{}");
    }

    //META-DATA
    public LongFlowBuilder id(String nodeId) {
        GeneratorNodeCollection.service().add(eventStream, nodeId);
        return this;
    }
}
