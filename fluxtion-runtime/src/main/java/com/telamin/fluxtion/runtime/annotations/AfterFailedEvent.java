/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.annotations;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a method the processor calls when a call into it fails, before the exception leaves the call.
 *
 * <ol>
 * <li><b>Declaration.</b> A {@code public}, non-static, {@code void} method with no parameters or one
 * {@link Throwable} parameter (the cause can be an {@link Error}). Other shapes are refused at build time. Several
 * such methods on one node run in a deterministic order.</li>
 * <li><b>When.</b> A call into the processor fails: an event; an exported service call; {@code start},
 * {@code startComplete}, {@code stop}, {@code batchPause}, {@code batchEnd}; {@code bufferEvent},
 * {@code triggerCalculation}; {@code runInEventCycle} when its close throws (an action that throws is the host's
 * failure, not a node's: the cycle closes as a completed one and no hook runs). {@code init()} and
 * {@code tearDown()} run no hooks.</li>
 * <li><b>Who.</b> Every declaring node of the processor, whether or not the failing cycle invoked it. A processor used
 * as a node is reached through its generated {@code afterFailedEvent(Throwable)}, so this includes every declaring
 * node of every nested processor at every depth.</li>
 * <li><b>Order and count.</b> Each failed call closes once. The processor whose call failed runs its hooks in reverse
 * topological order (dependants first, as {@link AfterEvent}); a nested processor is one node of that order. A
 * failure inside a nested processor first fails that processor's call, which runs its hooks, then each enclosing
 * call in turn, each running all its hooks again. A hook runs once for each failing processor that contains its
 * node: once for a node of the outermost processor, twice for a node of a nested processor when the failure started
 * there, three times one level deeper. <b>Every hook must be safe to repeat.</b></li>
 * <li><b>Timing.</b> Hooks; dirty-flag reset; audit close with the failure marker; queued work discarded. A hook of
 * the processor whose call failed sees the flags that cycle left; one reached through a nested processor's
 * {@code afterFailedEvent} sees that processor's flags as its own call left them. Events a hook raises on the
 * closing processor are discarded and its other entry points throw {@link IllegalStateException}; a call into
 * another processor is not prevented. Work queued before the failed call (after {@code init}, {@code tearDown} or
 * outside any call) is discarded with it, without a signal. One exception: a {@code stop()} that a node asked for
 * during the failed call (or during an event raised before the stop's turn) still runs once, after the hooks, with its
 * own audit record and its own {@link AfterEvent} calls; a throw from it is added to the cause as suppressed.
 * {@code start()}, {@code startComplete()} and {@code tearDown()} asked for in a failed call are discarded. The cause
 * leaves the call after every hook, and such a stop, returned.</li>
 * <li><b>Exceptions from hooks, traces and auditors</b> are added to the cause as suppressed (unless they are the
 * cause) and the next one runs; best effort: an exception with suppression disabled records none, and one instance
 * thrown on several failures collects entries from each. Hooks get the user's own exception (unwrapped from
 * reflection envelopes in the interpreter); the caller gets what it got before hooks existed. Publication from a
 * hook is not refused: do not publish.</li>
 * <li><b>A hook may assume</b> only that state is what the failing cycle left; nothing is undone. Not covered: a
 * failure during a commit built on hooks; output already sent; effects outside the graph; a failure inside a hook
 * (suppressed, not retried). If user code catches a nested processor's exception, that processor's hooks ran and the
 * enclosing processor's did not.</li>
 * <li><b>Targets and versions.</b> Compiled and interpreted alike; WASM as compiled; C++ refuses graphs that declare
 * it. Use a builder and generator at least as new as the runtime; a builder that receives source lacking the hooks
 * refuses it.</li>
 * </ol>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface AfterFailedEvent {

}
