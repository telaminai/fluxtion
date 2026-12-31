# Fluxtion

**Deterministic execution. Automated and compiled.**

Published rules. Predictable behaviour. Audit records that show what ran.

You declare what depends on what. Fluxtion works out the calls, and works them out again after every change. Write your components in Java, declare their relationships, and compile the coordination into a processor you can inspect and run in your application.

[See how it works](https://telaminai.github.io/fluxtion/from-words-to-system/) · [Read the execution rules](https://telaminai.github.io/fluxtion/rules/)

[Put a gate in front of an AI agent](https://telaminai.github.io/fluxtion/build/ai-gate/): run six refund cases with fixed limits, human approval and recorded outcomes.

<a id="what-it-replaces"></a>
<a id="compiled-at-rest-philosophy"></a>
<a id="ideal-for"></a>

## Why Fluxtion?

- **The order is worked out for you.** Change the dependencies and regenerate; the compiler supplies the calls under published rules.
- **The same events give the same calls.** Keep the same build, starting state and event order, with consistent component behaviour. Clocks, random values, runtime settings and outside-service replies remain part of your application's conditions.
- **It is compiled before it runs.** Review the generated Java and test the application before deployment. Switch on event auditing and invocation tracing to inspect the calls and values your settings capture; keep the log with its matching build.

## Evaluating it for your company

| Question | Answer |
|---|---|
| Which licence can we use? | Fluxtion, Mongoose and its plugins: AGPL-3.0 or a Telamin commercial licence. Analyser: its published source-available licence or a Telamin commercial licence. [Licence choices](https://telaminai.github.io/fluxtion/start/licence-and-cost/). |
| Does our source code go to Telamin? | No. A description of the graph does, including configured node values. [What compilation sends](#what-compilation-sends). |
| Can we host the compiler ourselves? | Self-hosting the Fluxtion compiler is in development. [Availability](https://telaminai.github.io/fluxtion/build/sign-in/#self-hosting). |
| How do we get a build-server token? | Ask [hello@telamin.com](mailto:hello@telamin.com). [CI sign-in](https://telaminai.github.io/fluxtion/build/sign-in/#in-ci). |
| What does the service retain? | Submitted graphs are not retained; the usage ledger stores a request hash. Generated results are downloadable for 24 hours, then deleted by periodic cleanup; recovery backups can retain results for up to 89 days. [Retention details](https://telaminai.github.io/fluxtion/build/sign-in/#retention). |
| What does evaluation cost? | The free developer allowance is 250 generations, 500 interpreted runs and graphs up to 20 nodes; early access, subject to change. Ask Telamin about team and production pricing. [Pricing and evaluation](https://telaminai.github.io/fluxtion/start/licence-and-cost/#pricing-and-evaluation). |
| What rights do we have to generated code? | Default rights to free-tier generated code are not yet published. Ask Telamin for the applicable terms. [Generated-output terms](https://telaminai.github.io/fluxtion/start/licence-and-cost/#runtime-and-generation). |

<a id="quickstart-jbang"></a>

## Two ways to begin

| Starting point | First step |
|---|---|
| [Claude on a Mac](https://telaminai.github.io/fluxtion/start/with-claude/) | Install the marketplace plugin, describe a small rule and agree example results before building. |
| [Java and Maven](https://telaminai.github.io/fluxtion/start/by-hand/) | Download the starter, build its included word-count processor and check the six expected outputs. |

The manual route's recorded build used Java 21 on macOS; Windows and Linux runs were not checked in that record. The starter's unchanged example needs no compiler sign-in. Changing the graph requires generation; use the sign-in instructions below.

<a id="standard-installation"></a>
<a id="maven"></a>
<a id="gradle-kotlin-dsl"></a>

## Versions and Maven integration

| Component | Documented version |
|---|---|
| BOM | **1.2.0** |
| Runtime and builder API | **1.3.0** |
| Builder/compiler | **1.2.0** |
| Maven plugin | **1.3.5** |

Declare the Fluxtion public Maven repository, `https://repo.repsy.io/mvn/fluxtion/fluxtion-public`. The [complete Maven configuration](https://telaminai.github.io/fluxtion/build/existing-maven/) includes the repositories, dependencies, builder and generation stages, with a guard against packaging stale generated classes. See [versions and compatibility](https://telaminai.github.io/fluxtion/reference/versions/) before upgrading.

<a id="cloud-generation-and-your-api-key"></a>

## Cloud generation and your compiler sign-in

The published builder uses the hosted Fluxtion compiler to generate a new graph. An already generated processor runs in your JVM with the runtime and application dependencies; the processor itself makes no compiler-service request.

For a person building on their own machine, sign in once and approve in the browser:

```sh
mvn com.telamin.fluxtion:fluxtion-maven-plugin:1.3.5:login
```

For CI, supply an API token (`FLUXTION_API_TOKEN`) from the secret store. [Compiler sign-in](https://telaminai.github.io/fluxtion/build/sign-in/) covers obtaining and revoking a token, what the service retains and private-generation availability.

### What compilation sends

**Your source code stays with you.** The hosted compiler receives a description of the graph: names, types,
method signatures, connections, settings and the values you configure in nodes. This compilation request
never contains source files, method bodies, compiled classes, runtime events or audit records.

- **Private instance fields can be included in configured node values.** A constructor-set
  `private String password` can travel to the generator just like a threshold. Transient fields and fields
  marked `@FluxtionIgnore` are left out, but that is not a secrecy guarantee: a value can still reach the
  model another way, for example through constructor arguments or custom serialization. **Do not put
  credentials or other secrets in node fields.** Supply them at runtime, after the processor is built: register
  a service with `dataFlow.registerService(new Service<>(...))` and receive it in the node through a
  `@ServiceRegistered` method, or hand the instance over with `dataFlow.injectInstance(...)`. Neither is part of
  the graph model, so neither is sent.
- **What else is sent:** for each node its variable name, class name, annotated callback method signatures,
  parent/child wiring, handled event types and filters; exported service signatures; the generation settings
  (package and class name, dispatch options, output directory paths); side-band metadata (model fingerprint,
  target language).
- **Compilation requests are encrypted in transit over HTTPS.** The builder refuses plain HTTP except for
  localhost testing. The credential travels only in the `Authorization` request header (a bearer token),
  never in the model body. GraphML and PNG renderings are not sent either. A separate assistant or hosting
  product has its own data handling boundary.

## When generation stops

| What you see | What it means | What to do |
|---|---|---|
| [FLX-1022](https://telaminai.github.io/fluxtion/troubleshooting/errors/FLX-1022/) | An ensure build cannot reuse its committed processor and has no compiler sign-in. It stops before sending the graph. | Sign in, regenerate, then compile and test the generated source using your project's build stages. |
| [FLX-1023](https://telaminai.github.io/fluxtion/troubleshooting/errors/FLX-1023/) | A direct build needs hosted generation or model construction and has no compiler sign-in. It stops before sending the graph. | Sign in on your machine, or provide the CI API token, then rerun the build. |

`-DskipFluxtion` skips generation; it cannot make an old processor implement a changed graph.

<a id="project-structure"></a>

## Documentation & Resources

- [Documentation site](https://telaminai.github.io/fluxtion/)
- [Runnable examples and checks](https://telaminai.github.io/fluxtion/test/examples/)
- [Current limitations](https://telaminai.github.io/fluxtion/reference/limits/)
- [DataFlow API index](https://telaminai.github.io/fluxtion/reference/dataflow/)
- [Maintain this documentation](docs-site/maintainers/docs.md)

## License

Fluxtion is dual-licensed: under the [GNU Affero General Public License v3.0 (AGPL-3.0)](./LICENSE), or under a commercial licence from Telamin, which lets you use it on Telamin's terms instead of the AGPL's. Commercial licences and support: see [telamin.com/licensing](https://telamin.com/licensing/).

The runtime, generation service and generated-output rights are separate. Read [licence and cost](https://telaminai.github.io/fluxtion/start/licence-and-cost/) for the published terms and questions still awaiting a published decision.
