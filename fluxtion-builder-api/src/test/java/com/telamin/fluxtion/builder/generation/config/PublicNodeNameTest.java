/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.builder.generation.config;

import org.junit.Assert;
import org.junit.Test;

/**
 * A node added with a name has one name: the same name again changes nothing, and a different one is refused. A
 * different node that is only equal to one already added is de-duplicated into it and takes the later name, as before.
 */
public class PublicNodeNameTest {

    public static class Tagged {
    }

    @Test
    public void theSameNameTwiceNamesTheNodeOnce() {
        EventProcessorConfig config = new EventProcessorConfig();
        Tagged node = new Tagged();
        config.addNode(node, "h1");
        config.addNode(node, "h1");
        Assert.assertEquals("h1", config.getPublicNodes().get(node));
    }

    @Test
    public void aSecondNameForOneNodeIsRefused() {
        EventProcessorConfig config = new EventProcessorConfig();
        Tagged node = new Tagged();
        config.addNode(node, "h1");
        try {
            config.addNode(node, "h2");
            Assert.fail("a second name for one node must be refused");
        } catch (IllegalArgumentException expected) {
            String message = expected.getMessage();
            Assert.assertTrue(message, message.contains("'h1'"));
            Assert.assertTrue(message, message.contains("'h2'"));
            Assert.assertTrue(message, message.contains("Tagged"));
        }
        Assert.assertEquals("h1", config.getPublicNodes().get(node));
    }

    /** Equal by name, as a sink publisher is. */
    public static class ByName {
        final String name;

        public ByName(String name) {
            this.name = name;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof ByName && ((ByName) o).name.equals(name);
        }

        @Override
        public int hashCode() {
            return name.hashCode();
        }
    }

    @Test
    public void anEqualNodeUnderAnotherNameIsDeduplicatedAsBefore() {
        EventProcessorConfig config = new EventProcessorConfig();
        ByName first = new ByName("out");
        ByName second = new ByName("out");
        Object added = config.addNode(first, "first");
        Object again = config.addNode(second, "second");
        Assert.assertSame(first, added);
        Assert.assertSame("one node: the first added", first, again);
        Assert.assertEquals(1, config.getPublicNodes().keySet().stream().filter(ByName.class::isInstance).count());
        Assert.assertEquals("second", config.getPublicNodes().get(first));
    }
}
