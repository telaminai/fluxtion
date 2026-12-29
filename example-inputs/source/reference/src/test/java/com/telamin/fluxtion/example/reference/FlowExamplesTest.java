package com.telamin.fluxtion.example.reference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import java.util.List;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;

@org.junit.jupiter.api.Tag("interpreted")
class FlowExamplesTest {
    static Stream<Arguments> exactCases() {
        return Stream.of(
            Arguments.of("functional.BiMapSample", "biMap ans: 555"),
            Arguments.of("functional.DefaultValueSample", "biMap with default value ans: 255"),
            Arguments.of("functional.FilterSample", "int 17 > 10 "),
            Arguments.of("functional.FlatMapSample", "csv in [A,B,C]|flattened item [A]|flattened item [B]|flattened item [C]|csv in [2,3,5,7,11]|flattened item [2]|flattened item [3]|flattened item [5]|flattened item [7]|flattened item [11]"),
            Arguments.of("functional.GetFlowNodeByIdExample", "Monday is triggered|Monday count:1|Monday is triggered|Monday count:2"),
            Arguments.of("functional.MergeAndMapSample", "new customer : customer=DEMO, epoch=0, id=123"),
            Arguments.of("functional.MergeSample", "long : 1234567890835|MERGED FLOW -> 1234567890835|string : 9994567890835|MERGED FLOW -> 9994567890835|int : 123|MERGED FLOW -> 123"),
            Arguments.of("functional.ReEntrantEventSample", "republish re-entrant [intValue:256]|received [intValue:256]"),
            Arguments.of("functional.ResetFunctionSample", "count:1|count:2|count:3|count:4|--- RESET CALLED ---|count:0|count:1|count:2"),
            Arguments.of("functional.SinkExample", "intValue:10|intValue:256"),
            Arguments.of("node.FlowSupplierAsMemberVariableSample", "triggered by data flow -> TEST"),
            Arguments.of("runtime.context.ContextParamInput", "myContextParam1 -> [param1: update 1]|myContextParam2 -> null|myContextParam1 -> [param1: update 2]|myContextParam2 -> [param2: update 1]"),
            Arguments.of("runtime.context.DirtyStateMonitorExample", "TriggeredChild -> 2|TriggeredChild -> 4|intDataFlow dirtyState:false|mark dirty intDataFlow dirtyState:true|TriggeredChild -> 4"),
            Arguments.of("aggregate.AggregateSample", "ROLLING list: [A]|ROLLING list: [A, B]|ROLLING list: [A, B, C]|ROLLING list: [B, C, D]|ROLLING list: [C, D, E]|--- RESET ---|ROLLING list: []|ROLLING list: [P]|ROLLING list: [P, Q]|ROLLING list: [P, Q, R]|--- RESET ---|ROLLING list: []|ROLLING list: [XX]|ROLLING list: [XX, YY]"),
            Arguments.of("aggregate.CustomAggregateFunctionSample", "UPDATED date range : '2019-08-10 - 2019-08-10'|UPDATED date range : '2009-06-14 - 2019-08-10'|UPDATED date range : '2009-06-14 - 2024-04-22'|--- RESET ---|UPDATED date range : '2019-08-10 - 2019-08-10'|UPDATED date range : '2019-08-10 - 2021-03-30'")
        );
    }
    @ParameterizedTest(name = "{0}") @MethodSource("exactCases")
    void exactOutput(String name, String expected) {
        assertEquals(List.of(expected.split("\\|")), AnnotatedNodeExamplesTest.run(name));
    }
    @Test void wrappedFunctionsUseTotalsOnce() {
        var lines = AnnotatedNodeExamplesTest.run("node.WrapFunctionsSample");
        assertEquals(21, lines.size());
        assertEquals(List.of("percentage chars upperCase all words:0.3333333333333333", "percentage chars upperCase all words:0.5", "percentage chars upperCase all words:0.6666666666666666"),
                lines.stream().filter(s -> s.startsWith("percentage chars upperCase all words:")).toList());
        assertEquals(List.of("percentage chars upperCase this word:0.3333333333333333", "percentage chars upperCase this word:0.625", "percentage chars upperCase this word:1.0"),
                lines.stream().filter(s -> s.startsWith("percentage chars upperCase this word:")).toList());
    }
    @Test void bufferedEventsDelayChildUntilCalculation() {
        var lines = AnnotatedNodeExamplesTest.run("runtime.buffertrigger.BufferAndTriggerExample");
        assertEquals(11, lines.size(), lines.toString());
        assertEquals(1, lines.stream().filter(s -> s.equals("Child:triggered")).count());
        assertEquals("Child:triggered", lines.getLast());
        assertTrue(lines.indexOf("------ triggering calculation ------") < lines.indexOf("Child:triggered"));
        assertEquals(4, lines.stream().filter(s -> s.contains("event received:") || s.contains("conditional propagate:")).count());
    }
    @Test void injectedDispatcherUsesThreeNewEventCycles() {
        var lines = AnnotatedNodeExamplesTest.run("runtime.context.CallBackExample");
        assertEquals(8, lines.size(), lines.toString());
        assertEquals("MyCallbackNode::processString - 20,45,89", lines.getFirst());
        assertEquals("IntegerHandler::triggered", lines.get(1));
        for (int i = 0; i < 3; i++) {
            int value = new int[]{20,45,89}[i];
            assertEquals(List.of("IntegerHandler::processInteger - " + value, "MyCallbackNode::processInteger - " + value).stream().sorted().toList(),
                    lines.subList(2 + i * 2, 4 + i * 2).stream().sorted().toList());
        }
    }
    @Test void clockStrategyControlsTheTwoSyntheticTimes() {
        var lines = AnnotatedNodeExamplesTest.run("runtime.clock.ClockExample");
        assertEquals(3, lines.size());
        assertTrue(lines.getFirst().matches("time [0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}"));
        var formatter = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(java.time.ZoneOffset.UTC);
        assertEquals("time " + formatter.format(java.time.Instant.ofEpochMilli(1_000_000_000)), lines.get(1));
        assertEquals("time " + formatter.format(java.time.Instant.ofEpochMilli(1_801_000_000_000L)), lines.get(2));
    }
    @Test void publishOverrideWaitsForSignal() { checkLists("TriggerPublishOverrideSample", 8, List.of("[A, B, C, D]", "[E, F, G, H]")); }
    @Test void publishAddsThreeRepetitions() { checkLists("TriggerPublishSample", 6, List.of("[A]", "[A, B]", "[A, B, C]", "[A, B, C, D]", "[B, C, D, E]", "[C, D, E, F]", "[C, D, E, F]", "[C, D, E, F]", "[C, D, E, F]")); }
    @Test void resetClearsThePreviousList() { checkLists("TriggerResetSample", 6, List.of("[A]", "[A, B]", "[A, B, C]", "[A, B, C, D]", "[]", "[E]", "[E, F]")); }
    @Test void updateSamplesLatestValueOnlyAtSignal() { checkLists("TriggerUpdateSample", 6, List.of("[C]", "[C, F]")); }
    private void checkLists(String name, int inputs, List<String> expected) {
        var lines = AnnotatedNodeExamplesTest.run("trigger." + name);
        assertEquals(inputs, lines.stream().filter(s -> s.startsWith("node triggered ->")).count());
        assertEquals(expected, lines.stream().filter(s -> s.startsWith("last 4 elements:")).map(s -> s.substring("last 4 elements:".length())).toList());
    }
}
