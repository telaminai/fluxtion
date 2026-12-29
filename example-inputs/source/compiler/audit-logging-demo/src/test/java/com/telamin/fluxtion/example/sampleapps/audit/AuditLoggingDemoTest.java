package com.telamin.fluxtion.example.sampleapps.audit;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import static org.junit.jupiter.api.Assertions.*;

class AuditLoggingDemoTest {
    @Test void recordsBothRiskOutcomesAndTheFailedEvent() {
        var output = new ArrayList<String>(); AuditLoggingDemoRunner.run(output::add);
        String records = String.join("\n", output);
        assertTrue(records.contains("21050.0"), records);
        assertTrue(records.contains("1600500.0"), records);
        assertTrue(records.contains("limit.ok: true"), records);
        assertTrue(records.contains("limit.ok: false"), records);
        String last = output.stream().filter(s -> s.startsWith("Last failed audit record:")).findFirst().orElseThrow();
        assertTrue(last.contains("failed: true"), last);
        assertTrue(last.contains("java.lang.RuntimeException"), last);
        assertTrue(last.contains("FAIL"), last);
    }
}
