# Fluxtion BOM 1.0.94

!!! note "Release history"
    This page describes the named release. Use the [version and compatibility page](../reference/versions.md) for the current documentation baseline.

## What this release is

A release of `fluxtion-bom` alone. It moves two versions the BOM manages and keeps the compiler artifacts where
they were. No other artifact has version 1.0.94: there is no `fluxtion-builder` 1.0.94, and compiler artifact versions must be selected separately. Later releases are listed in the [release index](index.md).

| artifacts | BOM 1.0.93 | BOM 1.0.94 |
|---|---|---|
| `fluxtion-runtime`, `fluxtion-builder-api`, `fluxtion-builder-api-all-java8` | 1.1.4 | **1.1.6** |
| `com.telamin:mongoose` | 1.1.2 | **1.3.1** |
| `fluxtion-builder`, `fluxtion-builder-all-java8`, `fluxtion-starter-core` | 1.0.93 | 1.0.93, unchanged |

What the new versions fix is in the [runtime 1.1.6 note](runtime-1.1.6.md) and the
[Mongoose 1.3.1 release notes](https://telaminai.github.io/mongoose/release/release-notes-1.3.1/). The compiler
fixes are in the [compiler 1.0.93 note](compiler-1.0.93.md); BOM 1.0.93 already selected that compiler.

## How to upgrade

1. In your `fluxtion-bom` import (Maven `dependencyManagement`, or Gradle `platform(...)`), change the version from
   1.0.93 to 1.0.94. Keep the dependencies themselves without versions, so the BOM chooses them.
2. If one property sets both the BOM version and the version of `fluxtion-builder`, `fluxtion-starter-core` or a
   generator, split it in two. Those artifacts stay at 1.0.93; asking for 1.0.94 fails to resolve.
3. If you wrote a version on `mongoose`, `fluxtion-runtime` or `fluxtion-builder-api`, or put one in your own
   `dependencyManagement`, it still wins over the BOM. Remove it, or set Mongoose to 1.3.1 and the runtime to 1.1.6
   together.
4. Read "Check these first" below, then rebuild and run your tests.

You do not need to regenerate processors for this upgrade: generated processors run on runtime 1.1.6 unchanged.

## Mongoose and the runtime move together

Do not combine runtime 1.1.6 with Mongoose 1.3.0 or earlier, including the Mongoose 1.1.2 that BOM 1.0.93 selects.
BOM 1.0.94 moves both, so importing it gives a safe pair.

The reason, tested with Mongoose 1.1.2: a processor subscribes to feed A, unsubscribes from A, subscribes to B,
subscribes to A again and unsubscribes from A again. After each step one item is published on A and one on B.

| after step | Mongoose 1.1.2, runtime 1.1.4 (BOM 1.0.93) | Mongoose 1.1.2, runtime 1.1.6 | Mongoose 1.3.1, runtime 1.1.6 (BOM 1.0.94) |
|---|---|---|---|
| 4. subscribe to A again | receives B only | receives A and B | receives A and B |
| 5. unsubscribe from A again | receives B | **receives nothing: B is lost** | receives B |

With Mongoose 1.1.2 a processor that unsubscribes from one named feed also stops receiving its other feeds,
whichever runtime it uses. Mongoose 1.3.1 fixes that: an unsubscribe affects only the feed it names.

**To stay on the old versions,** keep importing BOM 1.0.93 and do not set the runtime yourself. Do not keep Mongoose
1.1.2 while taking runtime 1.1.6, with BOM 1.0.94 or by hand: that is the combination that loses events.

## Mongoose 1.1.2 to 1.3.1: check these first

Mongoose moves through four releases. Both 1.1.2 and 1.3.1 need Java 21. The full notes:
[1.1.3](https://telaminai.github.io/mongoose/release/release-notes-1.1.3/),
[1.1.4](https://telaminai.github.io/mongoose/release/release-notes-1.1.4/),
[1.2.0](https://telaminai.github.io/mongoose/release/release-notes-1.2.0/),
[1.3.0](https://telaminai.github.io/mongoose/release/release-notes-1.3.0/),
[1.3.1](https://telaminai.github.io/mongoose/release/release-notes-1.3.1/).

### Changes that can need a code change

- **Pooled events** (1.2.0). If a mapper wraps a pooled input in an envelope, the reference now moves with it:
  remove any extra `acquireReference()` or release you added to compensate, or a bounded pool can leak and stall.
  A named envelope holding a pooled payload now throws `IllegalArgumentException` when it would be retained.
  `removeFromPool()` after return, and a pool factory that returns `null`, now throw. A pool you wrote yourself must
  override `ObjectPool.tryAcquire()`, whose default throws. See the 1.2.0 notes.
- **Subscription changes during a publication commit** (1.2.0). On a feed with a source committer, adding or
  removing a subscriber from a callback during a commit throws `IllegalStateException`. Make the change after the
  publication returns.
- **Exhaustive switches over Mongoose control types** (1.3.0). Control enums and the sealed control-effect hierarchy
  have new co-hosting variants: recompile, and update `switch` statements that list every case. If you keep a
  generated Mongoose control processor or its XML model, use the matching pair.
- **Start-up failures** (1.3.0). A configuration failure now stops the partly started server. If that cleanup
  cannot finish, `BootFailedException` gives you the server and the stop result.
- **Your own feed classes** (1.3.1). If you extend `AbstractEventSourceService` and override `subscribe()`, call
  `super.subscribe()`, or also override `unSubscribe` and `removeAllSubscriptions`. Code that worked around an
  unsubscribe cutting off every feed can be removed.
- **Code that reads feed queues or recordings directly** (1.1.3). Items of a `COMMITED` feed travel in their queues
  as `PositionedItem`; processors still receive the plain item. Recordings of such feeds now carry `DELIVERY`
  lines, which readers from Mongoose 1.1.2 refuse.

### Changes in behaviour and configuration

- **File feeds pause instead of dropping** (1.1.3). A file feed with no `overload` setting now pauses when its queue
  is full. Set `overload.policy: DROP_AFTER_SPIN` to keep the old behaviour. The start-up warning for a feed with no
  overload policy has new wording.
- **`COMMITED` file feeds** (1.1.3) commit only after processing: after a crash expect some lines again, never a
  gap. The pointer file format changes; after going back to 1.1.2 and up again, delete the pointer file.
- **Chronicle usage analytics is off by default** (1.1.4).
- **Where Mongoose is published** (1.1.4). From 1.1.4 Mongoose is published to the Fluxtion repository on Repsy,
  not to Maven Central. A build that imports this BOM already declares that repository.
- **Co-hosted service groups** (1.3.0) are optional; existing groups keep their own threads.

## Mongoose plugins

The BOM does not manage the `mongoose-plugins` artifacts (`svc-admin-web`, `svc-loader-spring`, the connectors and
the others). Keep declaring their version yourself. With BOM 1.0.94, the plugins resolve Mongoose 1.3.1 and runtime
1.1.6 from the BOM in place of the versions they were built with. `svc-admin-web` and `svc-loader-spring` 1.3.0 were
tested this way, and their own tests pass unchanged. `svc-loader-spring` still needs `spring-context` from your
application, as before.

---

Historical release content; versions below belong to that release. [bom-1.0.94.md](https://github.com/telaminai/fluxtion/blob/3441c8aff42c706152cd8c9543d0ac0811c1cc65/docs/release-notes/bom-1.0.94.md).
