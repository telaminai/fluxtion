# Build and check the documentation

Use Python 3.11 or later and Node 22 or later. Install `requirements-docs.txt`. Clone the public `telaminai/fluxtion-examples` repository at tag `v1.2.0` into `.docs-examples`, or set `FLUXTION_DOCS_EXAMPLES_CHECKOUT` to an existing checkout. The tag must resolve to `b534cc639852c48d8db2e573740897a5bdae53a3`.

```sh
python3 -m pip install -r requirements-docs.txt
python3 scripts/check_versions.py
python3 scripts/check_example_gate.py
python3 scripts/check_link_policy.py
python3 scripts/check_javadoc_validation.py
python3 scripts/check_assistant_guide.py
mkdocs build --strict
python3 scripts/install_javadoc.py --site=site
python3 scripts/sync_api_index.py
python3 scripts/check_javadoc.py --site=site
python3 scripts/check_site.py --site=site
node scripts/check_search.mjs --site=site
python3 scripts/sync_legacy_claude.py --check
python3 scripts/check_external_links.py --site=site --third-party=warn
```

The final command makes unauthenticated requests to public links. It neither signs in nor submits forms. Owned Telamin/Fluxtion addresses and pinned artifacts must pass. Third-party link failures produce warnings and do not block the release. Use `--third-party=fail` for an optional strict audit. The JSON report separates errors, warnings, unavailable fragment checks and successful redirects. The remaining checks work offline once the examples checkout, build dependencies and pinned Javadoc/source cache exist. Pass `--offline` to the Javadoc scripts to require the cache.

## Checked source inclusions

`examples-lock.json` pins the public examples tag, commit and runtime. Pages use `example:*` and `checked:*` markers. Builds validate immutable file digests and the checkout's tag, extract marked Java regions and explicit line ranges, and link the tagged source. Expected output comes from complete literal assertions or literal parameterised rows with checked assertions and passing cases.

`examples-entries.json` maps the public catalogue to source and tests. `examples-snippets.json` selects displayed regions. `example-inputs/test-receipt.json` contains sanitised counts, method evidence and source hashes; failed or unverified cases cannot provide checked output. The documentation build does not run Java tests or contact a model service.

`public-inputs/manifest.json` binds supplementary excerpts to complete published source files and excerpt hashes. `gym-inputs/manifest.json` pins the server configuration. Do not silently refresh from a changing worktree or fall back to main. Update source snapshots and test evidence deliberately when adopting a new public release.

The default `mkdocs.yml` builds the public site from `docs-site/` into `site/`. CI uses that same command and configuration. For an optional labelled local preview, run `mkdocs build --strict -f mkdocs.preview.yml`; check it with `python scripts/check_site.py --preview --site=site-preview`. `mkdocs.public-candidate.yml` remains a compatibility alias for a public build in a separate output directory.

`docs/claude.txt` is the curated assistant authoring guide. The build copies it to `/claude.txt` and generates the complete rendered-site text separately at `/claude-full.txt`. After changing rendered documentation, build the public site, run `python scripts/sync_legacy_claude.py --write`, and commit the resulting full-text byte-count update in `docs/claude.txt`. That command changes only the pointer's size and copies the curated guide to the site; it never replaces the guide with the full text. CI requires identical raw and site guides, at most 60,000 bytes, and all 29 original headings in their original order, recorded in `assistant-guide-headings.json`. `docs/README.md` describes the other retained legacy paths. The old `scripts/check-doc-versions.py` applies to the former layout; current checks are the commands above.

Build reports, example checkouts and rendered output are ignored by Git.

The assistant-guide check also rejects a missing or zero full-text byte count and the withdrawn unqualified determinism, audit and latency claims. Its regression checks exercise those failures as well as size overflow, missing or renamed headings, and accidental whole-site replacement.

## Versioned Javadoc and exact destinations

`javadoc-lock.json` pins the published Repsy Javadoc jars by SHA-256 and the public tagged source files by digest. After MkDocs, `install_javadoc.py` downloads, verifies and extracts the jars into versioned `site/api/` directories. Never commit extracted pages. Keep existing artifact entries when adding a newer version so old API URLs survive the next clean build.

The generated pages have their own symbol search. They are excluded from the authored-page count, guide search, redirects and general link crawl. `check_javadoc.py` covers every class/method linked by the annotation and DataFlow tables, every matching tagged source file, and complete published annotation coverage. It checks the actual version, package/class declaration and exact method anchor. The installer also checks representative pages in each jar.

An HTTP 200 alone is insufficient: javadoc.io redirected requests for Fluxtion 1.2.0 (and even the nonexistent 99.99.99) to an old-version list. Those links were removed. The public-link check now reports a changed destination as a failure (or a third-party warning under release policy), allowing only an HTTP-to-HTTPS upgrade or a trailing slash. Review the final URL, not just the status code.

The DataFlow table is generated from the pinned jars by `sync_api_index.py`; its selected operation families live in that script. Run `python scripts/sync_api_index.py --write` after deliberately updating the release pins, then rebuild. CI checks the generated table without editing it. Annotation coverage is checked against every published annotation declaration, including subpackages.
