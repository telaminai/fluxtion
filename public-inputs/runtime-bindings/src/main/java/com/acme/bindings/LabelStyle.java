package com.acme.bindings;

import com.telamin.fluxtion.runtime.annotations.builder.AssignToField;

/** Build-time configuration: contains no client, credential or open resource. */
public final class LabelStyle {
    public final String prefix;
    public LabelStyle(@AssignToField("prefix") String prefix) { this.prefix = prefix; }
}
