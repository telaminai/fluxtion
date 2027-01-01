package com.acme.timers;

import com.acme.timers.generated.OneShotProcessor;
import com.telamin.fluxtion.runtime.service.Service;
import com.telamin.fluxtion.runtime.time.SchedulerService;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

class TimerTest {
    @Test
    void ownerShutdownDiscardsItsPendingTask() throws Exception {
        var fired = new java.util.concurrent.atomic.AtomicInteger();
        var scheduler = new OwnerScheduler();
        try {
            scheduler.call(() -> { scheduler.scheduleAfterDelay(60_000, fired::incrementAndGet); return null; });
        } finally { scheduler.close(); }
        assertEquals(0, fired.get());
    }

    @Test
    void callbackFiresAtTheVirtualDeadlineWithoutInputEvents() throws Exception {
        var scheduler = new VirtualScheduler();
        var records = new ArrayList<String>();
        var processor = TimersMain.oneShot(scheduler, () -> 100, records);
        try {
            processor.start();
            OneShotNotice notice = processor.getNodeById("notice");
            scheduler.advanceTo(99);
            assertEquals(0, notice.fires());
            scheduler.advanceTo(100);
            assertEquals(1, notice.fires());
            assertEquals(1, notice.completedCycles());
            scheduler.advanceTo(200);
            assertEquals(1, notice.fires());
            assertTrue(records.stream().anyMatch(r -> r.contains("fired: 1")), "Capture the logged decision");
        } finally { TimersMain.stop(processor); }
    }

    @Test
    void explicitServiceNameDoesNotMatchTheStockTimer() throws Exception {
        var scheduler = new VirtualScheduler();
        var processor = new OneShotProcessor();
        TimersMain.capture(processor, new ArrayList<>());
        processor.init();
        processor.registerService(new Service<>(scheduler, SchedulerService.class, "scheduler"));
        processor.registerService(new Service<>((ReminderSettings) () -> 100,
                ReminderSettings.class, "reminderSettings"));
        try {
            processor.start();
            assertEquals(0, scheduler.pendingTasks());
            scheduler.advanceTo(100);
            assertEquals(0, processor.<OneShotNotice>getNodeById("notice").fires());
        } finally { TimersMain.stop(processor); }
    }

    @Test
    void cancellationInvalidatesButDoesNotRemoveTheQueuedTask() throws Exception {
        var scheduler = new VirtualScheduler();
        var processor = TimersMain.guarded(scheduler, new ArrayList<>());
        try {
            processor.start();
            processor.onEvent(new GenerationAlarm.Arm(100));
            processor.onEvent(new GenerationAlarm.Cancel());
            assertEquals(1, scheduler.pendingTasks());
            scheduler.advanceTo(100);
            assertEquals(0, scheduler.pendingTasks());
            assertEquals(0, processor.<GuardedNotice>getNodeById("notice").fires());
        } finally { TimersMain.stop(processor); }
    }

    @Test
    void rearmingRejectsTheOldDeadlineAndFiresTheNewOneOnce() throws Exception {
        var scheduler = new VirtualScheduler();
        var processor = TimersMain.guarded(scheduler, new ArrayList<>());
        try {
            processor.start();
            processor.onEvent(new GenerationAlarm.Arm(100));
            processor.onEvent(new GenerationAlarm.Arm(200));
            scheduler.advanceTo(100);
            assertEquals(0, processor.<GuardedNotice>getNodeById("notice").fires());
            scheduler.advanceTo(200);
            assertEquals(1, processor.<GuardedNotice>getNodeById("notice").fires());
            scheduler.advanceTo(300);
            assertEquals(1, processor.<GuardedNotice>getNodeById("notice").fires());
        } finally { TimersMain.stop(processor); }
    }

    @Test
    void restartingDoesNotResurrectAnOldAlarm() throws Exception {
        var scheduler = new VirtualScheduler();
        var processor = TimersMain.guarded(scheduler, new ArrayList<>());
        try {
            processor.start();
            processor.onEvent(new GenerationAlarm.Arm(100));
            processor.stop();
            processor.start();
            scheduler.advanceTo(100);
            assertEquals(0, processor.<GuardedNotice>getNodeById("notice").fires());
            processor.onEvent(new GenerationAlarm.Arm(50));
            scheduler.advanceTo(150);
            assertEquals(1, processor.<GuardedNotice>getNodeById("notice").fires());
        } finally { TimersMain.stop(processor); }
    }

    @Test
    void guardedApplicationReportsAMissingScheduler() throws Exception {
        var processor = TimersMain.guarded(null, new ArrayList<>());
        try {
            processor.start();
            IllegalStateException error = assertThrows(IllegalStateException.class,
                    () -> processor.onEvent(new GenerationAlarm.Arm(100)));
            assertEquals("Register the runtime SchedulerService", error.getMessage());
        } finally { TimersMain.stop(processor); }
    }

    @Test
    void configuredDelayIsUsed() throws Exception {
        var scheduler = new VirtualScheduler();
        var processor = TimersMain.oneShot(scheduler, () -> 37, new ArrayList<>());
        try {
            processor.start();
            scheduler.advanceTo(36);
            assertEquals(0, processor.<OneShotNotice>getNodeById("notice").fires());
            scheduler.advanceTo(37);
            assertEquals(1, processor.<OneShotNotice>getNodeById("notice").fires());
        } finally { TimersMain.stop(processor); }
    }

    @Test
    void realSchedulerCompletesTheCycleOnTheOwnerThreadWithoutInputEvents() throws Exception {
        try (var scheduler = new OwnerScheduler()) {
            var processor = scheduler.call(() -> TimersMain.oneShot(scheduler, () -> 25, new ArrayList<>()));
            try {
                var done = new CompletableFuture<Void>();
                scheduler.call(() -> {
                    processor.<OneShotNotice>getNodeById("notice").onComplete(() -> done.complete(null));
                    processor.start();
                    return null;
                });
                done.get(5, TimeUnit.SECONDS);
                scheduler.call(() -> {
                    OneShotNotice notice = processor.getNodeById("notice");
                    assertEquals(1, notice.fires());
                    assertEquals(1, notice.completedCycles());
                    assertEquals("timer-owner", notice.callbackThread());
                    return null;
                });
            } finally { scheduler.call(() -> { TimersMain.stop(processor); return null; }); }
        }
    }
}
