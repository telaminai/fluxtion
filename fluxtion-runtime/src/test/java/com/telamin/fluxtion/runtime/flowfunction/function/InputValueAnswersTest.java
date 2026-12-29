/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.function;

import com.telamin.fluxtion.runtime.callback.CallbackDispatcherImpl;
import com.telamin.fluxtion.runtime.callback.DirtyStateMonitor;
import com.telamin.fluxtion.runtime.flowfunction.DoubleFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.FlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.IntFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.LongFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.BinaryMapFlowFunction.BinaryMapToRefFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.FilterFlowFunction.DoubleFilterFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.FilterFlowFunction.IntFilterFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.FilterFlowFunction.LongFilterFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.MapFlowFunction.MapInt2ToIntFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.MapFlowFunction.MapRef2RefFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.PushFlowFunction.IntPushFlowFunction;
import com.telamin.fluxtion.runtime.node.MutableDataFlowContext;
import com.telamin.fluxtion.runtime.partition.MethodReferenceInfo;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

import static org.junit.Assert.assertEquals;

/**
 * What a flow node answers to "does my input have a value", for every kind of input, before and after the input has
 * delivered to the node: through each constructor, after a second init (a node moved to another processor), for a
 * node that resets at once, for the second input of a two-input node, and, where the input can be read, through
 * whether an update trigger calls the node's function.
 * <ul>
 *     <li>no input: always a value;</li>
 *     <li>a primitive supplier: a value once it delivered, or at once when it is a flow function with a default value;</li>
 *     <li>any other supplier: a value while it supplies one that is not null;</li>
 *     <li>a flow node of the runtime, either way, only while it has a value now as well;</li>
 * </ul>
 * A flow function of a user that is a primitive supplier and something else as well counts as primitive.
 */
public class InputValueAnswersTest {

    private MutableDataFlowContext context;
    private MutableDataFlowContext otherContext;
    private static final List<Object> CALLS = new ArrayList<>();

    @Before
    public void setUp() {
        context = newContext();
        otherContext = newContext();
        CALLS.clear();
    }

    /**
     * One kind of input.
     *
     * @param name        what the input is
     * @param input       makes a fresh input in its state
     * @param undelivered the answer before the input delivered to the node
     * @param delivered   the answer once it delivered
     */
    private static final class Row {
        final String name;
        final Supplier<FlowFunction<?>> input;
        final boolean undelivered;
        final boolean delivered;

        Row(String name, Supplier<FlowFunction<?>> input, boolean undelivered, boolean delivered) {
            this.name = name;
            this.input = input;
            this.undelivered = undelivered;
            this.delivered = delivered;
        }
    }

    private List<Row> rows() {
        List<Row> rows = new ArrayList<>();
        rows.add(new Row("no input", () -> null, true, true));
        // primitive flow functions of a user
        rows.add(new Row("IntFlowFunction", () -> new IntSource(false), false, true));
        rows.add(new Row("IntFlowFunction with a default", () -> new IntSource(true), true, true));
        rows.add(new Row("LongFlowFunction", () -> new LongSource(false), false, true));
        rows.add(new Row("LongFlowFunction with a default", () -> new LongSource(true), true, true));
        rows.add(new Row("DoubleFlowFunction", () -> new DoubleSource(false), false, true));
        rows.add(new Row("DoubleFlowFunction with a default", () -> new DoubleSource(true), true, true));
        // reference flow functions of a user
        rows.add(new Row("FlowFunction of null", () -> new Source(null), false, false));
        rows.add(new Row("FlowFunction of a value", () -> new Source("x"), true, true));
        // a flow function of a user that is of two kinds
        rows.add(new Row("int supplier with a null reference value", IntAndRef::new, false, true));
        rows.add(new Row("int and long supplier", IntAndLong::new, false, true));
        rows.add(new Row("DoubleFlowFunction with a default and a null value", () -> new DoubleAndNull(true), true, true));
        rows.add(new Row("DoubleFlowFunction without a default and a null value", () -> new DoubleAndNull(false), false, true));
        // flow functions of the runtime
        rows.add(new Row("map, never run", () -> refMap(null), false, false));
        rows.add(new Row("map, computed a value", () -> refMap("x"), true, true));
        rows.add(new Row("int map, not asked", () -> intMap(Step.NOT_ASKED, false), false, true));
        rows.add(new Row("int map, asked before its input had a value", () -> intMap(Step.ASKED, false), false, false));
        rows.add(new Row("int map, computed", () -> intMap(Step.COMPUTED, false), false, true));
        rows.add(new Row("int map with a default, asked", () -> intMap(Step.ASKED, true), true, true));
        rows.add(new Row("int filter, nothing passed", () -> intFilter(false), false, false));
        rows.add(new Row("int filter, a value passed", () -> intFilter(true), false, true));
        rows.add(new Row("long filter, nothing passed", () -> longFilter(false), false, false));
        rows.add(new Row("long filter, a value passed", () -> longFilter(true), false, true));
        rows.add(new Row("double filter, nothing passed", () -> doubleFilter(false), false, false));
        rows.add(new Row("double filter, a value passed", () -> doubleFilter(true), false, true));
        rows.add(new Row("push of null", () -> new PushFlowFunction<>(new Source(null), InputValueAnswersTest::ignore), false, false));
        rows.add(new Row("push of a value", () -> new PushFlowFunction<>(new Source("x"), InputValueAnswersTest::ignore), true, true));
        rows.add(new Row("push of an int input that has not delivered to it", () -> refPushOfInt(false), false, false));
        rows.add(new Row("push of an int input that delivered to it", () -> refPushOfInt(true), true, true));
        rows.add(new Row("int push, its input not delivered", () -> intPush(false), false, false));
        rows.add(new Row("int push, its input delivered", () -> intPush(true), false, true));
        // base flow nodes
        rows.add(new Row("base node of null", () -> new Node(null, true), false, false));
        rows.add(new Row("base node of a value, not computed", () -> new Node("x", false), false, false));
        rows.add(new Row("base node of a value, with a default", () -> new Node("x", true), true, true));
        rows.add(new Row("int base node, not computed", () -> new IntNode(false), false, false));
        rows.add(new Row("int base node, with a default", () -> new IntNode(true), true, true));
        return rows;
    }

    @Test
    public void aNodeBuiltWithItsConstructorAnswersForEveryKindOfInput() {
        for (Row row : rows()) {
            AbstractFlowFunction<Object, Object, ?> node = init(map(row.input.get(), false), context);
            check(row, "before delivery", row.undelivered, node::inputHasValue);
            check(row, "before delivery, asked again", row.undelivered, node::inputHasValue);
            deliver(node);
            check(row, "after delivery", row.delivered, node::inputHasValue);
            check(row, "after delivery, asked again", row.delivered, node::inputHasValue);
        }
    }

    @Test
    public void aNodeBuiltWithTheClosedWorldConstructorAnswersTheSame() {
        for (Row row : rows()) {
            AbstractFlowFunction<Object, Object, ?> node = init(map(row.input.get(), true), context);
            check(row, "before delivery", row.undelivered, node::inputHasValue);
            deliver(node);
            check(row, "after delivery", row.delivered, node::inputHasValue);
        }
    }

    @Test
    public void aNodeInitialisedAgainInAnotherProcessorAnswersTheSame() {
        for (Row row : rows()) {
            AbstractFlowFunction<Object, Object, ?> node = init(map(row.input.get(), false), context);
            init(node, otherContext);
            check(row, "before delivery", row.undelivered, node::inputHasValue);
            deliver(node);
            init(node, context);
            check(row, "after delivery", row.delivered, node::inputHasValue);
        }
    }

    @Test
    public void aNodeAskedBeforeItsFirstInitAnswersAsADeliveredInput() {
        for (Row row : rows()) {
            AbstractFlowFunction<Object, Object, ?> node = map(row.input.get(), false);
            check(row, "before init", row.delivered, node::inputHasValue);
            init(node, context);
            check(row, "after init", row.undelivered, node::inputHasValue);
        }
    }

    @Test
    public void aNodeThatResetsAtOnceCountsAPrimitiveInputAsDelivered() {
        for (Row row : rows()) {
            AbstractFlowFunction<Object, Object, ?> node = init(immediateResetMap(row.input.get()), context);
            check(row, "before delivery", row.delivered, node::inputHasValue);
            deliver(node);
            check(row, "after delivery", row.delivered, node::inputHasValue);
        }
    }

    @Test
    public void theSecondInputOfATwoInputNodeAnswersTheSame() {
        for (Row row : rows()) {
            FlowFunction<?> input = row.input.get();
            BinaryMapToRefFlowFunction<Object, Object, Object, FlowFunction<Object>, FlowFunction<Object>> node =
                    binary(input);
            if (input != null) {
                // a two-input node reads whether each input has a default value when it initialises
                init(node, context);
                check(row, "before delivery", row.undelivered, node::input2HasValue);
                node.input2Updated(input);
                check(row, "after delivery", row.delivered, node::input2HasValue);
            } else {
                check(row, "not initialised", row.delivered, node::input2HasValue);
            }
            check(row, "first input", true, node::inputHasValue);
        }
    }

    @Test
    public void anUpdateTriggerCallsTheFunctionOnlyWhenTheInputHasAValue() {
        for (Row row : rows()) {
            if (row.input.get() == null) {
                continue; // a map reads its input
            }
            CALLS.clear();
            AbstractFlowFunction<Object, Object, ?> node = init(map(row.input.get(), false), context);
            node.updateTriggerNodeUpdated(null);
            ((MapFlowFunction<?, ?, ?>) node).map();
            assertEquals(row.name + ": called before delivery", row.undelivered, !CALLS.isEmpty());
            CALLS.clear();
            deliver(node);
            ((MapFlowFunction<?, ?, ?>) node).map();
            node.updateTriggerNodeUpdated(null);
            ((MapFlowFunction<?, ?, ?>) node).map();
            assertEquals(row.name + ": called after delivery", row.delivered, !CALLS.isEmpty());
        }
    }

    // --- checks and hosts

    private static void check(Row row, String when, boolean expected, BooleanSupplier answer) {
        assertEquals(row.name + ", " + when, expected, answer.getAsBoolean());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void deliver(AbstractFlowFunction node) {
        node.inputUpdated(node.getInputEventStream());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static AbstractFlowFunction<Object, Object, ?> map(FlowFunction input, boolean closedWorld) {
        return closedWorld
                ? new MapRef2RefFlowFunction<>(input, InputValueAnswersTest::record,
                new MethodReferenceInfo("record", false, null, false))
                : new MapRef2RefFlowFunction<>(input, InputValueAnswersTest::record);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static AbstractFlowFunction<Object, Object, ?> immediateResetMap(FlowFunction input) {
        return new MapRef2RefFlowFunction<Object, Object, FlowFunction<Object>>(input, InputValueAnswersTest::record) {
            @Override
            protected boolean defersReset() {
                return false;
            }
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BinaryMapToRefFlowFunction<Object, Object, Object, FlowFunction<Object>, FlowFunction<Object>> binary(
            FlowFunction input2) {
        return new BinaryMapToRefFlowFunction<>(new Source("a"), input2, InputValueAnswersTest::pair);
    }

    private <N extends AbstractFlowFunction<?, ?, ?>> N init(N node, MutableDataFlowContext ctx) {
        node.setDataFlowContext(ctx);
        node.setUpdateTriggerNode(new Object());
        node.initialiseEventStream();
        return node;
    }

    private static MutableDataFlowContext newContext() {
        return new MutableDataFlowContext(null, new CallbackDispatcherImpl(), null, new DirtyStateMonitor() {
            @Override
            public boolean isDirty(Object node) {
                return false;
            }

            @Override
            public BooleanSupplier dirtySupplier(Object node) {
                return () -> false;
            }

            @Override
            public void markDirty(Object node) {
            }
        });
    }

    public static Object record(Object in) {
        CALLS.add(in);
        return in;
    }

    public static Object pair(Object a, Object b) {
        return "" + a + b;
    }

    public static void ignore(Object in) {
    }

    public static int plusOne(int in) {
        return in + 1;
    }

    public static Boolean always(int in) {
        return true;
    }

    public static Boolean alwaysLong(long in) {
        return true;
    }

    public static Boolean alwaysDouble(double in) {
        return true;
    }

    public static void ignoreInt(int in) {
    }

    // --- runtime flow functions in a given state

    private enum Step {NOT_ASKED, ASKED, COMPUTED}

    private FlowFunction<?> refMap(String value) {
        Source in = new Source(value);
        MapRef2RefFlowFunction<String, String, Source> map = new MapRef2RefFlowFunction<>(in, String::trim);
        init(map, context);
        if (value != null) {
            map.inputUpdated(in);
            map.updateTriggerNodeUpdated(null);
            map.map();
        }
        return map;
    }

    private FlowFunction<?> intMap(Step step, boolean withDefault) {
        IntSource in = new IntSource(false);
        MapInt2ToIntFlowFunction map = new MapInt2ToIntFlowFunction(in, InputValueAnswersTest::plusOne);
        if (withDefault) {
            map.defaultValue(5);
        }
        init(map, context);
        if (step == Step.ASKED) {
            map.updateTriggerNodeUpdated(null);
            map.map();
        } else if (step == Step.COMPUTED) {
            map.inputUpdated(in);
            map.updateTriggerNodeUpdated(null);
            map.map();
        }
        return map;
    }

    private FlowFunction<?> intFilter(boolean passed) {
        IntSource in = new IntSource(false);
        IntFilterFlowFunction filter = init(new IntFilterFlowFunction(in, InputValueAnswersTest::always), context);
        if (passed) {
            filter.inputUpdated(in);
            filter.updateTriggerNodeUpdated(null);
            filter.filter();
        }
        return filter;
    }

    private FlowFunction<?> longFilter(boolean passed) {
        LongSource in = new LongSource(false);
        LongFilterFlowFunction filter = init(new LongFilterFlowFunction(in, InputValueAnswersTest::alwaysLong), context);
        if (passed) {
            filter.inputUpdated(in);
            filter.updateTriggerNodeUpdated(null);
            filter.filter();
        }
        return filter;
    }

    private FlowFunction<?> doubleFilter(boolean passed) {
        DoubleSource in = new DoubleSource(false);
        DoubleFilterFlowFunction filter = init(new DoubleFilterFlowFunction(in, InputValueAnswersTest::alwaysDouble), context);
        if (passed) {
            filter.inputUpdated(in);
            filter.updateTriggerNodeUpdated(null);
            filter.filter();
        }
        return filter;
    }

    /** A value that is not null, from an input that has no value yet for the push. */
    private FlowFunction<?> refPushOfInt(boolean delivered) {
        IntSource in = new IntSource(false);
        PushFlowFunction<Integer, IntSource> push = init(new PushFlowFunction<>(in, InputValueAnswersTest::ignore), context);
        if (delivered) {
            push.inputUpdated(in);
        }
        return push;
    }

    private FlowFunction<?> intPush(boolean delivered) {
        IntSource in = new IntSource(false);
        IntPushFlowFunction push = init(new IntPushFlowFunction(in, InputValueAnswersTest::ignoreInt), context);
        if (delivered) {
            push.inputUpdated(in);
        }
        return push;
    }

    // --- inputs written by a user

    private abstract static class Flow<T> implements FlowFunction<T> {
        @Override
        public void parallel() {
        }

        @Override
        public boolean parallelCandidate() {
            return false;
        }
    }

    static final class Source extends Flow<String> {
        private final String value;

        Source(String value) {
            this.value = value;
        }

        @Override
        public String get() {
            return value;
        }
    }

    static final class IntSource extends Flow<Integer> implements IntFlowFunction {
        private final boolean withDefault;

        IntSource(boolean withDefault) {
            this.withDefault = withDefault;
        }

        @Override
        public boolean hasDefaultValue() {
            return withDefault;
        }

        @Override
        public int getAsInt() {
            return 3;
        }

        @Override
        public Integer get() {
            return 3;
        }

        @Override
        public boolean hasChanged() {
            return true;
        }
    }

    static final class LongSource extends Flow<Long> implements LongFlowFunction {
        private final boolean withDefault;

        LongSource(boolean withDefault) {
            this.withDefault = withDefault;
        }

        @Override
        public boolean hasDefaultValue() {
            return withDefault;
        }

        @Override
        public long getAsLong() {
            return 3L;
        }

        @Override
        public Long get() {
            return 3L;
        }

        @Override
        public boolean hasChanged() {
            return true;
        }
    }

    static final class DoubleSource extends Flow<Double> implements DoubleFlowFunction {
        private final boolean withDefault;

        DoubleSource(boolean withDefault) {
            this.withDefault = withDefault;
        }

        @Override
        public boolean hasDefaultValue() {
            return withDefault;
        }

        @Override
        public double getAsDouble() {
            return 3.0;
        }

        @Override
        public Double get() {
            return 3.0;
        }

        @Override
        public boolean hasChanged() {
            return true;
        }
    }

    /** An int supplier whose reference value is null: counts as primitive. */
    static final class IntAndRef extends Flow<String> implements IntSupplier {
        @Override
        public int getAsInt() {
            return 1;
        }

        @Override
        public String get() {
            return null;
        }
    }

    static final class IntAndLong extends Flow<Integer> implements IntSupplier, LongSupplier {
        @Override
        public Integer get() {
            return 1;
        }

        @Override
        public int getAsInt() {
            return 1;
        }

        @Override
        public long getAsLong() {
            return 1L;
        }
    }

    /** A primitive flow function whose boxed value is null. */
    static final class DoubleAndNull extends Flow<Double> implements DoubleSupplier {
        private final boolean withDefault;

        DoubleAndNull(boolean withDefault) {
            this.withDefault = withDefault;
        }

        @Override
        public boolean hasDefaultValue() {
            return withDefault;
        }

        @Override
        public double getAsDouble() {
            return 0;
        }

        @Override
        public Double get() {
            return null;
        }
    }

    // --- base flow nodes

    static class Node extends BaseFlowNode<String> {
        private final String value;
        private final boolean withDefault;

        Node(String value, boolean withDefault) {
            this.value = value;
            this.withDefault = withDefault;
        }

        @Override
        public boolean hasDefaultValue() {
            return withDefault;
        }

        @Override
        public String get() {
            return value;
        }

        @Override
        protected boolean isStatefulFunction() {
            return false;
        }

        @Override
        protected void resetOperation() {
        }

        @Override
        protected void triggerOperation() {
        }
    }

    static final class IntNode extends BaseFlowNode<Integer> implements IntSupplier {
        private final boolean withDefault;

        IntNode(boolean withDefault) {
            this.withDefault = withDefault;
        }

        @Override
        public boolean hasDefaultValue() {
            return withDefault;
        }

        @Override
        public int getAsInt() {
            return 7;
        }

        @Override
        public Integer get() {
            return 7;
        }

        @Override
        protected boolean isStatefulFunction() {
            return false;
        }

        @Override
        protected void resetOperation() {
        }

        @Override
        protected void triggerOperation() {
        }
    }
}
