package com.acme.hostedtimers;

import com.telamin.fluxtion.runtime.annotations.AfterEvent;
import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.annotations.Start;
import com.telamin.fluxtion.runtime.annotations.builder.AssignToField;
import com.telamin.fluxtion.runtime.annotations.runtime.ServiceRegistered;
import com.telamin.fluxtion.runtime.audit.EventLogNode;
import com.telamin.mongoose.service.scheduler.ScheduledTriggerNode;

public final class IdleNotice extends EventLogNode {
    public final ScheduledTriggerNode timer;
    private transient ReminderSettings settings;
    private transient Results results;
    private transient int fires;
    private transient boolean pending;
    public IdleNotice(@AssignToField("timer") ScheduledTriggerNode timer) { this.timer = timer; }
    @ServiceRegistered("reminderSettings")
    public void settings(ReminderSettings settings) { this.settings = settings; }
    @ServiceRegistered("results")
    public void results(Results results) { this.results = results; }
    @Start
    public void start() { timer.triggerAfterDelay(settings.delayMillis()); }
    @OnTrigger
    public boolean expired() { auditLog.info("idleFires", ++fires); pending = true; return true; }
    @AfterEvent
    public void afterEvent() {
        if (pending) { pending = false; results.completed("idle", fires, Thread.currentThread().getName()); }
    }
}
