package com.acme.hostedtimers;

import com.telamin.fluxtion.runtime.annotations.Start;
import com.telamin.fluxtion.runtime.annotations.Stop;
import com.telamin.fluxtion.runtime.annotations.TearDown;
import com.telamin.fluxtion.runtime.annotations.builder.AssignToField;
import com.telamin.fluxtion.runtime.annotations.runtime.ServiceRegistered;
import com.telamin.mongoose.service.scheduler.ScheduledTriggerNode;
import com.telamin.mongoose.service.scheduler.SchedulerService;

/** The same application token policy, using Mongoose's scheduler interface. */
public final class ReminderAlarm extends ScheduledTriggerNode {
    private transient SchedulerService scheduler;
    private transient long generation;
    private transient boolean running;
    private transient boolean armed;

    public ReminderAlarm() { super(); }
    public ReminderAlarm(@AssignToField("filterId") int filterId) { super(filterId); }

    @ServiceRegistered
    public void rememberScheduler(SchedulerService scheduler) { this.scheduler = scheduler; }

    @Start
    public void start() { running = true; }

    public void arm(long delayMillis) {
        if (!running || scheduler == null) throw new IllegalStateException("Scheduler and start are required");
        if (delayMillis <= 0) throw new IllegalArgumentException("Use a positive delay");
        long token = generation = Math.incrementExact(generation);
        armed = true;
        scheduler.scheduleAfterDelay(delayMillis, () -> {
            if (running && armed && token == generation) fireNewEventCycle(token);
        });
    }

    public void cancel() { generation = Math.incrementExact(generation); armed = false; }

    public boolean takeCurrent() {
        if (!running || !armed || !Long.valueOf(generation).equals(get())) return false;
        armed = false;
        return true;
    }

    @Stop
    public void stop() { cancel(); running = false; }

    @TearDown
    public void tearDown() { stop(); }
}
