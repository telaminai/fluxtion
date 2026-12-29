/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.time;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * {@link FixedRateTrigger} counts the elapsed periods exactly for any non-negative gap, saturating the count at
 * {@code Integer.MAX_VALUE}, and moves its grid forward by whole periods. A clock that goes backwards rolls nothing
 * and leaves the grid where it was. Before {@code init()} the first call starts the grid and reports nothing; a
 * rate of zero or less is refused.
 */
public class FixedRateTriggerLongGapTest {

    private static final int RATE = 10;

    private final long[] now = {0};

    private Clock clock() {
        Clock clock = new Clock();
        clock.init();
        clock.setClockStrategy(new ClockStrategy.ClockStrategyEvent(() -> now[0]));
        return clock;
    }

    private FixedRateTrigger startedTrigger() {
        FixedRateTrigger trigger = new FixedRateTrigger(clock(), RATE);
        now[0] = 0;
        trigger.init();
        return trigger;
    }

    /**
     * After a gap of {@code periods} whole periods plus 3 ms, the count is exact (saturated) and the grid sits on
     * the last boundary passed: 6 ms later nothing expires, 7 ms later one period does.
     */
    private String gap(long periods) {
        FixedRateTrigger trigger = startedTrigger();
        long start = periods * RATE + 3;
        now[0] = start;
        boolean expired = trigger.hasExpired(new Object());
        int count = trigger.getTriggerCount();
        int expected = (int) Math.min(periods, Integer.MAX_VALUE);
        List<String> problems = new ArrayList<>();
        if (!expired) {
            problems.add("did not expire");
        }
        if (count != expected) {
            problems.add("count " + count + ", expected " + expected);
        }
        now[0] = start + 6;
        if (trigger.hasExpired(new Object())) {
            problems.add("expired again before the next boundary (grid moved back)");
        }
        now[0] = start + 7;
        boolean next = trigger.hasExpired(new Object());
        if (!next || trigger.getTriggerCount() != 1) {
            problems.add("next boundary: expired " + next + ", count " + trigger.getTriggerCount() + ", expected 1");
        }
        return problems.isEmpty() ? null : periods + " periods: " + String.join("; ", problems);
    }

    @Test
    public void longGapsCountExactlyAndKeepTheGrid() {
        long[] gaps = {(1L << 31) - 1, 1L << 31, (1L << 31) + 5, (1L << 32) + 1, (1L << 32) + 2};
        List<String> failures = new ArrayList<>();
        for (long periods : gaps) {
            String problem = gap(periods);
            if (problem != null) {
                failures.add(problem);
            }
        }
        if (!failures.isEmpty()) {
            fail(failures.size() + " of " + gaps.length + " gaps failed:\n  " + String.join("\n  ", failures));
        }
    }

    /** Guard: short gaps, as before. */
    @Test
    public void shortGapsAreUnchanged() {
        assertEquals(null, gap(1));
        assertEquals(null, gap(5));
        FixedRateTrigger trigger = startedTrigger();
        now[0] = RATE - 1;
        assertFalse(trigger.hasExpired(new Object()));
    }

    @Test
    public void aClockThatGoesBackwardsRollsNothingAndKeepsTheGrid() {
        FixedRateTrigger trigger = startedTrigger();
        now[0] = 25;
        assertTrue(trigger.hasExpired(new Object()));
        assertEquals(2, trigger.getTriggerCount());
        now[0] = -1_000_000;
        assertFalse(trigger.hasExpired(new Object()));
        now[0] = 29;
        assertFalse("the grid stays on 20", trigger.hasExpired(new Object()));
        now[0] = 30;
        assertTrue(trigger.hasExpired(new Object()));
        assertEquals(1, trigger.getTriggerCount());
    }

    /** Before init() the first call starts the grid at that time and reports nothing; init() restarts it. */
    @Test
    public void aCallBeforeInitStartsTheGridAndRollsNothing() {
        FixedRateTrigger trigger = new FixedRateTrigger(clock(), RATE);
        now[0] = 1_700_000_000_000L;
        assertFalse("a call before init must not roll since 1970", trigger.hasExpired(new Object()));
        now[0] += RATE - 1;
        assertFalse(trigger.hasExpired(new Object()));
        now[0] += 1;
        assertTrue(trigger.hasExpired(new Object()));
        assertEquals(1, trigger.getTriggerCount());

        now[0] = 1_800_000_000_000L;
        trigger.init();
        now[0] += RATE - 1;
        assertFalse("init restarts the grid", trigger.hasExpired(new Object()));
        now[0] += 1;
        assertTrue(trigger.hasExpired(new Object()));
        assertEquals(1, trigger.getTriggerCount());
    }

    @Test
    public void aRateOfZeroOrLessIsRefused() {
        for (int rate : new int[]{0, -1}) {
            try {
                new FixedRateTrigger(rate);
                fail("rate " + rate + " was accepted");
            } catch (IllegalArgumentException expected) {
                assertTrue(expected.getMessage(), expected.getMessage().contains(String.valueOf(rate)));
            }
        }
    }
}
