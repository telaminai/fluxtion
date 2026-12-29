# Inspect a run with the Analyser

<p class="lead">Open a log and its matching graph, then ask the assistant to show the record behind a decision.</p>

[![The assistant selects Ben's refused entry and the corresponding Door values](../assets/gym/2-why-was-ben-refused.png)](../assets/gym/2-why-was-ben-refused.png)

To reproduce the two versions, [download the gym project, export its audit and open its matching graph](../run/mongoose.md#download-and-build). The picture above retains the original recorded run.

## What you see

Ben has paid, but the recorded Door values say `inside: 2` and `REFUSED`. The assistant placed these three spotlights through the Analyser tools. The [gym story](../from-words-to-system.md#understand) follows the earlier record that explains why.

## Spotlight the evidence

With that log and view open, this is the real `analyser_spotlight` call used for the picture:

```json
{"targets": [
  {"target": "records:row:10",     "caption": "Record 10: Ben (m2) has paid and taps in"},
  {"target": "topology:node:door", "caption": "The door decides: REFUSED, full: 2 of 2 inside"},
  {"target": "detail:node:door",   "caption": "inside: 2, but only Ana is inside: she was counted twice"}
]}
```

## Find the project's instructions

Call `analyser_context` with the project open:

```json
{"sections": ["project"]}
```

It lists runbook names, descriptions and paths. The assistant reads and runs those files with its own tools and permissions; the Analyser never supplies runbook contents or controls the server. [Runbooks and saved analyses](https://telaminai.github.io/fluxtionauditlog-analyser/ai-and-runbooks/) explains the contract.

## Connect and investigate

| Task | Analyser-owned guide |
|---|---|
| Open a recorded example and learn the window | [Guided tour and sample project](https://telaminai.github.io/fluxtionauditlog-analyser/start/tour-and-sample/) |
| Prepare meaningful capture in the application | [Fluxtion audit authoring](audit.md) |
| Connect an assistant | [Connect an LLM](https://telaminai.github.io/fluxtionauditlog-analyser/connect-an-llm/) |
| Compare results with stated intent | [Check your criteria](https://telaminai.github.io/fluxtionauditlog-analyser/build/validate-intent/) |
| Interpret the record precisely | [Format specification](https://telaminai.github.io/fluxtionauditlog-analyser/format-spec/) |
| Follow source from a record | [Source navigation](https://telaminai.github.io/fluxtionauditlog-analyser/user-guide/source-navigation/) |

## What an assistant can do in the Analyser

MCP (Model Context Protocol) is the interface through which a compatible assistant discovers and calls the Analyser's tools. Enable **Settings → Assistant → External MCP/REST access**, then follow the [client connection guide](https://telaminai.github.io/fluxtionauditlog-analyser/connect-an-llm/). The public guide names Claude Code and Codex; a connection to another assistant depends on that client's MCP support and setup.

| Ask in words | Supported tools |
|---|---|
| Open a log and its matching graph | `analyser_open` |
| Find the project’s own instructions | `analyser_context` |
| Read values and add them up | `analyser_read`, `analyser_aggregate`; `analyser_series` for value series |
| Go to a record or focus on a node | `analyser_goto`, `analyser_topology` |
| Light up to six places together with numbered callouts | `analyser_spotlight` |
| Keep a finding on a record | `analyser_flag` |
| Write a report with evidence | `analyser_report` |
| Inspect the current view, chart a value or capture the window | `analyser_context`, `analyser_graph`, `analyser_screenshot` |

Spotlights must fit one visible view; incompatible targets are refused. They are temporary and clear on a click, Escape or a view change. Save lasting findings as flags or reports. File-writing tools follow the Analyser's configured exchange and permissions. The [public verb reference](https://telaminai.github.io/fluxtionauditlog-analyser/reference/verbs/) owns each tool's arguments and limits.

The [real spotlight call](../from-words-to-system.md#understand) behind Ben's picture shows this feature in use. The assistant writes the caption; the record supplies the displayed values. No annotation was drawn onto that image afterwards.

Begin with the build/version and capture coverage, then find the relevant input and decision values. Ask the assistant to cite record positions and distinguish observed values from its explanation. If the necessary field is absent, the right result is “cannot tell from this capture.”



## Good to know

- Match the build/graph and check capture coverage before drawing a conclusion; an absent value can mean “cannot tell”.
- Spotlights are temporary assistant annotations; the values are the record's. Save findings as flags or reports.
- Observe the [binary reader limitation](audit.md#read-in-recorded-order-and-check-coverage) for runtime 1.2.0 logs.
- Project edits, builds and server actions require the assistant's separate project tools and permissions.
