/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.groupby;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import static org.junit.Assert.assertEquals;

/**
 * An input of a join may report a key again whose value did not change: a sliding window reports every key it holds
 * on each roll, a bounded list a key whose list rolled to the same elements, a set a key given an element it already
 * held. The join reports a key only when its value differs from the one the join last reported for it, whatever object
 * holds the value; a value changed in place since then is reported. A value of the user's own class that cannot be
 * copied, reported by its input as the same object, is reported, as the join cannot tell.
 */
public class JoinRepeatedValueTest {

    private final GroupByHashMap<String, Object> left = new GroupByHashMap<>();
    private final GroupByHashMap<String, Object> right = new GroupByHashMap<>();

    /** A value of the user's own, changed in place, that the join cannot copy. */
    public static final class Counter {
        int count;

        @Override
        public boolean equals(Object o) {
            return o instanceof Counter && ((Counter) o).count == count;
        }

        @Override
        public int hashCode() {
            return count;
        }
    }

    /** Puts {@code value} for EQ and reports it in a new delta, as an input that changed does. */
    private static void report(GroupByHashMap<String, Object> side, Object value) {
        boolean added = !side.toMap().containsKey("EQ");
        side.toMap().put("EQ", value);
        side.setDelta(GroupByDelta.incremental(Collections.singletonList(
                new Change<>("EQ", value, added ? ChangeOp.ADD : ChangeOp.UPDATE))));
    }

    private static void remove(GroupByHashMap<String, Object> side) {
        Object previous = side.toMap().remove("EQ");
        side.setDelta(GroupByDelta.incremental(Collections.singletonList(Change.delete("EQ", previous))));
    }

    private String changes(AbstractJoin join) {
        StringBuilder sb = new StringBuilder();
        for (Object o : join.join(left, right).delta().entries()) {
            Change<?, ?> c = (Change<?, ?>) o;
            sb.append(c.op()).append(' ').append(c.key()).append(' ');
        }
        return sb.toString().trim();
    }

    private static List<Supplier<AbstractJoin>> joins() {
        List<Supplier<AbstractJoin>> joins = new ArrayList<>();
        joins.add(InnerJoin::new);
        joins.add(LeftJoin::new);
        joins.add(RightJoin::new);
        joins.add(OuterJoin::new);
        return joins;
    }

    /**
     * For each kind of join, with {@code value} on the left and then on the right: the key added, then reported
     * again with the same object, which is no change.
     */
    private void reportedAgainIsNoChange(Supplier<Object> value) {
        for (Supplier<AbstractJoin> kind : joins()) {
            for (boolean onTheLeft : new boolean[]{true, false}) {
                left.reset();
                right.reset();
                AbstractJoin join = kind.get();
                Object v = value.get();
                GroupByHashMap<String, Object> side = onTheLeft ? left : right;
                report(left, onTheLeft ? v : "L");
                report(right, onTheLeft ? "R" : v);
                String name = join.getClass().getSimpleName() + (onTheLeft ? " left " : " right ") + v;
                assertEquals(name, "ADD EQ", changes(join));
                report(side, v);
                assertEquals(name + ": reported again", "", changes(join));
                report(side, v);
                report(onTheLeft ? right : left, onTheLeft ? "R" : "L");
                assertEquals(name + ": both reported again", "", changes(join));
            }
        }
    }

    @Test
    public void aSmallNumberReportedAgainIsNoChange() {
        reportedAgainIsNoChange(() -> 30);
    }

    @Test
    public void aLargeNumberReportedAgainIsNoChange() {
        reportedAgainIsNoChange(() -> 3000);
    }

    @Test
    public void aStringReportedAgainIsNoChange() {
        reportedAgainIsNoChange(() -> "thirty");
    }

    @Test
    public void aDecimalReportedAgainIsNoChange() {
        reportedAgainIsNoChange(() -> new java.math.BigDecimal("30.00"));
    }

    @Test
    public void aListReportedAgainIsNoChange() {
        reportedAgainIsNoChange(() -> new ArrayList<>(Arrays.asList("Bob", "Ann")));
    }

    @Test
    public void aSetReportedAgainIsNoChange() {
        reportedAgainIsNoChange(() -> new HashSet<>(Arrays.asList("Bob", "Ann")));
    }

    @Test
    public void aJoinedPairReportedAgainIsNoChange() {
        reportedAgainIsNoChange(() -> new MutableTuple<>(30, 3));
    }

    @Test
    public void aListChangedInPlaceIsAChange_rolledToTheSameElementsIsNot() {
        for (Supplier<AbstractJoin> kind : joins()) {
            left.reset();
            right.reset();
            AbstractJoin join = kind.get();
            List<String> pupils = new ArrayList<>(Arrays.asList("Bob"));
            report(left, "RGS");
            report(right, pupils);
            assertEquals("ADD EQ", changes(join));
            pupils.add("Bob");
            report(right, pupils);
            assertEquals("UPDATE EQ", changes(join));
            pupils.remove(0);
            pupils.add("Bob");
            report(right, pupils);
            assertEquals("rolled to [Bob, Bob] again", "", changes(join));
            pupils.set(1, "Ann");
            report(right, pupils);
            assertEquals("UPDATE EQ", changes(join));
            report(left, "RGS");
            assertEquals("the school reported again", "", changes(join));
            pupils.add("Cy");
            assertEquals("changed in place since the join reported it, though no input reported it again",
                    "UPDATE EQ", changes(join));
        }
    }

    @Test
    public void aSetGivenAnElementItHeldIsNoChange() {
        for (Supplier<AbstractJoin> kind : joins()) {
            left.reset();
            right.reset();
            AbstractJoin join = kind.get();
            Set<String> pupils = new HashSet<>(Arrays.asList("Bob"));
            report(left, "RGS");
            report(right, pupils);
            assertEquals("ADD EQ", changes(join));
            pupils.add("Bob");
            report(right, pupils);
            assertEquals("", changes(join));
            pupils.add("Ann");
            report(right, pupils);
            assertEquals("UPDATE EQ", changes(join));
        }
    }

    /** A join of joins: the inner join's pair is the same object, changed in place or reported again unchanged. */
    @Test
    public void aJoinedPairChangedInPlaceIsAChange() {
        for (Supplier<AbstractJoin> kind : joins()) {
            left.reset();
            right.reset();
            AbstractJoin join = kind.get();
            MutableTuple<Object, Object> pair = new MutableTuple<>(30, 3);
            report(left, pair);
            report(right, 6);
            assertEquals("ADD EQ", changes(join));
            pair.setFirst(20).setSecond(2);
            report(left, pair);
            assertEquals("UPDATE EQ", changes(join));
            report(left, pair);
            assertEquals("", changes(join));
        }
    }

    /** The user's own value, that cannot be copied: a change in place is reported; a stale report is not. */
    @Test
    public void aValueOfTheUsersOwnChangedInPlaceIsAChange() {
        for (Supplier<AbstractJoin> kind : joins()) {
            left.reset();
            right.reset();
            AbstractJoin join = kind.get();
            Counter counter = new Counter();
            report(left, "L");
            report(right, counter);
            assertEquals("ADD EQ", changes(join));
            counter.count++;
            report(right, counter);
            assertEquals("UPDATE EQ", changes(join));
            assertEquals("no input changed", "", changes(join));
        }
    }

    @Test
    public void aValueThatGoesAndComesBackEqualIsAddedAgain() {
        for (Supplier<AbstractJoin> kind : joins()) {
            left.reset();
            right.reset();
            AbstractJoin join = kind.get();
            report(left, 30);
            report(right, 3);
            assertEquals("ADD EQ", changes(join));
            remove(left);
            remove(right);
            assertEquals("DELETE EQ", changes(join));
            report(left, 30);
            report(right, 3);
            assertEquals("ADD EQ", changes(join));
            remove(left);
            report(left, 30);
            assertEquals("gone and back between two calls: equal to the value reported", "", changes(join));
        }
    }

    /** A new value equal to the one held is no change, a new list equal to the list held included. */
    @Test
    public void aNewEqualValueIsNoChange() {
        for (Supplier<AbstractJoin> kind : joins()) {
            left.reset();
            right.reset();
            AbstractJoin join = kind.get();
            List<String> pupils = new ArrayList<>(Arrays.asList("Bob"));
            report(left, new String("EQ30"));
            report(right, pupils);
            assertEquals("ADD EQ", changes(join));
            pupils.add("Ann");
            report(left, new String("EQ30"));
            report(right, new ArrayList<>(Arrays.asList("Bob", "Ann")));
            assertEquals("the list held was changed in place to [Bob, Ann] before the new one came", "UPDATE EQ", changes(join));
            report(right, new ArrayList<>(Arrays.asList("Bob", "Ann")));
            assertEquals("", changes(join));
        }
    }
}
