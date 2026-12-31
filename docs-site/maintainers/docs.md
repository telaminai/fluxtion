# Maintain this documentation

<p class="lead">Keep each explanation in one place and each reported result tied to its source.</p>

## Choose the owner before editing

The execution rules own scheduling semantics. Feature guides link rules by number and explain API use. The Analyser owns text-format grammar and investigation workflows; Fluxtion owns binary FLXA encoding and producer configuration. Historical release notes keep their original versions. Use the [glossary](../reference/glossary.md) and [FAQ](../reference/faq.md) as indexes, not competing explanations.

## Examples come from checked source

Keep runnable examples and their assertions in the versioned examples project. Include a marked source region and the expected lines asserted by its test; provide the full source and a run command. Do not copy one output by hand into several guides or make a missing tag fall back to `main`.

The original v1.2.0 catalogue's inclusion script checks source/test/receipt digests, runtime and release identity, marker boundaries and a passing named test. A release requires the approved tag to match the checked source. Preview source mode must be explicitly labelled. The authoring steps are in [the inclusion workflow](../assets/docs/example-inclusion.txt).

The v1.2.0-docs.1 additions use public source snapshots under `public-inputs/updates`, with source URLs, commits, full-file and excerpt digests in `public-inputs/manifest.json`. The build verifies those digests; reported Java test results remain separate release evidence, not tests run by MkDocs. Compare snapshots with the exact public tag before updating them. Keep the older catalogue receipt on its original tag, and distinguish the service-free default checks from the opt-in DSL checks.

Older diagnostic fragments, historical records and authoring snippets need their own clear provenance and migration tracking. A fixture checks its named scenario; it does not prove every rule or every application. Performance figures need dated conditions and raw evidence; new graphs use a reproducible plotting script.

## Check a documentation change

Build with strict MkDocs validation, check every local page/asset/anchor and the search index, then inspect the affected pages at desktop and phone widths. Preserve source/output literals when reformatting Java. Confirm version pins and historical exceptions separately. Run the external-link check before release: owned addresses and artifacts must pass; third-party failures warn. Review final destinations as well as status codes. javadoc.io can answer a missing version with an old-version list and HTTP 200. The hosted [Javadoc](../reference/javadoc.md) is pinned and checked separately against exact class, method and tagged-source destinations.

Keep old-address redirects and meaningful anchors when moving pages. Recheck incoming links after merges, especially diagnostics and format sections. Keep private review notes outside the public document tree. Publishing is a separate action after the repository's review and release checks.

---


## Maven stage reference {#maven-stage-order}

<span id="integrate-in-this-order"></span><span id="why-phase-order-matters"></span>

[Maven integration](../build/existing-maven.md) owns the complete plugin block and its phase table. [Generate and reuse](../build/compile.md#staged-build) describes the larger examples' staged alternative. Keep build instructions on those pages rather than maintaining a second starting point here.
