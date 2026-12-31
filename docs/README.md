# Retained documentation paths

The current documentation is authored in [`docs-site/`](../docs-site/) and published at [the Fluxtion documentation site](https://telaminai.github.io/fluxtion/). Plain `mkdocs build` builds that public site. This `docs/` directory is retained for existing raw-file links, released references and supporting assets; it is not the site's source directory. Historical text here can describe earlier behavior. Use the [current execution rules](../docs-site/rules/index.md) for the current release.

Known uses that must be preserved:

| Retained path | Consumer or purpose |
|---|---|
| [`claude.txt`](claude.txt) | Curated assistant authoring guide referenced by the Analyser. The site copies it byte for byte to `/claude.txt`; the complete rendered-site text is separate at `/claude-full.txt`. CI checks the guide's identity, 60,000-byte limit and 29 retained headings. |
| [`release-notes/upgrade-1.2.0.md`](release-notes/upgrade-1.2.0.md) | Linked directly by the public examples release README. |
| [`home/quickstart-aot.md`](home/quickstart-aot.md) | Released sign-in links use the old site route and anchors; the new site's redirect retains them. |
| [`reference/flxa-format.md`](reference/flxa-format.md), [`runtime/failed-event-cycles.md`](runtime/failed-event-cycles.md) | Referenced by runtime/conformance and event-cycle API comments. |
| [`images/tumbling_vs_sliding_windows.png`](images/tumbling_vs_sliding_windows.png) | Copied by the current documentation build to its retained public image URL. |
| [`troubleshooting/errors/fluxtion-diagnostics-1.0.schema.json`](troubleshooting/errors/fluxtion-diagnostics-1.0.schema.json) | Retained versioned schema; the current build serves the byte-identical copy under `docs-site/legacy-assets/`. |
| [`release-notes/find-repeats.py`](release-notes/find-repeats.py) | Historical audit helper retained with the release notes; the current source tree also carries its copy. |

All 125 former Markdown routes are recorded in [`legacy-routes.json`](../legacy-routes.json) and resolved by the new site's retained pages or redirects. This is an inventory of known uses, not a claim to know every inbound link. No legacy file has been removed.

After a documentation change, build the site and run `python scripts/sync_legacy_claude.py --write`; commit the updated full-text byte count in `docs/claude.txt`. Keep this guide curated: the complete site belongs in `/claude-full.txt`. See [`scripts/README.md`](../scripts/README.md) for the current checks. `scripts/check-doc-versions.py` is retained for the former layout and is not run by the current workflows.
