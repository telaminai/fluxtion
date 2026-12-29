package com.acme.springdemo;
import com.acme.springdemo.generated.SpringGreetingProcessor;
// docs:start spring-xml-generated-host
public final class SpringGraphMain {
    public static void main(String[] args) {
        var processor = new SpringGreetingProcessor();
        processor.init(); processor.start();
        try { processor.onEvent("DEMO"); }
        finally { processor.stop(); processor.tearDown(); }
    }
}
// docs:end spring-xml-generated-host
