/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.time;

import com.telamin.fluxtion.runtime.annotations.Initialise;
import com.telamin.fluxtion.runtime.annotations.NoTriggerReference;
import com.telamin.fluxtion.runtime.annotations.OnEventHandler;
import lombok.Getter;

//@EqualsAndHashCode
public class FixedRateTrigger {

    @NoTriggerReference
    private final Clock clock;
    private final int rate;
    private long previousTime;
    /**
     * number of triggers that should have fired since the last time update to now
     */
    @Getter
    private int triggerCount;
    /**
     * false until the grid is started by {@link #init()}, also after deserialisation
     */
    private transient boolean started;

    public static FixedRateTrigger atMillis(int millis) {
        return new FixedRateTrigger(millis);
    }

    public FixedRateTrigger(int rate) {
        this(Clock.DEFAULT_CLOCK, rate);
    }

    public FixedRateTrigger(Clock clock, int rate) {
        if (rate <= 0) {
            throw new IllegalArgumentException("FixedRateTrigger rate must be greater than 0 milliseconds, was " + rate);
        }
        this.clock = clock;
        this.rate = rate;
    }

    /**
     * Expires when at least one whole period has elapsed since the last boundary. The trigger count is the exact
     * number of elapsed periods, saturated at {@code Integer.MAX_VALUE}, and the grid moves forward by whole
     * periods. A clock reading earlier than the last boundary expires nothing and leaves the grid in place. Before
     * {@link #init()} the first call starts the grid at the current time and expires nothing. Readings so far
     * apart that their difference overflows a long are not supported.
     *
     * @param input any event
     * @return true if at least one period has elapsed
     */
    @OnEventHandler
    public boolean hasExpired(Object input) {
        if (!started) {
            init();
            return false;
        }
        long newTime = clock.getWallClockTime();
        long elapsed = newTime - previousTime;
        if (elapsed < rate) {
            return false;
        }
        long periods = elapsed / rate;
        previousTime += periods * rate;
        triggerCount = (int) Math.min(periods, Integer.MAX_VALUE);
        return true;
    }

    @OnEventHandler(propagate = false)
    public boolean setClockStrategy(ClockStrategy.ClockStrategyEvent event) {
        init();
        return false;
    }

    @Initialise
    public void init() {
        previousTime = clock.getWallClockTime();
        triggerCount = 0;
        started = true;
    }
}
