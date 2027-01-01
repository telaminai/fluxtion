# Manage feed subscriptions

<div class="example-page"></div>

<p class="lead">Let a processor request inputs from a feed, balance those requests, and release them when the host removes the feed or tears down the processor.</p>

`SubscriptionManager` coordinates requests with feeds registered to a processor. The feed owns the input source, filtering and delivery. Registration does not create a thread or make the processor safe for concurrent calls; your host must serialise delivery.

## Run the example

Download the [runtime bindings project](../assets/examples/runtime-bindings-1.3.0.zip), extract it and enter `runtime-bindings/`. Use **JDK 21 and Maven**:

<!-- public-code:subscription-command -->

The generated processor is included, so this run needs no compiler sign-in. Output:

<!-- public-code:subscription-output -->

The example requests the same subscription twice before its feed is registered. The late feed receives one request. One unsubscribe leaves the other request active; the second removes it. A new request survives replacement of the feed, and teardown releases it.

## Request inputs from a node

The complete node declares its control events, reading, manager and state. During initialisation it creates an `EventSubscription` containing the feed name, filter ID, filter string and event class. Here `Integer.MAX_VALUE` leaves the numeric filter unspecified; the room is the string filter.

<!-- public-code:subscription-node -->

`Watch` and `Unwatch` are application control events. Each subscribe needs a matching unsubscribe. Only the first subscribe and final unsubscribe reach the feed; an extra unsubscribe for an absent subscription does nothing.

The graph builder adds that node; `@Inject` supplies the subscription manager during generation:

<!-- public-code:subscription-graph -->

## Register, remove and replace the feed

The host uses this complete synchronous feed implementation. It declares the subscriber, accepted requests and thread ownership used by its methods:

??? info "Complete RecordingFeed implementation"

    <!-- public-code:subscription-feed -->

The complete host declares both feeds, initialises the processor, makes its two requests, and registers a `NamedFeed` service under its name. It then uses `deRegisterService` on the old feed before registering the replacement:

<!-- public-code:subscription-host -->

Deregistration asks the released feed to remove this processor's subscriptions. It does not erase the processor's outstanding requests: the replacement receives them when registered. The final `tearDown()` also asks registered feeds to remove all of this processor's subscriptions. Stop accepting inputs and finish delivery before teardown; the application owns the feed's external resources.

For a plain `EventFeed`, use `processor.addEventFeed(...)` / `removeEventFeed(...)` and `SubscriptionManager.subscribe(...)` / `unSubscribe(...)`. The worked example uses the named-feed path throughout.

## Filtering belongs to the feed

The manager forwards named subscription requests to registered named feeds; it does not select a single feed by the request's name. A feed must inspect the `EventSubscription` and decide what it accepts. This example's `RecordingFeed` accepts its own name, then checks the requested class and room when delivering a reading. A test registers a second feed and verifies that it receives the request but delivers nothing for the wrong feed name.

This is separate from Fluxtion's event-handler matching inside the graph. `RecordingFeed` is a synchronous single-subscriber demonstration; it is not a transport, persistent subscription store or recovery mechanism. Feed callbacks are external calls and do not promise atomic rollback if a feed fails.

The download's [version and regeneration instructions](../build/factories.md#versions-and-regeneration) cover all three included graphs. [Recorded checks](../test/evidence.md#runtime-bindings) identify the tested lifecycle, counting and replacement cases. For production host services, use the [Mongoose documentation](https://telaminai.github.io/mongoose/).
