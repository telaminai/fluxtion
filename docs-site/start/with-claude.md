# Start with Claude on a Mac

<p class="lead">Describe your business rules. Build a small application. Investigate its results together.</p>

Claude can help turn your rules into components while Fluxtion compiles their coordination. The Analyser puts the graph and recorded decisions on your screen: ask Claude to highlight the record behind an explanation, change one rule and compare a fresh run with the same input, or hand the run to someone else in an evidence bundle.

This is the first small step in [From words to a system](../from-words-to-system.md), the full build-and-check loop.

For Linux, Windows or another assistant, see the [Java and Maven route](by-hand.md); its recorded build was checked on macOS.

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

After setup changes the bridge or removes an old connection, plugin **0.1.11** asks for one restart. Enter `/exit`, then run `claude --continue` in the same folder and profile. Ask:

> What is open in the Analyser? Use this plugin's own analyser_context tool and confirm that it returns ok: true.

On a later day, if the Analyser was closed, open it through setup and reconnect when asked:

```text
/mcp reconnect plugin:fluxtion-analyser:fluxtion-analyser
```

Then ask for the same connection check. Its answer should match your window; an empty project is fine. Installed is not the same as connected. The plugin supplies the connection; there is no need to register Claude Code again through the app's Set up AI menu.

<span id="3-get-a-project-and-run-its-example"></span>
<span id="4-describe-the-first-useful-slice"></span>

## 3. Describe a small project

This was the actual request in a first conversation on **29 December 2026**:

> Create a small Fluxtion project in a new folder here. It reads prices and warns when a price is more than 5 per cent above the previous price of the same share. Before you write code, show me five example prices with the result you expect, and wait for my yes. Then build it, run it, and show me in the Analyser why the first warning was given.

Start with a similarly small rule of your own. Agree the example inputs and expected decisions before implementation, and keep them with the project. You can also invoke `/fluxtion-analyser:new-project` to begin with the Java authoring starter. [Why describing outcomes helps](../understand/why-with-ai.md#describe-outcomes-not-classes).

<span id="5-check-the-result-together"></span>

## 4. Investigate the first warning

The assistant explained the recorded decision in three parts:

1. **The price:** ABC arrives at 111.30 (record 4).
2. **The comparison:** `priceChange` finds that the previous ABC price was 105.00, a rise of 6%.
3. **The decision:** `priceJumpWarning` works out that 5% above 105.00 is 110.25. As 111.30 is higher, it logs `warning: true`.

[![The assistant marks the price record, the comparison with 105.00, and the warning above 110.25.](../assets/start/first-real-conversation-2026-12-29.webp)](../assets/start/first-real-conversation-2026-12-29.webp)

*The recorded conversation used plugin **0.1.10** and Analyser **1.43.0**. The three blue marks were placed by the assistant through the Analyser. Open the picture to inspect the values.*

This is one conversation, not a promise of the same result in every session. Compare your own outputs with the agreed examples, and check the captured values behind an explanation. If a needed value was not recorded, the answer may be that we cannot tell. Keep the audit with its matching build and graph when you hand the run to someone else.

<span id="6-keep-going"></span>

## 5. Keep going

[Read the execution rules](../rules/index.md), [understand why AI fits](../understand/why-with-ai.md), then [test your own application](../test/own-application.md). For subsequent changes, use [Change an application with AI](../build/with-ai.md).

Use the [plugin's setup and recovery guide](https://github.com/telaminai/claude-plugins/tree/main/fluxtion-analyser) for connection problems and current releases. The [manual starter check](by-hand.md#versions-and-evidence) records that route's versions and results separately.

## Next

Follow [From words to a system](../from-words-to-system.md) to build a whole application, then [Change an application with AI](../build/with-ai.md) for later changes.
