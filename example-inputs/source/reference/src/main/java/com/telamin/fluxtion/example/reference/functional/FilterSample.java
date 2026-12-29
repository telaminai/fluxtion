/*
 * SPDX-File Copyright: © 2025.  Gregory Higgins
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.telamin.fluxtion.example.reference.functional;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.DataFlow;

// docs:start example-filter-sample
public class FilterSample {
    public static void main(String[] args) {
        DataFlow processor = DataFlowBuilder.subscribe(Integer.class)
                .filter(i -> i > 10)
                .console("int {} > 10 ")
                .build();

        processor.onEvent(1);
        processor.onEvent(17);
        processor.onEvent(4);
    }
}
// docs:end example-filter-sample
