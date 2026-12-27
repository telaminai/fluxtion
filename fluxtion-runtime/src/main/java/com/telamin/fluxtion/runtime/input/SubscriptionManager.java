/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.runtime.input;

import com.telamin.fluxtion.runtime.node.EventSubscription;

/**
 * Holds the subscriptions of one processor and passes them on to the event feeds registered with it.
 *
 * <p>Subscriptions are counted: every subscribe needs a matching unsubscribe. The feeds are told on the first
 * subscribe and on the last unsubscribe only. A feed registered later is told about every current subscription.
 *
 * <p>A named feed is registered under a name, and the first feed registered under a name keeps it. A later feed
 * registered under the same name is ignored and is told about no subscription. To replace a feed, deregister it
 * first and then register the new one. Deregistering a name with a feed other than the one that holds it changes
 * nothing. A feed that is deregistered or removed is told to drop every subscription of this processor.
 */
public interface SubscriptionManager {
    String DEFAULT_NODE_NAME = "subscriptionManager";

    void subscribe(Object subscriptionId);

    void unSubscribe(Object subscriptionId);

    void subscribeToNamedFeed(EventSubscription<?> subscription);

    void subscribeToNamedFeed(String feedName);

    void unSubscribeToNamedFeed(EventSubscription<?> subscription);

    void unSubscribeToNamedFeed(String feedName);
}
