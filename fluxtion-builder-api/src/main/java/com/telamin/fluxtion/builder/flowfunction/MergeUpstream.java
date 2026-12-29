/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.builder.flowfunction;

import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.FlowSupplier;
import com.telamin.fluxtion.runtime.flowfunction.function.FlatMapArrayFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.FlatMapFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.FlatMapIteratorFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.MergeFlowFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The merges upstream of a flow, decided while the graph is built: the flow's fields that hold a {@link FlowFunction}
 * or {@link FlowSupplier}, or a collection or array of them, are followed to their sources. A merge reachable only
 * through a node that is neither is not seen. Nothing here runs when events are processed.
 */
final class MergeUpstream {

    private static final Logger LOGGER = LoggerFactory.getLogger(MergeUpstream.class);

    private MergeUpstream() {
    }

    /** True if {@code input}, or any flow it references directly or transitively, is a merge. */
    static boolean isFedByMerge(Object input) {
        boolean[] found = {false};
        walk(input, new IdentityHashMap<>(), node -> !(found[0] |= node instanceof MergeFlowFunction));
        return found[0];
    }

    /**
     * Gives {@code merge} the merges upstream of its inputs before the last, earlier inputs first, each once, and
     * per input position how many of them are upstream of the inputs before it. The walk stops at a flat map, whose
     * items come in later cycles. Nothing is set when there is none, or when the items of a flat map with a merge
     * upstream can reach an input: such a merge keeps arrival order, and says so at info level.
     */
    static void setHoldBack(MergeFlowFunction<?, ?, ?> merge, List<?> inputs) {
        List<MergeFlowFunction<?, ?, ?>> found = new ArrayList<>();
        Map<Object, Boolean> seen = new IdentityHashMap<>();
        int[] ends = new int[inputs.size()];
        for (int i = 0; i < inputs.size(); i++) {
            ends[i] = found.size();
            walk(inputs.get(i), seen, node -> {
                if (node instanceof MergeFlowFunction) {
                    found.add((MergeFlowFunction<?, ?, ?>) node);
                }
                return !isFlatMap(node);
            });
        }
        int fedInput = receivesFedItems(inputs);
        if (fedInput >= 0) {
            LOGGER.info("A merge receives, at input {} of {}, the items of a flat map that follows a merge; its output"
                        + " keeps arrival order: values can leave it out of declared order, and a flat map's end signal"
                        + " can reach a sink before that flat map's items still waiting in this merge", fedInput + 1,
                    inputs.size());
        }
        int needed = ends[ends.length - 1];
        if (needed > 0 && fedInput < 0) {
            merge.holdBack = new ArrayList<>(found.subList(0, needed));
            merge.holdBackEnds = ends;
        }
    }

    /** The first input that the items of a flat map with a merge upstream can reach, or -1. */
    private static int receivesFedItems(List<?> inputs) {
        Map<Object, Boolean> seen = new IdentityHashMap<>();
        for (int i = 0; i < inputs.size(); i++) {
            boolean[] fed = {false};
            walk(inputs.get(i), seen, node -> !(fed[0] |= isFlatMap(node) && isFedByMerge(node)));
            if (fed[0]) {
                return i;
            }
        }
        return -1;
    }

    private static boolean isFlatMap(Object node) {
        return node instanceof FlatMapFlowFunction || node instanceof FlatMapIteratorFlowFunction
               || node instanceof FlatMapArrayFlowFunction;
    }

    /** Visits {@code node} and the flows it references, each once; {@code visitor} false stops at that node. */
    private static void walk(Object node, Map<Object, Boolean> seen, Predicate<Object> visitor) {
        if (!(node instanceof FlowFunction || node instanceof FlowSupplier) || seen.put(node, Boolean.TRUE) != null
            || !visitor.test(node)) {
            return;
        }
        for (Class<?> c = node.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) {
                    continue;
                }
                Object value;
                try {
                    f.setAccessible(true);
                    value = f.get(node);
                } catch (RuntimeException | IllegalAccessException e) {
                    continue;
                }
                if (value instanceof Collection) {
                    for (Object element : (Collection<?>) value) {
                        walk(element, seen, visitor);
                    }
                } else if (value != null && value.getClass().isArray() && !value.getClass().getComponentType().isPrimitive()) {
                    for (int i = 0, n = Array.getLength(value); i < n; i++) {
                        walk(Array.get(value, i), seen, visitor);
                    }
                } else {
                    walk(value, seen, visitor);
                }
            }
        }
    }
}
