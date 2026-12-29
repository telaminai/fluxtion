# Release notes

!!! note "Release history"
    This page describes the named release. Use the [version and compatibility page](../reference/versions.md) for the current documentation baseline.

What changed in each Fluxtion release, what you need to do, and what is still known not to work.

| release | what it is | do you need to regenerate? |
|---|---|---|
| Runtime 1.2.0, compiler 1.1.0 and BOM 1.1.0: [upgrading](upgrade-1.2.0.md) | results can change: a node's handler runs before its trigger, `@OnParentUpdate` and `@AfterTrigger` follow one rule in both modes, [merge and flatMap order](merge-and-flatmap.md), [DSL fixes](dsl-correctness.md), the [binary audit log](binary-audit-dictionary.md) no longer stops a processor; an exported service of the same processor called inside its own cycle is [refused](../rules/index.md); new: [processors as nodes](../build/processors-as-nodes.md) and failure hooks | Yes: regenerate with compiler 1.1.0 for runtime 1.2.0; a processor generated earlier runs on runtime 1.2.0 mostly as it did ([the exceptions](upgrade-1.2.0.md)) |
| [Runtime 1.1.6](runtime-1.1.6.md) | `fluxtion-runtime` and `fluxtion-builder-api`: feeds and subscriptions that change while a processor runs; a named-feed event that lost its sequence number | No: replace the jar |
| [Compiler 1.0.93](compiler-1.0.93.md) | the generator: a service call that ran a shared dependant more than once; an event with a null filter string that crashed the processor | Yes, for affected processors, once the hosted compiler runs 1.0.93 |
| [BOM 1.0.94](bom-1.0.94.md) | `fluxtion-bom` only: manages runtime 1.1.6 and Mongoose 1.3.1; the compiler artifacts stay at 1.0.93 | No |

Runtime 1.2.0 and compiler 1.1.0 belong together: BOM 1.1.0 selects both. BOM 1.0.94 selects runtime 1.1.6,
compiler 1.0.93 and Mongoose 1.3.1.

**Mongoose users:** the compatible host is now released: use the [current version table](../reference/versions.md#current-documentation-baseline). Older release notes below retain their historical combinations.

Earlier releases are described on the project's
[GitHub releases page](https://github.com/telaminai/fluxtion/releases).

---

Historical release content; versions below belong to that release. [index.md](https://github.com/telaminai/fluxtion/blob/3441c8aff42c706152cd8c9543d0ac0811c1cc65/docs/release-notes/index.md).

## Browser playground update

[Runtime 1.2.1](runtime-1.2.1.md) fixes browser DSL graph construction. Ordinary Java applications stay on runtime 1.2.0; an ensure build switching versions requires regeneration.
