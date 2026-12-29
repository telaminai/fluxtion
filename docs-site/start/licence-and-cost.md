# Licence and cost

<p class="lead">Check the runtime licence and generation terms before choosing Fluxtion for a project.</p>

## Runtime and generation

The runtime is available under **AGPL-3.0-only**, or a **commercial licence from Telamin**. Read the [repository's licence section](https://github.com/telaminai/fluxtion#license) and [licence file](https://github.com/telaminai/fluxtion/blob/main/LICENSE) for the published terms.

Telamin's licensing summary says: **“You license generation. Not every event.”** Once a processor has been generated ahead of time and built, running it needs no generation credits and no connection to Telamin. The runtime and your application dependencies still have their own licence terms.

A new account starts with a **one-time allowance of compile and interpret credits**, described in the [compiler quickstart](../build/sign-in.md). For current terms, read [Telamin's licensing page](https://telamin.com/licensing/).

## Which builds contact the compiler?

| Action | Hosted compiler request? |
|---|---|
| Run an already generated, compiled processor | No |
| Unchanged starter/ensure build with matching source, resources and request stamp | No; it reuses the matching processor |
| Changed graph, changed generation inputs, missing matching processor, or forced regeneration | Yes; sign in first |
| `DataFlowBuilder...build()` or interpreted generation | Yes; an in-process API still uses hosted generation |

[Generation and reuse](../build/compile.md) explains the build stages; [what compilation sends](../build/sign-in.md#what-compilation-sends) describes the model boundary. Skipping generation is only suitable for an unchanged processor you already have.

For current plans or terms that are not public, [ask Telamin](https://telamin.com/contact/?topic=licensing) before relying on them.
