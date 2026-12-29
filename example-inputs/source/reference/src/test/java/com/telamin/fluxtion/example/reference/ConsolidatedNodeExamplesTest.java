package com.telamin.fluxtion.example.reference;

import com.telamin.fluxtion.example.reference.node.*;
import com.telamin.fluxtion.example.reference.bindnode.triggering.ConditionalTriggerChildren;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;

@org.junit.jupiter.api.Tag("interpreted")
class ConsolidatedNodeExamplesTest {
    @ParameterizedTest(name = "{0}: all six node events and last four values")
    @ValueSource(strings = {"rolling", "front-page"})
    void annotatedNodeAndRollingList(String example) {
        var lines = ExampleOutput.capture(() -> SubscribeToNodeSample.main(new String[]{example}));
        assertEquals(12, lines.size());
        assertEquals(List.of("last 4 elements:[A]", "last 4 elements:[A, B]",
                "last 4 elements:[A, B, C]", "last 4 elements:[A, B, C, D]",
                "last 4 elements:[B, C, D, E]", "last 4 elements:[C, D, E, F]"),
                lines.stream().filter(line -> line.startsWith("last 4")).toList());
        for (int i = 0; i < 6; i++) {
            assertEquals("node triggered -> SubscribeToNodeSample.MyComplexNode(in=" + (char)('A' + i) + ")", lines.get(i * 2));
        }
    }

    @Test void minimalWrappedNode() {
        assertEquals(List.of("received:TEST"), ExampleOutput.capture(
                () -> SubscribeToNodeSample.main(new String[]{"minimal"})));
    }

    @Test void conditionalChildSkipsFalseParent() {
        assertEquals(List.of("received:test", "Child:triggered", "conditional propagate:true",
                "Child:triggered", "conditional propagate:false"), ExampleOutput.capture(
                () -> ConditionalTriggerChildren.main(new String[]{"conditional"})));
    }

    @Test void unconditionalChildRunsForBothIntegers() {
        assertEquals(List.of("received:test", "Child:triggered", "conditional propagate:true",
                "Child:triggered", "conditional propagate:true", "Child:triggered"), ExampleOutput.capture(
                () -> ConditionalTriggerChildren.main(new String[]{"always"})));
    }

    @Test void pushOnly() {
        assertEquals(List.of("received push: AAA", "received push: BBB"), ExampleOutput.capture(
                () -> MapNodeSupplierSample.main(new String[]{"push"})));
    }

    @Test void mapImperativeSupplierAfterPush() {
        assertEquals(List.of("Received - [ 'AAA' ]", "Received - [ 'AAA' 'BBB' ]"), ExampleOutput.capture(
                () -> MapNodeSupplierSample.main(new String[]{"supplier"})));
    }
}
