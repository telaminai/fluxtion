# Runtime 1.2.1

Runtime 1.2.1 replaces internal byte constants with integers to fix DSL graph construction in the browser playground; use `int`, `long`, `double`, `boolean` or objects for component constants there.
For ordinary Java applications, stay on runtime 1.2.0: this browser fix offers no benefit there, and switching to 1.2.1 makes an ensure build require regeneration of its committed processor.
BOM 1.1.1 retains runtime 1.2.0 and compiler 1.1.0, while the browser playground uses runtime 1.2.1.
