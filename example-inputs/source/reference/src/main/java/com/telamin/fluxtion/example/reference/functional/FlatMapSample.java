/*
 * SPDX-File Copyright: © 2025.  Gregory Higgins
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.telamin.fluxtion.example.reference.functional;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.DataFlow;

import java.util.Arrays;

// docs:start example-flat-map-sample
public class FlatMapSample {

    public static void main(String[] args) {
        DataFlow processor = DataFlowBuilder.subscribe(String.class)
                .console("\ncsv in [{}]")
                .flatMap(s -> Arrays.asList(s.split(",")))
                .console("flattened item [{}]")
                .build();

        processor.onEvent("A,B,C");
        processor.onEvent("2,3,5,7,11");
    }
}
// docs:end example-flat-map-sample
