package com.acme.bindings;

import com.telamin.fluxtion.runtime.annotations.OnTrigger;
import com.telamin.fluxtion.runtime.annotations.builder.Config;
import com.telamin.fluxtion.runtime.annotations.builder.Inject;

public final class FactoryLabels {
    @Inject(factoryName = "examplePrefix")
    @Config(key = "prefix", value = "built: ")
    public PrefixNode prefix;
    private transient String last;

    @OnTrigger
    public boolean updated() { last = prefix.last(); return true; }
    public String last() { return last; }
}
