/*
 * SPDX-File Copyright: © 2025.  Gregory Higgins
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.telamin.fluxtion.example.reference.functional;


import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.DataFlow;

// docs:start example-default-value-sample
public class DefaultValueSample {
    public static void main(String[] args) {
        var strings = DataFlowBuilder.subscribe(String.class).defaultValue("200");
        var ints = DataFlowBuilder.subscribe(Integer.class);
        DataFlow processor = DataFlowBuilder.mapBiFunction((a, b) -> Integer.parseInt(a) + b, strings, ints)
                .console("biMap with default value ans: {}")
                .build();
        processor.onEvent(55);
    }
}
// docs:end example-default-value-sample
