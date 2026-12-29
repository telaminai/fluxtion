/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.aggregate.function;

import com.telamin.fluxtion.runtime.callback.CallbackDispatcherImpl;
import com.telamin.fluxtion.runtime.callback.DirtyStateMonitor;
import com.telamin.fluxtion.runtime.flowfunction.function.AbstractFlowFunction;
import com.telamin.fluxtion.runtime.node.MutableDataFlowContext;

import java.util.function.BooleanSupplier;

/**
 * Drives a failed cycle as a processor does: after the callbacks that ran, the processor discards the cycle's queued
 * work, and every flow node registered with it clears the flags that cycle set.
 */
final class FailedCycles {

    private final CallbackDispatcherImpl dispatcher = new CallbackDispatcherImpl();
    private final MutableDataFlowContext context = new MutableDataFlowContext(null, dispatcher, null,
            new DirtyStateMonitor() {
                @Override
                public boolean isDirty(Object node) {
                    return false;
                }

                @Override
                public BooleanSupplier dirtySupplier(Object node) {
                    return () -> false;
                }

                @Override
                public void markDirty(Object node) {
                }
            });

    /** Initialises {@code node} in a processor context, as a processor's init does. */
    <N extends AbstractFlowFunction<?, ?, ?>> N init(N node) {
        node.setDataFlowContext(context);
        node.initialiseEventStream();
        return node;
    }

    /** Ends the current cycle as failed. */
    void fail() {
        dispatcher.discardQueuedCallbacks();
    }
}
