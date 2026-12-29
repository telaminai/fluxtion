# By hand with Java and Maven

<p class="lead">Build the starter’s included processor, then check a result you can work out yourself.</p>

Use a JDK (21 or later) and Maven.

## 1. Get the Java starter

[Download Java authoring (Mongoose)](https://fluxtion-playground.dev/start/scaffold?template=java-authoring&artifact=my-fluxtion-app), extract it and open `my-fluxtion-app` in your editor. The name of the template does not require you to start a server for this first check.

Keep the example graph and POM unchanged. The archive includes the processor generated from that graph, so this first build can reuse it without compiler sign-in.

## 2. Build the included project

From the extracted project directory:

```sh
mvn package
```

The recorded trial completed successfully: one included test passed, and the build reported reuse of the processor with no compilation request. It used isolated Maven settings; this page shows the ordinary project command.

The included alternatives are `./mvnw package` on macOS/Linux and `.\mvnw.cmd package` on Windows. Their presence is not a claim that the wrapper or a clean Windows installation was checked in this trial.

## 3. Check the six outputs

With Bash and Python 3 available:

```sh
bash tools/fixture.sh data/input.txt data/example-expected.txt
```

The fixture runs in process. The recorded output matched all six expected lines:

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

Changing the graph requires regeneration on the hosted compiler and a one-time browser-approved sign-in. The unchanged-build trial above did not sign in or regenerate. Follow the [published compiler sign-in instructions](https://telaminai.github.io/fluxtion/home/quickstart-aot/#1-sign-in-to-the-compiler) when you are ready for that step.

## Versions and evidence

!!! info "The recorded trial"
    Downloaded on 29 December 2026; runtime/Mongoose **1.1.4**, builder/BOM **1.0.92**, Maven plugin **1.3.5**. The trial used macOS, Java 24 and installed Maven, with one test and all six fixture outputs passing. Keep the starter's included versions together. Wrapper bootstrap, compiler sign-in, regeneration and Windows/Linux execution were not checked in that trial. The fixture needs Bash and Python 3; the inspected archive has no native Windows fixture script or `run-server.cmd`.

[Understand what Fluxtion does →](../understand/what-fluxtion-does.md) · [Read the execution rules →](../rules/index.md)
