/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.groupby;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;

/**
 * A join's input can hold one value object for a key and change it in place. When that input reports the key changed,
 * the join reports it changed too, though the value it holds is the same object. A key reported by an input in an
 * earlier call, or given a new value equal to the one held, is not reported.
 */
public class JoinChangedInPlaceTest {

    private final GroupByHashMap<String, String> schools = new GroupByHashMap<>();
    private final GroupByHashMap<String, List<String>> pupils = new GroupByHashMap<>();
    private final List<String> rgs = new ArrayList<>();

    private static <V> void put(GroupByHashMap<String, V> side, String key, V value, ChangeOp op) {
        side.toMap().put(key, value);
        side.setDelta(GroupByDelta.incremental(Collections.singletonList(new Change<>(key, value, op))));
    }

    private static String changes(GroupBy<?, ?> joined) {
        StringBuilder sb = new StringBuilder();
        for (Object o : joined.delta().entries()) {
            Change<?, ?> c = (Change<?, ?>) o;
            sb.append(c.op()).append(' ').append(c.key()).append(' ');
        }
        return sb.toString().trim();
    }

    private void check(AbstractJoin join) {
        put(schools, "RGS", "RGS", ChangeOp.ADD);
        rgs.add("Bob");
        put(pupils, "RGS", rgs, ChangeOp.ADD);
        assertEquals("ADD RGS", changes(join.join(schools, pupils)));

        rgs.add("Ashkay");
        put(pupils, "RGS", rgs, ChangeOp.UPDATE);
        assertEquals("the list changed in place", "UPDATE RGS", changes(join.join(schools, pupils)));

        assertEquals("neither input changed since the last call", "", changes(join.join(schools, pupils)));

        put(schools, "RGS", new String("RGS"), ChangeOp.UPDATE);
        assertEquals("an equal school; the pupils' change is an earlier one", "", changes(join.join(schools, pupils)));

        rgs.add("Chelsea");
        put(pupils, "RGS", rgs, ChangeOp.UPDATE);
        assertEquals("UPDATE RGS", changes(join.join(schools, pupils)));
        assertEquals(3, ((List<?>) join.joinedGroup.toMap().get("RGS").getSecond()).size());
    }

    @Test
    public void innerJoin() {
        check(new InnerJoin());
    }

    @Test
    public void leftJoin() {
        check(new LeftJoin());
    }

    @Test
    public void rightJoin() {
        check(new RightJoin());
    }

    @Test
    public void outerJoin() {
        check(new OuterJoin());
    }

    /** The list is the left input: the same holds with the sides swapped. */
    @Test
    public void listOnTheLeft() {
        InnerJoin join = new InnerJoin();
        put(schools, "RGS", "RGS", ChangeOp.ADD);
        rgs.add("Bob");
        put(pupils, "RGS", rgs, ChangeOp.ADD);
        assertEquals("ADD RGS", changes(join.join(pupils, schools)));
        rgs.add("Ashkay");
        put(pupils, "RGS", rgs, ChangeOp.UPDATE);
        assertEquals("UPDATE RGS", changes(join.join(pupils, schools)));
        assertEquals("", changes(join.join(pupils, schools)));
    }
}
