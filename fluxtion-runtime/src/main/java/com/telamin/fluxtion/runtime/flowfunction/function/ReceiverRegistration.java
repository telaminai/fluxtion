/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.function;

import com.telamin.fluxtion.runtime.context.buildtime.GeneratorNodeCollection;
import com.telamin.fluxtion.runtime.partition.LambdaReflection.MethodReferenceReflection;

/**
 * Registers the receiver of a bound method reference as a node of the graph being built.
 *
 * <p>The graph keeps one node per equal value. A receiver that equals a node already in the graph, but is a
 * different instance, does not become a node itself: the graph's node is registered, and the builder binds the
 * method reference to that node, as it does a plain field holding an equal object.
 *
 * <p>A capturing lambda has no receiver: its captured values are its own and it calls them itself, so an equal
 * value already in the graph changes nothing. It is not refused here.
 */
final class ReceiverRegistration {

    private ReceiverRegistration() {
    }

    /**
     * @param methodReference a bound method reference
     * @return the registered receiver: the method reference's own receiver, or the equal node already in the graph
     */
    static Object register(MethodReferenceReflection methodReference) {
        Object receiver = methodReference.captured()[0];
        return GeneratorNodeCollection.service().addOrReuse(receiver);
    }

    /** Registers the receiver if the method reference is bound to one; does nothing otherwise. */
    static void registerIfBound(MethodReferenceReflection methodReference) {
        if (methodReference.captured().length > 0 && !methodReference.isDefaultConstructor()
                && !isLambda(methodReference)) {
            register(methodReference);
        }
    }

    /** True if the function is a lambda expression, whose body the compiler puts in a synthetic method. */
    static boolean isLambda(MethodReferenceReflection function) {
        if (function.serialized().getImplMethodName().startsWith("lambda$")) {
            return true;
        }
        try {
            return function.method().isSynthetic();
        } catch (RuntimeException e) {
            return false;
        }
    }
}
