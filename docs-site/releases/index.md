# Release notes

!!! note "Release history"
    This page describes the named release. Use the [version and compatibility page](../reference/versions.md) for the current documentation baseline.

What changed in each Fluxtion release, what you need to do, and what is still known not to work.

| release | what it is | do you need to regenerate? |
|---|---|---|
| [Runtime 1.3.0, compiler and BOM 1.2.0](upgrade-1.3.0.md) | Some private settings now stop a build; corrected buffered events, service calls and audit levels | Regenerate to pick up the fixes and check the results |
| [BOM 1.1.2](#bom-112) | Keeps runtime/API 1.2.0, compiler 1.1.0 and Mongoose 1.4.0; selects managed plugins 1.4.1 | Runtime/compiler unchanged; validate the application with the updated plugins |
| [BOM 1.1.1](#bom-111) | Selects runtime/API 1.2.0, compiler 1.1.0, Mongoose and managed plugins 1.4.0 | No; runtime/compiler unchanged, but test the host upgrade |
| Runtime 1.2.0, compiler 1.1.0 and BOM 1.1.0: [upgrading](upgrade-1.2.0.md) | results can change: a node's handler runs before its trigger, `@OnParentUpdate` and `@AfterTrigger` follow one rule in both modes, [merge and flatMap order](merge-and-flatmap.md), [DSL fixes](dsl-correctness.md), the [binary audit log](binary-audit-dictionary.md) no longer stops a processor; an exported service of the same processor called inside its own cycle is [refused](../rules/index.md); new: [processors as nodes](../build/processors-as-nodes.md) and failure hooks | Yes: regenerate with compiler 1.1.0 for runtime 1.2.0; a processor generated earlier runs on runtime 1.2.0 mostly as it did ([the exceptions](upgrade-1.2.0.md)) |
| [Runtime 1.1.6](runtime-1.1.6.md) | `fluxtion-runtime` and `fluxtion-builder-api`: feeds and subscriptions that change while a processor runs; a named-feed event that lost its sequence number | No: replace the jar |
| [Compiler 1.0.93](compiler-1.0.93.md) | the generator: a service call that ran a shared dependant more than once; an event with a null filter string that crashed the processor | Yes, for affected processors, once the hosted compiler runs 1.0.93 |
| [BOM 1.0.94](bom-1.0.94.md) | `fluxtion-bom` only: manages runtime 1.1.6 and Mongoose 1.3.1; the compiler artifacts stay at 1.0.93 | No |

Runtime 1.2.0 and compiler 1.1.0 belong together: BOM 1.1.2 selects both with Mongoose 1.4.0 and managed plugins 1.4.1. Earlier release entries retain their original dependency sets.

**Mongoose users:** the compatible host is now released: use the [current version table](../reference/versions.md#current-documentation-baseline). Older release notes below retain their historical combinations.

## BOM 1.1.2

BOM 1.1.2 keeps runtime/API 1.2.0, compiler 1.1.0 and Mongoose 1.4.0, and selects the managed Mongoose plugins at 1.4.1. Import the BOM and remove explicit Mongoose or managed-plugin version overrides that only compensated for an older BOM. Runtime and compiler versions are unchanged; test the complete application with the updated plugins after upgrading.

Upgrade to pick up the managed plugins' newer third-party dependencies, including Jackson **2.18.11** and Log4j **2.25.5**. The [plugin 1.4.1 release notes](https://github.com/telaminai/mongoose-plugins/blob/v1.4.1/docs/release/1.4.1.md) list the changes.

The [Java starter](../start/by-hand.md) uses this combination. Its signed-out build and six-line fixture passed from an empty dependency cache; an upgrade of the previous starter also passed. The [current example tags](../test/examples.md#current-example-releases) update their dependency pins while retaining the same Java sources, generated processors and tests. [Recorded checks](../test/evidence.md) give the scope of these results.

## BOM 1.1.1

BOM 1.1.1 keeps runtime/API 1.2.0 and compiler 1.1.0, and selects Mongoose and its managed plugins at 1.4.0. Import the BOM and remove explicit Mongoose or managed-plugin version overrides that only compensated for the older BOM. This BOM change requires no processor regeneration; read the [Mongoose 1.4.0 notes](https://telaminai.github.io/mongoose/release/release-notes-1.4.0/) and test the complete application after upgrading.

Earlier releases are described on the project's
[GitHub releases page](https://github.com/telaminai/fluxtion/releases).

---

Historical release content; versions below belong to that release. [index.md](https://github.com/telaminai/fluxtion/blob/3441c8aff42c706152cd8c9543d0ac0811c1cc65/docs/release-notes/index.md).

## Browser playground update

[Runtime 1.2.1](runtime-1.2.1.md) fixes browser DSL graph construction. Ordinary Java applications stay on runtime 1.2.0; an ensure build switching versions requires regeneration.
