/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.groupby;

import com.telamin.fluxtion.runtime.flowfunction.Stateful;
import com.telamin.fluxtion.runtime.flowfunction.Tuple;
import com.telamin.fluxtion.runtime.util.ObjectPool;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Base for the keyed joins (inner/left/right/outer). Maintains the joined map <b>incrementally</b> and
 * publishes a <b>precise {@link GroupByDelta}</b> of only the keys whose joined value actually changed this
 * cycle — so a downstream {@code changedKeyValues()}/{@code changes()} emits exactly the changed keys, not
 * the whole map.
 *
 * <p><b>Why recompute-and-compare (not firing-side detection).</b> A join has two parents; on any trigger it
 * is handed both current maps but cannot tell which one just fired (the other side's {@link GroupByDelta} is
 * stale). So instead of trusting a delta blindly, it takes the <b>union</b> of both deltas' keys as
 * <i>candidates</i> (or every key when an input offers no precise delta, e.g. a windowed combine), recomputes
 * each candidate's joined value, and emits a change only when it differs from the stored value. A stale
 * candidate recomputes to the same value → no spurious emit. Work is O(Δ) in the common precise-delta case.
 *
 * <p><b>A value changed in place, and a key reported again.</b> An input may hold one object for a key and change it
 * in place (a {@code groupByToList}/{@code groupByToSet} collection, a joined pair, or an aggregate that returns one
 * mutable result), so the stored value is the new value and compares equal to itself. An input may also report a key
 * whose value did not change: a sliding window reports every key it holds on each roll. So the join compares a key's
 * value with what it kept when it last emitted the key ({@link JoinedValues}):
 * <ul>
 *   <li>a value that cannot change (a String, a boxed number, a record of such) is unchanged when it is the same
 *   object, whoever reported it;</li>
 *   <li>a List, Set or Map of a JDK kind, or a joined pair, is compared with the copy kept of it, so a change in place
 *   is seen and a key reported again unchanged is not emitted;</li>
 *   <li>any other value that is the same object, an object of the user's own class, is emitted as changed only when
 *   its input reported the key this call: each input's delta is a new object whenever that input changes, so the join
 *   keeps the delta it last read from each side, and a side whose delta is not that object reported its keys this
 *   call. Such a value reported again unchanged is emitted again, as the join cannot tell; so is a copied collection
 *   whose members are such values.</li>
 * </ul>
 * A new value equal to the one kept but not the same object is no change, as is a key from a stale delta.
 *
 * <p>Subclasses supply only {@link #included(boolean, boolean)} — the membership rule for a key given which
 * sides are present. The joined value is always the pair {@code (leftValue, rightValue)} (either may be null
 * for an outer join).
 */
public abstract class AbstractJoin implements Stateful<GroupBy> {

    protected final transient GroupByHashMap<Object, MutableTuple<Object, Object>> joinedGroup = new GroupByHashMap<>();
    protected final transient ObjectPool<MutableTuple> tupleObjectPool = new ObjectPool<>(MutableTuple::new);
    /** The delta last read from each input: the same object again means that input has not changed since. */
    private transient GroupByDelta<?, ?> lastLeftDelta;
    private transient GroupByDelta<?, ?> lastRightDelta;
    /** A candidate key's flags: which inputs reported it in a delta new to this call. */
    private static final Integer NOT_REPORTED = 0;
    private static final Integer LEFT_REPORTED = 1;
    private static final Integer RIGHT_REPORTED = 2;
    /** For a key with a side whose value can change: what was kept of each side's value when the key was emitted. */
    private final transient Map<Object, Kept> kept = new HashMap<>();

    private static final class Kept {
        Object left;
        Object right;
        boolean leftExact;
        boolean rightExact;
    }

    /** Whether a key with the given left/right presence belongs in this join's output. */
    protected abstract boolean included(boolean leftPresent, boolean rightPresent);

    @SuppressWarnings({"unchecked", "rawtypes"})
    public <K1, V1, K2 extends K1, V2> GroupBy<K1, Tuple<V1, V2>> join(
            GroupBy<K1, V1> leftGroupBy, GroupBy<K2, V2> rightGroupBY) {
        Map leftMap = leftGroupBy == null ? Collections.emptyMap() : leftGroupBy.toMap();
        Map rightMap = rightGroupBY == null ? Collections.emptyMap() : rightGroupBY.toMap();
        Map<Object, MutableTuple<Object, Object>> joined = joinedGroup.toMap();

        // candidate key -> which inputs reported it this call (LinkedHashMap: the same order as the key set it replaces)
        Map<Object, Integer> candidates = new LinkedHashMap<>();
        GroupByDelta<?, ?> leftDelta = leftGroupBy == null ? null : leftGroupBy.delta();
        GroupByDelta<?, ?> rightDelta = rightGroupBY == null ? null : rightGroupBY.delta();
        boolean recompute = collectDeltaKeys(candidates, leftDelta, leftDelta != lastLeftDelta ? LEFT_REPORTED : NOT_REPORTED)
                | collectDeltaKeys(candidates, rightDelta, rightDelta != lastRightDelta ? RIGHT_REPORTED : NOT_REPORTED);
        lastLeftDelta = leftDelta;
        lastRightDelta = rightDelta;
        if (recompute) {
            Map<Object, Integer> reported = candidates.isEmpty() ? Collections.emptyMap() : new HashMap<>(candidates);
            candidates.clear();
            addAll(candidates, leftMap.keySet(), reported);
            addAll(candidates, rightMap.keySet(), reported);
            addAll(candidates, joined.keySet(), reported); // so a key that vanished from both inputs is removed
        }

        List<Change> changes = new ArrayList<>();
        for (Map.Entry<Object, Integer> candidate : candidates.entrySet()) {
            Object key = candidate.getKey();
            int reportedBy = candidate.getValue();
            Object leftV = leftMap.get(key);
            Object rightV = rightMap.get(key);
            boolean include = included(leftV != null, rightV != null);
            MutableTuple existing = joined.get(key);
            if (!include) {
                if (existing != null) {
                    joined.remove(key);
                    kept.remove(key);
                    existing.returnToPool(tupleObjectPool);
                    changes.add(Change.delete(key));
                }
            } else if (existing == null) {
                MutableTuple t = tupleObjectPool.checkOut().setFirst(leftV).setSecond(rightV);
                joined.put(key, t);
                keep(key, null, leftV, rightV);
                changes.add(Change.add(key, t));
            } else {
                Kept k = kept.get(key);
                Object leftEmitted = existing.getFirst();
                Object rightEmitted = existing.getSecond();
                if (JoinedValues.changed(leftEmitted, k == null ? leftEmitted : k.left, k != null && k.leftExact,
                        leftV, (reportedBy & LEFT_REPORTED) != 0)
                        || JoinedValues.changed(rightEmitted, k == null ? rightEmitted : k.right, k != null && k.rightExact,
                        rightV, (reportedBy & RIGHT_REPORTED) != 0)) {
                    existing.setFirst(leftV).setSecond(rightV);
                    keep(key, k, leftV, rightV);
                    changes.add(Change.update(key, existing));
                }
                // else: the same joined value as emitted (a stale-delta key, a key reported again) — no emit.
            }
        }
        joinedGroup.setDelta(GroupByDelta.incremental((List) changes));
        return (GroupBy<K1, Tuple<V1, V2>>) (Object) joinedGroup;
    }

    /** Keeps what tells a later value of {@code key} from the one emitted now; nothing when neither side can change. */
    private void keep(Object key, Kept k, Object leftV, Object rightV) {
        if (JoinedValues.unchanging(leftV) && JoinedValues.unchanging(rightV)) {
            if (k != null) {
                kept.remove(key);
            }
            return;
        }
        if (k == null) {
            k = new Kept();
            kept.put(key, k);
        }
        k.left = JoinedValues.keep(leftV, k.left);
        k.leftExact = JoinedValues.exact(leftV);
        k.right = JoinedValues.keep(rightV, k.right);
        k.rightExact = JoinedValues.exact(rightV);
    }

    /**
     * Adds the keys changed in {@code delta} to {@code out}, with {@code reportedBy} added to their flags; returns true
     * if {@code delta} forces a full rescan.
     */
    @SuppressWarnings({"rawtypes"})
    private static boolean collectDeltaKeys(Map<Object, Integer> out, GroupByDelta delta, Integer reportedBy) {
        if (delta == null) {
            return false;
        }
        if (delta.mode() == DeltaMode.RECOMPUTE_REQUIRED) {
            return true;
        }
        List<Change> entries = delta.entries();
        for (int i = 0; i < entries.size(); i++) {
            Object key = entries.get(i).key();
            Integer flags = out.get(key);
            out.put(key, flags == null ? reportedBy : Integer.valueOf(flags | reportedBy));
        }
        return false;
    }

    private static void addAll(Map<Object, Integer> out, Iterable<?> keys, Map<Object, Integer> reported) {
        for (Object key : keys) {
            if (!out.containsKey(key)) {
                Integer flags = reported.get(key);
                out.put(key, flags == null ? NOT_REPORTED : flags);
            }
        }
    }

    //hack for incomplete generics in generated code
    @SuppressWarnings({"rawtypes", "unchecked"})
    public GroupBy join(Object leftGroupBy, Object rightGroupBY) {
        return this.join((GroupBy) leftGroupBy, (GroupBy) rightGroupBY);
    }

    @Override
    public GroupBy reset() {
        joinedGroup.values().forEach(t -> t.returnToPool(tupleObjectPool));
        lastLeftDelta = null;
        lastRightDelta = null;
        kept.clear();
        return joinedGroup.reset();
    }
}
