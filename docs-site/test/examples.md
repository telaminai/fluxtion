# Examples you can run

<div class="examples-catalogue"></div>

<p class="lead">Build the public examples and check their outputs before adapting one for your application.</p>

In the [v1.2.0 examples checkout](https://github.com/telaminai/fluxtion-examples/tree/v1.2.0), with JDK 21 and Maven 3.9+:

```sh
mvn clean package
```

## What you see

The default build passes 12 service-free checks and reuses four committed generated processors. It needs no compiler sign-in. A fresh dependency cache downloads libraries. The release also has a separate 107-test opt-in run, with no failures, errors or skips.

## Run a generated processor

<!-- checked-run:embed -->

It prints the input and output price ladders; [embedding](../run/embedding.md) shows the code and expected changes.

## Build and run

The [repository README](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0/README.md) owns setup. **DSL/interpreted examples need [compiler sign-in](../build/sign-in.md)** and normally one model-service call when they build a graph. Running a committed generated AOT processor needs no sign-in.

For one interpreted output test:

```sh
mvn -Pcheck-interpreted -pl reference -Dtest=GroupingExamplesTest#countResetsEachKey test
```

To opt into the full interpreted suite:

```sh
mvn -Pcheck-interpreted test
```

The full examples suite makes approximately 96 model constructions before caching or retries. Select a small test when learning. The JUnit teaching module has eight opt-in checks and no main method; run it with `-Pcheck-interpreted -pl sample-apps/junit-testing-demo test`.

## Choose an example

The 76 entry points below come from the repository's own `EXAMPLES.md`; each links a source file and names its output/effect check. For each command, start at the checkout root, change to the named module, then run Maven there so relative data paths resolve correctly.

<!-- examples:catalogue -->

## Good to know

- The default build and interpreted profile exercise different paths; choose the profile deliberately and keep the tag's dependency versions together.
- Benchmark runner tests check harness execution, not a speed claim; use [performance evidence](../reference/performance.md) for dated measurements.
- Tests establish their named cases. Add the [boundary cases your application needs](own-application.md).
