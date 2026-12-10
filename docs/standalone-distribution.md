# Bundled standalone distribution

The macOS distribution includes a relocatable macOS `NeitzelFXDesigner.app`, a ZIP containing that app, and a SHA-256 file inventory. The `jpackage` launcher starts the bundled Java 25 runtime with JavaFX 27.0.1.1, Kit 26 and the shared designer modules. Application builds and previews each use the explicitly configured application JDK and dependencies.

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

Maven passes the worker JARs to `jpackage` as additional bundle content outside the host launcher classpath. The launcher finds the versioned target tools, contracts and preview API JARs beside the host app directory (`Contents/tools` on macOS, `lib/tools` on Linux). If an explicit project launch cannot find a required JAR, the source editor stays available and names the missing path. The target JVM receives private copies of those JARs and resolves application dependencies from the immutable build snapshot.

The application reports version `0.1.2-SNAPSHOT`. The macOS bundle uses numeric version `1.0` because this JDK's `jpackage` rejects a zero leading version component. The archive has no Developer ID signature or notarization. Application building still requires its configured JDK, Maven and dependency access; bundling the designer does not make builds offline.

## Automated qualification

```sh
python3 scripts/check-standalone-package.py \
  --app target/distribution/NeitzelFXDesigner.app \
  --java-home "$JAVA_HOME" --target-java-home "$TARGET_JAVA_HOME"
```

The test verifies the inventory, extracts the ZIP into a path containing spaces, verifies the extracted files against the inventory, and runs its launcher with an invalid `JAVA_HOME` and a restricted `PATH`. An external Java agent identifies the bundled JVM and JavaFX, loads the Kit inspector resources and Japanese strings, and drives the patched text editor to save an FXML change. Each run extracts JavaFX native libraries into a fresh cache and compares their hashes to the bundled JARs. Agent classes and options live in the disposable test environment and are attached only to the host JVM.

The classpath and named-module fixtures exercise Build and Refresh, rendering, binding and structure edits, diagnostics, reviewed generation, navigation, exact source/history/save behavior and target loading. Separate logs record the external Maven launcher and build JDK, and the running preview worker's PID, target executable and byte-equivalent copies of the three tool JARs. Tests check worker termination after closing preview and the editor. Negative scenarios cover invalid configuration, a missing build JDK, and a missing preview API JAR replaced with an unrelated JAR. A JVM crash guard checks for new fatal reports. Use `--mode` to select one scenario and `--timeout` to set the number of seconds allowed per window.

The optional FXML chooser and human-input checks remain outside this automated qualification. Other CPU architectures, Windows, quarantined downloads and signed/notarized installation remain open. Linux ARM64 has a separate launch smoke in the [relocation qualification](#relocation-and-worker-qualification--2026-12-06).

## Qualification record — 2026-11-13

Qualified on macOS 27.2 arm64 with Homebrew Java 25.0.5.0.3 as the bundled host and the existing Java 21 / JavaFX 21.0.7 target fixtures. The full bootstrap passed 160 unit/adapter tests with zero failures/errors/skips, 38 target processes with 548 checks, both native standalone workflows, 48 lifecycle cycles, abrupt owner death, bytecode/dependency boundaries, plugin packaging and documentation checks. No registered IntelliJ GUI rerun was needed for this standalone-only change; its document adapters are included in the bootstrap.

The relocated production app passed complete classpath and module-path authoring workflows, then invalid-configuration source editing/saving and missing-JDK failure/source-availability scenarios. Every case verified bundled runtime identity, Kit patch origin, target-API exclusion, fresh native-library hashes and worker shutdown. The final ZIP was extracted into another path with spaces; every extracted file matched the qualified app inventory, and its startup/source-only save/cleanup smoke passed. Output-collision refusal and CLI usage/version/error checks passed.

Initial assembly caught manifest-line folding and macOS numeric bundle-version requirements. Launcher inspection caught `jpackage`'s recursive tool-JAR classpath inclusion, corrected before qualification. Two early harness runs were invalidated: environment-wide agent injection reached Maven, and a concurrent clean build removed a test copy under `target`. The final harness uses host-only launcher options and disposable copies outside the build tree. Neither invalid run is counted as a pass.

Local evidence: `/tmp/standalone-package-build-qualified.log`, `/tmp/standalone-package-bootstrap.log`, `/tmp/standalone-package-qualified.log`, `/tmp/standalone-package-archive.log`, and the `designer-package-check-b46en3a8` / `designer-package-check-wq50e0ct` temporary directories reported by those logs. The archive is `target/distribution/NeitzelFXDesigner-macos.zip`, SHA-256 `dcbb95c4d80371daca612b863701cb120a1a922a114984c3f0683c9edb176fa1`; the sibling `package-manifest.json` records individual file hashes and the pre-commit working-tree build provenance. These local outputs are not committed or published releases. No manual testing was used.

The ordinary Maven package phase also creates `jpackage` app images with a bundled JVM on Windows and Linux. Build on the target system. The Windows launcher is `target/app/NeitzelFXDesigner/NeitzelFXDesigner.exe` and the Linux launcher is `target/app/NeitzelFXDesigner/bin/NeitzelFXDesigner`, relative to the standalone module. The macOS ZIP and inventory scripts qualify the macOS distribution.

The archived [Linux ARM64 GraalVM prototype](https://github.com/kneitzel/NeitzelFXDesigner/blob/31cb750b82908c2bc6f956fe8fff5102407b846b/native-tests/designer-standalone/README.md) investigated ahead-of-time compilation of the standalone Designer host. Its CLI and FXML startup checks have their own results and prerequisites. [IntelliJ qualification](../README.md#run-the-minimal-hosts) runs the registered editor in the IDE's own JVM.

## Relocation and worker qualification — 2026-12-06

The macOS 27.2.1 ARM64 package used Designer 0.1.2-SNAPSHOT, Homebrew JDK
25.0.5.1, JavaFX 27.0.1.1 and Kit 26.0.0. Its launcher resolved the bundled
JVM from the extracted archive and accepted explicit configuration, settings,
context, Maven fallback and an FXML document. The previously accepted unrelated
JAR failed the fixed launch check when the expected preview API JAR was absent.
The source fallback named the file and still saved the FXML.

Both the classpath and named-module workflows loaded the shared configuration
and runtime settings schemas and exercised the Kit inspector with the Japanese
resource bundle. Separate runs passed the invalid configuration, missing
build JDK and missing worker JAR cases.
The inspector report identifies `Inspector.fxml`, `ThemeDefault.css` and
`css-icon.png` in the upstream Kit JAR. The patched `I18nStringEditor`
came from `designer-kit-ui` and passed single, double and triple clicks and
drag/reverse-drag selection before changing the caption and saving the exact
FXML. The host reflectively identified the Kit patch and the target worker
separately resolved the fixture's application classes and FXML.

The linked runtime inventory includes `java.desktop`, `java.xml`,
`jdk.unsupported.desktop`, `jdk.xml.dom` and `jdk.zipfs`, among the full
package module set. OpenJFX comes from the bundled JavaFX JARs. The fresh
cache contained hash-matched `libglass.dylib`, `libprism_mtl.dylib` and
`libjavafx_font.dylib`. The external Maven wrapper received the full
configured JDK. The interactive worker ran in a separate process using
that JDK's `bin/java`, the private tool JAR copies and the project snapshot.
The test stopped the worker and observed its exit before closing the editor.

A separate Linux ARM64 `jpackage` smoke used GraalVM CE's JDK 25.0.5.1 to
package a JVM with OpenJFX 27.0.1. Its relocated launcher reported its own
`lib/runtime` and opened `Person.fxml [fixture]` under Xvfb. The macOS
suite exercises authoring and worker lifecycle in more depth.

The registered IntelliJ editor was checked separately using IDEA 2026.3
build 263.7307.200 with the host JDK explicitly set to Homebrew 25.0.5.1.
The preceding plugin build passed the full classpath and named-module
authoring checks in disposable IDE windows, including exact JavaFX native
library hashes and cleanup of the preview workers. The rebuilt plugin
passed 14 adapter tests. Its embedded shared JARs matched the freshly built
Designer JARs byte for byte. A focused classpath run in the registered
editor then passed Build and Refresh, target rendering, IDE document
editing with Undo/Redo, and interactive worker startup and exit.

Local evidence is in `/tmp/ticket11-jpackage-{red,final,missing-tool}.log`,
`/tmp/ticket11-jpackage-jdk-modules.txt`, and
`/tmp/ticket11-linux-jpackage-x11.log`. The registered IDE reference run
is in `/tmp/ticket11-registered-ide-final.log` and the focused run for the
rebuilt plugin is in `/tmp/ticket11-new-plugin-smoke.log`. The macOS ZIP SHA-256 was
`8ea2a275476a07aeb9ac585c96edc6ef8275f5222da109c6e5281583e192d4fb`.
