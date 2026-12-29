/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.builder.callback;

import com.telamin.fluxtion.builder.node.NodeRegistry;
import com.telamin.fluxtion.runtime.annotations.builder.Config;
import com.telamin.fluxtion.runtime.audit.Auditor;
import com.telamin.fluxtion.runtime.callback.CallBackNode;
import com.telamin.fluxtion.runtime.callback.Callback;
import com.telamin.fluxtion.runtime.callback.CallbackImpl;
import com.telamin.fluxtion.runtime.callback.InstanceCallbackEvent;
import com.telamin.fluxtion.runtime.flowfunction.function.MergeFlowFunction;
import org.junit.Before;
import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * A {@link CallBackNode} reaches its dispatcher through the DataFlowContext, which a processor without node
 * registration never delivers. The factory gives a callback that asks for it, the merge's wake callback, a
 * {@link CallbackImpl} instead, which is injected with the dispatcher. Every other callback is created as before.
 */
public class CallbackNodeFactoryRegistrationTest {

    /** The key the merge's wake callback sets, as a literal, so this test reads the contract and not the constant. */
    private static final String KEY = "callback.withoutNodeRegistration";

    private final CallbackNodeFactory factory = new CallbackNodeFactory();

    @Before
    public void callbackEvents() {
        InstanceCallbackEvent.reset();
    }

    @Test
    public void aCallbackThatAsksGetsACallbackImplWhenRegistrationIsOff() {
        Callback<?> callback = factory.createNode(config(true), new Registry(false));
        assertEquals(CallbackImpl.class, callback.getClass());
    }

    @Test
    public void aCallbackThatAsksGetsACallBackNodeWhenRegistrationIsOn() {
        Callback<?> callback = factory.createNode(config(true), new Registry(true));
        assertEquals(CallBackNode.class, callback.getClass());
    }

    @Test
    public void anyOtherCallbackIsCreatedAsBefore() {
        assertEquals(CallBackNode.class, factory.createNode(config(false), new Registry(false)).getClass());
        assertEquals(CallBackNode.class, factory.createNode(config(false), new Registry(true)).getClass());
        assertEquals(CallBackNode.class, factory.createNode(new HashMap<>(), null).getClass());
    }

    @Test
    public void registrationIsOnUnlessARegistrySaysOtherwise() {
        assertTrue(new DefaultRegistry().isNodeRegistrationSupported());
    }

    @Test
    public void theMergeWakeCallbackAsks() throws NoSuchFieldException {
        Config[] configs = MergeFlowFunction.class.getField("wakeCallback").getAnnotationsByType(Config.class);
        assertEquals(1, configs.length);
        assertEquals(KEY, configs[0].key());
        assertEquals("true", configs[0].value());
    }

    private static Map<String, Object> config(boolean asks) {
        Map<String, Object> config = new HashMap<>();
        if (asks) {
            config.put(KEY, "true");
        }
        return config;
    }

    /** A registry that answers whether node registration is on. */
    private static class Registry extends DefaultRegistry {
        private final boolean registration;

        Registry(boolean registration) {
            this.registration = registration;
        }

        public boolean isNodeRegistrationSupported() {
            return registration;
        }
    }

    /** A registry that does not override whether node registration is on. */
    private static class DefaultRegistry implements NodeRegistry {
        @Override
        public <T> T findOrCreateNode(Class<T> clazz, Map<String, Object> config, String variableName) {
            return null;
        }

        @Override
        public <T> T findOrCreatePublicNode(Class<T> clazz, Map<String, Object> config, String variableName) {
            return null;
        }

        @Override
        public <T> T registerNode(T node, String variableName) {
            return node;
        }

        @Override
        public <T> T registerPublicNode(T node, String variableName) {
            return node;
        }

        @Override
        public <T extends Auditor> T registerAuditor(T node, String auditorName) {
            return node;
        }
    }
}
