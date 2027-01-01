package com.acme.timers;

import com.acme.timers.generated.GuardedProcessor;
import com.acme.timers.generated.OneShotProcessor;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.audit.EventLogManager;
import com.telamin.fluxtion.runtime.service.Service;
import com.telamin.fluxtion.runtime.time.SchedulerService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public final class TimersMain {
    private TimersMain() { }

    public static void main(String[] args) throws Exception {
        long delay = args.length == 0 ? 25 : Long.parseLong(args[0]);
        if (delay < 1 || delay > 1_000) throw new IllegalArgumentException("Demo delay must be 1..1000 ms");
        System.out.println("Configured delay: " + delay + " ms");
        live(delay);
        virtual();
        cancelledAndRearmed();
    }

    private static void live(long delay) throws Exception {
        List<String> audit = new ArrayList<>();
        try (var scheduler = new OwnerScheduler()) {
            OneShotProcessor processor = scheduler.call(() -> oneShot(scheduler, () -> delay, audit));
            try {
                var done = new CompletableFuture<Void>();
                scheduler.call(() -> {
                    processor.<OneShotNotice>getNodeById("notice").onComplete(() -> done.complete(null));
                    processor.start();
                    return null;
                });
                // There is no onEvent call: the owner's scheduler supplies the callback cycle.
                done.get(5, TimeUnit.SECONDS);
                String result = scheduler.call(() -> {
                    OneShotNotice notice = processor.getNodeById("notice");
                    return "Idle processor: " + notice.fires() + " notice, " + notice.completedCycles()
                            + " completed callback cycle, thread=" + notice.callbackThread();
                });
                System.out.println(result);
            } finally {
                scheduler.call(() -> { stop(processor); return null; });
            }
        }
        writeAudit("one-shot-live", audit);
    }

    private static void virtual() throws Exception {
        List<String> audit = new ArrayList<>();
        var scheduler = new VirtualScheduler();
        OneShotProcessor processor = oneShot(scheduler, () -> 100, audit);
        try {
            processor.start();
            OneShotNotice notice = processor.getNodeById("notice");
            scheduler.advanceTo(99);
            System.out.println("Virtual 99 ms: " + notice.fires() + " notices");
            scheduler.advanceTo(100);
            System.out.println("Virtual 100 ms: " + notice.fires() + " notice");
        } finally { stop(processor); }
        writeAudit("one-shot-virtual", audit);
    }

    private static void cancelledAndRearmed() throws Exception {
        List<String> audit = new ArrayList<>();
        var scheduler = new VirtualScheduler();
        GuardedProcessor processor = guarded(scheduler, audit);
        try {
            processor.start();
            GuardedNotice notice = processor.getNodeById("notice");
            processor.onEvent(new GenerationAlarm.Arm(100));
            processor.onEvent(new GenerationAlarm.Cancel());
            System.out.println("After cancellation: " + scheduler.pendingTasks() + " queued task");
            scheduler.advanceTo(100);
            System.out.println("Cancelled task expired: " + notice.fires() + " notices");

            processor.onEvent(new GenerationAlarm.Arm(100));
            processor.onEvent(new GenerationAlarm.Arm(200));
            scheduler.advanceTo(200);
            System.out.println("Rearmed, virtual 200 ms: " + notice.fires() + " notices");
            scheduler.advanceTo(300);
            System.out.println("Rearmed, virtual 300 ms: " + notice.fires() + " notice");

            processor.onEvent(new GenerationAlarm.Arm(100));
            processor.stop();
            processor.start();
            scheduler.advanceTo(400);
            System.out.println("Restart without rearming: " + notice.fires() + " notice total");
            processor.onEvent(new GenerationAlarm.Arm(50));
            scheduler.advanceTo(450);
            System.out.println("Restart with a new arm: " + notice.fires() + " notices total");
        } finally { stop(processor); }
        writeAudit("guarded-virtual", audit);
    }

    static OneShotProcessor oneShot(SchedulerService scheduler, ReminderSettings settings, List<String> audit)
            throws Exception {
        var processor = new OneShotProcessor();
        capture(processor, audit);
        processor.init();
        processor.registerService(new Service<>(scheduler, SchedulerService.class));
        processor.registerService(new Service<>(settings, ReminderSettings.class, "reminderSettings"));
        return processor;
    }

    static GuardedProcessor guarded(SchedulerService scheduler, List<String> audit) throws Exception {
        var processor = new GuardedProcessor();
        capture(processor, audit);
        processor.init();
        if (scheduler != null) processor.registerService(new Service<>(scheduler, SchedulerService.class));
        return processor;
    }

    static void capture(DataFlow processor, List<String> audit) throws Exception {
        EventLogManager manager = processor.getAuditorById(EventLogManager.NODE_NAME);
        manager.setLogSink(record -> audit.add("---\n" + record + "\n"));
    }

    static void stop(DataFlow processor) {
        try { processor.stop(); } finally { processor.tearDown(); }
    }

    private static void writeAudit(String name, List<String> audit) throws Exception {
        Path target = Path.of("target");
        Files.createDirectories(target);
        Files.writeString(target.resolve(name + ".audit.yaml"), String.join("", audit));
    }
}
