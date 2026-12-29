# Start with Claude on a Mac

<p class="lead">Describe your business rules. Build a small application. Investigate its results together.</p>

Claude can help turn your rules into components while Fluxtion compiles their coordination. The Analyser puts the graph and recorded decisions on your screen: ask Claude to highlight the record behind a claim, change one rule and compare a fresh run with the same input, or hand the run to someone else in an evidence bundle.

This is the first small step in [From words to a system](../from-words-to-system.md), the full build-and-check loop.

Automatic setup is for macOS; on Windows and Linux, [start by hand](by-hand.md).

## 1. Install, then ask

With Claude Code installed and signed in, open it in a new project folder. Enter:

```text
/plugin marketplace add telaminai/claude-plugins
/plugin install fluxtion-analyser@telamin
```

Follow any reload instruction, then say:

> Set up the Fluxtion Analyser and connect it to this assistant. I want to sign in for builds as well.

Claude explains the downloads and local changes, then asks whether to proceed, proceed without compiler sign-in, or stop. Setup can obtain Java and JBang if needed. Approve sign-in in the browser if you want to generate changed graphs; viewing a log and running the starter's unchanged example do not need it.

## 2. Confirm the connection

If Claude asks you to reconnect, enter:

```text
/mcp reconnect plugin:fluxtion-analyser:fluxtion-analyser
```

Then ask:

> What is open in the Analyser? Use this plugin's own analyser_context tool and confirm that it returns ok: true.

Check that its answer matches your window. An empty project is fine. Installed is not the same as connected. The plugin supplies the connection; there is no need to register Claude Code again through the app's Set up AI menu.

## 3. Get a project and run its example

> Create a new project from the Java authoring starter. Read its CLAUDE.md, run tools/context.sh and follow the project's instructions. Build and run the included example unchanged before making any changes.

You can also invoke `/fluxtion-analyser:new-project`. Restart Claude Code inside the downloaded project folder so it discovers the project skills: `fluxtion-java-graph`, `load-audit-log`, `mongoose-config`, `point-at-the-fault` and `run-mongoose-server`.

The starter documents these commands, from the project directory:

```sh
./mvnw package
bash tools/fixture.sh data/input.txt data/example-expected.txt
```

The small example counts words. Ask Claude to show the six expected and actual outputs. The [recorded manual trial](by-hand.md#3-check-the-six-outputs) shows what a successful first check looks like; it used installed Maven instead of bootstrapping the wrapper.

## 4. Describe the first useful slice

> Only paid members may enter, and no more than two people may be inside. A refused check-in must explain why and must not increase visits. Ask about ambiguous rules, show the proposed design, and predict a few outcomes before implementing it.

Agree what paid means, what a repeated arrival does and how a departure changes occupancy. Begin with that small slice. Keep the agreed rules and expected results with the project. [Why describing outcomes helps](../understand/why-with-ai.md#describe-outcomes-not-classes).

## 5. Check the result together

Predict first: two paid members enter, a third is refused, someone leaves, then the third can enter. Agree the exact inputs and expected outputs before running. Then ask:

> Build the change and run the agreed examples. Compare every result with its prediction. Open the fresh audit with its matching graph and highlight the record for each decision. If a value was not recorded, say that we cannot tell.

The application needs to record payment status, occupancy, visits and refusal reasons. A passing build is one check; correct decisions are another. Ask for an evidence bundle when you want another person to inspect the same run. The prompts here are suggestions for your own project. In the recorded gym walkthrough, a repeated tap made Ben look like a third person: [see the Analyser picture of his refusal](../assets/gym/2-why-was-ben-refused.png), then [follow the question and correction](../from-words-to-system.md#understand).

## 6. Keep going

[Read the execution rules](../rules/index.md), [understand why AI fits](../understand/why-with-ai.md), then [test your own application](../test/own-application.md). For subsequent changes, use [Author with AI](../build/with-ai.md).

!!! info "Versions and evidence"
    The public plugin checked on 29 December 2026 is **0.1.9**, with setup for Analyser **1.42.3**. The public catalogue and downloaded Java starter agree on the five skills above. The [starter trial](by-hand.md#versions-and-evidence) records its own versions; The full installation and compiler sign-in journey were not repeated in that check. Use the [plugin's setup and recovery guide](https://github.com/telaminai/claude-plugins/tree/main/fluxtion-analyser) for connection problems and current releases.
