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

**Self-hosting the Fluxtion compiler is in development.** If configured values mustn't leave your own domain, ask [Telamin](mailto:hello@telamin.com) about a compiler hosted there under a commercial agreement. Check availability and terms before designing a deployment around it. `FLUXTION_COMPILER_URL` selects an explicitly agreed compiler endpoint other than the public managed service; it does not make a private generator available. See [Telamin's licensing page](https://telamin.com/licensing/).

## What compilation sends

**Your source code stays with you.** The hosted compiler receives a description of the graph: names, types, method signatures, connections, settings and the values you configure in nodes. This compilation request never contains source files, method bodies, compiled classes, runtime events or audit records.

**Private instance fields can be included.** Transient fields and fields marked `@FluxtionIgnore` are left out. A value excluded by one route can still enter through a constructor or serialisation; an exclusion annotation is not a secrecy boundary. **Do not put credentials or other secrets in configured node fields.** Supply them through [registered services](services.md) or runtime injection after the processor is built.

If configured values mustn't leave your own domain, ask [Telamin](mailto:hello@telamin.com) about a compiler hosted there under a commercial agreement. This is [in development](#self-hosting).

Compilation requests are **encrypted in transit over HTTPS**. The builder refuses plain HTTP except for localhost testing. The compiler sign-in or API token travels in the `Authorization` header, not in the model body. A separate assistant or hosting product has its own data handling boundary.

The published builder has no local generator. Already generated processors execute locally with the runtime; that does not make a new graph's generation offline. See the [public generation contract](https://github.com/telaminai/fluxtion/blob/3441c8aff42c706152cd8c9543d0ac0811c1cc65/README.md#cloud-generation-and-your-compiler-sign-in) and [version matrix](../reference/versions.md).

### Check it yourself

Use a disposable copy of [the published first processor](../start/first-processor.md#download-and-run), Python 3 and a macOS/Linux shell. **Use invented values and the dummy token below, never real data or a real token.** This captures one request on your own machine; it does not generate a processor.

1. In `src/main/java/com/acme/first/Risk.java`, add these fields to `Risk`:

    ```java
    public String requestPublic = "MARKERPUBLICZ";
    private String requestPrivate = "MARKERPRIVATEZ";
    public transient String requestTransient = "MARKERTRANSIENTZ";
    ```

    Inside `calc()`, replace `System.out.println("risk");` with `System.out.println("MARKERMETHODZ");`. Keep the final `Z` in each word; the searches below use the prefixes without it. Adding configured fields makes this graph differ from its saved processor.

2. Save this as `inspect-request.py` in that copy's project directory. Run `python3 inspect-request.py` there and leave this terminal waiting:

    ```python
    from http.server import BaseHTTPRequestHandler, HTTPServer
    from pathlib import Path

    class Capture(BaseHTTPRequestHandler):
        def do_POST(self):
            body = self.rfile.read(int(self.headers["Content-Length"]))
            Path("compiler-request.bin").write_bytes(body)
            self.send_response(400)
            self.end_headers()
            self.wfile.write(b"Local inspection only: no code was generated.")
        def log_message(self, *args):
            pass

    with HTTPServer(("127.0.0.1", 8765), Capture) as server:
        print("Waiting for one local request on port 8765", flush=True)
        server.handle_request()
    ```

3. In a second terminal, in the same project directory, run:

    ```sh
    FLUXTION_COMPILER_URL=http://127.0.0.1:8765 \
    FLUXTION_API_TOKEN=local-inspection-not-a-real-token \
    mvn clean package
    ```

    **The build is meant to fail with HTTP 400.** The listener saves the request and exits after answering it. The two environment settings apply only to this command; no compiler sign-in is needed.

4. Search the saved bytes for the prefixes, starting with the public-field control:

    ```sh
    grep -a -c MARKERPUBLIC compiler-request.bin
    grep -a -c MARKERPRIVATE compiler-request.bin
    grep -a -c MARKERTRANSIENT compiler-request.bin
    grep -a -c MARKERMETHOD compiler-request.bin
    ```

    **The public-field count must be greater than zero. If it is zero, stop: the searches establish nothing.** In the recorded check, the public and private prefixes were found; the transient and method-body prefixes had zero matches. `grep` returns exit status 1 when it reports zero matches. The private-field result is why the secrets warning matters. Discard this disposable copy when finished.

This recipe was checked on **30 December 2026**, on macOS with Java 21, runtime **1.2.0**, builder **1.1.0** and Maven plugin **1.3.5**. A separate fresh-reader run on Linux with Java 21, an empty home and an empty Maven cache produced the same four counts. These checks show which of these prefixes occurred as readable text in these requests. A missing readable prefix does not establish that every representation of a value is absent.

## How long the service keeps it {#retention}

The [published privacy notice](https://fluxtion-playground.dev/privacy), checked **30 December 2026**, says: **“We do not keep the graph description you send for generation; your source code is never sent.”** The usage ledger stores a request hash rather than the submitted content. A generated result remains downloadable for **24 hours**, so a retry after a lost response can collect it.

After that window, download access ends; a regular cleanup deletes the stored result, running ten minutes after the preceding cleanup finishes. **The 24-hour retrieval window is not a hard deletion deadline.** Database backups, **“kept for up to 89 days for recovery”**, can contain results present when the backup was taken. Read the notice for account and usage-record retention as well as generated results.
