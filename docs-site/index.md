---
hide:
  - toc
  - navigation
---
<div class="hero hero-story">
<p class="eyebrow">FLUXTION · JAVA EVENT PROCESSING</p>
<h1>Deterministic execution.<br>Automated and compiled.</h1>
<p class="hero-lead">Published rules. Predictable behaviour. Audit records that show what ran.</p>
<p class="hero-note">Describe your application in ordinary words. AI helps you build it. Compiled Java runs it, following published rules.</p>
<p class="hero-note">For the business overview, see <a href="https://telamin.com/">Telamin</a>.</p>
<div class="hero-actions"><a class="primary-link" href="from-words-to-system/">See how it works <span aria-hidden="true">→</span></a><a class="secondary-link" href="rules/">Explore the thirteen rules <span aria-hidden="true">↗</span></a></div>
</div>

<div class="journey-strip" aria-label="Describe, assemble, compile, run, understand, correct, then sign off. Repeat the build and checking steps until you agree the result."><span>Describe</span><b aria-hidden="true">→</b><span>Assemble</span><b aria-hidden="true">→</b><span>Compile</span><b aria-hidden="true">→</b><span>Run</span><b aria-hidden="true">→</b><span>Understand</span><b aria-hidden="true">→</b><span>Correct</span><b aria-hidden="true">→</b><strong>Sign off</strong></div>
<p class="journey-caption">AI helps you design it. It doesn't run it.</p>
<p class="journey-caption">Runs inside your application, or in Mongoose: <a href="run/deployment-and-resilience/">choose how it is kept alive.</a></p>

<section class="ai-design" aria-labelledby="ai-design-title">
<h2 id="ai-design-title">Design it with AI. Keep what it builds.</h2>
<div class="ai-design-grid">
<a class="start-card" href="from-words-to-system/"><h3>You design with AI.</h3><p>Say what you want in ordinary words, and agree on the examples.</p></a>
<a class="start-card" href="build/with-ai/"><h3>AI puts the parts together.</h3><p>It writes small Java components and says what depends on what.</p></a>
<a class="start-card" href="rules/"><h3>Fluxtion writes the coordination.</h3><p>The calls between the parts follow published rules. Less AI-written code to check, and more of your application behaves predictably.</p></a>
<a class="start-card" href="understand/why-with-ai/"><h3>Change your AI whenever you like.</h3><p>The code, the instructions and the tests are in your own project. Another assistant, or a person, can carry on.</p></a>
</div>
</section>

[Put a gate in front of an AI agent](build/ai-gate.md): run six refund cases, with fixed limits, human approval and recorded outcomes.

<div class="code-intro"><div><p class="eyebrow">FROM THE STORY TO THE JAVA</p><h2>A small graph.<br>A result you can read.</h2><p>You declare what depends on what. Fluxtion works out the calls, and works them out again after every change.</p><p>Here, risk uses price and position; alert depends on risk. The published first-processor project contains the complete files and an output test.</p></div><div class="graph-panel">
<p class="eyebrow">YOU DECLARE THE RELATIONSHIPS</p>
<svg viewBox="0 0 440 230" role="img" aria-labelledby="graph-title graph-desc"><title id="graph-title">Price and position feed risk, then alert</title><desc id="graph-desc">Left to right: price and position are parents of risk. Risk is the parent of alert.</desc><defs><marker id="arrow" markerWidth="8" markerHeight="8" refX="6" refY="3" orient="auto"><path d="M0,0 L6,3 L0,6" fill="none" stroke="#5e7184" stroke-width="1.4"/></marker></defs><g fill="none" stroke="#5e7184" stroke-width="1.7" marker-end="url(#arrow)"><path d="M118 65 C151 65 150 115 184 115"/><path d="M118 165 C151 165 150 115 184 115"/><path d="M274 115 H326"/></g><g fill="#fff" stroke="#c7d2dc"><rect x="14" y="38" width="104" height="54" rx="10"/><rect x="14" y="138" width="104" height="54" rx="10"/><rect x="184" y="88" width="90" height="54" rx="10"/><rect x="326" y="88" width="100" height="54" rx="10"/></g><g font-family="ui-monospace,monospace" font-size="17" font-weight="600" text-anchor="middle" fill="#172b3a"><text x="66" y="71">price</text><text x="66" y="171">position</text><text x="229" y="121">risk</text><text x="376" y="121">alert</text></g></svg>
<p class="diagram-caption">Price and position come before risk.<br><strong>The compiler supplies the calls.</strong></p>
</div></div>

<div class="code-pair"><div><p class="eyebrow">YOU WRITE THE RELATIONSHIPS AND THE LOGIC</p><pre><code>Price p = new Price();
Position q = new Position();
Risk r = new Risk(p, q);
Alert a = new Alert(r);
cfg.addNode(p, &quot;price&quot;);
cfg.addNode(q, &quot;position&quot;);
cfg.addNode(r, &quot;risk&quot;);
cfg.addNode(a, &quot;alert&quot;);

// Inside Risk: references to price and position
public double limit = 100;
@OnTrigger public boolean calc() {
    System.out.println(&quot;risk&quot;);
    value = price.last * position.pos;
    return value &gt; limit;
}</code></pre></div><div><p class="eyebrow">THE FOUR INPUTS · THEIR OUTPUT</p><pre><code>Tick[price=10.0]
  → [price, risk]
Trade[qty=5]
  → [position, risk]
Trade[qty=10]
  → [position, risk, alert 150.0]
Tick[price=10.0]
  → [price]</code></pre></div></div>

The unchanged price produces no further risk calculation. [Run your first processor and read its test →](start/first-processor.md)

<div class="benefit-grid benefit-three">
<a href="understand/benefits/#the-order-is-worked-out-for-you"><strong>The order is worked out for you.</strong><span>Regenerate after a dependency changes.</span></a>
<a href="understand/benefits/#the-same-events-give-the-same-calls"><strong>The same events give the same calls.</strong><span>Repeat tests under the same conditions.</span></a>
<a href="understand/benefits/#it-is-compiled-before-it-runs"><strong>It is compiled before it runs.</strong><span>Inspect the Java before deployment.</span></a>
</div>

<div class="section-intro"><span class="eyebrow">TWO WAYS TO BEGIN</span><h2>Start where you work.</h2></div>
<div class="start-grid">
<a class="start-card" href="start/with-claude/"><span class="card-kicker">01 / WITH AN ASSISTANT</span><h3>Claude on a Mac <span>↗</span></h3><p>Describe your business rules. Build a small application. In the Analyser, ask, and your assistant shows you the record.</p><p>For Linux, Windows or another assistant, see the Java and Maven route; its recorded build was checked on macOS.</p><span class="card-meta">Describe · build · investigate</span></a>
<a class="start-card" href="start/by-hand/"><span class="card-kicker">02 / WITH YOUR OWN TOOLS</span><h3>Java and Maven <span>↗</span></h3><p>Download the starter, build its included processor and check six concrete outputs with your own tools.</p><span class="card-meta">Download · build · check</span></a>
</div>


[Licence, generation credits and runtime use](start/licence-and-cost.md)

## Why a compiler? Why AI?

A compiler can work out the whole graph again when dependencies change. Improvements to generation can reach your application when you regenerate. [Why compile →](understand/why-compile.md)

An assistant can help write the components while the compiler handles their coordination. You decide whether the result meets your intent. [Why AI fits →](understand/why-with-ai.md)

## What deterministic means here

**What you sign off is what keeps running.** An application or software agent built with Fluxtion doesn't learn, rewrite itself or change its structure while it runs. Once you've accepted a build, its logic and the rules for its calls stay fixed until someone deliberately replaces it.

**That's different from an AI agent that decides as it goes.** There, tomorrow's answer to the same question may not be the one you approved today.

**Every change is a new build.** You can compare it with the last one, run the same tests, and sign it off again.

**You can show what it did.** With event auditing and invocation tracing switched on, runtime records show the events, calls and values captured by your audit settings. Keep those records with the matching build you signed off, and you can trace a recorded decision back to its compiled code. The log doesn't name the build itself, so store the two together. That gives you records to show a regulator, and a direct starting point when debugging. [See a log →](observe/audit.md)

*In precise terms:* the same build, starting state and events in the same order give the same calls, as long as your own components behave consistently. If a component reads the clock, uses a random number or asks an AI model, that answer can vary. So can settings you load while it runs. Make those part of what you test and sign off.

[Sign off the build](from-words-to-system.md#sign-off) · [Execution rules](rules/index.md) · [Failed events](run/events.md)

!!! info "Versions and evidence"
    The graph above ran on runtime **1.2.0** with compiler **1.1.0**. Fluxtion is **[tested against more than 300 worked cases on version 1.2.0](test/evidence.md#worked-case-results)**; see the [known limits](reference/limits.md). The Java starter has its own [recorded version and result](start/by-hand.md#versions-and-evidence).
