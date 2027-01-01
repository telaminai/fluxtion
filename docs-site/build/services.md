# Export and register services

<p class="lead">Let your host call a graph through a Java interface, or register a host service for the graph to use.</p>

<!-- checked:service-export -->

## What you see

<!-- checked-output:service-export -->

Run `ServiceExportExample` from the [matching examples checkout](../test/examples.md#build-and-run):

<!-- checked-run:service-export -->

## Declare the exported node

The node implements the interface with `@ExportService` on the implemented type:

<!-- checked:service-node -->

The complete file above closes the class and includes the imports; its `OrderListener` interface is alongside it in the repository. Each outside service call is one processor cycle.

## Register a service from the host

<!-- checked:service-register -->

The node receives that registration through this callback:

<!-- checked:service-hook -->

<!-- checked-output:service-register -->

## Good to know

For an object looked up directly from runtime context, use [instance injection](../run/context.md#supply-a-runtime-object). For registering an input feed and balancing its subscriptions, see [feed subscriptions](../run/subscriptions.md).

- Exported methods return only `void` or `boolean`; the Boolean returned to the caller is always true. Use a sink or node value for the business result. See [service reference](../rules/extensions.md#service-reference).
- Suppress propagation on the interface or implementing method, not the interface method; see [current limitations](../reference/limits.md).
- Register after initialisation; replacing an implementation does not deregister the old one. Named callback precedence and removal are in the [registration contract](../rules/extensions.md#service-reference).
- Do not call a processor's export from inside its own cycle; failure follows [R12](../rules/index.md#r12). Keep credentials in runtime services, not graph configuration.
