# Author with Spring

<p>Spring here means wiring the Fluxtion graph in XML. It is not a Spring Boot hosting guide.</p>

<p class="lead">Validate a Spring graph declaration, then generate and run the Java components it connects.</p>

Here is a short wiring excerpt from **Mongoose v1.3.1**. Constructor references declare which components a node depends on:

<!-- public-code:spring-wiring -->

`controlInputs` depends on `controlState`; `effectOutcomes` depends on both. The [complete public XML](https://github.com/telaminai/mongoose/blob/ce6b20c9eee62b19a63897303fd53bf3a47a2b63/src/main/fluxtion/control/control-processor.xml) also declares the state and selects the graph's nodes. This is an excerpt from that version, not a standalone application.

## Validate your declaration

In a Spring authoring project, read its `RUNBOOK.md`, then run its setup and validation scripts:

<!-- public-code:spring-validate -->

## What you see

Validation writes `target/fluxtion-validation.json`. Open it through **Sources → Open producer diagnostics…** in the Analyser. Findings identify declaration problems such as a selected bean that does not exist. “No findings” means the XML check passed; generate and test the application next.

Use the Analyser's [Spring authoring guide](https://telaminai.github.io/fluxtionauditlog-analyser/spring-authoring-getting-started/) to obtain a project. Its published walkthrough records starter **1.0.74**; keep the versions and scripts from your chosen download together. Spring is an authoring choice after either [starting route](../start/by-hand.md), not another installation route.

## Generate and run a standalone project

<!-- public-code:spring-generate -->

Implement the agreed business behaviour in the node classes before expecting business outputs. Generation needs [compiler sign-in](sign-in.md). Review reconciled source changes and test the outputs after each change.

## Host the Spring project

The hosted template uses its server launcher:

```sh
./run-server.sh
```

Follow that project's hosting runbook, then [inspect the running server and its records](../run/mongoose.md). The Analyser displays designs and evidence; your own tools perform builds and runs.

## Good to know

- Beans name components, constructor references declare dependencies, and `FluxtionSpringConfig.nodeBeans` selects nodes; read the [authoring contract](https://telaminai.github.io/fluxtionauditlog-analyser/spring-authoring/).
- Check event/service declarations against Java callbacks and inspect generated GraphML plus an actual run; a declaration view alone does not describe execution.
- Keep supplier classes in their jars and preserve implemented bodies during reconciliation; follow [Spring diagnostics](../reference/diagnostics.md) instead of deleting ownership records.
