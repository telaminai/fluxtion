package com.acme.bindings;

import com.acme.bindings.generated.InjectionProcessor;

public final class InjectionMain {
    public static void main(String[] args) throws Exception {
        var processor = new InjectionProcessor();
        processor.injectInstance(new HostLabelClient("ready: "), LabelClient.class);
        processor.injectNamedInstance(new HostLabelClient("spare: "), LabelClient.class, "backup");
        processor.init();
        try {
            processor.start();
            InjectedLabels labels = processor.getNodeById("labels");
            processor.onEvent("one");
            System.out.println(labels.last());
            processor.injectInstance(new HostLabelClient("updated: "), LabelClient.class);
            System.out.println("Calls after replacement: " + labels.calls());
            processor.onEvent("two");
            System.out.println(labels.last());
        } finally { try { processor.stop(); } finally { processor.tearDown(); } }
    }
}
