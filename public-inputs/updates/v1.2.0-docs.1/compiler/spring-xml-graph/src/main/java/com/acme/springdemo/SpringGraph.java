package com.acme.springdemo;
import com.telamin.fluxtion.builder.compile.config.*;
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
import org.springframework.context.support.ClassPathXmlApplicationContext;
public class SpringGraph implements FluxtionGraphBuilder {
    @Override public void buildGraph(EventProcessorConfig cfg) {
        try (var beans = new ClassPathXmlApplicationContext("greeting.xml")) {
            cfg.addNode(beans.getBean("prefix"), "prefix");
            cfg.addNode(beans.getBean("greeting"), "greeting");
        }
    }
    @Override public void configureGeneration(FluxtionCompilerConfig cfg) {
        cfg.setPackageName("com.acme.springdemo.generated"); cfg.setClassName("SpringGreetingProcessor");
    }
}
