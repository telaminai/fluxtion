# Learn by asking

<p class="lead">Give your assistant a small example, its exact version and a question with an observable answer.</p>

Start with the [example catalogue](../test/examples.md), a matching source file and its assertion. Ask the assistant to read the project's instructions and the [execution rules](../rules/index.md) before changing behaviour. Keep the source, output and explanation side by side.

## Before running

> Explain which components handle these inputs and which declared references order them. Cite the relevant rule numbers. Write the expected values before running the example, and say which part depends on the clock or a service.

> Change one input so a handler answers false. Which normal and inverted triggers should run? Keep the prediction separate from the actual output, then compare them.

Use the node's Boolean answer as defined by the contract. Do not ask the assistant to infer all mutation from an annotation name or fill a missing result with a plausible trace.

## During an investigation

> For this recorded build and input sequence, show the decision values that explain this output. Give the record positions, node names and keys. Separate what the log shows from what the source suggests, and say where the capture is insufficient.

> Before concluding that this node did not run, check the graph, tracing setting, admitted levels, reader version and missing records. If the capture cannot settle it, say “cannot tell” and name the smallest additional check.

The [Analyser workflow](../observe/analyser.md) provides the shared evidence view. The [gym story](../from-words-to-system.md) shows why a surprising output can come from an application rule that was never agreed precisely.

## When changing the application

> State the acceptance criteria, including the equality boundary, duplicate inputs and a failure after an effect. Use independent expected outputs. Make the smallest change, run the agreed checks, and report which criteria passed, failed or could not be checked.

Ask for an explanation tied to artifacts you can inspect, not a confidence score. A successful build, matching processor forms and a persuasive narrative answer different questions. [Test your own application](../test/own-application.md) owns the checking procedure, and [author with AI](../build/with-ai.md) owns the editing workflow.
