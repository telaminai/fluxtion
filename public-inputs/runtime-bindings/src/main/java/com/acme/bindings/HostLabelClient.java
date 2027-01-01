package com.acme.bindings;

/** A host-owned object supplied after generation; it is not a graph node. */
public final class HostLabelClient implements LabelClient {
    private final String prefix;
    public HostLabelClient(String prefix) { this.prefix = prefix; }
    public String label(String input) { return prefix + input; }
}
