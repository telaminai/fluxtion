# Receive requests over HTTP

**The HTTP server waits for an answer; the processor's owner thread does the work.** Fluxtion is the decision logic inside that arrangement, not an HTTP server. You can use your existing server or connect a custom source to Mongoose.

[Download the runnable example](../assets/examples/http-request-reply.zip). It includes the generated processor, application nodes, both hosts and tests. It uses published BOM 1.1.2, runtime 1.2.0 and Mongoose 1.4.0. Building and running it does not sign in or call the compiler. The graph is the unchanged [first processor example](../start/first-processor.md), generated with compiler 1.1.0; its position is set to one unit, so a price above 100 raises the alert.

## Try both hosts

With Java 21 and Maven, unpack the download into a new directory, then:

```sh
cd http-request-reply
mvn -B verify dependency:build-classpath -DincludeScope=runtime -Dmdep.outputFile=target/runtime.classpath
java --add-opens java.base/jdk.internal.misc=ALL-UNNAMED \
  -cp "target/classes:$(cat target/runtime.classpath)" example.HttpApp embedded
```

The process stays running and prints a loopback address with an available port. In another terminal, substitute that port:

```sh
curl --fail-with-body -H 'Content-Type: text/plain' --data '101' http://127.0.0.1:PORT/price
```

The response is `{"value":101.0,"alert":true}`. Send `100` and it is `{"value":100.0,"alert":false}`. The body is a finite nonnegative number, not JSON. Stop with Ctrl-C. Run the same command with `mongoose` instead of `embedded` to use the second host. The tests exercise both through real HTTP on OS-assigned ports.

## Inside a server you already have

```text
HTTP request thread       bounded queue        processor owner thread
parse and validate  ────> request + future ───> onEvent(input)
wait with deadline <──── completed future <─── snapshot result after return
write HTTP response                            next queued request
```

`HttpApp` parses the request, limits its size and creates one reply future. `Admission` caps outstanding requests and the queue. `Embedded` owns one processor instance and enters it from one thread, including lifecycle cleanup. `Engine` reads its result after `onEvent` returns, so the graph's event cycle has completed. The HTTP thread never reads or changes the graph's nodes.

A server such as Spring MVC can use this boundary from its request thread. An event-loop HTTP server should register an asynchronous completion instead of blocking its event loop on `future.get`. Never wait for an HTTP reply from inside the processor: that can deadlock the work which would produce it.

Two requests can wait concurrently, but this one processor runs them serially. Each request has its own future, so one result cannot satisfy another request. The order is queue admission order, not a guarantee about when clients sent packets. Partition across separate processor instances only when the application's state and ordering rules allow it.

## With Mongoose

`MongooseHost` uses a custom `AbstractEventSourceService<Request>` and exactly one subscriber. HTTP handlers enqueue envelopes; one publisher thread calls `output.tryPublish(request, null)`. Mongoose's processor group delivers them to the host adapter, which calls the included generated processor on that group's thread and completes the matching future.

The source must call `output.startComplete()` from its `startComplete()` callback. Without it, `tryPublish` keeps requests in the startup cache. This omission was caught by the example's request/reply tests before the guide was written. The feed explicitly uses `PAUSE`; a false result means retain the same envelope and retry later. A true result means accepted by the publisher, **not** that the graph has finished: only the reply future establishes this example's completion.

This is an in-memory request source, without source positions or crash recovery. Use one subscriber for this request/reply pattern; broadcasting the same request to multiple processors could execute it more than once and race to answer. Start accepting HTTP only after the host is ready. Stop admission, settle or fail outstanding replies, and then stop the host; do not let a new request race in during teardown.

Start from the [non-agent event-source example](https://github.com/telaminai/mongoose-examples/tree/main/plugins/event-source-nonagent-example) and [event-source guide](https://telaminai.github.io/mongoose/example/plugin/writing-an-event-source-plugin/) when building your own integration. The source's thread ownership and backpressure policy remain your responsibility.

### What svc-admin-rest does

It exposes registered administrative commands through fixed routes. `POST /admin` parses a command envelope such as `{"command":"name","arguments":["value"]}`. `POST /api/{action}` invokes that command with no arguments. It does **not** forward an arbitrary JSON request body to a graph, or create a business endpoint for each event type.

Use the [admin-rest contract](https://telaminai.github.io/mongoose-plugins/services/admin-rest/) and [admin-command example](https://github.com/telaminai/mongoose-examples/tree/main/how-to/writing-an-admin-command) for operational commands. For your own `/orders` JSON contract, implement the HTTP/source adapter and its reply/error mapping explicitly.

## Slow work, failure and shutdown

| Result | What this example means | What it does not mean |
|---|---|---|
| 200 | This request's processor call completed and the result was copied | Durable commit of state or an external effect |
| 400 / 413 / 415 | Invalid number, body over 64 bytes or wrong content type | Request was submitted to the graph |
| 503 | Admission is full or stopped | A previously started request was undone |
| 504 | The caller's wait expired | A running call or its effects were cancelled |
| 500 | The host adapter reported a failure | Earlier graph changes or outputs were rolled back |

An expired request that has not started is skipped. A request already executing can finish after its client receives a timeout or disconnects. Do not retry state-changing requests blindly: add stable request IDs, application idempotency and a way to query an uncertain outcome. No exactly-once guarantee is implied.

A future deadline cannot interrupt arbitrary Java safely. A permanently blocked component can occupy the owner indefinitely; later requests time out or are refused. The embedded close reports a still-running owner after two seconds; Mongoose has its own shutdown deadlines. Use process isolation and the [recovery design](deployment-and-resilience.md) your application requires. Do not start a second owner on the same live processor to work around a stalled one.

The teaching endpoint listens on loopback only and has no authentication or TLS. Its limit of 16 active body readers does not time out a slow body upload. The decision timeout starts after parsing. Put connection/body deadlines, authentication, TLS, rate limits and request correlation in your normal HTTP server or proxy before exposing it.

## Check your adaptation

The included tests check both hosts for exact boundary decisions, concurrent distinct replies, invalid bodies, overload refusal, expired queued work, a timed-out running call, adapter failure followed by recovery, stopped admission and outstanding replies on stop. They use gates rather than hoping a sleep races correctly. The adapter failure is injected outside the graph; it is not a qualification of arbitrary node failures, persistence or external effects.

Keep the generated processor and its provenance with the application. The graph was not regenerated for this example. When changing its topology, use the ordinary signed-in generation workflow, then rerun the request, timing and shutdown checks. See [embed a processor](embedding.md), [Mongoose hosting](mongoose.md) and [test your own application](../test/own-application.md).
