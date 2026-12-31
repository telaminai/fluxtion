// docs:start first-processor-risktest
package com.acme.first;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
class RiskTest {
    @Test void pricePositionRiskAndAlertMatchTheFourInputs() {
        var bytes = new ByteArrayOutputStream();
        var original = System.out;
        try (var capture = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);
            Main.main(new String[0]);
        } finally { System.setOut(original); }
        assertEquals(List.of("price", "risk", "position", "risk", "position", "risk",
                "alert 150.0", "price"), bytes.toString(StandardCharsets.UTF_8).lines().toList());
    }
}
// docs:end first-processor-risktest
