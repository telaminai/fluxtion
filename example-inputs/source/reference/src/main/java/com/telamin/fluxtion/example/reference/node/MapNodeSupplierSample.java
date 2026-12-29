/*
 * SPDX-File Copyright: © 2025.  Gregory Higgins
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.telamin.fluxtion.example.reference.node;

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.DataFlow;

// docs:start example-map-node-supplier-sample
public class MapNodeSupplierSample {
    public static void main(String[] args) {
        String example = args.length == 0 ? "supplier" : args[0];
        if (example.equals("push")) {
            DataFlow processor = DataFlowBuilder.subscribe(String.class)
                    .push(new PrintTarget()::updated).build();
            processor.onEvent("AAA");
            processor.onEvent("BBB");
            processor.tearDown();
            return;
        }
        if (!example.equals("supplier")) throw new IllegalArgumentException("Use supplier or push");
        MyPushTarget myPushTarget = new MyPushTarget();
        DataFlow processor = DataFlowBuilder.subscribe(String.class)
                .push(myPushTarget::updated)
                .mapFromSupplier(myPushTarget::received)
                .console("Received - [{}]")
                .build();

        processor.onEvent("AAA");
        processor.onEvent("BBB");
        processor.tearDown();
    }

    public static class PrintTarget {
        public void updated(String input) { System.out.println("received push: " + input); }
    }

    public static class MyPushTarget {
        private String store = " ";
        public void updated(String in) {
            store += "'" + in + "' ";
        }

        public String received() {
            return store;
        }
    }
}
// docs:end example-map-node-supplier-sample
