package com.telamin.fluxtion.example.compile.replay.replay;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ReplayExampleTest {
    @Test void replayKeepsBothValuesAndRecordedTimes() throws Exception {
        var bytes = new java.io.ByteArrayOutputStream(); var original = System.out;
        try (var capture = new java.io.PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            System.setOut(capture); GeneraEventLogMain.main(new String[0]);
        } finally { System.setOut(original); }
        assertEquals(List.of("CAPTURE RUN:", "time,globalPnl", "00:00:00.000,200", "00:00:00.250,255",
                "REPLAY RUN:", "time,globalPnl", "00:00:00.000,200", "00:00:00.250,255"),
                bytes.toString(StandardCharsets.UTF_8).lines().filter(s -> !s.isBlank()).toList());
    }
}
