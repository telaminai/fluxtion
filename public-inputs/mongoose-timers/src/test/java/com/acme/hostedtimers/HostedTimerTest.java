package com.acme.hostedtimers;

import com.acme.hostedtimers.generated.HostedTimerProcessor;
import com.telamin.fluxtion.runtime.audit.EventLogManager;
import com.telamin.fluxtion.runtime.service.Service;
import com.telamin.mongoose.MongooseServer;
import com.telamin.mongoose.service.scheduler.SchedulerService;
import org.junit.jupiter.api.Test;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import static org.junit.jupiter.api.Assertions.*;

class HostedTimerTest {
    private static String yaml(long delay) throws Exception {
        try (var input = HostedTimerTest.class.getResourceAsStream("/timers.yml")) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8)
                    .replace("delayMillis: 25", "delayMillis: " + delay);
        }
    }

    private static Report report(MongooseServer server) {
        return (Report) ((Service<?>) server.registeredServices().get("results")).instance();
    }

    @Test
    void sameHostedPartRunsWithoutAServerOrWaiting() throws Exception {
        var scheduler = new VirtualScheduler();
        var processor = new HostedTimerProcessor();
        var audit = new ArrayList<String>();
        processor.<EventLogManager>getAuditorById(EventLogManager.NODE_NAME)
                .setLogSink(record -> audit.add(record.toString()));
        processor.init();
        var settings = new FixedSettings();
        settings.setDelayMillis(37);
        var report = new Report();
        processor.registerService(new Service<>(scheduler, SchedulerService.class));
        processor.registerService(new Service<>(settings, ReminderSettings.class, "reminderSettings"));
        processor.registerService(new Service<>(report, Results.class, "results"));
        try {
            processor.start();
            scheduler.advanceTo(36);
            assertEquals(Map.of(), report.counts());
            scheduler.advanceTo(37);
            assertEquals(Map.of("idle", 1, "guarded", 1), report.counts());
            scheduler.advanceTo(111);
            assertEquals(Map.of("idle", 1, "guarded", 1), report.counts(), "Old alarms cannot add notices");
            scheduler.advanceTo(148);
            assertEquals(Map.of("idle", 1, "guarded", 1, "finish", 1), report.counts());
            assertEquals(Set.of(Thread.currentThread().getName()), Set.copyOf(report.threads().values()));
            assertEquals(0, scheduler.pendingTasks());
            assertTrue(audit.stream().anyMatch(record -> record.contains("guardedFires: 1")));
        } finally { try { processor.stop(); } finally { processor.tearDown(); } }
    }

    @Test
    void yamlHostSuppliesTheNativeSchedulerOnTheProcessorThread() throws Exception {
        List<String> audit = new CopyOnWriteArrayList<>();
        MongooseServer server = MongooseServer.bootServer(new StringReader(yaml(25)),
                record -> audit.add(record.toString()));
        try {
            Report report = report(server);
            report.await();
            assertEquals(Map.of("idle", 1, "guarded", 1, "finish", 1), report.counts());
            assertEquals(Set.of("reminder-agent"), Set.copyOf(report.threads().values()));
        } finally { server.stop(); }
        assertTrue(audit.stream().anyMatch(record -> record.contains("idleFires: 1")));
        assertTrue(audit.stream().anyMatch(record -> record.contains("guardedFires: 1")));
        assertTrue(audit.stream().anyMatch(record -> record.contains("finishFires: 1")));
    }

    @Test
    void yamlChangesTheRuntimeSettingWithoutRegeneration() throws Exception {
        MongooseServer server = MongooseServer.bootServer(new StringReader(yaml(60)), record -> { });
        try {
            var settings = (ReminderSettings) ((Service<?>) server.registeredServices().get("reminderSettings")).instance();
            assertEquals(60, settings.delayMillis());
            Report report = report(server);
            report.await();
            assertEquals(Map.of("idle", 1, "guarded", 1, "finish", 1), report.counts());
        } finally { server.stop(); }
    }

    @Test
    void stoppedHostDoesNotDeliverThePendingFirstDeadline() throws Exception {
        MongooseServer server = MongooseServer.bootServer(new StringReader(yaml(1_000)), record -> { });
        Report report = report(server);
        try { assertTrue(report.counts().isEmpty(), "Stop before the first deadline"); }
        finally { server.stop(); }
        // This integration check crosses the first real deadline; the virtual cases need no sleep.
        Thread.sleep(1_100);
        assertEquals(Map.of(), report.counts());
    }
}
