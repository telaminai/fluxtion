/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.flowfunction.helpers;

import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupBy;
import com.telamin.fluxtion.runtime.flowfunction.groupby.MutableTuple;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Hashtable;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.RandomAccess;
import java.util.Set;
import java.util.Stack;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.Vector;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * Keeps the last value a change filter or a join saw, so that the next value can be compared with it even when the step
 * before changed the same collection in place. Public for the join in {@code flowfunction.groupby}; not meant for use
 * outside the runtime.
 * <ul>
 *   <li>A List, Set or Map of a JDK kind whose copy has the same equality is copied, and so are such Lists, Sets and
 *   Maps a map holds as values:
 *   <ul>
 *     <li>a {@link java.util.TreeMap}, {@link java.util.TreeSet}, or concurrent skip-list map or set, into a tree with
 *     the same comparator, with or without one of its own, so that keys and elements are compared as the value
 *     compares them (a map keyed by {@code 1.00} is equal to one keyed by {@code 1.0});</li>
 *     <li>a {@link java.util.HashSet}, {@link java.util.HashMap} (and their linked forms), {@link java.util.Hashtable},
 *     {@link java.util.Properties}, {@link java.util.EnumSet}, {@link java.util.EnumMap}, a concurrent hash map or its
 *     key set, a copy-on-write set, {@code Set.of}, {@code Map.of} and the empty and single-element sets and maps of
 *     {@link java.util.Collections}, into a hash set or map;</li>
 *     <li>a List of {@code java.util} or {@code java.util.concurrent}, into a list.</li>
 *   </ul></li>
 *   <li>Any other List, Set or Map is kept as it is, as the earlier release kept it: an
 *   {@link java.util.IdentityHashMap}, a set backed by a map, a {@link java.util.WeakHashMap}, a view of another
 *   collection (a key set, a sub-map), a wrapper such as {@code Collections.unmodifiableMap} or
 *   {@code Collections.synchronizedList} whose backing collection cannot be seen, and a collection of the user's own,
 *   a subclass of a JDK kind included. Its own equality decides, so a change made to it in place is not seen.</li>
 *   <li>A {@link GroupBy} is kept as a copy of its {@link GroupBy#toMap() map}, and compared by that map.</li>
 *   <li>A joined {@link MutableTuple} holding a copied List, Set or Map, as the value or as a value of a map, is
 *   copied with copies of those sides.</li>
 *   <li>Every other value is kept as it is, with no copy. An object of the user's own that is changed in place is not
 *   copied, so a change made to it in place is not seen.</li>
 * </ul>
 * Nothing deeper is copied: a list held inside a list, or inside a map that is itself a value of a map, is not.
 * <p>
 * What is reused: the list, set or map holding the last copy, when the next value is of the same kind (for a sorted
 * one, with the same comparator); in a list's copy, the array it keeps for an {@link java.util.ArrayList},
 * {@link java.util.Vector}, {@link java.util.Stack}, {@code Arrays.asList} or {@code List.of} list, filled in one bulk
 * copy by the list's {@code toArray} and grown when too short, the slots past the list's length cleared, and for any
 * other list its slots, refilled in place element by element, the ones left over removed; in a hash map's copy, the entries of the non-null keys it already holds, and the copies of their
 * values when those are of the same kind (a null key and its value's copy are made again each time); the keys the
 * value no longer has are looked for only when the copy holds more keys than the value gave. A list's copy
 * therefore allocates nothing once its storage has grown to the list's size, when the list gives fast access by index
 * ({@link java.util.ArrayList}, {@link java.util.Vector}, {@code List.of}, {@code Arrays.asList}); a list without it,
 * such as a {@link java.util.LinkedList}, or a list of {@code java.util.concurrent}, is walked with its iterator, one
 * small object each copy unless the compiler removes it. What may allocate on every copy: a set copy, sorted or not,
 * is cleared and refilled, a new entry for each element; a sorted map's copy is cleared and refilled, a new entry for
 * each key and new copies of its values; a hash map's copy takes a new entry for each new key (and for a null key) and
 * a new copy for a new key's value; storage grows when the value grows; walking a set or map may take an iterator; and
 * a value of another kind gets a new copy. {@code hasMapChanged} keeps a map that is not copied as a plain hash map
 * copy, cleared and refilled each time, as the earlier release did. A flow of sets and maps through these filters is
 * therefore not free of allocation; a value that is not copied costs nothing extra.
 */
public final class HeldValues {

    private HeldValues() {
    }

    /** A copy made here: only these are ever reused as storage, so a user's own object is never written to. */
    private static final class HeldList extends ArrayList<Object> {

        /**
         * Refills this copy with the elements of {@code list}, in place: the slots already here are written over, new
         * ones added at the end and the rest removed, so a list of the same size writes no structure and, once storage
         * has grown, nothing is allocated. A list that gives fast access by index is read by index; a
         * {@link Vector} by index while holding its lock, so the copy is one state of it, as its {@code toArray} would
         * give; a list of {@code java.util.concurrent} and a list without fast access by index with its iterator,
         * which may be allocated (a copy-on-write list's iterator walks one state of it, without an exception).
         */
        void refill(List<?> list) {
            int count;
            if (list instanceof Vector) {
                synchronized (list) {
                    count = refillByIndex(list);
                }
            } else if (list instanceof RandomAccess && !list.getClass().getName().startsWith("java.util.concurrent.")) {
                count = refillByIndex(list);
            } else {
                count = 0;
                for (Object element : list) {
                    put(count++, element);
                }
            }
            int size = size();
            if (count < size) {
                removeRange(count, size);
            }
        }

        private int refillByIndex(List<?> list) {
            int count = list.size();
            for (int i = 0; i < count; i++) {
                put(i, list.get(i));
            }
            return count;
        }

        private void put(int index, Object element) {
            if (index < size()) {
                set(index, element);
            } else {
                add(element);
            }
        }
    }

    /**
     * A copy of a list whose {@code toArray} is one bulk copy of its storage: {@link ArrayList}, {@link Vector},
     * {@link Stack}, {@code Arrays.asList} and {@code List.of}. The elements are copied with {@code toArray} into an
     * array this copy keeps, grown when too short, and the slots past the list's length are cleared, so nothing is
     * held that the list no longer holds and, once the array has grown, nothing is allocated.
     */
    private static final class HeldArray extends AbstractList<Object> implements RandomAccess {

        private static final Object[] NONE = {};
        private Object[] elements = NONE;
        private int size;

        /** Whether {@code list} is of a kind whose {@code toArray} this copy uses. */
        static boolean copies(List<?> list) {
            Class<?> type = list.getClass();
            if (type == ArrayList.class || type == Vector.class || type == Stack.class) {
                return true;
            }
            String name = type.getName();
            return name.equals("java.util.Arrays$ArrayList") || name.equals("java.util.ImmutableCollections$ListN")
                    || name.equals("java.util.ImmutableCollections$List12");
        }

        /** Refills this copy from {@code list}; a {@link Vector} is read while holding its lock, one state of it. */
        void refill(List<?> list) {
            if (list instanceof Vector) {
                synchronized (list) {
                    fill(list);
                }
            } else {
                fill(list);
            }
        }

        private void fill(List<?> list) {
            int count = list.size();
            if (elements.length < count) {
                elements = new Object[Math.max(count, elements.length + (elements.length >> 1))];
            }
            Object[] filled = list.toArray(elements);
            if (filled != elements) {
                // the list grew after its size was read: toArray gave a new array of exactly its length
                elements = filled;
                count = filled.length;
            }
            if (count < size) {
                Arrays.fill(elements, count, size, null);
            }
            size = count;
        }

        /**
         * Whether {@code list} equals this copy, as its own {@code equals} tells for a list of the kinds copied
         * here: each element compared in order with the list's element's {@code equals}, over the length both have,
         * then the lengths. A {@link Vector} is read while holding its lock.
         */
        boolean same(List<?> list) {
            if (list instanceof Vector) {
                synchronized (list) {
                    return compare(list);
                }
            }
            return compare(list);
        }

        private boolean compare(List<?> list) {
            int count = list.size();
            int common = Math.min(count, size);
            for (int i = 0; i < common; i++) {
                if (!Objects.equals(list.get(i), elements[i])) {
                    return false;
                }
            }
            return count == size;
        }

        @Override
        public Object get(int index) {
            if (index < 0 || index >= size) {
                throw new IndexOutOfBoundsException("Index: " + index + ", Size: " + size);
            }
            return elements[index];
        }

        @Override
        public int size() {
            return size;
        }
    }

    private static final class HeldSet extends HashSet<Object> {
    }

    private static final class HeldMap extends HashMap<Object, Object> {
    }

    private static final class HeldSortedSet extends TreeSet<Object> {
        HeldSortedSet(Comparator<Object> comparator) {
            super(comparator);
        }
    }

    private static final class HeldSortedMap extends TreeMap<Object, Object> {
        HeldSortedMap(Comparator<Object> comparator) {
            super(comparator);
        }
    }

    private static final class HeldTuple extends MutableTuple<Object, Object> {
    }

    /** How a value is kept: as it is, or copied into a list, a hash set or map, or a sorted set or map. */
    private static final int AS_IT_IS = 0;
    private static final int LIST = 1;
    private static final int SET = 2;
    private static final int MAP = 3;
    private static final int SORTED_SET = 4;
    private static final int SORTED_MAP = 5;

    /**
     * Whether {@code value} equals what {@link #keep} kept for the last value.
     *
     * @param value the new value, not null
     * @param held  what was kept for the last value, null if none
     * @return true if the value is unchanged
     */
    public static boolean same(Object value, Object held) {
        if (value instanceof GroupBy && (held instanceof HeldMap || held instanceof HeldSortedMap)) {
            return ((GroupBy<?, ?>) value).toMap().equals(held);
        }
        if (held instanceof HeldArray && value instanceof List && HeldArray.copies((List<?>) value)) {
            return ((HeldArray) held).same((List<?>) value);
        }
        return value.equals(held);
    }

    /**
     * What to keep for {@code value}, reusing {@code held} as storage when it is a copy of the same kind.
     *
     * @param value the value just seen
     * @param held  what was kept for the last value
     * @return the copy, or the value itself when it is not copied
     */
    public static Object keep(Object value, Object held) {
        if (value instanceof GroupBy) {
            Map<?, ?> map = ((GroupBy<?, ?>) value).toMap();
            return copyKind(map) == AS_IT_IS ? value : keep(map, held, true);
        }
        return keep(value, held, true);
    }

    /**
     * What {@code hasMapChanged} keeps for {@code map}: as {@link #keep}, except that a map that is not copied is kept
     * as the earlier release kept it, as a plain copy into a hash map with its values as they are.
     *
     * @param map  the map just seen
     * @param held what was kept for the last map
     * @return the copy
     */
    static Object keepMap(Map<?, ?> map, Object held) {
        if (copyKind(map) != AS_IT_IS) {
            return keep(map, held, true);
        }
        HeldMap copy = held instanceof HeldMap ? (HeldMap) held : new HeldMap();
        copy.clear();
        copy.putAll(map);
        return copy;
    }

    /** {@code copyValues}: a map's values are copied too (the top level only). */
    @SuppressWarnings("unchecked")
    private static Object keep(Object value, Object held, boolean copyValues) {
        switch (copyKind(value)) {
            case LIST: {
                List<?> list = (List<?>) value;
                if (HeldArray.copies(list)) {
                    HeldArray copy = held instanceof HeldArray ? (HeldArray) held : new HeldArray();
                    copy.refill(list);
                    return copy;
                }
                HeldList copy = held instanceof HeldList ? (HeldList) held : new HeldList();
                copy.refill(list);
                return copy;
            }
            case SET: {
                HeldSet copy = held instanceof HeldSet ? (HeldSet) held : new HeldSet();
                copy.clear();
                copy.addAll((Collection<?>) value);
                return copy;
            }
            case SORTED_SET: {
                SortedSet<Object> set = (SortedSet<Object>) value;
                HeldSortedSet copy = held instanceof HeldSortedSet
                        && ((HeldSortedSet) held).comparator() == set.comparator()
                        ? (HeldSortedSet) held : new HeldSortedSet((Comparator<Object>) set.comparator());
                copy.clear();
                for (Object element : set) {
                    copy.add(element);
                }
                return copy;
            }
            case MAP:
                return keepHashMap((Map<?, ?>) value, held, copyValues);
            case SORTED_MAP: {
                // cleared and refilled: a key that compares equal to a held key (1.00 and 1.0) need not equal it,
                // and put would keep the held one
                SortedMap<Object, Object> map = (SortedMap<Object, Object>) value;
                HeldSortedMap copy = held instanceof HeldSortedMap
                        && ((HeldSortedMap) held).comparator() == map.comparator()
                        ? (HeldSortedMap) held : new HeldSortedMap((Comparator<Object>) map.comparator());
                copy.clear();
                for (Map.Entry<Object, Object> entry : map.entrySet()) {
                    copy.put(entry.getKey(), copyValues ? keep(entry.getValue(), null, false) : entry.getValue());
                }
                return copy;
            }
            default:
                if (value instanceof MutableTuple) {
                    MutableTuple<?, ?> tuple = (MutableTuple<?, ?>) value;
                    if (isCopied(tuple.getFirst()) || isCopied(tuple.getSecond())) {
                        HeldTuple copy = held instanceof HeldTuple ? (HeldTuple) held : new HeldTuple();
                        copy.setFirst(keep(tuple.getFirst(), copy.getFirst(), false));
                        copy.setSecond(keep(tuple.getSecond(), copy.getSecond(), false));
                        return copy;
                    }
                }
                return value;
        }
    }

    /**
     * A hash map's copy keeps the entries of the non-null keys it already holds, and their values' copies. The keys it
     * holds that the map no longer has are looked for only when there are any: after the map's entries are put, the
     * copy holds every key the map gave, so when it holds no more keys than that it holds no others.
     */
    private static HeldMap keepHashMap(Map<?, ?> map, Object held, boolean copyValues) {
        HeldMap copy = held instanceof HeldMap ? (HeldMap) held : new HeldMap();
        boolean hadKeys = !copy.isEmpty();
        if (hadKeys) {
            // a map that refuses null keys cannot be asked about one
            copy.remove(null);
        }
        int entries = 0;
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            Object key = entry.getKey();
            copy.put(key, copyValues ? keep(entry.getValue(), copy.get(key), false) : entry.getValue());
            entries++;
        }
        if (hadKeys && copy.size() != entries) {
            copy.keySet().retainAll(map.keySet());
        }
        return copy;
    }

    private static boolean isCopied(Object value) {
        return copyKind(value) != AS_IT_IS;
    }

    /**
     * Whether {@link #keep} keeps a copy of {@code value}, a List, Set or Map of a kind listed above, rather than the
     * value itself.
     *
     * @param value the value
     * @return true if a copy is kept
     */
    public static boolean copies(Object value) {
        return isCopied(value);
    }

    /**
     * How {@code value} is kept. A collection is copied only when it is of a JDK kind whose copy answers every question
     * its equality asks as the collection would: the same elements in the same order for a list, the same elements for
     * a set, the same answer to a lookup for a map. So a list of {@code java.util} or {@code java.util.concurrent} is
     * copied, but not a wrapper that hides the list behind it; a hash, linked, enum, concurrent or immutable set or map
     * into a hash set or map; and a {@link TreeSet}, {@link TreeMap} or concurrent skip-list set or map into a tree with
     * the same comparator, with or without one of its own. The class decides, not a supertype, as a subclass may have
     * an equality of its own. Anything else is kept as it is: an identity-based collection, a set backed by a map that
     * cannot be seen, a {@link java.util.WeakHashMap}, a view of another collection, a wrapper such as
     * {@code Collections.unmodifiableMap}, and a collection of the user's own.
     */
    private static int copyKind(Object value) {
        if (value instanceof List) {
            String name = value.getClass().getName();
            return inJavaUtil(name) && !name.startsWith("java.util.Collections$Unmodifiable")
                    && !name.startsWith("java.util.Collections$Synchronized")
                    && !name.startsWith("java.util.Collections$Checked") ? LIST : AS_IT_IS;
        }
        if (!(value instanceof Set) && !(value instanceof Map)) {
            return AS_IT_IS;
        }
        Class<?> type = value.getClass();
        if (type == TreeMap.class || type == ConcurrentSkipListMap.class) {
            return SORTED_MAP;
        }
        if (type == TreeSet.class || type == ConcurrentSkipListSet.class) {
            return SORTED_SET;
        }
        if (type == HashMap.class || type == LinkedHashMap.class || type == Hashtable.class || type == Properties.class
                || type == ConcurrentHashMap.class || type == EnumMap.class) {
            return MAP;
        }
        if (type == HashSet.class || type == LinkedHashSet.class || type == CopyOnWriteArraySet.class
                || type == ConcurrentHashMap.KeySetView.class || value instanceof EnumSet) {
            return SET;
        }
        String name = type.getName();
        if (name.startsWith("java.util.ImmutableCollections$") || name.startsWith("java.util.Collections$Empty")
                || name.startsWith("java.util.Collections$Singleton")) {
            return value instanceof Map ? MAP : SET;
        }
        return AS_IT_IS;
    }

    /** Whether the class named is of the package {@code java.util} or {@code java.util.concurrent}. */
    private static boolean inJavaUtil(String name) {
        int dot = name.lastIndexOf('.');
        return dot == 9 && name.startsWith("java.util.") || dot == 20 && name.startsWith("java.util.concurrent.");
    }
}
