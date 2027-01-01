# Host with Mongoose

<div class="example-page"></div>

<p class="lead">Download the gym application, run both versions as local servers, and export their audit records.</p>

Ana, Ben and Cleo visit a gym with room for two. The first version counts Ana's second entry twice and wrongly refuses Ben; the corrected version recognises that Ana is already inside. These are the fictional people and thirteen inputs from [From words to a system](../from-words-to-system.md).

Which part Mongoose takes on, and what stays with your application: [Deployment and resilience](deployment-and-resilience.md).

For a processor that wakes without an input feed, use the separate [native Mongoose timer example](timers.md#run-it-in-mongoose).

## Download and build

Use **Java 21, Maven and Bash**. [Download mongoose-examples v1.4.0-docs.2](https://codeload.github.com/telaminai/mongoose-examples/zip/refs/tags/v1.4.0-docs.2) and extract the whole repository. Keep the root POM: `gym-audit-story` uses it as its parent. From the repository root:

```sh
mvn -f gym-audit-story/pom.xml clean package
bash gym-audit-story/run-server.sh v1 gym-audit-story/v1/target/demo-run
```

The included generated processors and stamps are reused without compiler sign-in. The server stays in that terminal. A new run directory is required each time, with an existing parent; choose another name if `demo-run` already exists.

## Read the decisions and export

In another terminal, from the same repository root:

```sh
cat gym-audit-story/v1/target/demo-run/output.txt
bash gym-audit-story/export-audit.sh v1 gym-audit-story/v1/target/demo-run
```

Wait for all **seven decisions** before exporting the whole day. Export keeps the server running and writes `audit-export.yaml` inside the run directory. The complete export has fourteen records: one control record followed by thirteen business inputs.

| Decision | First version | Corrected version |
|---|---|---|
| 3: Ana taps again | Admitted and counted twice | Refused: already inside |
| 4: Ben enters | Refused: full | Admitted |

The other five decisions are identical. The [published input and expected-output files](https://github.com/telaminai/mongoose-examples/tree/v1.4.0-docs.2/gym-audit-story/v1/src/main/resources/gym) let you inspect the whole day.

## Open the matching log and graph

Open these two files in the [Analyser](../observe/analyser.md):

```text
gym-audit-story/v1/target/demo-run/audit-export.yaml
gym-audit-story/v1/src/main/resources/com/acme/gym/generated/GymProcessor.graphml
```

Record 9 is Ana's second tap; record 10 is Ben's entry. The Analyser counts from zero. Because the control record comes first, those indexes match the event numbers in this day. Keep the graph and audit from the same variant.

With an assistant connected to the Analyser and access to the downloaded repository, ask: **“Start the gym server, export its audit log and open it in the Analyser.”** The assistant reads and runs the project's own instructions with the permissions you grant. The Analyser displays records; it does not run the scripts or control the server. [Connect an assistant](https://telaminai.github.io/fluxtionauditlog-analyser/connect-an-llm/).

## Stop, then run the correction

```sh
bash gym-audit-story/stop-server.sh v1 gym-audit-story/v1/target/demo-run
```

Repeat the start, read, export and stop commands with **v2** in place of v1, using its new run directory and matching graph. Run the variants separately: they use the same class names.

The example's `ClosingWebAdminService` explicitly closes the local listener at stop. [Recorded server checks](../test/evidence.md#gym-server) cover the decisions, export and shutdown.

## Understand the host configuration

The [complete server configuration](https://github.com/telaminai/mongoose-examples/blob/v1.4.0-docs.2/gym-audit-story/host/src/main/resources/gym/server.yml) declares:

| Setting | Meaning in this example |
|---|---|
| `gymProcessor` on `processor-agent` | The generated application, supplied by `GymProcessorSupplier` |
| `input` on `feeds-agent` | A file feed, mapped by `AppLineMapper`, with broadcast delivery |
| `output` | A JSON-line file sink |
| Chronicle audit capture | Automatic capture for `gymProcessor` |
| `127.0.0.1`, port `0` | A loopback-only admin listener on an available port |

The host substitutes paths into `@INPUT@`, `@OUTPUT@` and `@AUDIT@`, and records the selected admin URL in `ready.json`. Keep those paths and lifecycle operations in the project's scripts. `COMMITED` is the feed API's spelling; this example requires a fresh run directory because a saved read pointer alone is not a membership checkpoint.

The [original story screenshots](../from-words-to-system.md#run-on-a-server) show the earlier capture's `marketProcessor` and port 8217. This published bundle uses `gymProcessor` and an allocated port; its tested inputs and seven decisions match that story, while its host setup differs.

## Versions and limits

The published tag uses runtime **1.2.0**, compiler **1.1.0** and Mongoose **1.4.0**; see the [current dependency set](../reference/versions.md#current-documentation-baseline). The full [example README](https://github.com/telaminai/mongoose-examples/blob/v1.4.0-docs.2/gym-audit-story/README.md) owns the commands and supported changes.

This is a local demonstration. Unknown entry is refused, but an unmatched leave still says LEFT. It has no saved membership state, restart recovery, exactly-once guarantee or remote authentication. Test deployment, load and recovery separately. The console's Replay displays records; [application reruns](state-replay.md) have additional requirements. Graph changes require sign-in and can generate both variants; unchanged builds use neither hosted generation nor sign-in.
