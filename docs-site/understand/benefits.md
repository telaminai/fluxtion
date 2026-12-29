# Why Fluxtion

Read this if you want to see what work Fluxtion takes off your hands.

<p class="lead">Three things you no longer have to arrange for yourself: calling order, repeatable calls and generation before the application runs.</p>

## Choose what to read

| Page | What it helps you decide |
|---|---|
| This page | Read this if you want to see what work Fluxtion takes off your hands. |
| [What Fluxtion does](what-fluxtion-does.md) | Read this if you want to understand components, dependencies and the generated processor. |
| [Why let a compiler do it?](why-compile.md) | Read this if you are weighing generated coordination against maintaining calling order yourself. |
| [Why AI fits](why-with-ai.md) | Read this if you want an assistant to build parts of the application while you agree and check its behaviour. |
| [When to use Fluxtion](fit.md) | Read this if you are deciding whether Fluxtion suits your application’s responsibilities and constraints. |
| [We build our own products with it](our-products.md) | Read this if you want to see how Mongoose and the Analyser use Fluxtion in real products. |

## The order is worked out for you

Declare which components depend on which. When that graph changes, regenerate the processor and the compiler works out its coordination again under the [execution rules](../rules/index.md). You still choose the relationships and write the business logic.

### Less code to look after

The left side declares the recorded price/position/risk/alert graph. The right side is its generated tick-handler excerpt, with audit and cleanup code outside the excerpt. You maintain components and declarations; the compiler writes their coordination.

<div class="code-pair"><div><p class="eyebrow">AUTHORED GRAPH</p><pre><code>Price p = new Price();
Position q = new Position();
Risk r = new Risk(p, q);
Alert a = new Alert(r);
c.addNode(p, &quot;price&quot;);
c.addNode(q, &quot;position&quot;);
c.addNode(r, &quot;risk&quot;);
c.addNode(a, &quot;alert&quot;);</code></pre></div><div><p class="eyebrow">GENERATED DISPATCH EXCERPT</p><pre><code>isDirty_price = price.onTick(typedEvent);
changedAcc |= isDirty_price;
if (guardCheck_risk()) {
  isDirty_risk = risk.calc();
  afterTriggerYes_risk |= isDirty_risk;
  afterTrigger_risk = true;
  changedAcc |= isDirty_risk;
}
if (guardCheck_alert()) {
  changedAcc |= alert.fire();
}</code></pre></div></div>

Different people, or an assistant, can work on components with explicit dependency contracts. [Authoring with AI](why-with-ai.md) and [using suppliers' jars](../build/vendor-components.md) explain how to keep those boundaries clear. Shared work is not repeated for every path: [R3](../rules/index.md#r3) calls an eligible method at most once in its role for an event.

## The same events give the same calls

What you tested is what runs, under the [same conditions](../index.md#what-deterministic-means-here).

### A test you can repeat {#easy-to-test}

The recorded risk test creates a processor, sends events and checks results without a server. `run` collects the application's trace; `fwd` leaves out cleanup calls:

```java
DataFlow df = (DataFlow) Class.forName("demo.generated.RiskProcessor")
    .getConstructor().newInstance();
df.init();
var a = run(df, new Tick(10));
assertEquals(List.of("price", "risk"), fwd(a));
var b = run(df, new Trade(5));
assertEquals(List.of("position", "risk"), fwd(b));
var c = run(df, new Trade(10));
assertEquals(List.of("position", "risk", "alert 150.0"), fwd(c));
```

This test passed on runtime **1.2.0 / compiler 1.1.0**. It can be repeated under the [conditions for deterministic calls](../index.md#what-deterministic-means-here). [Full example context](../build/index.md).

Running recorded events again can help investigate a problem. Replay needs captured inputs, not just an audit summary, and must account for starting state and external effects. A changed build may deliberately produce different results. Use the [public replay comparison and its limits](https://telaminai.github.io/fluxtionauditlog-analyser/evidence-bundles/reference/#-replay-compare-comparing-a-replayed-log); [State, restart and replay](../run/state-replay.md) explains the application responsibilities.

### Find out why

“What count did this apple event reach?” This excerpt from an [earlier Java-starter fixture](../test/evidence.md#java-scaffold) names the handler and the result:

```yaml
event: Word
eventToString: Word[text=apple]
nodeLogs:
    - wordCount: { thread: main, method: onWord, annotation: OnEventHandler, word: apple, count: 2}
```

The runtime **1.1.4** record shows `wordCount.onWord` handling `Word[text=apple]` and recording `count: 2`. [R1](../rules/index.md#r1) explains matching event delivery; the counting logic is the application's. A record answers only what was captured. [Write useful audit values](../observe/audit.md).

In the recorded gym example, paid member Ben is refused as full after Ana is counted twice. [See the highlighted Analyser record](../assets/gym/2-why-was-ben-refused.png), then [follow the investigation and correction](../from-words-to-system.md#understand).

### One event at a time, inside one processor

With the host delivering events serially, a processor completes one event before taking the next. Its components are called in that event's order rather than racing on separate processing threads. The processor is not thread-safe for concurrent `onEvent` calls; surrounding threads, shared resources and work a component starts elsewhere remain the host's and application's responsibility. [Published threading scope](../rules/extensions.md#delivery-reference).

## It is compiled before it runs

**Ahead of time (AOT)** means the graph is worked out during the build, not reconstructed when the application starts. Generation produces Java source, and the Java build compiles it into the application. The JVM may still optimise that code while it runs.

### Some mistakes stop the build

These are concrete published diagnostics, rather than a promise to catch every mistake:

| Diagnostic | What the compiler rejects |
|---|---|
| [FLX-1001](../troubleshooting/errors/FLX-1001.md) | A node whose mapped fields have no matching constructor. The published example supplies a price dependency but its constructor also needs an unmapped value. |
| [FLX-1064](../troubleshooting/errors/FLX-1064.md) | A filtered handler taking a primitive or wrapper event that cannot carry the required filter. The published diagnostic uses `onPrice(double)` with a filter. |

### Ordinary Java you can inspect and run

The [generated excerpt above](#less-code-to-look-after) is source you can read, debug, review and keep in version control. Its event dispatch uses direct method calls, which the JVM can optimise; no speed figure is implied.

For an already generated processor, the Fluxtion dependency at execution time is `com.telamin.fluxtion:fluxtion-runtime`. You also include your component libraries and any chosen host, such as Mongoose. Running that AOT processor needs no Fluxtion compiler, compiler sign-in or dependency-injection container. [Build-time and runtime dependencies](../build/compile.md).

Keep the generated class you accepted: [test the exact build you will run](../from-words-to-system.md#sign-off). You can embed it in your own Java application or host it with [Mongoose](../run/mongoose.md); production data, load and surroundings still need testing.

<div class="tradeoff-grid">
<div><h3>What it costs</h3><p>A build step, with hosted compilation and sign-in when the graph changes. A graph whose shape stays fixed until its next build. Thirteen execution rules to learn.</p></div>
<div><h3>When you don't need it</h3><p>Two or three components in a fixed order may be simpler to call by hand. The detailed choice belongs to <a href="../fit/">When to use Fluxtion</a>.</p></div>
</div>

[Why compilation helps as a system changes →](why-compile.md) · [From words to a system →](../from-words-to-system.md)
