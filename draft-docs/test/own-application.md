# Test your own application

<p class="lead">Run a concrete output test, then write equally explicit expectations for your own inputs and results.</p>

From the public `fluxtion-examples` **v1.2.0** checkout, after `mvn clean package`:

```sh
mvn -pl compiler/aot-compiler -Dtest=PriceExampleTest test
```

## What you see

Four checks pass. The first runs the generated price processor and compares both printed lines to literal expected values. Another sets a skew of -5 and two levels, then checks bid/ask prices and sizes directly. The remaining two check the benchmark runner, including completion; they make no performance claim.

Open [PriceExampleTest.java](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0/compiler/aot-compiler/src/test/java/com/telamin/fluxtion/example/compile/aot/PriceExampleTest.java). The input ladder is fixed and the expected arrays are written explicitly.

## Check just the output contract

```sh
mvn -pl compiler/aot-compiler -Dtest=PriceExampleTest#commandLineShowsFixedSkewAndFourLevels test
```

Write the expected answer before running your implementation. Include each identifying key and check individual results; equal total counts can hide one missing result and one duplicate.

## Check state changes directly

```sh
mvn -pl compiler/aot-compiler -Dtest=PriceExampleTest#mergedGenerationRecipeExportsTheCalculatorServices test
```

This test changes skew and level limits through exported services and checks the resulting arrays. Use deterministic clocks and test services for your own boundary cases; pin the build, initial state and input order.

## Good to know

- Check application outputs as well as useful audit values; an empty match or an untraced node is not proof that work ran or was skipped. See [test criteria and coverage](../reference/limits.md#test-criteria).
- Include filter, trigger, cleanup, failure, time/reset and deployment boundaries from the [coverage table](../reference/limits.md#test-criteria).
- DSL/interpreted checks are opt-in and need compiler access; the generated price tests above do not. Follow [example prerequisites](examples.md#build-and-run).
- A passing worked case is not a proof for all future inputs. State pass, fail or cannot tell against each expected result.
