# NeitzelLib release baseline

NeitzelFXDesigner compiles the target tools against `de.neitzel.lib:fx:1.0.8`. The contact-book application's default build and the separated Spring fixtures use this release. The original Classpath and Module Path fixtures still exercise the runtime contract with FX 1.0.6. The Designer hosts use JavaFX 27.0.1.1.

The [explicit native contact-book profile](../../examples/contact-book/README.md) and
[DataGrid consumer qualification](../../native-tests/README.md#datagrid-edited-in-the-designer)
use the NeitzelLib 1.0.10 development artifacts. Install these into the consumer's isolated Maven repository.

The [baseline manifest](neitzellib-baseline.json) records the source revision, tag, Surefire totals and SHA-256 checksums of the published POMs and JARs. It includes `fx-injection` and the `fx-test` module used by the contact book. See the [NeitzelLib 1.0.8 source tag](https://github.com/kneitzel/NeitzelLib/tree/v1.0.8).

## Resolve and verify

With JDK 25, run this command from the Designer checkout:

```sh
python3 scripts/check-neitzellib-artifact.py --resolve
```

Maven resolves the release from the Gitea Maven package registry. The verifier reads `~/.m2/repository` by default. For a separate local Maven repository, set `NEITZELLIB_MAVEN_REPOSITORY` to its absolute path and configure Maven and Gradle to use the same path with `-Dmaven.repo.local`. Run without `--resolve` to verify only the cached files.

If you are qualifying a source change, use a separate local Maven repository. A new local build can produce different JAR bytes. The manifest identifies the registry artifacts used for the Designer release.

## DI adapter development qualification

The manifest's `diAdapterSnapshot` section records the previous local FX
`1.0.7-SNAPSHOT` used for the first DI adapter qualification. It still
contains the Neitzel injection dependency and the legacy FX overloads.
It records the tested source tree separately from the published release
revision and identifies the actual POMs and JARs used for the fixture.
During that qualification the Designer compiled target tools against FX 1.0.6. The target
worker links the optional DI contract against the captured application FX
runtime after discovering a provider's context. The release verifier checks
the published baseline at the top of the manifest.

## Separated FX development qualification

The manifest's `fxInjectionSplit` section identifies the separated
development artifacts. The previous snapshot uses the same Maven
coordinates and is preserved in a distinct local repository. The
published 1.0.6 release was the target tool's compile-time baseline for that qualification.
The target application supplies FX at runtime. The worker resolves
legacy loaders for a raw `ApplicationContext` and managed dependency
loaders for a `ViewDependencies` implementation. The separated snapshot
requires the latter. See the [provider compatibility table](../user-guide/projects.md#use-the-separated-fx-runtime-with-neitzel-di).

To recheck the previous snapshot, use its own repository in
`MAVEN_OPTS` and run `check-preview-fixtures.py` with
`--neitzellib-version 1.0.7-SNAPSHOT`. Install the current Designer tools
into that repository while preserving its FX artifacts. Run the
[Spring checks](../../integration-fixtures/spring-di/README.md) against
FX 1.0.7. The manifest sections for the two snapshots retain the original
development qualification hashes.

## Original Java 21 qualification

- Unmodified library main plus the new regression fixture: seven tests, one expected loading error in `componentAttributesApplyAfterInitialization`. Maven reported success because its POM hardcodes `testFailureIgnore=true`; the XML result correctly identified the failure.
- Corrected isolated main-based build: core **1**, injection **10**, fx **101** tests, all passing with zero failures, errors or skips. The Component test class contains seven passing cases.
- Adapter-free Kit canvas/runtime smoke scenario: **38 passing checks**, including direct loading of the saved original FXML. It used JavaFX 21.0.7 in the target and the existing Kit 26 prototype host.
- `clean install` completed using JDK 21 and the library's Maven 3.9.11 wrapper, including its configured report-generation/package phases. Test report totals, not the Maven exit status alone, are the test acceptance evidence. This does not claim new module-path, plugin or cross-platform qualification.

## Generated ViewModel runtime extension — 2026-11-13

The Java 21 development snapshot included NeitzelLib `90e08b7`: [stored-property access and generated defaults](https://github.com/kneitzel/NeitzelLib/blob/90e08b7/fx/docs/generated-viewmodels.md). The earlier Component baseline above remains historical qualification. The new isolated clean build passed core 1, injection 10 and fx 105 tests with no failures/errors/skips. Every installed class was compared with the tested class output before updating the manifest hashes. The canonical library checkout and its unrelated changes remain untouched. No released minimum or remote artifact publication is claimed.

Designer fixtures additionally verify generated runtime behavior in real classpath and module-path applications. The library build evidence is `/tmp/viewmodel-runtime-qualified.log`; generated fixture evidence is `/tmp/generated-vm-fixtures-final.log`. The prior 38 adapter-free checks remain historical; current whole-host qualification is recorded with the generated ViewModel slice.
