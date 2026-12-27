package com.telamin.fluxtion.runtime.input;

import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.DefaultEventProcessor;
import com.telamin.fluxtion.runtime.node.EventSubscription;
import com.telamin.fluxtion.runtime.node.ObjectEventHandlerNode;
import com.telamin.fluxtion.runtime.service.Service;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;

/**
 * Subscriptions and feeds that come and go at runtime: an unsubscribed name is forgotten, and a feed that is
 * deregistered or removed is detached from the processor exactly once.
 */
public class SubscriptionManagerNodeTest {

    private static final DataFlow PROCESSOR = DataFlow.NULL_EVENTHANDLER;

    /** Records every callback it receives; can be told to throw on one kind of callback. */
    static class LoggingFeed implements NamedFeed<Object> {
        final String name;
        final List<String> log = new ArrayList<>();
        String throwOn = "";
        int throwsLeft = Integer.MAX_VALUE;
        DataFlow subscriber;

        LoggingFeed(String name) {
            this.name = name;
        }

        private void record(String entry, String kind) {
            log.add(entry);
            if (kind.equals(throwOn) && throwsLeft-- > 0) {
                throw new IllegalStateException(name + " failed on " + kind);
            }
        }

        @Override
        public void registerSubscriber(DataFlow subscriber) {
            this.subscriber = subscriber;
            record("register", "register");
        }

        @Override
        public void subscribe(DataFlow subscriber, EventSubscription<?> subscriptionId) {
            record("sub " + subscriptionId.getFeedName(), "sub");
        }

        @Override
        public void unSubscribe(DataFlow subscriber, EventSubscription<?> subscriptionId) {
            record("unsub " + subscriptionId.getFeedName(), "unsub");
        }

        @Override
        public void removeAllSubscriptions(DataFlow subscriber) {
            record("removeAll", "removeAll");
        }

        @Override
        public String getFeedName() {
            return name;
        }

        List<String> takeLog() {
            List<String> copy = new ArrayList<>(log);
            log.clear();
            return copy;
        }
    }

    /** A plain feed: subscriptions are any object. */
    static class LoggingPlainFeed implements EventFeed<Object> {
        final String name;
        final List<String> log = new ArrayList<>();
        String throwOn = "";
        int throwsLeft = Integer.MAX_VALUE;

        LoggingPlainFeed(String name) {
            this.name = name;
        }

        private void record(String entry, String kind) {
            log.add(entry);
            if (kind.equals(throwOn) && throwsLeft-- > 0) {
                throw new IllegalStateException(name + " failed on " + kind);
            }
        }

        @Override
        public void registerSubscriber(DataFlow subscriber) {
            record("register", "register");
        }

        @Override
        public void subscribe(DataFlow subscriber, Object subscriptionId) {
            record("sub " + subscriptionId, "sub");
        }

        @Override
        public void unSubscribe(DataFlow subscriber, Object subscriptionId) {
            record("unsub " + subscriptionId, "unsub");
        }

        @Override
        public void removeAllSubscriptions(DataFlow subscriber) {
            record("removeAll", "removeAll");
        }

        List<String> takeLog() {
            List<String> copy = new ArrayList<>(log);
            log.clear();
            return copy;
        }
    }

    private SubscriptionManagerNode manager;

    @Before
    public void setUp() {
        manager = new SubscriptionManagerNode();
        manager.setSubscribingEventProcessor(PROCESSOR);
    }

    private static List<String> list(String... entries) {
        return Arrays.asList(entries);
    }

    private static final List<String> NOTHING = Collections.emptyList();

    // ---- the reported sequence -------------------------------------------------------------------------------

    @Test
    public void namedFeedSequence() {
        LoggingFeed a = new LoggingFeed("A");
        LoggingFeed b = new LoggingFeed("B");

        manager.registerEventFeedService(a, "A");
        manager.subscribeToNamedFeed("x");
        manager.unSubscribeToNamedFeed("x");
        assertEquals(list("register", "sub x", "unsub x"), a.takeLog());

        manager.registerEventFeedService(b, "B");
        assertEquals("a feed registered after the unsubscribe is not subscribed", list("register"), b.takeLog());

        manager.subscribeToNamedFeed("x");
        assertEquals(list("sub x"), a.takeLog());
        assertEquals(list("sub x"), b.takeLog());

        manager.unSubscribeToNamedFeed("x");
        assertEquals(list("unsub x"), a.takeLog());
        assertEquals(list("unsub x"), b.takeLog());
    }

    @Test
    public void namedSubscriptionIsCountedUntilTheLastUnsubscribe() {
        LoggingFeed a = new LoggingFeed("A");
        manager.registerEventFeedService(a, "A");
        manager.subscribeToNamedFeed("x");
        manager.subscribeToNamedFeed("x");
        manager.unSubscribeToNamedFeed("x");
        assertEquals(list("register", "sub x"), a.takeLog());
        manager.unSubscribeToNamedFeed("x");
        assertEquals(list("unsub x"), a.takeLog());
        manager.unSubscribeToNamedFeed("x");
        assertEquals("an unknown subscription is ignored", NOTHING, a.takeLog());
    }
}
