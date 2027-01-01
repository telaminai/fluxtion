package com.acme.bindings;

import com.telamin.fluxtion.builder.compile.config.FluxtionCompilerConfig;
import com.telamin.fluxtion.builder.compile.config.FluxtionGraphBuilder;
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;

public final class InjectionGraph implements FluxtionGraphBuilder {
    public void buildGraph(EventProcessorConfig config) {
        config.addNode(new InjectedLabels(), "labels");
    }
    public void configureGeneration(FluxtionCompilerConfig config) {
        config.setPackageName("com.acme.bindings.generated");
        config.setClassName("InjectionProcessor");
    }
}
