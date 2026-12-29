/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.helpers;

import com.telamin.fluxtion.runtime.flowfunction.groupby.MutableTuple;
import org.junit.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Hashtable;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.Stack;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.Vector;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class HeldValuesTest {

    /** A value of the user's own: kept as it is. */
    public static class Price {
        public int value;
    }

    @Test
    public void numbersTextAndOwnObjectsAreKeptAsTheyAre() {
        Integer number = 1234567;
        String text = "text";
        Price price = new Price();
        assertSame(number, HeldValues.keep(number, null));
        assertSame(text, HeldValues.keep(text, number));
        assertSame(price, HeldValues.keep(price, text));
        price.value = 5;
        assertTrue("an own object changed in place is not seen", HeldValues.same(price, HeldValues.keep(price, null)));
    }

    @Test
    public void aListIsCopiedIntoTheSameStorageEachTime() {
        List<String> list = new ArrayList<>(Arrays.asList("a"));
        Object held = HeldValues.keep(list, null);
        assertNotSame(list, held);
        list.add("b");
        assertFalse("a change in place is seen", HeldValues.same(list, held));
        assertSame("the copy's storage is reused", held, HeldValues.keep(list, held));
        assertTrue(HeldValues.same(list, held));
    }

    @Test
    public void aMapsListValuesAreCopiedAndTheirStorageReused() {
        List<String> pupils = new ArrayList<>(Arrays.asList("Bob"));
        Map<String, List<String>> map = new HashMap<>();
        map.put("A", pupils);
        Map<?, ?> held = (Map<?, ?>) HeldValues.keep(map, null);
        Object heldPupils = held.get("A");
        assertNotSame(pupils, heldPupils);
        pupils.add("Eve");
        assertFalse(HeldValues.same(map, held));
        assertSame(held, HeldValues.keep(map, held));
        assertSame("the value's copy is reused too", heldPupils, held.get("A"));
        map.remove("A");
        HeldValues.keep(map, held);
        assertTrue("a removed key leaves the copy", held.isEmpty());
    }

    @Test
    public void aTupleHoldingAListIsCopiedButAUsersTupleIsNeverWritten() {
        List<String> pupils = new ArrayList<>(Arrays.asList("Bob"));
        MutableTuple<String, List<String>> tuple = new MutableTuple<>("A", pupils);
        Object held = HeldValues.keep(tuple, null);
        assertNotSame(tuple, held);
        pupils.add("Eve");
        assertFalse(HeldValues.same(tuple, held));
        MutableTuple<String, String> plain = new MutableTuple<>("A", "B");
        assertSame("a tuple without a collection is kept as it is", plain, HeldValues.keep(plain, held));
        Object next = HeldValues.keep(tuple, plain);
        assertNotSame("a user's tuple is not used as storage", plain, next);
        assertEquals("B", plain.getSecond());
    }

    @Test
    public void collectionsWithAnEqualityOfTheirOwnAreKeptAsTheyAre() {
        Map<String, Integer> identityMap = new IdentityHashMap<>();
        identityMap.put(new String("a"), 1);
        identityMap.put(new String("a"), 1);
        Set<String> identitySet = Collections.newSetFromMap(new IdentityHashMap<>());
        identitySet.add(new String("a"));
        identitySet.add(new String("a"));
        for (Object value : Arrays.asList(identityMap, identitySet)) {
            assertSame(value.getClass().getName(), value, HeldValues.keep(value, null));
            assertTrue("unchanged, as the earlier release saw it", HeldValues.same(value, HeldValues.keep(value, null)));
        }
    }

    @Test
    public void sortedCollectionsWithoutAComparatorAreCopied() {
        Map<String, Integer> map = new TreeMap<>(Collections.singletonMap("a", 1));
        Set<String> set = new TreeSet<>(Collections.singleton("a"));
        for (Object value : Arrays.<Object>asList(map, set)) {
            Object held = HeldValues.keep(value, null);
            assertNotSame(value.getClass().getName(), value, held);
            assertTrue(HeldValues.same(value, held));
        }
    }

    @Test
    public void aMapValueWithAnEqualityOfItsOwnIsKeptAsItIs() {
        Map<String, Integer> identityMap = new IdentityHashMap<>();
        identityMap.put(new String("a"), 1);
        identityMap.put(new String("a"), 1);
        Map<String, Object> map = new HashMap<>();
        map.put("k", identityMap);
        Map<?, ?> held = (Map<?, ?>) HeldValues.keep(map, null);
        assertNotSame(map, held);
        assertSame(identityMap, held.get("k"));
        assertTrue(HeldValues.same(map, held));
    }

    @Test
    public void hasMapChangedKeepsAPlainCopyOfAMapWithAnEqualityOfItsOwn() {
        Map<String, Integer> identityMap = new IdentityHashMap<>();
        identityMap.put("a", 1);
        Predicates.MapHasChanged changed = new Predicates.MapHasChanged();
        assertTrue(changed.checkMapChanged(identityMap));
        assertFalse(changed.checkMapChanged(identityMap));
        identityMap.put("b", 1);
        assertTrue("a change in place is seen, as before", changed.checkMapChanged(identityMap));
        assertFalse(changed.checkMapChanged(identityMap));
    }

    @Test
    public void aSortedCollectionIsCopiedWithItsComparatorIntoTheSameStorage() {
        SortedMap<String, Object> map = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        List<String> pupils = new ArrayList<>(Arrays.asList("Bob"));
        map.put("a", pupils);
        SortedSet<String> set = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        set.add("a");
        for (Object value : Arrays.<Object>asList(map, set)) {
            Object held = HeldValues.keep(value, null);
            assertNotSame(value, held);
            Comparator<?> comparator = value instanceof SortedMap ? ((SortedMap<?, ?>) held).comparator()
                    : ((SortedSet<?>) held).comparator();
            assertSame("the copy has the value's comparator", String.CASE_INSENSITIVE_ORDER, comparator);
            assertSame("the copy's storage is reused", held, HeldValues.keep(value, held));
        }
        Map<?, ?> held = (Map<?, ?>) HeldValues.keep(map, null);
        assertNotSame("a sorted map's list values are copied too", pupils, held.get("A"));
        pupils.add("Eve");
        assertFalse("a value changed in place is seen", HeldValues.same(map, held));
        SortedMap<String, Object> otherOrder = new TreeMap<>(Comparator.reverseOrder());
        otherOrder.putAll(map);
        Object other = HeldValues.keep(otherOrder, held);
        assertNotSame("a copy with another comparator is not reused", held, other);
        assertSame(otherOrder.comparator(), ((SortedMap<?, ?>) other).comparator());
        MutableTuple<String, Object> tuple = new MutableTuple<>("A", set);
        Object heldTuple = HeldValues.keep(tuple, null);
        set.add("b");
        assertFalse("a tuple holding a sorted set is copied", HeldValues.same(tuple, heldTuple));
    }

    @Test
    public void aKeyThatComparesEqualReplacesTheHeldKey() {
        Map<BigDecimal, String> first = new TreeMap<>(Collections.singletonMap(new BigDecimal("1.0"), "v"));
        Map<BigDecimal, String> second = new TreeMap<>(Collections.singletonMap(new BigDecimal("1.00"), "v"));
        Object held = HeldValues.keep(first, null);
        assertTrue(HeldValues.same(second, held));
        held = HeldValues.keep(second, held);
        assertEquals("one key", 1, ((Map<?, ?>) held).size());
        assertEquals("the key of the last map", 2, ((BigDecimal) ((Map<?, ?>) held).keySet().iterator().next()).scale());
        Map<BigDecimal, String> concurrent = new ConcurrentHashMap<>(second);
        assertEquals(concurrent.equals(second), HeldValues.same(concurrent, held));
    }

    @Test
    public void aHeldNullKeyDoesNotBreakTheCopyOfAMapWithoutNulls() {
        Map<String, Integer> withNull = new HashMap<>();
        withNull.put(null, 1);
        withNull.put("a", 1);
        for (Map<String, Integer> noNulls : Arrays.<Map<String, Integer>>asList(
                new ConcurrentHashMap<>(Collections.singletonMap("a", 1)), new Hashtable<>(Collections.singletonMap("a", 1)))) {
            Object held = HeldValues.keep(withNull, null);
            assertFalse(HeldValues.same(noNulls, held));
            held = HeldValues.keep(noNulls, held);
            assertTrue(noNulls.getClass().getName(), HeldValues.same(noNulls, held));
            Predicates.MapHasChanged changed = new Predicates.MapHasChanged();
            assertTrue(changed.checkMapChanged(withNull));
            assertTrue(changed.checkMapChanged(noNulls));
            assertFalse(changed.checkMapChanged(noNulls));
        }
    }

    // ---- every kind of List, Set and Map of the JDK, against the two filters as the earlier release had them

    /** hasChangedFilter as the earlier release had it: the last value itself, compared with equals. */
    static final class EarlierChangedFilter {
        private Object last;

        boolean changed(Object value) {
            boolean changed = !value.equals(last);
            last = value;
            return changed;
        }
    }

    /** hasMapChanged as the earlier release had it: a HashMap copy of the last map, with its values as they are. */
    static final class EarlierMapChanged {
        private final Map<Object, Object> last = new HashMap<>();

        boolean changed(Object value) {
            Map<?, ?> map = (Map<?, ?>) value;
            boolean changed = !map.equals(last);
            last.clear();
            last.putAll(map);
            return changed;
        }
    }

    private interface Filter {
        boolean changed(Object value);
    }

    private interface FilterKind {
        Filter fresh();
    }

    private static final FilterKind CHANGED_FILTER = () -> new Predicates.HasChanged()::objChanged;
    private static final FilterKind EARLIER_CHANGED_FILTER = () -> new EarlierChangedFilter()::changed;
    private static final FilterKind MAP_CHANGED = () -> new Predicates.MapHasChanged()::checkMapChanged;
    private static final FilterKind EARLIER_MAP_CHANGED = () -> new EarlierMapChanged()::changed;

    /** The elements of a kind's three steps; {@code added} is null for a kind that cannot be changed in place. */
    static final class Elements {
        final List<Object> first;
        final List<Object> equal;
        final List<Object> changed;
        final Object added;

        Elements(List<Object> first, List<Object> equal, List<Object> changed, Object added) {
            this.first = first;
            this.equal = equal;
            this.changed = changed;
            this.added = added;
        }
    }

    private static List<Object> of(Object... elements) {
        return Arrays.asList(elements);
    }

    private static final Object A1 = new String("a");
    private static final Object A2 = new String("a");
    /** Equal text in other objects. */
    private static final Elements TEXT = new Elements(of("a"), of(new String("a")), of("a", "b"), "b");
    private static final Elements TEXT_FIXED = new Elements(of("a"), of(new String("a")), of("a", "b"), null);
    /** Numbers that compare as equal without being equal: 1.0 and 1.00. */
    private static final Elements NUMBERS = new Elements(of(new BigDecimal("1.0")), of(new BigDecimal("1.00")),
            of(new BigDecimal("1.0"), new BigDecimal("2")), new BigDecimal("2"));
    private static final Elements LETTER_CASE = new Elements(of("a"), of("A"), of("a", "b"), "b");
    /** The same objects; the change adds an equal object that is not the same. */
    private static final Elements SAME_OBJECTS = new Elements(of(A1), of(A1), of(A1, A2), A2);
    private static final Elements UNITS = new Elements(of(TimeUnit.SECONDS), of(TimeUnit.SECONDS),
            of(TimeUnit.SECONDS, TimeUnit.MINUTES), TimeUnit.MINUTES);
    private static final Elements NONE = new Elements(of(), of(), of("b"), null);
    private static final Elements NULLS = new Elements(of((Object) null), of((Object) null), of(null, "b"), "b");

    /** What a change in place of a wrapper or view is made to. */
    private static final Map<Object, Object> BEHIND = new IdentityHashMap<>();

    private static <T> T behind(T value, Object changedThrough) {
        BEHIND.put(value, changedThrough);
        return value;
    }

    /** One kind: its name, whether it is copied, its elements, and how a value is made (a map maps each to "v"). */
    static final class Kind {
        final String name;
        final boolean copied;
        final Elements elements;
        final Function<List<Object>, Object> make;

        Kind(String name, boolean copied, Elements elements, Function<List<Object>, Object> make) {
            this.name = name;
            this.copied = copied;
            this.elements = elements;
            this.make = make;
        }

        @SuppressWarnings("unchecked")
        void changeInPlace(Object value) {
            Object target = BEHIND.containsKey(value) ? BEHIND.get(value) : value;
            if (target instanceof Map) {
                ((Map<Object, Object>) target).put(elements.added, "v");
            } else {
                ((Collection<Object>) target).add(elements.added);
            }
        }

        @Override
        public String toString() {
            return name;
        }
    }

    private static <M extends Map<Object, Object>> M fill(M map, List<Object> keys) {
        for (Object key : keys) {
            map.put(key, "v");
        }
        return map;
    }

    private static <C extends Collection<Object>> C fill(C collection, List<Object> elements) {
        collection.addAll(elements);
        return collection;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Comparator<Object> letterCase() {
        return (Comparator) String.CASE_INSENSITIVE_ORDER;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Comparator<Object> reversed() {
        return (Comparator) Collections.reverseOrder();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Comparator<Object> nullsFirst() {
        return (Comparator) Comparator.nullsFirst((Comparator) Comparator.naturalOrder());
    }

    private static final BigDecimal TEN = BigDecimal.TEN;

    /** A user's own list: an ArrayList with nothing changed. */
    public static class PlainList extends ArrayList<Object> {
    }

    /** A user's own list whose equality asks for its own class, as a generated equals does. */
    public static class OwnEqualsList extends ArrayList<Object> {
        @Override
        public boolean equals(Object o) {
            return o instanceof OwnEqualsList && super.equals(o);
        }

        @Override
        public int hashCode() {
            return super.hashCode();
        }
    }

    public static class PlainSet extends HashSet<Object> {
    }

    public static class OwnEqualsSet extends HashSet<Object> {
        @Override
        public boolean equals(Object o) {
            return o instanceof OwnEqualsSet && super.equals(o);
        }

        @Override
        public int hashCode() {
            return super.hashCode();
        }
    }

    public static class PlainMap extends HashMap<Object, Object> {
    }

    public static class OwnEqualsMap extends HashMap<Object, Object> {
        @Override
        public boolean equals(Object o) {
            return o instanceof OwnEqualsMap && super.equals(o);
        }

        @Override
        public int hashCode() {
            return super.hashCode();
        }
    }

    private static final List<Kind> KINDS = Arrays.asList(
            // lists: equal when the same elements are in the same order (equals)
            new Kind("ArrayList", true, TEXT, l -> fill(new ArrayList<>(), l)),
            new Kind("LinkedList", true, TEXT, l -> fill(new LinkedList<>(), l)),
            new Kind("Vector", true, TEXT, l -> fill(new Vector<>(), l)),
            new Kind("Stack", true, TEXT, l -> fill(new Stack<>(), l)),
            new Kind("CopyOnWriteArrayList", true, TEXT, l -> fill(new CopyOnWriteArrayList<>(), l)),
            new Kind("ArrayList.subList", true, TEXT, l -> {
                List<Object> all = fill(new ArrayList<>(), l);
                all.add("end");
                return all.subList(0, l.size());
            }),
            new Kind("List.reversed", true, TEXT, l -> fill(new ArrayList<>(), l).reversed()),
            new Kind("Arrays.asList", true, TEXT_FIXED, l -> Arrays.asList(l.toArray())),
            new Kind("List.of", true, TEXT_FIXED, l -> List.of(l.toArray())),
            new Kind("Collections.nCopies", true, TEXT_FIXED, l -> Collections.nCopies(l.size(), l.get(0))),
            new Kind("emptyList, singletonList", true, NONE,
                    l -> l.isEmpty() ? Collections.emptyList() : Collections.singletonList(l.get(0))),
            new Kind("unmodifiableList", false, TEXT, l -> {
                List<Object> list = fill(new ArrayList<>(), l);
                return behind(Collections.unmodifiableList(list), list);
            }),
            new Kind("synchronizedList", false, TEXT, l -> Collections.synchronizedList(fill(new ArrayList<>(), l))),
            new Kind("checkedList", false, TEXT, l -> Collections.checkedList(fill(new ArrayList<>(), l), Object.class)),
            new Kind("Vector.subList", false, TEXT, l -> {
                Vector<Object> all = fill(new Vector<>(), l);
                all.add("end");
                return all.subList(0, l.size());
            }),
            new Kind("own ArrayList", false, TEXT, l -> fill(new PlainList(), l)),
            new Kind("own List with its own equals", false, TEXT, l -> fill(new OwnEqualsList(), l)),
            // sets: equal when each holds the other's elements (asked of the new set; a copy's elements are read)
            new Kind("HashSet", true, TEXT, l -> fill(new HashSet<>(), l)),
            new Kind("HashSet with null", true, NULLS, l -> fill(new HashSet<>(), l)),
            new Kind("LinkedHashSet", true, TEXT, l -> fill(new LinkedHashSet<>(), l)),
            new Kind("CopyOnWriteArraySet", true, TEXT, l -> fill(new CopyOnWriteArraySet<>(), l)),
            new Kind("ConcurrentHashMap.newKeySet", true, TEXT, l -> fill(ConcurrentHashMap.newKeySet(), l)),
            new Kind("EnumSet", true, UNITS, l -> {
                EnumSet<TimeUnit> set = EnumSet.noneOf(TimeUnit.class);
                for (Object unit : l) {
                    set.add((TimeUnit) unit);
                }
                return set;
            }),
            new Kind("Set.of", true, TEXT_FIXED, l -> Set.of(l.toArray())),
            new Kind("emptySet, singleton", true, NONE,
                    l -> l.isEmpty() ? Collections.emptySet() : Collections.singleton(l.get(0))),
            new Kind("TreeSet", true, NUMBERS, l -> fill(new TreeSet<>(), l)),
            new Kind("TreeSet, comparator: letter case", true, LETTER_CASE, l -> fill(new TreeSet<>(letterCase()), l)),
            new Kind("TreeSet, comparator: reversed", true, NUMBERS, l -> fill(new TreeSet<>(reversed()), l)),
            new Kind("TreeSet.headSet", true, NUMBERS, l -> fill(new TreeSet<>(), l).headSet(TEN, true)),
            new Kind("ConcurrentSkipListSet", true, NUMBERS, l -> fill(new ConcurrentSkipListSet<>(), l)),
            new Kind("ConcurrentSkipListSet, comparator: letter case", true, LETTER_CASE,
                    l -> fill(new ConcurrentSkipListSet<>(letterCase()), l)),
            new Kind("newSetFromMap(IdentityHashMap)", false, SAME_OBJECTS,
                    l -> fill(Collections.newSetFromMap(new IdentityHashMap<>()), l)),
            new Kind("newSetFromMap(HashMap)", false, TEXT, l -> fill(Collections.newSetFromMap(new HashMap<>()), l)),
            new Kind("HashMap.keySet", false, TEXT, l -> {
                Map<Object, Object> map = fill(new HashMap<>(), l);
                return behind(map.keySet(), map);
            }),
            new Kind("TreeMap.keySet", false, NUMBERS, l -> {
                Map<Object, Object> map = fill(new TreeMap<>(), l);
                return behind(map.keySet(), map);
            }),
            new Kind("IdentityHashMap.keySet", false, SAME_OBJECTS, l -> {
                Map<Object, Object> map = fill(new IdentityHashMap<>(), l);
                return behind(map.keySet(), map);
            }),
            new Kind("unmodifiableSet", false, TEXT, l -> {
                Set<Object> set = fill(new HashSet<>(), l);
                return behind(Collections.unmodifiableSet(set), set);
            }),
            new Kind("synchronizedSet", false, TEXT, l -> Collections.synchronizedSet(fill(new HashSet<>(), l))),
            new Kind("unmodifiableSortedSet", false, NUMBERS, l -> {
                SortedSet<Object> set = fill(new TreeSet<>(), l);
                return behind(Collections.unmodifiableSortedSet(set), set);
            }),
            new Kind("emptySortedSet", false, NONE, l -> l.isEmpty() ? Collections.emptySortedSet() : fill(new TreeSet<>(), l)),
            new Kind("own HashSet", false, TEXT, l -> fill(new PlainSet(), l)),
            new Kind("own Set with its own equals", false, TEXT, l -> fill(new OwnEqualsSet(), l)),
            // maps: equal when the same keys map to equal values (the other map is asked for each key)
            new Kind("HashMap", true, TEXT, l -> fill(new HashMap<>(), l)),
            new Kind("HashMap with a null key", true, NULLS, l -> fill(new HashMap<>(), l)),
            new Kind("LinkedHashMap", true, TEXT, l -> fill(new LinkedHashMap<>(), l)),
            new Kind("LinkedHashMap, access order", true, TEXT, l -> fill(new LinkedHashMap<>(4, 0.75f, true), l)),
            new Kind("Hashtable", true, TEXT, l -> fill(new Hashtable<>(), l)),
            new Kind("Properties", true, TEXT, l -> fill(new Properties(), l)),
            new Kind("ConcurrentHashMap", true, TEXT, l -> fill(new ConcurrentHashMap<>(), l)),
            new Kind("EnumMap", true, UNITS, l -> {
                Map<TimeUnit, Object> map = new EnumMap<>(TimeUnit.class);
                for (Object unit : l) {
                    map.put((TimeUnit) unit, "v");
                }
                return map;
            }),
            new Kind("Map.of", true, TEXT_FIXED, l -> Map.copyOf(fill(new HashMap<>(), l))),
            new Kind("emptyMap, singletonMap", true, NONE,
                    l -> l.isEmpty() ? Collections.emptyMap() : Collections.singletonMap(l.get(0), "v")),
            new Kind("TreeMap", true, NUMBERS, l -> fill(new TreeMap<>(), l)),
            new Kind("TreeMap, comparator: letter case", true, LETTER_CASE, l -> fill(new TreeMap<>(letterCase()), l)),
            new Kind("TreeMap, comparator: reversed", true, NUMBERS, l -> fill(new TreeMap<>(reversed()), l)),
            new Kind("TreeMap, comparator: nulls first, a null key", true, NULLS, l -> fill(new TreeMap<>(nullsFirst()), l)),
            new Kind("ConcurrentSkipListMap", true, NUMBERS, l -> fill(new ConcurrentSkipListMap<>(), l)),
            new Kind("ConcurrentSkipListMap, comparator: letter case", true, LETTER_CASE,
                    l -> fill(new ConcurrentSkipListMap<>(letterCase()), l)),
            new Kind("IdentityHashMap", false, SAME_OBJECTS, l -> fill(new IdentityHashMap<>(), l)),
            new Kind("WeakHashMap", false, TEXT, l -> fill(new WeakHashMap<>(), l)),
            new Kind("unmodifiableMap", false, TEXT, l -> {
                Map<Object, Object> map = fill(new HashMap<>(), l);
                return behind(Collections.unmodifiableMap(map), map);
            }),
            new Kind("synchronizedMap", false, TEXT, l -> Collections.synchronizedMap(fill(new HashMap<>(), l))),
            new Kind("checkedMap", false, TEXT,
                    l -> Collections.checkedMap(fill(new HashMap<>(), l), Object.class, Object.class)),
            new Kind("unmodifiableSortedMap", false, NUMBERS, l -> {
                SortedMap<Object, Object> map = fill(new TreeMap<>(), l);
                return behind(Collections.unmodifiableSortedMap(map), map);
            }),
            new Kind("emptySortedMap", false, NONE, l -> l.isEmpty() ? Collections.emptySortedMap() : fill(new TreeMap<>(), l)),
            new Kind("TreeMap.headMap", false, NUMBERS, l -> fill(new TreeMap<>(), l).headMap(TEN)),
            new Kind("TreeMap.descendingMap", false, NUMBERS, l -> fill(new TreeMap<>(), l).descendingMap()),
            new Kind("own HashMap", false, TEXT, l -> fill(new PlainMap(), l)),
            new Kind("own Map with its own equals", false, TEXT, l -> fill(new OwnEqualsMap(), l))
    );

    private static final String[] STEPS = {"equal again", "changed", "changed in place"};
    private static final boolean[] RIGHT = {false, true, true};

    /** The answers of fresh filters to the three steps; {@code around} gives what the filter is given for a value. */
    private static Boolean[] answers(Kind kind, FilterKind filterKind, Function<Object, Object> around) {
        Elements e = kind.elements;
        Boolean[] answers = new Boolean[3];
        Filter filter = filterKind.fresh();
        filter.changed(around.apply(kind.make.apply(e.first)));
        answers[0] = filter.changed(around.apply(kind.make.apply(e.equal)));
        filter = filterKind.fresh();
        filter.changed(around.apply(kind.make.apply(e.first)));
        answers[1] = filter.changed(around.apply(kind.make.apply(e.changed)));
        if (e.added != null) {
            filter = filterKind.fresh();
            Object value = kind.make.apply(e.first);
            filter.changed(around.apply(value));
            kind.changeInPlace(value);
            answers[2] = filter.changed(around.apply(value));
        }
        return answers;
    }

    private static String text(Boolean[] answers) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < answers.length; i++) {
            text.append(answers[i] == null ? "-" : answers[i] == RIGHT[i] ? "right" : "WRONG").append(i < 2 ? " / " : "");
        }
        return text.toString();
    }

    private static Object inAMap(Object value) {
        Map<String, Object> map = new HashMap<>();
        map.put("k", value);
        return map;
    }

    /**
     * Every kind: a copied kind answers all three steps rightly, by its own equality; a kind that is not copied answers
     * as the earlier release did. Neither is ever wrong where the earlier release was right.
     */
    private void everyKind(String what, FilterKind now, FilterKind earlier, Function<Object, Object> around, boolean mapsOnly) {
        List<String> wrong = new ArrayList<>();
        System.out.println("| " + what + " | copied | earlier release | now |");
        for (Kind kind : KINDS) {
            Object sample = kind.make.apply(kind.elements.first);
            if (mapsOnly && !(sample instanceof Map)) {
                continue;
            }
            assertTrue(kind + ": equal again is equal by its own equality",
                    kind.make.apply(kind.elements.equal).equals(sample));
            assertFalse(kind + ": changed is not equal", kind.make.apply(kind.elements.changed).equals(sample));
            Boolean[] earlierAnswers = answers(kind, earlier, around);
            Boolean[] nowAnswers = answers(kind, now, around);
            System.out.println("| " + kind + " | " + kind.copied + " | " + text(earlierAnswers) + " | " + text(nowAnswers) + " |");
            for (int i = 0; i < 3; i++) {
                if (nowAnswers[i] == null) {
                    continue;
                }
                boolean expected = kind.copied ? RIGHT[i] : earlierAnswers[i];
                if (nowAnswers[i] != expected) {
                    wrong.add(kind + ", " + STEPS[i] + ": changed=" + nowAnswers[i] + ", expected " + expected
                            + (earlierAnswers[i] == RIGHT[i] && nowAnswers[i] != RIGHT[i] ? ", worse than the earlier release" : ""));
                }
            }
        }
        assertTrue(wrong.size() + " wrong answers:\n" + String.join("\n", wrong), wrong.isEmpty());
    }

    @Test
    public void everyKindIsCopiedOrKeptAsListed() {
        List<String> wrong = new ArrayList<>();
        for (Kind kind : KINDS) {
            Object value = kind.make.apply(kind.elements.first);
            Object held = HeldValues.keep(value, null);
            assertNotNull(held);
            if ((held != value) != kind.copied) {
                wrong.add(kind + " (" + value.getClass().getName() + "): copied=" + (held != value));
            }
        }
        assertTrue(String.join("\n", wrong), wrong.isEmpty());
    }

    @Test
    public void hasChangedFilterOnEveryKind() {
        everyKind("hasChangedFilter", CHANGED_FILTER, EARLIER_CHANGED_FILTER, v -> v, false);
    }

    @Test
    public void hasChangedFilterOnEveryKindAsAMapValue() {
        everyKind("hasChangedFilter, as a map value", CHANGED_FILTER, EARLIER_CHANGED_FILTER, HeldValuesTest::inAMap, false);
    }

    @Test
    public void hasMapChangedOnEveryKindOfMap() {
        everyKind("hasMapChanged", MAP_CHANGED, EARLIER_MAP_CHANGED, v -> v, true);
    }

    @Test
    public void hasMapChangedOnEveryKindAsAMapValue() {
        everyKind("hasMapChanged, as a map value", MAP_CHANGED, EARLIER_MAP_CHANGED, HeldValuesTest::inAMap, false);
    }
}
