# Build with components from other people’s jars

<p class="lead">Connect a supplier's root component to your own node, then test the combined application.</p>

This small XML excerpt is from the public **19 September 2026** Acme Risk experiment. Acme Risk is fictional; use the experiment's versioned project to reproduce it.

<!-- public-code:vendor-wiring -->

## What you see

The experiment's graph contains the supplier's quote feed, position feed, calculator and risk engine, followed by the host's guard. Its genuine audit records show supplier processing before the host response. [Open the worked integration](https://telaminai.github.io/fluxtionauditlog-analyser/integrating-a-vendor-component/) for the recorded versions, source and checks.

## Change the supplier's configuration

The same experiment records the generated setter for the XML property:

<!-- public-code:vendor-config -->

Use the supplier's public configuration interface; the host remains responsible for input fields, units and state.

## Change a control while it runs

The experiment obtains `RiskControl` with `getExportedService(RiskControl.class)` and changes its limit. For a current checked example of that API shape, see:

<!-- checked:service-export -->

This is `ServiceExportExample`, not an Acme API substitute. [Services](services.md) owns the command-cycle and return-value rules.

## If you are integrating a component

- Pin the supported supplier and Fluxtion versions together.
- Put the supplier jar on the build classpath and use its public interfaces.
- Reference its root and supply the documented configuration and inputs.
- Keep supplier classes owned by the supplier; do not generate replacement host skeletons over them.
- Inspect the assembled graph and check name conflicts.
- Write independent expected values, then run the combined application and check the evidence.

## If you are supplying a component

- Publish event interfaces, configuration, version support and naming expectations.
- Supply public node types and constructors that the build can reconstruct.
- Document the root and the components it connects.
- Log meaningful named values so an integrator can explain a result.
- Provide small input/output fixtures and a component manifest where your tooling supports one.

## Good to know

- Pin the supplier/Fluxtion versions, keep its classes in the dependency jar, and check the generated graph after changing the dependency.
- A root reference declares precedence; activation depends on its role under [R4–R8](../rules/index.md#r4). Implementing an event interface does not transfer other host state.
- The host owns its names; a bean id does not rename every supplier node. Coordinate stable internal names with the supplier.
- Refresh the runtime classpath after a dependency change, then test outputs and effect boundaries against independent expectations.
