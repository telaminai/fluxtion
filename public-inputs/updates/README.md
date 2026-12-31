# Published example source snapshots

The Java/XML files under `v1.2.0-docs.1/` are unchanged copies from
`telaminai/fluxtion-examples` tag `v1.2.0-docs.1`, commit
`b482ae1aa171d0378f3988c5bac8fa6b7a995de9`. Its GPL-3.0-only LICENSE is included.
The repository's EXAMPLES.md identifies the marked documentation ranges.

Each entry in `../manifest.json` records its public source URL, commit, full-file
SHA-256, line selection and excerpt SHA-256. The MkDocs hook checks both digests
before rendering a selected excerpt. This is a source-integrity check, not a
fresh execution of the Java tests.

The documentation separately links the published Mongoose gym example at tag
`v1.4.0-docs.1`, commit `2a430946e9f90d0489d290028c58e00ebebc3eab`.
The original story images remain their original capture; the new bundle uses
different host names/ports but the same inputs and expected decisions.

The release checks reported 17 default tests for Fluxtion examples and 31 for
Mongoose examples, without failures, errors or skips. They used Java 21, fresh
public source and a warm isolated dependency cache, without hosted generation.
The five-second test belongs to a separate opt-in suite checked with local
checking infrastructure. Its public DSL command requires compiler sign-in and
one model construction. No hosted sign-in/generation test is claimed here.

The older `examples-lock.json` and its execution receipt remain bound to v1.2.0.
Their counts have not been reassigned to either newer tag.
