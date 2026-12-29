package com.telamin.fluxtion.example.reference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import java.util.List;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;

@org.junit.jupiter.api.Tag("interpreted")
class AnnotatedNodeExamplesTest {
    static List<String> run(String name) {
        return ExampleOutput.capture(() -> {
            try { Class.forName("com.telamin.fluxtion.example.reference." + name)
                    .getMethod("main", String[].class).invoke(null, (Object)new String[0]); }
            catch (ReflectiveOperationException e) { throw new AssertionError(name, e); }
        });
    }
    static Stream<Arguments> exactCases() {
        return Stream.of(
            Arguments.of("bindnode.advanced.BatchSupport", "MyNode event received:test|MyNode::batchPause|MyNode::batchEnd"),
            // AfterEvent runs at init and on accepted event types, not on an unknown Integer.
            Arguments.of("bindnode.callback.AfterEventCallback", "MyNode::init|MyNode::afterEvent|MyNode::handleStringEvent received:TEST|MyNode::afterEvent"),
            // In 1.2.0 the default AfterTrigger also runs when a handler answered false.
            Arguments.of("bindnode.callback.AfterTriggerCallback", "MyNode::init|MyNode::handleStringEvent received:TEST|MyNode::afterTrigger|MyNode::handleStringEvent received:NO_CHANGE|MyNode::afterTrigger"),
            Arguments.of("bindnode.callback.LifecycleCallback", "Initialise|Start|Stop|TearDown"),
            Arguments.of("bindnode.filtering.VariableFiltering", "MyNode-A::handleIntSignal - 22|MyNode-B::handleIntSignal - 45"),
            Arguments.of("bindnode.service.ServiceExportExample", "MyNode::newOrder received:'test-order-1'|MyNode::orderComplete received:'test-order-2'"),
            Arguments.of("bindnode.service.ServiceRegisteredExample", "Cache registered: myCache"),
            Arguments.of("bindnode.subscribe.MultipleEventTypes", "String received:TEST|Int received:16"),
            Arguments.of("bindnode.subscribe.UnknownEventHandling", "received:TEST|Unregistered event type -> java.util.Collections$EmptyList"),
            Arguments.of("bindnode.triggering.PushTrigger", "MyNode::handleStringEvent PUSH - test 1|PushTarget::onTrigger -> myValue:'PUSH - test 1'|MyNode::handleStringEvent ignore me - XXXXX|MyNode::handleStringEvent PUSH - test 2|PushTarget::onTrigger -> myValue:'PUSH - test 2'"),
            Arguments.of("bindnode.triggeroverride.InvertDirtyTrigger", "conditional propagate:true|Child:triggered|conditional propagate:false|NonDirtyChild:triggered"),
            Arguments.of("bindnode.triggeroverride.NoPropagateHandler", "MyNode::handleStringEvent received:test|Child:triggered|MyNode::handleIntEvent received:200"),
            Arguments.of("bindnode.triggeroverride.SingleTriggerOverride", "MyNode::handleStringEvent received:test|MyNode2::handleIntEvent received:200|Child:triggered")
        );
    }
    @ParameterizedTest(name = "{0}") @MethodSource("exactCases")
    void exactOutput(String name, String expected) { assertEquals(List.of(expected.split("\\|")), run(name)); }

    @Test void collectionParentsNotifyBeforeTheirSingleChild() {
        var lines = run("bindnode.advanced.CollectionSupport");
        assertEquals(13, lines.size(), lines.toString());
        assertEquals(List.of("Child::triggered updateCount:2", "Child::triggered updateCount:1", "Child::triggered updateCount:2"),
                lines.stream().filter(s -> s.startsWith("Child:")).toList());
        assertEquals(List.of("MyNode-A::handleIntSignal - 10", "MyNode-A::handleIntSignal - 10", "parentUpdated 'a_1'", "parentUpdated 'a_2'").stream().sorted().toList(),
                lines.subList(0, 4).stream().sorted().toList());
        assertEquals("Child::triggered updateCount:2", lines.get(4));
        assertEquals("Child::triggered updateCount:1", lines.get(7));
        assertEquals("Child::triggered updateCount:2", lines.get(12));
    }
    @Test void forkJoinCompletesAllFiveWorkersBeforeJoin() {
        var all = run("bindnode.advanced.ForkJoinSupport");
        assertEquals(1, all.stream().filter(s -> s.contains("FLX-1048: Parallel execution is not available")).count());
        var lines = all.stream().filter(s -> !s.contains("FLX-1048: Parallel execution is not available")).toList();
        assertEquals(13, lines.size(), lines.toString());
        int join = -1;
        for (int i = 0; i < lines.size(); i++) if (lines.get(i).contains("ResultJoiner:complete")) join = i;
        assertEquals(11, join);
        for (int id = 0; id < 5; id++) {
            String prefix = "ForkedChild[" + id + "]::";
            assertEquals(1, lines.stream().filter(s -> s.contains(prefix + "triggered")).count());
            assertEquals(1, lines.subList(0, join).stream().filter(s -> s.contains(prefix + "complete")).count());
        }
        assertTrue(lines.get(12).matches("duration: [0-9]+ milliseconds")); // no timing threshold
    }
    @Test void literalFiltersAlsoRunTheUnfilteredHandler() {
        var lines = run("bindnode.filtering.StaticFiltering");
        assertEquals(5, lines.size());
        assertEquals(1, lines.stream().filter(s -> s.startsWith("alertSignal [") && s.contains("power failure")).count());
        assertEquals(1, lines.stream().filter(s -> s.startsWith("allClear [") && s.contains("power restored")).count());
        assertEquals(3, lines.stream().filter(s -> s.startsWith("anySignal [")).count());
    }
    @Test void parentTypeIdentifiesBothUpdatesAndSkipsFalse() {
        var lines = run("bindnode.triggering.IdentifyTriggerParent");
        assertEquals(9, lines.size());
        assertEquals(List.of("MyNode event received:test", "MyNode2 event received:test", "1 - myNode updated", "2 - myNode2 updated").stream().sorted().toList(),
                lines.subList(0, 4).stream().sorted().toList());
        assertEquals(List.of("Child:triggered", "MyNode2 conditional propagate:true", "2 - myNode2 updated", "Child:triggered", "MyNode2 conditional propagate:false"), lines.subList(4, 9));
    }
    @Test void parentIdIdentifiesMatchingInstance() {
        var lines = run("bindnode.triggering.IdentifyTriggerParentById");
        assertEquals(15, lines.size(), lines.toString());
        assertEquals(List.of("Parent A updated", "Parent A updated", "Parent B updated", "Parent B updated"),
                lines.stream().filter(s -> s.startsWith("Parent ")).sorted().toList());
        assertEquals(3, lines.stream().filter(s -> s.equals("Child:triggered")).count());
        assertEquals(8, lines.stream().filter(s -> s.contains("event received:")).count());
    }
}
