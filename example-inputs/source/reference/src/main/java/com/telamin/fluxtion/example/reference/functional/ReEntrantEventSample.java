/*
 * SPDX-File Copyright: © 2025.  Gregory Higgins
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.telamin.fluxtion.example.reference.functional;

import com.telamin.fluxtion.builder.DataFlowBuilder;

// docs:start example-re-entrant-event-sample
public class ReEntrantEventSample {
    
    public static void main(String[] args) {
        DataFlowBuilder.subscribeToIntSignal("myIntSignal")
                .mapToObj(d -> "intValue:" + d)
                .console("republish re-entrant [{}]")
                .processAsNewGraphEvent();

        var processor = DataFlowBuilder.subscribe(String.class)
                .console("received [{}]")
                .build();

        processor.publishSignal("myIntSignal", 256);
    }
}
// docs:end example-re-entrant-event-sample