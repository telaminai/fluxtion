/*
 * SPDX-FileCopyright: © 2025.  Gregory Higgins
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.telamin.fluxtion.example.sampleapps.state;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.connector.DataFlowConnector;
import com.telamin.fluxtion.runtime.connector.FileEventFeed;
import com.telamin.fluxtion.runtime.eventfeed.ReadStrategy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Demonstrates simple state persistence using a user-managed checkpoint filter.
 *
 * The app wires a FileEventFeed source into a DataFlow pipeline. Each incoming line
 * is assigned a monotonically increasing line number (starting at 1). A UserFilter consults
 * a CheckpointFilter to decide whether to pass the event downstream (skip anything already
 * processed in previous runs). Events that pass are printed to the console, and then the
 * CheckpointFilter persists the line number as the last processed id.
 */
// docs:start example-state-checkpoint-demo
public class StateCheckpointDemo {
    public static void main(String[] args) throws Exception {
        String inputPath = args.length > 0 ? args[0] : "./data/input.txt";
        String checkpointPath = args.length > 1 ? args[1] : "./data/checkpoint.txt";

        // This illustration assumes an unchanged, append-only, newline-terminated input file.
        Path input = Path.of(inputPath).toAbsolutePath();
        String contents = Files.readString(input);
        if (!contents.isEmpty() && !contents.endsWith("\n")) throw new IllegalArgumentException("Input must end with a newline");
        CountDownLatch completed = new CountDownLatch(Math.toIntExact(contents.lines().count()));

        // Create a file feed that replays from the start; we filter with our checkpoint
        FileEventFeed inputFileFeed = new FileEventFeed(
                inputPath,
                "fileFeed",
                ReadStrategy.ONCE_EARLIEST
        );

        // Stateful services used by the dataflow
        CheckpointFilter checkpoint = new CheckpointFilter(checkpointPath);
        UserFilter userFilter = new UserFilter(checkpoint);

        // Maintain a line counter inside the pipeline to tag each line with a line number
        AtomicInteger lineCounter = new AtomicInteger(0);

        DataFlow dataFlow = DataFlowBuilder.subscribeToFeed("fileFeed", String.class)
                .map(s -> new LineEvent(lineCounter.incrementAndGet(), s))
                .sink("observed")
                // user-provided filter: only allow lines with id greater than checkpoint
                .filter(userFilter::allow)
                // print the event
                .console("EVENT: {}")
                // persist the id to the checkpoint after successful processing
                .peek(le -> checkpoint.store(le.id()))
                .build();

        AtomicReference<Throwable> failure = new AtomicReference<>();
        DataFlowConnector runner = new DataFlowConnector(new org.agrona.concurrent.SleepingIdleStrategy(1), failure::set);
        runner.addDataFlow(dataFlow);
        runner.addFeed(inputFileFeed);
        runner.addSink("observed", ignored -> completed.countDown());
        try {
            runner.start();
            if (!completed.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Input did not finish", failure.get());
        } finally {
            runner.stop();
            dataFlow.tearDown();
        }
        if (failure.get() != null) throw new IllegalStateException("Checkpoint processing failed", failure.get());
    }
}
// docs:end example-state-checkpoint-demo
