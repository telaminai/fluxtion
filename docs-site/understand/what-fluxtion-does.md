# What Fluxtion does

Read this if you want to understand components, dependencies and the generated processor.

<p class="lead">You write the components. Their dependencies tell the compiler what must come first.</p>

As an application grows, calling order can become a second program to maintain. A new dependency means revisiting callbacks and call sites, even when each component’s own calculation is simple.

Fluxtion puts that coordination under published rules. Your components are Java objects. Handlers accept events, triggers react to reported changes, and references declare relationships. The generated processor calls the eligible methods in an order that respects those relationships.

## A small example of the difference

In the [recorded four-component example](../rules/index.md#example-1), D depends on A and C, and C follows B. The output is A, B, C, D. You declare the dependencies; you do not add a separate call to D for each path that reaches it.

Ordering and activation are different questions. A dependency says what must come first. A component’s reported answer helps decide whether dependent work is needed. The [rules](../rules/index.md) own those details.

## Four responsibilities

<div class="responsibility-list">
<div><span>01</span><h3>You state the intent</h3><p>Define the result you need and write observable acceptance criteria before running the application.</p></div>
<div><span>02</span><h3>You or an assistant structure the components</h3><p>Write the Java behaviour, declare dependencies and choose the values that will make a run understandable.</p></div>
<div><span>03</span><h3>Fluxtion supplies the mechanics</h3><p>The compiler creates the processor that coordinates those components under the execution rules.</p></div>
<div><span>04</span><h3>You check the evidence</h3><p>Compare outputs and recorded values with your criteria. Check what the record covers before drawing a conclusion.</p></div>
</div>

An assistant can help write and inspect the application. It cannot make incomplete acceptance criteria complete merely by producing a passing test. A recorded run tells you about its inputs and observed behaviour.

## What remains yours

You still choose dependencies, implement business logic and manage the application’s external effects. Fluxtion does not infer a missing dependency from arbitrary shared state. Your host still decides how events enter the processor and how work outside it is performed.

The useful comparison is familiar: garbage collection takes on memory management, and SQL systems plan queries. Here, the compiler takes on calling order under an explicit contract. The comparison is about the responsibility transferred.

## Where it fits

A generated processor can run inside your application, or a host such as Mongoose can supply its surrounding services. The [two products we build with Fluxtion](our-products.md) show both server control and desktop application state.

[Start with Java and Maven →](../start/by-hand.md) · [Read the rules →](../rules/index.md)
