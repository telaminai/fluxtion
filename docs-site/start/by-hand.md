# By hand with Java and Maven

<p class="lead">Build the starter’s included processor, then check a result you can work out yourself.</p>

For a small standalone project with every Java file and its test, start with [Your first processor](first-processor.md). The scaffold route below adds project tooling and Mongoose hosting around an included word-count example.

Use a JDK (21 or later). The starter includes a Maven wrapper.

## 1. Get the Java starter

[Download Java authoring (Mongoose)](https://fluxtion-playground.dev/start/scaffold?template=java-authoring&artifact=my-fluxtion-app), extract it and open `my-fluxtion-app` in your editor. The name of the template does not require you to start a server for this first check.

Keep the example graph and POM unchanged. The archive includes the processor generated from that graph, so this first build can reuse it without compiler sign-in.

## 2. Build the included project

From the extracted project directory:

```sh
./mvnw package
```

The checked first build reused the included processor without compiler sign-in. Next, check the example's output with the fixture below.

The archive includes `mvnw` for a POSIX shell and `mvnw.cmd` for Windows. The [recorded checks](../test/evidence.md#java-scaffold) ran on macOS; Windows and Linux execution were not checked.

## 3. Check the six outputs

With Bash and Python 3 available:

```sh
bash tools/fixture.sh data/input.txt data/example-expected.txt
```

The fixture runs in process. Its six expected lines are:

```json
{"word":"apple","count":1}
{"word":"pear","count":1}
{"word":"apple","count":2}
{"word":"fig","count":1}
{"word":"pear","count":2}
{"word":"apple","count":3}
```

Read the values as well as the pass message: each word’s count increases independently. This checks the included example, with those inputs. It does not validate every rule or your future application.

## 4. Understand the graph before changing it

Read the starter’s node classes and builder. If you use an assistant, have it read the included `AGENTS.md` or `CLAUDE.md` first; both direct it to the project’s own instructions.

Changing the graph requires regeneration on the hosted compiler and a one-time browser-approved sign-in. Follow the [compiler sign-in instructions](../build/sign-in.md) when you are ready for that step.

## Versions and evidence

The starter renewed on **30 December 2026** uses BOM **1.1.2**, runtime **1.2.0**, builder/compiler **1.1.0**, Maven plugin **1.3.5**, Mongoose **1.4.0** and its managed plugins **1.4.1**. Keep these included versions together.

The signed-out check used Java **21.0.5** and Maven **3.9.9** on macOS **27.0.1** (Apple silicon), starting with an empty dependency cache. It invoked Maven directly; the supplied wrapper selects the same Maven version. The build reused the included processor, and the in-process fixture matched all six expected lines. A separate upgrade check changed only the previous starter's BOM and plugin version numbers; it also built and ran signed out. [Recorded checks and their scope](../test/evidence.md#java-scaffold) keep these results separate from the earlier real-server run.

[Understand what Fluxtion does →](../understand/what-fluxtion-does.md) · [Read the execution rules →](../rules/index.md)

On GitHub: [examples](https://github.com/telaminai/fluxtion-examples), [Mongoose](https://github.com/telaminai/mongoose) and [report an issue](https://github.com/telaminai/fluxtion/issues).
