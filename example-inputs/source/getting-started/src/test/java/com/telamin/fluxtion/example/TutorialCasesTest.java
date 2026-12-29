package com.telamin.fluxtion.example;

import com.telamin.fluxtion.example.tutorial.*;
import org.junit.jupiter.api.Test;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;

@org.junit.jupiter.api.Tag("interpreted")
class TutorialCasesTest {
    private static List<String> output(Runnable run) {
        var bytes = new ByteArrayOutputStream();
        var original = System.out;
        try (var out = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            System.setOut(out); run.run();
        } finally { System.setOut(original); }
        return bytes.toString(StandardCharsets.UTF_8).lines()
                .filter(line -> !line.matches(".*WARN TopologicallySortedDependencyGraph - FLX-1008:.*")).toList();
    }
    @Test void part1FiltersZeroAndAccumulatesEachKey() {
        assertEquals(List.of("Building DataFlow: per-symbol running net quantity", "{demo_a=-50}",
                "{demo_a=-50, demo_b=100}", "{demo_a=20, demo_b=100}"), output(() -> TutorialPart1.main(new String[0])));
    }
    @Test void part2RetainsTheSpeedAverageCase() {
        assertEquals(List.of("speed={DEMO_A=avgSpeed-150 km/h, DEMO_B=avgSpeed-170 km/h}",
                "speed={DEMO_A=avgSpeed-160 km/h, DEMO_B=avgSpeed-170 km/h}"), output(() -> TutorialPart2.main(new String[]{"average"})));
    }
    @Test void part2AlertsOnlyAboveThresholdAndUpdatesAfterExpiry() {
        var lines = output(() -> TutorialPart2.main(new String[]{"alerts"}));
        // Independent sinks need not execute in a prescribed order within each event.
        assertEquals(4, lines.size());
        assertEquals(List.of("avg={DEMO_A=150.0, DEMO_B=170.0}", "avg={DEMO_A=160.0, DEMO_B=170.0}"),
                lines.stream().filter(s -> s.startsWith("avg=")).toList());
        assertEquals(List.of("alerts={DEMO_B=ALERT: avg>150}", "alerts={DEMO_A=ALERT: avg>150, DEMO_B=ALERT: avg>150}"),
                lines.stream().filter(s -> s.startsWith("alerts=")).toList());
    }
    @Test void part3StartsFiltersAndStopsImperativeState() {
        assertEquals(List.of("Building DataFlow: DSL + imperative DeviceState", "[DeviceState] onStart",
                "reading=SensorReading[deviceId=DEMO, value=20.0]", "device=DEMO, last=20.0, avg=20.0",
                "reading=SensorReading[deviceId=DEMO, value=24.0]", "device=DEMO, last=24.0, avg=22.0",
                "[DeviceState] onStop"), output(() -> TutorialPart3.main(new String[0])));
    }
    @Test void multiFeedJoinRaisesAndClearsOneAlarm() {
        var lines = output(() -> com.telamin.fluxtion.example.frontpage.multijoin.MultiFeedJoinExample.main(new String[0]));
        assertEquals(2, lines.stream().filter(s -> s.equals("ALARM UPDATE")).count(), lines.toString());
        assertEquals(List.of("Current alarms[DEMO_MACHINE]", "Current alarms[]"),
                lines.stream().filter(s -> s.startsWith("Current alarms")).toList());
        assertEquals(List.of("Alarms to clear[]", "Alarms to clear[DEMO_MACHINE]"),
                lines.stream().filter(s -> s.startsWith("Alarms to clear")).toList());
        var newAlarm = lines.stream().filter(s -> s.startsWith("New alarms: [\'DEMO_MACHINE")).findFirst().orElseThrow();
        org.junit.jupiter.api.Assertions.assertTrue(newAlarm.contains("avgTemp:'80.00'"), newAlarm);
        org.junit.jupiter.api.Assertions.assertTrue(newAlarm.contains("DEMO contact"), newAlarm);
    }
}
