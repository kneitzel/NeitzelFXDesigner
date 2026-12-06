#!/usr/bin/env bash
# Throwaway Linux ARM64 GraalVM experiment for the actual standalone host.
set -euo pipefail

if [[ $(uname -s) != Linux || $(uname -m) != aarch64 ]]; then
    echo 'This prototype expects Linux ARM64.' >&2
    exit 2
fi
: "${GRAALVM_HOME:?Set GRAALVM_HOME to GraalVM for JDK 25.6}"
: "${DESIGNER_NATIVE_M2:?Set DESIGNER_NATIVE_M2 to an absolute, isolated Maven repository}"
: "${TARGET_JAVA_HOME:?Set TARGET_JAVA_HOME to the separate preview JDK 25}"
test -x "$TARGET_JAVA_HOME/bin/java"
heap_mb=${DESIGNER_NATIVE_HEAP_MB:-5376}
export JAVA_HOME="$GRAALVM_HOME"
root=$(cd -- "$(dirname -- "$0")/../.." && pwd)
cd "$root"
maven=(./mvnw -B -ntp "-Dmaven.repo.local=$DESIGNER_NATIVE_M2")
if [[ ${1:-} != --reuse-linux-package ]]; then
    "${maven[@]}" -pl designer-standalone -am -DskipTests -Djavafx.host.version=27.0.1 package
fi

inputs="$root/designer-standalone/target/jpackage-input"
staged_tools="$root/designer-standalone/target/jpackage-content/tools"
mkdir -p target/native-standalone-prototype
work=$(mktemp -d "$root/target/native-standalone-prototype/run.XXXXXXXX")
echo "Evidence and image: $work"
mkdir "$work/staticfx" "$work/distribution" "$work/invocation"
cp -r "$staged_tools" "$work/distribution/tools"
python3 "$root/scripts/prepare-fixture-host.py" --destination "$work/project" \
    --target-java-home "$TARGET_JAVA_HOME"
for coordinate in jfx-static-feature:1.2 jfx-static-libs:27.0.1-1; do
    "${maven[@]}" -N org.apache.maven.plugins:maven-dependency-plugin:3.6.1:copy \
        "-Dartifact=us.hebi.graalvm:$coordinate" "-DoutputDirectory=$work/staticfx"
done

# Put the patched binary-name override before the upstream Kit, just as jpackage does.
jars=("$inputs"/designer-kit-ui-*.jar)
standalone=("$inputs"/designer-standalone-*.jar)
test "${#standalone[@]}" -eq 1
test -f "${standalone[0]}"
version=$(basename -- "${standalone[0]}" .jar)
version=${version#designer-standalone-}
for jar in "$inputs"/*.jar; do
    case $(basename -- "$jar") in
        designer-kit-ui-*.jar|launcher.jar) continue ;;
        javafx-*-27.0.1-linux-aarch64.jar|javafx-*-27.0.1.jar|jdk-jsobject-27.0.1-linux-aarch64.jar|jdk-jsobject-27.0.1.jar) ;;
        javafx-*|jdk-jsobject-*) echo "Wrong OpenJFX input: $jar" >&2; exit 2 ;;
    esac
    jars+=("$jar")
done
jars+=("$work"/staticfx/*.jar)
sha256sum "${jars[@]}" "$work"/distribution/tools/*.jar > "$work/inputs.sha256"
classpath=$(IFS=:; echo "${jars[*]}")
"$GRAALVM_HOME/bin/native-image" --version | tee "$work/toolchain.txt"
build_status=0
(
    cd "$work/distribution"
    timeout 900 "$GRAALVM_HOME/bin/native-image" --exact-reachability-metadata -Os \
        "-J-Xmx${heap_mb}m" -J-XX:-UseParallelGC -J-XX:+UseG1GC \
        -J-XX:+ExitOnOutOfMemoryError --parallelism=2 \
        -H:+UnlockExperimentalVMOptions \
        "-H:ConfigurationFileDirectories=$root/native-tests/designer-standalone/metadata" \
        -H:-UnlockExperimentalVMOptions \
        -cp "$classpath" de.neitzel.fxdesigner.standalone.Launcher designer-native-prototype
) 2>&1 | tee "$work/native-build.log" || build_status=$?
printf 'Native Image builder status: %s\n' "$build_status" | tee "$work/build-status.txt"
if [[ "$build_status" -ne 0 ]]; then
    exit "$build_status"
fi

moved="$work/relocated Designer with spaces"
mv "$work/distribution" "$moved"
launcher="$moved/designer-native-prototype"
(
    cd "$work/invocation"
    file "$launcher" | tee "$work/binary.txt"
    ldd "$launcher" | tee "$work/linked-libraries.txt"
    export JAVA_HOME=/missing/java PATH=/usr/bin:/bin
    unset LD_LIBRARY_PATH JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS CLASSPATH
    strict=(-XX:MissingRegistrationReportingMode=Exit)
    timeout 15 "$launcher" "${strict[@]}" --help | tee "$work/help.txt"
    for option in configuration settings context maven launch help version; do
        grep -Fq -- "--$option" "$work/help.txt"
    done
    timeout 15 "$launcher" "${strict[@]}" --version | tee "$work/version.txt"
    grep -F "Neitzel FX Designer $version;" "$work/version.txt"
    if timeout 15 "$launcher" "${strict[@]}" --unknown > "$work/unknown.txt" 2>&1; then
        echo 'The unknown option unexpectedly succeeded.' >&2; exit 1
    else
        test "$?" -eq 2
        grep -F 'Unknown, duplicate or incomplete option: --unknown' "$work/unknown.txt"
    fi
    local_settings="$work/project/.neitzel-fx-designer"
    file="$work/project/app/src/main/resources/fixture/components/Person.fxml"
    printf 'configuration=../neitzel-fx-designer.json\ncontext=fixture\nsettings=runtimes.json\nmaven=%s\ntools=%s:%s:%s\n' \
        "$root/mvnw" "$moved/tools/designer-target-tools-$version.jar" \
        "$moved/tools/designer-contracts-$version.jar" "$moved/tools/designer-preview-api-$version.jar" \
        > "$local_settings/host.properties"
    window=(timeout 65 xvfb-run -a bash "$root/native-tests/designer-standalone/open-window.sh"
        "$launcher" "${strict[@]}")
    explicit_status=0
    "${window[@]}" --configuration "$work/project/neitzel-fx-designer.json" \
        --settings "$local_settings/runtimes.json" --context fixture --maven "$root/mvnw" "$file" \
        2>&1 | tee "$work/host-window.log" || explicit_status=$?
    legacy_status=0
    "${window[@]}" --launch "$local_settings/host.properties" "$file" \
        2>&1 | tee "$work/host-window-legacy.log" || legacy_status=$?
    printf 'Explicit project launch: %s\nLegacy launch with relocated tools: %s\n' \
        "$explicit_status" "$legacy_status" | tee "$work/window-status.txt"
    test "$explicit_status" -eq 0 && test "$legacy_status" -eq 0
)
