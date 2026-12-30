# Licence and cost

<p class="lead">Choose the published licence or a commercial licence from Telamin.</p>

| Product | Published licence | Commercial licence |
|---|---|---|
| Fluxtion | AGPL-3.0-only; see the [licence file](https://github.com/telaminai/fluxtion/blob/main/LICENSE) | Telamin commercial licence |
| Mongoose and its plugins | AGPL-3.0; see the [Mongoose licence file](https://github.com/telaminai/mongoose/blob/main/LICENSE) | Telamin commercial licence |
| Analyser | [Published source-available licence](https://github.com/telaminai/fluxtionauditlog-analyser/blob/main/LICENSE) | Telamin commercial licence |

Read the applicable terms for your chosen licence. For a commercial licence to any of these products, [contact hello@telamin.com](mailto:hello@telamin.com). Runtime licensing, generation and generated-output rights are separate; the details below explain what is published.

**Does our source code go to Telamin? No.** A description of the graph does, including configured node values. Read [what compilation sends](../build/sign-in.md#what-compilation-sends), including the warning about private fields and secrets.

## Runtime and generation

The runtime is available under **AGPL-3.0-only**, or a **commercial licence from Telamin**. Read the [repository's licence section](https://github.com/telaminai/fluxtion#license) and [licence file](https://github.com/telaminai/fluxtion/blob/main/LICENSE) for the published terms.

Telamin's licensing summary says: **“You license generation. Not every event.”** Once a processor has been generated ahead of time and built, running it needs no generation credits and no connection to Telamin. The runtime and your application dependencies still have their own licence terms.

For a free developer account, [Telamin's Products page](https://telamin.com/products/) states, checked 29 December 2026: **“A one-time allowance of 250 generations and 500 interpreted runs, graphs up to 20 nodes. Early access; may change.”**

**Default rights to free-tier generated code are not yet published.** [Telamin's licensing page](https://telamin.com/licensing/) marks them TBD and says: “Default rights for generated source and executable outputs need a published legal/product decision.” Ask Telamin for the applicable terms before relying on use or redistribution rights.

The published `fluxtion-examples` source is **GPL-3.0-only**; see its [versioned licence](https://github.com/telaminai/fluxtion-examples/blob/v1.2.0-docs.3/LICENSE). These example-source terms are separate from the runtime and generated-output terms above.

## Which builds contact the compiler?

| Action | Hosted compiler request? |
|---|---|
| Run an already generated, compiled processor | No |
| Unchanged build with matching source, resources and saved fingerprint | No; it reuses the matching processor |
| Changed graph, changed generation inputs, missing matching processor, or forced regeneration | Yes; sign in first |
| `DataFlowBuilder...build()` or interpreted generation | Yes; an in-process API still uses hosted generation |

[Generation and reuse](../build/compile.md) explains the build stages; [what compilation sends](../build/sign-in.md#what-compilation-sends) describes the model boundary. Skipping generation is only suitable for an unchanged processor you already have.

The [privacy notice](https://fluxtion-playground.dev/privacy) says submitted graph descriptions are not retained; the usage ledger records a request hash. Generated results can be retrieved for **24 hours**. Deletion follows periodic cleanup, and recovery backups can retain results for up to **89 days**. See [the retention details](../build/sign-in.md#retention); the download window is not a deletion guarantee.

## Pricing and evaluation

[Telamin's Products page](https://telamin.com/products/) says team and production prices are agreed in conversation while the first contracts establish them. The [licensing summary](https://telamin.com/licensing/) identifies which terms are published and which need an individual agreement. For a commercial evaluation, team access, production pricing or terms not yet public, [contact Telamin](https://telamin.com/contact/?topic=licensing) or email [hello@telamin.com](mailto:hello@telamin.com) before relying on them. The free generation allowance above does not itself settle your runtime or generated-output rights.

## Compiler self-hosting

Need the compiler inside your own network? Self-hosting is an option: [talk to our sales team](https://telamin.com/contact/?topic=deployment) at [hello@telamin.com](mailto:hello@telamin.com). It is in development today; availability and terms are agreed with you.
