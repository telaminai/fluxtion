/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.audit.tools;

import java.io.IOException;
import java.io.PrintStream;

/** Lets tests in other packages run the tool exactly as {@code main} does, without exiting the JVM. */
public final class AuditLogToolAccess {

    public static int run(String[] args, PrintStream out, PrintStream err) throws IOException {
        return AuditLogTool.run(args, out, err);
    }

    private AuditLogToolAccess() {
    }
}
