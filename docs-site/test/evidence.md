# Recorded example checks

<p class="lead">Which version ran, what passed and what that check covered.</p>

The guides give commands and expected results. This page collects the recorded checks behind them, as of **1 January 2027**. Each result belongs to its named source and environment; use your own application tests to check your changes. Building this documentation verifies pinned source and output inclusions; it does not run the Java examples again.

## Runtime bindings {#runtime-bindings}

On **1 January 2027**, the [runtime bindings download](../build/factories.md) passed **seven tests**, a clean Maven build and its three main programs using runtime **1.3.0**, builder/compiler **1.2.0**, Maven plugin **1.3.5**, JDK **21.0.9** and Maven **3.9.9** on macOS. The tests cover typed/named instance injection and replacement, missing values at initialisation, concrete-class versus interface lookup, factory configuration, late and counted feed subscriptions, feed replacement, filtering and teardown cleanup.

Each main also ran with only the application's compiled classes, the runtime jar and Agrona on its classpath, producing the same output as the Maven command. The three processors were generated through the supplied Maven profile using a local released compiler; clean builds and runs used cached public dependencies, empty Maven settings and networking denied. Hosted sign-in and an empty-cache build were not checked. The feed is a synchronous example, not a tested production transport or recovery implementation.

## Scheduled timers {#timers}

On **1 January 2027**, both [timer downloads](../run/timers.md) passed a clean Maven build and their main programs ran with runtime **1.3.0**, builder/compiler **1.2.0**, Maven plugin **1.3.5**, JDK **21.0.9** and Maven **3.9.9** on macOS. The hosted project also used Mongoose **1.4.0**. Generation and the two `regenerate` profiles were checked against a local released compiler. Clean builds and runs used cached public dependencies, empty Maven settings and networking denied; browser sign-in, hosted generation and an empty-cache build were not checked.

| Project | Tests | Checks |
|---|---:|---|
| Plain Java | 9 passed | Idle callback and completed cycle on the owner thread; virtual deadline; runtime delay; default versus unrelated scheduler name; stale task after cancellation; rearming; stop/start; missing scheduler; executor shutdown |
| Mongoose | 4 passed | Native scheduler with no input feed; same generated part with a virtual scheduler; YAML delay change; callback thread and enabled audit records; stopping before a pending deadline |

Both mains produced the application output included in the guide and retained their audit records. The cancellation tests show stale tasks cannot produce notices under the examples' token policies; they do not show physical removal from the scheduler queue. These checks establish the behaviour of these two applications, not a timing bound, persistent alarms or a general host compatibility guarantee.

## Worked-case results {#worked-case-results}

On **29 December 2026**, **339 of 340 cases passed in all nine tested settings**, using runtime and builder API **1.2.0** and builder **1.1.0**. Generation ran locally, not on the hosted service. Some cases have more than one variant: there were **3,573 runs, with 3,564 passes and 9 failures**.

The one failing case failed in all nine settings: two `@OnParentUpdate` methods both found the same parent **by type**, but only one was called. Name the parent's field explicitly in each method to work around [this limitation](../reference/limits.md#parent-update-by-type).

| Public rule | Cases that name it | Of these, passing in all nine settings |
|---|---:|---:|
| R1 | 107 | 106 |
| R2 | 74 | 74 |
| R3 | 30 | 30 |
| R4 | 111 | 110 |
| R5 | 18 | 18 |
| R6 | 70 | 69 |
| R7 | 47 | 46 |
| R8 | 143 | 142 |
| R9 | 57 | 56 |
| R10 | 146 | 146 |
| R11 | 64 | 64 |
| R12 | 111 | 111 |
| R13 | 4 | 4 |

**Do not add the rows:** a case can name several rules. Another **27 cases** name no numbered rule; they concern what counts as a node, start and stop, or an extension. These counts record which rules the cases name, not how much of each rule is covered. Read the [public rules](../rules/index.md) alongside the results.

The nine settings are **not nine independent implementations**. Only four cases name R13, but every case ran in all nine settings, providing wider evidence across settings. The setting intended to split large handlers split nothing in graphs this small.

This set has **no cases for filters, equal objects, push references or the return values of exported service methods**. These are tests of the stated graphs, events and checks, not proof of every application or every input.

## Complete public projects {#complete-projects}

On **30 December 2026**, the updated example repositories passed these default builds, with **no failures, errors or skips**:

| Source | Passing tests in its default build |
|---|---:|
| [Fluxtion examples v1.2.0-docs.3](https://github.com/telaminai/fluxtion-examples/tree/v1.2.0-docs.3) | 25 |
| [Mongoose examples v1.4.0-docs.2](https://github.com/telaminai/mongoose-examples/tree/v1.4.0-docs.2) | 31 |
| [Diamond v1.2.0-docs.1](https://github.com/telaminai/fluxtion-diamond/tree/v1.2.0-docs.1) | 13 |
| [Playground sample v1.2.0-docs.1](https://github.com/telaminai/fluxtion-playground-sample/tree/v1.2.0-docs.1) | 1 |

These are **70 tests** across the four root builds. Separate standalone builds repeated the first processor's one test, the audited processor's one test and the refund gate's eight tests; all passed. That makes **80 passing test executions**, including those ten rechecks. Test names and counts matched the checks before the dependency update. Only POMs and READMEs changed; Java sources, generated processors and tests stayed unchanged. These results check the named projects, not every application using the dependencies.

The earlier results below retain their original tags and conditions:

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

## First processor with an audit log {#first-processor-audited}

The [audited first processor](../start/first-run.md) is the standalone `getting-started/first-processor-audited` project in [examples v1.2.0-docs.2](https://github.com/telaminai/fluxtion-examples/tree/v1.2.0-docs.2/getting-started/first-processor-audited), commit `8bf8eb9c`. It pins runtime **1.2.0**, builder/compiler **1.1.0** and Maven plugin **1.3.5**.

On **29 December 2026**, its unchanged sources passed `clean package`: one test, no failures, errors or skips. The documented main then produced exactly the original eight console lines and wrote the log at the documented path. This check used Java 21, a warm public dependency cache and an isolated Maven run with networking denied. The committed processor was reused without compiler sign-in or generation; the source files and test expectations stayed unchanged.

The test parses the written log, checks lifecycle records and zero-based record indexes, and verifies Alert's absence on the first trade, its presence and value on the second, and Risk's absence on the final unchanged price. These checks cover the four stated inputs. The page's pictures and quoted answers come from a separate recorded conversation using Analyser **1.43.0** that day; the log records calls and explicit values, while the explanations of returned booleans use the published source.

A separate check of the released Analyser **1.43.0** verified the menu labels and exercised loading, the Topology tab and real record-selection listeners in a hidden window. Records 3, 4 and 5 showed 2, 3 and 1 invoked components. File loading used the released action executor: the two native file dialogs themselves were not exercised. This establishes the documented labels and loaded views, not a completed manual chooser walkthrough.

## Staged Maven bootstrap {#maven-staged-bootstrap}

On **30 December 2026**, the [complete staged POM](../build/existing-maven.md#staged-build) was checked with Java 21, runtime **1.2.0**, compiler **1.1.0** and Maven plugin **1.3.5**, using the first processor's unchanged authored classes and test.

| Check | Result |
|---|---|
| No generated files, public POM, signed out | Graph classes compiled; generation stopped with FLX-1022 |
| No generated files, local compiler | One `clean package` generated and compiled the processor and host; one test passed and the main printed all eight expected lines |
| Exact public POM, generated files present | A clean build reused the processor without sign-in; one test and the same eight output lines passed |
| Graph limit changed from 100 to 200 | One `package` compiled the new processor and failed the unchanged output test before packaging; the compiled main produced seven lines, without the alert |

The successful jar contained the generated class, graph and saved fingerprint; its resources matched the promoted files. The changed-graph test expectation was not edited. These runs used a warm dependency cache, isolated settings and networking denied. Only the private generation fixture added the local compiler's libraries; the public Maven phases and plugin configuration were unchanged. Hosted generation, browser sign-in and an empty-cache build were outside this check.

## Five-second window {#five-second-window}

The [scheduled-window example](../build/groups.md#sum-each-key-over-a-time-window) belongs to the [v1.2.0-docs.1 WindowCasesTest suite](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.1/reference/src/test/java/com/telamin/fluxtion/example/reference/WindowCasesTest.java). Its ten-test acceptance run used local checking infrastructure, including the five-second delay. It was not a hosted sign-in test and is outside the default counts above. The documented public command needs compiler sign-in and makes one model construction.

## Java scaffold {#java-scaffold}

On **30 December 2026**, the renewed [Java authoring scaffold](../start/by-hand.md) was checked with BOM **1.1.2**, runtime **1.2.0**, builder/compiler **1.1.0**, Maven plugin **1.3.5**, Mongoose **1.4.0** and its managed plugins **1.4.1**. A download from the exact release candidate built signed out with Java **21.0.5** and Maven **3.9.9** on macOS **27.0.1** (Apple silicon), starting with an empty dependency cache. This build invoked Maven directly; a separate version-only check confirmed the starter's wrapper also selects Maven 3.9.9. It reused the included processor; the fixture matched all six expected word-count lines, and all 73 original project files stayed unchanged.

A separate upgrade check used the previous public starter ZIP. Only its POM changed: BOM **1.1.1 → 1.1.2** and managed plugins **1.4.0 → 1.4.1**. The signed-out build reused the processor and the fixture passed. The shipped processor, graph and saved fingerprint were unchanged by this release. These checks did not exercise initial compiler sign-in or hosted regeneration.

### Previous starter checks

The starter renewed on **29 December 2026** used BOM **1.1.1**, runtime **1.2.0**, builder/compiler **1.1.0**, Maven plugin **1.3.5**, and Mongoose and its plugins **1.4.0**. Its signed-out check used Java **21.0.5** on macOS (Apple silicon) and the starter's own Maven wrapper. The included processor was reused; the build and in-process fixture passed, with all six expected word-count lines matching.

A separate real-server check used a copy of that 29 December project with only its admin port changed. It produced the same six exact output lines and stopped cleanly. After that publication, the live starter's archive members matched its checked candidate.

Initial compiler sign-in, hosted regeneration and Windows/Linux execution were outside this starter check. The fixture requires Bash and Python 3; the inspected archive has no native Windows fixture launcher or `run-server.cmd`. The separate Analyser-bundle empty-cache result is not a Java-starter empty-cache result.

### Earlier fixture audit

An earlier check on 29 December 2026 used runtime/Mongoose **1.1.4**, builder/BOM **1.0.92**, Java 24 and installed Maven: one test passed and six fixture lines matched. The [fixture audit excerpt on the benefits page](../understand/benefits.md#find-out-why) comes from that older check. It is historical evidence, not a trace from the renewed starter or its current version set above.

## Gym server {#gym-server}

Six gym checks are included in the Mongoose examples' 31-test result. They check byte-for-byte decisions, export while the server remains running, audit positions 9 and 10, registry removal and web-listener closure. The recorded script checks also confirmed JVM exit. The matching commands, graph paths and thirteen inputs are in [Host with Mongoose](../run/mongoose.md).

## Original catalogue {#original-catalogue}

The [v1.2.0 catalogue](https://github.com/telaminai/fluxtion-examples/tree/v1.2.0) has 76 entry points. Its recorded default build passed 12 checks and reused four committed generated processors. A separate 107-test opt-in run passed with no failures, errors or skips. These are v1.2.0 results; they are separate from the additions-tag checks above.

The complete interpreted suite constructs approximately 96 models before caching or retries. Its commands and source-linked catalogue remain on [Examples you can run](examples.md). Benchmark harness checks establish execution, not a speed result; dated timings belong to [performance evidence](../reference/performance.md).
