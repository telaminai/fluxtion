/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.flowfunction.helpers;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import java.util.Stack;
import java.util.function.Function;
import java.util.Vector;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * The copy of a list: the same elements in the same order, nulls included, into the same storage as the list grows and
 * shrinks; and for a list made to be shared between threads, a list another thread changes while it is copied is
 * copied as one of the states it went through, without an exception.
 */
public class HeldValuesListCopyTest {

    @Test
    public void aListGrowingAndShrinkingIsCopiedIntoTheSameStorage() {
        for (List<Object> list : Arrays.<List<Object>>asList(new ArrayList<>(), new LinkedList<>(), new Vector<>(),
                new CopyOnWriteArrayList<>())) {
            Object held = HeldValues.keep(list, null);
            List<List<Object>> states = Arrays.asList(Arrays.asList("a", null, "c"), Arrays.asList("a"),
                    Arrays.asList(null, null, "b", "c", "d"), Arrays.asList(), Arrays.asList("d", "c", "b", "a"),
                    Arrays.asList("d", "c", "b", "e"));
            for (List<Object> state : states) {
                list.clear();
                list.addAll(state);
                assertSame(list.getClass().getSimpleName() + ": the copy's storage is reused", held,
                        HeldValues.keep(list, held));
                assertEquals(list.getClass().getSimpleName(), state, held);
                assertTrue(HeldValues.same(list, held));
            }
        }
    }

    /** Every kind of list copied, made from the given elements. */
    private static List<Function<List<Object>, List<Object>>> kinds() {
        return Arrays.asList(ArrayList::new, LinkedList::new, Vector::new, l -> {
            Stack<Object> stack = new Stack<>();
            stack.addAll(l);
            return stack;
        }, CopyOnWriteArrayList::new, l -> Arrays.asList(l.toArray()), l -> {
            List<Object> longer = new ArrayList<>(l);
            longer.add(0, "first");
            return longer.subList(1, longer.size());
        });
    }

    @Test
    public void aListOfAnotherKindIsComparedByItsElements() {
        List<List<Object>> states = Arrays.asList(Arrays.asList("a", "b"), Arrays.asList("a", "b", "c"),
                Arrays.asList("a"), Arrays.asList(), Arrays.asList("a", null), Arrays.asList("a", "x"));
        for (Function<List<Object>, List<Object>> first : kinds()) {
            for (Function<List<Object>, List<Object>> second : kinds()) {
                for (List<Object> was : states) {
                    for (List<Object> now : states) {
                        List<Object> before = first.apply(was);
                        List<Object> after = second.apply(now);
                        Object held = HeldValues.keep(before, null);
                        String what = before.getClass().getSimpleName() + " " + was + " then "
                                + after.getClass().getSimpleName() + " " + now;
                        assertEquals(what, was.equals(now), HeldValues.same(after, held));
                        held = HeldValues.keep(after, held);
                        assertEquals(what, now, held);
                        assertTrue(what, HeldValues.same(after, held));
                        assertEquals(what, was.equals(now), HeldValues.same(first.apply(was), held));
                    }
                }
            }
        }
        List<Object> of = Arrays.asList("a", "b");
        Object held = HeldValues.keep(listOf("a", "b"), null);
        assertTrue(HeldValues.same(of, held));
        assertTrue(HeldValues.same(new LinkedList<>(of), held));
        assertFalse(HeldValues.same(listOf("a"), held));
        held = HeldValues.keep(listOf("a"), held);
        assertEquals(Arrays.asList("a"), held);
        assertTrue(HeldValues.same(listOf("a"), held));
    }

    /** {@code List.of}, built through the JDK's own method where there is one. */
    @SuppressWarnings("unchecked")
    private static List<Object> listOf(Object... elements) {
        try {
            return (List<Object>) List.class.getMethod("of", Object[].class).invoke(null, (Object) elements);
        } catch (ReflectiveOperationException noListOf) {
            return Arrays.asList(elements);
        }
    }

    @Test
    public void aSharedListChangedByAnotherThreadIsCopiedAsOneOfItsStates() throws Exception {
        sharedList(new CopyOnWriteArrayList<>());
        sharedList(new Vector<>());
    }

    private static void sharedList(List<Object> list) throws Exception {
        List<Object> shorter = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            shorter.add(i);
        }
        List<Object> longer = new ArrayList<>(shorter);
        longer.add(50);
        list.addAll(shorter);
        AtomicBoolean stop = new AtomicBoolean();
        AtomicReference<Throwable> failed = new AtomicReference<>();
        Thread writer = new Thread(() -> {
            try {
                while (!stop.get()) {
                    // one element at a time, each change atomic (Vector.addAll counts its change outside its lock,
                    // so even Vector.equals may see it half made), so that every state is the shorter or the longer
                    if (list.size() == 50) {
                        list.add(50);
                    } else {
                        list.remove(50);
                    }
                }
            } catch (Throwable t) {
                failed.set(t);
            }
        });
        writer.start();
        try {
            Predicates.HasChanged filter = new Predicates.HasChanged();
            Object held = null;
            for (int i = 0; i < 20_000; i++) {
                filter.objChanged(list);
                held = HeldValues.keep(list, held);
                assertTrue(list.getClass().getSimpleName() + ": a copy is one of the states, was " + held,
                        held.equals(shorter) || held.equals(longer));
            }
        } finally {
            stop.set(true);
            writer.join();
        }
        assertNull(failed.get());
    }
}
