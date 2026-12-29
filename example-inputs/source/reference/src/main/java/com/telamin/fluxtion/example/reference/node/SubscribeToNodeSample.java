/*
 * SPDX-File Copyright: © 2025.  Gregory Higgins
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.telamin.fluxtion.example.reference.node;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.annotations.OnEventHandler;
import com.telamin.fluxtion.runtime.flowfunction.helpers.Collectors;
import lombok.Getter;
import lombok.ToString;

// docs:start example-subscribe-to-node-sample
public class SubscribeToNodeSample {

    public static void main(String[] args) {
        String example = args.length == 0 ? "rolling" : args[0];
        if (example.equals("minimal")) {
            DataFlow processor = DataFlowBuilder.subscribeToNode(new MinimalNode()).build();
            processor.onEvent("TEST");
            processor.tearDown();
            return;
        }
        if (!example.equals("rolling") && !example.equals("front-page")) {
            throw new IllegalArgumentException("Use rolling, front-page or minimal");
        }
        DataFlow processor = DataFlowBuilder.subscribeToNode(new MyComplexNode())
                .console("node triggered -> {}")
                .map(MyComplexNode::getIn)
                .aggregate(Collectors.listFactory(4))
                .console("last 4 elements:{}\n")
                .build();

        processor.onEvent("A");
        processor.onEvent("B");
        processor.onEvent("C");
        processor.onEvent("D");
        processor.onEvent("E");
        processor.onEvent("F");
        processor.tearDown();
    }

    public static class MinimalNode {
        @OnEventHandler
        public boolean handleStringEvent(String input) {
            System.out.println("received:" + input);
            return true;
        }
    }

    @Getter
    @ToString
    public static class MyComplexNode {
        private String in;

        @OnEventHandler
        public boolean stringUpdate(String in) {
            this.in = in;
            return true;
        }
    }
}
// docs:end example-subscribe-to-node-sample