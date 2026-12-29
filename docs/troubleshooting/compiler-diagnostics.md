# When the compiler refuses your graph
---

The rest of this section is about a DataFlow that is **running**. This page is about a build that
**never got that far** — Fluxtion looked at your graph and refused it, or built it and noticed
something worth telling you.

Every such finding has a stable code (`FLX-1001`, `SPRING_HANDLER_MISMATCH`), a rule, an explanation
of what the compiler concluded, and a repair. **[Browse the codes →](errors/index.md)**

## Three ways to read a finding

### 1. The build log

A refusal prints its code and message:

```
[ERROR] FLX-1001: cannot find a matching constructor for com.example.OrderRouter
        — no constructor accepts the mapped fields [scorecard]
```

Warnings appear the same way. A build that **succeeds** can still report something — `FLX-1008`
below is the common one — and that is worth reading rather than scrolling past.

### 2. The sidecar — a machine-readable report

Opt in with `-Dfluxtion.diagnostics.sidecar=true` (or `=<path>`) and the build writes a JSON document
beside your sources:

```json
{
  "diagnosticsVersion": "1.0",
  "truncated": false,
  "diagnostics": [
    {
      "code": "FLX-1008",
      "severity": "WARN",
      "message": "2 node(s) can record audit values but this graph has no event audit configured…",
      "rule": "…",
      "why": "…",
      "suggestedFix": "…",
      "element": { "kind": "NODE", "nodeName": "priceSource" }
    }
  ]
}
```

It is written **atomically** — a consumer watching the directory never sees a half-written document,
because it cannot tell truncation from a compiler that found nothing.

The document conforms to a published schema:
[`fluxtion-diagnostics-1.0.schema.json`](errors/fluxtion-diagnostics-1.0.schema.json).

### 3. As objects, from a programmatic build

A CI gate, a repair loop or an IDE usually wants the findings rather than a file:

```java
FluxtionDiagnostics.Result<CloneableDataFlow<?>> result =
        FluxtionDiagnostics.capture(() -> Fluxtion.compile(cfg));

for (FluxtionDiagnostic d : result.getReport().getDiagnostics()) {
    System.out.println(d.getCode() + ": " + d.getSuggestedFix());
}

CloneableDataFlow<?> flow = result.valueOrThrow();
```

A failure is **returned rather than thrown**, because the report is the reason for calling — a caller
who only wanted the exception already had one. `valueOrThrow()` opts back in to throwing.

This matters most for warnings: a build that succeeds cannot report anything through an exception, so
`FLX-1008` and `SPRING_BEAN_NOT_SELECTED` are only visible here or in the sidecar.

### What a refusal names

A refusal is thrown as a `DiagnosticException` (from `com.telamin.fluxtion.builder.diagnostic`), the same in generated
and interpreted builds. `getDiagnostic()` returns the finding: its code, severity, the element it is about, its own
message and the repair. The element of a node finding names the node by the name it has in the graph
(`nodeName`), the name `getNodeById` and the audit record use. The exception's own `getMessage()` can be worded
differently from the diagnostic's message, and does not carry the code, so read the diagnostic, not the exception
text:

```java
try {
    FluxtionInterpreter.interpret(cfg -> {
        cfg.addNode(new Handler(), "event");
        cfg.addNode(new Handler(), "event");
    });
} catch (DiagnosticException e) {
    FluxtionDiagnostic d = e.getDiagnostic();
    // d.getCode(), d.getSeverity(), d.getElement().getKind(), d.getElement().getProperties(), d.getMessage()
}
```

Output for two refused graphs (example `ServiceRefusals`): a node `counter` exporting `CounterQuery`, whose
`int countFor(String)` returns a value, and two nodes named `event`:

```console
exported int countFor(String): refused, DiagnosticException
  Exported service method 'examples.services.ServiceRefusals.CounterQuery.countFor' returns int - an exported method must return void, or boolean to control propagation
  code FLX-1002, severity ERROR, element NODE {nodeClass=examples.services.ServiceRefusals.CounterQuery, nodeName=counter}
  diagnostic message: Exported service method 'examples.services.ServiceRefusals.CounterQuery.countFor' returns int, which cannot be generated
  fix: Change examples.services.ServiceRefusals.CounterQuery.countFor to return void — an exported method is a command, and its value is discarded either way. If it is a QUERY, do not export it: read the node with flow.getNodeById("counter") and call the method on the node directly. If the return value was controlling propagation, declare it boolean.
two nodes named "event": refused, DiagnosticException
  Variable name:'event' already used for another node:'Handler', cannot add node:Handler
  code FLX-1005, severity ERROR, element NODE {collidingNodes=[examples.services.ServiceRefusals$Handler], nodeClass=examples.services.ServiceRefusals$Handler, nodeName=event}
  diagnostic message: the node name 'event' is already used by another node
  fix: If you did not need this node addressable by name, drop the name and let Fluxtion generate one — that is the simplest repair and it is often the right one, because a name only earns its keep when something looks the node up. If both nodes genuinely need addressing, give them distinct names: @Named, the builder's addNode(node, "name") overload, or the Spring bean id. Note that renaming a node changes the id it answers to in getNodeById, audit records and GraphML, so change the callers with it.
```

The build log line is `FLX-<code>: <diagnostic message>`. For FLX-1002 the element's `nodeClass` is the exported
interface, not the node's class, and the method is named by its interface's canonical name without parameter types.
A finding about several processors names each by its node name, as in FLX-1057's
`sink name 'out' is exposed by more than one processor: p, q`.

## Reading a report correctly

**Select by `severity`, never by position.** A failing build's report contains the warnings it found
as well as the error that stopped it, and `diagnostics[0]` is frequently a warning. Reporting it as
the cause of the failure is the most common mistake a consumer makes.

**An absent finding is not a passing check.** Some diagnostics only run on some build paths — see
below.

## "It worked yesterday" — why an AOT build can refuse what interpreting accepted

Fluxtion builds a graph three ways: **interpreted**, **in-process** and **AOT**. The interpreted processor and
`compileDispatcher` run your own node objects. `Fluxtion.compile`, like an AOT build, renders the nodes as Java
source and compiles it, and the processor makes its own copies: the object you passed to `addNode` is not updated by
its events. Give the node a name and read the processor's copy with `getNodeById`.

Some rejections belong only to that rendering. A node that cannot be written out as source is not a
broken program — it runs correctly interpreted — so demanding renderability everywhere would refuse
working graphs.

The consequence is the part to know: **a graph developed interpreted can meet a rejection for the
first time at an AOT build.** `FLX-1001` and `FLX-1009` are the usual ones. That is by design, not a
regression, and each code's page states its own scope.

If you want to meet them earlier, run the AOT build in CI against the same graph you interpret
locally.

## The common warning: `FLX-1008`

If a node extends `EventLogNode` (or otherwise implements `EventLogSource`) it can write to an
`auditLog`. Without an event audit registered there is no auditor to receive those records, so
anything written is discarded silently.

```java
config.addEventAudit(LogLevel.INFO);   // records what those nodes log
```

If those nodes never call `auditLog`, the warning is noise and nothing needs changing. The compiler
can see that they *could* write; it cannot see whether they *do*.
