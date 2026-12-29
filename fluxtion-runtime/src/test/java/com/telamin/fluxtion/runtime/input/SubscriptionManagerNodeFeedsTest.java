package com.telamin.fluxtion.runtime.input;

import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.node.EventSubscription;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * The subscription manager alone, with stub feeds that log each callback: subscribing, unsubscribing, re-subscribing
 * and removing feeds at runtime, for named feeds and for plain event feeds. A second set beside
 * SubscriptionManagerNodeTest, written for the same rules; the node has no toString of its own, so none is checked.
 */
public class SubscriptionManagerNodeFeedsTest {

    private final DataFlow processor = e -> {
    };
    private SubscriptionManagerNode manager;

    @Before
    public void createManager() {
        manager = new SubscriptionManagerNode();
        manager.setSubscribingEventProcessor(processor);
    }

    /** A feed that logs the callbacks it receives, optionally throwing from subscribe. */
    static class LoggingFeed<T> implements EventFeed<T> {
        final List<String> log = new ArrayList<>();
        final DataFlow expectedSubscriber;
        boolean throwOnSubscribe;

        LoggingFeed(DataFlow expectedSubscriber) {
            this.expectedSubscriber = expectedSubscriber;
        }

        private void check(DataFlow subscriber) {
            assertSame(expectedSubscriber, subscriber);
        }

        @Override
        public void registerSubscriber(DataFlow subscriber) {
            check(subscriber);
            log.add("register");
        }

        @Override
        public void subscribe(DataFlow subscriber, T subscriptionId) {
            check(subscriber);
            log.add("sub " + name(subscriptionId));
            if (throwOnSubscribe) {
                throw new IllegalStateException("subscribe failed");
            }
        }

        @Override
        public void unSubscribe(DataFlow subscriber, T subscriptionId) {
            check(subscriber);
            log.add("unsub " + name(subscriptionId));
        }

        @Override
        public void removeAllSubscriptions(DataFlow subscriber) {
            check(subscriber);
            log.add("removeAll");
        }

        List<String> take() {
            List<String> copy = new ArrayList<>(log);
            log.clear();
            return copy;
        }

        private static String name(Object subscriptionId) {
            return subscriptionId instanceof EventSubscription
                    ? String.valueOf(((EventSubscription<?>) subscriptionId).filterString())
                    : String.valueOf(subscriptionId);
        }
    }

    static class LoggingNamedFeed extends LoggingFeed<EventSubscription<?>> implements NamedFeed<Object> {
        private final String name;

        LoggingNamedFeed(DataFlow expectedSubscriber, String name) {
            super(expectedSubscriber);
            this.name = name;
        }

        @Override
        public String getFeedName() {
            return name;
        }
    }

    private static List<String> list(String... entries) {
        return entries.length == 0 ? Collections.emptyList() : Arrays.asList(entries);
    }

    /** The regression sequence for named feeds: steps 1 to 5. */
    @Test
    public void namedFeeds_unsubscribeRemovesTheSubscription_deregistrationUnsubscribes() {
        LoggingNamedFeed a = new LoggingNamedFeed(processor, "A");
        LoggingNamedFeed b = new LoggingNamedFeed(processor, "B");
        // 1
        manager.registerEventFeedService(a, "A");
        manager.subscribeToNamedFeed("x");
        manager.unSubscribeToNamedFeed("x");
        assertEquals(list("register", "sub x", "unsub x"), a.take());
        // 2: a feed registered after the unsubscribe is not subscribed to x
        manager.registerEventFeedService(b, "B");
        assertEquals(list("register"), b.take());
        // 3: subscribing again reaches every feed
        manager.subscribeToNamedFeed("x");
        assertEquals(list("sub x"), a.take());
        assertEquals(list("sub x"), b.take());
        // 4
        manager.unSubscribeToNamedFeed("x");
        assertEquals(list("unsub x"), a.take());
        assertEquals(list("unsub x"), b.take());
        // 5: deregistering a feed removes the processor's subscriptions from it
        manager.deRegisterEventFeedService(a, "A");
        assertEquals(list("removeAll"), a.take());
        manager.subscribeToNamedFeed("y");
        assertEquals("a deregistered feed is not subscribed again", list(), a.take());
        assertEquals(list("sub y"), b.take());
    }

    /** Step 6: the same sequence for subscribe(Object) with plain event feeds. */
    @Test
    public void eventFeeds_unsubscribeRemovesTheSubscription_removalUnsubscribes() {
        LoggingFeed<Object> a = new LoggingFeed<>(processor);
        LoggingFeed<Object> b = new LoggingFeed<>(processor);
        manager.addEventProcessorFeed(a);
        manager.subscribe("x");
        manager.unSubscribe("x");
        assertEquals(list("register", "sub x", "unsub x"), a.take());
        manager.addEventProcessorFeed(b);
        assertEquals(list("register"), b.take());
        manager.subscribe("x");
        assertEquals(list("sub x"), a.take());
        assertEquals(list("sub x"), b.take());
        manager.unSubscribe("x");
        assertEquals(list("unsub x"), a.take());
        assertEquals(list("unsub x"), b.take());
        manager.removeEventProcessorFeed(a);
        assertEquals(list("removeAll"), a.take());
        manager.subscribe("y");
        assertEquals(list(), a.take());
        assertEquals(list("sub y"), b.take());
        manager.removeEventProcessorFeed(a);
        assertEquals("removing a feed that is not registered tells it nothing", list(), a.take());
    }

    /** Counted subscriptions: only the first subscribe and the last unsubscribe reach the feeds. */
    @Test
    public void namedFeeds_subscriptionsAreCounted() {
        LoggingNamedFeed a = new LoggingNamedFeed(processor, "A");
        manager.registerEventFeedService(a, "A");
        a.take();
        manager.subscribeToNamedFeed("x");
        manager.subscribeToNamedFeed("x");
        manager.unSubscribeToNamedFeed("x");
        assertEquals(list("sub x"), a.take());
        manager.unSubscribeToNamedFeed("x");
        assertEquals(list("unsub x"), a.take());
        manager.unSubscribeToNamedFeed("x");
        assertEquals("unsubscribing what is not subscribed tells no feed", list(), a.take());
    }

    /** Re-registering a name keeps the first feed: the second registration is ignored. */
    @Test
    public void reRegisteringANameKeepsTheFirstFeed() {
        LoggingNamedFeed first = new LoggingNamedFeed(processor, "A");
        LoggingNamedFeed second = new LoggingNamedFeed(processor, "A");
        manager.registerEventFeedService(first, "A");
        manager.registerEventFeedService(second, "A");
        manager.subscribeToNamedFeed("x");
        assertEquals(list("register", "sub x"), first.take());
        assertEquals(list(), second.take());
        // deregistering the name tells the feed bound to it
        manager.deRegisterEventFeedService(first, "A");
        assertEquals(list("removeAll"), first.take());
        manager.registerEventFeedService(second, "A");
        assertEquals("once the name is free a new feed binds and receives the open subscriptions",
                list("register", "sub x"), second.take());
    }

    /**
     * Deregistering a name with a feed other than the one bound to it is ignored: the bound feed stays registered and
     * subscribed, and neither feed is told anything.
     */
    @Test
    public void deregisteringANameWithAFeedNotBoundToItIsIgnored() {
        LoggingNamedFeed bound = new LoggingNamedFeed(processor, "A");
        LoggingNamedFeed other = new LoggingNamedFeed(processor, "A");
        manager.registerEventFeedService(bound, "A");
        manager.registerEventFeedService(other, "A");
        manager.subscribeToNamedFeed("x");
        assertEquals(list("register", "sub x"), bound.take());
        manager.deRegisterEventFeedService(other, "A");
        assertEquals("the bound feed keeps its subscriptions", list(), bound.take());
        assertEquals("the feed that was never bound is told nothing", list(), other.take());
        // the bound feed is still bound: it receives new subscriptions, and the name is not free
        manager.subscribeToNamedFeed("y");
        assertEquals(list("sub y"), bound.take());
        manager.registerEventFeedService(other, "A");
        assertEquals(list(), other.take());
        // a feed never registered under any name
        LoggingNamedFeed stranger = new LoggingNamedFeed(processor, "B");
        manager.deRegisterEventFeedService(stranger, "B");
        manager.deRegisterEventFeedService(stranger, "A");
        assertEquals(list(), stranger.take());
        assertEquals(list(), bound.take());
        // the bound feed deregisters as before
        manager.deRegisterEventFeedService(bound, "A");
        assertEquals(list("removeAll"), bound.take());
    }

    /**
     * A feed whose subscribe throws does not stop the other feeds being told, and the subscription is counted, so a
     * retry does not subscribe the other feeds twice. The first failure reaches the caller.
     */
    @Test
    public void aFeedThatThrowsOnSubscribe_theOthersAreToldOnce() {
        LoggingNamedFeed a = new LoggingNamedFeed(processor, "A");
        LoggingNamedFeed b = new LoggingNamedFeed(processor, "B");
        LoggingNamedFeed c = new LoggingNamedFeed(processor, "C");
        manager.registerEventFeedService(a, "A");
        manager.registerEventFeedService(b, "B");
        manager.registerEventFeedService(c, "C");
        a.take();
        b.take();
        c.take();
        b.throwOnSubscribe = true;
        IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> manager.subscribeToNamedFeed("x"));
        assertEquals("subscribe failed", thrown.getMessage());
        assertEquals(list("sub x"), a.take());
        assertEquals(list("sub x"), b.take());
        assertEquals(list("sub x"), c.take());
        b.throwOnSubscribe = false;
        manager.subscribeToNamedFeed("x");
        assertEquals("a retry is counted, it does not subscribe again", list(), a.take());
        assertEquals(list(), c.take());
    }

    @Test
    public void aFeedThatThrowsOnSubscribe_plainFeeds() {
        LoggingFeed<Object> a = new LoggingFeed<>(processor);
        LoggingFeed<Object> b = new LoggingFeed<>(processor);
        manager.addEventProcessorFeed(a);
        manager.addEventProcessorFeed(b);
        a.take();
        b.take();
        a.throwOnSubscribe = true;
        assertThrows(IllegalStateException.class, () -> manager.subscribe("x"));
        assertEquals(list("sub x"), a.take());
        assertEquals(list("sub x"), b.take());
        a.throwOnSubscribe = false;
        manager.subscribe("x");
        assertEquals(list(), a.take());
        assertEquals(list(), b.take());
    }

    /** Several failures: the first reaches the caller with the others suppressed on it. */
    @Test
    public void severalFeedsThrow_theFirstIsThrownWithTheOthersSuppressed() {
        LoggingFeed<Object> a = new LoggingFeed<>(processor);
        LoggingFeed<Object> b = new LoggingFeed<>(processor);
        manager.addEventProcessorFeed(a);
        manager.addEventProcessorFeed(b);
        a.throwOnSubscribe = true;
        b.throwOnSubscribe = true;
        IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> manager.subscribe("x"));
        assertEquals(1, thrown.getSuppressed().length);
    }

    /** A feed may subscribe back into the manager while it is being told of a subscription. */
    @Test
    public void aFeedMaySubscribeFromItsCallback() {
        LoggingFeed<Object> a = new LoggingFeed<Object>(processor) {
            @Override
            public void subscribe(DataFlow subscriber, Object subscriptionId) {
                super.subscribe(subscriber, subscriptionId);
                if ("x".equals(subscriptionId)) {
                    manager.subscribe("y");
                }
            }
        };
        manager.addEventProcessorFeed(a);
        a.take();
        manager.subscribe("x");
        assertEquals(list("sub x", "sub y"), a.take());
    }
}
