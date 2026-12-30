# See your first processor run

<div class="example-page"></div>

<p class="lead">Why did one trade raise an alert and the other not? Open the graph and its log together, then ask the assistant to show you.</p>

This is an audited version of [Your first processor](first-processor.md): Price and Position feed Risk; Risk feeds Alert. It sends price 10, trade 5, trade 10, then price 10 again, with a limit of **100**. The two pictures below come from a real run and conversation on **29 December 2026**, using **Analyser 1.43.0**.

## What the audited version adds

The original example stays unchanged. The [audited project](https://github.com/telaminai/fluxtion-examples/tree/v1.2.0-docs.3/getting-started/first-processor-audited) adds capture around the same calculations:

| Your first processor | Audited version |
|---|---|
| Graph declares the four nodes | [Graph](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.3/getting-started/first-processor-audited/src/main/java/com/acme/firstaudited/Graph.java#L16) also enables invocation tracing with `cfg.addEventAudit(LogLevel.INFO, true, false)` |
| Nodes print their calls | Nodes also extend `EventLogNode` and log their values; [Risk](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.3/getting-started/first-processor-audited/src/main/java/com/acme/firstaudited/Risk.java#L18) adds `auditLog.info("value", value).info("limit", limit)` |
| Main runs the four inputs | [Main](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.3/getting-started/first-processor-audited/src/main/java/com/acme/firstaudited/Main.java#L14-L31) installs a file sink before `init`, writes each completed record as a YAML document, and closes it after stop and tear-down |
| Test checks eight console lines | [RiskAuditTest](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.3/getting-started/first-processor-audited/src/test/java/com/acme/firstaudited/RiskAuditTest.java#L19-L56) checks those lines and the calls and values in the written log |

Here `INFO` enables method tracing at INFO level; `true` includes the event's `toString()` text in the record, and `false` omits the thread name.

## Run it

Use **Java 21 and Maven**. [Download the v1.2.0-docs.3 examples](https://codeload.github.com/telaminai/fluxtion-examples/zip/refs/tags/v1.2.0-docs.3), extract the archive, and copy the whole `getting-started/first-processor-audited` folder into an empty directory. It has its own POM. From that copied folder:

<!-- public-code:first-audited-run -->

The main prints:

<!-- public-code:first-audited-output -->

The generated Java, matching GraphML and [saved fingerprint](../build/compile.md#saved-fingerprint) are included. An unchanged build reuses them without compiler sign-in or hosted generation; a fresh machine may download public dependencies. The [recorded check](../test/evidence.md#first-processor-audited) passed the log/output test and produced the original eight console lines.

Open these two files from your copy together:

- **Log:** `logs/first-processor.yaml`
- **Graph:** `src/main/resources/com/acme/firstaudited/generated/RiskProcessor.graphml`

Each run replaces that log. Add `-Dexec.args=logs/another-run.yaml` to the second command to keep a separate run. Keep the graph with the log from its build.

## Open the graph and log

[Install the Analyser](https://telaminai.github.io/fluxtionauditlog-analyser/install/) if needed. In **Analyser 1.43.0**, after running the example:

1. Choose **Audit log → Open log…**, select `logs/first-processor.yaml`, then **Open**. You will see eight records, with `recordIndex` from 0 to 7.
2. Open the graph explicitly: **Sources → Open GraphML…**, then select the `RiskProcessor.graphml` named above and choose **Open**. The **Topology** tab shows the dependencies. **Graph** is a different tab, for charts. Opening the log alone did not discover its graph in the checked session.
3. In **Records**, click the row with `recordIndex` **3**, then **4**, then **5**, keeping Topology selected. The graph shows **2**, **3** and **1** components that ran, respectively. The **Record detail → Logical** view shows their logged values. Use `recordIndex`, not the row's position after filtering.

GraphML also contains the framework's own nodes. With scaffolding hidden, Topology shows the four business nodes and the two event inputs.

Those three records answer both questions below without an assistant. The [Analyser's guided tour](https://telaminai.github.io/fluxtionauditlog-analyser/start/tour-and-sample/) explains the rest of the window.

To ask an assistant as well, [connect it to the Analyser](../observe/analyser.md#what-an-assistant-can-do-in-the-analyser) and open your copied project in the assistant too. The [Claude route on a Mac](with-claude.md) includes the plugin setup. The equivalent tool is `analyser_open`, with `log` and `graphml` set to the absolute paths of the two files above. Wait until both files finish loading before selecting a record.

In the recorded conversation below, the assistant built and ran the example, then opened its log and graph. It first asked permission to replace another project's open log. The quoted answers are unchanged; tool lines and the closing notes of the first answer are omitted. The blue numbered spotlights are the assistant's annotations in the Analyser.

## Why did only the second trade raise an alert?

**Asked:**

> Build and run this example as its README says, and open its log with its graph in the Analyser. Then show me there: why did the first trade raise no alert, and the second one did?

<figure class="story-shot evidence-shot">
  <div class="shot-scroll" tabindex="0" role="region" aria-label="Records detail; scroll horizontally on a small screen" style="--shot-width:692px;width:692px;max-width:100%;margin-bottom:.75rem">
    <img src="../../assets/start/first-run-1-trades-2026-12-29-detail-records.webp" width="692" height="232" loading="lazy" alt="Records 3 and 4 highlighted with callouts comparing risk 50 with risk 150 against the limit of 100.">
  </div>
  <div class="shot-scroll" tabindex="0" role="region" aria-label="Graph detail; scroll horizontally on a small screen" style="--shot-width:530px;width:530px;max-width:100%;margin-bottom:.75rem">
    <img src="../../assets/start/first-run-1-trades-2026-12-29-detail-graph.webp" width="530" height="490" loading="lazy" alt="Risk and Alert highlighted in the dependency graph; callouts explain the true-or-false gate between them.">
  </div>
  <figcaption>Details from one screenshot. 29 December 2026 · Analyser 1.43.0 · examples v1.2.0-docs.2. Scroll a detail sideways on a small screen. <a href="../../assets/start/first-run-1-trades-2026-12-29-cropped.webp">See the whole window</a>.</figcaption>
</figure>

**Answered:**

> The first trade raised no alert because its risk was 50, under the limit of 100. The second took risk to 150, over the limit, so the alert fired. Both trades are lit in the Analyser now, numbered as below:
>
> - 1, first trade (record 3, quantity 5): the position became 5. At a price of 10, that makes the risk 50. Alert has no entry in this record.
> - 2, second trade (record 4, quantity 10): positions add up, so the position became 15 and the risk 150. Alert ran and logged 150.
> - 3, Risk: this is the gate. It ran on both trades, and its calc() method ends with return value > limit (Risk.java:21). That was false for 50 and true for 150.
> - 4, Alert: the processor calls it only when Risk returns true.

**Editorial correction:** the quoted `Risk.java:21` is the closing brace; the return statement is at [Risk.java:19](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.2/getting-started/first-processor-audited/src/main/java/com/acme/firstaudited/Risk.java#L19).

**Answer continued:**

> The missing Alert entry does mean Alert never ran, because this example traces every node call. The log doesn't record the true/false result itself; that part comes from the source code.
>
> Build and run: the build and its test passed, and the run printed the expected eight lines. The graph matches the log: it declares all four nodes that logged.

In this graph, [R6](../rules/index.md#r6) means true passes a change on and false stops it; [R8](../rules/index.md#r8) lets Risk's true answer activate Alert.

## Why did Risk not run on the last price?

**Asked:**

> Show me in the Analyser: why did Risk not run on the last price?

<figure class="story-shot evidence-shot">
  <div class="shot-scroll" tabindex="0" role="region" aria-label="Records detail; scroll horizontally on a small screen" style="--shot-width:692px;width:692px;max-width:100%;margin-bottom:.75rem">
    <img src="../../assets/start/first-run-2-last-price-2026-12-29-detail-records.webp" width="692" height="330" loading="lazy" alt="First and last price records highlighted: the first price changed from 0 to 10; the last remained 10.">
  </div>
  <div class="shot-scroll" tabindex="0" role="region" aria-label="Graph detail; scroll horizontally on a small screen" style="--shot-width:810px;width:810px;max-width:100%;margin-bottom:.75rem">
    <img src="../../assets/start/first-run-2-last-price-2026-12-29-detail-graph.webp" width="810" height="405" loading="lazy" alt="Price and Risk highlighted; Price ran, while Risk has no invocation in the selected last-price record.">
  </div>
  <figcaption>Details from one screenshot. 29 December 2026 · Analyser 1.43.0 · examples v1.2.0-docs.2. Scroll a detail sideways on a small screen. <a href="../../assets/start/first-run-2-last-price-2026-12-29-cropped.webp">See the whole window</a>.</figcaption>
</figure>

**Answered:**

> Risk didn't run because the last price was 10 again, the same as before. Nothing it depends on had changed, so the processor skipped it. It's lit in the Analyser now, numbered as below:
>
> - 1, first price (record 2): the price went from its starting value of 0 to 10. That is a change, so Price returned true and Risk ran.
> - 2, last price (record 5): the price was 10 and stayed 10. Price ran and logged lastPrice: 10.0, and it is the only node in the record.
> - 3, Price: onTick() compares the new price with the previous one and returns true only if they differ (Price.java:9). Here it returned false.
> - 4, Risk: the processor calls it only if Price or Position reports a change during that event (RiskProcessor.java:925). Price reported none, and Position didn't run because this wasn't a trade.
>
> Alert didn't run either, because it depends on Risk returning true during the same event. The position was still 15 and the risk still 150, over the limit, but an unchanged price doesn't raise the alert again.
>
> As before, the log shows which nodes ran and their values, while the true/false results come from the source code. I also flagged record 5 with this explanation, so it stays after the spotlights go out.

You can check the cited [price comparison](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.2/getting-started/first-processor-audited/src/main/java/com/acme/firstaudited/Price.java#L7-L12) and the [generated Risk guard](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.2/getting-started/first-processor-audited/src/main/java/com/acme/firstaudited/generated/RiskProcessor.java#L924-L926) in the same published example.

## Find the same records

`recordIndex` is the Analyser's count of the file's audit-record documents, starting at **0**; it is not a field stored in the YAML or a row's position after filtering. Records 0 and 1 are Init and Start; 6 and 7 are Stop and TearDown.

| recordIndex | Input | Recorded calls and values |
|---|---|---|
| 2 | Price 10 | Price: 10; Risk: 0, limit 100; no Alert entry |
| 3 | Trade 5 | Position: 5; Risk: 50, limit 100; no Alert entry |
| 4 | Trade 10 | Position: 15; Risk: 150, limit 100; Alert: 150 |
| 5 | Price 10 again | Price: 10; no Risk or Alert entry |

The application enables invocation tracing before the first input. For this complete capture, the absent invocation entries establish the skipped calls. The log contains the values the nodes explicitly wrote; the true/false answers above come from reading the source. A missing value in an incomplete capture would not establish non-execution: see [capture coverage](../observe/audit.md#read-in-recorded-order-and-check-coverage).

Try the two questions with your own run. Spotlights clear on the next click or view change. Flags stay while this log is open; save a report to keep them. Your assistant's wording may differ. For the next, larger example, follow the [gym story](../from-words-to-system.md).
