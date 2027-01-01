package com.acme.timers;

import com.telamin.fluxtion.runtime.annotations.Initialise;
import com.telamin.fluxtion.runtime.annotations.OnEventHandler;
import com.telamin.fluxtion.runtime.annotations.Start;
import com.telamin.fluxtion.runtime.annotations.Stop;
import com.telamin.fluxtion.runtime.annotations.TearDown;
import com.telamin.fluxtion.runtime.annotations.builder.AssignToField;
import com.telamin.fluxtion.runtime.annotations.runtime.ServiceRegistered;
import com.telamin.fluxtion.runtime.callback.AbstractCallbackNode;
import com.telamin.fluxtion.runtime.time.SchedulerService;

/** Application-level cancellation: queued tasks remain, but an old token cannot deliver work. */
public final class GenerationAlarm extends AbstractCallbackNode<Long> {
    public record Arm(long delayMillis) { }
    public record Cancel() { }

    private transient SchedulerService scheduler;
    private transient long generation;
    private transient boolean running;
    private transient boolean armed;

    public GenerationAlarm() { super(); }
    public GenerationAlarm(@AssignToField("filterId") int filterId) { super(filterId); }

    @ServiceRegistered
    public void scheduler(SchedulerService scheduler) { this.scheduler = scheduler; }

    @Initialise
    public void initialise() { invalidate(); }

    @Start
    public void start() { running = true; }

    @OnEventHandler
    public boolean arm(Arm request) {
        if (!running) throw new IllegalStateException("Start before arming");
        if (scheduler == null) throw new IllegalStateException("Register the runtime SchedulerService");
        if (request.delayMillis() <= 0) throw new IllegalArgumentException("Use a positive delay");
        long token = generation = Math.incrementExact(generation);
        armed = true;
        scheduler.scheduleAfterDelay(request.delayMillis(), () -> {
            if (running && armed && generation == token) fireNewEventCycle(token);
        });
        return false;
    }

    @OnEventHandler
    public boolean cancel(Cancel ignored) {
        generation = Math.incrementExact(generation);
        armed = false;
        return false;
    }

    public boolean takeCurrent() {
        if (!running || !armed || get() == null || get().longValue() != generation) return false;
        armed = false;
        return true;
    }

    @Stop
    public void stop() { invalidate(); }

    @TearDown
    public void tearDown() { invalidate(); }

    private void invalidate() {
        generation = Math.incrementExact(generation);
        armed = false;
        running = false;
    }
}
