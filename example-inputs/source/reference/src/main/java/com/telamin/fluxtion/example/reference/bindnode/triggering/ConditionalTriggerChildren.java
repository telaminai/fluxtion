/*
 * SPDX-File Copyright: © 2025.  Gregory Higgins
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.telamin.fluxtion.example.reference.bindnode.triggering;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.annotations.OnEventHandler;
import com.telamin.fluxtion.runtime.annotations.OnTrigger;

// docs:start example-conditional-trigger-children
public class ConditionalTriggerChildren {
    public static class MyNode {
        @OnEventHandler
        public boolean handleStringEvent(String stringToProcess) {
            System.out.println("received:" + stringToProcess);
            return true;
        }
    }

    public static class MyNode2 {
        private final boolean unconditional;

        public MyNode2(boolean unconditional) { this.unconditional = unconditional; }
        @OnEventHandler
        public boolean handleStringEvent(int intToProcess) {
            boolean propagate = unconditional || intToProcess > 100;
            System.out.println("conditional propagate:" + propagate);
            return propagate;
        }
    }

    public static class Child{
        private final MyNode myNode;
        private final MyNode2 myNode2;

        public Child(MyNode myNode, MyNode2 myNode2) {
            this.myNode = myNode;
            this.myNode2 = myNode2;
        }

        @OnTrigger
        public boolean triggered(){
            System.out.println("Child:triggered");
            return true;
        }
    }

    public static void main(String[] args) {
        String example = args.length == 0 ? "conditional" : args[0];
        if (!example.equals("conditional") && !example.equals("always")) {
            throw new IllegalArgumentException("Use conditional or always");
        }
        var processor = DataFlowBuilder
                .subscribeToNode(new Child(new MyNode(), new MyNode2(example.equals("always"))))
                .build();

        processor.onEvent("test");
        System.out.println();
        processor.onEvent(200);
        System.out.println();
        processor.onEvent(50);
        processor.tearDown();
    }
}
// docs:end example-conditional-trigger-children