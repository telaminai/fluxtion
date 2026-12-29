# Manage processor lifecycle

<p class="lead">Start and stop a processor and give its nodes hooks for acquiring and releasing resources.</p>

<!-- checked:lifecycle -->

## What you see

<!-- checked-output:lifecycle -->

`build()` initialises this DSL example. For a generated class constructed with `new`, call `init()` explicitly first, as in [embedding](embedding.md). Run this example from the [matching checkout](../test/examples.md#build-and-run):

<!-- checked-run:lifecycle -->

## Add startup hooks

<!-- checked:lifecycle-hooks -->

Parents initialise and start before their children.

## Add shutdown hooks

<!-- checked:lifecycle-close -->

Children stop and tear down before their parents.

## Good to know

- One host drives lifecycle; do not initialise twice or drive an [inner processor](../build/processors-as-nodes.md) separately.
- Context arrives before `@Initialise`; install audit sinks before init and set test clocks after it. See [lifecycle reference](../rules/extensions.md#lifecycle-reference).
- Lifecycle calls also invoke `@AfterEvent`; it does not by itself identify a business input. See [R10](../rules/index.md#r10).
- Requests made inside an event are deferred; retained stop requests on failure are described by [R11–R12](../rules/index.md#r11).
