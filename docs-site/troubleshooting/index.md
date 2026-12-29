# Troubleshooting

Start with the failing boundary and retain the exact version, input and message. A successful compile is only one check in a running application.

| Symptom | Check |
|---|---|
| Build reports a stable FLX or SPRING code | [Diagnostic index](../reference/diagnostics.md) |
| A changed graph reuses old code or javac fails in generated code | [Generation troubleshooting](generated-processor.md) |
| Sign-in is required | [Compiler sign-in](../build/sign-in.md); unchanged reuse has a different path |
| Node does not receive an event | [R1–R2](../rules/index.md#r1), filter declarations and the actual runtime node |
| A dependant does not run | [R6–R9](../rules/index.md#r6), propagation suppression and trigger controls |
| Cleanup or a stop appears after failure | [R12](../rules/index.md#r12), [lifecycle](../run/lifecycle.md) |
| Window has no output | [Clock advancement, fullness and reset](../build/windows.md) |
| Audit is empty or too short | [Capture, levels, framing and coverage](../observe/audit.md) |
| Binary audit looks different from text | [Reader compatibility](../observe/audit.md#read-in-recorded-order-and-check-coverage), [wire format](../reference/flxa-format.md) |
| Mongoose jar builds but does not start | [Launchers and matching versions](../run/mongoose.md), then [runtime dependencies](generated-processor.md) |
| Results changed after upgrading | [1.2.0 migration note](../releases/upgrade-1.2.0.md) and [limits](../reference/limits.md) |

Reduce the problem to a reproducible input and independent expected result. Keep the generated class and graph from the failing build. [Testing your application](../test/own-application.md) explains the evidence to record.
