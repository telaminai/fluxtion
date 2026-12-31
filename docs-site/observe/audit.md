# Write an audit log that people and AI can read

<p class="lead">Start with a question, then record the named values needed to answer it.</p>

For a thermostat, a useful criterion is: for each included temperature, `heating` is true exactly when `celsius < 18`. Log the sensor identifier, the numeric temperature and the Boolean decision separately. A sentence containing all three is harder to query and compare.

See an audit record in your browser with the [WebAssembly tester](https://fluxtion-playground.dev/fluxtion-wasm/tester); read its [version and host limits](../run/native-and-webassembly.md#webassembly).

## Choose what gets recorded

A node can extend `EventLogNode` or implement `EventLogSource.setLogger(EventLogger)`. If implementing the interface, initialise the field to `NullEventLogger.INSTANCE`; extending the base already provides the safe no-op logger. Use typed `info`, `warn` and other level methods for values. Use `infoText` and its counterparts when an identifier must remain text even if it looks numeric. Let the runtime encode it; do not add quote characters yourself.

There are separate choices for installing the auditor, admitting value levels, enabling method tracing and retaining the emitted records:

| Build setting | Result |
|---|---|
| No event auditor | No event-audit capture |
| `addEventAudit()` | Values, without invocation tracing |
| `addEventAudit(LogLevel.INFO)` | Tracing written at INFO, visible at the default INFO entry level |
| `addEventAudit(LogLevel.DEBUG)` | Tracing appears only when the entry level admits DEBUG or finer |

`setAuditLogLevel` changes admission at runtime; it does not add tracing to a graph built without it. Audit is switched on by the application. A passing build does not show that the desired record was captured.

The argument to `addEventAudit(level)` sets the tracing level, not the threshold that admits business entries; the [configuration limits](../reference/limits.md#audit-configuration) explain the difference. Before relying on a non-default build-time entry threshold or a custom monitoring publisher, check the [configuration limits](../reference/limits.md#audit-configuration) and test the generated processor.

With tracing off and no admitted values, a successful event may emit no record. Enabling the event auditor alone does not guarantee a record for every event.

## A complete published example

The following three Java files, two inputs and two records are reproduced from the Analyser's published producer example. The criterion predicts `false` for 21.5 and `true` for 16.0, which its recorded output shows.

!!! info "Historical example evidence"
    The included producer page does not identify the runtime/compiler versions of this capture. These are its original records, including original timestamps, not a fresh runtime 1.2.0 result. A versioned rerun is required before treating this as the current-release worked example. The current API contracts above are checked against the 1.2.0 guide.

```java
package com.acme.hello;

public record Temperature(String sensor, double celsius) { }
```

```java
package com.acme.hello;

import com.telamin.fluxtion.runtime.annotations.OnEventHandler;
import com.telamin.fluxtion.runtime.audit.EventLogNode;

public class Thermostat extends EventLogNode {          // (1) the node can audit
    private boolean heating;

    @OnEventHandler
    public boolean onTemperature(Temperature t) {
        heating = t.celsius() < 18.0;
        auditLog.info("sensor", t.sensor())
                .info("celsius", t.celsius())
                .info("heating", heating);
        return true;
    }
}
```

```java
package com.acme.hello;

import com.telamin.fluxtion.Fluxtion;
import com.telamin.fluxtion.runtime.DataFlow;
import com.telamin.fluxtion.runtime.audit.EventLogControlEvent;
import java.nio.file.Files;
import java.nio.file.Path;

public class AuditLogHello {
    public static void main(String[] args) throws Exception {
        StringBuilder log = new StringBuilder();

        DataFlow flow = Fluxtion.compile(cfg -> {
            cfg.addNode(new Thermostat(), "thermostat");   // the name becomes the instanceId
            cfg.addEventAudit();                           // (2) switch the audit on
        });
        flow.init();
        flow.setAuditLogLevel(EventLogControlEvent.LogLevel.INFO);
        // (3) the sink — and it writes the `---` separator itself
        flow.setAuditLogProcessor(r -> log.append("---").append(System.lineSeparator())
                .append(r.toString()).append(System.lineSeparator()));

        flow.onEvent(new Temperature("hall", 21.5));
        flow.onEvent(new Temperature("hall", 16.0));

        Files.writeString(Path.of("thermostat-audit.yaml"), log.toString());
    }
}
```

```yaml
---
eventLogRecord:
    eventTime: 1787696934848
    logTime: 1787696934848
    groupingId: null
    event: Temperature
    eventToString: Temperature[sensor=hall, celsius=21.5]
    thread: main
    nodeLogs:
        - thermostat: { sensor: hall, celsius: 21.5, heating: false}
    endTime: 1787696934849
---
eventLogRecord:
    eventTime: 1787696934849
    logTime: 1787696934849
    groupingId: null
    event: Temperature
    eventToString: Temperature[sensor=hall, celsius=16.0]
    thread: main
    nodeLogs:
        - thermostat: { sensor: hall, celsius: 16.0, heating: true}
    endTime: 1787696934849
```

The sink writes a `---` separator for every text record. `record.toString()` does not provide framing. Without invocation tracing, changing the level does not itself produce a node entry in this example, so swapping the level and sink calls does not change those two business records. With tracing enabled, configuration calls can produce records too. Do not remove records by searching for an arbitrary substring in their text; use structured event identity if filtering is needed.

## Read in recorded order and check coverage

The Analyser owns the [open text format specification](https://telaminai.github.io/fluxtionauditlog-analyser/format-spec/) and [reading guide](https://telaminai.github.io/fluxtionauditlog-analyser/log-format/). Follow **container order**, not timestamp sorting. Timestamps may repeat, have different meanings, or be omitted. The format is a specific record contract; a generic YAML loader can lose repeated keys or reject valid record structure.

Method entries identify callback roles in the current producer. Cleanup entries are not evidence that a forward handler ran; lifecycle calls can also produce cleanup. With tracing off, a node that runs but writes nothing may be absent. Even with tracing, assess level admission, retention, truncated files, reader compatibility and the matching graph before concluding that something did not run.

For binary capture, install `BinaryLogWriter` as the auditor's sink after construction and **before `init()`**. Buffer the output stream when appropriate and close it at shutdown; durability remains your choice. The [FLXA format](../reference/flxa-format.md) owns encoding, units and dictionary limits. `AuditLogTool --stats` exposes incomplete reads and missing dictionary values before you interpret a filtered result.

!!! info "Reader for runtime 1.2.0"
    Use Analyser **1.43.0 or later** for runtime **1.2.0** logs. The [1.43.0 release](https://github.com/telaminai/fluxtionauditlog-analyser/releases/tag/v1.43.0) corrects binary exception display and preserves separate entries for consecutive calls on one node. Analyser **1.42.3** shows those cases incorrectly. Retain the original bytes when upgrading the reader. Missing `endTime` under an audit profile means not recorded, not a zero-duration event.

## Turn a record into a check

The audit record does not identify the build or prove which build ran. Keep the matching build, graph/source, versions, inputs, starting state and capture configuration with the run. Then [test your application](../test/own-application.md) against explicit criteria. For opening, querying and presenting records, use [the Analyser](analyser.md). Ordinary framework/application logging belongs on [logging configuration](logging.md).

---


Original example: [Analyser producer page](https://github.com/telaminai/fluxtionauditlog-analyser/blob/594de3ce7766679f3e65dae76e0582792ace5613/docs/site/producing-a-log.md).

## Find the failing call {#find-the-failing-call}

Keep the exception returned to the host and its stack trace. A failed audit record identifies the exception class; it does not necessarily identify the throwing node. With invocation tracing enabled at build time, inspect the last admitted method entry and the matching generated source, then confirm it against the exception stack. A callback may write nothing, and a sink, failure hook or close operation can fail too. An incomplete or untraced log cannot establish the last callback by absence alone.

Retain the original record and use a reader compatible with its runtime version. The [failure rule](../rules/index.md#r12) explains which work and cleanup are skipped; the [limits](../reference/limits.md) include reader and host-action exceptions.
