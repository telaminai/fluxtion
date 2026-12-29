# Examples you can run

<div class="examples-catalogue"></div>

<p class="lead">Build the public examples and check their outputs before adapting one for your application.</p>

## Start with the new complete projects

The published **v1.2.0-docs.1** additions have complete source, generated processors, request stamps and tests. Choose a page for the exact module commands:

| Project | What its test checks |
|---|---|
| [Your first processor](../start/first-processor.md) | Four inputs and eight output lines, including the unchanged-price branch |
| [Generated lifecycle host](../run/embedding.md) | One init, start, event, stop and teardown, in order |
| [Host event cycle](../run/events.md#run-a-host-action-in-an-event-cycle) | Successful action, host/node exceptions and discarded queued work |
| [Spring XML](../build/spring.md) | Selected beans, shared reference, omitted handler and exact greeting |
| [Supplier jar](../build/vendor-components.md) | Two artifact versions and their different outputs |
| [Five-second grouped sum](../build/groups.md#sum-each-key-over-a-time-window) | One scheduled tick and the exact per-key sum; explicitly opt-in |
| [Gym server, v1/v2](../run/mongoose.md) | Seven decisions, live audit export and clean stop; mongoose-examples v1.4.0-docs.1 |

Fresh public-source default builds passed **17** tests for Fluxtion examples and **31** for Mongoose examples, with no failures, errors or skips. These used Java 21 and a warm dependency cache, without hosted generation or sign-in. The standalone first processor is independently copyable; the other modules need their repository root.

The five-second DSL test is outside those default counts. Its acceptance check used local checking infrastructure; the documented public command requires compiler sign-in and one model construction. The older catalogue and its recorded test counts below remain tied to **v1.2.0**, so they do not claim a new run of every interpreted example on the additions tag.

## Run the original catalogue

In the [v1.2.0 examples checkout](https://github.com/telaminai/fluxtion-examples/tree/v1.2.0), with JDK 21 and Maven 3.9+:

```sh
mvn clean package
```

## What you see

The default build passes 12 service-free checks and reuses four committed generated processors. It needs no compiler sign-in. A fresh dependency cache downloads libraries. The release also has a separate 107-test opt-in run, with no failures, errors or skips.

## Run a generated processor

<!-- checked-run:embed -->

It prints the input and output price ladders. For the newer complete lifecycle host and its own commands, see [embedding](../run/embedding.md).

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
