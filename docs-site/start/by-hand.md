# By hand with Java and Maven

<p class="lead">Build the starter’s included processor, then check a result you can work out yourself.</p>

For a small standalone project with every Java file and its test, start with [Your first processor](first-processor.md). The scaffold route below includes more project tooling and has its own recorded versions.

Use a JDK (21 or later) and Maven.

## 1. Get the Java starter

[Download Java authoring (Mongoose)](https://fluxtion-playground.dev/start/scaffold?template=java-authoring&artifact=my-fluxtion-app), extract it and open `my-fluxtion-app` in your editor. The name of the template does not require you to start a server for this first check.

Keep the example graph and POM unchanged. The archive includes the processor generated from that graph, so this first build can reuse it without compiler sign-in.

## 2. Build the included project

From the extracted project directory:

```sh
mvn package
```

The build reports reuse of the included processor and one passing test.

The archive also includes `./mvnw package` on macOS/Linux and `.\mvnw.cmd package` on Windows; the [recorded route](../test/evidence.md#java-scaffold) uses installed Maven.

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

Keep the starter's included versions together. Its [versions, platform and recorded results](../test/evidence.md#java-scaffold) are on the evidence page; they differ from the newer first processor.

[Understand what Fluxtion does →](../understand/what-fluxtion-does.md) · [Read the execution rules →](../rules/index.md)

On GitHub: [examples](https://github.com/telaminai/fluxtion-examples), [Mongoose](https://github.com/telaminai/mongoose) and [report an issue](https://github.com/telaminai/fluxtion/issues).
