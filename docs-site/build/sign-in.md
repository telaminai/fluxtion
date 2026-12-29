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

The main then printed the expected seven lines, with no alert. This exercised hosted generation using the saved sign-in; initial browser authorisation was not repeated. See the [versions, test result and scope](../test/evidence.md#first-processor).

## In CI

Use an account automation credential from the CI secret store as `FLUXTION_API_TOKEN`; do not run interactive login in CI. Never put it in a POM, command committed to a script, or another tracked file. `FLUXTION_COMPILER_URL` is needed only for an explicitly selected compiler other than the public managed service. The old marketplace API-key-file route was retired on 5 November 2026.

## What compilation sends

The hosted compiler receives node names and class names, callback and service signatures, event/filter declarations, dependencies, generation settings and configured node values. **Private instance fields can be included.** A value excluded by one route can still enter through a constructor or serialisation; an exclusion annotation is not a secrecy boundary.

Source files, method bodies, compiled classes, runtime events and audit records are not part of this compilation request. Put runtime credentials and service clients into [registered services](services.md) or runtime injection after construction, rather than configured node fields. A separate assistant or hosting product has its own data handling boundary.

The published builder has no local generator. Already generated processors execute locally with the runtime; that does not make a new graph's generation offline. See the [public generation contract](https://github.com/telaminai/fluxtion/blob/3441c8aff42c706152cd8c9543d0ac0811c1cc65/README.md#cloud-generation-and-your-compiler-sign-in) and [version matrix](../reference/versions.md).
