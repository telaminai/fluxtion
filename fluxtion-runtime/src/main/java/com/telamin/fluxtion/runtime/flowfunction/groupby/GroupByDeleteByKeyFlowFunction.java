/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.groupby;

import com.telamin.fluxtion.runtime.annotations.AfterEvent;
import com.telamin.fluxtion.runtime.annotations.Initialise;
import com.telamin.fluxtion.runtime.flowfunction.FlowSupplier;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.ToString;

import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Removes the keys named by a flow of ids from a grouped flow. Two instances with the same flow of ids and the same
 * {@code remove} are equal, so the graph holds one, shared by every grouped flow that deletes by those ids; it keeps
 * the map it publishes per grouped flow, so each flow publishes its own.
 *
 * <p>With {@code remove} set, the ids are cleared at the end of the event, after every step that deletes by them has
 * applied them, so grouped flows that share one flow of ids all drop the keys. A processor generated before this
 * calls neither {@link #init()} nor {@link #clearAppliedIds()}; for it the ids are cleared where they are applied, as
 * they were then.
 */
@Getter
@RequiredArgsConstructor
@ToString
@EqualsAndHashCode(of = {"keysToDelete", "remove"})
public class GroupByDeleteByKeyFlowFunction {

    private final FlowSupplier<?> keysToDelete;
    private final boolean remove;
    /** The map published after a delete, one per grouped flow this function deletes from. */
    @SuppressWarnings("rawtypes")
    private final transient Map<Object, GroupByHashMap> deltaViews = new IdentityHashMap<>();
    /** Set by {@link #init()}: the processor calls {@link #clearAppliedIds()} at the end of each event. */
    private transient boolean clearAtEventEnd;

    /** Called by every processor that also calls {@link #clearAppliedIds()} at the end of the event. */
    @Initialise
    public void init() {
        clearAtEventEnd = true;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public GroupBy deleteByKey(GroupBy groupBy, Collection keysToDelete) {
        if (this.keysToDelete.hasChanged() && !keysToDelete.isEmpty()) {
            Map map = groupBy.toMap();
            // Emit an explicit DELETE (carrying the previous value) for each removed key so a delete-aware
            // consumer (changes()) sees the removal — merged with this cycle's upstream ADD/UPDATE delta. Only
            // when the upstream is incremental; a RECOMPUTE_REQUIRED upstream re-diffs from toMap() downstream,
            // where the removed keys are simply absent.
            GroupByDelta upstream = groupBy.delta();
            boolean incremental = upstream.mode() != DeltaMode.RECOMPUTE_REQUIRED;
            List<Change> merged = incremental ? new ArrayList<>(upstream.entries()) : null;
            boolean anyDeleted = false;
            for (Object key : keysToDelete) {
                if (map.containsKey(key)) {
                    if (incremental) {
                        merged.add(Change.delete(key, map.get(key)));
                    }
                    anyDeleted = true;
                }
            }
            map.keySet().removeAll(keysToDelete);
            if (remove && !clearAtEventEnd) {
                keysToDelete.clear();
            }
            if (anyDeleted && incremental) {
                GroupByHashMap deltaView = deltaViews.computeIfAbsent(groupBy, g -> new GroupByHashMap());
                deltaView.fromMap(map);
                deltaView.setDelta(GroupByDelta.incremental((List) merged));
                return deltaView;
            }
        }
        return groupBy;
    }

    @AfterEvent
    @SuppressWarnings("rawtypes")
    public void clearAppliedIds() {
        Object ids = keysToDelete.get();
        if (remove && clearAtEventEnd && ids instanceof Collection && !((Collection) ids).isEmpty()) {
            ((Collection) ids).clear();
        }
    }
}
