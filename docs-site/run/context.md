# Use runtime context

<p class="lead">Supply runtime parameters and host-owned objects to a processor, and read them from its nodes.</p>

<!-- checked:context -->

## What you see

<!-- checked-output:context -->

The first start sees one configured value and `null` for the other. After updating both parameters, the next start reads the new values. Run it from the [examples checkout](../test/examples.md#build-and-run):

<!-- checked-run:context -->

## Read a context parameter in a node

<!-- checked:context-read -->

## Supply a runtime object

Use `InstanceSupplier<T>` when a node needs an object owned by the application, such as a client or test double. The supplier is part of the generated graph; the actual object is supplied by the host after generation. A [node factory](../build/factories.md) instead creates graph nodes at build time. [Registered services](../build/services.md) provide registration and deregistration callbacks.

Download the [runtime bindings project](../assets/examples/runtime-bindings-1.3.0.zip), extract it and enter `runtime-bindings/`. With **JDK 21 and Maven**:

<!-- public-code:injection-command -->

The generated processor is included, so the ordinary build needs no compiler sign-in. Output:

<!-- public-code:injection-output -->

The client interface and the host's implementation are ordinary Java objects:

<!-- public-code:injection-interface -->

<!-- public-code:injection-client -->

The complete node declares its primary and named backup suppliers, handles a string and retains the result:

<!-- public-code:injection-node -->

This graph builder adds the node. `@Inject` creates the two supplier nodes it depends on during generation:

<!-- public-code:injection-graph -->

The complete host supplies both objects **before `init()`**, using the same exposed type and name as the injection sites:

<!-- public-code:injection-host -->

The injected suppliers are required values: their initialisation reads the context and fails if a value is missing. `injectInstance(client)` uses the client's concrete class as its key; it does not automatically expose every interface the client implements. Use the explicit `LabelClient.class` overload when the supplier asks for that interface, and include the matching qualifier for the named instance.

Replacing a client updates the context, without itself delivering a business event. The example confirms that the call count stays at one after replacement; the next event reads the new primary and the existing backup. Perform updates on the processor's owner thread. Injection does not open, close or otherwise manage the supplied object's resources; that remains the host's responsibility.

The project's seven tests include correct typed/named lookup, replacement, missing values during initialisation and the concrete-type/interface mismatch. See the bundle's [versions and regeneration instructions](../build/factories.md#versions-and-regeneration) and [recorded checks](../test/evidence.md#runtime-bindings).

## Queue follow-on work

`CallBackExample` turns a comma-separated string into integer events:

<!-- checked:context-raise -->

Its test checks the string cycle completes first, then the three new event cycles in the raised order. [The event-dispatcher reference](../rules/extensions.md#raise-follow-on-work) relates `processAsNewEventCycle` to the two queue methods in [R11](../rules/index.md#r11), including the initialisation boundary.

## Good to know

- Updating a parameter is not itself a new business event; the generated processor delivers context in its constructor, before [initialisation](lifecycle.md).
- Graph names survive generated field renaming; duplicates are refused. See [names and lookup](../rules/extensions.md#runtime-context-reference).
- Read dirtiness in-cycle or before calculation, not as a portable post-calculation result. See [dirty-state limits](../rules/extensions.md#runtime-context-reference).
- Context does not make shared mutable state thread-safe; use [registered services](../build/services.md) for host clients and test doubles.
