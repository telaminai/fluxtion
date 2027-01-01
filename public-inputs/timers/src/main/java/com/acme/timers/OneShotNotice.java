package com.acme.timers;

import com.telamin.fluxtion.runtime.annotations.AfterEvent;
import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.annotations.Start;
import com.telamin.fluxtion.runtime.annotations.builder.AssignToField;
import com.telamin.fluxtion.runtime.annotations.runtime.ServiceRegistered;
import com.telamin.fluxtion.runtime.audit.EventLogNode;
import com.telamin.fluxtion.runtime.time.ScheduledTriggerNode;

public final class OneShotNotice extends EventLogNode {
    public final ScheduledTriggerNode timer;
    private transient ReminderSettings settings;
    private transient Runnable completed;
    private transient int fires;
    private transient int completedCycles;
    private transient boolean pending;
    private transient String callbackThread;

    public OneShotNotice(@AssignToField("timer") ScheduledTriggerNode timer) {
        this.timer = timer;
    }

    @ServiceRegistered("reminderSettings")
    public void settings(ReminderSettings settings) {
        this.settings = settings;
    }

    @Start
    public void start() {
        if (settings == null) throw new IllegalStateException("Register reminderSettings before start");
        if (settings.delayMillis() <= 0) throw new IllegalArgumentException("Use a positive delay");
        timer.triggerAfterDelay(settings.delayMillis());
    }

    @OnTrigger
    public boolean expired() {
        fires++;
        pending = true;
        callbackThread = Thread.currentThread().getName();
        auditLog.info("fired", fires);
        return true;
    }

    @AfterEvent
    public void afterEvent() {
        if (pending) {
            pending = false;
            completedCycles++;
            if (completed != null) completed.run();
        }
    }

    public void onComplete(Runnable completed) { this.completed = completed; }
    public int fires() { return fires; }
    public int completedCycles() { return completedCycles; }
    public String callbackThread() { return callbackThread; }
}
