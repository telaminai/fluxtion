package com.acme.hostedtimers;

import com.telamin.fluxtion.runtime.annotations.AfterEvent;
import com.telamin.fluxtion.runtime.annotations.NoTriggerReference;
import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.annotations.Start;
import com.telamin.fluxtion.runtime.annotations.builder.AssignToField;
import com.telamin.fluxtion.runtime.annotations.runtime.ServiceRegistered;
import com.telamin.fluxtion.runtime.audit.EventLogNode;
import com.telamin.mongoose.service.scheduler.ScheduledTriggerNode;

/** Start the final observation after the other nodes have armed their timers. */
public final class FinishNotice extends EventLogNode {
    public final ScheduledTriggerNode timer;
    @NoTriggerReference public final IdleNotice idle;
    @NoTriggerReference public final GuardedNotice guarded;
    private transient ReminderSettings settings;
    private transient Results results;
    private transient int fires;
    private transient boolean pending;
    public FinishNotice(@AssignToField("timer") ScheduledTriggerNode timer,
                        @AssignToField("idle") IdleNotice idle,
                        @AssignToField("guarded") GuardedNotice guarded) {
        this.timer = timer; this.idle = idle; this.guarded = guarded;
    }
    @ServiceRegistered("reminderSettings")
    public void settings(ReminderSettings settings) { this.settings = settings; }
    @ServiceRegistered("results")
    public void results(Results results) { this.results = results; }
    @Start
    public void start() { timer.triggerAfterDelay(Math.multiplyExact(settings.delayMillis(), 4)); }
    @OnTrigger
    public boolean expired() { auditLog.info("finishFires", ++fires); pending = true; return true; }
    @AfterEvent
    public void afterEvent() {
        if (pending) { pending = false; results.completed("finish", fires, Thread.currentThread().getName()); }
    }
}
