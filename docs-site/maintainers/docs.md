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


## Add Fluxtion to an existing Maven project — reference detail {#maven-stage-order}


Start from the Java starter's POM, not a standalone `scan` execution. Generation needs compiled model classes; the staged generated processor then needs its own compile before promotion. The [manual starting route](../start/by-hand.md) records the checked, unchanged starter build and its exact versions. Keep that version set together until you deliberately upgrade and recheck it.

This section describes the staged scaffold. [Your first processor](../start/first-processor.md) deliberately uses a smaller POM: after a graph change, generation follows compilation, so its instructions require a second build to compile the new source. Do not combine the two pipelines' commands.

### Integrate in this order

1. Put graph definitions and node classes in named packages. Choose a separate generated package and an explicit class name.
2. Bring over the starter's repositories, dependency management and builder/runtime separation. The current release pair is in [versions](../reference/versions.md); it differs from the starter check.
3. Transfer the resource, compiler, Fluxtion and staging-cleanup executions together, preserving their order and properties. Replace every occurrence of the starter package with your chosen package, including exclusions, relocation, generation and promotion destinations.
4. Retain the force-regeneration and skip profiles as a unit. Keep the generated source, matching resources and request stamp under version control if using ensure-mode reuse.
5. Check an unchanged build, a graph change, a node rename/removal, and a failed test. Inspect the generated diff and packaged contents, not just Maven's exit status.

### Why phase order matters

| Stage in the Java starter | Required result |
|---|---|
| `initialize` | Clear previous staging artifacts |
| `generate-sources`: prepare | Recover interrupted promotion and decide whether stale generated source must be excluded |
| `process-resources` | Copy resources, compile the current model, then scan and stage reused/regenerated source |
| `compile` | Compile staged source, then promote only the generated package |
| `test` and `package` | Verify behaviour and package the resulting application |

Promotion happens before tests. A processor that compiles but fails a test can already be present under `src/`; restore or review that change before committing. After a class/package rename, run a clean build to avoid packaging stale classes or GraphML from `target`.

The recorded starter command is `mvn package`; the Java force profile is `mvn -Pgenerate-fluxtion package`. Forced or changed generation needs [sign-in](../build/sign-in.md). The starter check established unchanged reuse and six fixture outputs; it did not exercise regeneration or this project's adaptations. Validate those in your own build before relying on them.

For failures, use [generated processor troubleshooting](../troubleshooting/generated-processor.md). The [shared generation contract](../build/compile.md) explains when reuse is valid.
