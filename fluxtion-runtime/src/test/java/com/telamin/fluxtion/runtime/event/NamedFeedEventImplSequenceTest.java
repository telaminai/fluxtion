/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.event;

import com.telamin.fluxtion.runtime.DefaultEventProcessor;
import com.telamin.fluxtion.runtime.context.DataFlowContext;
import com.telamin.fluxtion.runtime.node.NamedFeedTableNode;
import com.telamin.fluxtion.runtime.node.ObjectEventHandlerNode;
import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

/**
 * The sequence number given to a {@link NamedFeedEventImpl} constructor is the one the event carries, for both
 * constructors that take one, and a {@link NamedFeedTableNode} fed those events applies each in sequence order: a
 * duplicate or an older sequence number is ignored.
 */
public class NamedFeedEventImplSequenceTest {

    private static final String FEED = "cities";
    private static final long LARGE = Long.MAX_VALUE - 1;

    /** Builds an event with the constructor under test. */
    interface Events {
        NamedFeedEventImpl<City> event(long sequenceNumber, City city);
    }

    private static final Events WITHOUT_TOPIC = (seq, city) -> new NamedFeedEventImpl<>(FEED, seq, city);
    private static final Events WITH_TOPIC = (seq, city) -> new NamedFeedEventImpl<>(FEED, null, seq, city);

    public static class City {
        private final String name;
        private final int population;

        public City(String name, int population) {
            this.name = name;
            this.population = population;
        }

        public String getName() {
            return name;
        }

        @Override
        public String toString() {
            return name + ":" + population;
        }
    }

    // ---------------------------------------------------------------- the constructors

    @Test
    public void constructorWithoutTopic_keepsTheSequenceNumber() {
        assertKeepsSequence(WITHOUT_TOPIC);
    }

    @Test
    public void constructorWithTopic_keepsTheSequenceNumber() {
        assertKeepsSequence(WITH_TOPIC);
    }

    private static void assertKeepsSequence(Events events) {
        for (long seq : new long[]{0, 1, 42, LARGE, Long.MAX_VALUE}) {
            City city = new City("LONDON", 1);
            NamedFeedEventImpl<City> event = events.event(seq, city);
            assertEquals("sequence number of " + event, seq, event.sequenceNumber());
            assertEquals(FEED, event.eventFeedName());
            assertEquals(FEED, event.filterString());
            assertNull(event.topic());
            assertSame(city, event.data());
            assertEquals(false, event.delete());
        }
    }

    @Test
    public void constructorWithoutTopic_agreesWithTheConstructorWithTopic() {
        for (long seq : new long[]{0, 42, LARGE}) {
            NamedFeedEventImpl<City> without = WITHOUT_TOPIC.event(seq, null);
            NamedFeedEventImpl<City> with = WITH_TOPIC.event(seq, null);
            assertEquals(with.sequenceNumber(), without.sequenceNumber());
            assertEquals(with.topic(), without.topic());
            assertEquals(with.eventFeedName(), without.eventFeedName());
            assertEquals(with.filterId(), without.filterId());
        }
    }

    @Test
    public void cloneAndCopyFrom_keepTheSequenceNumber() {
        NamedFeedEventImpl<City> original = WITHOUT_TOPIC.event(42, new City("LONDON", 1));
        assertEquals(42, original.clone().sequenceNumber());
        NamedFeedEventImpl<City> copy = new NamedFeedEventImpl<City>(FEED).copyFrom(original);
        assertEquals(42, copy.sequenceNumber());
    }

    // ---------------------------------------------------------------- through a table

    @Test
    public void tableAppliesEventsInSequenceOrder_constructorWithoutTopic() {
        assertTableOrdering(WITHOUT_TOPIC);
    }

    @Test
    public void tableAppliesEventsInSequenceOrder_constructorWithTopic() {
        assertTableOrdering(WITH_TOPIC);
    }

    private static void assertTableOrdering(Events events) {
        Table table = new Table();

        table.send(events.event(0, new City("LONDON", 100)));
        assertEquals("sequence 0 is the first update", map("LONDON", "LONDON:100"), table.contents());

        table.send(events.event(42, new City("LONDON", 142)));
        table.send(events.event(42, new City("LONDON", -1)));          // duplicate: ignored
        table.send(events.event(41, new City("PARIS", -1)));           // older: ignored
        assertEquals(map("LONDON", "LONDON:142"), table.contents());

        table.send(events.event(43, new City("PARIS", 43)));
        assertEquals(map("LONDON", "LONDON:142", "PARIS", "PARIS:43"), table.contents());

        table.send(events.event(LARGE, new City("ROME", 7)));
        table.send(events.event(LARGE, new City("ROME", -1)));         // duplicate: ignored
        table.send(events.event(44, new City("LONDON", -1)));          // older: ignored
        table.send(events.event(Long.MAX_VALUE, new City("PARIS", 9)));
        assertEquals(map("LONDON", "LONDON:142", "PARIS", "PARIS:9", "ROME", "ROME:7"), table.contents());
        assertEquals(Long.MAX_VALUE, table.node.getLastFeedEvent().sequenceNumber());

        NamedFeedEventImpl<City> delete = events.event(Long.MAX_VALUE, new City("ROME", 0));
        delete.delete(true);
        table.send(delete);                                             // same sequence: ignored, ROME stays
        assertEquals(map("LONDON", "LONDON:142", "PARIS", "PARIS:9", "ROME", "ROME:7"), table.contents());

        assertEquals("the table subscribes to its feed when initialised",
                Collections.singletonList(FEED), table.subscribedFeeds);
    }

    @Test
    public void tableNeverAppliesANegativeSequenceNumber_constructorWithoutTopic() {
        assertNegativeNeverApplied(WITHOUT_TOPIC);
    }

    @Test
    public void tableNeverAppliesANegativeSequenceNumber_constructorWithTopic() {
        assertNegativeNeverApplied(WITH_TOPIC);
    }

    /** A table starts below 0, so an event numbered -1 or lower is ignored even when it is the first. */
    private static void assertNegativeNeverApplied(Events events) {
        Table table = new Table();
        table.send(events.event(-1, new City("LONDON", 1)));
        table.send(events.event(Long.MIN_VALUE, new City("PARIS", 2)));
        assertEquals(map(), table.contents());

        table.send(events.event(0, new City("ROME", 3)));
        table.send(events.event(-1, new City("LONDON", 4)));
        assertEquals(map("ROME", "ROME:3"), table.contents());
    }

    @Test
    public void tableAppliesDeletesBySequence() {
        Table table = new Table();
        table.send(WITHOUT_TOPIC.event(5, new City("LONDON", 1)));
        table.send(WITHOUT_TOPIC.event(6, new City("PARIS", 2)));
        NamedFeedEventImpl<City> delete = WITHOUT_TOPIC.event(7, new City("LONDON", 0));
        delete.delete(true);
        table.send(delete);
        assertEquals(map("PARIS", "PARIS:2"), table.contents());
        table.send(WITHOUT_TOPIC.event(7, new City("LONDON", 3)));     // duplicate of the delete: ignored
        assertEquals(map("PARIS", "PARIS:2"), table.contents());
        table.send(WITHOUT_TOPIC.event(8, new City("LONDON", 4)));     // reinsertion after the delete
        assertEquals(map("LONDON", "LONDON:4", "PARIS", "PARIS:2"), table.contents());
    }

    // ---------------------------------------------------------------- fixture

    /**
     * A {@link NamedFeedTableNode} initialised as a generated processor initialises it and driven by a
     * {@link DefaultEventProcessor}: an event reaches the table's handler when its filter is the table's feed name.
     */
    private static final class Table {
        final NamedFeedTableNode<String, City> node = new NamedFeedTableNode<>(FEED, City::getName);
        final List<String> subscribedFeeds = new ArrayList<>();
        final DefaultEventProcessor processor;

        Table() {
            node.currentContext(context(subscribedFeeds));
            node.initialise();
            processor = new DefaultEventProcessor(new ObjectEventHandlerNode() {
                @Override
                protected boolean handleEvent(Object event) {
                    if (event instanceof NamedFeedEvent && FEED.equals(((NamedFeedEvent<?>) event).filterString())) {
                        return node.tableUpdate((NamedFeedEvent<?>) event);
                    }
                    return false;
                }
            });
            processor.init();
            processor.start();
        }

        void send(NamedFeedEvent<City> event) {
            processor.onEvent(event);
        }

        Map<String, String> contents() {
            Map<String, String> result = new HashMap<>();
            node.getTableMap().forEach((k, v) -> result.put(k, v.toString()));
            return result;
        }
    }

    /** A context that records the table's feed subscriptions; the table uses nothing else at initialisation. */
    private static DataFlowContext context(List<String> subscribedFeeds) {
        return (DataFlowContext) Proxy.newProxyInstance(DataFlowContext.class.getClassLoader(),
                new Class<?>[]{DataFlowContext.class}, (proxy, method, args) -> {
                    if (method.getName().equals("subscribeToNamedFeed")) {
                        subscribedFeeds.add((String) args[0]);
                        return null;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    private static Map<String, String> map(String... keyValues) {
        Map<String, String> map = new HashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put(keyValues[i], keyValues[i + 1]);
        }
        return map;
    }
}
