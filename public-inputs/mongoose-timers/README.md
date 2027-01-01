# Timers hosted by Mongoose

Requires JDK 21 and Maven. Pins Mongoose 1.4.0, Fluxtion runtime 1.3.0, builder/compiler 1.2.0 and Maven plugin 1.3.5. Mongoose's ScheduledTriggerNode is experimental. This example uses its native scheduler interface, distinct from the runtime's interface.

From this directory:

```sh
MAVEN_OPTS="--add-opens=java.base/jdk.internal.misc=ALL-UNNAMED" \
  mvn -q clean test exec:java -Dexec.mainClass=com.acme.hostedtimers.HostedMain
```

The included generated processor builds and runs without compiler sign-in. Maven needs the declared dependencies; the recorded check used a populated cache. The POM supplies the JVM option separately to Surefire's test JVM.

There is no feed and no scheduler service declaration in `src/main/resources/timers.yml`. Mongoose supplies its scheduler on the processor thread. The main waits for all three notices, verifies their counts and thread, stops the server, and writes `target/hosted-timers.audit.yaml`. `expected-output.txt` contains the recorded application lines; framework logs also appear.

The delay is a runtime service setting in YAML. Change `delayMillis` without regenerating, or supply an external YAML file using `-Dexec.args=/path/to/timers.yml`. The four tests cover native hosting, the same generated part with a virtual scheduler, a changed setting and stopping before the first deadline. One shutdown test waits 1.1 seconds; the virtual test does not sleep.

`ReminderAlarm` invalidates a token on cancel, replacement, stop and teardown. Old tasks remain queued but cannot deliver a notice. `FinishNotice` observes after their deadlines; it is not a timing guarantee or a recovery design. No alarm persistence is implemented.

## Regenerate after a graph change

The default build compiles the included generated Java and does not detect graph changes. After a graph or generation-setting change, use compiler sign-in as described at https://telaminai.github.io/fluxtion/build/sign-in/, then:

```sh
mvn -Pregenerate clean process-classes
mvn clean test
```

Keep generated Java and GraphML together. Do not hand-edit generated dispatch. Use the main command above to run the changed application.

For an application starter and host configuration: https://telaminai.github.io/mongoose/ and https://telaminai.github.io/fluxtion/start/by-hand/.

Full timer guide: https://telaminai.github.io/fluxtion/run/timers/
