package com.acme.bindings;

import com.acme.bindings.generated.FactoryProcessor;
import com.acme.bindings.generated.InjectionProcessor;
import com.acme.bindings.generated.SubscriptionProcessor;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.input.NamedFeed;
import com.telamin.fluxtion.runtime.service.Service;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class BindingsTest {
    private static void close(DataFlow processor) {
        try { processor.stop(); } finally { processor.tearDown(); }
    }
    private static InjectionProcessor injection() {
        var processor = new InjectionProcessor();
        processor.injectInstance(new HostLabelClient("ready: "), LabelClient.class);
        processor.injectNamedInstance(new HostLabelClient("spare: "), LabelClient.class, "backup");
        return processor;
    }

    @Test
    void namedAndTypedInstancesCanBeReplacedWithoutGeneratingOrDeliveringAnEvent() throws Exception {
        var processor = injection();
        processor.init();
        try {
            processor.start();
            InjectedLabels labels = processor.getNodeById("labels");
            processor.onEvent("one");
            assertEquals("ready: one | spare: one", labels.last());
            processor.injectInstance(new HostLabelClient("updated: "), LabelClient.class);
            assertEquals(1, labels.calls());
            assertEquals("ready: one | spare: one", labels.last());
            processor.onEvent("two");
            assertEquals("updated: two | spare: two", labels.last());
        } finally { close(processor); }
    }

    @Test
    void missingRequiredInstanceFailsDuringInit() {
        var processor = new InjectionProcessor();
        RuntimeException error = assertThrows(RuntimeException.class, processor::init);
        assertTrue(error.getMessage().contains("missing context property"));
    }

    @Test
    void concreteTypeIsNotAutomaticallyPublishedUnderItsInterface() {
        var processor = new InjectionProcessor();
        processor.injectInstance(new HostLabelClient("wrong key: "));
        processor.injectNamedInstance(new HostLabelClient("spare: "), LabelClient.class, "backup");
        RuntimeException error = assertThrows(RuntimeException.class, processor::init);
        assertTrue(error.getMessage().contains(LabelClient.class.getCanonicalName()));
    }

    @Test
    void factoryConfigurationIsReconstructedInItsDependency() throws Exception {
        var processor = new FactoryProcessor();
        processor.init();
        try {
            processor.start();
            processor.onEvent("one");
            assertEquals("built: one", processor.<FactoryLabels>getNodeById("labels").last());
            assertEquals("built: ", processor.<FactoryLabels>getNodeById("labels").prefix.style.prefix);
        } finally { close(processor); }
    }

    @Test
    void lateFeedReceivesOneCountedSubscriptionAndTeardownCleansIt() throws Exception {
        var processor = new SubscriptionProcessor();
        var feed = new RecordingFeed("sensors");
        processor.init();
        try {
            processor.start();
            processor.onEvent(new FeedSubscriptions.Watch());
            processor.onEvent(new FeedSubscriptions.Watch());
            processor.registerService(new Service<>(feed, NamedFeed.class, "sensors"));
            assertEquals(List.of("register", "subscribe sensors/room-a"), feed.calls());
            processor.onEvent(new FeedSubscriptions.Unwatch());
            feed.emit("room-a", 7);
            assertEquals(1, feed.active());
            processor.onEvent(new FeedSubscriptions.Unwatch());
            feed.emit("room-a", 9);
            assertEquals(0, feed.active());
            assertEquals(List.of(7), processor.<FeedSubscriptions>getNodeById("readings").values());
            processor.onEvent(new FeedSubscriptions.Watch());
        } finally { close(processor); }
        assertEquals(0, feed.active());
        assertEquals("removeAll", feed.calls().getLast());
    }

    @Test
    void replacingAFeedRequiresDeregistrationAndReplaysCurrentSubscriptions() throws Exception {
        var processor = new SubscriptionProcessor();
        var old = new RecordingFeed("sensors");
        var replacement = new RecordingFeed("sensors");
        processor.init();
        try {
            processor.start();
            processor.registerService(new Service<>(old, NamedFeed.class, "sensors"));
            processor.onEvent(new FeedSubscriptions.Watch());
            processor.deRegisterService(new Service<>(old, NamedFeed.class, "sensors"));
            processor.registerService(new Service<>(replacement, NamedFeed.class, "sensors"));
            assertEquals(0, old.active());
            assertEquals(List.of("register", "subscribe sensors/room-a"), replacement.calls());
            old.emit("room-a", 1);
            replacement.emit("room-a", 2);
            assertEquals(List.of(2), processor.<FeedSubscriptions>getNodeById("readings").values());
        } finally { close(processor); }
    }

    @Test
    void feedImplementationChecksTheRequestedFeedAndTopic() throws Exception {
        var processor = new SubscriptionProcessor();
        var sensors = new RecordingFeed("sensors");
        var other = new RecordingFeed("other");
        processor.init();
        try {
            processor.start();
            processor.registerService(new Service<>(sensors, NamedFeed.class, "sensors"));
            processor.registerService(new Service<>(other, NamedFeed.class, "other"));
            processor.onEvent(new FeedSubscriptions.Watch());
            assertTrue(other.calls().contains("subscribe sensors/room-a"));
            assertEquals(0, other.active());
            sensors.emit("room-b", 1);
            other.emit("room-a", 2);
            sensors.emit("room-a", 3);
            assertEquals(List.of(3), processor.<FeedSubscriptions>getNodeById("readings").values());
        } finally { close(processor); }
    }
}
