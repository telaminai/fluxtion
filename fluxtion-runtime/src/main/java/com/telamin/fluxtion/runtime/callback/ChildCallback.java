/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.callback;

import java.util.Iterator;

/**
 * Optional capability of the built-in callbacks ({@link CallBackNode} and {@link CallbackImpl}): work a node raises in
 * the current cycle that runs before anything queued earlier.
 * <p>
 * When the cycle that raised the work returns, the dispatcher puts it at the front of its queue in three groups:
 * batches raised with {@code fedByMerge} true, then wakes, then the other batches. Within a group batches are in the
 * declared order of the flat maps that raised them, then in the order raised; wakes are in the order raised. A batch
 * delivers its items one cycle each, then its completion event.
 */
public interface ChildCallback<R> {

    /**
     * Config key for an injected {@link Callback} field: "true" asks for a callback that works when the processor is
     * built without node registration, which a {@link CallBackNode} needs to receive its dispatcher.
     */
    String WITHOUT_NODE_REGISTRATION = "callback.withoutNodeRegistration";

    /**
     * Deliver each item in its own cycle of this callback, then dispatch {@code completionEvent} if it is not null.
     * The items are taken from the iterator before this method returns.
     *
     * @param items           the items, one cycle each
     * @param completionEvent dispatched after the last item, or null for none
     * @param fedByMerge      true if a merge is upstream of the node raising the batch: the batch then runs before
     *                        the wakes raised in the same cycle, otherwise after them
     * @param declaredOrder   the raising node's position among the graph's flat maps, in declared order; a batch
     *                        runs before the batches of its group with a higher position
     * @return false if the dispatcher cannot order the batch, in which case nothing was taken or queued
     */
    boolean fireChildBatch(Iterator<R> items, Object completionEvent, boolean fedByMerge, int declaredOrder);

    /**
     * One cycle of this callback with no data, after the batches the current cycle raised with {@code fedByMerge}
     * true and before its other batches.
     *
     * @return false if the dispatcher cannot order the wake, in which case nothing was queued
     */
    boolean fireChildWake();
}
