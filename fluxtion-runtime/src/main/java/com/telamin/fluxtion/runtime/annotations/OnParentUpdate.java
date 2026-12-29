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
 * Marks a method to be called in a node when a dependency has processed an
 * event. Identifying which parent has changed can be useful when a node has
 * multiple dependencies on differing execution paths.
 * OnParentUpdate gives more granular notification than OnEvent, by identifying
 * which parents have updated. The marked method has a single argument, the type
 * of the parent.<p>
 * <p>
 * The marked method(s) will be invoked during the event in phase before any
 * {@link OnEventHandler} or {@link OnTrigger} methods in this node are invoked, as soon as the parent has finished.
 * <p>
 * A SEP processes event handling methods in two phases:
 * <ul>
 * <li>Event in phase - processes handler methods in topological order
 * <li>After event phase - processes handler methods in reverse topological
 * order
 * </ul>
 *
 * <h2>Parent resolution</h2>
 * The type of the argument in the OnParentUpdate method is used to
 * resolve the parent to monitor. Optionally a {@link #value()} specifies the
 * field name of the parent to monitor. If multiple parents exist within this
 * class of the same type, type resolution is non-deterministic, specifying the
 * value predictably determines which parent is monitored. A parent resolved by type is reported to one
 * OnParentUpdate method of this node; to have two methods for the same parent (for example one guarded and one with
 * {@code guarded = false}), give the field name in both.
 *
 * <h2>When the method is called</h2>
 * Once per call of the processor (an event, an exported service call), after the last of the parent's methods that ran
 * in it: its event handlers or exported method, then its triggers. A guarded method (the default, see
 * {@link #guarded()}) is called only when the parent's final answer is a change: when its triggers ran, their answer,
 * otherwise its handlers' answer; the same answer the parent's dependants' triggers follow. An unguarded method is
 * called whatever the answer. A parent none of whose methods ran is not reported. Guarded methods of a parent are
 * called before its unguarded ones. A parent's method that does not propagate ({@code propagate = false},
 * {@link NoPropagateFunction}, {@code @ExportService(propagate = false)}) reports nothing. In a buffered batch the method
 * follows each handler call of the parent instead: a guarded one after each call that answered true, an unguarded one
 * after every call.
 *
 * <h2>collections</h2>
 * If the OnParentUpdate method points to a collection, the instance inside the
 * collection that is updated will be passed to the method as an argument. As
 * multiple instances inside a collection maybe updated in an execution cycle,
 * the same OnParentUpdate method may be called multiple times in that cycle.
 *
 * @author Greg Higgins
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface OnParentUpdate {

    /**
     * The variable name of the parent reference to bind listen notifications
     * to.
     *
     * @return The variable name of the parent to monitor
     */
    String value() default "";

    /**
     * determines whether guards are present on the marked method. Setting
     * the value to false will ensure the callback is always called regardless
     * of the dirty state of the parent node, once per call in which the parent ran.
     *
     * @return guarding of OnParentUpdate callback
     */
    boolean guarded() default true;
}
