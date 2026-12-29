# Use runtime context

<p class="lead">Set parameters on a processor and read them from a node when it starts.</p>

<!-- checked:context -->

## What you see

<!-- checked-output:context -->

The first start sees one configured value and `null` for the other. After updating both parameters, the next start reads the new values. Run it from the [examples checkout](../test/examples.md#build-and-run):

<!-- checked-run:context -->

## Read a context parameter in a node

<!-- checked:context-read -->

## Queue follow-on work

`CallBackExample` turns a comma-separated string into integer events:

<!-- checked:context-raise -->

Its test checks the string cycle completes first, then the three new event cycles in the raised order. [The event-dispatcher reference](../rules/extensions.md#raise-follow-on-work) relates `processAsNewEventCycle` to the two queue methods in [R11](../rules/index.md#r11), including the initialisation boundary.

## Good to know

- Updating a parameter is not itself a new business event; the generated processor delivers context in its constructor, before [initialisation](lifecycle.md).
- Graph names survive generated field renaming; duplicates are refused. See [names and lookup](../rules/extensions.md#runtime-context-reference).
- Read dirtiness in-cycle or before calculation, not as a portable post-calculation result. See [dirty-state limits](../rules/extensions.md#runtime-context-reference).
- Context does not make shared mutable state thread-safe; use [registered services](../build/services.md) for host clients and test doubles.
