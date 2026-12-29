/*
 * SPDX-File Copyright: © 2025.  Gregory Higgins
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.telamin.fluxtion.example.reference.functional;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.DataFlow;

// docs:start example-bi-map-sample
public class BiMapSample {
    public static void main(String[] args) {
        var strings = DataFlowBuilder.subscribe(String.class);
        var ints = DataFlowBuilder.subscribe(Integer.class);
        DataFlow processor = DataFlowBuilder.mapBiFunction((a, b) -> Integer.parseInt(a) + b, strings, ints)
                .console("biMap ans: {}")
                .build();

        processor.onEvent("500");
        processor.onEvent(55);
    }
}
// docs:end example-bi-map-sample
