package com.acme.bindings;

import com.telamin.fluxtion.runtime.annotations.Initialise;
import com.telamin.fluxtion.runtime.annotations.OnEventHandler;
import com.telamin.fluxtion.runtime.annotations.builder.Inject;
import com.telamin.fluxtion.runtime.input.SubscriptionManager;
import com.telamin.fluxtion.runtime.node.EventSubscription;
import java.util.ArrayList;
import java.util.List;

public final class FeedSubscriptions {
    public record Watch() { }
    public record Unwatch() { }
    public record Reading(String room, int value) { }

    @Inject
    public SubscriptionManager subscriptions;
    private transient EventSubscription<Reading> request;
    private transient List<Integer> values = new ArrayList<>();

    @Initialise
    public void initialise() {
        request = new EventSubscription<>("sensors", Integer.MAX_VALUE, "room-a", Reading.class);
        values.clear();
    }

    @OnEventHandler
    public boolean watch(Watch ignored) { subscriptions.subscribeToNamedFeed(request); return false; }

    @OnEventHandler
    public boolean unwatch(Unwatch ignored) { subscriptions.unSubscribeToNamedFeed(request); return false; }

    @OnEventHandler
    public boolean reading(Reading reading) { values.add(reading.value()); return true; }

    public List<Integer> values() { return List.copyOf(values); }
}
