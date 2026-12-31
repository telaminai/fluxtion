package com.acme.vendorapp;
import com.acme.vendorapp.generated.ComponentProcessor;
// docs:start supplier-component-application
public final class ComponentMain {
    public static void main(String[] args) {
        var processor = new ComponentProcessor();
        processor.init(); processor.start();
        try { processor.onEvent("DEMO"); }
        finally { processor.stop(); processor.tearDown(); }
    }
}
// docs:end supplier-component-application
