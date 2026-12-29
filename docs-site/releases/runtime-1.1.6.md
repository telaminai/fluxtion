# Fluxtion runtime 1.1.6

!!! note "Release history"
    This page describes the named release. Use the [version and compatibility page](../reference/versions.md) for the current documentation baseline.

## Mongoose users: take Mongoose 1.3.1 first, or together

**Do not run this runtime under Mongoose 1.3.0 or earlier.** Upgrade Mongoose to 1.3.1 first, or upgrade both in
the same change. If a tool proposes moving only `fluxtion-runtime` to 1.1.6 in a Mongoose 1.3.0 project, move
Mongoose to 1.3.1 in the same change.

If you import `fluxtion-bom`, check which Mongoose you get: the BOM releases from 1.0.85 up to and including 1.0.93
manage Mongoose at 1.1.2. A Mongoose dependency written without a version then resolves to 1.1.2. Put version 1.3.1
on the Mongoose dependency, or in your own `dependencyManagement`. [BOM 1.0.94](bom-1.0.94.md) manages this runtime
and Mongoose 1.3.1 together.

With Mongoose 1.3.0 and this runtime, a processor that unsubscribes from one named feed is cut off from **all** of its
named feeds, every time it does so. With runtime 1.1.4 or 1.1.5 this already happened, but only the first time.
Example, on Mongoose 1.3.0: subscribe to A, unsubscribe from A, subscribe to B, subscribe to A, unsubscribe from A.

| after step | runtime 1.1.4 or 1.1.5 | this runtime |
|---|---|---|
| 4. subscribe to A again | receives B (A never comes back) | receives A and B |
| 5. unsubscribe from A again | receives B | **receives nothing: B is lost** |

The fault is in Mongoose 1.3.0: when it is told to drop one feed's subscription, it drops whichever feed it is.
Mongoose 1.3.1 fixes that. With Mongoose 1.3.1 this runtime behaves as described below, and the sequence above keeps
B throughout. See the
[Mongoose 1.3.1 release notes](https://telaminai.github.io/mongoose/release/release-notes-1.3.1/).

## What this release is

A patch release of `fluxtion-runtime` and `fluxtion-builder-api`. It fixes feeds and subscriptions that change while
a processor runs, and a named-feed event that lost its sequence number. No public method or class was added or
removed. The jar still runs on Java 8.

## Do I need to regenerate my processors?

No. Generated processors use these classes from the runtime jar; they do not contain their code. Replace the
`fluxtion-runtime` jar and the fixes apply to processors you already generated, compiled or interpreted.

Compiler 1.0.93, released separately, fixes two faults in generated source; those do need regenerating. See
[compiler 1.0.93](compiler-1.0.93.md).

## What was wrong, and what happens now

1. **Unsubscribing from a named feed did not really unsubscribe.** After the last `unSubscribeToNamedFeed`, the
   processor still kept a record of the subscription. So a named feed registered later was still subscribed to it,
   and a later `subscribeToNamedFeed` for the same name reached no feed at all: the processor silently received
   nothing. Now the last unsubscribe forgets the subscription.

2. **Deregistering or removing a feed left the processor subscribed to it.** `deRegisterService` for a named feed
   and `removeEventFeed` for a plain feed only made the processor forget the feed, which kept sending. Now the feed
   is told to drop this processor's subscriptions (`removeAllSubscriptions`), once:
    - doing it again does nothing, and tearing the processor down later does not tell the feed a second time;
    - if the feed throws, the exception reaches the caller, but the feed is already gone from the processor;
    - if the processor holds the same feed twice (under two names, or as a plain feed and under a name), the feed is
      told when the last of them is removed.

3. **A feed that threw part-way through a subscribe.** The feeds before it were subscribed but the subscription was
   not recorded, so a retry subscribed them twice, and the feeds after it were never told. Now every feed is told even
   if one throws. The first exception is then rethrown, with any later ones attached as suppressed. The subscription
   counts as made: a retry tells no feed again, and you unsubscribe it as usual.

4. **`new NamedFeedEventImpl<>(feedName, sequenceNumber, data)` ignored the sequence number.** Every event built this
   way carried 1, so a `NamedFeedTableNode` fed with them applied the first and ignored the rest. Now the event keeps
   the number you pass, as the four-argument constructor already did.

## Behaviour you may notice

- Feeds now receive `removeAllSubscriptions` when they are deregistered or removed, not only at teardown. If a feed's
  `removeAllSubscriptions` throws, `deRegisterService` / `removeEventFeed` now throws too (after the feed is removed).
- Only the first feed registered under a name is used. This is not new, and it is now documented. To replace a feed,
  deregister the old one first.
- `deRegisterEventFeedService(feed, name)` with a `feed` that is not the one registered under `name` is now ignored:
  the registered feed stays registered and subscribed and is not told anything. Before, the processor forgot
  whichever feed held the name, although that feed kept delivering. Feeds are compared with `equals`.
- If you build events with `new NamedFeedEventImpl<>(feedName, sequenceNumber, data)`, they now carry the numbers
  you pass. Make sure they increase: a table ignores an event whose number is not higher than the last one it
  applied. A table starts below 0, so an event numbered -1 or lower is never applied, even as the first one. Before,
  such an event carried 1 and was applied. Pass 0 or higher. The runtime's own publisher, the code generator and
  Mongoose do not use this constructor.

## Compatibility

- Public and protected API of both jars is the same as 1.1.5, class for class.
- Class files are Java 8 (major version 52), as in 1.1.5.
- Processors generated for runtime 1.1.4 or 1.1.5 run on 1.1.6 unchanged, including processors generated by
  compiler 1.0.92 and 1.0.93.
- The `fluxtion-bom` releases up to and including 1.0.93 manage `fluxtion-runtime` at 1.1.4. If you import the BOM,
  declare `fluxtion-runtime` 1.1.6 yourself (a version in your own `dependencyManagement`, or on the dependency
  itself), or import [BOM 1.0.94](bom-1.0.94.md), which manages 1.1.6. The same BOM releases from 1.0.85 manage
  Mongoose at 1.1.2; see the first section.

## Known limits, unchanged in this release

- A feed registered under two names is told every named subscribe twice.
- `NamedFeedEventImpl`: the constructors without a sequence number set it to 1, except `(feedName, topic)`, which sets
  0. `new NamedFeedEventImpl<>(feedName, "text")` takes `"text"` as the topic, not the data. `copyFrom` does not copy
  the feed name or the event time, and `clone` does not keep the event time.

---

Historical release content; versions below belong to that release. [runtime-1.1.6.md](https://github.com/telaminai/fluxtion/blob/3441c8aff42c706152cd8c9543d0ac0811c1cc65/docs/release-notes/runtime-1.1.6.md).
