# Your first processor

<div class="example-page"></div>

<p class="lead">Track a price and a position, calculate their risk, and alert when it exceeds 100.</p>

Price and position feed risk; risk feeds alert. You write those relationships and each component's logic. The generated Java supplies the calls.

## Download and run

Use **Java 21 and Maven**. [Download the v1.2.0-docs.3 examples](https://codeload.github.com/telaminai/fluxtion-examples/zip/refs/tags/v1.2.0-docs.3), extract the archive, and copy the whole `getting-started/first-processor` folder into an empty directory. It has its own POM and needs no parent project. From that copied folder:

```sh
mvn clean package
mvn exec:java -Dexec.mainClass=com.acme.first.Main
```

The included test checks these eight output lines:

```text
price
risk
position
risk
position
risk
alert 150.0
price
```

The four inputs are price 10, trade 5, trade 10, then price 10 again. The position reaches 15, so risk reaches 150.0. The final unchanged price still runs its handler, but produces no further risk calculation.

The generated processor and matching [saved fingerprint](../build/compile.md#saved-fingerprint) are included. This unchanged build reuses them without compiler sign-in or a hosted generation; a fresh machine may download dependencies. Do not edit the generated files by hand.

## It did not run: why?

After price 10 and the first trade of 5, the position is 5 and risk is **50**. `Risk.calc()` returns `false` because 50 does not exceed its limit of 100, so `Alert.fire()` is not called. This is [R6: answers control propagation](../rules/index.md#r6), with Alert activated by its parent under [R8](../rules/index.md#r8).

In the public generated [`RiskProcessor.handleEvent(Trade)`](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.3/getting-started/first-processor/src/main/java/com/acme/first/generated/RiskProcessor.java#L420-L432), line 426 saves `risk.calc()` into `isDirty_risk`; line 429 calls Alert only if `guardCheck_alert()` is true. That [guard returns `isDirty_risk` at line 855](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.3/getting-started/first-processor/src/main/java/com/acme/first/generated/RiskProcessor.java#L854-L856). Here it is false. The console output and generated source explain this case. [See your first processor run](first-run.md) adds an invocation log and shows both trades in the Analyser.

## Read the complete files

These are the authored files from the [published standalone project](https://github.com/telaminai/fluxtion-examples/tree/v1.2.0-docs.3/getting-started/first-processor). Java sources are under `src/main/java/com/acme/first/`; the test is under `src/test/java/com/acme/first/`.

### Events: Tick.java and Trade.java

<!-- public-code:first-tick -->

<!-- public-code:first-trade -->

### Inputs: Price.java and Position.java

<!-- public-code:first-price -->

<!-- public-code:first-position -->

### Calculation: Risk.java

<!-- public-code:first-risk -->

`@OnTrigger` makes `calc` a callback activated by its dependencies. In this graph, a true answer passes work on; a false answer stops that branch. The [execution rules](../rules/index.md) give the general conditions.

### Response: Alert.java

<!-- public-code:first-alert -->

### Relationships: Graph.java

<!-- public-code:first-graph -->

### Host: Main.java

<!-- public-code:first-main -->

### Check: RiskTest.java

<!-- public-code:first-test -->

### Build: pom.xml

To reproduce this example, use the [complete versioned POM](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.3/getting-started/first-processor/pom.xml). [Maven integration](../build/existing-maven.md#complete-generation-plugin-block) owns the copyable plugin block and explains its phase order.

The generated calls are in [`generated/RiskProcessor.java`](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.3/getting-started/first-processor/src/main/java/com/acme/first/generated/RiskProcessor.java). Start at `handleEvent(Tick)` and `handleEvent(Trade)`. The plugin also recreates an optional Java resource copy and graph picture; those build outputs are ignored by Git.

## Change the calculation

In `Risk.calc()`, change `price.last * position.pos` to `price.last * position.pos * 2`, then run `mvn package`. The processor is reused without sign-in. The test fails on `alert 300.0` instead of `alert 150.0`: the test has caught your changed result. Restore the calculation and run `mvn package` again.

## Change the configured limit

In `Risk.java`, change `public double limit = 100` to `public double limit = 200`, then run `mvn package`. Signed out, the build stops with **FLX-1022** because the configured graph no longer matches its generated code. The limit is graph configuration; `value` is transient runtime state.

If 200 is the behaviour you want, agree the new expectation: risk remains 150.0 and no alert should print. Remove `"alert 150.0",` from the test's expected list, then:

```sh
mvn fluxtion:login
mvn -DskipTests package
mvn clean package
mvn exec:java -Dexec.mainClass=com.acme.first.Main
```

Approve the browser sign-in with your account. Use installed `mvn` here even if a diagnostic suggests `./mvnw`. The first package generates the changed processor **after compilation**; the second compiles it and runs the updated test. Do not run the first build's stale jar. No force-regeneration switch is needed.

This changed-limit exercise requests one hosted generation, followed by reuse. For the pipeline used by the larger examples, see [staged generation](../build/compile.md#staged-build).

The recorded signed-in run on **29 December 2026** generated the changed processor, then reused it on the clean build. The updated test passed: one test, no failures, errors or skips. The main printed these seven lines, with no alert:

```text
price
risk
position
risk
position
risk
price
```

That run used an existing valid sign-in; it did not repeat browser authorisation. The [recorded check](../test/evidence.md#first-processor) gives its versions and scope.

## Versions and evidence

The project pins runtime **1.2.0**, builder/compiler **1.1.0** and plugin **1.3.5**. For a new application, use the [current Maven configurations](../build/existing-maven.md) instead of changing one version in this example. [Recorded checks and their scope](../test/evidence.md#first-processor) are collected on the evidence page.

The example source is [GPL-3.0-only](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.3/LICENSE). [Licence and cost](licence-and-cost.md) explains the separate product terms. Test your own changes against explicit expected results; this example establishes these four inputs.

Next: [open the graph and audit log together](first-run.md) to see which calls ran and ask an assistant to point to the evidence.
