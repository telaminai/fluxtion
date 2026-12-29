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
 * Marks a method called after the event's handlers and triggers have run, on a node that ran in the event: one of its
 * event handlers, exported service methods or triggers was called. Being told of a parent's change through
 * {@link OnParentUpdate} is not running.
 * <ul>
 * <li>{@link AfterTriggerMode#ALWAYS}, the default: called if the node ran, whatever its methods answered.</li>
 * <li>{@link AfterTriggerMode#TRIGGERED}: called if the node ran and any of its methods said yes (returned true, or
 * returned nothing), even if a trigger then held the change back.</li>
 * <li>{@link AfterTriggerMode#NO_CHANGE}: called if the node ran, at least one of its methods said no (returned false)
 * and none said yes.</li>
 * </ul>
 * A method marked not to propagate runs the node but answers neither yes nor no. A node may have several
 * {@code @AfterTrigger} methods; each follows its own mode. Each is called at most once per event, and once per
 * buffered batch, children first, before any {@link AfterEvent} method. Several methods on one node run in an order
 * that isn't promised: the build fixes one order and every form follows it, and it may change with any build. A node
 * with no event handler, exported method or trigger never runs, so its
 * {@code @AfterTrigger} methods are never called, whatever its parents did. Code that must run on every event uses
 * {@link AfterEvent}.
 *
 * @author Greg Higgins
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface AfterTrigger {

    /**
     * When the method runs: {@link AfterTriggerMode#ALWAYS} (the default), {@link AfterTriggerMode#TRIGGERED} or
     * {@link AfterTriggerMode#NO_CHANGE}.
     *
     * @return the mode
     */
    AfterTriggerMode value() default AfterTriggerMode.ALWAYS;
}
