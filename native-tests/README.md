# Native consumer tests

The [support matrix](support-matrix.md) lists the qualified consumers,
Designer hosts and toolchains.

The Linux ARM64 fixture runs a document edit via `designer-contracts` and
decodes the replacement text via the published `core` JAR from the
[NeitzelLib 1.0.8 baseline](../docs/runtime/neitzellib-baseline.md).
Maven packages the executable with the fixture's runtime dependencies.
Failsafe starts it from an empty directory and checks its exit status and
edited FXML output. The preview workflows continue to use their target JVMs.
The fixture accepts a nonempty label made of letters and ordinary spaces,
including letters supplied as numeric character references.

## Run locally

Use Linux ARM64, GraalVM Community 25.6.5.1 (JDK 25.0.5.1), a C toolchain
with zlib development headers, and Python 3. The [CI workflow](../.github/workflows/native-tests.yml)
records the GraalVM archive and SHA-256. Set `JAVA_HOME` to that GraalVM
installation and add its `bin` to `PATH`. From the Designer repository root,
build and install the Designer contracts into an isolated repository, then
use that same repository for the native tests.

```sh
repo=$(mktemp -d)
./mvnw -B -ntp -Dmaven.repo.local="$repo" -pl designer-contracts -am clean install
./mvnw -B -ntp -Dmaven.repo.local="$repo" -f native-tests/pom.xml -Pnative-tests clean verify
```

For one case, add `-pl fixtures/designer-consumer '-Dit.test=DesignerConsumerIT#appliesAnEditInPackagedProgram'`
to the native test command. To compile and package the fixture's JAR using the
JVM alone, use the same Maven command without `-Pnative-tests`.

The build requires a fresh, passing
`DesignerConsumerIT#appliesAnEditInPackagedProgram` in the Failsafe report.
`native.tests.run` ties the report to the current Maven invocation. The
reports, stdout, stderr, and SHA-256 checksums of the executable and the two
tested JARs are under `fixtures/designer-consumer/target/failsafe-reports/`.
The **Native consumer tests** workflow assembles these artifacts with the
Maven and toolchain logs under **designer-native-consumer-linux-arm64**, even
when the Maven verification step fails.

## Repeat the packaged check independently

From the Designer repository root, copy the artifact into a fresh directory
and run it with strict missing-registration handling enabled. The executable
links against standard Linux system libraries. The workflow's
`system-libraries.log` records the exact dependencies from `ldd`.

```sh
target="$PWD/native-tests/fixtures/designer-consumer/target"
working=$(mktemp -d)
cp "$target/app/designer-consumer" "$working/designer-consumer"
chmod +x "$working/designer-consumer"
(
  cd "$working" &&
    grep '  designer-consumer$' "$target/failsafe-reports/designer-consumer.sha256" | sha256sum --check &&
    ./designer-consumer -XX:MissingRegistrationReportingMode=Exit 'Gr&#252;&#223;e'
)
# <Label text="Grüße"/>
```

Before changing product behavior for a native ticket, add the first assertion
at the public API or packaged-process boundary. Record the result on the JVM
and the expected native failure. After the smallest fix, rebuild the input
JARs and image, run the same case again, then run the full relevant suite.

On 5 December 2026, the initial Linux ARM64 executable echoed the encoded
label. The selected case failed in run `20261205T205627.730Z` with expected
`<Label text="Grüße"/>` and actual `<Label text="Gr&#252;&#223;e"/>`.
The corrected fixture decodes the text before applying the edit and writes
the expected output. The full `clean verify` in run `20261205T211337.166Z`
reported one passing case with zero skipped. The tested `core-1.0.8.jar`
SHA-256 matched the baseline manifest. A second launch from an empty
directory verified the binary checksum and used `libz.so.1`, `libc.so.6`
and the Linux ARM64 dynamic loader. Separate invocations rejected encoded
ampersands, quotes and angle brackets before writing FXML.

A clean Debian 13 ARM64 rerun for the support matrix passed the 19 contracts
unit tests and the Failsafe consumer case in run `20261206T032854.770Z`.
The executable SHA-256 was
`3fb771c3f20a5a949ef89ace8bd27caa2499cc1711b0a9ecdf534d2f5bf82451`.
The run used the same published `core:1.0.8` bytes recorded in the baseline
manifest.

## Generated ViewModels

This separate contract uses the original preview fixture's Model sources and
handwritten default. A Lombok Model supplies nested Person and Employee
properties so the test exercises runtime default construction. The test
checks a compatible explicit override, the specific Employee adapter, a
constructor overload for a Model subtype without its own registry entry,
property identity, write-back, list identity and a cycle. It also verifies
that the packaged JARs contain the registry service, Designer Model metadata
and the generated reachability contribution.

On Linux ARM64 with the toolchain above, package the processor and contracts
in the Designer checkout. Use the `fx` JAR from the NeitzelLib 1.0.10 checkout,
the Linux ARM64 OpenJFX `base` 27.0.1 JAR, SLF4J API 2.0.20 and Lombok 1.18.48.
The JavaFX and SLF4J JARs are also available after the NeitzelLib native FX
build. Supply the actual paths from your Maven repository or build cache.

```sh
./mvnw -B -ntp -pl designer-model-processor -am clean package
bash native-tests/generated-viewmodels/check.sh \
  designer-model-processor/target/designer-model-processor-0.1.2-SNAPSHOT.jar \
  designer-contracts/target/designer-contracts-0.1.2-SNAPSHOT.jar \
  "$fx_jar" "$javafx_base_jar" "$slf4j_api_jar" "$lombok_jar"
```

The command runs each packaged JAR on the JVM, then builds its corresponding
executable with `--exact-reachability-metadata` and runs it from an empty
directory with `-XX:MissingRegistrationReportingMode=Exit`. All four starts
must emit `Generated ViewModel contract passed`. Add `classpath` or `modulepath`
as the final argument to check just one arrangement. The command prints the
fresh run directory containing each JAR, compiler log, stdout, stderr and
executable. The fixture supplies the optional SLF4J provider lookups, and the
processor supplies the ViewModel metadata.

The original packaged fixture passed on the JVM before the processor change.
Its strict Native Image failed in `Class.getDeclaredConstructors()` when
resolving `CustomGeneratedPerson`. A second negative run selected the correct
overloaded constructor for the temporary address but failed at `Class.getMethods()`
on the inherited-only Model. The processor now contributes both the constructor
and the Model lookup alongside the Bean accessor signatures.

## DataGrid edited in the Designer

The fixture in `designer-grid/` keeps the row Record in the separate
`designer-grid-stock` JAR. One application FXML declares a DataGrid populated by
an H2-backed JDBC source. The `designer-preview` profile adds the worker's
Provider and descriptor to the test output. Both workflows use the generated
`CatalogViewModel` and its registry contribution. The Controller factory lives
in a separate dependency adapter so the ViewModel's JavaBeans inspection stays
on the Catalog Model. The `native-linux-aarch64` profile
uses [the Designer Maven metadata goal](../docs/binding-discovery.md#build-time-metadata-for-a-native-image)
with a row association for the erased DataGrid type, HEBI FXML metadata and
the H2 2.5.252 registration used by the NeitzelLib product example.

Run the shared Designer UI check with Java 25 and an active desktop display.
Install the Designer Maven artifacts and the NeitzelLib 1.0.10 development
artifacts into an isolated Maven repository. Set `repo` to its absolute path
for the commands below. The published 1.0.8 baseline continues to qualify the
Designer tools themselves.

```sh
./mvnw -B -ntp -Dmaven.repo.local="$repo" clean install
./mvnw -B -ntp -Dmaven.repo.local="$repo" -pl designer-standalone \
  org.apache.maven.plugins:maven-dependency-plugin:3.6.1:build-classpath \
  -DincludeScope=test -Dmdep.outputFile=target/smoke-classpath.txt
python3 native-tests/check-designer-grid.py --target-java-home "$JAVA_HOME" \
  --maven-repository "$repo" --output /tmp/designer-grid-edited
```

The check uses Build & Refresh and Interactive preview to observe
`Fjord Lantern` in the Java 25 worker. It changes the column's attribute from
`name` to `department` in the DataGrid inspector, saves the FXML, builds a new
snapshot and observes `Lighting Department` in a fresh worker. The output
reactor contains the FXML saved by the Designer. Transfer the reactor to
Linux ARM64 for the native check. The local `.neitzel-fx-designer` directory and
`target` outputs can be omitted from that transfer.

Use the same GraalVM version as above, OpenJFX 27.0.1, the corresponding
StaticFX archives and an Xvfb installation with `xauth`. The Linux Maven
repository needs the same locally installed Designer and NeitzelLib
artifacts. Debian build dependencies include `build-essential`,
`zlib1g-dev`, `libgl1-mesa-dev`, `libgtk-3-dev` and `libxtst-dev`.
Run from the Designer checkout on Linux.

```sh
native-tests/check-designer-grid-native.sh /tmp/designer-grid-edited -Dmaven.repo.local="$repo"
```

The check packages the original application sources with the saved FXML,
compares the packaged FXML against the edited file, and stages the complete
native distribution in a fresh directory. It records input and distribution
SHA-256 checksums, dynamic linkage and strict launch output under
`app/target/native-grid.*`. The process must report
`H2 DataGrid rendered: Lighting Department`. When the
row association is removed, Maven reports `fixture/grid/Catalog.fxml` and
the missing `row.catalog` selector before building the executable.
