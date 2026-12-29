# Recorded example checks

<p class="lead">Which version ran, what passed and what that check covered.</p>

The guides give commands and expected results. This page collects the recorded checks behind them, as of **29 December 2026**. Each result belongs to its named source and environment; use your own application tests to check your changes. Building this documentation verifies pinned source and output inclusions; it does not run the Java examples again.

## Complete public projects {#complete-projects}

| Source | Recorded result | Conditions |
|---|---|---|
| [Fluxtion examples v1.2.0-docs.1](https://github.com/telaminai/fluxtion-examples/tree/v1.2.0-docs.1) | 17 default tests; no failures, errors or skips | Java 21, warm dependency cache; committed processors reused without hosted generation or sign-in |
| [Mongoose examples v1.4.0-docs.1](https://github.com/telaminai/mongoose-examples/tree/v1.4.0-docs.1) | 31 default tests; no failures, errors or skips | Java 21, warm dependency cache; no hosted generation or sign-in |

The [project catalogue](examples.md#start-with-the-new-complete-projects) links each module and its run instructions. The standalone first processor can be copied on its own; the other modules need their repository root. These counts cover the default builds, separately from the opt-in window test below.

The embedding and Spring modules passed clean and unchanged second builds, and their documented mains were checked. Their lifecycle/output and wiring tests are included in the 17-test default build. Both supplier-component versions passed their output tests and runnable-jar checks; the default build selects v1.

## First processor {#first-processor}

The [standalone project](../start/first-processor.md) pins runtime **1.2.0**, builder/compiler **1.1.0** and Maven plugin **1.3.5**. Its output test passed; a fresh-reader check confirmed method-body reuse and the signed-out changed-limit refusal, FLX-1022. Those checks used Java 21 and a warm dependency cache.

On **29 December 2026**, a separate hosted run used a copy of **v1.2.0-docs.1**, Java **21.0.9**, Maven **3.9.9**, plugin **1.3.5** and an existing valid sign-in. The only authored changes were the configured limit from 100 to 200 and removal of `"alert 150.0",` from the test's expected output.

| Command | Recorded result |
|---|---|
| `mvn -DskipTests package` | Build succeeded; generated source and saved fingerprint changed; the generated limit was 200 |
| `mvn clean package` | Build succeeded; reuse reported; generated source and fingerprint unchanged; one test, no failures, errors or skips |
| `mvn exec:java -Dexec.mainClass=com.acme.first.Main` | Build succeeded; exactly the [seven documented output lines](../start/first-processor.md#change-the-configured-limit), with no alert |

This checks the public hosted generation path, the following reuse build and these four inputs. It used the saved sign-in without repeating initial browser authorisation. The earlier local-infrastructure acceptance check and the unchanged-project builds above remain separate results.

## Five-second window {#five-second-window}

The [scheduled-window example](../build/groups.md#sum-each-key-over-a-time-window) belongs to the [v1.2.0-docs.1 WindowCasesTest suite](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.1/reference/src/test/java/com/telamin/fluxtion/example/reference/WindowCasesTest.java). Its ten-test acceptance run used local checking infrastructure, including the five-second delay. It was not a hosted sign-in test and is outside the default counts above. The documented public command needs compiler sign-in and makes one model construction.

## Java scaffold {#java-scaffold}

The [Java authoring scaffold](../start/by-hand.md) was downloaded on **29 December 2026** with runtime/Mongoose **1.1.4**, builder/BOM **1.0.92** and Maven plugin **1.3.5**. The recorded macOS check used Java 24 and installed Maven: one test passed, and all six fixture output lines matched. The build reused its included processor without a hosted compilation request.

Wrapper bootstrap, compiler sign-in, regeneration and Windows/Linux execution were not tested in that check. The fixture requires Bash and Python 3; the inspected archive has no native Windows fixture script or `run-server.cmd`. Keep its included versions together when reproducing this result.

## Gym server {#gym-server}

Six gym checks are included in the Mongoose examples' 31-test result. They check byte-for-byte decisions, export while the server remains running, audit positions 9 and 10, registry removal and web-listener closure. The recorded script checks also confirmed JVM exit. The matching commands, graph paths and thirteen inputs are in [Host with Mongoose](../run/mongoose.md).

## Original catalogue {#original-catalogue}

The [v1.2.0 catalogue](https://github.com/telaminai/fluxtion-examples/tree/v1.2.0) has 76 entry points. Its recorded default build passed 12 checks and reused four committed generated processors. A separate 107-test opt-in run passed with no failures, errors or skips. These are v1.2.0 results; they are separate from the additions-tag checks above.

The complete interpreted suite constructs approximately 96 models before caching or retries. Its commands and source-linked catalogue remain on [Examples you can run](examples.md). Benchmark harness checks establish execution, not a speed result; dated timings belong to [performance evidence](../reference/performance.md).
