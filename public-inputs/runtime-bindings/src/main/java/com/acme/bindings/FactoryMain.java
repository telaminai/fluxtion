package com.acme.bindings;

import com.acme.bindings.generated.FactoryProcessor;

public final class FactoryMain {
    public static void main(String[] args) throws Exception {
        var processor = new FactoryProcessor();
        processor.init();
        try {
            processor.start();
            processor.onEvent("one");
            System.out.println(processor.<FactoryLabels>getNodeById("labels").last());
        } finally { try { processor.stop(); } finally { processor.tearDown(); } }
    }
}
