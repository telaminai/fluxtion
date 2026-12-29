/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.annotations;

import org.junit.Test;

import java.lang.reflect.Method;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Each {@link AfterTriggerMode} against every combination of what a node did: ran, said yes, said no. A node that did
 * not run said nothing, so the rows with {@code ran} false and an answer cannot happen; they are checked as well, so the
 * table is total.
 */
public class AfterTriggerModeTest {

    @Test
    public void alwaysRunsWhenTheNodeRan() {
        for (boolean yes : new boolean[]{false, true}) {
            for (boolean no : new boolean[]{false, true}) {
                assertTrue(AfterTriggerMode.ALWAYS.runs(true, yes, no));
                assertFalse(AfterTriggerMode.ALWAYS.runs(false, yes, no));
            }
        }
    }

    @Test
    public void triggeredRunsWhenAMethodSaidYes() {
        assertTrue(AfterTriggerMode.TRIGGERED.runs(true, true, false));
        // a yes held back by a trigger that said no is still a yes
        assertTrue(AfterTriggerMode.TRIGGERED.runs(true, true, true));
        assertFalse(AfterTriggerMode.TRIGGERED.runs(true, false, true));
        // ran, but only through methods marked not to propagate
        assertFalse(AfterTriggerMode.TRIGGERED.runs(true, false, false));
        assertFalse(AfterTriggerMode.TRIGGERED.runs(false, false, false));
    }

    @Test
    public void noChangeRunsWhenAMethodSaidNoAndNoneSaidYes() {
        assertTrue(AfterTriggerMode.NO_CHANGE.runs(true, false, true));
        // a yes held back by a trigger that said no is still a yes
        assertFalse(AfterTriggerMode.NO_CHANGE.runs(true, true, true));
        assertFalse(AfterTriggerMode.NO_CHANGE.runs(true, true, false));
        // ran, but only through methods marked not to propagate: neither yes nor no
        assertFalse(AfterTriggerMode.NO_CHANGE.runs(true, false, false));
        assertFalse(AfterTriggerMode.NO_CHANGE.runs(false, false, false));
    }

    @Test
    public void alwaysIsTheDefault() throws Exception {
        Method value = AfterTrigger.class.getMethod("value");
        assertEquals(AfterTriggerMode.ALWAYS, value.getDefaultValue());
    }
}
