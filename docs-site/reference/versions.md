# Versions and compatibility

<p class="lead">Pin a compatible set of artifacts and keep the generated processor with the versions it was checked against.</p>

## Current documentation baseline

Use these current versions together. The version numbers belong to different artifacts; comparing them numerically across artifacts is not a compatibility check.

| Artifact | Version | Purpose |
|---|---|---|
| `com.telamin.fluxtion:fluxtion-runtime` | **1.3.0** | Execution APIs and runtime |
| `com.telamin.fluxtion:fluxtion-builder` | **1.2.0** | Compiler client |
| `com.telamin.fluxtion:fluxtion-builder-api` | **1.3.0** | Open authoring API |
| Fluxtion compiler | **1.2.0** | Matching generated behaviour |
| `com.telamin.fluxtion:fluxtion-bom` | **1.2.0** | Matching dependency management |
| `com.telamin.fluxtion:fluxtion-maven-plugin` | **1.3.5** | Maven generation and sign-in integration |
| Mongoose | **1.4.0** | Host released and tested with runtime 1.2.0; [release notes](https://telaminai.github.io/mongoose/release/release-notes-1.4.0/) |
| Mongoose plugins managed by the BOM | **1.4.1** | Services, connectors and supporting libraries listed in the BOM |

[BOM **1.2.0**](https://repo.repsy.io/mvn/fluxtion/fluxtion-public/com/telamin/fluxtion/fluxtion-bom/1.2.0/fluxtion-bom-1.2.0.pom) selects runtime/API **1.3.0** and builder **1.2.0**. It keeps Mongoose **1.4.0** and its managed plugins **1.4.1**. Managing a host version is not a new host qualification. Test your host and plugins before upgrading.

The Fluxtion public repository is `https://repo.repsy.io/mvn/fluxtion/fluxtion-public`; the Maven plugin is published on Maven Central. Use the [Maven integration](../build/existing-maven.md) rather than combining old snippet versions. A builder/runtime mismatch lacking the current event-cycle API is refused by [FLX-1061](../troubleshooting/errors/FLX-1061.md).

## Recorded combinations are not a universal matrix

Reproduce a recorded run with its own POM and saved processor. The table below identifies the versions actually exercised, not the versions recommended for a new project.

| Evidence | Combination | What it establishes |
|---|---|---|
| [First processor](../start/first-processor.md) | Runtime 1.2.0; compiler 1.1.0; plugin 1.3.5 | Standalone output test, method-body reuse and changed-limit refusal |
| [Java starter](../start/by-hand.md#versions-and-evidence) | BOM 1.1.2; runtime 1.2.0; compiler 1.1.0; Mongoose 1.4.0; managed plugins 1.4.1; Maven plugin 1.3.5 | Signed-out build from an empty dependency cache, processor reuse and six exact fixture lines; separate upgrade check |
| [Gym recording](../from-words-to-system.md) | Runtime 1.2.0; compiler 1.1.0; Mongoose 1.4.0 | That application's recorded builds, tests, fixture and server trace |
| [Execution rules](../rules/index.md) | Runtime 1.2.0; compiler 1.1.0 | Published worked-case execution evidence, with [known limits](limits.md) |
| [Scheduled timers](../run/timers.md) | Runtime 1.3.0; compiler 1.2.0; Mongoose 1.4.0 for the hosted example | These two applications' clean builds, idle callbacks, virtual time, cancellation and shutdown checks; [scope](../test/evidence.md#timers) |
| Binary reader compatibility | Runtime 1.2.0 / Analyser 1.43.0 or later | [1.43.0](https://github.com/telaminai/fluxtionauditlog-analyser/releases/tag/v1.43.0) fixes the exception and consecutive-call display problems in 1.42.3 |

The original Analyser pictures use version 1.42.3; the server-console pictures use Mongoose 1.4.0. The [first price-warning conversation](../start/with-claude.md#4-investigate-the-first-warning) uses plugin 0.1.10 and Analyser 1.43.0. Check reader compatibility separately from processor and host compatibility.

## Java and upgrades

Use JDK 21 or later; the [starter check](../start/by-hand.md#versions-and-evidence) records its tested platform. The versioned source uses Java 21 at the root and a lower source/target setting in the runtime module; that alone does not establish that all resolved runtime dependencies work on an older JVM. Select and test the JDK for the complete application. Old JBang examples that request Java 25 are labelled examples, not a revised minimum for every artifact.

Read [upgrading to 1.3.0](../releases/upgrade-1.3.0.md) before regenerating. Merely replacing the runtime jar does not rewrite previously generated Java. Keep historical [release notes](../releases/index.md) on their original versions, and validate dependencies and behaviour after a deliberate upgrade.

---


## Host with Mongoose — reference detail {#host-compatibility}


Fluxtion coordinates calls inside a processor. Mongoose delivers inputs, connects outputs and manages the environment around processors. Fluxtion can also be [embedded directly](../run/embedding.md); Mongoose is not required to use the execution rules.

| Responsibility | Owner |
|---|---|
| Node matching, dependencies and callback roles | [Fluxtion rules](../rules/index.md) |
| Feeds, transport, thread ownership and idle strategies | [Mongoose documentation](https://telaminai.github.io/mongoose/) |
| Host startup, service wiring and processor groups | Mongoose configuration and the application |
| Expected business outputs and effect/recovery policy | The application and its tests |


Use the [current version table](#current-documentation-baseline) for a new deployment. The Java starter's [recorded checks](../start/by-hand.md#versions-and-evidence) identify its versions, tested platform and scope.

Plugin calls can block. Separate processors in one JVM do not provide process-level memory or security isolation. A control-processor audit records decisions and requested effects; observe external resources separately to establish that they closed.

## Generate and reuse a processor — reference detail {#generation-reference}


### Generation and execution are separate

The published builder sends the graph model to the hosted compiler. This includes `DataFlowBuilder...build()`, interpretation and the AOT/Maven/Spring paths; choosing an interpreted processor does not make model generation local. [Sign-in](../build/sign-in.md) explains the data sent and account setup.

AOT generation returns Java source. Your build compiles it with the application and keeps the matching graph resources. At runtime the generated processor needs `fluxtion-runtime` and the application's dependencies, not the Fluxtion builder. Fluxtion's generated dispatch does not call the compiler service; application code may still use networks and other services.

Use public, named packages for classes referenced by generated Java. Select a distinct generated package and class name, keep the generated source and resources together, and regenerate when the graph or generation settings change. Do not hand-edit generated dispatch.

### Reuse only a matching processor

The Java starter commits the processor generated from its example graph. Its [ensure build](../build/compile.md#saved-fingerprint) compares the current generation inputs with their saved fingerprint. If unchanged it reuses the committed processor without sending a request. If changed it regenerates using compiler sign-in, or stops with a diagnostic.

This comparison is a generation-input check. It does not prove application correctness, replace tests, or excuse an obsolete generated processor. `-DskipFluxtion` skips the check/generation; it is not a way to produce a processor for a changed graph.

### Build artifacts to keep together

| Artifact | Use |
|---|---|
| Generated Java/class | The dispatch the application runs |
| Node classes and dependencies | The business behaviour dispatch calls |
| GraphML and any generated diagram | Inspect the matching build's structure |
| Saved fingerprint and build configuration | Decide reuse and reproduce the selected generation inputs |
| Tests, inputs and recorded results | Check the behaviour you intend |

[Integrate the build into Maven](../build/existing-maven.md), [embed it in your application](../run/embedding.md), and use the [matching versions](../reference/versions.md). [R13](../rules/index.md#r13) scopes comparisons between supported processor forms; it does not establish equivalence between arbitrary separately authored graphs.
