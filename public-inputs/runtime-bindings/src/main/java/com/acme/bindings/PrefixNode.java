package com.acme.bindings;

import com.telamin.fluxtion.runtime.annotations.OnEventHandler;
import com.telamin.fluxtion.runtime.annotations.builder.AssignToField;

public final class PrefixNode {
    public final LabelStyle style;
    private transient String last;
    public PrefixNode(@AssignToField("style") LabelStyle style) { this.style = style; }

    @OnEventHandler
    public boolean onText(String input) { last = style.prefix + input; return true; }
    public String last() { return last; }
}
