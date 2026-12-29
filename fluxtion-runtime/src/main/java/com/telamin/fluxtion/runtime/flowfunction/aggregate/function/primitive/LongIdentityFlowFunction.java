/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.flowfunction.aggregate.function.primitive;

public class LongIdentityFlowFunction extends AbstractLongFlowFunction<LongIdentityFlowFunction> {

    @Override
    public long aggregateLong(long input) {
        value = input;
        reset = false;
        return getAsLong();
    }

    @Override
    public void combine(LongIdentityFlowFunction combine) {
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