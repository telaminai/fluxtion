---
hide:
  - navigation
---
# From words to a system

<div class="story-page"></div>

<p class="lead">AI helps you design it. It doesn't run it.</p>

!!! tip "Try it yourself"
    Install Claude and the Analyser first: [Start with Claude on a Mac](start/with-claude.md). On Linux or Windows, or with another assistant, follow the [Java and Maven route](start/by-hand.md).


**Ben has paid. Why was he turned away?**

<figure class="story-shot evidence-shot hero-evidence" id="ben-before"><p class="shot-hint">Original screenshot · open full size for detail; swipe sideways on phones</p><div class="shot-scroll" tabindex="0" role="region" aria-label="Version 1: Ben is refused as full, though Ana alone is inside. Scroll to inspect the full screenshot."><img src="../assets/gym/2-why-was-ben-refused.png" width="1848" height="925" style="--shot-width:1848px" loading="eager" alt="Three callouts link record 10 to the Door node and its logged values: member m2, paid true, inside 2, REFUSED, full: 2 of 2 inside. The assistant explains that Ana was counted twice."></div><figcaption><strong>Version 1: Ben is refused as full, though Ana alone is inside.</strong><br>Inspect the original: <a href="../assets/gym/2-why-was-ben-refused.png">open it at full size</a>.</figcaption></figure>

Claude lit these three places itself, using the Analyser's own tools. Nobody drew on the picture.

Every audit record on this page was pulled from a running Mongoose server on one Mac, not from a test harness.

<p class="story-versions">Built from the public Java starter with runtime 1.2.0, compiler 1.1.0 and Mongoose 1.4.0, generated with the same compiler, run by us; a user's first build of this gym graph needs a sign-in. The original Analyser pictures use version 1.42.3. Record numbers count from 0; the Analyser's status bar counts from 1.</p>


Describe the application and its tests in ordinary words. Work with an assistant to assemble components, compile them, run locally and inspect the evidence. Repeat until you agree the result, then test and run that exact build. Its events run as compiled Java; no model, prompt or tokens are needed unless the application itself calls an AI service.

<picture class="loop-picture"><source media="(max-width: 600px)" srcset="../assets/authoring-loop-mobile.svg"><img class="loop-diagram" src="../assets/authoring-loop.svg" alt="Describe; loop through Assemble, Compile, Run, Understand and Correct; leave the loop at your sign-off."></picture>

Follow one small gym application through two recorded versions. The first matches the stated expectations but counts one person twice. The second changes that rule. Both pass their tests: deciding what the tests should require is part of the work.

## 1. Describe {#describe}

**You** name the outcomes, examples and expected results before implementation. This was the request:

> Build a small gym application. People join with a member id and a name, and they pay. Only paid members may enter, and no more than two people may be inside. When someone is refused, say why. Members can leave again. Before you build, tell me the rules as you understand them, and what you expect to happen for a small day of events.

The assistant answered before building:

> The rules as I understand them:
>
> 1. A person joins with a member id and a name. Joining does not mean they have paid.
> 2. A member pays. After that they count as paid.
> 3. At the door, someone who is not a member is refused: "not a member".
> 4. A member who has not paid is refused: "not paid".
> 5. A paid member gets in only if fewer than two people are inside. Otherwise they are refused: "full".
> 6. A member who leaves brings the number inside down by one.
> 7. Every decision at the door is written out with the member, whether they paid, how many are inside, the decision and the reason.
>
> One thing your words leave open: what happens if someone who is already inside taps in again. I'll build exactly what you said, so they are checked like anyone else and, if there is room, let in and counted again.

It laid out a day of thirteen events before building. Ana, Ben and Cleo join; they pay and try the door; Ana taps twice, then later leaves. The expected results included that second admission. [Describe outcomes, not classes](understand/why-with-ai.md#describe-outcomes-not-classes).


## 2. Assemble {#assemble}

**The assistant** writes components with the starter's authoring rules to guide it. Components can also come from suppliers' jars. [Daily AI authoring](build/with-ai.md) · [Supplier components](build/vendor-components.md).

For the gym, it chose three parts: **Members** knows who joined and paid; **Occupancy** holds how many are inside; **Door** asks those components and decides. Each door decision records the member, payment status, count, decision and reason. The first version’s `onEnter` decision is below, exactly as recorded. Open the view below it for the complete file. It checks membership, payment and capacity; it does not yet check whether this person is already inside.

```java title="Door.java — version 1: onEnter"
    public boolean onEnter(Enter enter) {
        String id = enter.memberId();
        boolean paid = members.isPaid(id);
        String decision = "REFUSED";
        String reason;
        if (!members.isMember(id)) reason = "not a member";
        else if (!paid) reason = "not paid";
        else if (occupancy.full()) reason = "full: " + occupancy.inside() + " of " + Occupancy.CAPACITY + " inside";
        else {
            occupancy.admit();
            decision = "ADMITTED";
            reason = "paid and room inside";
        }
        publish("ENTER", id, paid, decision, reason);
        return false;
    }
```

??? info "Open the complete Door.java — version 1"

    ```java
    package com.example.gym.node;

    import com.example.gym.event.Enter;
    import com.example.gym.event.Leave;
    import com.telamin.fluxtion.runtime.annotations.OnEventHandler;
    import com.telamin.fluxtion.runtime.audit.EventLogNode;
    import com.telamin.fluxtion.runtime.output.SinkPublisher;

    /** Decides each tap at the door, asking members and occupancy, and writes every decision with its reason. */
    public class Door extends EventLogNode {

        /** One output line per door event. */
        public record Decision(String action, String member, String name, boolean paid, int inside, String decision, String reason) {}

        public SinkPublisher<Object> sinkOutput = new SinkPublisher<>("output");
        private final Members members;
        private final Occupancy occupancy;

        public Door(Members members, Occupancy occupancy) {
            this.members = members;
            this.occupancy = occupancy;
        }

        @OnEventHandler
        public boolean onEnter(Enter enter) {
            String id = enter.memberId();
            boolean paid = members.isPaid(id);
            String decision = "REFUSED";
            String reason;
            if (!members.isMember(id)) reason = "not a member";
            else if (!paid) reason = "not paid";
            else if (occupancy.full()) reason = "full: " + occupancy.inside() + " of " + Occupancy.CAPACITY + " inside";
            else {
                occupancy.admit();
                decision = "ADMITTED";
                reason = "paid and room inside";
            }
            publish("ENTER", id, paid, decision, reason);
            return false;
        }

        @OnEventHandler
        public boolean onLeave(Leave leave) {
            publish("LEAVE", leave.memberId(), members.isPaid(leave.memberId()), "LEFT", "member left");
            return false;
        }

        private void publish(String action, String id, boolean paid, String decision, String reason) {
            int inside = occupancy.inside();
            auditLog.info("member", id).info("paid", paid).info("inside", inside).info("decision", decision).info("reason", reason);
            sinkOutput.publish(new Decision(action, id, members.name(id), paid, inside, decision, reason));
        }
    }
    ```


[Open the component source](assets/gym/Door-v1.java).


## 3. Compile {#compile}

**Fluxtion** works out the calls from the declared graph and generates the processor. The calls follow the [published rules](rules/index.md), within the [stated determinism scope](index.md#what-deterministic-means-here). The Java build compiles the result. [Generate and reuse a processor](build/compile.md).

Here is the recorded gym graph in the Analyser. Join and Pay feed Members; Leave feeds Occupancy; Door depends on their state and handles entry. The framework's own nodes are hidden in this view.

<figure class="story-shot evidence-shot" id="shot-3"><p class="shot-hint">Original screenshot · open full size for detail; swipe sideways on phones</p><div class="shot-scroll" tabindex="0" role="region" aria-label="What Fluxtion worked out: the gym graph. Scroll to inspect the full screenshot."><img src="../assets/gym/1-graph.png" width="860" height="760" style="--shot-width:860px" loading="lazy" alt="Join and Pay point to Members, Leave points to Occupancy, and Members, Occupancy, Enter, Leave and SinkPublisher point to Door. Version 1; version 2 has the same graph."></div><figcaption><strong>What Fluxtion worked out: the gym graph.</strong><br>Inspect the original: <a href="../assets/gym/1-graph.png">open it at full size</a>.</figcaption></figure>



The pictures show the recorded application run. [Start with Claude](start/with-claude.md) for the public setup route; [compiler sign-in](build/sign-in.md) is needed to generate a changed graph.

<a id="run-locally"></a>
## 4. Run it on a server {#run-on-a-server}

**Run the published example:** [download both gym versions and follow their commands](run/mongoose.md#download-and-build). They use the same thirteen inputs and seven decisions as this story. The commands and screenshots below retain the original capture's launcher, processor name and port; the downloadable bundle has its own host configuration.

From the built gym project's directory:

<div class="run-choices"><section><h3>Do it yourself</h3><pre><code>./run-server.sh</code></pre></section><section><h3>Ask your assistant</h3><p>“Start the gym server, export its audit log and open it in the Analyser.”</p></section></div>

### How does the assistant know what to do?

1. Your project carries its own instructions: how to build, start, stop, export and deploy. They are ordinary files under version control, next to the scripts.
2. The Analyser tells the assistant which instructions the project has, through its MCP tool `analyser_context`.
3. The assistant reads them and runs the project's own scripts, **with the permissions you give it**.

The MCP tool shows the assistant which instructions and scripts your project has: their name, description and path. **It does not hand over their contents, and the Analyser never runs them or controls the server.** Instructions stay in your repository, where a person reviews every change. The Java starter has eight pointers, including `run-mongoose-server` and `host-operations`.

[Runbooks, glossary and saved analyses](https://telaminai.github.io/fluxtionauditlog-analyser/ai-and-runbooks/) explains how this works.

??? info "What the assistant receives: runbook pointers"

    This JSON fragment is from the public runbooks guide:

    ```json
    "runbooks": [
      {"name": "deploy",  "path": "ops/deploy.md",  "resolved": "/work/quote/ops/deploy.md",  "exists": true,  "from": "project",
       "note": "a pointer — read the file from the repository; the analyser stores no instructions and executes nothing"},
      {"name": "restart", "path": "ops/restart.md", "resolved": "/work/quote/ops/restart.md", "exists": false, "from": "project", "note": "…"}
    ],
    ```

These gym runs were started, exported and stopped by Claude, using the starter's scripts.


<figure class="story-shot evidence-shot" id="server-overview"><p class="shot-hint">Original screenshot · open full size for detail; swipe sideways on phones</p><div class="shot-scroll" tabindex="0" role="region" aria-label="Mongoose overview at 127.0.0.1:8217 shows marketProcessor recording, input and output bindings, and the full yellow warning that authentication is disabled for local development only."><img src="../assets/gym/8-server-overview.png" width="1500" height="1000" style="--shot-width:1500px" loading="lazy" alt="Mongoose overview at 127.0.0.1:8217 shows marketProcessor recording, input and output bindings, and the full yellow warning that authentication is disabled for local development only."></div><figcaption><strong>Your application, running on a server.</strong> Mongoose's web console: one processor, recording its audit log; its input and its output<br>Inspect the original: <a href="../assets/gym/8-server-overview.png">open it at full size</a>.</figcaption></figure>

<figure class="story-shot evidence-shot" id="server-wiring"><p class="shot-hint">Original screenshot · open full size for detail; swipe sideways on phones</p><div class="shot-scroll" tabindex="0" role="region" aria-label="Mongoose Navigator shows input feeding processor-agent, then marketProcessor, then output. The console authentication-disabled warning remains visible."><img src="../assets/gym/9-server-wiring.png" width="1500" height="1000" style="--shot-width:1500px" loading="lazy" alt="Mongoose Navigator shows input feeding processor-agent, then marketProcessor, then output. The console authentication-disabled warning remains visible."></div><figcaption><strong>How the server connects it.</strong> Events come in from a file, one agent thread runs the processor, and its decisions go out to a file<br>Inspect the original: <a href="../assets/gym/9-server-wiring.png">open it at full size</a>.</figcaption></figure>

### The records come from this server

**Mongoose** hosts the processor and captures its audit. These unedited pictures show the corrected gym on runtime 1.2.0 and Mongoose 1.4.0, recorded on 29 December 2026. `marketProcessor` is the starter's processor name; it was not renamed for the gym. The normal starter port is 8181; this run used 8217 because 8181 was already taken.

The yellow bar is accurate: console sign-in is off in this local example. Configure sign-in before making a deployment available beyond this local setup.

Each version gave exactly the seven decisions agreed for it; the agreement itself was corrected in version 2. Export from the running corrected server yielded fourteen records: one log-control record and the thirteen events of the day. The server was still listening after export. In a separate live check, appending `LEAVE m2` produced Ben's departure and a count of one within three seconds.

The Analyser's record indexes count from zero. Its status bar and the server console count from one: the console's **10 is record 9**, Ana's second tap. The control record makes each business record index match its event number in this thirteen-event day. [Host with Mongoose](run/mongoose.md) · [Audit authoring](observe/audit.md).

## 5. Understand {#understand}

**You and the assistant** inspect the same evidence. Through MCP, the assistant can select a record, show a graph, spotlight values and investigate what happened. Its explanation should point to the record that supports it. [Inspect a run with the Analyser](observe/analyser.md).

!!! info "How the assistant points at the evidence"
    You ask in words. The assistant opens the log and graph, finds the record, and lights the row, the node and the logged entry in the window you are looking at. This is the Analyser's supported `analyser_spotlight` tool, reached through MCP.

    The words in a callout are the assistant's; the values beside them are the record's. A spotlight disappears at the next click; a finding worth keeping is saved as a flag or in a report.

??? info "The real spotlight call behind Ben's picture"
    Captured on 29 December 2026 with Analyser 1.42.3. Tool: `analyser_spotlight`.

    ```json
    {"targets": [
      {"target": "records:row:10",     "caption": "Record 10: Ben (m2) has paid and taps in"},
      {"target": "topology:node:door", "caption": "The door decides: REFUSED, full: 2 of 2 inside"},
      {"target": "detail:node:door",   "caption": "inside: 2, but only Ana is inside: she was counted twice"}
    ]}
    ```

The next request was:

> Someone taps in twice at the door. What does the system do? Show me in the record.

The answer was that it lets Ana in twice and counts her twice. Record 8 admits her with one inside. Record 9 admits the same member again with two inside. Record 10 then refuses Ben as full, even though only Ana has entered.

[Look back at Ben’s refusal](#ben-before): record 10 is the result we are investigating.

The three callouts connect the selected row, the Door node and the whole logged entry. The assistant names the value that explains the refusal: `inside: 2`. Look back one event to see how it got there.

<figure class="story-shot evidence-shot" id="shot-4"><p class="shot-hint">Original screenshot · open full size for detail; swipe sideways on phones</p><div class="shot-scroll" tabindex="0" role="region" aria-label="What really happened: Ana&#x27;s second tap was admitted again. Scroll to inspect the full screenshot."><img src="../assets/gym/3-ana-counted-twice.png" width="670" height="760" style="--shot-width:670px" loading="lazy" alt="Version 1, record 9. Numbered callouts select Ana’s second tap and the door entry: member m1, paid true, inside 2, decision ADMITTED, reason paid and room inside. The previous count of 1 is from record 8."></div><figcaption><strong>What really happened: Ana&#x27;s second tap was admitted again.</strong><br>Inspect the original: <a href="../assets/gym/3-ana-counted-twice.png">open it at full size</a>.</figcaption></figure>

The annotations explain the record; they are the assistant's words. The audit records the count, not the names of everyone inside. The thirteen-event input and the earlier records supply the context for “Ana counted twice”.

## 6. Correct {#correct}

**On your word**, the assistant changes the components, builds again and runs the same input. The request was:

> That's not right. A person who is already inside must be refused, and must not count twice. Change it, run the same day again, and show me what changed and what stayed the same.

Occupancy now keeps who is inside, not just a count. Door checks “already inside?” before “full?”. The assistant wrote down the new expected answers before running the same day again.

| Same event | Version 1 | Version 2 |
|---|---|---|
| Record 9: Ana's second tap | ADMITTED; 2 inside | REFUSED, already inside; 1 inside |
| Record 10: Ben taps in | REFUSED, full; 2 inside | ADMITTED; 2 inside |

<div class="correction-pair">
<figure class="story-shot evidence-shot" id="shot-5"><p class="shot-hint">Original screenshot · open full size for detail; swipe sideways on phones</p><div class="shot-scroll" tabindex="0" role="region" aria-label="What changed: Ana&#x27;s second tap is refused; still one inside. Scroll to inspect the full screenshot."><img src="../assets/gym/4-after-the-change.png" width="670" height="760" style="--shot-width:670px" loading="lazy" alt="Version 2, record 9. The same view now shows member m1, paid true, inside 1, decision REFUSED and reason already inside. Two callouts identify the event and its door entry."></div><figcaption><strong>What changed: Ana&#x27;s second tap is refused; still one inside.</strong><br>Inspect the original: <a href="../assets/gym/4-after-the-change.png">open it at full size</a>.</figcaption></figure>
<figure class="story-shot evidence-shot" id="ben-after"><p class="shot-hint">Original screenshot · open full size for detail; swipe sideways on phones</p><div class="shot-scroll" tabindex="0" role="region" aria-label="Version 2: Ben has paid and is admitted; two inside. Scroll to inspect the full screenshot."><img src="../assets/gym/5-ben-gets-in.png" width="670" height="760" style="--shot-width:670px" loading="lazy" alt="Version 2, record 10. Callouts identify Ben’s tap and the door values: member m2, paid true, inside 2, ADMITTED, paid and room inside."></div><figcaption><strong>Version 2: Ben has paid and is admitted; two inside.</strong><br>Inspect the original: <a href="../assets/gym/5-ben-gets-in.png">open it at full size</a>.</figcaption></figure>
</div>

<details class="more-evidence"><summary>Compare the whole recorded day, record by record</summary>
<figure class="story-shot evidence-shot" id="day-before"><p class="shot-hint">Original screenshot · open full size for detail; swipe sideways on phones</p><div class="shot-scroll" tabindex="0" role="region" aria-label="Version 1 reaches two at Ana&#x27;s second tap. Scroll to inspect the full screenshot."><img src="../assets/gym/6-inside-over-time-v1.png" width="1400" height="290" style="--shot-width:1400px" loading="lazy" alt="Records 6 to 13, with record, event, member, decision, inside and reason columns. The counts are 0, no value for Pay, 1, 2, 2, 2, 1, 2. Records 9, 10, 11 and 13 are shaded at the limit of two."></div><figcaption><strong>Version 1 reaches two at Ana&#x27;s second tap.</strong><br>Inspect the original: <a href="../assets/gym/6-inside-over-time-v1.png">open it at full size</a>.</figcaption></figure>
<figure class="story-shot evidence-shot" id="day-after"><p class="shot-hint">Original screenshot · open full size for detail; swipe sideways on phones</p><div class="shot-scroll" tabindex="0" role="region" aria-label="Version 2 refuses the second tap, then admits Ben. Scroll to inspect the full screenshot."><img src="../assets/gym/6-inside-over-time-v2.png" width="1400" height="290" style="--shot-width:1400px" loading="lazy" alt="The matching version 2 table. Counts are 0, no value for Pay, 1, 1, 2, 2, 1, 2. Record 9 refuses m1 as already inside; record 10 admits m2. Records 10, 11 and 13 are shaded at the limit of two."></div><figcaption><strong>Version 2 refuses the second tap, then admits Ben.</strong><br>Inspect the original: <a href="../assets/gym/6-inside-over-time-v2.png">open it at full size</a>.</figcaption></figure>
<p>The tables use record order. The run took only milliseconds, making a time chart too compressed to show the intermediate counts clearly.</p>
</details>

Every join and payment kept the same recorded values, as did Cleo's refusals, Ana's first entry and departure, and Cleo's final admission. From record 11 onward, equal counts conceal different people: version 1 counted Ana twice; version 2 counted Ana and Ben. The record does not list those names.

The component graph and generated processor source were unchanged; the component logic changed. This correction is evidence about a business rule, not an example of adding a dependency. [How calling order is worked out](understand/benefits.md#the-order-is-worked-out-for-you).

This shows the change with evidence for these inputs. [Test your own application](test/own-application.md).

<figure class="story-shot evidence-shot" id="server-replay"><p class="shot-hint">Original screenshot · open full size for detail; swipe sideways on phones</p><div class="shot-scroll" tabindex="0" role="region" aria-label="The running Mongoose console shows event 10 of 14, Enter for m1. The door entry reads paid true, inside 1, REFUSED, already inside. The full authentication-disabled warning is visible."><img src="../assets/gym/10-server-replay.png" width="1500" height="1000" style="--shot-width:1500px" loading="lazy" alt="The running Mongoose console shows event 10 of 14, Enter for m1. The door entry reads paid true, inside 1, REFUSED, already inside. The full authentication-disabled warning is visible."></div><figcaption><strong>Why was Ana refused? Asked of the running server.</strong> Its console replays the recorded events: Enter, then Door: <code>inside: 1</code>, REFUSED, “already inside”<br>Inspect the original: <a href="../assets/gym/10-server-replay.png">open it at full size</a>.</figcaption></figure>

The server console's **Replay** plays the recorded audit back on the graph; it does not execute the application again. It is showing the same corrected decision as record 9 above, under its one-based number 10.

## 7. Sign off {#sign-off}

**You** decide whether the results meet your criteria. Keep the accepted source, generated processor, dependency versions, tests and report together. Test the exact build you will run. Sign-off here is a person's decision.

The recorded run notes record these results for **each** gym version:

| Check | Recorded result |
|---|---|
| Maven tests | 2 run; 0 failures, errors or skipped tests |
| Gym decision test | All 7 expected door decisions checked |
| Starter fixture | PASS; all 7 output lines match |
| Local server output | Identical to the 7 expected lines |

The saved report puts the requested rule, the two changed records and the unchanged results alongside the untested cases. Its narrative boxes are explicitly labelled as the author's account, separate from log evidence.

<figure class="story-shot evidence-shot" id="report-for-sign-off"><p class="shot-hint">Original screenshot · open full size for detail; swipe sideways on phones</p><div class="shot-scroll" tabindex="0" role="region" aria-label="Evidence for your sign-off: asked, changed, same, not tested. Scroll to inspect the full screenshot."><img src="../assets/gym/7-report.png" width="1400" height="575" style="--shot-width:1400px" loading="lazy" alt="The saved version 2 report has four narrative boxes labelled the author’s account, not log evidence; links to records 9 and 10; and the recorded-count table. It states the request, changes, unchanged results and untested non-member and leave cases."></div><figcaption><strong>Evidence for your sign-off: asked, changed, same, not tested.</strong><br>Inspect the original: <a href="../assets/gym/7-report.png">open it at full size</a>.</figcaption></figure>

The tests do **not** cover a non-member at the door or someone leaving when they are not inside. Both versions passed their written expectations; those passes alone did not decide which business rule was right. The conversation records the correction, but no final human acceptance. **Decide whether this build meets your acceptance criteria.** [Check your criteria](test/own-application.md).


## 8. Deploy {#deploy}

The accepted jar and the same configuration file are what you take to another machine, together with `config/`, the starter's launcher/export/stop scripts, the required input files and a Java 21 runtime. Keep the jar unchanged. Adjust machine-specific paths and the port, and configure **console sign-in**, which is off in this example. Check output and audit destinations and the services the application needs.

From that project directory, the commands are:

<div class="run-choices"><section><h3>Do it yourself</h3><pre><code>./run-server.sh
./export-audit.sh
./stop-server.sh</code></pre></section><section><h3>Ask your assistant</h3><p>“Follow this project’s hosting instructions to deploy the accepted build, check it, and export its audit log.”</p></section></div>

The assistant follows your project’s hosting instructions. Add your own—for example, how your company deploys—and declare their pointers in the project. The assistant finds them in the same way, through `analyser_context`, then reads and runs them with its own tools and your permissions.


On the recorded local run, export wrote `logs/audit-marketProcessor.yaml` with fourteen records while the server kept running. Stop closed Chronicle capture and removed the registry entry. These scripts belong to the starter; use its runbook for the selected deployment. [Host with Mongoose](run/mongoose.md) links to the hosting documentation.

**This was one local machine. No remote machine, load or failover was tried here.** Moving the accepted artifacts is the deployment path; it is not evidence that another environment has already passed its checks.

## Three questions before you begin

**Why is it safe to let AI write it?** Small components, known coordination rules and recorded results make the work inspectable. They do not make AI infallible: you still check that the rules and results are what you meant, and that the inputs cover the important cases.

**What runs in production?** The compiled processor you accepted. No AI is needed to coordinate its events; your application may independently choose to call one.

**What is the same in development and production?** The generated code, when you keep the same build. The data, load and surrounding services are different; test those too.

[Take the first small step with Claude on a Mac →](start/with-claude.md) · [Start by hand →](start/by-hand.md)
