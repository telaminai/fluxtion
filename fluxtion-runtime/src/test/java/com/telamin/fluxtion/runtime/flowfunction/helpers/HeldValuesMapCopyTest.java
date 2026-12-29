/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.flowfunction.helpers;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * The copy of a hash map holds the map's keys and no others, whether the next map has the same keys, other keys of the
 * same number, fewer or more, with or without a null key; with the same keys, the copies of its values are reused.
 */
public class HeldValuesMapCopyTest {

    private static Map<Object, Object> map(Object... keysAndValues) {
        Map<Object, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            map.put(keysAndValues[i], keysAndValues[i + 1]);
        }
        return map;
    }

    @Test
    public void theCopyHoldsTheMapsKeysAndNoOthers() {
        List<Map<Object, Object>> states = Arrays.asList(
                map("a", 1, "b", 2),
                map("a", 1, "b", 3),
                map("a", 1, "c", 3),
                map("a", 1),
                map("a", 1, "b", 2, "c", 3, "d", 4),
                map(null, 0, "a", 1, "b", 2, "c", 3),
                map("a", 1, "b", 2, "c", 3, "e", 5),
                map(),
                map("x", 9));
        for (Map<Object, Object> kind : Arrays.<Map<Object, Object>>asList(new HashMap<>(), new Hashtable<>(),
                new ConcurrentHashMap<>(), new LinkedHashMap<>())) {
            Object held = null;
            for (Map<Object, Object> state : states) {
                boolean nullKey = state.containsKey(null);
                if (nullKey && !(kind instanceof HashMap)) {
                    continue;
                }
                kind.clear();
                kind.putAll(state);
                Object next = HeldValues.keep(kind, held);
                if (held != null) {
                    assertSame(kind.getClass().getSimpleName() + ": the copy's storage is reused", held, next);
                }
                held = next;
                assertEquals(kind.getClass().getSimpleName(), state, held);
                assertEquals(state.size(), ((Map<?, ?>) held).size());
                assertTrue(HeldValues.same(kind, held));
            }
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    public void withTheSameKeysTheCopiesOfTheValuesAreReused() {
        Map<Object, Object> map = new HashMap<>();
        map.put("a", new ArrayList<>(Arrays.asList(1, 2)));
        map.put("b", new ArrayList<>(Arrays.asList(3)));
        Map<?, ?> held = (Map<?, ?>) HeldValues.keep(map, null);
        Object copyOfA = held.get("a");
        ((List<Object>) map.get("a")).add(4);
        assertFalse("a change in place is seen", HeldValues.same(map, held));
        assertSame(held, HeldValues.keep(map, held));
        assertSame("the copy of a value is reused", copyOfA, held.get("a"));
        assertEquals(map, held);
        map.remove("b");
        map.put("c", new ArrayList<>());
        assertSame(held, HeldValues.keep(map, held));
        assertEquals(map, held);
        assertSame(copyOfA, held.get("a"));
    }
}
