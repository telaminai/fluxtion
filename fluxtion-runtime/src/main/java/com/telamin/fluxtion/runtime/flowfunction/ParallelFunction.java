/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction;

/**
 * A flow function that can be marked as a candidate for parallel execution, as the DSL's {@code .parallel()} does.
 *
 * <p><b>The mark is not honoured in this release.</b> A marked node runs in sequence on the event thread, exactly
 * as an unmarked one, and the build warns with FLX-1048 naming it. Forking could change results, so it stays off
 * until parallel execution gives exactly the sequential results. To run work at the same time, put it in a
 * separate processor on its own thread and connect the processors with events.
 */
public interface ParallelFunction {

    /** Marks this node as a candidate for parallel execution; accepted and, in this release, not honoured. */
    void parallel();

    /** Whether {@link #parallel()} was called. The builder reads it only to name the node in FLX-1048. */
    boolean parallelCandidate();
}
