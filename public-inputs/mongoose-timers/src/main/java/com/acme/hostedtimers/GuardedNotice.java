package com.acme.hostedtimers;

import com.telamin.fluxtion.runtime.annotations.AfterEvent;
import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.annotations.Start;
import com.telamin.fluxtion.runtime.annotations.builder.AssignToField;
import com.telamin.fluxtion.runtime.annotations.runtime.ServiceRegistered;
import com.telamin.fluxtion.runtime.audit.EventLogNode;

public final class GuardedNotice extends EventLogNode {
    public final ReminderAlarm alarm;
    private transient ReminderSettings settings;
    private transient Results results;
    private transient int fires;
    private transient boolean pending;
    public GuardedNotice(@AssignToField("alarm") ReminderAlarm alarm) { this.alarm = alarm; }
    @ServiceRegistered("reminderSettings")
    public void settings(ReminderSettings settings) { this.settings = settings; }
    @ServiceRegistered("results")
    public void results(Results results) { this.results = results; }
    @Start
    public void start() {
        long delay = settings.delayMillis();
        alarm.arm(Math.multiplyExact(delay, 3));
        alarm.cancel();
        alarm.arm(Math.multiplyExact(delay, 2));
        alarm.arm(delay);
    }
    @OnTrigger
    public boolean expired() {
        if (!alarm.takeCurrent()) return false;
        auditLog.info("guardedFires", ++fires);
        pending = true;
        return true;
    }
    @AfterEvent
    public void afterEvent() {
        if (pending) { pending = false; results.completed("guarded", fires, Thread.currentThread().getName()); }
    }
}
