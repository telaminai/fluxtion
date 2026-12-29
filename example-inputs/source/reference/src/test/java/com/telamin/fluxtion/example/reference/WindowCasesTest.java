package com.telamin.fluxtion.example.reference;

import com.telamin.fluxtion.example.reference.windowing.*;
import com.telamin.fluxtion.example.reference.groupby.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;

@org.junit.jupiter.api.Tag("interpreted")
class WindowCasesTest {
    @Test void slidingSumWaitsForFourBucketsThenExpiresTheFirst() {
        assertEquals(List.of("sliding sum:100", "sliding sum:90"), ExampleOutput.capture(
                () -> SlidingWindowSample.main(new String[]{"sum"})));
    }
    @Test void slidingAveragePreservesTheFiveBucketSpeedCase() {
        assertEquals(List.of("average speed: 30 km/h", "average speed: 35 km/h"), ExampleOutput.capture(
                () -> SlidingWindowSample.main(new String[]{"average"})));
    }
    @Test void tumblingSumClosesEachBucketIndependently() {
        assertEquals(List.of("tumbling sum:10", "tumbling sum:20", "tumbling sum:30", "tumbling sum:40"), ExampleOutput.capture(
                () -> TumblingWindowSample.main(new String[0])));
    }
    @Test void slidingSymbolKeyCombinesClients() {
        assertEquals(List.of("volume:{DEMO_A=70, DEMO_B=30}", "volume:{DEMO_A=60, DEMO_B=30}"), ExampleOutput.capture(
                () -> SlidingGroupBySample.main(new String[]{"symbol"})));
    }
    @Test void slidingCompoundKeySeparatesClients() {
        assertEquals(List.of("volume:{A_DEMO_A=50, A_DEMO_B=30, B_DEMO_A=20}",
                "volume:{A_DEMO_A=40, A_DEMO_B=30, B_DEMO_A=20}"), ExampleOutput.capture(
                () -> SlidingGroupBySample.main(new String[]{"compound"})));
    }
    @Test void tumblingSymbolKeyClosesAndResets() {
        assertEquals(List.of("volume:{DEMO_A=10}", "volume:{DEMO_A=20}", "volume:{DEMO_B=30}", "volume:{DEMO_A=40}"), ExampleOutput.capture(
                () -> TumblingGroupBySample.main(new String[]{"symbol"})));
    }
    @Test void tumblingCompoundKeyPreservesBothFields() {
        assertEquals(List.of("volume:{A_DEMO_A=10}", "volume:{B_DEMO_A=20}", "volume:{A_DEMO_B=30}", "volume:{A_DEMO_A=40}"), ExampleOutput.capture(
                () -> TumblingGroupBySample.main(new String[]{"compound"})));
    }
    @Test void manualCartPublishesOnlyAfterCheckout() {
        assertEquals(List.of("--- CLEAR CART ---", "--- CHECKOUT CART ---", "CURRENT CART: [Apples, Camera]"), ExampleOutput.capture(
                () -> TumblingTriggerSample.main(new String[]{"cart"})));
    }
    @Test void manualSumResetsBeforeSecondPublication() {
        assertEquals(List.of("Current sum:92", "Current sum:25"), ExampleOutput.capture(
                () -> TumblingTriggerSample.main(new String[]{"sum"})));
    }
}
