/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.helpers;

import com.telamin.fluxtion.runtime.annotations.Initialise;
import com.telamin.fluxtion.runtime.annotations.OnParentUpdate;
import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.annotations.builder.AssignToField;
import com.telamin.fluxtion.runtime.context.buildtime.GeneratorNodeCollection;
import com.telamin.fluxtion.runtime.flowfunction.Stateful;
import lombok.Value;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.telamin.fluxtion.runtime.partition.LambdaReflection.*;

public interface Predicates {

    static boolean greaterThanInt(int a, int b) {
        return a > b;
    }

    static boolean greaterThanDouble(double a, double b) {
        return a > b;
    }

    static boolean greaterThanLong(long a, long b) {
        return a > b;
    }

    static boolean alwaysTrue() {
        return true;
    }

    static boolean alwaysFalse() {
        return true;
    }

    static boolean isInteger(String in) {
        try {
            Integer.parseInt(in);
            return true;
        } catch (Exception e) {
        }
        return false;
    }

    static boolean isDouble(String in) {
        try {
            Double.parseDouble(in);
            return true;
        } catch (Exception e) {
        }
        return false;
    }

    static boolean isLong(String in) {
        try {
            Long.parseLong(in);
            return true;
        } catch (Exception e) {
        }
        return false;
    }

    /**
     * Passes a value that differs ({@code equals}) from the last value it saw; the first value passes. The last value is
     * kept as a copy when it is a {@link java.util.List}, {@link java.util.Set} or {@link Map} of a JDK kind whose copy
     * has the same equality (with copies of such Lists, Sets and Maps a map holds as values), so a collection changed
     * in place by the step before is still seen as changed: a list of {@code java.util}, the hash, linked, enum,
     * concurrent and immutable sets and maps, and a sorted set or map, copied with its comparator so that its keys
     * compare as before. A {@link com.telamin.fluxtion.runtime.flowfunction.groupby.GroupBy} is compared by its map,
     * and a joined tuple holding a collection is copied too. Any other collection (an {@link java.util.IdentityHashMap},
     * a set backed by a map, a view, a wrapper such as an unmodifiable or synchronized one, a collection of your own) is
     * kept as it is, as before: its own equality decides, and a change made to it in place is not seen. Every other
     * value is kept as it is: an object of your own changed in place is equal to itself and does not pass.
     */
    static <T> SerializableFunction<T, Boolean> hasChangedFilter() {
        return new HasChanged()::objChanged;
    }

    /**
     * Passes a map that differs from the last map it saw. It keeps a copy of the map, with copies of the Lists, Sets and
     * Maps it holds as values that {@link #hasChangedFilter()} would copy (and joined tuples holding them), so a value
     * changed in place is seen; a sorted map is copied with its comparator. A map that {@code hasChangedFilter} would
     * not copy, such as an {@link java.util.IdentityHashMap} or an unmodifiable wrapper, is copied into a hash map with
     * its values as they are, as before. A value of any other kind is kept as it is: an object of your own changed in
     * place is equal to itself, and its change is not seen.
     */
    static <K, V> SerializableFunction<Map<K, V>, Boolean> hasMapChanged() {
        return new MapHasChanged()::checkMapChanged;
    }

    static SerializableIntFunction<Boolean> hasIntChanged() {
        return new HasChanged()::intChanged;
    }

    static SerializableDoubleFunction<Boolean> hasDoubleChanged() {
        return new HasChanged()::doubleChanged;
    }

    static SerializableLongFunction<Boolean> hasLongChanged() {
        return new HasChanged()::longChanged;
    }

    static SerializableIntFunction<Boolean> gt(int limit) {
        return GeneratorNodeCollection.service().addOrReuse(new GreaterThan(limit, Double.NaN))::check;
    }

    static SerializableFunction<Integer, Boolean> greaterThanBoxed(Integer limit) {
        return GeneratorNodeCollection.service().addOrReuse(new GreaterThan(limit, Double.NaN))::checkBoxedInteger;
    }

    static SerializableFunction<Long, Boolean> greaterThanBoxed(Long limit) {
        return GeneratorNodeCollection.service().addOrReuse(new GreaterThan(limit, Double.NaN))::checkBoxedLong;
    }

    static SerializableLongFunction<Boolean> gt(long limit) {
        return GeneratorNodeCollection.service().addOrReuse(new GreaterThan(limit, Double.NaN))::check;
    }

    static SerializableDoubleFunction<Boolean> gt(double limit) {
        return GeneratorNodeCollection.service().addOrReuse(new GreaterThan(Long.MAX_VALUE, limit))::check;
    }


    static SerializableIntFunction<Boolean> lt(int limit) {
        return GeneratorNodeCollection.service().addOrReuse(new LessThan(limit, Double.NaN))::check;
    }

    static SerializableLongFunction<Boolean> lt(long limit) {
        return GeneratorNodeCollection.service().addOrReuse(new LessThan(limit, Double.NaN))::check;
    }

    static SerializableDoubleFunction<Boolean> lt(double limit) {
        return GeneratorNodeCollection.service().addOrReuse(new LessThan(Long.MAX_VALUE, limit))::check;
    }

    class HasChanged {
        long longPrevious;
        double doublePrevious;
        int previousInt;
        Object previousObject;

        public boolean intChanged(int newValue) {
            boolean changed = newValue != previousInt;
            previousInt = newValue;
            return changed;
        }

        public boolean longChanged(long newValue) {
            boolean changed = newValue != longPrevious;
            longPrevious = newValue;
            return changed;
        }


        public boolean doubleChanged(double newValue) {
            if (Double.isNaN(newValue) && Double.isNaN(doublePrevious)) {
                return false;
            }
            boolean changed = newValue != doublePrevious;
            doublePrevious = newValue;
            return changed;
        }

        public <T> boolean objChanged(T newValue) {
            boolean changed = !HeldValues.same(newValue, previousObject);
            previousObject = HeldValues.keep(newValue, previousObject);
            return changed;
        }
    }

    class MapHasChanged {
        /**
         * A copy of the last map seen: state built while running, not configuration, so it is not written into
         * generated source.
         */
        private transient Object oldMap;

        /**
         * Typed like {@link HasChanged#objChanged(Object)}, so that a generated processor, which holds the map flow
         * as a raw type, can refer to this method; the value is a {@link Map}.
         */
        public <T> Boolean checkMapChanged(T newMap) {
            Map<?, ?> map = (Map<?, ?>) newMap;
            boolean changed = oldMap == null ? !map.isEmpty() : !map.equals(oldMap);
            oldMap = HeldValues.keepMap(map, oldMap);
            return changed;
        }
    }

    @Value
    class GreaterThan {
        long limit;
        double doubleLimit;

        public boolean check(int input) {
            return input > limit;
        }

        public boolean check(double input) {
            return input > doubleLimit;
        }

        public boolean check(long input) {
            return input > limit;
        }

        public boolean checkBoxedInteger(Integer input) {
            return check(input);
        }

        public boolean checkBoxedLong(Long input) {
            return check(input);
        }
    }

    @Value
    class LessThan {
        long limit;
        double doubleLimit;

        public boolean check(int input) {
            return input < limit;
        }

        public boolean check(double input) {
            return input < doubleLimit;
        }

        public boolean check(long input) {
            return input < limit;
        }
    }

    class AllUpdatedPredicate extends Stateful.StatefulWrapper {

        private final List<Object> monitored;// = new ArrayList<>();
        private Map<Object, Boolean> updateMap = new HashMap<>();
        private boolean allUpdated;

        public AllUpdatedPredicate(
                @AssignToField("monitored") List<?> monitored,
                @AssignToField("resetTrigger") Object resetKey) {
            super(resetKey);
            this.monitored = new ArrayList<>();
            this.monitored.addAll(monitored);
        }

        public AllUpdatedPredicate(List<?> monitored) {
            this(monitored, null);
        }

        @OnParentUpdate("monitored")
        public void parentUpdated(Object parent) {
            if (!allUpdated) {
                updateMap.put(parent, true);
                allUpdated = updateMap.values().stream().allMatch(v -> v);
            }
        }

        @OnTrigger
        public boolean propagateEvent() {
            return allUpdated;
        }

        @Initialise
        public void init() {
            allUpdated = false;
            updateMap.clear();
            monitored.forEach(p -> updateMap.put(p, false));
        }

        @Override
        public void reset() {
            init();
        }
    }

    class AnyUpdatedPredicate {

        private final List<Object> monitored = new ArrayList<>();

        public AnyUpdatedPredicate(@AssignToField("monitored") List<?> monitored) {
            this.monitored.addAll(monitored);
        }

        @OnTrigger
        public boolean propagateEvent() {
            return true;
        }
    }

    @Value
    class PredicateWrapper {
        SerializableSupplier<Boolean> predicate;

        public boolean test(Object o) {
            return predicate.get();
        }
    }
}
