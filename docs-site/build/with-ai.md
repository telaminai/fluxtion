# Change an application with AI

<p class="lead">Give the assistant one business change, agree the expected result, and inspect what actually happened.</p>

This page is about changing an application you already have. **New here?** [Start with Claude on a Mac](../start/with-claude.md), or use the [Java and Maven route](../start/by-hand.md). **Building from scratch?** [From words to a system](../from-words-to-system.md) goes through a complete application step by step.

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

## Change, run and compare

1. **Ask what happens today and see the record.** In the gym's first version, Ana taps in twice: record 9 shows a count of two.
2. **Agree the new rule and expected results before changing code.** Include refusals and cases that should stay unchanged. The corrected gym rule admits a member only once.
3. **Change, build and run the same inputs again.** Follow the project's build instructions and [generation contract](compile.md). The gym's method-body change reused its processor; changing graph inputs can require generation and compiler sign-in.
4. **Compare before and after.** Check the intended differences and the decisions that should remain unchanged. Keep expected output separate from actual output.
5. **You accept the change.** Keep the build, inputs, expected results and audit records together. A passing worked day is not acceptance for every possible input.

For the unchanged starter's first build and fixture check, follow [Start with Java and Maven](../start/by-hand.md).

## Good to know

- Resolve ambiguous rules before coding; include refusals, unchanged input and restart where they matter. You own acceptance criteria.
- A graph change can require regeneration and sign-in; a method-body change may not. Follow the [generation contract](compile.md), not a guess based on an added field.
- Fixture tools can reset saved state: work on a project copy when needed, and keep credentials out of prompts and graph configuration.
- Keep build versions, inputs, expectations and audit records together; [test your application](../test/own-application.md) beyond the worked day.
