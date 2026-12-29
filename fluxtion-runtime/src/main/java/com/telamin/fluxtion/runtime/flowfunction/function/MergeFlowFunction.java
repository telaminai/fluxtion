/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.function;

import com.telamin.fluxtion.runtime.annotations.OnParentUpdate;
import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.annotations.builder.Config;
import com.telamin.fluxtion.runtime.annotations.builder.Inject;
import com.telamin.fluxtion.runtime.audit.EventLogNode;
import com.telamin.fluxtion.runtime.callback.Callback;
import com.telamin.fluxtion.runtime.callback.ChildCallback;
import com.telamin.fluxtion.runtime.callback.DirtyStateMonitor;
import com.telamin.fluxtion.runtime.callback.QueuedPayloadOwner;
import com.telamin.fluxtion.runtime.callback.QueuedPayloadRegistry;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.TriggeredFlowFunction;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Publishes the values of all its inputs. When several inputs update in one cycle, every value is published, in the
 * order the inputs were given, one per cycle: the first in the cycle itself, the others in wake cycles that run
 * straight after it, after the flat-map items earlier values caused and before work queued earlier.
 * <p>
 * Each input position keeps a queue of values not yet published. In every cycle that delivered an input or a wake,
 * the head of the first non-empty queue, in input order, is published, unless a merge upstream of an earlier input
 * still has values waiting: that input's values come first, so this merge waits, and runs again when that merge
 * publishes. Each merged flow is then published once per path, in declared order, even when it feeds more than one
 * merge, unless this merge keeps arrival order (see {@link #holdBack}). The merges to wait for are set when the graph
 * is built. A second update of one input in the same cycle (buffered updates) replaces the value that cycle added;
 * an input whose value is null adds nothing. A waiting value is the reference the input returned: changing that
 * object before it is published shows downstream. A failed cycle discards the waiting values and the wakes.
 * <p>
 * A processor generated before the wake callback existed leaves {@link #wakeCallback} null and keeps the earlier
 * behaviour: the last input updated in a cycle is published, once.
 */
public class MergeFlowFunction<T, S extends FlowFunction<T>, R extends FlowFunction<? extends T>> extends EventLogNode
        implements TriggeredFlowFunction<T>, QueuedPayloadOwner {

    private final List<FlowFunction<? extends T>> mergeList;
    /**
     * The merges upstream of the inputs before the last, earlier inputs first; set when the graph is built, null
     * when there are none or when this merge keeps arrival order.
     */
    public List<MergeFlowFunction<?, ?, ?>> holdBack;
    /** For each input position, how many of {@link #holdBack}, from the start, are upstream of the inputs before it. */
    public int[] holdBackEnds;

    private T update;
    @Inject
    public DirtyStateMonitor dirtyStateMonitor;
    /**
     * Wakes this merge to publish a value still waiting; null in processors generated before it existed. It works
     * without node registration, so a merge works under every performance profile.
     */
    @Inject
    @Config(key = ChildCallback.WITHOUT_NODE_REGISTRATION, value = "true")
    public Callback<Object> wakeCallback;
    /** Values not yet published, one queue per input position, created on first use. */
    private transient ArrayDeque<T>[] waiting;
    /** The input positions that added a value in the cycle now running. */
    private transient boolean[] addedThisCycle;
    private transient boolean inputThisCycle;
    private transient boolean wakeThisCycle;
    private transient boolean releaseThisCycle;
    /**
     * The wakes this merge raised that have not yet run. A held-back value can leave two queued; while one is still
     * queued no new wake is raised, so a remaining value waits behind the wakes of merges upstream raised before it.
     */
    private transient int wakesPending;
    private transient int waitingCount;
    /** The dispatcher this merge registered with to have its waiting values discarded with a failed cycle. */
    private transient Object payloadRegistry;

    public MergeFlowFunction(
            S inputEventStream1,
            R inputEventStream2) {
        mergeList = new ArrayList<>();
        mergeList.add(inputEventStream1);
        mergeList.add(inputEventStream2);
    }

    public MergeFlowFunction(List<FlowFunction<? extends T>> mergeList) {
        this.mergeList = mergeList;
    }

    @OnParentUpdate("mergeList")
    @SuppressWarnings("unchecked")
    public void inputStreamUpdated(FlowFunction<? extends T> inputEventStream1) {
        if (wakeCallback == null) {
            update = (T) inputEventStream1.get();
            return;
        }
        int position = 0;
        while (mergeList.get(position) != inputEventStream1) {
            position++;
        }
        if (waiting == null) {
            waiting = new ArrayDeque[mergeList.size()];
            addedThisCycle = new boolean[mergeList.size()];
        }
        if (payloadRegistry != dirtyStateMonitor) {
            payloadRegistry = QueuedPayloadRegistry.reRegister(payloadRegistry, dirtyStateMonitor, this);
        }
        ArrayDeque<T> queue = waiting[position];
        if (queue == null) {
            queue = waiting[position] = new ArrayDeque<>(2);
        }
        if (addedThisCycle[position]) {
            // the same input again in one cycle: its latest value replaces the one this cycle added
            queue.pollLast();
            waitingCount--;
            addedThisCycle[position] = false;
        }
        inputThisCycle = true;
        T value = (T) inputEventStream1.get();
        if (value != null) {
            queue.addLast(value);
            waitingCount++;
            addedThisCycle[position] = true;
        }
    }

    /** A merge this one waits for has published: this merge runs in the same cycle. */
    @OnParentUpdate("holdBack")
    public void upstreamMergePublished(MergeFlowFunction<?, ?, ?> upstream) {
        releaseThisCycle = true;
    }

    @OnParentUpdate("wakeCallback")
    public void wakeReceived(Callback<Object> callback) {
        wakeThisCycle = true;
    }

    @Override
    public void parallel() {

    }

    @Override
    public boolean parallelCandidate() {
        return false;
    }

    @OnTrigger
    @SuppressWarnings("unchecked")
    public boolean publishMerge() {
        if (wakeCallback == null) {
            return update != null;
        }
        boolean active = inputThisCycle || wakeThisCycle || releaseThisCycle;
        if (wakeThisCycle && wakesPending > 0) {
            wakesPending--;
        }
        if (!active || waitingCount == 0) {
            endCycle();
            return false;
        }
        int chosen = firstWaiting();
        if (heldBack(chosen)) {
            // a merge upstream of an earlier input still has values: wait, with no wake; its next publish runs this
            endCycle();
            return false;
        }
        ArrayDeque<T> queue = waiting[chosen];
        int arrived = 0;
        for (boolean added : addedThisCycle) {
            if (added) {
                arrived++;
            }
        }
        // a value that arrived in this cycle behind an older one is held back: it needs a wake of its own, after the
        // work the value published now causes, even when an earlier wake is still pending
        boolean publishedArrival = addedThisCycle[chosen] && queue.size() == 1;
        boolean heldBackArrival = arrived > (publishedArrival ? 1 : 0);
        update = queue.pollFirst();
        waitingCount--;
        endCycle();
        if (waitingCount > 0 && (wakesPending == 0 || heldBackArrival) && !heldBack(firstWaiting())) {
            wakesPending++;
            if (!(wakeCallback instanceof ChildCallback) || !((ChildCallback<Object>) wakeCallback).fireChildWake()) {
                wakeCallback.fireCallback();
            }
        }
        return true;
    }

    private int firstWaiting() {
        int chosen = 0;
        while (waiting[chosen] == null || waiting[chosen].isEmpty()) {
            chosen++;
        }
        return chosen;
    }

    /** True while a merge upstream of an input before {@code position} still has values waiting. */
    private boolean heldBack(int position) {
        if (holdBack == null) {
            return false;
        }
        for (int i = 0, n = holdBackEnds[position]; i < n; i++) {
            if (holdBack.get(i).waitingCount > 0) {
                return true;
            }
        }
        return false;
    }

    private void endCycle() {
        releaseThisCycle = false;
        inputThisCycle = false;
        wakeThisCycle = false;
        if (addedThisCycle != null) {
            Arrays.fill(addedThisCycle, false);
        }
    }

    /** A failed cycle discards its queued work: the values waiting here and the pending wake go with it. */
    @Override
    public void discardQueuedPayloads() {
        if (waiting != null) {
            for (ArrayDeque<T> queue : waiting) {
                if (queue != null) {
                    queue.clear();
                }
            }
        }
        waitingCount = 0;
        wakesPending = 0;
        endCycle();
    }

    @Override
    public boolean hasChanged() {
        return dirtyStateMonitor.isDirty(this);
    }

    @Override
    public T get() {
        return update;
    }

    @Override
    public void setUpdateTriggerNode(Object updateTriggerNode) {

    }

    @Override
    public void setPublishTriggerNode(Object publishTriggerNode) {

    }

    @Override
    public void setResetTriggerNode(Object resetTriggerNode) {

    }

    @Override
    public void setPublishTriggerOverrideNode(Object publishTriggerOverrideNode) {

    }
}
