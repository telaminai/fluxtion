package com.telamin.fluxtion.example.sampleapps.state;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

@org.junit.jupiter.api.Tag("interpreted")
class StateCheckpointDemoTest {
    @TempDir Path directory;
    private List<String> run(Path input, Path checkpoint) throws Exception {
        var bytes = new java.io.ByteArrayOutputStream();
        var original = System.out;
        try (var out = new java.io.PrintStream(bytes, true, java.nio.charset.StandardCharsets.UTF_8)) {
            System.setOut(out);
            StateCheckpointDemo.main(new String[]{input.toString(), checkpoint.toString()});
        } finally { System.setOut(original); }
        return bytes.toString(java.nio.charset.StandardCharsets.UTF_8).lines().filter(line -> line.startsWith("EVENT:")).toList();
    }
    @Test void restartSkipsOldLinesAndProcessesOnlyAppendedLines() throws Exception {
        Path input = directory.resolve("input.txt"), checkpoint = directory.resolve("checkpoint.txt");
        Files.writeString(input, "DEMO A\nDEMO B\n");
        assertEquals(List.of("EVENT: LineEvent[id=1, line=DEMO A]", "EVENT: LineEvent[id=2, line=DEMO B]"), run(input, checkpoint));
        assertEquals("2", Files.readString(checkpoint));
        assertEquals(List.of(), run(input, checkpoint));
        Files.writeString(input, "DEMO C\n", StandardOpenOption.APPEND);
        assertEquals(List.of("EVENT: LineEvent[id=3, line=DEMO C]"), run(input, checkpoint));
        assertEquals("3", Files.readString(checkpoint));
    }
    @Test void malformedCheckpointIsRefused() throws Exception {
        Path input = directory.resolve("input.txt"), checkpoint = directory.resolve("checkpoint.txt");
        Files.writeString(input, "DEMO\n"); Files.writeString(checkpoint, "corrupt");
        assertThrows(RuntimeException.class, () -> run(input, checkpoint));
        assertEquals("corrupt", Files.readString(checkpoint));
    }
}
