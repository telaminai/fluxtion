/*
 * SPDX-File Copyright: © 2025.  Gregory Higgins
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.telamin.fluxtion.example.compile.aot.jmh;

// docs:start example-benchmark-runner
public class BenchmarkRunner {

    public static void main(String[] args) throws Exception {
        // One benchmark harness owns warmup, sampling and percentiles. No separate timing loop.
        if (args.length > 0 && args[0].equals("--histogram")) {
            java.util.List<String> options = new java.util.ArrayList<>(java.util.List.of(
                    "PriceLadderBenchmark.avgTime_BranchingProcessor", "-bm", "sample"));
            options.addAll(java.util.Arrays.asList(args).subList(1, args.length));
            org.openjdk.jmh.Main.main(options.toArray(String[]::new));
        } else { org.openjdk.jmh.Main.main(args); }
    }
}
// docs:end example-benchmark-runner
