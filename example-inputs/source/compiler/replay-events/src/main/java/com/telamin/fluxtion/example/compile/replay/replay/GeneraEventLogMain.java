package com.telamin.fluxtion.example.compile.replay.replay;

import com.telamin.fluxtion.builder.replay.YamlReplayRecordWriter;
import com.telamin.fluxtion.builder.replay.YamlReplayRunner;
import com.telamin.fluxtion.example.compile.replay.replay.generated.GlobalPnlProcessor;

import java.io.StringReader;
import java.io.StringWriter;
import java.io.Writer;

// docs:start example-genera-event-log-main
public class GeneraEventLogMain {

    public static void main(String[] args) throws NoSuchFieldException, IllegalAccessException, InterruptedException {
        StringWriter eventLog = new StringWriter();
        //run the processor and capture event log
        System.out.println("CAPTURE RUN:");
        generateEventLog(eventLog);

        //run a replay
        System.out.println("\nREPLAY RUN:");
        runReplay(eventLog.toString());
    }

    private static void generateEventLog(Writer writer) throws NoSuchFieldException, IllegalAccessException, InterruptedException {
        GlobalPnlProcessor globalPnlProcessor = new GlobalPnlProcessor();
        globalPnlProcessor.init();

        YamlReplayRecordWriter yamlReplayRecordWriter = globalPnlProcessor.getAuditorById(YamlReplayRecordWriter.DEFAULT_NAME);
        yamlReplayRecordWriter.setTargetWriter(writer);

        java.util.concurrent.atomic.AtomicLong clock = new java.util.concurrent.atomic.AtomicLong();
        globalPnlProcessor.setClockStrategy(clock::get);
        globalPnlProcessor.start();
        globalPnlProcessor.onEvent(new PnlUpdate("DEMO_A", 200));
        clock.set(250);
        globalPnlProcessor.onEvent(new PnlUpdate("DEMO_B", 55));
        globalPnlProcessor.stop();
        globalPnlProcessor.tearDown();
    }

    private static void runReplay(String eventLog){
        YamlReplayRunner.newSession(new StringReader(eventLog), new GlobalPnlProcessor())
                .callInit()
                .callStart()
                .runReplay();
    }
}
// docs:end example-genera-event-log-main
