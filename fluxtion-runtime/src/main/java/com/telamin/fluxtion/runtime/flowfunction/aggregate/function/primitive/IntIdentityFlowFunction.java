/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive;

public class IntIdentityFlowFunction extends AbstractIntFlowFunction<IntIdentityFlowFunction> {

    @Override
    public int aggregateInt(int input) {
        value = input;
        reset = false;
        return getAsInt();
    }

    @Override
    public void combine(IntIdentityFlowFunction combine) {
        if (combine.reset) {
            //an empty bucket holds no value, the latest value is from an earlier bucket
            return;
        }
        value = combine.value;
        reset = false;
    }

    @Override
    public boolean deductSupported() {
        return false;
    }
}