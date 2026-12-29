package com.telamin.fluxtion.example.sampleapps.auditmon;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class MonitoringDemoTest {
    @TempDir Path directory;
    static class Capture extends AbstractAppender implements AutoCloseable {
        final List<String> messages = java.util.Collections.synchronizedList(new ArrayList<>());
        final Logger logger;
        final Level oldLevel;
        Capture(Class<?> type) {
            super("example-check", null, null, false, null);
            logger = (Logger)LogManager.getLogger(type); oldLevel = logger.getLevel();
            start(); logger.setLevel(Level.INFO); logger.addAppender(this);
        }
        public void append(LogEvent event) { messages.add(event.getMessage().getFormattedMessage()); }
        public void close() { logger.removeAppender(this); logger.setLevel(oldLevel); stop(); }
    }
    @Test void generatedRunnerReportsThreePlainObjectEventsAndInvocations() throws Exception {
        try (var capture = new Capture(SimpleOtelPublisher.class)) {
            AuditorMonitoringDemoRunner.main(new String[0]);
            // The auditor sees Init and TearDown as well as the three trades.
            assertEquals(5, capture.messages.stream().filter(s -> s.equals("otel.counter name=event.received value=1")).count(), capture.messages.toString());
            assertEquals(3, capture.messages.stream().filter(s -> s.startsWith("otel.counter name=node.invoked.")).count());
            assertEquals(5, capture.messages.stream().filter(s -> s.startsWith("otel.timer name=event.duration.micros micros=")).count());
            assertTrue(capture.messages.stream().anyMatch(s -> s.startsWith("otel.gauge name=invocations.") && s.endsWith("value=3.0")), capture.messages.toString());
        }
    }
    @Test void auditorHandlesBothEventOverloadsAndNeverTimesAnUnopenedCycle() {
        var events = new ArrayList<String>();
        var auditor = new MonitoringAuditor(new MonitoringAuditor.MonitoringPublisher() {
            public void publishCounter(String name, long value) { events.add(name); }
            public void publishGauge(String name, double value) { }
            public void publishTimer(String name, long value) { assertTrue(value >= 0); events.add(name); }
        });
        auditor.processingComplete();
        assertTrue(events.isEmpty());
        auditor.eventReceived((Object)new Trade("DEMO", "DEMO", 1, 1)); auditor.processingComplete();
        auditor.eventReceived(new com.telamin.fluxtion.runtime.event.Signal<>("DEMO", "value")); auditor.processingComplete();
        auditor.processingComplete();
        assertEquals(List.of("event.received", "event.duration.micros", "event.received", "event.duration.micros"), events);
    }
}
