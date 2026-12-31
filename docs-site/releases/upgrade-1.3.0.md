# Upgrade to runtime 1.3.0 and compiler 1.2.0

- **Your build may stop** if a configured private field would lose its value in the generated processor. The error names the field.
- **If you buffer events**, regenerate with compiler 1.2.0 to get the fix when a trigger rejects a change.
- **If you are staying on your existing versions and do not need these fixes**, you can keep your processors and matching dependencies as they are.

## Some builds that used to succeed will now stop

A node can keep a setting in a private field that the generated processor cannot restore. For example, a fluent call sets a private number to 7. The original node sees 7, but the generated processor starts with 0. Where the builder can identify this loss, it now stops and names the field. This can also stop a build that you run in interpreted mode.

Choose the remedy that matches the field:

1. If a matching constructor takes the configured value, mark the field `@ConstructorArg` so the builder uses it.
2. Provide a plain getter and setter that round-trip that value unchanged.
3. Mark the field `transient` **only if the generated processor does not need it**. This excludes it from copying; it does not restore the value.

If you must go on for now, `-Dfluxtion.warnOnStateLoss=true` warns instead of stopping for this build. For example, add it to the Maven generation command (tested with plugin 1.3.5). It **does not restore the lost value**. Check the result before using it.

Two examples that now stop as standalone nodes, even though the previous build completed:

- `ExportFunctionAuditEvent` with a preset function description: the copy had no description. Supply it when the event is created at run time.
- `NumberAverageFlowFunction` already fed 7: the copy started empty. With 9 next, the answer was 9 instead of 8. Use the ordinary empty average or a factory that seeds each new instance at initialisation.

These examples are not failures of ordinary averages or of audit recording. A configured private filter in your own handler can also be lost even if a matching event reaches it. Our test helper already had a constructor taking both values. The fix was to mark both fields, leaving that constructor unchanged:

| Before | After |
|---|---|
| `private int filterId;` | `@ConstructorArg private int filterId;` |
| `private Class<T> eventClass;` | `@ConstructorArg private Class<T> eventClass;` |

Import `com.telamin.fluxtion.runtime.annotations.builder.ConstructorArg`. This is the test helper, not a required change to the library's built-in handler.

Rebuild and check the starting behaviour. A successful build is not proof that every setting was copied. **Known limit:** `.map(initial::aggregate)` can still lose a preloaded 7 and return 9 instead of 8 on the next input, 9. An unrelated public write or a setter that converts a value again can also hide changes.

## Before you upgrade

For this upgrade, use runtime and builder API **1.3.0**, builder and compiler **1.2.0** and Maven plugin **1.3.5**. BOM 1.2.0 keeps Mongoose 1.4.0 and Mongoose plugins 1.4.1. When upgrading, check the compiler version as described below, regenerate and test the result. Even an unchanged graph can need generation again because the runtime version is part of the build request. A signed-out build can stop with FLX-1022. A fresh hosted generation can use credits. Check the account allowance before starting a large upgrade. Keep the old processors and matching versions together until you have verified the new ones.

## Two results to check after regeneration

- If a parent and a node offer the same service and the node uses one method as both service and trigger, the service call now runs before the trigger when both apply. The trigger's answer decides whether the change goes on to dependants. A service answer of no followed by a trigger answer of yes no longer loses the change.
- A non-default audit entry level chosen at build time now survives generation. For example, WARN should keep INFO entries out. The build request includes the chosen non-default level, not audit records or later changes made while running.

## Known limitation: a parent notification can be missed

With two `@OnParentUpdate` methods on the same node matching one parent by type, one can be missed. For example, if the parent reports no change, the listener marked `guarded=false` should still run. In this case it does not. This remains a known fault, not an intended rule. Check both callbacks in your application.

## Regenerate processors that use buffered events

Look for calls to `bufferEvent(...)` in your application or its adapters: they defer the calculation that follows event handling, often started by `triggerCalculation()`.

A handler can report a change which the same node’s trigger then rules out. In a graph with several event types sharing a path, buffered delivery could still make the nodes after it calculate with a change that didn’t count. If you use hosted generation, check that the hosted compiler is running 1.2.0 before regenerating. Updating your local dependencies does not upgrade that service. After regeneration, open the generated Java file and look for `target generator version  : 1.2.0` in the header. The separate `api version` is the runtime version, not the compiler. Replacing the runtime alone does not change an already generated processor.

Keep method splitting on, the default for the standard Java template.

## What the comparison covered

Local checks covered the original example and three controls in nine forms, with the expected results. In a separate eight-form comparison on the same 5,056 small graphs, only the graph that exposed the buffered-event fault changed. All seven generated forms on that graph now agree with the interpreter. The other 5,055 graphs retained their recorded behaviour, apart from startup metadata.

We also tested 39 larger graphs chosen to exercise this pattern, including three with 200 named nodes. Compiler 1.1.0 showed the fault on 20. Compiler 1.2.0 passed all 39. This is targeted evidence, not a measure of how often applications are affected or a guarantee for every graph. It does not resolve the separate parent-notification issue above.
