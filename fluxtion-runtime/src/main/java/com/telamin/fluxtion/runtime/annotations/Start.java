/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.runtime.annotations;

import com.telamin.fluxtion.runtime.lifecycle.Lifecycle;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a method as bound to {@link Lifecycle#start()} phase. A valid
 * start method accepts no arguments. Start methods are called in topological order, parents first, then the
 * {@link AfterEvent} methods run. A {@code start()} called by a node during an event runs when that event is
 * complete.
 *
 * @author 2024 gregory higgins.
 * @see Lifecycle
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Start {

}
