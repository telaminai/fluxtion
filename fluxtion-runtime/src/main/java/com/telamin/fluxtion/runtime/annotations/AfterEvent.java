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
 * Marks a method to be invoked in the after event phase of event processing. A SEP
 * processes event handling methods in two phases:
 * <ul>
 * <li>Event in phase - processes handler methods in topological order
 * <li>After event phase - processes handler methods in reverse topological order
 * </ul>
 * <p>
 * An AfterEvent method will be called after all dependents have finished processing any
 * after event phase methods, and after every {@link AfterTrigger} method of the event.
 * <p>
 * It is called on every node that declares it, whether or not the node ran, at the end of every call of the
 * processor that does work: an event that a handler of the graph accepts (also when no filter matched), {@code init},
 * {@code start}, {@code startComplete}, {@code stop}, {@code tearDown}, {@code batchPause}, {@code batchEnd}, an
 * exported service call, a buffered batch (once, when it is calculated) and a {@code runInEventCycle} action, also one
 * that throws. It is not called for an event of a type no handler of the graph accepts, and not for a failed event,
 * which calls the {@link AfterFailedEvent} methods instead.
 * <p>
 * An AfterEvent method is not a trigger: a node whose only methods are AfterEvent or {@link AfterTrigger} never runs
 * in the event in phase and never marks its dependants as changed. By the time it is called every decision of the
 * event has been made, so it is the place for side effects that need the event's final state. Events it raises run
 * after the event, each as an event of its own.
 *
 * @author Greg Higgins
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface AfterEvent {

}
