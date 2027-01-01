package com.acme.hostedtimers;

/** A runtime service populated from YAML, not a constructor value in the generated graph. */
public final class FixedSettings implements ReminderSettings {
    private long delayMillis = 25;
    public long getDelayMillis() { return delayMillis; }
    public void setDelayMillis(long delayMillis) {
        if (delayMillis <= 0) throw new IllegalArgumentException("Use a positive delay");
        this.delayMillis = delayMillis;
    }
    public long delayMillis() { return delayMillis; }
}
