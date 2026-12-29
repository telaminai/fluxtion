/*
 * Copyright: © 2026. Gregory Higgins
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.callback;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Discarding the queue after a failed cycle reaches every registered payload owner, even when one of them throws.
 * The queue is cleared and the pending flag reset first; the first throwable is rethrown after every owner was
 * called, with the others added to it as suppressed.
 */
public class DiscardQueuedCallbacksAllOwnersTest {

    private static final class Owner implements QueuedPayloadOwner {
        final List<String> calls;
        final String name;
        final RuntimeException toThrow;

        Owner(List<String> calls, String name, RuntimeException toThrow) {
            this.calls = calls;
            this.name = name;
            this.toThrow = toThrow;
        }

        @Override
        public void discardQueuedPayloads() {
            calls.add(name);
            if (toThrow != null) {
                throw toThrow;
            }
        }
    }

    @Test
    public void aThrowingFirstOwnerDoesNotStopTheSecond() {
        List<String> calls = new ArrayList<>();
        RecordingProcessor processor = new RecordingProcessor();
        CallbackDispatcherImpl dispatcher = new CallbackDispatcherImpl();
        dispatcher.setEventProcessor(processor);
        RuntimeException first = new IllegalStateException("first owner");
        dispatcher.registerPayloadOwner(new Owner(calls, "first", first));
        dispatcher.registerPayloadOwner(new Owner(calls, "second", null));
        dispatcher.queueReentrantEvent("queued");

        RuntimeException thrown = assertThrows(RuntimeException.class, dispatcher::discardQueuedCallbacks);

        assertSame(first, thrown);
        assertEquals(List.of("first", "second"), calls);
        assertTrue("the queue is cleared", dispatcher.myStack.isEmpty());
        assertFalse("pending is reset", processor.pending);
        dispatcher.dispatchQueuedCallbacks();
        assertEquals("nothing queued before the discard runs afterwards", List.of(), processor.dispatched);
    }

    @Test
    public void laterThrowablesAreSuppressedOnTheFirst() {
        List<String> calls = new ArrayList<>();
        CallbackDispatcherImpl dispatcher = new CallbackDispatcherImpl();
        dispatcher.setEventProcessor(new RecordingProcessor());
        RuntimeException first = new IllegalStateException("first owner");
        RuntimeException third = new IllegalArgumentException("third owner");
        dispatcher.registerPayloadOwner(new Owner(calls, "first", first));
        dispatcher.registerPayloadOwner(new Owner(calls, "second", null));
        dispatcher.registerPayloadOwner(new Owner(calls, "third", third));

        RuntimeException thrown = assertThrows(RuntimeException.class, dispatcher::discardQueuedCallbacks);

        assertSame(first, thrown);
        assertEquals(List.of("first", "second", "third"), calls);
        assertEquals(1, thrown.getSuppressed().length);
        assertSame(third, thrown.getSuppressed()[0]);
    }

    @Test
    public void anErrorFromAnOwnerIsRethrownAfterTheOthers() {
        List<String> calls = new ArrayList<>();
        CallbackDispatcherImpl dispatcher = new CallbackDispatcherImpl();
        dispatcher.setEventProcessor(new RecordingProcessor());
        AssertionError error = new AssertionError("owner error");
        dispatcher.registerPayloadOwner(() -> {
            calls.add("first");
            throw error;
        });
        dispatcher.registerPayloadOwner(new Owner(calls, "second", null));

        AssertionError thrown = assertThrows(AssertionError.class, dispatcher::discardQueuedCallbacks);

        assertSame(error, thrown);
        assertEquals(List.of("first", "second"), calls);
    }

    @Test
    public void noThrowingOwnerDiscardsQuietly() {
        List<String> calls = new ArrayList<>();
        RecordingProcessor processor = new RecordingProcessor();
        CallbackDispatcherImpl dispatcher = new CallbackDispatcherImpl();
        dispatcher.setEventProcessor(processor);
        dispatcher.registerPayloadOwner(new Owner(calls, "first", null));
        dispatcher.registerPayloadOwner(new Owner(calls, "second", null));
        dispatcher.queueReentrantEvent("queued");

        dispatcher.discardQueuedCallbacks();

        assertEquals(List.of("first", "second"), calls);
        assertTrue(dispatcher.myStack.isEmpty());
        assertFalse(processor.pending);
    }

    private static final class RecordingProcessor implements InternalEventProcessor {
        boolean pending;
        final List<Object> dispatched = new ArrayList<>();

        @Override
        public void callbacksPending(boolean p) {
            pending = p;
        }

        @Override
        public void onEvent(Object event) {
            dispatched.add(event);
        }

        @Override
        public void onEventInternal(Object event) {
            dispatched.add(event);
        }

        @Override
        public boolean isDirty(Object node) {
            return false;
        }

        @Override
        public BooleanSupplier dirtySupplier(Object node) {
            return () -> false;
        }

        @Override
        public void setDirty(Object node, boolean dirtyFlag) {/*NoOp*/}

        @Override
        public <T> T getNodeById(String id) {
            return null;
        }

        @Override
        public void bufferEvent(Object event) {/*NoOp*/}

        @Override
        public void triggerCalculation() {/*NoOp*/}
    }
}
