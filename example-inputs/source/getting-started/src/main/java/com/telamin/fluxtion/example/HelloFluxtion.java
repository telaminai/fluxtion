/*
 * SPDX-File Copyright: © 2025.  Gregory Higgins
 * SPDX-License-Identifier: GPL-3.0-only
 */


package com.telamin.fluxtion.example;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.DataFlow;

// docs:start example-hello-fluxtion
public class HelloFluxtion {
    public static void main(String[] args) {
        String example = args.length == 0 ? "hello" : args[0];
        var flow = DataFlowBuilder.subscribe(String.class);
        String format;
        String[] input;
        switch (example) {
            case "hello" -> {
                flow = flow.map(String::toUpperCase);
                format = "msg:{}";
                input = new String[]{"hello", "world"};
            }
            case "map" -> { // formerly reference/functional/MapSample
                flow = flow.map(String::toLowerCase);
                format = "string in {}";
                input = new String[]{"AAA", "BBB"};
            }
            case "subscribe" -> { // formerly reference/functional/SubscribeToEventSample
                format = "string in {}";
                input = new String[]{"AAA", "BBB"};
            }
            default -> throw new IllegalArgumentException("Choose hello, map or subscribe");
        }
        DataFlow dataFlow = flow.console(format).build();
        for (String event : input) dataFlow.onEvent(event);
        dataFlow.tearDown();
    }
}
// docs:end example-hello-fluxtion
