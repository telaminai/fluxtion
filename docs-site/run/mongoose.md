# Host with Mongoose

<p class="lead">Start the gym application as a local server, inspect it in the console, and export its audit records.</p>

From the built gym project's directory, with Java 21:

<div class="run-choices"><section><h3>Do it yourself</h3><pre><code>./run-server.sh</code></pre></section><section><h3>Ask your assistant</h3><p>“Start the gym server, export its audit log and open it in the Analyser.”</p></section></div>


## What you see

The server opens its console at `http://127.0.0.1:8217` in this example. It shows `marketProcessor`, an input file, one processor agent and an output file. Use the [current host/runtime pair](../reference/versions.md#current-documentation-baseline).

[![Mongoose console showing the running gym processor and the full local authentication-disabled warning](../assets/gym/8-server-overview.png)](../assets/gym/8-server-overview.png)

[From words to a system](../from-words-to-system.md#run-on-a-server) walks through the application and the seven decisions it produced. These commands belong to that project's launcher; run them from its directory after building the jar.

## Connect your own application

In `config/server-config.yml`, change the processor supplier, input mapper and paths to match your project. These are the gym starter's declarations, with comments omitted.

### 1. Processor and its threads

<!-- gym-config:eventHandlers,agentThreads -->

`processor-agent` runs the processor; `feeds-agent` runs the input feed. Both use a sleeping idle strategy here.

### 2. Input

<!-- gym-config:eventFeeds -->

`broadcast: true` delivers to every processor on the server; `agentName` selects the feed's thread, not its recipients. `COMMITED` is the API's spelling. It resumes at the saved read pointer; the fixture tools reset that pointer for a fresh run.

### 3. Output

<!-- gym-config:eventSinks -->

Publish to the sink named `output`. This sink has no separate `agentName` in the file. It writes one JSON line per value to `data/run/output.txt`.

### How does the assistant know what to do?

1. Your project carries its own instructions: how to build, start, stop, export and deploy. They are ordinary files under version control, next to the scripts.
2. The Analyser tells the assistant which instructions the project has, through its MCP tool `analyser_context`.
3. The assistant reads them and runs the project's own scripts, **with the permissions you give it**.

The MCP tool shows the assistant which instructions and scripts your project has: their name, description and path. **It does not hand over their contents, and the Analyser never runs them or controls the server.** Instructions stay in your repository, where a person reviews every change. The Java starter has eight pointers, including `run-mongoose-server` and `host-operations`.

[Runbooks, glossary and saved analyses](https://telaminai.github.io/fluxtionauditlog-analyser/ai-and-runbooks/) explains how this works.

??? info "What the assistant receives: runbook pointers"

    This JSON fragment is from the public runbooks guide:

    ```json
    "runbooks": [
      {"name": "deploy",  "path": "ops/deploy.md",  "resolved": "/work/quote/ops/deploy.md",  "exists": true,  "from": "project",
       "note": "a pointer — read the file from the repository; the analyser stores no instructions and executes nothing"},
      {"name": "restart", "path": "ops/restart.md", "resolved": "/work/quote/ops/restart.md", "exists": false, "from": "project", "note": "…"}
    ],
    ```

These gym runs were started, exported and stopped by Claude, using the starter's scripts.

## Export while it runs

```sh
./export-audit.sh
```

The gym run exported `logs/audit-marketProcessor.yaml` with fourteen records: one log-control record and thirteen inputs. The server kept running. Open the exported file in the [Analyser](../observe/analyser.md).

## Stop the server

```sh
./stop-server.sh
```

The local check closed Chronicle capture and removed the server's registry entry.

## Good to know

- The console has sign-in disabled in this local example; enable authentication before making it available beyond the local setup. See [deployment](../from-words-to-system.md#deploy).
- The starter's normal port is 8181; this run used 8217 because 8181 was occupied. Keep paths, ports and JVM flags in the project's launcher and configuration.
- The console's **Replay** displays audit records; application reruns and restart recovery have [different requirements](state-replay.md).
- Feed/thread ownership, blocking plugins and resource closure are [host responsibilities](../reference/versions.md#host-compatibility). The gym check used one local machine; test remote deployment, load and failover separately.
