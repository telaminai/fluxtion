package com.acme.vendorapp;
import com.acme.components.GreetingComponent;
import com.telamin.fluxtion.builder.compile.config.*;
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
public class ComponentGraph implements FluxtionGraphBuilder {
    @Override public void buildGraph(EventProcessorConfig cfg) { cfg.addNode(new GreetingComponent(), "supplierGreeting"); }
    @Override public void configureGeneration(FluxtionCompilerConfig cfg) {
        cfg.setPackageName("com.acme.vendorapp.generated"); cfg.setClassName("ComponentProcessor");
    }
}
