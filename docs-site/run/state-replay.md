# State, restart and replay

Runs inside your application, or in Mongoose: [choose deployment and resilience responsibilities](deployment-and-resilience.md).

<p class="lead">Check an application checkpoint that skips old file lines and processes newly appended ones.</p>

After the [interpreted-test prerequisites](../test/examples.md#build-and-run), run:

```sh
mvn -Pcheck-interpreted -pl sample-apps/state-checkpoint-demo -Dtest=StateCheckpointDemoTest test
```

## What you see

Two tests pass. One feeds `DEMO A` and `DEMO B`, saves position 2, reruns with no new output, appends `DEMO C`, and sees only line 3. The other checks that a malformed checkpoint is refused and left unchanged. These inputs live in temporary test directories.

The checked pipeline filters on the saved position, prints an accepted line, then stores its position:

<!-- checked:state -->

## Read from a file and select the checkpoint

The complete example accepts input and checkpoint paths as arguments. Its feed and services are:

<!-- checked:state-feed -->

It assumes an unchanged, append-only input file with a terminating newline. This feed reads from the beginning; the checkpoint filter skips old positions.

## Close resources after the run

<!-- checked:state-close -->

## Good to know

- Saving an offset and performing an effect are not one transaction here; design for crashes, retries and duplicates. See [recovery requirements](../reference/limits.md#recovery-reference).
- Replay needs the same build, starting state and input order, plus controlled clocks, randomness and services; set replay clocks after init.
- Audit records may omit input fields. Use a reconstructible input recording for reruns; Analyser **Replay** displays evidence rather than executing your application.
- Test corrupt/partial/incompatible state and effects accepted just before failure. [R12](../rules/index.md#r12) promises no rollback.
