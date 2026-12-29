package com.telamin.fluxtion.example.sampleapps.auditmon;

import com.telamin.fluxtion.example.sampleapps.auditmon.generated.AuditorMonitoringProcessor;
import com.telamin.fluxtion.runtime.DataFlow;

// docs:start example-auditor-monitoring-demo-runner
public class AuditorMonitoringDemoRunner {

    public static void main(String[] args) throws Exception {
        DataFlow df = new AuditorMonitoringProcessor();
        df.init();

        // Drive some events
        df.onEvent(new Trade("t1", "DEMO_A", 100, 210.5));
        df.onEvent(new Trade("t2", "DEMO_B", 250, 320.1));
        df.onEvent(new Trade("t3", "DEMO_C", 10, 950.0));
        df.tearDown();
    }
}
// docs:end example-auditor-monitoring-demo-runner
