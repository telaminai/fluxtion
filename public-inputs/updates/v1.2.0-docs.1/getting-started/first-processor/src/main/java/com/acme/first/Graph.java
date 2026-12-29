// docs:start first-processor-graph
package com.acme.first;
import com.telamin.fluxtion.builder.compile.config.*;
import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
public class Graph implements FluxtionGraphBuilder {
    @Override public void buildGraph(EventProcessorConfig cfg) {
        Price p = new Price();
        Position q = new Position();
        Risk r = new Risk(p, q);
        Alert a = new Alert(r);
        cfg.addNode(p, "price");
        cfg.addNode(q, "position");
        cfg.addNode(r, "risk");
        cfg.addNode(a, "alert");
    }
    @Override public void configureGeneration(FluxtionCompilerConfig cfg) {
        cfg.setPackageName("com.acme.first.generated"); cfg.setClassName("RiskProcessor");
    }
}
// docs:end first-processor-graph
