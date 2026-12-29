/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.annotations;

/**
 * When an {@link AfterTrigger} method runs. Each {@code @AfterTrigger} method of a node follows its own mode. In every
 * mode the method runs at most once per event (once per buffered batch), only on a node that ran, after every handler
 * and trigger of the event, children first and before any {@link AfterEvent} method. A node runs when one of its event
 * handlers, exported service methods or triggers is called; being told of a parent's change through
 * {@link OnParentUpdate} is not running.
 *
 * <p>What the node's methods answered in the event (or batch) is reduced to two facts:
 * <ul>
 * <li><b>said yes</b>: a method returned {@code true}, or returned nothing and finished normally;</li>
 * <li><b>said no</b>: a method returned {@code false}.</li>
 * </ul>
 * A method marked not to propagate ({@code @OnEventHandler(propagate = false)}, {@link NoPropagateFunction}, or an
 * exported service with {@code propagate = false}) runs the node but says neither. A handler's yes that a trigger of
 * the same node then holds back is still a yes. {@link #runs} is the one place that combines these facts for a mode.
 */
public enum AfterTriggerMode {
    /**
     * The default: the method runs if the node ran, whatever its methods answered.
     */
    ALWAYS,
    /**
     * The method runs if the node ran and any of its methods said yes, even if a trigger then held the change back.
     */
    TRIGGERED,
    /**
     * The method runs if the node ran, at least one of its methods said no, and none said yes. A node whose only
     * calls were marked not to propagate said neither, so the method does not run.
     */
    NO_CHANGE;

    /**
     * Whether an {@code @AfterTrigger} method in this mode runs, given what its node did in the event or batch.
     *
     * @param ran     one of the node's handlers, exported methods or triggers was called
     * @param saidYes one of those calls said yes (see the class description)
     * @param saidNo  one of those calls said no
     * @return true if the method runs
     */
    public boolean runs(boolean ran, boolean saidYes, boolean saidNo) {
        switch (this) {
            case TRIGGERED:
                return ran & saidYes;
            case NO_CHANGE:
                return ran & saidNo & !saidYes;
            default:
                return ran;
        }
    }
}
