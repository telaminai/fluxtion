/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.builder.flowfunction;

import com.telamin.fluxtion.runtime.callback.CallbackImpl;
import com.telamin.fluxtion.runtime.flowfunction.TriggeredFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.AuditLogFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.FlatMapArrayFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.FlatMapFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.FlatMapIteratorFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.MergeFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.MergeMapFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.MergeMapToNodeFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.NodePropertyToFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.NodeToFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.function.PeekFlowFunction;
import com.telamin.fluxtion.runtime.flowfunction.groupby.MultiJoin;
import com.telamin.fluxtion.runtime.node.DefaultEventHandlerNode;
import com.telamin.fluxtion.runtime.node.NamedFeedEventHandlerNode;

import java.util.HashMap;
import java.util.Map;

/**
 * Refuses, when the graph is built, a trigger set on a step that would ignore it. Several runtime steps implement
 * the trigger setters as empty methods, so a trigger set on them used to be dropped silently. The check looks at the
 * class that declares the setter, so a subclass that inherits the empty setters is refused and a subclass that
 * overrides them with a working implementation is accepted.
 */
final class TriggerSupport {

    static final String UPDATE = "updateTrigger";
    static final String PUBLISH = "publishTrigger";
    static final String PUBLISH_OVERRIDE = "publishTriggerOverride";
    static final String RESET = "resetTrigger";

    /** Runtime classes whose trigger setters do nothing, and the DSL step that creates them. */
    private static final Map<Class<?>, String> IGNORES_TRIGGERS = new HashMap<>();

    static {
        IGNORES_TRIGGERS.put(MergeFlowFunction.class, "merge");
        IGNORES_TRIGGERS.put(MergeMapFlowFunction.class, "merge and map");
        IGNORES_TRIGGERS.put(MergeMapToNodeFlowFunction.class, "merge and map");
        IGNORES_TRIGGERS.put(FlatMapFlowFunction.class, "flatMap");
        IGNORES_TRIGGERS.put(FlatMapIteratorFlowFunction.class, "flatMapFromIterator");
        IGNORES_TRIGGERS.put(FlatMapArrayFlowFunction.class, "flatMapFromArray");
        IGNORES_TRIGGERS.put(NodeToFlowFunction.class, "subscribeToNode");
        IGNORES_TRIGGERS.put(NodePropertyToFlowFunction.class, "subscribeToNodeProperty");
        IGNORES_TRIGGERS.put(MultiJoin.class, "multiJoin");
        IGNORES_TRIGGERS.put(DefaultEventHandlerNode.class, "subscribe");
        IGNORES_TRIGGERS.put(NamedFeedEventHandlerNode.class, "subscribeToFeed");
        IGNORES_TRIGGERS.put(CallbackImpl.class, "callback");
    }

    private TriggerSupport() {
    }

    /**
     * @param node    the step the trigger is set on
     * @param trigger the builder method, one of {@code updateTrigger}, {@code publishTrigger},
     *                {@code publishTriggerOverride} or {@code resetTrigger}
     * @return the node as a {@link TriggeredFlowFunction}
     * @throws IllegalArgumentException if the step would ignore the trigger
     */
    static TriggeredFlowFunction<?> requireHonoured(Object node, String trigger) {
        if (!(node instanceof TriggeredFlowFunction)) {
            throw new IllegalArgumentException(trigger + " is not supported on " + node.getClass().getName()
                                               + ", which does not accept triggers; " + fix(trigger));
        }
        Class<?> declaringClass;
        try {
            declaringClass = node.getClass().getMethod(setterName(trigger), Object.class).getDeclaringClass();
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException("no setter for " + trigger + " on " + node.getClass().getName(), e);
        }
        String step = IGNORES_TRIGGERS.get(declaringClass);
        if (step != null) {
            throw new IllegalArgumentException(trigger + " is not supported on " + step + " ("
                                               + node.getClass().getSimpleName() + "), which ignores it; "
                                               + fix(trigger));
        }
        // a tap honours a publish trigger, which runs its call again and passes the value on; it ignores the others
        if (node instanceof PeekFlowFunction && !PUBLISH.equals(trigger)) {
            throw new IllegalArgumentException(trigger + " is not supported on peek ("
                                               + node.getClass().getSimpleName() + "), which ignores it; "
                                               + fix(trigger));
        }
        if (node instanceof AuditLogFlowFunction && !PUBLISH.equals(trigger)) {
            throw new IllegalArgumentException(trigger + " is not supported on auditLog ("
                                               + node.getClass().getSimpleName() + "), which ignores it; "
                                               + fix(trigger));
        }
        return (TriggeredFlowFunction<?>) node;
    }

    private static String fix(String trigger) {
        return "apply it to a step that honours it, for example after this one with .map(identity) or "
               + ".aggregate(...), then ." + trigger + "(...)";
    }

    private static String setterName(String trigger) {
        switch (trigger) {
            case UPDATE:
                return "setUpdateTriggerNode";
            case PUBLISH:
                return "setPublishTriggerNode";
            case PUBLISH_OVERRIDE:
                return "setPublishTriggerOverrideNode";
            case RESET:
                return "setResetTriggerNode";
            default:
                throw new IllegalArgumentException("unknown trigger " + trigger);
        }
    }
}
