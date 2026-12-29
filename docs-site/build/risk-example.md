# The complete price and risk example

<p class="lead">Read the earlier price/risk example, including its cleanup callbacks and DSL branch, and check its four event traces.</p>

For the standalone project now linked from Home, start with [Your first processor](../start/first-processor.md). The recorded project below has additional callbacks and its original build setup.

[Download the complete project](../assets/examples/risk-project.zip), extract `risk-project`, and use JDK 21 and Maven. The archive includes the generated processor and its graph resources as well as the source below.

```sh
cd risk-project
mvn -DskipFluxtion clean test
```

This command compiles and tests the included processor without asking the hosted compiler to generate it. It passed on Java 21 with runtime **1.2.0**, compiler/builder **1.1.0**, BOM **1.1.0** and Maven plugin **1.3.5** on 29 December 2026: one test, no failures, errors or skips. Dependency downloads still need a connection on a fresh Maven cache.

**Keep the graph unchanged for this first check.** `-DskipFluxtion` bypasses generation; it does not check that changed declarations match the existing processor. The included POM is the original small scan setup. For a new or changed application, use the supported [staged Maven build](existing-maven.md) and [compiler sign-in](sign-in.md).

## What the test prints

<!-- risk-output -->

Price 10 and position 5 produce risk 50. The next trade adds 10 to the position, giving risk 150 and an alert. The final unchanged price answers false, so risk is not called again. The cleanup entries are included here. The test also checks that only the trade of 10 reaches the DSL sink.

## The Maven build

`pom.xml`:

<!-- risk-file:pom.xml -->

## Events and shared trace

### Tick.java

`src/main/java/demo/Tick.java`:

<!-- risk-file:src/main/java/demo/Tick.java -->

### Trade.java

`src/main/java/demo/Trade.java`:

<!-- risk-file:src/main/java/demo/Trade.java -->

### Log.java

`src/main/java/demo/Log.java`:

<!-- risk-file:src/main/java/demo/Log.java -->

### Price.java

`src/main/java/demo/Price.java`:

<!-- risk-file:src/main/java/demo/Price.java -->

### Position.java

`src/main/java/demo/Position.java`:

<!-- risk-file:src/main/java/demo/Position.java -->

### Risk.java

`src/main/java/demo/Risk.java`:

<!-- risk-file:src/main/java/demo/Risk.java -->

### Alert.java

`src/main/java/demo/Alert.java`:

<!-- risk-file:src/main/java/demo/Alert.java -->

### Graph.java

`src/main/java/demo/Graph.java`:

<!-- risk-file:src/main/java/demo/Graph.java -->

## The complete test

`src/test/java/demo/RiskTest.java`:

<!-- risk-file:src/test/java/demo/RiskTest.java -->

## After the first passing run

Change your acceptance test before changing the graph. Regenerate through the [Maven stages](existing-maven.md), compile the new processor, then rerun the test. The [rules](../rules/index.md) explain dispatch and cleanup; [four ways to write a graph](index.md) compares authoring routes.
