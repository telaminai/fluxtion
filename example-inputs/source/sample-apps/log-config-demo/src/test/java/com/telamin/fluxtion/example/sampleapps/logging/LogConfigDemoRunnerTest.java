package com.telamin.fluxtion.example.sampleapps.logging;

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

@org.junit.jupiter.api.Tag("interpreted")
class LogConfigDemoRunnerTest {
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
    @Test void everyInputReachesTheConfiguredLoggerBeforeShutdown() throws Exception {
        Path input = directory.resolve("input.txt"); Files.writeString(input, "DEMO A\nDEMO B\n");
        try (var capture = new Capture(LogConfigDemoRunner.class)) {
            LogConfigDemoRunner.main(new String[]{input.toString()});
            assertEquals(List.of("flow in:DEMO A", "flow in:DEMO B", "All input logged; stopped."), capture.messages);
        }
    }
}
