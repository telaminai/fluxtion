# Author with AI

<p class="lead">Give the assistant one business change, agree the expected result, and inspect what actually happened.</p>

A real request from the gym example:

> Someone taps in twice at the door. What does the system do? Show me in the record.

[![The assistant links Ana's repeated entry to the recorded door decision](../assets/gym/3-ana-counted-twice.png)](../assets/gym/3-ana-counted-twice.png)

## What you see

The first version admitted Ana twice. The assistant pointed to record 9 and the logged count of two. [The complete conversation](../from-words-to-system.md#understand) shows how a later request changed the rule and how the same input was checked again. [Download and run both published gym versions](../run/mongoose.md#download-and-build) to inspect the source, expected decisions and server audit yourself.

## Start with the project's instructions

In the Java authoring starter:

```sh
tools/context.sh
```

Have the assistant read `CLAUDE.md` or `AGENTS.md` first. The context script identifies the graph builder, mapper, file map and helper API. Give it the event types, relevant state, expected decisions, inputs and independently chosen outputs.

The Analyser's `analyser_context` tool lists the project's instruction names, descriptions and paths. The assistant reads those files and runs the scripts with its own permissions; the Analyser does neither. See [runbooks and project instructions](https://telaminai.github.io/fluxtionauditlog-analyser/ai-and-runbooks/).

## Check the unchanged starter first

```sh
mvn package
bash tools/fixture.sh data/input.txt data/example-expected.txt
```

These are the Java starter's first-run commands. Its fixture checks six word-count outputs. For your change, agree new inputs and expected results first, then follow the project's current build and fixture instructions. Keep expected and actual output separate.

## Good to know

- Resolve ambiguous rules before coding; include refusals, unchanged input and restart where they matter. You own acceptance criteria.
- A graph change can require regeneration and sign-in; a method-body change may not. Follow the [generation contract](compile.md), not a guess based on an added field.
- Fixture tools can reset saved state: work on a project copy when needed, and keep credentials out of prompts and graph configuration.
- Keep build versions, inputs, expectations and audit records together; [test your application](../test/own-application.md) beyond the worked day.
