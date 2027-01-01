package com.acme.bindings;

import com.telamin.fluxtion.runtime.annotations.OnEventHandler;
import com.telamin.fluxtion.runtime.annotations.builder.Inject;
import com.telamin.fluxtion.runtime.node.InstanceSupplier;

public final class InjectedLabels {
    @Inject
    public InstanceSupplier<LabelClient> primary;
    @Inject(instanceName = "backup")
    public InstanceSupplier<LabelClient> backup;
    private transient String last;
    private transient int calls;

    @OnEventHandler
    public boolean onText(String input) {
        last = primary.get().label(input) + " | " + backup.get().label(input);
        calls++;
        return true;
    }

    public String last() { return last; }
    public int calls() { return calls; }
}
