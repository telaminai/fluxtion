# See your first processor run

The same Price, Position, Risk and Alert graph as [A first processor of your own](../first-processor), now with an audit log. The original example is unchanged.

## Run it

With Java 21 and Maven installed, copy this whole folder into an empty folder. It has its own POM and needs no parent project. Inside the copy:

```sh
mvn clean package
mvn exec:java -Dexec.mainClass=com.acme.firstaudited.Main
```

One test checks the actual written log and the original eight output lines. The four inputs are price 10, trade 5, trade 10, then price 10 again. Generated Java, GraphML and the request stamp are included; an unchanged build needs no compiler sign-in or hosted generation. Public dependencies may download on a fresh machine.

Each run replaces `logs/first-processor.yaml`. To keep another run, pass a new path with `-Dexec.args=logs/another-run.yaml`. The writer closes after stop and tear-down.

## Open the evidence

Open these two files together in the Analyser:

- Log: `logs/first-processor.yaml`
- Graph: `src/main/resources/com/acme/firstaudited/generated/RiskProcessor.graphml`

The log includes Init and Start. Its original record numbers count from 0:

| recordIndex | Input | What the record contains |
| --- | --- | --- |
| 2 | Price 10 | Price lastPrice 10; Risk value 0, limit 100. No Alert entry. |
| 3 | Trade 5 | Position 5; Risk value 50, limit 100. No Alert entry. |
| 4 | Trade 10 | Position 15; Risk value 150, limit 100; Alert 150. |
| 5 | Price 10 again | Price lastPrice 10. No Risk or Alert entry. |

Records 0 and 1 are Init and Start; 6 and 7 are Stop and TearDown. These numbers refer to the unfiltered exported log, not the position of a visible row after filtering.

## What was added

- [Graph](src/main/java/com/acme/firstaudited/Graph.java) enables invocation tracing with `cfg.addEventAudit(LogLevel.INFO, true, false)`.
- Each node extends `EventLogNode` and writes its values through `auditLog.info`: [Price](src/main/java/com/acme/firstaudited/Price.java), [Position](src/main/java/com/acme/firstaudited/Position.java), [Risk](src/main/java/com/acme/firstaudited/Risk.java), [Alert](src/main/java/com/acme/firstaudited/Alert.java).
- [Main](src/main/java/com/acme/firstaudited/Main.java) installs the file sink before init. It writes each completed record as a separate YAML document.
- [RiskAuditTest](src/test/java/com/acme/firstaudited/RiskAuditTest.java) parses the file and checks the calls and values. In particular, Alert is absent on the first trade, present on the second, and Risk is absent on the final unchanged price.

The calculations and return values are the same as the original example. Risk returns false at 50 and true at 150; Price returns false when the last price remains 10. The log records calls and the values the nodes chose to write. It does not record the returned boolean directly; use the source to explain it. An absence alone would not prove non-execution in a log recorded without complete invocation tracing.

Do not hand-edit the generated processor or its stamp. A graph configuration change requires regeneration and then a second build to compile the new source; see the original example's [change-and-build instructions](../first-processor#change-it).

Licence: [GPL-3.0-only](https://github.com/telaminai/fluxtion-examples/blob/main/LICENSE).
