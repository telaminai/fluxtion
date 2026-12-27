/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.input;

import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.annotations.TearDown;
import com.telamin.fluxtion.runtime.annotations.builder.FluxtionIgnore;
import com.telamin.fluxtion.runtime.annotations.runtime.ServiceDeregistered;
import com.telamin.fluxtion.runtime.annotations.runtime.ServiceRegistered;
import com.telamin.fluxtion.runtime.event.NamedFeedEvent;
import com.telamin.fluxtion.runtime.node.EventSubscription;
import com.telamin.fluxtion.runtime.node.NamedNode;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public final class SubscriptionManagerNode implements SubscriptionManager, NamedNode {

    //feeds
    private final transient List<EventFeed> registeredFeeds = new ArrayList<>();
    private final transient Map<String, NamedFeed> registeredNameEventFeedMap = new HashMap<>();
    //subscriptions
    private final transient Map<Object, Integer> subscriptionMap = new HashMap<>();
    private final transient Map<EventSubscription<?>, Integer> namedFeedSubscriptionMap = new HashMap<>();
    @FluxtionIgnore
    private DataFlow eventProcessor = DataFlow.NULL_EVENTHANDLER;

    public void setSubscribingEventProcessor(DataFlow eventProcessor) {
        this.eventProcessor = eventProcessor;
    }

    public void addEventProcessorFeed(EventFeed eventFeed) {
        if (!registeredFeeds.contains(eventFeed)) {
            eventFeed.registerSubscriber(eventProcessor);
            registeredFeeds.add(eventFeed);
            subscriptionMap.keySet().forEach(e -> eventFeed.subscribe(eventProcessor, e));
        }
    }

    /**
     * Removes the feed and tells it to drop every subscription of this processor, unless the feed is still
     * registered under a name. A feed that is not registered is ignored. The feed is removed before it is told, so a
     * feed that throws is still removed.
     */
    public void removeEventProcessorFeed(EventFeed eventProcessorFeed) {
        int index = registeredFeeds.indexOf(eventProcessorFeed);
        if (index >= 0) {
            detachIfReleased(registeredFeeds.remove(index));
        }
    }

    @Override
    public void subscribe(Object subscriptionId) {
        Integer count = subscriptionMap.get(subscriptionId);
        subscriptionMap.put(subscriptionId, count == null ? 1 : count + 1);
        if (count == null) {
            tellEachFeed(registeredFeeds, e -> e.subscribe(eventProcessor, subscriptionId));
        }
    }

    @Override
    public void unSubscribe(Object subscriptionId) {
        subscriptionMap.computeIfPresent(subscriptionId, (o, i) -> {
            if (--i < 1) {
                registeredFeeds.forEach(e -> e.unSubscribe(eventProcessor, subscriptionId));
                return null;
            }
            return i;
        });
    }

    /**
     * Binds the feed to the name and tells it about every current named subscription. The first feed registered
     * under a name keeps it; a later feed under the same name is ignored until the first one is deregistered.
     */
    @ServiceRegistered
    public void registerEventFeedService(NamedFeed eventFeed, String feedName) {
        if (!registeredNameEventFeedMap.containsKey(feedName)) {
            eventFeed.registerSubscriber(eventProcessor);
            registeredNameEventFeedMap.put(feedName, eventFeed);
            namedFeedSubscriptionMap.keySet().forEach(e -> {
                eventFeed.subscribe(eventProcessor, e);
            });
        }
    }

    /**
     * Unbinds the feed from the name and tells it to drop every subscription of this processor, unless the feed is
     * still registered under another name or as a plain feed. Nothing happens unless this feed is the one bound to
     * the name: a feed that was ignored because the name was already taken does not unbind the feed that holds it.
     * The feed is unbound before it is told, so a feed that throws is still unbound.
     */
    @ServiceDeregistered
    public void deRegisterEventFeedService(NamedFeed eventFeed, String feedName) {
        NamedFeed registered = registeredNameEventFeedMap.get(feedName);
        if (registered != null && registered.equals(eventFeed)) {
            registeredNameEventFeedMap.remove(feedName);
            detachIfReleased(registered);
        }
    }

    /** Tells a feed this node has just let go of to drop this processor's subscriptions, once it holds it nowhere. */
    private void detachIfReleased(EventFeed feed) {
        if (!registeredFeeds.contains(feed) && !registeredNameEventFeedMap.containsValue(feed)) {
            feed.removeAllSubscriptions(eventProcessor);
        }
    }

    @Override
    public void subscribeToNamedFeed(EventSubscription<?> subscription) {
        Integer count = namedFeedSubscriptionMap.get(subscription);
        namedFeedSubscriptionMap.put(subscription, count == null ? 1 : count + 1);
        if (count == null) {
            tellEachFeed(registeredNameEventFeedMap.values(), e -> e.subscribe(eventProcessor, subscription));
        }
    }

    @Override
    public void subscribeToNamedFeed(String feedName) {
        subscribeToNamedFeed(new EventSubscription<>(feedName, Integer.MAX_VALUE, feedName, NamedFeedEvent.class));
    }

    @Override
    public void unSubscribeToNamedFeed(EventSubscription<?> subscription) {
        namedFeedSubscriptionMap.computeIfPresent(subscription, (k, i) -> {
            if (--i < 1) {
                registeredNameEventFeedMap.values().forEach(e -> e.unSubscribe(eventProcessor, subscription));
                return null;
            }
            return i;
        });
    }

    @Override
    public void unSubscribeToNamedFeed(String feedName) {
        unSubscribeToNamedFeed(new EventSubscription<>(feedName, Integer.MAX_VALUE, feedName, NamedFeedEvent.class));
    }

    @TearDown
    public void tearDown() {
        registeredFeeds.forEach(e -> e.removeAllSubscriptions(eventProcessor));
        subscriptionMap.clear();
        //
        registeredNameEventFeedMap.values().forEach(e -> e.removeAllSubscriptions(eventProcessor));
        namedFeedSubscriptionMap.clear();
    }

    /**
     * Calls every feed, even when one throws. The subscription is recorded before the feeds are told, so a retry
     * after a failure does not tell any feed twice. The first exception is rethrown after the last feed, with any
     * later ones added to it as suppressed.
     */
    private static <F> void tellEachFeed(Collection<F> feeds, Consumer<F> call) {
        RuntimeException failure = null;
        for (F feed : feeds) {
            try {
                call.accept(feed);
            } catch (RuntimeException e) {
                if (failure == null) {
                    failure = e;
                } else if (failure != e) {
                    failure.addSuppressed(e);
                }
            }
        }
        if (failure != null) {
            throw failure;
        }
    }

    @Override
    public String getName() {
        return SubscriptionManager.DEFAULT_NODE_NAME;
    }
}