package com.telamin.fluxtion.example.sampleapps;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

@org.junit.jupiter.api.Tag("interpreted")
class FileFeedSinkDemoTest {
    @TempDir Path directory;
    @ParameterizedTest(name = "{0}: every input reaches the file sink")
    @ValueSource(strings = {"uppercase", "tutorial"})
    void preservesBothFileTransformationCases(String example) throws Exception {
        Path input = directory.resolve("input.txt"), output = directory.resolve("output.txt");
        Files.writeString(input, "demo one\nDemo two\n");
        FileFeedSinkDemo.main(new String[]{input.toString(), output.toString(), example});
        assertEquals(List.of("DEMO ONE", "DEMO TWO"), Files.readAllLines(output));
        assertEquals("demo one\nDemo two\n", Files.readString(input));
    }
    @Test void readOnlyCaseDeliversEveryLineAndCreatesNoOutput() throws Exception {
        Path input = directory.resolve("input.txt"), output = directory.resolve("absent.txt");
        Files.writeString(input, "demo one\nDemo two\n");
        var bytes = new java.io.ByteArrayOutputStream();
        var original = System.out;
        try (var capture = new java.io.PrintStream(bytes, true, java.nio.charset.StandardCharsets.UTF_8)) {
            System.setOut(capture);
            FileFeedSinkDemo.main(new String[]{input.toString(), output.toString(), "read-only"});
        } finally { System.setOut(original); }
        assertEquals(List.of("read file in:demo one", "read file in:Demo two"), bytes.toString(java.nio.charset.StandardCharsets.UTF_8)
                .lines().filter(line -> line.startsWith("read file in:")).toList());
        assertFalse(Files.exists(output));
    }
    @Test void outputAliasCannotAppendToTheInput() throws Exception {
        Path input = directory.resolve("input.txt"), alias = directory.resolve("alias.txt");
        // Empty input keeps the wrong-result control finite if the alias guard is removed.
        Files.writeString(input, "");
        assertThrows(IllegalArgumentException.class,
                () -> FileFeedSinkDemo.main(new String[]{input.toString(), input.toString()}));
        Files.createSymbolicLink(alias, input.getFileName());
        assertThrows(IllegalArgumentException.class,
                () -> FileFeedSinkDemo.main(new String[]{input.toString(), alias.toString()}));
        assertEquals("", Files.readString(input));
    }
    @Test void incompleteLastLineIsRefusedBeforeWriting() throws Exception {
        Path input = directory.resolve("input.txt"), output = directory.resolve("absent.txt");
        Files.writeString(input, "partial");
        assertThrows(IllegalArgumentException.class, () -> FileFeedSinkDemo.main(new String[]{input.toString(), output.toString()}));
        assertFalse(Files.exists(output));
    }
}
