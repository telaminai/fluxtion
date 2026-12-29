/*
 * SPDX-File Copyright: © 2025.  Gregory Higgins
 * SPDX-License-Identifier: GPL-3.0-only
 */


package com.telamin.fluxtion.example.tutorial;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.flowfunction.groupby.GroupBy;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Aggregates;

import java.util.TreeMap;

// docs:start example-tutorial-part1
public class TutorialPart1 {
    record Trade(String symbol, int qty) {
    }

    public static void main(String[] args) {
        System.out.println("Building DataFlow: per-symbol running net quantity");

        // A simple flow: subscribe -> filter -> map -> aggregate -> sink
        DataFlow flow = DataFlowBuilder
                .subscribe(Trade.class)
                .filter(t -> t.qty() != 0)                   // ignore zero-qty noise
                .map(t -> new Trade(t.symbol().toLowerCase(), t.qty() * 10)) // (symbol, qty)
                .groupBy(
                        Trade::symbol,                       // key: symbol
                        Trade::qty,                          // value: qty
                        Aggregates.intSumFactory())          // aggregator: running sum per key
                .map(GroupBy::toMap)                         // emit Map<symbol, Integer>
                .sink("netPosition")                         // named sink
                .build();

        // Register a sink to print updates
        flow.addSink("netPosition", (java.util.Map<String, Integer> values) -> System.out.println(new TreeMap<>(values)));

        flow.onEvent(new Trade("DEMO_A", -5));
        flow.onEvent(new Trade("DEMO_B", 10));
        flow.onEvent(new Trade("DEMO_A", 0)); // no output
        flow.onEvent(new Trade("DEMO_A", 7));
        flow.tearDown();
    }
}
// docs:end example-tutorial-part1
