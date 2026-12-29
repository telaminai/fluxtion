package com.telamin.fluxtion.example.sampleapps.audit;

import com.telamin.fluxtion.example.sampleapps.audit.generated.AuditLoggingProcessor;
import java.util.function.Consumer;
import org.apache.logging.log4j.LogManager;

// docs:start example-audit-logging-demo-runner
public class AuditLoggingDemoRunner {
    public static void main(String[] args) {
        run(record -> LogManager.getLogger("dataflow.order").info(record));
    }
    public static void run(Consumer<String> output) {
        var flow = new AuditLoggingProcessor();
        flow.init();
        flow.setClockStrategy(() -> 0L);
        // Completed records, including failures, are cleared after delivery. Retain a String
        // snapshot in the host; getLastAuditLogRecord() is not an archive of delivered records.
        var lastRecord = new java.util.concurrent.atomic.AtomicReference<String>("");
        flow.setAuditLogProcessor(record -> {
            String snapshot = record.toString();
            lastRecord.set(snapshot);
            output.accept(snapshot);
        });
        try {
            flow.onEvent(new OrderEvent("DEMO_1", "DEMO_A", 100, 210.50));
            flow.onEvent(new OrderEvent("DEMO_2", "DEMO_B", 5000, 320.10));
            flow.onEvent(new OrderEvent("FAIL", "DEMO_C", 1, 1000.00));
            throw new IllegalStateException("Expected the demonstration failure");
        } catch (RuntimeException failure) {
            if (!"Simulated processing failure for order id=FAIL".equals(failure.getMessage())) throw failure;
            output.accept("failure: " + failure.getMessage());
            output.accept("Last failed audit record:\n" + lastRecord.get());
        } finally { flow.tearDown(); }
    }
}
// docs:end example-audit-logging-demo-runner
