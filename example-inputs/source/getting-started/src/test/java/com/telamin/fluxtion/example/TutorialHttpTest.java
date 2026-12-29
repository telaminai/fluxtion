package com.telamin.fluxtion.example;

import com.telamin.fluxtion.example.tutorial.TutorialPart4;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;

@org.junit.jupiter.api.Tag("interpreted")
class TutorialHttpTest {
    @Test void loopbackHealthAndMetricsReflectTheCompletedWindow() throws Exception {
        var bytes = new java.io.ByteArrayOutputStream();
        var original = System.out;
        try (var out = new java.io.PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            System.setOut(out); TutorialPart4.main(new String[]{"0"});
        } finally { System.setOut(original); }
        assertEquals(List.of("{\"status\":\"UP\"}", "events_in 5", "alerts_out 1", "avg_latency_ms 300"),
                bytes.toString(StandardCharsets.UTF_8).lines().filter(line -> !line.matches(".*WARN TopologicallySortedDependencyGraph - FLX-1008:.*")).toList());
    }
}
