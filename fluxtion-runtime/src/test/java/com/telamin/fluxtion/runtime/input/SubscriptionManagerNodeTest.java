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

        manager.deRegisterEventFeedService(a, "A");
        assertEquals(list("removeAll"), a.takeLog());
        assertEquals(NOTHING, b.takeLog());
    }

    @Test
    public void plainFeedSequence() {
        LoggingPlainFeed a = new LoggingPlainFeed("A");
        LoggingPlainFeed b = new LoggingPlainFeed("B");

        manager.addEventProcessorFeed(a);
        manager.subscribe("x");
        manager.unSubscribe("x");
        assertEquals(list("register", "sub x", "unsub x"), a.takeLog());

        manager.addEventProcessorFeed(b);
        assertEquals(list("register"), b.takeLog());

        manager.subscribe("x");
        assertEquals(list("sub x"), a.takeLog());
        assertEquals(list("sub x"), b.takeLog());

        manager.unSubscribe("x");
        assertEquals(list("unsub x"), a.takeLog());
        assertEquals(list("unsub x"), b.takeLog());

        manager.removeEventProcessorFeed(a);
        assertEquals(list("removeAll"), a.takeLog());
        assertEquals(NOTHING, b.takeLog());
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

    // ---- detach exactly once ----------------------------------------------------------------------------------

    @Test
    public void deregisteredFeedIsDetachedOnceAndForgotten() {
        LoggingFeed a = new LoggingFeed("A");
        LoggingFeed b = new LoggingFeed("B");
        manager.registerEventFeedService(a, "A");
        manager.registerEventFeedService(b, "B");
        manager.subscribeToNamedFeed("x");
        a.takeLog();
        b.takeLog();

        manager.deRegisterEventFeedService(a, "A");
        manager.deRegisterEventFeedService(a, "A");
        assertEquals(list("removeAll"), a.takeLog());

        manager.subscribeToNamedFeed("y");
        manager.tearDown();
        assertEquals(NOTHING, a.takeLog());
        assertEquals(list("sub y", "removeAll"), b.takeLog());
    }

    @Test
    public void removedPlainFeedIsDetachedOnceAndForgotten() {
        LoggingPlainFeed a = new LoggingPlainFeed("A");
        LoggingPlainFeed b = new LoggingPlainFeed("B");
        manager.addEventProcessorFeed(a);
        manager.addEventProcessorFeed(b);
        manager.subscribe("x");
        a.takeLog();
        b.takeLog();

        manager.removeEventProcessorFeed(a);
        manager.removeEventProcessorFeed(a);
        assertEquals(list("removeAll"), a.takeLog());

        manager.subscribe("y");
        manager.tearDown();
        assertEquals(NOTHING, a.takeLog());
        assertEquals(list("sub y", "removeAll"), b.takeLog());
    }

    @Test
    public void removingAFeedThatWasNeverAddedDoesNothing() {
        LoggingPlainFeed a = new LoggingPlainFeed("A");
        manager.removeEventProcessorFeed(a);
        LoggingFeed n = new LoggingFeed("N");
        manager.deRegisterEventFeedService(n, "N");
        assertEquals(NOTHING, a.takeLog());
        assertEquals(NOTHING, n.takeLog());
    }

    @Test
    public void feedHeldUnderTwoNamesIsDetachedWhenTheLastNameGoes() {
        LoggingFeed a = new LoggingFeed("A");
        manager.registerEventFeedService(a, "A");
        manager.registerEventFeedService(a, "A2");
        a.takeLog();

        manager.deRegisterEventFeedService(a, "A");
        assertEquals("still held under A2", NOTHING, a.takeLog());
        manager.deRegisterEventFeedService(a, "A2");
        assertEquals(list("removeAll"), a.takeLog());
        manager.tearDown();
        assertEquals(NOTHING, a.takeLog());
    }

    @Test
    public void feedHeldAsPlainAndNamedIsDetachedWhenTheLastHoldGoes() {
        LoggingFeed a = new LoggingFeed("A");
        manager.addEventProcessorFeed(a);
        manager.registerEventFeedService(a, "A");
        a.takeLog();

        manager.removeEventProcessorFeed(a);
        assertEquals("still held under A", NOTHING, a.takeLog());
        manager.deRegisterEventFeedService(a, "A");
        assertEquals(list("removeAll"), a.takeLog());

        manager.registerEventFeedService(a, "A");
        manager.addEventProcessorFeed(a);
        a.takeLog();
        manager.deRegisterEventFeedService(a, "A");
        assertEquals("still held as a plain feed", NOTHING, a.takeLog());
        manager.removeEventProcessorFeed(a);
        assertEquals(list("removeAll"), a.takeLog());
    }

    @Test
    public void namedFeedThatThrowsWhileDetachedIsStillDeregistered() {
        LoggingFeed a = new LoggingFeed("A");
        a.throwOn = "removeAll";
        manager.registerEventFeedService(a, "A");
        a.takeLog();

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> manager.deRegisterEventFeedService(a, "A"));
        assertEquals("A failed on removeAll", thrown.getMessage());
        assertEquals(list("removeAll"), a.takeLog());

        manager.subscribeToNamedFeed("x");
        manager.deRegisterEventFeedService(a, "A");
        manager.tearDown();
        assertEquals(NOTHING, a.takeLog());

        LoggingFeed replacement = new LoggingFeed("A2");
        manager.registerEventFeedService(replacement, "A");
        assertEquals("the name is free again", list("register"), replacement.takeLog());
    }

    @Test
    public void plainFeedThatThrowsWhileDetachedIsStillRemoved() {
        LoggingPlainFeed a = new LoggingPlainFeed("A");
        a.throwOn = "removeAll";
        manager.addEventProcessorFeed(a);
        a.takeLog();

        assertThrows(IllegalStateException.class, () -> manager.removeEventProcessorFeed(a));
        assertEquals(list("removeAll"), a.takeLog());

        manager.subscribe("x");
        manager.removeEventProcessorFeed(a);
        manager.tearDown();
        assertEquals(NOTHING, a.takeLog());
    }

    // ---- first registration under a name wins ----------------------------------------------------------------

    @Test
    public void secondFeedUnderARegisteredNameIsIgnored() {
        LoggingFeed first = new LoggingFeed("first");
        LoggingFeed second = new LoggingFeed("second");
        manager.registerEventFeedService(first, "A");
        manager.registerEventFeedService(second, "A");
        manager.subscribeToNamedFeed("x");
        assertEquals(list("register", "sub x"), first.takeLog());
        assertEquals(NOTHING, second.takeLog());
    }

    @Test
    public void deregisteringANameWithAFeedThatIsNotBoundToItChangesNothing() {
        LoggingFeed first = new LoggingFeed("first");
        LoggingFeed second = new LoggingFeed("second");
        manager.registerEventFeedService(first, "A");
        manager.registerEventFeedService(second, "A");
        first.takeLog();

        manager.deRegisterEventFeedService(second, "A");
        assertEquals(NOTHING, first.takeLog());
        assertEquals(NOTHING, second.takeLog());

        manager.subscribeToNamedFeed("x");
        assertEquals("the first feed is still bound to the name", list("sub x"), first.takeLog());

        manager.deRegisterEventFeedService(first, "A");
        assertEquals(list("removeAll"), first.takeLog());
        assertEquals(NOTHING, second.takeLog());
    }

    // ---- a feed that throws part-way through a subscribe ------------------------------------------------------

    @Test
    public void namedSubscribeTellsEveryFeedOnceWhenOneThrows() {
        LoggingFeed good = new LoggingFeed("good");
        LoggingFeed bad = new LoggingFeed("bad");
        bad.throwOn = "sub";
        bad.throwsLeft = 1;
        manager.registerEventFeedService(good, "good");
        manager.registerEventFeedService(bad, "bad");
        good.takeLog();
        bad.takeLog();

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> manager.subscribeToNamedFeed("x"));
        assertEquals("bad failed on sub", thrown.getMessage());
        assertEquals(list("sub x"), good.takeLog());
        assertEquals(list("sub x"), bad.takeLog());

        manager.subscribeToNamedFeed("x");
        assertEquals("a retry does not subscribe a feed twice", NOTHING, good.takeLog());
        assertEquals(NOTHING, bad.takeLog());

        manager.unSubscribeToNamedFeed("x");
        manager.unSubscribeToNamedFeed("x");
        assertEquals(list("unsub x"), good.takeLog());
        assertEquals(list("unsub x"), bad.takeLog());
    }

    @Test
    public void plainSubscribeTellsEveryFeedOnceWhenOneThrows() {
        LoggingPlainFeed good = new LoggingPlainFeed("good");
        LoggingPlainFeed bad = new LoggingPlainFeed("bad");
        LoggingPlainFeed alsoBad = new LoggingPlainFeed("alsoBad");
        bad.throwOn = "sub";
        bad.throwsLeft = 1;
        alsoBad.throwOn = "sub";
        alsoBad.throwsLeft = 1;
        manager.addEventProcessorFeed(bad);
        manager.addEventProcessorFeed(good);
        manager.addEventProcessorFeed(alsoBad);
        good.takeLog();
        bad.takeLog();
        alsoBad.takeLog();

        IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> manager.subscribe("x"));
        assertEquals("the first failure is reported", "bad failed on sub", thrown.getMessage());
        assertEquals(1, thrown.getSuppressed().length);
        assertEquals("alsoBad failed on sub", thrown.getSuppressed()[0].getMessage());
        assertEquals(list("sub x"), good.takeLog());

        manager.subscribe("x");
        assertEquals(NOTHING, good.takeLog());
        manager.unSubscribe("x");
        manager.unSubscribe("x");
        assertEquals(list("unsub x"), good.takeLog());
        assertEquals(list("sub x", "unsub x"), bad.takeLog());
        assertEquals(list("sub x", "unsub x"), alsoBad.takeLog());
    }

    // ---- through a generated processor's service calls --------------------------------------------------------

    @Test
    public void processorServiceCallsRegisterAndDetachNamedFeeds() {
        DefaultEventProcessor processor = new DefaultEventProcessor(new ObjectEventHandlerNode());
        processor.init();
        LoggingFeed a = new LoggingFeed("A");
        LoggingFeed b = new LoggingFeed("B");
        SubscriptionManager subscriptions = processor.getSubscriptionManager();

        processor.registerService(new Service<NamedFeed>(a, NamedFeed.class, "A"));
        assertSame(processor, a.subscriber);
        subscriptions.subscribeToNamedFeed("x");
        subscriptions.unSubscribeToNamedFeed("x");
        assertEquals(list("register", "sub x", "unsub x"), a.takeLog());

        processor.registerService(new Service<NamedFeed>(b, NamedFeed.class, "B"));
        assertEquals(list("register"), b.takeLog());

        subscriptions.subscribeToNamedFeed("x");
        subscriptions.unSubscribeToNamedFeed("x");
        assertEquals(list("sub x", "unsub x"), a.takeLog());
        assertEquals(list("sub x", "unsub x"), b.takeLog());

        processor.deRegisterService(new Service<NamedFeed>(a, NamedFeed.class, "A"));
        processor.deRegisterService(new Service<NamedFeed>(a, NamedFeed.class, "A"));
        assertEquals(list("removeAll"), a.takeLog());

        processor.tearDown();
        assertEquals(NOTHING, a.takeLog());
        assertEquals(list("removeAll"), b.takeLog());
    }

    @Test
    public void processorRemoveEventFeedDetachesThePlainFeed() {
        DefaultEventProcessor processor = new DefaultEventProcessor(new ObjectEventHandlerNode());
        processor.init();
        LoggingPlainFeed a = new LoggingPlainFeed("A");
        processor.addEventFeed(a);
        processor.getSubscriptionManager().subscribe("x");
        processor.removeEventFeed(a);
        processor.tearDown();
        assertEquals(list("register", "sub x", "removeAll"), a.takeLog());
    }
}
