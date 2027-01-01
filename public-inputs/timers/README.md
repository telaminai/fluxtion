# Timers in an embedded Fluxtion processor

Requires JDK 21 and Maven. This example pins runtime 1.3.0, builder/compiler 1.2.0 and Maven plugin 1.3.5. ScheduledTriggerNode is experimental.

From this directory:

```sh
mvn -q clean test exec:java -Dexec.mainClass=com.acme.timers.TimersMain
```

The included generated processors need no compiler sign-in to compile and run. Maven needs the declared public dependencies; the recorded run used an already populated cache.

The main demonstrates an idle callback, virtual time, cancellation, rearming and stop/start. It writes three audit files under `target/`. The nine tests check those behaviours, the runtime setting, scheduler naming, callback thread and executor shutdown. `expected-output.txt` is the recorded application output with the default 25 ms setting.

Change the live delay with `-Dexec.args=50`. Virtual scenarios keep their explicit times. `OwnerScheduler` serialises all processor calls and callbacks on one executor thread. `GenerationAlarm` rejects stale tokens; it does not remove queued tasks. Its stop/teardown invalidate pending arms, and restart does not recover them. These are example application policies, not persistence or delivery guarantees.

## Regenerate after a graph change

The default build does not detect graph changes. After changing graph structure or generation settings, use compiler sign-in as described at https://telaminai.github.io/fluxtion/build/sign-in/ and run:

```sh
mvn -Pregenerate clean process-classes
mvn clean test
```

The first stage generates; the second compiles the generated source and tests it. The profile's compiler excludes the mains and existing generated classes during generation. Do not hand-edit generated dispatch. Keep its GraphML resources with it. For automatic reuse checks, use https://telaminai.github.io/fluxtion/build/existing-maven/.

The processor's `Clock` and the scheduler are separate: changing a clock does not run this scheduler's queue. Both supplied schedulers are intentionally small teaching implementations, not general production timer services. Run scheduling, shutdown and failure tests for your actual host.

Full guide: https://telaminai.github.io/fluxtion/run/timers/
