# Author with Spring

<div class="example-page"></div>

<p class="lead">Describe components in XML, select the graph's nodes, then run the generated Java.</p>

Spring here is a graph-authoring tool. The generated host runs without a Spring application context.

## Run the example

From the [v1.2.0-docs.1 examples checkout](https://github.com/telaminai/fluxtion-examples/tree/v1.2.0-docs.1), with Java 21 and Maven:

```sh
mvn -pl compiler/spring-xml-graph -am clean package
mvn -pl compiler/spring-xml-graph exec:java -Dexec.mainClass=com.acme.springdemo.SpringGraphMain
```

The output is `Hello DEMO`. The shipped processor is reused without compiler sign-in or hosted generation.

## Declare and select the beans

`src/main/resources/greeting.xml` creates three beans:

<!-- public-code:spring-xml -->

The `ref="prefix"` constructor argument wires `greeting` to `prefix`. The graph builder explicitly selects two beans:

<!-- public-code:spring-graph -->

`unselected` has a handler, but is not part of this graph and produces no output. `SpringGraphTest` checks the selected names, shared reference, omitted bean and exact output. The context can close here because these beans own no live resources; resource-owning beans need an explicit ownership policy.

## Run the generated class

<!-- public-code:spring-host -->

The [complete project](https://github.com/telaminai/fluxtion-examples/tree/v1.2.0-docs.1/compiler/spring-xml-graph) includes Java components, POM, generated source, request stamp and test. Changing the selected graph requires the project's `-Pregen` profile, [compiler sign-in](sign-in.md) and potentially one generation. Do not edit generated source by hand.

## Validate a larger declaration

This small example uses ordinary Spring bean references and explicit Java selection. The Analyser's [Spring authoring contract](https://telaminai.github.io/fluxtionauditlog-analyser/spring-authoring/) also describes `FluxtionSpringConfig.nodeBeans`, declaration validation and reconciliation. Follow the chosen project's own scripts and [diagnostics](../reference/diagnostics.md); the small project's commands above do not assume those extra tools.

Inspect the generated graph and test a run after wiring changes. Keep supplier-owned classes in their jars. For hosting, choose [plain Java](../run/embedding.md) or [Mongoose](../run/mongoose.md); this page does not provide a Spring Boot host.

## Versions and evidence

Runtime **1.2.0**, compiler **1.1.0**, examples tag **v1.2.0-docs.1**. The complete module's clean and unchanged second builds and main were checked; its output/wiring test is included in the published tag's 17-test default build.
