/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive;

public class DoubleIdentityFlowFunction extends AbstractDoubleFlowFunction<DoubleIdentityFlowFunction> {

    /**
     * Whether a value has arrived since the last reset. NaN cannot mark "empty": a NaN that arrives is the latest
     * value, as for a plain aggregate.
     */
    private transient boolean hasValue;

    @Override
    public double aggregateDouble(double input) {
        value = input;
        hasValue = true;
        return getAsDouble();
    }

    @Override
    public double resetDouble() {
        hasValue = false;
        return super.resetDouble();
    }

    /**
     * Copies the latest value of {@code combine} if it holds one; an empty bucket of a sliding window contributes
     * nothing.
     */
    @Override
    public void combine(DoubleIdentityFlowFunction combine) {
        if (!combine.hasValue) {
            return;
        }
        value = combine.value;
        hasValue = true;
    }

    @Override
    public boolean deductSupported() {
        return false;
    }

}