# Standalone Designer Native Image prototype

This experiment attempts to compile the production standalone launcher and
the Scene Builder Kit used by its editor ahead of time on Linux ARM64. The normal
[jpackage distribution](../../docs/standalone-distribution.md) starts a
bundled JVM. The [IntelliJ check](../../README.md#run-the-minimal-hosts)
starts the registered editor in the IDE JVM. Both can launch Maven and a
fresh preview worker on the configured project JDK.

## Reproduce the experiment

Use Linux ARM64 with GraalVM CE 25.6.5.1 (JDK 25.0.5.1), a separate JDK 25
for the target fixture, Maven Wrapper 3.9.11, Python 3, Xvfb, xauth, xdotool
and the [StaticFX Linux development dependencies][staticfx]. The builder
pairs OpenJFX **27.0.1** with **jfx-static-libs 27.0.1-1** and
**jfx-static-feature 1.2**. The production JVM host uses OpenJFX **27.0.1.1**.
The prototype stages Kit **26.0.0**, patch first, and the same three worker
JARs as the regular standalone build. The size-optimized experiment uses
G1 for the compiler JVM, a 5.25 GiB compiler heap and a 15-minute compiler deadline in an
approximately 7 GiB Linux guest. Set `DESIGNER_NATIVE_HEAP_MB` to adjust
the heap capacity for a different builder.

From the Designer checkout run:

```sh
export GRAALVM_HOME=/absolute/path/to/graalvm
export TARGET_JAVA_HOME=/absolute/path/to/target-jdk
export DESIGNER_NATIVE_M2=$(mktemp -d)
native-tests/designer-standalone/try-native-host.sh
```

The script prints the fresh run directory under
`target/native-standalone-prototype/`. It records the toolchain, input
checksums and build log. A built executable is moved with its entire
output directory, including any Web/Media sidecars emitted by StaticFX,
into a path with spaces. The bounded starts use strict missing-registration
handling, an unusable `JAVA_HOME`, a system-only `PATH` and no inherited
`LD_LIBRARY_PATH`. They check the command-line options and version, then
attempt to open the production FXML editor against the fixture's shared
configuration and explicit local runtime settings under Xvfb. It also
tries `--launch` with the actual JARs in the moved directory listed in the
machine-local settings. The X11 probe distinguishes the editor window from
the source fallback and saves the launcher output and exit diagnostic.

The prototype metadata covers the Designer version and the two application
schemas. The upstream StaticFX metadata covers JavaFX. The host still needs
its own reachability coverage for JSON binding, Kit's FXML controllers,
resources and locale bundles, as well as an executable-relative tools
location for the GraalVM distribution. A window check alone also leaves
interactive inspector actions and worker startup to be qualified. The
ordinary [packaged JVM check](../../docs/standalone-distribution.md#automated-qualification)
exercises those paths on macOS.

## Result on 6 December 2026

The strict build used the real standalone launcher and Kit 26.0.0 on Debian
13.8 ARM64 with GCC 14.2.0 and Temurin JDK 25.0.5.1 configured for the preview.
The runtime-control comparison opened the same FXML editor from a
relocated Linux `jpackage` app image. In GraalVM, the first two compiler runs
at 3,200 and 4,608 MiB reached a full old generation and were stopped during
analysis after sustained full garbage collection. The size-optimized runs with
5,376 MiB terminated during analysis with compiler exit status **3** and
`java.lang.OutOfMemoryError: Java heap space`. Both the default Parallel GC
and G1 in the compiler JVM hit this limit.

The 7 GiB builder is insufficient for the measured full-host configurations.
The attempt produced no ELF, so the native CLI, moved-tool resolution,
JavaFX sidecar loading, editor and worker integration remain unqualified.
The compiler failure establishes a resource limit for this configuration.
Runtime compatibility with a larger builder remains an open question.

Local evidence is in `/tmp/ticket11-linux-native-optimized-size.log`,
`/tmp/ticket11-linux-native-g1.log`,
`/tmp/ticket11-linux-native-{3200m,4608m}-gc.log`, and
`/tmp/ticket11-linux-jpackage-x11.log`. Each Native Image run also stores
the toolchain and SHA-256 inventory of the project and StaticFX JARs in its
reported run directory.

[staticfx]: https://raw.githubusercontent.com/HebiRobotics/staticfx/jfx-static-feature-1.2/README.md
