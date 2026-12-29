# Fluxtion

**Deterministic, low-latency continuous decision engine for Java with event replay.**

[![fluxtion-runtime](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Frepo.repsy.io%2Fmvn%2Ffluxtion%2Ffluxtion-public%2Fcom%2Ftelamin%2Ffluxtion%2Ffluxtion-runtime%2Fmaven-metadata.xml&label=fluxtion-runtime)](https://repo.repsy.io/mvn/fluxtion/fluxtion-public/com/telamin/fluxtion/fluxtion-runtime/)
![Java](https://img.shields.io/badge/java-21+-blue)
[![License](https://img.shields.io/badge/license-AGPL--3.0%20%7C%20commercial-important)](./LICENSE)
[![Docs](https://img.shields.io/badge/docs-website-blue)](https://telaminai.github.io/fluxtion/)

Fluxtion replaces reactive pipelines and event wiring with a compiled, deterministic execution engine. Instead of interpreting a runtime graph, Fluxtion:

1.  **Analyzes** your object graph at build time.
2.  **Derives** a topologically ordered execution plan.
3.  **Generates** a flat, optimized dispatcher.

Think of it like a **spreadsheet for streams**: when an input changes, only the affected parts of the system recompute in a fixed, predictable order. The result is a system that behaves like a **continuous decision engine** — reacting to events with predictable, replayable logic.

👉 **No runtime reactive chains**
👉 **No hidden async behaviour**
👉 **No per-event allocation**

---

## Why Fluxtion?

*   ⚡ **Ultra-Low Latency**: Compiled dispatch eliminates runtime interpretation overhead, delivering performance close to hand-written code (tens of nanoseconds for typical in-process pipelines).
*   🧠 **Deterministic Execution**: Events are processed in a fixed, topological order — no glitches, no "heisenbugs," no surprises.
*   ♻️ **Zero-Allocation Hot Path**: No framework allocation during dispatch, ensuring stable tail latency and reduced GC pressure.
*   ⏪ **Event Replay**: Exactly reproduce any production scenario by replaying input event streams for auditing, debugging, or backtesting.
*   🧩 **Less Coordination Code**: No `zip`, `merge`, or manual wiring — the execution graph is inferred automatically from your dependencies.
*   💰 **Lower Infrastructure Cost**: Higher throughput per core means fewer instances and reduced cloud spend.
*   🔒 **Secure Remote Generation**: Keep sensitive business logic in a private environment while distributing only optimized processors to clients.

---

## Quickstart (Jbang)

The fastest way to try Fluxtion is using [Jbang](https://www.jbang.dev/). Save the following as `TradeFilter.java` and run it:

```java
//REPOS fluxtion-public=https://repo.repsy.io/mvn/fluxtion/fluxtion-public
//DEPS com.telamin.fluxtion:fluxtion-builder:1.1.0
//JAVA 25

import com.telamin.fluxtion.builder.DataFlowBuilder;
import com.telamin.fluxtion.runtime.DataFlow;

record Trade(double price, int size) {}

void main() {
    DataFlow tradeFlow = DataFlowBuilder
            .subscribe(Trade.class)
            .map(t -> t.price() * t.size()) // compute trade value
            .filter(v -> v > 500)           // risk threshold check
            .console("large trade value: {}")
            .build();

    tradeFlow.onEvent(new Trade(100, 3));
    tradeFlow.onEvent(new Trade(100, 10)); // Prints: large trade value: 1000.0
    tradeFlow.onEvent(new Trade(55, 10));  // Prints: large trade value: 550.0
}
```

**Run:** `jbang TradeFilter.java`

Building the graph uses the hosted Fluxtion compiler under your compiler sign-in: sign in once, and the graph model
(not your source files or event data) is sent — see
[Cloud generation and your compiler sign-in](#cloud-generation-and-your-compiler-sign-in).

---

## What it replaces

Fluxtion is not another stream processor — it replaces how you coordinate logic inside your application.

| Instead of | Use Fluxtion for |
| :--- | :--- |
| **RxJava / Reactor pipelines** | Deterministic in-process event coordination |
| **Kafka Streams (embedded)** | Ultra-low-latency, non-Kafka-bound processing |
| **Callback chains / event buses** | Structured, validated execution graphs |

---

## Compiled-at-Rest Philosophy

Unlike traditional stream processors that interpret graphs or use reflection-heavy dispatchers at runtime, Fluxtion shifts the complexity to the build phase:

1.  **Define**: Use the `DataFlowBuilder` DSL to describe your dependencies and logic.
2.  **Analyze**: Fluxtion analyzes the graph, determines the optimal execution order, and optimizes data paths.
3.  **Compile**: The graph is transformed into optimized Java source code that is compiled into your application.
4.  **Execute**: Your application runs the generated class, benefiting from native JIT optimization and zero-overhead dispatch.

---

## Ideal for
*   **Trading and pricing systems**: High-frequency execution where ordering and consistency are critical.
*   **Robotics and Control**: Real-time control loops where jitter or out-of-order execution can cause failure.
*   **AI/Agent Coordination**: Deterministic orchestration of stateful components.

---

## Standard Installation

### Maven
<!-- fluxtion:repository-note - generated from mkdocs.yml extra: by scripts/check-doc-versions.py --write; edit there -->
Current runtime, builder-api, builder, BOM and starter releases are published to the Fluxtion public repository, https://repo.repsy.io/mvn/fluxtion/fluxtion-public - declare it. Maven Central has only an outdated 1.0.9 runtime and builder and no BOM; the `fluxtion-maven-plugin` is published to Maven Central.
<!-- /fluxtion:repository-note -->

Import the Fluxtion BOM, then declare the
artifacts you need. Generated processors only need `fluxtion-runtime` at runtime. The
`fluxtion-builder` build-time artifact builds graphs (through the hosted Fluxtion compiler,
see [Cloud generation and your compiler sign-in](#cloud-generation-and-your-compiler-sign-in)); authoring APIs live in `fluxtion-builder-api`.

```xml
<repositories>
  <repository>
    <id>fluxtion-public</id>
    <url>https://repo.repsy.io/mvn/fluxtion/fluxtion-public</url>
  </repository>
</repositories>

<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>com.telamin.fluxtion</groupId>
      <artifactId>fluxtion-bom</artifactId>
      <version>1.1.0</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>

<dependency>
  <groupId>com.telamin.fluxtion</groupId>
  <artifactId>fluxtion-builder</artifactId>
  <scope>provided</scope>
</dependency>
```

### Gradle (Kotlin DSL)
```kotlin
repositories {
    mavenCentral()
    maven("https://repo.repsy.io/mvn/fluxtion/fluxtion-public")
}

implementation(platform("com.telamin.fluxtion:fluxtion-bom:1.1.0"))
compileOnly("com.telamin.fluxtion:fluxtion-builder")
implementation("com.telamin.fluxtion:fluxtion-runtime")
```

---

<a id="cloud-generation-and-your-api-key"></a>

## Cloud generation and your compiler sign-in

<!-- fluxtion:remote-build-note - generated from mkdocs.yml extra: by scripts/check-doc-versions.py --write; edit there -->
**Generation is remote.** Building a graph (DataFlowBuilder...build(), interpret(), Fluxtion.compile* / compileAot or the fluxtion-maven-plugin) uses the hosted Fluxtion compiler under your own compiler sign-in; the published builder has no local generator. It sends the graph model, including node configuration values, but not your source files or event data. Sign in once with mvn com.telamin.fluxtion:fluxtion-maven-plugin:login and approve in your browser; Maven, Gradle, JBang and a plain main then find the saved sign-in. In CI, set FLUXTION_API_TOKEN. Without a sign-in, a build that must generate stops before sending anything (FLX-1023). A generated processor runs with fluxtion-runtime alone and makes no network call. How to sign in: [Sign in to the compiler](https://telaminai.github.io/fluxtion/home/quickstart-aot/#1-sign-in-to-the-compiler).

**First build:** The Java-authoring starter ships the processor generated from its example graph, so a download builds and runs without sign-in. Changing the graph regenerates the processor on the hosted Fluxtion compiler, which needs a one-time compiler sign-in that the user approves in a browser: mvn com.telamin.fluxtion:fluxtion-maven-plugin:1.3.5:login prints a link and a code to approve, then waits. Without a sign-in that build stops before sending anything, with FLX-1022 (FLX-1023 for a direct DataFlowBuilder build). Other templates and -DskipFluxtion do not avoid this: every Fluxtion graph is generated on the hosted compiler at least once, the embedded starter builds its graph there at every start, and -DskipFluxtion skips generation, leaving no processor for a changed graph.
<!-- /fluxtion:remote-build-note -->

The published `fluxtion-builder` ships only a remote generator: `DataFlowBuilder...build()`, `Fluxtion.compile(...)`,
`Fluxtion.interpret(...)`, `compileAot(...)` and the Maven/Spring generation paths POST the graph model, under
your compiler sign-in, to the hosted Fluxtion compiler's `/v1` routes and receive the generated model or Java source back.
That is the normal build step; no local generator is published. The processor then runs in your JVM.

- **Sign-in:** run `mvn com.telamin.fluxtion:fluxtion-maven-plugin:1.3.5:login` once on your machine and approve in
  your browser; Maven, Gradle, JBang and a plain `main` then find the saved sign-in (`fluxtion-builder` 1.0.90 or
  later). In CI set `FLUXTION_API_TOKEN` from the secret store; `FLUXTION_COMPILER_URL` is needed only for a compiler
  other than the managed one, https://compiler.fluxtion-playground.dev. The [playground](https://fluxtion-playground.dev) generates for
  a signed-in browser. Without a sign-in a build that must generate stops before sending anything, with
  [FLX-1023](https://telaminai.github.io/fluxtion/troubleshooting/errors/FLX-1023/). Step by step:
  [Sign in to the compiler](https://telaminai.github.io/fluxtion/home/quickstart-aot/#1-sign-in-to-the-compiler).
  A credential is never accepted from a POM or other committed file.
- **The API-key route is retired.** The earlier marketplace API key, kept in a key file under `~/.fluxtion`, was
  retired on 2026-11-05. From `fluxtion-builder` 1.0.90 no key file is read, and signing in is the only way to
  generate.
- **Configured node instance field values, private fields included, are sent in clear text in the request
  body.** Each node's configured state is rendered as Java constructor/setter expressions, so a constructor-set
  `private String password` travels to the generator exactly like a threshold. Static, transient, synthetic and
  author-excluded fields are not captured, but that is not a secrecy guarantee: a value can still reach the
  model another way, for example through constructor arguments or custom serialization. **Do not put
  credentials or other secrets in node fields.** Supply them at runtime, after the processor is built: register
  a service with `dataFlow.registerService(new Service<>(...))` and receive it in the node through a
  `@ServiceRegistered` method, or hand the instance over with `dataFlow.injectInstance(...)`. Neither is part of
  the graph model, so neither is sent.
- **What else is sent:** for each node its variable name, class name, annotated callback method signatures,
  parent/child wiring, handled event types and filters; exported service signatures; the generation settings
  (package and class name, dispatch options, output directory paths); side-band metadata (model fingerprint,
  target language).
- **The credential travels only in the `Authorization` request header** (a bearer token), never in the body, and
  only over https (or plain http to this machine).
- **What is not sent:** your source files or method bodies (a string constant inside a handler method stays
  local), compiled classes, the GraphML/PNG renderings, the events you process at runtime, and audit records.
- **Old clients:** `fluxtion-builder` 1.0.9 on Maven Central (and 1.0.0 to 1.0.8) predates the hosted generator's
  wire format and fails against it; once the generator is redeployed such a client gets a readable "too old"
  message instead of a `ClassNotFoundException`. Use the BOM from the Fluxtion public repository.

---

## Documentation & Resources

*   **Docs site**: [https://telaminai.github.io/fluxtion/](https://telaminai.github.io/fluxtion/)
*   **Guides**:
    *   [Why Fluxtion?](docs-site/understand/benefits.md) - Deep dive into core concepts.
    *   [Event Processor Model](docs-site/rules/index.md) - Understanding the execution engine.
    *   [Reference Guide](docs-site/reference/dataflow.md) - Complete DSL documentation.
*   **Examples**: See [the examples catalogue](docs-site/test/examples.md) for runnable examples and checks.
*   **Build an application**: the [Java-authoring starter](https://fluxtion-playground.dev/start/scaffold?template=java-authoring)
    is the blank Java project: a Maven project with an empty graph to author in plain Java, whose processor runs in
    [Mongoose](https://github.com/telaminai/mongoose), the event server that supplies feeds, sinks, threads and admin
    ([Mongoose docs](https://telaminai.github.io/mongoose/)). Download it with
    `curl -L -o java-authoring.zip "https://fluxtion-playground.dev/start/scaffold?template=java-authoring" && unzip java-authoring.zip` (it unpacks to `java-authoring/`).
    The JBang quickstarts in the docs run single-file examples to explore the API; an application starts from this starter.

## Project Structure

Three open public artifacts:

*   **`fluxtion-runtime`** — the lightweight core runtime required to execute generated dataflows. JDK 17+ by default; agrona is a regular compile-scope transitive (agrona 2.x), so consumers targeting Java 8 / CheerpJ can exclude it and substitute `org.agrona:agrona:1.21.2` — the runtime's bytecode is binary-compatible across the two surfaces. See [`fluxtion-runtime/README.md`](fluxtion-runtime/README.md).
*   **`fluxtion-builder-api`** — the open DSL, authoring contracts, validation, replay, and annotation processors. It contains no graph-analysis or compilation engine implementation. See [`fluxtion-builder-api/README.md`](fluxtion-builder-api/README.md).
*   **`fluxtion-builder-api-all-java8`** — the Java 8-compatible authoring API/runtime bundle used by browser and embedded consumers.

## License

Fluxtion is dual-licensed: under the [GNU Affero General Public License v3.0 (AGPL-3.0)](./LICENSE), or under a commercial licence from Telamin, which lets you use it on Telamin's terms instead of the AGPL's. Commercial licences and support: see [telamin.com/licensing](https://telamin.com/licensing/).
