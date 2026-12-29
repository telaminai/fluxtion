/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.builder.flowfunction;

import com.telamin.fluxtion.builder.generation.context.GenerationContextHolder;
import com.telamin.fluxtion.runtime.context.buildtime.GeneratorNodeCollection;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.FlowSupplier;
import com.telamin.fluxtion.runtime.flowfunction.TriggeredFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.AggregateFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.AggregateFlowFunctionWrapper;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.FixSizedSlidingWindow;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.TimedSlidingWindow;
import com.telamin.fluxtion.runtime.flowfunction.aggregate.function.TumblingWindow;
import com.telamin.fluxtion.runtime.flowfunction.function.BinaryMapFlowFunction.BinaryMapToRefFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.LookupFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.MapFlowFunction.MapRef2RefFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.MergeFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupBy;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByFlowFunctionWrapper;
import com.telamin.fluxtion.runtime.flowfunction.helpers.*;
import com.telamin.fluxtion.runtime.flowfunction.helpers.DefaultValue.DefaultValueFromSupplier;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableBiFunction;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableFunction;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.SerializableSupplier;

import java.util.*;

public class FlowBuilder<T> extends AbstractFlowBuilder<T, FlowBuilder<T>> implements FlowDataSupplier<FlowSupplier<T>> {


    public FlowBuilder(TriggeredFlowFunction<T> eventStream) {
        super(eventStream);
        GeneratorNodeCollection.service().add(eventStream);
    }

    @Override
    protected FlowBuilder<T> connect(TriggeredFlowFunction<T> stream) {
        return new FlowBuilder<>(stream);
    }


    @Override
    protected <R> FlowBuilder<R> connectMap(TriggeredFlowFunction<R> stream) {
        return new FlowBuilder<>(stream);
    }


    @Override
    protected FlowBuilder<T> identity() {
        return this;
    }

    public FlowSupplier<T> flowSupplier() {
        return eventStream;
    }

    public FlowBuilder<T> defaultValue(T defaultValue) {
        DefaultValue<T> value = GeneratorNodeCollection.service().addOrReuse(new DefaultValue<>(defaultValue));
        return map(value::getOrDefault);
    }

    public FlowBuilder<T> defaultValue(SerializableSupplier<T> defaultValue) {
        return map(new DefaultValueFromSupplier<>(defaultValue)::getOrDefault);
    }

    public <R, I, L> FlowBuilder<R> lookup(SerializableFunction<T, I> lookupKeyFunction,
                                           SerializableFunction<I, L> lookupFunction,
                                           SerializableBiFunction<T, L, R> enrichFunction) {
        return new FlowBuilder<>(new LookupFlowFunction<>(eventStream, lookupKeyFunction, lookupFunction, enrichFunction));
    }

    //PROCESSING - START
    public <R> FlowBuilder<R> map(SerializableFunction<T, R> mapFunction) {
        return super.mapBase(mapFunction);
    }

    public FlowBuilder<Set<T>> mapToSet() {
        return map(Collectors.toSet());
    }

    public <R> FlowBuilder<Set<R>> mapToSet(SerializableFunction<T, R> mapFunction) {
        return map(mapFunction).map(Collectors.toSet());
    }

    public FlowBuilder<List<T>> mapToList() {
        return map(Collectors.toList());
    }

    public FlowBuilder<Collection<T>> mapToCollection() {
        return map(Collectors.toCollection());
    }

    public <R> FlowBuilder<List<R>> mapToList(SerializableFunction<T, R> mapFunction) {
        return map(mapFunction).map(Collectors.toList());
    }

    public FlowBuilder<List<T>> mapToList(int maxElements) {
        return map(Collectors.toList(maxElements));
    }

    public <R> FlowBuilder<List<R>> mapToList(SerializableFunction<T, R> mapFunction, int maxElements) {
        return map(mapFunction).map(Collectors.toList(maxElements));
    }

    public <S, R> FlowBuilder<R> mapBiFunction(SerializableBiFunction<T, S, R> int2IntFunction,
                                               FlowBuilder<S> stream2Builder) {
        return new FlowBuilder<>(
                new BinaryMapToRefFlowFunction<>(
                        eventStream, stream2Builder.eventStream, int2IntFunction)
        );
    }

    public <S, R> FlowBuilder<R> mapBi(FlowBuilder<S> stream2Builder, SerializableBiFunction<T, S, R> int2IntFunction) {
        return new FlowBuilder<>(new BinaryMapToRefFlowFunction<>(eventStream, stream2Builder.eventStream, int2IntFunction));
    }

    public FlowBuilder<T> merge(FlowBuilder<? extends T> streamToMerge) {
        MergeFlowFunction<T, ?, ?> merge = new MergeFlowFunction<>(eventStream, streamToMerge.eventStream);
        MergeUpstream.setHoldBack(merge, Arrays.asList(eventStream, streamToMerge.eventStream));
        return new FlowBuilder<>(merge);
    }

    @SuppressWarnings("unchecked")
    public FlowBuilder<T> merge(FlowBuilder<? extends T> streamToMerge, FlowBuilder<? extends T>... streamsToMerge) {
        List<FlowFunction<? extends T>> mergeList = new ArrayList<>();
        mergeList.add(eventStream);
        mergeList.add(streamToMerge.eventStream);
        for (FlowBuilder<? extends T> flowBuilder : streamsToMerge) {
            mergeList.add(flowBuilder.eventStream);
        }
        MergeFlowFunction<T, ?, ?> merge = new MergeFlowFunction<>(mergeList);
        MergeUpstream.setHoldBack(merge, mergeList);
        return new FlowBuilder<>(merge);
    }

    public <R> FlowBuilder<R> flatMap(SerializableFunction<T, Iterable<R>> iterableFunction) {
        com.telamin.fluxtion.runtime.flowfunction.function.FlatMapFlowFunction<T, R, TriggeredFlowFunction<T>> flatMap = new com.telamin.fluxtion.runtime.flowfunction.function.FlatMapFlowFunction<>(eventStream, iterableFunction);
        flatMap.setFedByMerge(fedByMerge());
        flatMap.setDeclaredOrder(nextFlatMapPosition());
        return new FlowBuilder<>(flatMap);
    }

    /**
     * Flattens each input into its items, and publishes the signal {@code flatMapCompleteSignal} after the last
     * item of each input.
     * <p>
     * The end-of-batch marker is an ordinary {@link com.telamin.fluxtion.runtime.event.Signal} with this name: any
     * Signal with the same name, published by another flat map or by your own code, has the same effect on its
     * subscribers. Use a unique name per flat map; building a graph where two flat maps share a name logs a
     * warning.
     *
     * @param flatMapCompleteSignal the name of the end-of-batch marker signal
     */
    public <R> FlowBuilder<R> flatMap(SerializableFunction<T, Iterable<R>> iterableFunction, String flatMapCompleteSignal) {
        FlatMapMarkerNames.register(flatMapCompleteSignal);
        com.telamin.fluxtion.runtime.flowfunction.function.FlatMapFlowFunction<T, R, TriggeredFlowFunction<T>> flatMapIteratorFlowFunction = new com.telamin.fluxtion.runtime.flowfunction.function.FlatMapFlowFunction<>(eventStream, iterableFunction);
        flatMapIteratorFlowFunction.setFlatMapCompleteSignal(flatMapCompleteSignal);
        flatMapIteratorFlowFunction.setFedByMerge(fedByMerge());
        flatMapIteratorFlowFunction.setDeclaredOrder(nextFlatMapPosition());
        return new FlowBuilder<>(flatMapIteratorFlowFunction);
    }

    public <R> FlowBuilder<R> flatMapFromIterator(SerializableFunction<T, Iterator<R>> iterableFunction) {
        com.telamin.fluxtion.runtime.flowfunction.function.FlatMapIteratorFlowFunction<T, R, TriggeredFlowFunction<T>> flatMap = new com.telamin.fluxtion.runtime.flowfunction.function.FlatMapIteratorFlowFunction<>(eventStream, iterableFunction);
        flatMap.setFedByMerge(fedByMerge());
        flatMap.setDeclaredOrder(nextFlatMapPosition());
        return new FlowBuilder<>(flatMap);
    }

    /**
     * Flattens each input into its items, and publishes the signal {@code flatMapCompleteSignal} after the last
     * item of each input.
     * <p>
     * The end-of-batch marker is an ordinary {@link com.telamin.fluxtion.runtime.event.Signal} with this name: any
     * Signal with the same name, published by another flat map or by your own code, has the same effect on its
     * subscribers. Use a unique name per flat map; building a graph where two flat maps share a name logs a
     * warning.
     *
     * @param flatMapCompleteSignal the name of the end-of-batch marker signal
     */
    public <R> FlowBuilder<R> flatMapFromIterator(SerializableFunction<T, Iterator<R>> iterableFunction, String flatMapCompleteSignal) {
        FlatMapMarkerNames.register(flatMapCompleteSignal);
        com.telamin.fluxtion.runtime.flowfunction.function.FlatMapIteratorFlowFunction<T, R, TriggeredFlowFunction<T>> flatMapIteratorFlowFunction = new com.telamin.fluxtion.runtime.flowfunction.function.FlatMapIteratorFlowFunction<>(eventStream, iterableFunction);
        flatMapIteratorFlowFunction.setFlatMapCompleteSignal(flatMapCompleteSignal);
        flatMapIteratorFlowFunction.setFedByMerge(fedByMerge());
        flatMapIteratorFlowFunction.setDeclaredOrder(nextFlatMapPosition());
        return new FlowBuilder<>(flatMapIteratorFlowFunction);
    }

    public <R> FlowBuilder<R> flatMapFromArray(SerializableFunction<T, R[]> iterableFunction) {
        com.telamin.fluxtion.runtime.flowfunction.function.FlatMapArrayFlowFunction<T, R, TriggeredFlowFunction<T>> flatMap = new com.telamin.fluxtion.runtime.flowfunction.function.FlatMapArrayFlowFunction<>(eventStream, iterableFunction);
        flatMap.setFedByMerge(fedByMerge());
        flatMap.setDeclaredOrder(nextFlatMapPosition());
        return new FlowBuilder<>(flatMap);
    }

    /**
     * Flattens each input into its items, and publishes the signal {@code flatMapCompleteSignal} after the last
     * item of each input.
     * <p>
     * The end-of-batch marker is an ordinary {@link com.telamin.fluxtion.runtime.event.Signal} with this name: any
     * Signal with the same name, published by another flat map or by your own code, has the same effect on its
     * subscribers. Use a unique name per flat map; building a graph where two flat maps share a name logs a
     * warning.
     *
     * @param flatMapCompleteSignal the name of the end-of-batch marker signal
     */
    public <R> FlowBuilder<R> flatMapFromArray(SerializableFunction<T, R[]> iterableFunction, String flatMapCompleteSignal) {
        FlatMapMarkerNames.register(flatMapCompleteSignal);
        com.telamin.fluxtion.runtime.flowfunction.function.FlatMapArrayFlowFunction<T, R, TriggeredFlowFunction<T>> flatMapIteratorFlowFunction = new com.telamin.fluxtion.runtime.flowfunction.function.FlatMapArrayFlowFunction<>(eventStream, iterableFunction);
        flatMapIteratorFlowFunction.setFlatMapCompleteSignal(flatMapCompleteSignal);
        flatMapIteratorFlowFunction.setFedByMerge(fedByMerge());
        flatMapIteratorFlowFunction.setDeclaredOrder(nextFlatMapPosition());
        return new FlowBuilder<>(flatMapIteratorFlowFunction);
    }

    /**
     * TRUE when a merge is upstream of this flow, so a flat map on it runs each merged value's items before the next
     * waiting merge value; otherwise null, which leaves the flat map's generated source as it was.
     */
    private Boolean fedByMerge() {
        return MergeUpstream.isFedByMerge(eventStream) ? Boolean.TRUE : null;
    }

    /**
     * The position of the next flat map among the flat maps of the graph being built, in declared order, so that
     * flat maps fed by one event deliver in that order; null for the first, which leaves a graph with one flat map
     * generating the source it did before.
     */
    private static Integer nextFlatMapPosition() {
        Map<String, Integer> count = GenerationContextHolder.ensureInlineContext().getCache(FlowBuilder.class);
        int position = count.merge("flatMaps", 1, Integer::sum) - 1;
        return position == 0 ? null : position;
    }

    public <R, F extends AggregateFlowFunction<T, R, F>> FlowBuilder<R>
    aggregate(SerializableSupplier<F> aggregateFunction) {
        return new FlowBuilder<>(new AggregateFlowFunctionWrapper<>(eventStream, aggregateFunction));
    }

    public <R, F extends AggregateFlowFunction<T, R, F>> FlowBuilder<R>
    tumblingAggregate(SerializableSupplier<F> aggregateFunction, int bucketSizeMillis) {
        return new FlowBuilder<>(
                new TumblingWindow<>(eventStream, aggregateFunction, bucketSizeMillis));
    }

    public <R, F extends AggregateFlowFunction<T, R, F>> FlowBuilder<R>
    slidingAggregate(SerializableSupplier<F> aggregateFunction, int bucketSizeMillis, int bucketsPerWindow) {
        return new FlowBuilder<>(
                new TimedSlidingWindow<>(eventStream, aggregateFunction, bucketSizeMillis, bucketsPerWindow));
    }

    public <R, F extends AggregateFlowFunction<T, R, F>> FlowBuilder<R>
    slidingAggregateByCount(SerializableSupplier<F> aggregateFunction, int elementsInWindow) {
        return new FlowBuilder<>(
                new FixSizedSlidingWindow<>(eventStream, aggregateFunction, elementsInWindow));
    }

    /**
     * Aggregates a flow using a key function to group by and an aggregating function to process new values for a keyed
     * bucket.
     *
     * @param keyFunction               The key function that groups and buckets incoming values
     * @param valueFunction             The value that is extracted from the incoming stream and applied to the aggregating function
     * @param aggregateFunctionSupplier A node that supplies aggregating functions, each function has its own function instance
     * @param <V>                       Value type extracted from the incoming data flow
     * @param <K1>                      The type of the key used to group values
     * @param <A>                       The return type of the aggregating function
     * @param <F>                       The aggregating function type
     * @return A GroupByFlowBuilder for the aggregated flow
     */
    public <V, K1, A, F extends AggregateFlowFunction<V, A, F>> GroupByFlowBuilder<K1, A>
    groupBy(SerializableFunction<T, K1> keyFunction,
            SerializableFunction<T, V> valueFunction,
            SerializableSupplier<F> aggregateFunctionSupplier) {
        com.telamin.fluxtion.runtime.flowfunction.function.MapFlowFunction<T, GroupBy<K1, A>, TriggeredFlowFunction<T>> x = new MapRef2RefFlowFunction<>(eventStream,
                new GroupByFlowFunctionWrapper<>(keyFunction, valueFunction, aggregateFunctionSupplier)::aggregate)
                .defaultValue(com.telamin.fluxtion.runtime.flowfunction.groupby.GroupBy.emptyCollection());
        return new GroupByFlowBuilder<>(x);
    }

    /**
     * Specialisation of groupBy where the value is the identity of the incoming data flow
     *
     * @param keyFunction               The key function that groups and buckets incoming values
     * @param aggregateFunctionSupplier A node that supplies aggregating functions, each function has its own function instance
     * @param <K1>                      The type of the key used to group values
     * @param <A>                       The return type of the aggregating function
     * @param <F>                       The aggregating function type
     * @return A GroupByFlowBuilder for the aggregated flow
     * @see FlowBuilder#groupBy(SerializableFunction, SerializableFunction, SerializableSupplier)
     */
    public <K1, A, F extends AggregateFlowFunction<T, A, F>> GroupByFlowBuilder<K1, A>
    groupBy(SerializableFunction<T, K1> keyFunction, SerializableSupplier<F> aggregateFunctionSupplier) {
        return groupBy(keyFunction, Mappers::identity, aggregateFunctionSupplier);
    }

    /**
     * Specialisation of groupBy where the output of the groupBy is the last value received for a bucket. The value is
     * extracted using the value function
     *
     * @param keyFunction   The key function that groups and buckets incoming values
     * @param valueFunction The value that is extracted from the incoming stream and applied to the aggregating function
     * @param <V>           Value type extracted from the incoming data flow
     * @param <K1>          The type of the key used to group values
     * @return A GroupByFlowBuilder for the aggregated flow
     * @see FlowBuilder#groupBy(SerializableFunction, SerializableFunction, SerializableSupplier)
     */
    public <V, K1> GroupByFlowBuilder<K1, V> groupBy(
            SerializableFunction<T, K1> keyFunction,
            SerializableFunction<T, V> valueFunction) {
        return groupBy(keyFunction, valueFunction, Aggregates.identityFactory());
    }

    /**
     * Specialisation of groupBy where the output of the groupBy is the last value received for a bucket, where
     * the value is the identity of the incoming data flow
     *
     * @param keyFunction The key function that groups and buckets incoming values
     * @param <K>         The type of the key used to group values
     * @return A GroupByFlowBuilder for the aggregated flow
     */
    public <K> GroupByFlowBuilder<K, T> groupBy(SerializableFunction<T, K> keyFunction) {
        return groupBy(keyFunction, Mappers::identity);
    }

    /**
     * Creates a GroupByFlowBuilder using a compound key created by a set of method reference accessors to for the value.
     * The value is the last value supplied
     *
     * @param keyFunctions multi arg key accessors
     * @return GroupByFlowBuilder keyed on properties
     */
    @SafeVarargs
    public final GroupByFlowBuilder<com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByKey<T>, T> groupByFields(
            SerializableFunction<T, ?>... keyFunctions) {
        return groupBy(com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByKey.build(keyFunctions));
    }

    /**
     * Aggregates a flow using a key to group by and an aggregating function to process new values for a keyed
     * bucket. The key is a compound key created by a set of method reference accessors to for the value.
     *
     * @param aggregateFunctionSupplier A node that supplies aggregating functions, each function has its own function instance
     * @param keyFunctions              multi arg key accessors
     * @param <A>                       The return type of the aggregating function
     * @param <F>                       The aggregating function type
     * @return A GroupByFlowBuilder for the aggregated flow
     * @see FlowBuilder#groupBy(SerializableFunction, SerializableFunction, SerializableSupplier)
     */
    @SafeVarargs
    public final <A, F extends AggregateFlowFunction<T, A, F>> GroupByFlowBuilder<com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByKey<T>, A> groupByFieldsAggregate(
            SerializableSupplier<F> aggregateFunctionSupplier,
            SerializableFunction<T, ?>... keyFunctions) {
        return groupBy(com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByKey.build(keyFunctions), aggregateFunctionSupplier);
    }

    /**
     * Creates a GroupByFlowBuilder using a compound key created by a set of method reference accessors to for the key
     * The value is extracted from the input using the value function
     *
     * @param valueFunction the value that will be stored in the groupBy
     * @param keyFunctions  multi arg key accessors
     * @return GroupByFlowBuilder keyed on properties
     */
    @SafeVarargs
    public final <V> GroupByFlowBuilder<com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByKey<T>, V> groupByFieldsAndGet(
            SerializableFunction<T, V> valueFunction,
            SerializableFunction<T, ?>... keyFunctions) {
        return groupBy(com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByKey.build(keyFunctions), valueFunction);
    }

    /**
     * Creates a GroupByFlowBuilder using a compound key created by a set of method reference accessors to for the key
     * The value is extracted from the input using the value function and is used as an input to the aggregating function
     *
     * @param valueFunction             the value that will be stored in the groupBy
     * @param aggregateFunctionSupplier A node that supplies aggregating functions, each function has its own function instance
     * @param keyFunctions              multi arg key accessors
     * @param <V>                       Value type extracted from the incoming data flow
     * @param <A>                       The return type of the aggregating function
     * @param <F>                       The aggregating function type
     * @return A GroupByFlowBuilder for the aggregated flow
     * @see FlowBuilder#groupBy(SerializableFunction, SerializableFunction, SerializableSupplier)
     */
    @SafeVarargs
    public final <V, A, F extends AggregateFlowFunction<V, A, F>> GroupByFlowBuilder<com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByKey<T>, A> groupByFieldsGetAndAggregate(
            SerializableFunction<T, V> valueFunction,
            SerializableSupplier<F> aggregateFunctionSupplier,
            SerializableFunction<T, ?>... keyFunctions) {
        return groupBy(com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByKey.build(keyFunctions), valueFunction, aggregateFunctionSupplier);
    }

    public <K> GroupByFlowBuilder<K, List<T>> groupByToList(SerializableFunction<T, K> keyFunction) {
        return groupBy(keyFunction, Mappers::identity, Collectors.listFactory());
    }

    /**
     * Aggregates a set of instances into a multimap style structure. The key is a compound key made up from the accessors
     * of the input data
     *
     * @param keyFunctions The accessors that make up the compound key
     * @return The GroupByFlowBuilder that represents the multimap
     */
    @SafeVarargs
    public final GroupByFlowBuilder<com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByKey<T>, List<T>> groupByToList(SerializableFunction<T, ?>... keyFunctions) {
        return groupByFieldsAggregate(Collectors.listFactory(), keyFunctions);
    }


    public <K, V> GroupByFlowBuilder<K, List<V>> groupByToList(
            SerializableFunction<T, K> keyFunction, SerializableFunction<T, V> valueFunction) {
        return groupBy(keyFunction, valueFunction, Collectors.listFactory());
    }

    public <K> GroupByFlowBuilder<K, Set<T>> groupByToSet(SerializableFunction<T, K> keyFunction) {
        return groupBy(keyFunction, Mappers::identity, Collectors.setFactory());
    }

    /**
     * Aggregates a set of instances into a multiset style structure. The key is a compound key made up from the accessors
     * of the input data
     *
     * @param keyFunctions The accessors that make up the compound key
     * @return The GroupByFlowBuilder that represents the multimap
     */
    @SafeVarargs
    public final GroupByFlowBuilder<com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByKey<T>, Set<T>> groupByToSet(SerializableFunction<T, ?>... keyFunctions) {
        return groupByFieldsAggregate(Collectors.setFactory(), keyFunctions);
    }

    public <K, V> GroupByFlowBuilder<K, Set<V>> groupByToSet(SerializableFunction<T, K> keyFunction, SerializableFunction<T, V> valueFunction) {
        return groupBy(keyFunction, valueFunction, Collectors.setFactory());
    }

    public <K> GroupByFlowBuilder<K, List<T>> groupByToList(
            SerializableFunction<T, K> keyFunction,
            int maxElementsInList) {
        return groupBy(keyFunction, Mappers::identity, Collectors.listFactory(maxElementsInList));
    }

    public <V, K, A, F extends AggregateFlowFunction<V, A, F>> GroupByFlowBuilder<K, A>
    groupByTumbling(SerializableFunction<T, K> keyFunction,
                    SerializableFunction<T, V> valueFunction,
                    SerializableSupplier<F> aggregateFunctionSupplier,
                    int bucketSizeMillis) {
        return new GroupByFlowBuilder<>(new com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByTumblingWindow<>(
                eventStream,
                aggregateFunctionSupplier,
                keyFunction,
                valueFunction,
                bucketSizeMillis
        ));
    }

    public <V, K> GroupByFlowBuilder<K, V>
    groupByTumbling(SerializableFunction<T, K> keyFunction,
                    SerializableFunction<T, V> valueFunction,
                    int bucketSizeMillis) {
        return groupByTumbling(keyFunction, valueFunction, Aggregates.identityFactory(), bucketSizeMillis);
    }

    /**
     * Event-time tumbling group-by: identical to {@link #groupByTumbling(SerializableFunction,
     * SerializableFunction, SerializableSupplier, int)} but the window rolls on event-time (the graph
     * {@code Clock}'s {@code getEventTime()}, sourced from each input {@code Event}) rather than wallclock.
     * The first window edge aligns to the first event seen, and the window only advances on events that
     * carry an event-time. Use when the bucket boundaries must follow when events <em>happened</em>, not
     * when they arrived.
     */
    public <V, K, A, F extends AggregateFlowFunction<V, A, F>> GroupByFlowBuilder<K, A>
    groupByTumblingEventTime(SerializableFunction<T, K> keyFunction,
                             SerializableFunction<T, V> valueFunction,
                             SerializableSupplier<F> aggregateFunctionSupplier,
                             int bucketSizeMillis) {
        return new GroupByFlowBuilder<>(new com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByTumblingEventTimeWindow<>(
                eventStream,
                aggregateFunctionSupplier,
                keyFunction,
                valueFunction,
                bucketSizeMillis
        ));
    }

    public <V, K, A, F extends AggregateFlowFunction<V, A, F>> GroupByFlowBuilder<K, A>
    groupBySliding(SerializableFunction<T, K> keyFunction,
                   SerializableFunction<T, V> valueFunction,
                   SerializableSupplier<F> aggregateFunctionSupplier,
                   int bucketSizeMillis,
                   int numberOfBuckets) {
        return new GroupByFlowBuilder<>(new com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByTimedSlidingWindow<>(
                eventStream,
                aggregateFunctionSupplier,
                keyFunction,
                valueFunction,
                bucketSizeMillis,
                numberOfBuckets
        ));
    }

    public <V, K> GroupByFlowBuilder<K, V>
    groupBySliding(SerializableFunction<T, K> keyFunction,
                   SerializableFunction<T, V> valueFunction,
                   int bucketSizeMillis,
                   int numberOfBuckets) {
        return groupBySliding(keyFunction, valueFunction, Aggregates.identityFactory(), bucketSizeMillis, numberOfBuckets);
    }

    public <K, A, F extends AggregateFlowFunction<T, A, F>> GroupByFlowBuilder<K, A>
    groupBySliding(SerializableFunction<T, K> keyFunction,
                   SerializableSupplier<F> aggregateFunctionSupplier,
                   int bucketSizeMillis,
                   int numberOfBuckets) {
        return new GroupByFlowBuilder<>(new com.telamin.fluxtion.runtime.flowfunction.groupby.GroupByTimedSlidingWindow<>(
                eventStream,
                aggregateFunctionSupplier,
                keyFunction,
                Mappers::identity,
                bucketSizeMillis,
                numberOfBuckets
        ));
    }

    public <I, Z extends FlowBuilder<I>> Z mapOnNotify(I target) {
        return super.mapOnNotifyBase(target);
    }


    /**
     * Creates a new flow that maps input values using a supplier node. The supplier node is created with the provided
     * SerializableSupplier and its get method is used as the mapping function.
     *
     * @param nodeSupplier a serializable supplier that provides values for the mapping
     * @param <R>          the type of values produced by the supplier
     * @return a new FlowBuilder that produces values from the supplier
     */
    public <R> FlowBuilder<R> mapFromSupplier(SerializableSupplier<R> nodeSupplier){
        SupplierNode<R> supplier = GeneratorNodeCollection.service().addOrReuse(new SupplierNode<>(nodeSupplier));
        return map(supplier::get);
    }

    /*
    optional:
    ================
    add peek functions to support log and audit helpers
    zip - really just a stateful function
     */

}
