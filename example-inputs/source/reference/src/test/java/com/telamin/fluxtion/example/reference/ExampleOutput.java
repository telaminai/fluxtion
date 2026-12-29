package com.telamin.fluxtion.example.reference;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

final class ExampleOutput {
    static List<String> capture(Runnable action) {
        var bytes = new ByteArrayOutputStream();
        PrintStream original = System.out;
        try (var out = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            System.setOut(out);
            action.run();
        } finally { System.setOut(original); }
        // Console-only teaching graphs deliberately omit auditing. Ignore only that advisory.
        return bytes.toString(StandardCharsets.UTF_8).lines()
                .filter(line -> !line.matches(".*WARN TopologicallySortedDependencyGraph - FLX-1008:.*"))
                .filter(line -> !line.isBlank()).toList();
    }
}
