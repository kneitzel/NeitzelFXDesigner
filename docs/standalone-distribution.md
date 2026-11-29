# Bundled standalone distribution

The macOS distribution includes a relocatable macOS `NeitzelFXDesigner.app`, a ZIP containing that app, and a SHA-256 file inventory. The application carries a Java 25 runtime, JavaFX 27.0.1.1, Kit 26 and the shared designer modules. It does not use `JAVA_HOME` to choose its host JVM. Application builds and previews still use the explicitly configured application JDKs and dependencies.

## Build and launch

On macOS with JDK 25, run from the repository root:

```sh
./mvnw -pl designer-standalone -am package
open designer-standalone/target/app/NeitzelFXDesigner.app
```

The Maven `package` phase builds a runnable app image with `jpackage --type app-image`. It also runs during `verify` and `install`. Use `-Djpackage.skip=true` for a JAR-only build. Repeating the package step replaces the generated app in `designer-standalone/target/app/`. The app can be copied to another folder on the same platform and architecture.

For a maintainer ZIP and file inventory, use the recorded NeitzelLib runtime artifacts:

```sh
python3 scripts/package-standalone.py --java-home "$JAVA_HOME"
```

The script verifies the runtime artifact baseline, then builds the app image through Maven. It copies the app, writes the file inventory and creates a ZIP in `target/distribution/`. It refuses to replace existing distribution outputs. Use `--destination` to select another directory.

Launch the bundled executable directly, including from an IDE external-tool command:

```sh
"/path/to/NeitzelFXDesigner.app/Contents/MacOS/NeitzelFXDesigner" \
  --configuration /project/neitzel-fx-designer.json \
  --settings /project/.neitzel-fx-designer/runtimes.json \
  --context desktop \
  /project/app/src/main/resources/example/Person.fxml
```

For automatic setup, pass only the FXML path or select it in the file chooser. The Designer finds the application's configuration or offers a [Maven-based draft](user-guide/projects.md#shared-project-configuration). After confirmation it creates the shared configuration and any missing local settings. You can pass `--configuration` alone to select the application configuration explicitly. The active context appears in the window title and Component navigation inherits it.

With explicit `--configuration` and `--settings`, use `--context` to select among several contexts and `--maven` to supply a fallback. That launch form obtains worker tooling from the bundle. `--launch host.properties [View.fxml]` and `host.properties View.fxml` retain the tool paths recorded in the properties. `--help` and `--version` run without opening JavaFX. Unknown or inconsistent options fail with usage and exit status 2.

File associations and install/update flows remain follow-ups.

## Package boundaries and provenance

The launcher manifest orders the patched shared Kit classes before upstream Kit. Production JARs retain their embedded license/notice resources, the app includes `THIRD-PARTY-NOTICES.md`, and the linked JDK retains its legal files. The package inventory records the source commit and dirty-tree flag, JDK release metadata, architecture and every bundled file hash. It identifies the source and contents of the packaged build.

Maven passes the worker JARs to `jpackage` as additional bundle content under `Contents/tools`, outside the host launcher classpath. Target tools, contracts and preview API are supplied separately to the target JVM, which resolves application dependencies from the immutable build snapshot.

The application reports version `0.1.2-SNAPSHOT`. The macOS bundle uses numeric version `1.0` because this JDK's `jpackage` rejects a zero leading version component. The archive has no Developer ID signature or notarization. Application building still requires its configured JDK, Maven and dependency access; bundling the designer does not make builds offline.

## Automated qualification

```sh
python3 scripts/check-standalone-package.py \
  --app target/distribution/NeitzelFXDesigner.app \
  --java-home "$JAVA_HOME" --target-java-home "$TARGET_JAVA_HOME"
```

The test verifies the inventory, extracts the ZIP into a path containing spaces, verifies the extracted files against the inventory, and launches its native executable with an invalid `JAVA_HOME` and a restricted `PATH`. An external Java agent observes the real production application, drives the shared authoring suite, and verifies runtime identity, JavaFX version, patched Kit origin and absence of the preview API from the host classloader. Each run extracts JavaFX natives into a fresh cache and verifies their hashes against the bundled JARs. Test classes are never included in the distribution. Agent options are added only to the disposable copy's launcher configuration, so they do not propagate into Maven or target JVMs.

The classpath and named-module fixtures exercise Build and Refresh, rendering, binding/structure edits, diagnostics, reviewed generation, navigation, exact source/history/save behavior and target loading. Tests close actual application windows and check worker termination. Invalid configuration exercises source-only editing and saving; missing application-JDK setup must fail the build without disabling source editing. A native crash guard checks for new JVM crash reports. `--mode` selects one scenario for focused regression runs.

The optional-FXML file chooser is implemented but native chooser interaction is not part of this automated qualification. Existing skipped human-input checks stay skipped. Other CPU architectures, Windows/Linux, quarantined downloads and signed/notarized installation remain unqualified.

## Qualification record — 2026-11-13

Qualified on macOS 27.2 arm64 with Homebrew Java 25.0.5.0.3 as the bundled host and the existing Java 21 / JavaFX 21.0.7 target fixtures. The full bootstrap passed 160 unit/adapter tests with zero failures/errors/skips, 38 target processes with 548 checks, both native standalone workflows, 48 lifecycle cycles, abrupt owner death, bytecode/dependency boundaries, plugin packaging and documentation checks. No registered IntelliJ GUI rerun was needed for this standalone-only change; its document adapters are included in the bootstrap.

The relocated production app passed complete classpath and module-path authoring workflows, then invalid-configuration source editing/saving and missing-JDK failure/source-availability scenarios. Every case verified bundled runtime identity, Kit patch origin, target-API exclusion, fresh native-library hashes and worker shutdown. The final ZIP was extracted into another path with spaces; every extracted file matched the qualified app inventory, and its startup/source-only save/cleanup smoke passed. Output-collision refusal and CLI usage/version/error checks passed.

Initial assembly caught manifest-line folding and macOS numeric bundle-version requirements. Launcher inspection caught `jpackage`'s recursive tool-JAR classpath inclusion, corrected before qualification. Two early harness runs were invalidated: environment-wide agent injection reached Maven, and a concurrent clean build removed a test copy under `target`. The final harness uses host-only launcher options and disposable copies outside the build tree. Neither invalid run is counted as a pass.

Local evidence: `/tmp/standalone-package-build-qualified.log`, `/tmp/standalone-package-bootstrap.log`, `/tmp/standalone-package-qualified.log`, `/tmp/standalone-package-archive.log`, and the `designer-package-check-b46en3a8` / `designer-package-check-wq50e0ct` temporary directories reported by those logs. The archive is `target/distribution/NeitzelFXDesigner-macos.zip`, SHA-256 `dcbb95c4d80371daca612b863701cb120a1a922a114984c3f0683c9edb176fa1`; the sibling `package-manifest.json` records individual file hashes and the pre-commit working-tree build provenance. These local outputs are not committed or published releases. No manual testing was used.

The ordinary Maven package phase also creates native images on Windows and Linux. Run the build on the target system. The Windows launcher is `target/app/NeitzelFXDesigner/NeitzelFXDesigner.exe` and the Linux launcher is `target/app/NeitzelFXDesigner/bin/NeitzelFXDesigner`, relative to the standalone module. The macOS ZIP and inventory scripts qualify the macOS distribution.
