/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.function;

/**
 * Decides once, when a flow node initialises, whether it defers its resets. A flow function of the runtime defers
 * when its {@code defersReset()} says so. A class written elsewhere defers only when it, or one of its own classes
 * above it, overrides {@code defersReset()}: a subclass that only inherits the answer of a runtime class may change
 * its own state in an input callback before the runtime class applies an owed reset, so it keeps the immediate reset.
 */
final class ResetDeferral {

    private static final String RUNTIME_PACKAGE = "com.telamin.fluxtion.runtime.";

    private ResetDeferral() {
    }

    /**
     * @param node     the flow node
     * @param declared what the node's {@code defersReset()} returns
     * @return whether the node defers its resets
     */
    static boolean defers(Object node, boolean declared) {
        if (!declared) {
            return false;
        }
        Class<?> type = node.getClass();
        if (isRuntimeClass(type)) {
            return true;
        }
        Class<?> declaring = declaringClassOfDefersReset(type);
        return declaring != null && !isRuntimeClass(declaring);
    }

    private static boolean isRuntimeClass(Class<?> type) {
        return type.getName().startsWith(RUNTIME_PACKAGE);
    }

    private static Class<?> declaringClassOfDefersReset(Class<?> type) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                c.getDeclaredMethod("defersReset");
                return c;
            } catch (NoSuchMethodException notDeclaredHere) {
                // look further up
            }
        }
        return null;
    }
}
