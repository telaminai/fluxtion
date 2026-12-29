/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.builder.flowfunction;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.builder.generation.context.GenerationContextHolder;
import com.telamin.fluxtion.runtime.callback.CallbackImpl;
import com.telamin.fluxtion.runtime.event.Signal;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.IntFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.TriggeredFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.MergeFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Aggregates;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * A trigger set on a step that ignores it is refused when the graph is built, with a message that names the
 * trigger, the step and the fix. The refused steps are those whose trigger setters do nothing (merge, flat map,
 * subscribe, subscribeToFeed, subscribeToNode, subscribeToNodeProperty, multiJoin, merge and map, callback), reached
 * through every builder kind that can produce them, and peek and auditLog for every trigger.
 * Steps that honour triggers, including a user step that overrides the setters, are accepted as before.
 */
public class UnsupportedTriggerRefusedTest {

    private static final List<String> TRIGGERS = Arrays.asList(
            TriggerSupport.UPDATE, TriggerSupport.PUBLISH, TriggerSupport.PUBLISH_OVERRIDE, TriggerSupport.RESET);

    public static class Target {
        private String value;

        public String getValue() {
            return value;
        }

        public void setValue(String value) {
            this.value = value;
        }

        public void setBoth(String value, Integer count) {
            this.value = value + count;
        }
    }

    public static class Holder {
        public String getName() {
            return "holder";
        }
    }

    public static String tag(String in) {
        return in;
    }

    public static List<String> split(String in) {
        return Arrays.asList(in.split(","));
    }

    public static String[] splitArray(String in) {
        return in.split(",");
    }

    public static java.util.Iterator<String> splitIterator(String in) {
        return split(in).iterator();
    }

    public static int length(String in) {
        return in.length();
    }

    public static void consume(Object in) {
    }

    /** A user step that inherits merge but implements the triggers itself. */
    public static class UserMerge<T> extends MergeFlowFunction<T, FlowFunction<T>, FlowFunction<T>> {
        Object reset;
        Object update;
        Object publish;
        Object publishOverride;

        public UserMerge(FlowFunction<T> a, FlowFunction<T> b) {
            super(a, b);
        }

        @Override public void setResetTriggerNode(Object resetTriggerNode) { reset = resetTriggerNode; }
        @Override public void setUpdateTriggerNode(Object updateTriggerNode) { update = updateTriggerNode; }
        @Override public void setPublishTriggerNode(Object publishTriggerNode) { publish = publishTriggerNode; }
        @Override public void setPublishTriggerOverrideNode(Object node) { publishOverride = node; }
    }

    /** An int step that is not a triggered flow function at all. */
    static final class PlainIntSource implements IntFlowFunction {
        @Override public int getAsInt() { return 0; }
        @Override public Integer get() { return 0; }
        @Override public boolean hasChanged() { return false; }
        @Override public void parallel() { }
        @Override public boolean parallelCandidate() { return false; }
    }

    @Before
    @After
    public void clearContext() {
        GenerationContextHolder.clearInlineContext();
    }

    private static Object trigger() {
        return DataFlowBuilder.subscribe(Signal.class, "t");
    }

    private static void apply(AbstractFlowBuilder<?, ?> builder, String trigger, boolean varargs) {
        Object[] two = {trigger(), trigger()};
        switch (trigger) {
            case TriggerSupport.UPDATE:
                if (varargs) builder.updateTrigger(two); else builder.updateTrigger(trigger());
                break;
            case TriggerSupport.PUBLISH:
                if (varargs) builder.publishTrigger(two); else builder.publishTrigger(trigger());
                break;
            case TriggerSupport.PUBLISH_OVERRIDE:
                if (varargs) builder.publishTriggerOverride(two); else builder.publishTriggerOverride(trigger());
                break;
            default:
                if (varargs) builder.resetTrigger(two); else builder.resetTrigger(trigger());
        }
    }

    private static void applyInt(IntFlowBuilder builder, String trigger) {
        switch (trigger) {
            case TriggerSupport.UPDATE: builder.updateTrigger(trigger()); break;
            case TriggerSupport.PUBLISH: builder.publishTrigger(trigger()); break;
            case TriggerSupport.PUBLISH_OVERRIDE: builder.publishTriggerOverride(trigger()); break;
            default: builder.resetTrigger(trigger());
        }
    }

    private static void applyLong(LongFlowBuilder builder, String trigger) {
        switch (trigger) {
            case TriggerSupport.UPDATE: builder.updateTrigger(trigger()); break;
            case TriggerSupport.PUBLISH: builder.publishTrigger(trigger()); break;
            case TriggerSupport.PUBLISH_OVERRIDE: builder.publishTriggerOverride(trigger()); break;
            default: builder.resetTrigger(trigger());
        }
    }

    private static void applyDouble(DoubleFlowBuilder builder, String trigger) {
        switch (trigger) {
            case TriggerSupport.UPDATE: builder.updateTrigger(trigger()); break;
            case TriggerSupport.PUBLISH: builder.publishTrigger(trigger()); break;
            case TriggerSupport.PUBLISH_OVERRIDE: builder.publishTriggerOverride(trigger()); break;
            default: builder.resetTrigger(trigger());
        }
    }

    /** null if refused with a message naming the trigger and the step; otherwise what went wrong. */
    private static String refused(String what, String trigger, String step, Runnable build) {
        clearInline();
        try {
            build.run();
            return what + " " + trigger + ": accepted";
        } catch (IllegalArgumentException e) {
            String message = e.getMessage();
            if (message.startsWith(trigger + " is not supported on") && message.contains(step)
                && message.contains(".map(identity)")) {
                return null;
            }
            return what + " " + trigger + ": refused with \"" + message + "\"";
        } finally {
            clearInline();
        }
    }

    private static String accepted(String what, String trigger, Runnable build) {
        clearInline();
        try {
            build.run();
            return null;
        } catch (RuntimeException e) {
            return what + " " + trigger + ": refused with " + e;
        } finally {
            clearInline();
        }
    }

    private static void clearInline() {
        GenerationContextHolder.clearInlineContext();
    }

    private static void assertNone(List<String> failures, int cases) {
        if (!failures.isEmpty()) {
            Assert.fail(failures.size() + " of " + cases + " cases failed:\n  " + String.join("\n  ", failures));
        }
    }

    /** Builders whose step ignores every trigger, with the step name the message must give. */
    private static Map<String, Supplier<AbstractFlowBuilder<?, ?>>> objectSteps() {
        Map<String, Supplier<AbstractFlowBuilder<?, ?>>> steps = new LinkedHashMap<>();
        steps.put("merge|merge", () -> DataFlowBuilder.subscribe(String.class)
                .merge(DataFlowBuilder.subscribe(String.class)));
        steps.put("merge varargs|merge", () -> DataFlowBuilder.subscribe(String.class)
                .merge(DataFlowBuilder.subscribe(String.class), DataFlowBuilder.subscribe(String.class)));
        steps.put("FlowBuilderBase merge|merge", () -> new FlowBuilderBase<>(DataFlowBuilder.subscribe(String.class).eventStream)
                .merge(new FlowBuilderBase<>(DataFlowBuilder.subscribe(String.class).eventStream)));
        steps.put("merge and map|merge and map", () -> MergeAndMapFlowBuilder.merge(Target::new,
                MergeAndMapFlowBuilder.requiredMergeInput(DataFlowBuilder.subscribe(String.class), Target::setValue)));
        steps.put("merge and map to node|merge and map", () -> MergeAndMapFlowBuilder.mergeToNode(new Target(),
                MergeAndMapFlowBuilder.requiredMergeInput(DataFlowBuilder.subscribe(String.class), Target::setValue)));
        steps.put("flatMap|flatMap", () -> DataFlowBuilder.subscribe(String.class)
                .flatMap(UnsupportedTriggerRefusedTest::split));
        steps.put("flatMap marker|flatMap", () -> DataFlowBuilder.subscribe(String.class)
                .flatMap(UnsupportedTriggerRefusedTest::split, "done"));
        steps.put("flatMapFromIterator|flatMapFromIterator", () -> DataFlowBuilder.subscribe(String.class)
                .flatMapFromIterator(UnsupportedTriggerRefusedTest::splitIterator));
        steps.put("flatMapFromArray|flatMapFromArray", () -> DataFlowBuilder.subscribe(String.class)
                .flatMapFromArray(UnsupportedTriggerRefusedTest::splitArray));
        steps.put("subscribeToNode|subscribeToNode", () -> DataFlowBuilder.subscribeToNode(new Holder()));
        steps.put("subscribeToNodeProperty|subscribeToNodeProperty", () -> DataFlowBuilder
                .subscribeToNodeProperty(new Holder()::getName));
        steps.put("subscribe|subscribe", () -> DataFlowBuilder.subscribe(String.class));
        steps.put("subscribe filtered|subscribe", () -> DataFlowBuilder.subscribe(Signal.class, "x"));
        steps.put("subscribe int filter|subscribe", () -> DataFlowBuilder.subscribe(Signal.class, 1));
        steps.put("subscribeToSignal|subscribe", () -> DataFlowBuilder.subscribeToSignal("x"));
        steps.put("subscribeToFeed|subscribeToFeed", () -> DataFlowBuilder.subscribeToFeed("feed"));
        steps.put("subscribeToFeed topic|subscribeToFeed", () -> DataFlowBuilder.subscribeToFeed("feed", "topic"));
        // console returns the builder of the step it taps, so a trigger after it lands on that step
        steps.put("console after subscribe|subscribe", () -> DataFlowBuilder.subscribe(String.class).console("{}"));
        steps.put("callback|callback", () -> new FlowBuilder<>(new CallbackImpl<>(1)));
        steps.put("multiJoin|multiJoin", () -> MultiJoinBuilder.builder(String.class, Target::new).dataFlow());
        return steps;
    }

    @Test
    public void everyTriggerOnAStepThatIgnoresItIsRefused() {
        List<String> failures = new ArrayList<>();
        int cases = 0;
        for (Map.Entry<String, Supplier<AbstractFlowBuilder<?, ?>>> step : objectSteps().entrySet()) {
            String[] nameAndStep = step.getKey().split("\\|");
            for (String trigger : TRIGGERS) {
                for (boolean varargs : new boolean[]{false, true}) {
                    cases++;
                    String what = nameAndStep[0] + (varargs ? " (varargs)" : "");
                    String failure = refused(what, trigger, nameAndStep[1],
                            () -> apply(step.getValue().get(), trigger, varargs));
                    if (failure != null) {
                        failures.add(failure);
                    }
                }
            }
        }
        assertNone(failures, cases);
    }

    /** The int, long and double builders refused nothing: they skipped a step that is not triggerable. */
    @Test
    public void primitiveBuildersRefuseAStepThatIsNotTriggerable() {
        List<String> failures = new ArrayList<>();
        for (String trigger : TRIGGERS) {
            String failure = refused("int builder over a plain int source", trigger, PlainIntSource.class.getName(),
                    () -> applyInt(new IntFlowBuilder(new PlainIntSource()), trigger));
            if (failure != null) {
                failures.add(failure);
            }
        }
        assertNone(failures, TRIGGERS.size());
    }

    /**
     * peek and auditLog refuse the triggers they ignore: update, publish-override and reset. They take a publish
     * trigger, see {@link #peekAndAuditLogTakeAPublishTrigger}.
     */
    @Test
    public void peekAndAuditLogRefuseTheTriggersTheyIgnore() {
        Map<String, Runnable> builds = new LinkedHashMap<>();
        List<String> failures = new ArrayList<>();
        int cases = 0;
        for (String trigger : TRIGGERS) {
            if ("publishTrigger".equals(trigger)) {
                continue;
            }
            builds.clear();
            builds.put("peek|peek", () -> apply(DataFlowBuilder.subscribe(String.class)
                    .peek(UnsupportedTriggerRefusedTest::consume), trigger, false));
            builds.put("peek varargs|peek", () -> apply(DataFlowBuilder.subscribe(String.class)
                    .peek(UnsupportedTriggerRefusedTest::consume), trigger, true));
            builds.put("auditLog|auditLog", () -> apply(DataFlowBuilder.subscribe(String.class)
                    .auditLog((log, s) -> log.info("s", s)), trigger, false));
            builds.put("int peek|peek", () -> applyInt(DataFlowBuilder.subscribe(String.class)
                    .mapToInt(UnsupportedTriggerRefusedTest::length).peek(UnsupportedTriggerRefusedTest::consume), trigger));
            builds.put("long peek|peek", () -> applyLong(DataFlowBuilder.subscribe(String.class)
                    .mapToInt(UnsupportedTriggerRefusedTest::length).mapToLong(i -> i)
                    .peek(UnsupportedTriggerRefusedTest::consume), trigger));
            builds.put("double peek|peek", () -> applyDouble(DataFlowBuilder.subscribe(String.class)
                    .mapToInt(UnsupportedTriggerRefusedTest::length).mapToDouble(i -> i)
                    .peek(UnsupportedTriggerRefusedTest::consume), trigger));
            for (Map.Entry<String, Runnable> build : builds.entrySet()) {
                cases++;
                String[] nameAndStep = build.getKey().split("\\|");
                String failure = refused(nameAndStep[0], trigger, nameAndStep[1], build.getValue());
                if (failure != null) {
                    failures.add(failure);
                }
            }
        }
        assertNone(failures, cases);
    }

    /** A publish trigger on a tap builds, object and primitive. */
    @Test
    public void peekAndAuditLogTakeAPublishTrigger() {
        apply(DataFlowBuilder.subscribe(String.class).peek(UnsupportedTriggerRefusedTest::consume), "publishTrigger", false);
        apply(DataFlowBuilder.subscribe(String.class).peek(UnsupportedTriggerRefusedTest::consume), "publishTrigger", true);
        apply(DataFlowBuilder.subscribe(String.class).auditLog((log, s) -> log.info("s", s)), "publishTrigger", false);
        applyInt(DataFlowBuilder.subscribe(String.class).mapToInt(UnsupportedTriggerRefusedTest::length)
                .peek(UnsupportedTriggerRefusedTest::consume), "publishTrigger");
        applyLong(DataFlowBuilder.subscribe(String.class).mapToInt(UnsupportedTriggerRefusedTest::length)
                .mapToLong(i -> i).peek(UnsupportedTriggerRefusedTest::consume), "publishTrigger");
        applyDouble(DataFlowBuilder.subscribe(String.class).mapToInt(UnsupportedTriggerRefusedTest::length)
                .mapToDouble(i -> i).peek(UnsupportedTriggerRefusedTest::consume), "publishTrigger");
    }

    // ---------------------------------------------------------------------------------------------
    // Guards: accepted before and after
    // ---------------------------------------------------------------------------------------------

    @Test
    public void stepsThatHonourTriggersAreAccepted() {
        Map<String, Function<String, Runnable>> builds = new LinkedHashMap<>();
        builds.put("map", t -> () -> apply(DataFlowBuilder.subscribe(String.class)
                .map(UnsupportedTriggerRefusedTest::tag), t, false));
        builds.put("map varargs", t -> () -> apply(DataFlowBuilder.subscribe(String.class)
                .map(UnsupportedTriggerRefusedTest::tag), t, true));
        builds.put("filter", t -> () -> apply(DataFlowBuilder.subscribe(String.class)
                .filter(s -> !s.isEmpty()), t, false));
        builds.put("aggregate", t -> () -> apply(DataFlowBuilder.subscribe(String.class)
                .aggregate(Aggregates.countFactory()), t, false));
        builds.put("sliding window", t -> () -> apply(DataFlowBuilder.subscribe(String.class)
                .slidingAggregate(Aggregates.countFactory(), 100, 3), t, false));
        builds.put("merge then map", t -> () -> apply(DataFlowBuilder.subscribe(String.class)
                .merge(DataFlowBuilder.subscribe(String.class)).map(UnsupportedTriggerRefusedTest::tag), t, false));
        builds.put("multi-argument push", t -> () -> apply(DataFlowBuilder.push(new Target()::setBoth,
                DataFlowBuilder.subscribe(String.class), DataFlowBuilder.subscribe(Integer.class)), t, false));
        // the typed feed subscriptions end with a map of the feed data
        builds.put("subscribeToFeed typed", t -> () -> apply(DataFlowBuilder.subscribeToFeed("feed", String.class),
                t, false));
        builds.put("subscribeToFeed topic typed", t -> () -> apply(DataFlowBuilder
                .subscribeToFeed("feed", "topic", String.class), t, false));
        builds.put("console after map", t -> () -> apply(DataFlowBuilder.subscribe(String.class)
                .map(UnsupportedTriggerRefusedTest::tag).console("{}"), t, false));
        builds.put("groupBy", t -> () -> apply(DataFlowBuilder.subscribe(String.class)
                .groupBy(UnsupportedTriggerRefusedTest::tag), t, false));
        builds.put("int map", t -> () -> applyInt(DataFlowBuilder.subscribe(String.class)
                .mapToInt(UnsupportedTriggerRefusedTest::length), t));
        builds.put("user step overriding the setters", t -> () -> apply(new FlowBuilder<>(new UserMerge<>(
                DataFlowBuilder.subscribe(String.class).eventStream,
                DataFlowBuilder.subscribe(String.class).eventStream)), t, false));
        List<String> failures = new ArrayList<>();
        for (String trigger : TRIGGERS) {
            for (Map.Entry<String, Function<String, Runnable>> build : builds.entrySet()) {
                String failure = accepted(build.getKey(), trigger, build.getValue().apply(trigger));
                if (failure != null) {
                    failures.add(failure);
                }
            }
        }
        assertNone(failures, TRIGGERS.size() * builds.size());
    }

    /** The user step's own setters receive the trigger. */
    @Test
    public void aUserStepOverridingTheSettersReceivesTheTrigger() {
        UserMerge<String> merge = new UserMerge<>(DataFlowBuilder.subscribe(String.class).eventStream,
                DataFlowBuilder.subscribe(String.class).eventStream);
        new FlowBuilder<>(merge).resetTrigger(trigger()).publishTrigger(trigger());
        Assert.assertNotNull(merge.reset);
        Assert.assertNotNull(merge.publish);
    }
}
