package com.telamin.fluxtion.example.compile.aot;

import com.telamin.fluxtion.example.compile.aot.generated.PriceLadderProcessor;
import com.telamin.fluxtion.example.compile.aot.node.PriceDistributor;
import com.telamin.fluxtion.example.compile.aot.jmh.BenchmarkRunner;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class PriceExampleTest {
    @FunctionalInterface interface Launch { void run() throws Exception; }
    private String output(Launch launch) throws Exception {
        var bytes = new java.io.ByteArrayOutputStream(); var original = System.out;
        try (var capture = new java.io.PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            System.setOut(capture); launch.run();
        } finally { System.setOut(original); }
        return bytes.toString(StandardCharsets.UTF_8);
    }
    @Test void commandLineShowsFixedSkewAndFourLevels() throws Exception {
        assertEquals(List.of(
                "Input PriceLadder : PriceLadder{ bids=[100@1000, 101@990, 102@980, 103@970, 104@960] asks=[200@1100, 201@1110, 202@1120, 203@1130, 204@1140] }",
                "Output PriceLadder: PriceLadder{ bids=[100@1010, 101@1000, 102@990, 103@980, 0@0] asks=[200@1110, 201@1120, 202@1130, 203@1140, 0@0] }"),
                output(() -> DemoPriceCalculatorMain.main(new String[0])).lines().toList());
    }
    @Test void mergedGenerationRecipeExportsTheCalculatorServices() {
        var processor = new PriceLadderProcessor(); processor.init();
        var distributor = new PriceDistributor(); processor.setPriceDistributor(distributor);
        processor.setSkew(-5); processor.setLevels(2);
        processor.newPriceLadder(DemoPriceCalculatorMain.samplePriceLadder());
        assertArrayEquals(new int[]{995,985,0,0,0}, distributor.getPriceLadder().getBidPrices());
        assertArrayEquals(new int[]{1095,1105,0,0,0}, distributor.getPriceLadder().getAskPrices());
        assertArrayEquals(new int[]{100,101,0,0,0}, distributor.getPriceLadder().getBidSizes());
        assertArrayEquals(new int[]{200,201,0,0,0}, distributor.getPriceLadder().getAskSizes());
        processor.tearDown();
    }
    @Test void benchmarkRunnerListsTheTwoMeasurements() throws Exception {
        String text = output(() -> BenchmarkRunner.main(new String[]{"-l"}));
        assertTrue(text.contains("PriceLadderBenchmark.avgTime_BranchingProcessor"), text);
        assertTrue(text.contains("PriceLadderBenchmark.throughPut_BranchingProcessor"), text);
    }
    @Test void mergedHistogramCaseUsesJmhSamplingAndCompletes() throws Exception {
        // Harness smoke check only: no performance claim or machine-dependent threshold.
        String text = output(() -> BenchmarkRunner.main(new String[]{"--histogram", "-wi", "0", "-i", "1", "-r", "50ms", "-f", "0"}));
        assertTrue(text.contains("Sampling time"), text);
        assertTrue(text.contains("Run complete"), text);
        assertTrue(text.contains("p0.50"), text);
    }
}
