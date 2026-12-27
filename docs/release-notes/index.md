# Release notes

What changed in each Fluxtion release, what you need to do, and what is still known not to work.

| release | what it is | do you need to regenerate? |
|---|---|---|
| [Runtime 1.1.6](runtime-1.1.6.md) | `fluxtion-runtime` and `fluxtion-builder-api`: feeds and subscriptions that change while a processor runs; a named-feed event that lost its sequence number | No: replace the jar |
| [Compiler 1.0.93](compiler-1.0.93.md) | the generator: a service call that ran a shared dependant more than once; an event with a null filter string that crashed the processor | Yes, for affected processors, once the hosted compiler runs 1.0.93 |
| [BOM 1.0.94](bom-1.0.94.md) | `fluxtion-bom` only: manages runtime 1.1.6 and Mongoose 1.3.1; the compiler artifacts stay at 1.0.93 | No |

The runtime and compiler releases are independent: either can be taken without the other. BOM 1.0.94 selects both,
with Mongoose 1.3.1.

**Mongoose users:** take [Mongoose 1.3.1](https://telaminai.github.io/mongoose/release/release-notes-1.3.1/) before
runtime 1.1.6, or in the same change. See the first section of the [runtime 1.1.6 note](runtime-1.1.6.md).

Earlier releases are described on the project's
[GitHub releases page](https://github.com/telaminai/fluxtion/releases).
