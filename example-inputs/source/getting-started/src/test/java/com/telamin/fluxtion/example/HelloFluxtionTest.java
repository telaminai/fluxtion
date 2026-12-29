package com.telamin.fluxtion.example;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.assertEquals;

@org.junit.jupiter.api.Tag("interpreted")
class HelloFluxtionTest {
    @ParameterizedTest(name = "{0}: exact output")
    @CsvSource({"hello,msg:HELLO|msg:WORLD", "map,string in aaa|string in bbb", "subscribe,string in AAA|string in BBB"})
    void preservesEachTeachingCase(String example, String expected) {
        var bytes = new ByteArrayOutputStream();
        PrintStream original = System.out;
        try (var capture = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);
            HelloFluxtion.main(new String[]{example});
        } finally { System.setOut(original); }
        // This graph deliberately demonstrates console output, not audit recording. Exclude only
        // the builder's documented missing-audit advisory; any other unexpected output still fails.
        String actual = bytes.toString(StandardCharsets.UTF_8).lines()
                .filter(line -> !line.matches(".*WARN TopologicallySortedDependencyGraph - FLX-1008:.*"))
                .collect(java.util.stream.Collectors.joining("\n", "", "\n"));
        assertEquals(expected.replace('|', '\n') + "\n", actual);
    }
}
