# Why AI and Fluxtion fit together

Read this if you want an assistant to build parts of the application while you agree and check its behaviour.

<p class="lead">Describe the outcome. Let an assistant help write the parts. Keep the result open to inspection.</p>

An assistant can work on a small component with a clear job and named dependencies. Fluxtion gives that work a useful boundary: the component holds its logic, and the compiler supplies coordination under a short set of [public rules](../rules/index.md). The assistant does not have to maintain the whole sequence of calls as a second piece of application code. You still need to review the components and test the application; there is no measured reduction in AI mistakes here.

## Describe outcomes, not classes

Start with business words: **“Only paid members may enter, and no more than two people may be inside.”** Ask the assistant to clarify what paid means, what a repeated check-in does, and how someone leaves. Then agree example inputs and expected decisions before it writes the implementation. The useful first conversation is about the rule you need, not the class names you might use.

Once the application records the input, relevant values and decision, you and the assistant can investigate a run together. The Analyser can show the graph and the record behind an explanation. This makes an answer inspectable; it does not make a plausible explanation true. Missing capture or missing values may leave a question unanswered.

The assistant can still misunderstand the business rule, omit a dependency or write faulty logic. Compilation coordinates the graph you declared. Your acceptance criteria, tests and recorded results are how you decide whether that graph does the right job.

[Start with Claude on a Mac →](../start/with-claude.md) · [Daily work with an assistant →](../build/with-ai.md) · [Test your own application →](../test/own-application.md)
