# Why let a compiler do it?

Read this if you are weighing generated coordination against maintaining calling order yourself.

<p class="lead">The advantage grows with the number of changes you no longer have to coordinate by hand.</p>

A person can write the right calling order for a graph once. Keeping it right as dependencies change is the continuing job. When you add a dependency to risk, rebuilding the graph lets Fluxtion work out the order again across the graph. You maintain the relationship and the business logic; you do not maintain a second sequence of coordinating calls. [Compare the authored and generated code](benefits.md#less-code-to-look-after).

Generation can improve without a rewrite of your components. Runtime 1.2.0 with compiler 1.1.0 provides a concrete example: very large generated handlers are split into smaller methods so they can be compiled by the JVM. Applications using that generation benefit after regeneration. This is a change to the generated code, not a promise that every workload gets faster. [Published release notes](../releases/upgrade-1.2.0.md).

This division of work has a long history. In his own account of Fortran, John Backus describes widespread scepticism about efficient automatically generated code, and the team's decision to make efficiency central to acceptance. His account is a reminder that people must be able to trust the generated result, not an argument that compilers win every comparison. [Backus, *The History of FORTRAN I, II, and III*, §1.1 and §2, 1981 book edition of the HOPL account](https://softwarepreservation.computerhistory.org/FORTRAN/paper/p25-backus.pdf).

A careful programmer may still beat a compiler on a small, fixed piece of code. The case for compilation here is about change and scale: maintaining the whole graph, applying rules consistently and sharing improvements through regeneration. Measure your own workload before relying on a speed advantage.

[What you gain →](benefits.md)
