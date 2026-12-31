# Use a processor as a node

<p class="lead">Place a generated processor inside an outer graph when a separate component boundary is useful.</p>

Use the matching [runtime 1.3.0 / compiler 1.2.0 pair](../reference/versions.md). The required nested-processor API includes `changedOnLastRun`, failure notification and failure callbacks; an older target lacking it is refused with [FLX-1061](../troubleshooting/errors/FLX-1061.md). Artifact version numbers are not a cross-product ordering test.

This published declaration is a fragment: `PricingProcessor` must already be generated, and `QuoteBook` is an application class holding it.

```java
Fluxtion.compile(c -> {
    PricingProcessor pricing = new PricingProcessor();   // a generated processor
    c.addNode(pricing, "pricing");
    c.addNode(new QuoteBook(pricing), "quoteBook");      // an outer node that depends on the part
});
```

## Ownership of calls

The outer processor routes matching events to the part's typed entries. It drives `init`, `start` and `startComplete` parent first; `stop`, `tearDown`, `batchPause` and `batchEnd` in reverse. These calls are not idempotent. Do not also drive the part's lifecycle manually.

After a call, the outer uses the part's change report to decide whether its dependants run. A buffered batch gives one report after calculation. A part without a supported report is taken as changed on every call and produces [FLX-1053](../troubleshooting/errors/FLX-1053.md). `setSupportChangeReport(false)` removes that information. A change report reflects callback answers, not a comparison of every mutated field.

Failure hooks can run once for each failing processor containing their node, so they must be safe to repeat. A failure caught inside the part need not fail the outer. Avoid sharing one mutable part between independently driven outer processors.

## Boundaries that matter

| Boundary | Consequence |
|---|---|
| Raised events | A part drains its queue before the outer's dependants; flattening the graphs can change order |
| Cleanup | A part's `@AfterEvent` can run before a later outer failure; it cannot establish the success of the outer operation |
| Change report | One Boolean combines the part's independent branches; an outer dependant cannot identify which branch changed |
| Audit | Inner and outer cycles are separate records, with no automatic shared pairing identifier; missing records cannot be paired by position |
| Sinks | Registering through the outer distributes to parts with that name; name collisions can replace bindings |

Repeated sink names are rejected with [FLX-1057](../troubleshooting/errors/FLX-1057.md), unless explicitly accepted, which warns with [FLX-1054](../troubleshooting/errors/FLX-1054.md). There are no qualified sink or exported-service names that automatically isolate parts.

Give generated parts distinct explicit package and class names; avoid default-name collisions and generated imports of lambda-derived names. The public example also records an interpreted/generated difference for an outer `addSink` call and a part's `NO_CHANGE` cleanup. This composition API is not a guarantee of equivalence to one flattened graph. See [current limitations](../reference/limits.md).
