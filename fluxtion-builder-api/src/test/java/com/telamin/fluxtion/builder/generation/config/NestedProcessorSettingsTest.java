/*
 * Copyright: © 2026. Gregory Higgins
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.builder.generation.config;

import org.junit.Test;

import java.util.Collections;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * The two build settings for processors used as nodes of another processor: whether a generated processor keeps a
 * change report, and which sink names may be exposed by more than one processor of one graph.
 */
public class NestedProcessorSettingsTest {

    @Test
    public void theChangeReportIsOnByDefault() {
        assertTrue(new EventProcessorConfig().isSupportChangeReport());
    }

    @Test
    public void theChangeReportCanBeLeftOut() {
        EventProcessorConfig config = new EventProcessorConfig();
        assertSame("chains like the other settings", config, config.setSupportChangeReport(false));
        assertFalse(config.isSupportChangeReport());
        config.setSupportChangeReport(true);
        assertTrue(config.isSupportChangeReport());
    }

    @Test
    public void noSinkNameIsAcceptedAsRepeatedByDefault() {
        assertEquals(Collections.emptySet(), new EventProcessorConfig().getAcceptedRepeatedSinkNames());
    }

    @Test
    public void anAcceptedSinkNameIsRecordedByName() {
        EventProcessorConfig config = new EventProcessorConfig();
        assertSame("chains like the other settings", config, config.acceptRepeatedSinkName("out"));
        config.acceptRepeatedSinkName("alerts").acceptRepeatedSinkName("out");
        assertEquals(Set.of("out", "alerts"), config.getAcceptedRepeatedSinkNames());
    }

    @Test
    public void theAcceptedNamesCannotBeChangedThroughTheGetter() {
        EventProcessorConfig config = new EventProcessorConfig().acceptRepeatedSinkName("out");
        assertThrows(UnsupportedOperationException.class, () -> config.getAcceptedRepeatedSinkNames().add("other"));
        assertThrows(UnsupportedOperationException.class, () -> config.getAcceptedRepeatedSinkNames().clear());
    }

    @Test
    public void aNullOrEmptySinkNameIsRefused() {
        EventProcessorConfig config = new EventProcessorConfig();
        assertThrows(NullPointerException.class, () -> config.acceptRepeatedSinkName(null));
        assertThrows(IllegalArgumentException.class, () -> config.acceptRepeatedSinkName(""));
        assertEquals(Collections.emptySet(), config.getAcceptedRepeatedSinkNames());
    }
}
