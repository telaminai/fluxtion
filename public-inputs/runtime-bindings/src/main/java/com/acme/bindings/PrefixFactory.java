package com.acme.bindings;

import com.telamin.fluxtion.builder.node.NodeFactory;
import com.telamin.fluxtion.builder.node.NodeRegistry;
import java.util.Map;

public final class PrefixFactory implements NodeFactory<PrefixNode> {
    public String factoryName() { return "examplePrefix"; }

    public PrefixNode createNode(Map<String, Object> config, NodeRegistry registry) {
        var style = registry.registerNode(new LabelStyle((String) config.get("prefix")), "labelStyle");
        return new PrefixNode(style);
    }
}
