package com.acme.timers;

import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.annotations.builder.AssignToField;
import com.telamin.fluxtion.runtime.audit.EventLogNode;

public final class GuardedNotice extends EventLogNode {
    public final GenerationAlarm alarm;
    private transient int fires;

    public GuardedNotice(@AssignToField("alarm") GenerationAlarm alarm) { this.alarm = alarm; }

    @OnTrigger
    public boolean expired() {
        if (!alarm.takeCurrent()) return false;
        auditLog.info("fired", ++fires);
        return true;
    }

    public int fires() { return fires; }
}
