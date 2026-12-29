/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package com.telamin.fluxtion.builder.generation;

import com.telamin.fluxtion.builder.generation.config.EventProcessorConfig;
import com.telamin.fluxtion.builder.generation.context.GenerationContextHolder;
import org.junit.After;
import org.junit.Test;

import java.util.Objects;

import static org.hamcrest.CoreMatchers.containsString;
import static org.hamcrest.CoreMatchers.sameInstance;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

/**
 * Nodes are de-duplicated with {@code equals}/{@code hashCode}, so a node whose {@code equals} is false for itself
 * cannot be registered: it is refused at once with a message naming its class, instead of failing later with an
 * index of -1 or being added again on every call. Reflexive nodes, including distinct nodes that are equal, are
 * de-duplicated as before.
 */
public class NonReflexiveEqualsNodeTest {

    /** An equals that is false for every argument, itself included. */
    public static final class NeverEqual {
        @Override
        public boolean equals(Object obj) {
            return false;
        }

        @Override
        public int hashCode() {
            return 1;
        }
    }

    /** Value equality: two instances with the same key are equal. */
    public static final class Keyed {
        final String key;

        public Keyed(String key) {
            this.key = key;
        }

        @Override
        public boolean equals(Object obj) {
            return obj instanceof Keyed && ((Keyed) obj).key.equals(key);
        }

        @Override
        public int hashCode() {
            return Objects.hash(key);
        }
    }

    @After
    public void clearContext() {
        GenerationContextHolder.clearInlineContext();
    }

    private interface Registration {
        void run();
    }

    private static void assertRefused(String how, Registration registration) {
        try {
            registration.run();
            fail(how + ": a node whose equals is false for itself was accepted");
        } catch (IllegalArgumentException expected) {
            assertThat(how, expected.getMessage(), containsString(NeverEqual.class.getName()));
            assertThat(how, expected.getMessage(), containsString("equals() that returns false for itself"));
            assertThat(how, expected.getMessage(), containsString("make equals reflexive"));
        }
    }

    @Test
    public void eventProcessorConfigRefusesANonReflexiveNode() {
        assertRefused("addNode(node)", () -> new EventProcessorConfig().addNode(new NeverEqual()));
        assertRefused("addNode(node, name)", () -> new EventProcessorConfig().addNode(new NeverEqual(), "x"));
        assertRefused("addNode(node, nodes...)",
                () -> new EventProcessorConfig().addNode(new Keyed("a"), new NeverEqual()));
    }

    @Test
    public void generatorNodeCollectionRefusesANonReflexiveNode() {
        GeneratorNodeCollectionImpl nodes = new GeneratorNodeCollectionImpl();
        assertRefused("addOrReuse(node)", () -> nodes.addOrReuse(new NeverEqual()));
        assertRefused("addOrReuse(node, id)", () -> nodes.addOrReuse(new NeverEqual(), "x"));
        assertRefused("addPublicOrReuse(node, id)", () -> nodes.addPublicOrReuse(new NeverEqual(), "x"));
        assertEquals("nothing was registered", 0, GenerationContextHolder.ensureInlineContext().getNodeList().size());
    }

    /** Control: equal nodes are still de-duplicated to the first one registered, by every route. */
    @Test
    public void equalNodesAreStillDeDuplicated() {
        EventProcessorConfig cfg = new EventProcessorConfig();
        int before = size(cfg);
        Keyed first = new Keyed("a");
        assertThat(cfg.addNode(first), sameInstance(first));
        assertThat(cfg.addNode(new Keyed("a")), sameInstance(first));
        assertThat(cfg.addNode(new Keyed("a"), "named"), sameInstance(first));
        assertEquals("one node added", before + 1, size(cfg));

        GeneratorNodeCollectionImpl nodes = new GeneratorNodeCollectionImpl();
        Keyed reused = new Keyed("b");
        assertThat(nodes.addOrReuse(reused), sameInstance(reused));
        assertThat(nodes.addOrReuse(new Keyed("b")), sameInstance(reused));
        assertThat(nodes.addOrReuse(new Keyed("b"), "id"), sameInstance(reused));
        assertThat(nodes.addPublicOrReuse(new Keyed("b"), "pub"), sameInstance(reused));
        assertEquals(1, GenerationContextHolder.ensureInlineContext().getNodeList().size());
    }

    /** Control: a node with the default identity equals is added once. */
    @Test
    public void aPlainNodeIsAddedOnce() {
        EventProcessorConfig cfg = new EventProcessorConfig();
        int before = size(cfg);
        Object node = new Object();
        assertThat(cfg.addNode(node), sameInstance(node));
        assertThat(cfg.addNode(node, "plain"), sameInstance(node));
        assertEquals("one node added", before + 1, size(cfg));
    }

    /** A new configuration may already hold nodes of its own. */
    private static int size(EventProcessorConfig cfg) {
        return cfg.getNodeList() == null ? 0 : cfg.getNodeList().size();
    }
}
