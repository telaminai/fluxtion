package com.acme.bindings;

import com.acme.bindings.generated.SubscriptionProcessor;
import com.telamin.fluxtion.runtime.input.NamedFeed;
import com.telamin.fluxtion.runtime.service.Service;

public final class SubscriptionsMain {
    public static void main(String[] args) throws Exception {
        var processor = new SubscriptionProcessor();
        var first = new RecordingFeed("sensors");
        var replacement = new RecordingFeed("sensors");
        processor.init();
        try {
            processor.start();
            processor.onEvent(new FeedSubscriptions.Watch());
            processor.onEvent(new FeedSubscriptions.Watch());
            processor.registerService(new Service<>(first, NamedFeed.class, "sensors"));
            System.out.println("Late registration: " + first.calls());
            first.emit("room-a", 1);
            processor.onEvent(new FeedSubscriptions.Unwatch());
            System.out.println("After one unsubscribe: " + first.active() + " active subscription");
            first.emit("room-a", 2);
            processor.onEvent(new FeedSubscriptions.Unwatch());
            first.emit("room-a", 3);
            System.out.println("After both unsubscribe: " + first.active() + " active subscriptions");
            processor.onEvent(new FeedSubscriptions.Watch());
            processor.deRegisterService(new Service<>(first, NamedFeed.class, "sensors"));
            processor.registerService(new Service<>(replacement, NamedFeed.class, "sensors"));
            first.emit("room-a", 4);
            replacement.emit("room-a", 5);
            System.out.println("Values delivered: " + processor.<FeedSubscriptions>getNodeById("readings").values());
        } finally { try { processor.stop(); } finally { processor.tearDown(); } }
        System.out.println("After teardown: " + replacement.active() + " active subscriptions");
    }
}
