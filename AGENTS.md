# NeitzelFXDesigner

Read [README.md](README.md) before changes. For architecture, configuration, build snapshots, preview API or worker work, read [the initial contract](docs/initial-project-contract.md). For sequencing and acceptance, read [the bootstrap plan](docs/repository-bootstrap-plan.md). Decision history is indexed in [provenance](docs/provenance.md).

This is an independent repository. Confirm its Git root before staging or committing. After the initial main bootstrap, use short-lived `feature/*` branches; follow the enclosing workspace catalog's landing policy. Preserve unrelated workspace and NeitzelLib changes.

Scope validation to JVM builds, target workers, the standalone `jpackage` image and the IntelliJ plugin. GraalVM Native Image and unkernel are archived experiments.

Run `python3 scripts/check-bootstrap.py` for the current repository foundation. As implementation appears, add relevant build/regression checks and document them in README. Treat POM-only success as foundation validation, not application or plugin qualification.

Keep Kit/IntelliJ dependencies out of application-facing contracts and the preview API. Run application code only in target workers. Establish Java bytecode baselines per module instead of inheriting the host runtime accidentally. Public APIs and release compatibility require evidence from real fixtures.

Prefer Lombok for mechanical accessors, constructors and logger declarations when it makes Java code clearer. Preserve API signatures, visibility, null handling, injection annotations and identity; keep validation, defensive copies, JavaFX property operations and lifecycle logic explicit. Retain records and concise interface adapters. Use focused annotations rather than adding equality/mutability or secret-bearing `toString` through `@Data`/`@Value`. Configure Lombok as compile-time-only with explicit Maven/Gradle annotation processing, preserving processor-module bootstrap rules and fixture contracts. Do not edit the vendored Kit patch merely for style.
