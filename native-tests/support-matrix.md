# Designer and Native Image support matrix

The Designer and its build tools are **0.1.2-SNAPSHOT**, built with Maven
Wrapper **3.9.11**. The target tools compile against the published
[NeitzelLib 1.0.8 baseline](../docs/runtime/neitzellib-baseline.md).
The original Classpath and Module Path project fixtures use NeitzelLib
1.0.6. The explicit native contact-book, generated ViewModel and H2 DataGrid
checks use NeitzelLib **1.0.10 development JARs** built from the corresponding
[NeitzelLib checkout](https://github.com/kneitzel/NeitzelLib). Install those
JARs in the application's isolated Maven repository.

This work starts from [Designer `22b175d`](https://github.com/kneitzel/NeitzelFXDesigner/commit/22b175de9597985568f893790e1ac4a0a2fbbb93)
and [NeitzelLib `15cff6d`](https://github.com/kneitzel/NeitzelLib/commit/15cff6d905f2b2ba3dffd471ba605f86a8b43129).
The per-row evidence records which subsequent development builds exercised
the behavior, including the separately published baseline where applicable.

## Application consumers

Run the linked recipes from the Designer checkout unless the recipe
identifies an application directory. Linux AOT uses GraalVM CE **25.6.5.1**
(JDK **25.0.5.1**) on Debian 13 ARM64. The FX AOT runs use OpenJFX **27.0.1**
and StaticFX feature **1.2** with archives **27.0.1-1**. Strict starts require
`-XX:MissingRegistrationReportingMode=Exit`.

| Consumer | Qualified runtime and inputs | Launch and evidence |
| --- | --- | --- |
| Document edit reference CLI | Linux ARM64 strict AOT, Designer contracts 0.1.2-SNAPSHOT and published NeitzelLib `core:1.0.8`. No JavaFX, StaticFX or JDBC. | [Run the separate CLI](README.md#repeat-the-packaged-check-independently) with the encoded label `Gr&#252;&#223;e`. Failsafe checks an independent process, exact FXML, exit and artifact hashes. |
| Generated ViewModels | Linux ARM64 JVM and strict AOT, NeitzelLib `fx:1.0.10`, OpenJFX Base 27.0.1. No StaticFX or JDBC. | [Run `native-tests/generated-viewmodels/check.sh`](README.md#generated-viewmodels) for classpath and named modules. Four launches cover both layouts on the JVM and in Native Image, including defaults, overload and inheritance, write-back and Model identity. |
| DataGrid authored in the Designer | macOS ARM64 Designer and target JVM, then Linux ARM64 strict AOT. NeitzelLib 1.0.10, H2 2.5.252, JavaFX 27.0.1.1 on the desktop and 27.0.1 in the native consumer. | [Run `check-designer-grid.py` and `check-designer-grid-native.sh`](README.md#datagrid-edited-in-the-designer). The real inspector saves the Record column choice. A fresh worker and two native starts show `Lighting Department`, with matching packaged FXML bytes. |
| Contact book | macOS ARM64 JVM preview with NeitzelLib 1.0.8 and the combined-profile 1.0.10 snapshot, and Linux ARM64 strict AOT with 1.0.10. No JDBC. | [Build and launch the contact book](../examples/contact-book/README.md#graalvm-native-image). `check-native.py` verifies that two independent starts save and restore the contact name and street. Build & Refresh continues to produce a fresh, editable JVM preview snapshot. |

Use the [NeitzelLib project](https://github.com/kneitzel/NeitzelLib) for the
companion Person Desk DI, FXML binding and Product DataGrid recipes at
`native-tests/support-matrix.md`. These packaged executables exercise
application metadata together with the library JARs.

## Designer hosts

| Host | Qualified runtime and inputs | Launch and evidence |
| --- | --- | --- |
| Standalone Designer on macOS ARM64 | Relocated `jpackage` app image with bundled JDK 25.0.5.1, JavaFX 27.0.1.1 and Scene Builder Kit 26.0.0. External project Maven and a separate target JVM use the configured JDK. | [Run `scripts/check-standalone-package.py`](../docs/standalone-distribution.md#automated-qualification). Five scenarios cover the real Kit editor, schema and resources, FXML saves, private copies of the three exact tool JARs, worker startup and cleanup, and a missing-tool diagnostic. |
| Standalone Designer on Linux ARM64 | Relocated `jpackage` image using JDK 25.0.5.1 and OpenJFX 27.0.1. | [Build and start the bundled-JVM app](../docs/standalone-distribution.md#build-and-launch) with `-Djavafx.version=27.0.1` on the Maven build. The Xvfb smoke opened `Person.fxml` in the packaged editor. |
| Registered IntelliJ editor on macOS ARM64 | IntelliJ IDEA 2026.3 build 263.7307.200, host JDK 25.0.5.1, JavaFX 27.0.1.1. The target worker runs separately on the configured JDK. | [Run `scripts/check-ide-host.py`](../README.md#run-the-minimal-hosts). Separate classpath and module-path reference checks covered authoring, JavaFX native library hashes and worker cleanup. A freshly built plugin also passed a focused registered-editor smoke. |
| Standalone Designer AOT prototype | Linux ARM64 strict build attempted with GraalVM CE 25.6.5.1, OpenJFX 27.0.1, StaticFX 1.2 and Kit 26.0.0. | [Run `try-native-host.sh`](designer-standalone/README.md). Two attempts with 5,376 MiB compiler heaps reached a heap-space error during analysis. AOT CLI, window, packaged tools and preview-worker integration remain open. |

The [Designer Native consumer workflow](../.github/workflows/native-tests.yml)
installs the contracts into an isolated repository and verifies the CLI on
hosted Linux ARM64 (`ubuntu-24.04-arm`). Local CLI qualification used
Debian 13 ARM64. Download its `designer-native-consumer-linux-arm64` artifact for
input and output checksums, Failsafe XML, process logs and dynamic linkage.
The host, generated ViewModel and application checks above use their own
local recipes. Additional architectures, signed/notarized macOS packages
and native Windows host qualification are open.

## Generated metadata and focused controls

- The [Model processor](../docs/generated-viewmodels.md#native-image-metadata)
  puts its contribution at
  `META-INF/native-image/neitzel-viewmodels/<generated-package>/reachability-metadata.json`
  and emits the registry service. The [ViewModel contract](README.md#generated-viewmodels)
  documents the constructor and inherited Model lookup failures before this
  metadata was added.
- Run the [Maven `native-bindings` goal](../docs/binding-discovery.md#build-time-metadata-for-a-native-image)
  after resources and classes are available. Its contribution sits in the
  application JAR under `META-INF/native-image/` alongside the separate HEBI
  FXML and Model processor contributions. The [DataGrid control](README.md#datagrid-edited-in-the-designer)
  removes the row association and expects a diagnostic naming the saved FXML
  and the selector.
- The [bundled Designer](../docs/standalone-distribution.md#automated-qualification)
  checks the three versioned tool JAR names in a copied app image. Replacing
  Preview API with an unrelated JAR exercises the missing-file diagnostic
  and leaves source editing available.
