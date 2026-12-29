/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.builder.callback;

import com.telamin.fluxtion.builder.node.NodeFactory;
import com.telamin.fluxtion.builder.node.NodeRegistry;
import com.telamin.fluxtion.runtime.callback.CallBackNode;
import com.telamin.fluxtion.runtime.callback.Callback;
import com.telamin.fluxtion.runtime.callback.CallbackImpl;
import com.telamin.fluxtion.runtime.callback.ChildCallback;

import java.util.Map;
import java.util.concurrent.atomic.LongAdder;

/**
 * Creates the {@link Callback} injected into a node: a {@link CallBackNode}, or a {@link CallbackImpl} once the
 * callback event classes are used up. A callback whose field sets the config key
 * {@link ChildCallback#WITHOUT_NODE_REGISTRATION} to "true" is a {@link CallbackImpl} when the processor is built
 * without node registration: a CallBackNode reaches its dispatcher through the DataFlowContext, which such a
 * processor never delivers, while a CallbackImpl is injected with the dispatcher.
 */
public class CallbackNodeFactory implements NodeFactory<Callback> {
    private static final LongAdder idGenerator = new LongAdder();

    @Override
    public Callback<?> createNode(Map<String, Object> config, NodeRegistry registry) {

        try {
            if (registry != null && !registry.isNodeRegistrationSupported()
                    && config != null && "true".equals(config.get(ChildCallback.WITHOUT_NODE_REGISTRATION))) {
                idGenerator.increment();
                return new CallbackImpl<>(idGenerator.intValue());
            }
            return new CallBackNode<>();
        } catch (Throwable e) {
            idGenerator.increment();
            return new CallbackImpl<>(idGenerator.intValue());
        }

    }
}
