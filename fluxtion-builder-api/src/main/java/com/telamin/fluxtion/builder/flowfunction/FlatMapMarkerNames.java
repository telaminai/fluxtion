/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.builder.flowfunction;

import com.telamin.fluxtion.builder.generation.context.GenerationContextHolder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;

/**
 * Remembers the end-of-batch marker names used by flat maps in the graph being built, and logs a warning when a name
 * is used a second time. A marker is an ordinary named {@code Signal}, so flat maps sharing a name trigger each
 * other's marker subscribers. The names are held by the current generation context, so they never leak between
 * builds or threads.
 */
final class FlatMapMarkerNames {

    private static final Logger LOGGER = LoggerFactory.getLogger(FlatMapMarkerNames.class);

    private FlatMapMarkerNames() {
    }

    static void register(String markerName) {
        if (markerName == null) {
            return;
        }
        Map<String, Boolean> names = GenerationContextHolder.ensureInlineContext().getCache(FlatMapMarkerNames.class);
        if (names.put(markerName, Boolean.TRUE) != null) {
            LOGGER.warn("Two flat maps in this graph use the end-of-batch marker name '{}'. A marker is a Signal with "
                        + "that name, so each flat map's marker also triggers the other's subscribers, as does any "
                        + "Signal published with that name. Use a unique marker name per flat map.", markerName);
        }
    }
}
