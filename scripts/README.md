# Build and check the documentation

Use Python 3.11 or later and Node 22 or later. Install `requirements-docs.txt`. Clone the public `telaminai/fluxtion-examples` repository at tag `v1.2.0` into `.docs-examples`, or set `FLUXTION_DOCS_EXAMPLES_CHECKOUT` to an existing checkout. The tag must resolve to `b534cc639852c48d8db2e573740897a5bdae53a3`.

```sh
python3 -m pip install -r requirements-docs.txt
python3 scripts/check_versions.py
python3 scripts/check_example_gate.py
mkdocs build --strict -f mkdocs.public-candidate.yml -d site
python3 scripts/check_site.py --public --site=site
node scripts/check_search.mjs --site=site
python3 scripts/check_external_links.py --site=site
```

The final command makes unauthenticated requests to public links. It neither signs in nor submits forms. Its JSON report separates HTTP failures, unavailable fragment checks and successful redirects. The other checks work offline once the examples checkout and build dependencies exist.

## Checked source inclusions

`examples-lock.json` pins the public examples tag, commit and runtime. Pages use `example:*` and `checked:*` markers. Builds validate immutable file digests and the checkout's tag, extract marked Java regions and explicit line ranges, and link the tagged source. Expected output comes from complete literal assertions or literal parameterised rows with checked assertions and passing cases.

`examples-entries.json` maps the public catalogue to source and tests. `examples-snippets.json` selects displayed regions. `example-inputs/test-receipt.json` contains sanitised counts, method evidence and source hashes; failed or unverified cases cannot provide checked output. The documentation build does not run Java tests or contact a model service.

`public-inputs/manifest.json` binds supplementary excerpts to complete published source files and excerpt hashes. `gym-inputs/manifest.json` pins the server configuration. Do not silently refresh from a changing worktree or fall back to main. Update source snapshots and test evidence deliberately when adopting a new public release.

The default `mkdocs.yml` builds a labelled local preview. CI uses `mkdocs.public-candidate.yml`, the public site URL and the `site/` output directory. Build reports, example checkouts and rendered output are ignored by Git.
