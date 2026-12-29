/*
 * SPDX-File Copyright: © 2025.  Gregory Higgins
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.telamin.fluxtion.example.sampleapps;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.connector.DataFlowConnector;
import com.telamin.fluxtion.runtime.connector.FileEventFeed;
import com.telamin.fluxtion.runtime.connector.FileMessageSink;
import com.telamin.fluxtion.runtime.eventfeed.ReadStrategy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** A finite, newline-terminated input file; do not change it during this run. */
// docs:start example-file-feed-sink-demo
public class FileFeedSinkDemo {
    public static void main(String[] args) throws Exception {
        Path input = Path.of(args.length > 0 ? args[0] : "./data/input.txt").toAbsolutePath();
        Path output = Path.of(args.length > 1 ? args[1] : "./data/output.txt").toAbsolutePath();
        String example = args.length > 2 ? args[2] : "uppercase";
        if (!example.equals("uppercase") && !example.equals("tutorial") && !example.equals("read-only")) {
            throw new IllegalArgumentException("Use uppercase, tutorial or read-only");
        }
        String contents = Files.readString(input);
        if (!contents.isEmpty() && !contents.endsWith("\n")) {
            throw new IllegalArgumentException("Input must end with a newline");
        }
        CountDownLatch completed = new CountDownLatch(Math.toIntExact(contents.lines().count()));
        var source = DataFlowBuilder.subscribeToFeed("fileFeed", String.class).console("read file in:{}");
        DataFlow flow = example.equals("read-only") ? source.sink("completed").build()
                : source.map(line -> line.toUpperCase(Locale.ROOT)).console("write file out:{}")
                        .sink("fileSink").sink("completed").build();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        DataFlowConnector runner = new DataFlowConnector(new org.agrona.concurrent.SleepingIdleStrategy(1), failure::set);
        runner.addDataFlow(flow);
        runner.addFeed(new FileEventFeed(input.toString(), "fileFeed", ReadStrategy.ONCE_EARLIEST));
        runner.addSink("completed", ignored -> completed.countDown());
        FileMessageSink sink = example.equals("read-only") ? null : new FileMessageSink(output.toString());
        // The host owns this sink's lifetime. The connector receives only its Consumer view.
        if (sink != null) {
            if (input.equals(output) || (Files.exists(output) && Files.isSameFile(input, output))) {
                throw new IllegalArgumentException("Input and output must be different files");
            }
            sink.start();
            runner.addSink("fileSink", value -> sink.accept(value));
        }
        try {
            runner.start();
            if (!completed.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Input did not finish", failure.get());
        } finally {
            runner.stop(); // join before closing the sink or tearing down the graph
            if (sink != null) sink.stop();
            flow.tearDown();
        }
        if (failure.get() != null) throw new IllegalStateException("File processing failed", failure.get());
    }
}
// docs:end example-file-feed-sink-demo
