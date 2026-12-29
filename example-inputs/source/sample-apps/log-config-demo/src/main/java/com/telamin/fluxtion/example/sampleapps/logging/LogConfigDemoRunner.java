/*
 * SPDX-File Copyright: © 2025.  Gregory Higgins
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.telamin.fluxtion.example.sampleapps.logging;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.connector.DataFlowConnector;
import com.telamin.fluxtion.runtime.connector.FileEventFeed;
import com.telamin.fluxtion.runtime.eventfeed.ReadStrategy;
import lombok.extern.log4j.Log4j2;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import java.nio.file.Files;
import java.nio.file.Path;

@Log4j2
// docs:start example-log-config-demo-runner
public class LogConfigDemoRunner {
    public static void main(String[] args) throws Exception {
        // Route JUL (java.util.logging) through Log4j2
        // Uncomment the following line to use Log4j2 always
        //System.setProperty("java.util.logging.manager", "org.apache.logging.log4j.jul.LogManager");

        Path input = Path.of(args.length == 0 ? "./data/input.txt" : args[0]);
        String contents = Files.readString(input);
        if (!contents.isEmpty() && !contents.endsWith("\n")) throw new IllegalArgumentException("Input must end with a newline");
        CountDownLatch completed = new CountDownLatch(Math.toIntExact(contents.lines().count()));
        FileEventFeed myFileFeed = new FileEventFeed(
                input.toString(),
                "myFeed",
                ReadStrategy.ONCE_EARLIEST);

        DataFlow dataFlow = DataFlowBuilder.subscribeToFeed("myFeed", String.class)
                .peek(s -> log.info("flow in:{}", s))
                .sink("completed")
                .build();

        AtomicReference<Throwable> failure = new AtomicReference<>();
        DataFlowConnector runner = new DataFlowConnector(new org.agrona.concurrent.SleepingIdleStrategy(1), failure::set);
        runner.addDataFlow(dataFlow);
        runner.addFeed(myFileFeed);

        runner.addSink("completed", ignored -> completed.countDown());
        try {
            runner.start();
            if (!completed.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Input did not finish", failure.get());
        } finally {
            runner.stop();
            dataFlow.tearDown();
        }
        if (failure.get() != null) throw new IllegalStateException("Logging feed failed", failure.get());
        log.info("All input logged; stopped.");
    }
}
// docs:end example-log-config-demo-runner
