# Sign in for compilation

<p class="lead">Approve the compiler sign-in once on your machine, then use it from your chosen build tool.</p>

## On your machine

With Maven installed, run:

```sh
mvn com.telamin.fluxtion:fluxtion-maven-plugin:1.3.5:login
```

The goal prints a short code and a browser address. Open that address, enter the code and approve the sign-in. The tool saves the machine's sign-in; supported Maven, Gradle, JBang and plain-JVM builds find it. Inside a project declaring the plugin, `mvn fluxtion:login` is the short form and `mvn fluxtion:logout` revokes and removes it. Use the tool's managed store rather than copying a credential into the project.

Without a sign-in, a build requiring generation stops before sending the graph: [FLX-1023](../troubleshooting/errors/FLX-1023.md), or [FLX-1022](../troubleshooting/errors/FLX-1022.md) for the starter's changed ensure build. Unchanged generated-source reuse can run without sign-in. See [generate and reuse](compile.md).

## Recorded signed-in generation

On **29 December 2026**, the [first processor's changed-limit exercise](../start/first-processor.md#change-the-configured-limit) passed using an existing valid sign-in and plugin **1.3.5**. The first build generated the processor with limit 200; the second reported reuse and passed its updated test. Shortened build output:

```console
$ mvn -DskipTests package
[INFO] BUILD SUCCESS
$ mvn clean package
[INFO] BUILD SUCCESS
```

The output above is shortened. The main then printed the expected seven lines, with no alert. This exercised hosted generation using the saved sign-in; initial browser authorisation was not repeated. See the [versions, test result and scope](../test/evidence.md#first-processor).

## In CI

Use an **API token (`FLUXTION_API_TOKEN`)** from the CI secret store; do not run interactive sign-in in CI. To obtain or revoke an automation token, [ask hello@telamin.com](mailto:hello@telamin.com): there is no self-service page for this yet. Never put the token in a POM, command committed to a script, or another tracked file. The old marketplace API-key-file route was retired on 5 November 2026.

## Self-hosting

**Self-hosting the Fluxtion compiler is in development.** Ask [Telamin](mailto:hello@telamin.com) about availability and terms before designing a deployment around it. `FLUXTION_COMPILER_URL` selects an explicitly agreed compiler endpoint other than the public managed service; it does not make a private generator available. See [Telamin's licensing page](https://telamin.com/licensing/).

## What compilation sends

**Your source code stays with you.** The hosted compiler receives a description of the graph: names, types, method signatures, connections, settings and the values you configure in nodes. This compilation request never contains source files, method bodies, compiled classes, runtime events or audit records.

**Private instance fields can be included.** Transient fields and fields marked `@FluxtionIgnore` are left out. A value excluded by one route can still enter through a constructor or serialisation; an exclusion annotation is not a secrecy boundary. **Do not put credentials or other secrets in configured node fields.** Supply them through [registered services](services.md) or runtime injection after the processor is built.

Compilation requests are **encrypted in transit over HTTPS**. The builder refuses plain HTTP except for localhost testing. The compiler sign-in or API token travels in the `Authorization` header, not in the model body. A separate assistant or hosting product has its own data handling boundary.

The published builder has no local generator. Already generated processors execute locally with the runtime; that does not make a new graph's generation offline. See the [public generation contract](https://github.com/telaminai/fluxtion/blob/3441c8aff42c706152cd8c9543d0ac0811c1cc65/README.md#cloud-generation-and-your-compiler-sign-in) and [version matrix](../reference/versions.md).

## How long the service keeps it {#retention}

The [published privacy notice](https://fluxtion-playground.dev/privacy), checked **30 December 2026**, says: **“We do not keep the graph description you send for generation; your source code is never sent.”** The usage ledger stores a request hash rather than the submitted content. A generated result remains downloadable for **24 hours**, so a retry after a lost response can collect it.

After that window, download access ends; a regular cleanup deletes the stored result, running ten minutes after the preceding cleanup finishes. **The 24-hour retrieval window is not a hard deletion deadline.** Database backups, **“kept for up to 89 days for recovery”**, can contain results present when the backup was taken. Read the notice for account and usage-record retention as well as generated results.
