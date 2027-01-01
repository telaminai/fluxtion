package com.acme.bindings;

import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.input.NamedFeed;
import com.telamin.fluxtion.runtime.node.EventSubscription;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** A synchronous, single-subscriber demonstration feed; the host calls it on the processor owner thread. */
public final class RecordingFeed implements NamedFeed<FeedSubscriptions.Reading> {
    private final String name;
    private final Thread owner = Thread.currentThread();
    private final Set<EventSubscription<?>> accepted = new LinkedHashSet<>();
    private final List<String> calls = new ArrayList<>();
    private DataFlow subscriber;

    public RecordingFeed(String name) { this.name = name; }
    public String getFeedName() { return name; }
    private void owner() {
        if (Thread.currentThread() != owner) throw new IllegalStateException("Use the processor owner thread");
    }
    private void check(DataFlow processor) {
        owner();
        if (subscriber != processor) throw new IllegalArgumentException("Unknown subscriber");
    }
    public void registerSubscriber(DataFlow processor) {
        owner();
        if (subscriber != null && subscriber != processor) throw new IllegalStateException("One subscriber only");
        subscriber = processor;
        calls.add("register");
    }
    public void subscribe(DataFlow processor, EventSubscription<?> request) {
        check(processor);
        calls.add("subscribe " + request.getFeedName() + "/" + request.filterString());
        if (name.equals(request.getFeedName())) accepted.add(request);
    }
    public void unSubscribe(DataFlow processor, EventSubscription<?> request) {
        check(processor);
        calls.add("unsubscribe " + request.getFeedName() + "/" + request.filterString());
        accepted.remove(request);
    }
    public void removeAllSubscriptions(DataFlow processor) {
        check(processor);
        calls.add("removeAll");
        accepted.clear();
    }
    public void emit(String room, int value) {
        owner();
        if (accepted.stream().anyMatch(r -> r.eventClass() == FeedSubscriptions.Reading.class
                && r.filterString().equals(room))) subscriber.onEvent(new FeedSubscriptions.Reading(room, value));
    }
    public int active() { owner(); return accepted.size(); }
    public List<String> calls() { owner(); return List.copyOf(calls); }
}
