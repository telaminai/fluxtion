# Schedule a timer

<div class="example-page"></div>

<p class="lead">Wake an idle processor, test a deadline without waiting, and decide what cancellation and shutdown mean in your application.</p>

| Need | Use |
|---|---|
| Read time during a delivered event | The processor's `Clock` |
| Close a time window when work arrives | `FixedRateTrigger`; see [windows and clocks](../build/windows.md) |
| Run a callback while no input events arrive | A scheduled trigger and a host scheduler |

A scheduled trigger does not create a timer thread. Its scheduler must deliver the callback on the processor's owner thread, serially with other processor calls. The callback starts its own event cycle. Host load and scheduling affect when it runs; the delay is not a deadline guarantee.

## Choose the matching API

There are two separate APIs. **Both scheduled-trigger classes are marked `@Experimental`** in the versions checked here.

| Host | Package, then trigger class and scheduler interface |
|---|---|
| Your Java application | `com.telamin.fluxtion.runtime.time`<br>`ScheduledTriggerNode`, `SchedulerService` |
| Mongoose | `com.telamin.mongoose.service.scheduler`<br>`ScheduledTriggerNode`, `SchedulerService` |

Mongoose supplies its native scheduler to its processors. It does not automatically register an implementation of the runtime's different interface. Use the native node in a Mongoose graph; a graph that must remain independent of Mongoose needs its host to supply the runtime interface.

## Run it in plain Java

Download the [complete timer project](../assets/examples/timers-1.3.0.zip), extract it and enter `timers/`. Use **JDK 21 and Maven**:

<!-- public-code:timer-command -->

The included processors run without compiler sign-in. The project contains nine tests, its graph builders and generated Java. Application output:

<!-- public-code:timer-output -->

The host supplies the delay through this runtime interface:

<!-- public-code:timer-settings -->

`OneShotNotice` declares its timer and receives it in the constructor. The complete class below includes the settings registration, arming, expiry and completed-cycle callback:

<!-- public-code:timer-notice -->

`TimerGraphs.OneShot` creates the timer and joins it to the notice. The timer is an ordinary node; the constructor reference makes `OneShotNotice` depend on it, which is why `expired()` runs when the timer triggers. These are the builder's imports and its complete `OneShot` nested class:

<!-- public-code:timer-graph-imports -->

<!-- public-code:timer-one-shot-graph -->

The host registers the scheduler **after `init()` and before `start()`**. Use the default interface name: the two-argument `Service` constructor below is deliberate. Registering the same scheduler under an unrelated name such as `"scheduler"` does not match the stock node; in this release it silently schedules nothing.

These imports and the audit-capture helper are from `TimersMain`; the registration method immediately below uses them:

<!-- public-code:timer-host-imports -->

<!-- public-code:timer-capture -->

<!-- public-code:timer-register -->

The example's `OwnerScheduler` owns one executor thread. `TimersMain.live` enters that thread through `scheduler.call(...)` for initialisation, registration, start, reads and stop. The scheduled callback runs there too. There is no `onEvent` call in the idle example. Its completion signal comes from `@AfterEvent`, and the host closes the executor after stopping and tearing down the processor.

## Test time without sleeping

`VirtualScheduler` stores due tasks and runs them on the test thread when `advanceTo(...)` is called. With a 100 ms delay, advancing to 99 produces no notice; advancing to 100 produces one. It orders equal deadlines by insertion order as a **test implementation choice**, not a contract for every scheduler.

Changing the processor's `Clock` alone does not advance a separate scheduler. Supply a controlled scheduler when testing scheduled callbacks, and a controlled processor clock when testing [time windows](../build/windows.md).

## Cancel, rearm and stop

The two `SchedulerService` interfaces return a task ID but expose no cancellation method. The stock trigger is not a cancellable or durable alarm. The complete `GenerationAlarm` below declares its scheduler and token state, registers the scheduler, and sets or clears `running` through lifecycle methods. Each arm gets a new token; cancel invalidates it.

<!-- public-code:timer-cancel -->

An old task can remain queued until its deadline. Its token check prevents it from starting a callback cycle. A second check when consuming the callback prevents a stale token from producing a notice. Rearming invalidates the previous arm; stop and teardown invalidate every pending arm. Starting again does not restore one. These guarantees belong to this example's code, with all calls on one owner thread.

The consuming node and its `TimerGraphs.Guarded` builder make that second check and the dependency explicit. The builder uses the same imports shown for `OneShot` above:

<!-- public-code:timer-guarded-notice -->

<!-- public-code:timer-guarded-graph -->

Physical queue cleanup belongs to the scheduler owner. This example's executor discards pending delayed tasks at shutdown and waits for its thread to finish. A different host needs its own tested shutdown policy. Persisting an alarm, delivering it after a process restart, or retrying an external effect requires application design; see [state, restart and replay](state-replay.md).

## Run it in Mongoose

Download the [Mongoose timer project](../assets/examples/mongoose-timers-1.4.0.zip), extract it and enter `mongoose-timers/`. With JDK 21 and Maven:

<!-- public-code:hosted-timer-command -->

The JVM option is needed by the host's dependencies on this JDK. The POM also supplies it to the test JVM. The program runs an idle notice, a guarded notice and a final observation, then stops the server. Application output, with framework logging omitted:

<!-- public-code:hosted-timer-output -->

`IdleNotice` uses the Mongoose import, declares its timer and receives it in the constructor. Its runtime services have these interfaces:

<!-- public-code:hosted-timer-settings -->

<!-- public-code:hosted-timer-results -->

<!-- public-code:hosted-timer-notice -->

The same project includes the guarded and final-observation branches used by the output above. Their complete declarations are available here before the graph that joins them:

??? info "Guarded timer, consumers and runtime service implementations"

    <!-- public-code:hosted-timer-alarm -->

    <!-- public-code:hosted-timer-guarded -->

    <!-- public-code:hosted-timer-finish -->

    <!-- public-code:hosted-timer-fixed-settings -->

    <!-- public-code:hosted-timer-report -->

`HostedGraph` creates `idleTimer` and passes it to `IdleNotice`, establishing the same ordinary constructor dependency as the plain Java example. The complete builder shows all three branches:

<!-- public-code:hosted-timer-graph -->

The configuration supplies the runtime services and processor, with **no feed or scheduler service declaration**:

<!-- public-code:hosted-timer-yaml -->

`delayMillis` is injected through `ReminderSettings`; change it in this YAML without regenerating the graph. To use an edited external file, add `-Dexec.args=/path/to/timers.yml` to the run command. `GuardedNotice` cancels one arm and replaces another. The final observation runs after the superseded deadlines and checks that each notice still fired exactly once.

The four tests also run the same generated part without a server, supplying a virtual implementation of **Mongoose's** scheduler interface. They check the YAML setting, callback thread, enabled audit records and stopping before the first deadline. They do not establish a general host compatibility or recovery guarantee.

For feeds, deployment and the full configuration model, use the [Mongoose documentation](https://telaminai.github.io/mongoose/) and [Java authoring starter](../start/by-hand.md). This project isolates timer behaviour.

## Audit and replay

Both graphs enable INFO auditing and log the notice count. Their mains attach a sink and write the resulting YAML under `target/`. Audit is explicitly configured; adding a timer alone does not retain a useful audit trail. Use the matching generated GraphML in `src/main/resources/` when [inspecting the records](../observe/analyser.md).

If replay must reproduce deadline decisions, consider delivering explicit time or deadline events and recording their values and order. Your replay driver must supply those same events while controlling external effects and disabling competing live timers. A timer's audit record is not, by itself, a saved scheduler queue or an instruction to replay an alarm. [State and replay](state-replay.md) covers that boundary.

## Change the graph

Both downloads pin runtime **1.3.0**, builder/compiler **1.2.0** and Maven plugin **1.3.5**; the hosted example also pins Mongoose **1.4.0**. These particular combinations passed the [recorded timer checks](../test/evidence.md#timers).

The default build compiles the included generated Java. It does **not** check whether you changed the graph. After a graph or generation-setting change, [sign in to the compiler](../build/sign-in.md), then run these stages:

<!-- public-code:timer-regenerate -->

The first stage generates source from the graph builders. The second compiles that source and runs the tests; use the earlier main command to run it. Keep the generated source and graph resources together. For automatic reuse checks in a larger project, use the [Maven integration](../build/existing-maven.md).
