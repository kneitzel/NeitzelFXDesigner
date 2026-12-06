#!/usr/bin/env bash
set -euo pipefail

usage='Run on Linux ARM64: check.sh PROCESSOR_JAR CONTRACTS_JAR FX_JAR JAVAFX_BASE_JAR SLF4J_API_JAR LOMBOK_JAR [classpath|modulepath]'
if [[ $# -lt 6 || $# -gt 7 || $(uname -s) != Linux || $(uname -m) != aarch64 ]]; then
  echo "$usage" >&2
  exit 2
fi
case ${7:-both} in
  both) arrangements=(classpath modulepath) ;;
  classpath|modulepath) arrangements=("$7") ;;
  *) echo "$usage" >&2; exit 2 ;;
esac

fixture=$(cd -- "$(dirname -- "$0")" && pwd)
original="$fixture/../../integration-fixtures/preview/classpath/app/src/main/java/fixture"
tools=${JAVA_HOME:?Set JAVA_HOME to GraalVM 25.6.5.1}/bin
if [[ ! -x "$tools/native-image" ]]; then
  echo "No Native Image compiler in $tools" >&2
  exit 2
fi
output=${NATIVE_VM_OUTPUT:-$fixture/target}
mkdir -p "$output"
work=$(mktemp -d "$(cd -- "$output" && pwd)/run.XXXXXXXX")
processor=$(realpath "$1")
contracts=$(realpath "$2")
runtime="$(realpath "$3"):$(realpath "$4"):$(realpath "$5")"
lombok=$(realpath "$6")
main=fixture.nativecheck.GeneratedCheck
expected='Generated ViewModel contract passed'
sources=(
  "$original/model/GeneratedPerson.java"
  "$original/model/GeneratedAddress.java"
  "$original/model/GeneratedEmployee.java"
  "$original/components/CustomGeneratedPerson.java"
  "$fixture/src/fixture/nativecheck/GeneratedOwner.java"
  "$fixture/src/fixture/nativecheck/GeneratedCheck.java"
  "$fixture/src/fixture/nativecheck/CustomGeneratedAddress.java"
  "$fixture/src/fixture/nativecheck/package-info.java"
)
options=(
  -processorpath "$processor:$contracts:$lombok"
  -processor 'de.neitzel.fxdesigner.processor.ModelMetadataProcessor,lombok.launch.AnnotationProcessorHider$AnnotationProcessor'
  -Adesigner.models=fixture.nativecheck.GeneratedOwner,fixture.model.GeneratedPerson,fixture.model.GeneratedEmployee,fixture.nativecheck.CustomGeneratedAddress.TemporaryAddress
  -Adesigner.viewModelModels=fixture.nativecheck.GeneratedOwner,fixture.model.GeneratedPerson,fixture.model.GeneratedEmployee
  -Adesigner.viewModels=true
  -Adesigner.generatedPackage=fixture.generated
  -Adesigner.viewModelDefaults=fixture.model.GeneratedPerson=fixture.components.CustomGeneratedPerson,fixture.model.GeneratedAddress=fixture.nativecheck.CustomGeneratedAddress
)

run_contract() {
  local label=$1 status=0
  shift
  timeout --kill-after=5s 30s "$@" > "$work/$label.stdout" 2> "$work/$label.stderr" || status=$?
  cat "$work/$label.stdout"
  cat "$work/$label.stderr" >&2
  if (( status != 0 )); then
    return "$status"
  fi
  test "$(cat "$work/$label.stdout")" = "$expected"
}

printf 'Run directory: %s\n' "$work"
for arrangement in "${arrangements[@]}"; do
  classes="$work/$arrangement-classes"
  jar="$work/$arrangement.jar"
  mkdir "$classes"
  if [[ $arrangement == classpath ]]; then
    "$tools/javac" "${options[@]}" -cp "$runtime:$lombok" -d "$classes" "${sources[@]}"
  else
    "$tools/javac" "${options[@]}" --module-path "$runtime:$lombok" -d "$classes" \
      "$fixture/src/module-info.java" "${sources[@]}"
  fi
  cp -R "$fixture/resources/." "$classes/"
  "$tools/jar" --create --file "$jar" -C "$classes" .
  "$tools/jar" --list --file "$jar" > "$work/$arrangement.entries"
  for required in \
    'META-INF/services/de.neitzel.fx.view.ViewModelRegistry' \
    'META-INF/neitzel-fx-designer/models/fixture.model.GeneratedPerson.properties' \
    'META-INF/native-image/neitzel-viewmodels/fixture.generated/reachability-metadata.json'; do
    grep -Fxq "$required" "$work/$arrangement.entries"
  done
  if [[ $arrangement == classpath ]]; then
    java_args=(-cp "$runtime:$jar" "$main")
  else
    java_args=(--module-path "$runtime:$jar" --add-modules org.slf4j -m "fixture.nativecheck/$main")
  fi
  run_contract "$arrangement-jvm" "$tools/java" "${java_args[@]}"

  binary="$work/generated-viewmodels-$arrangement"
  timeout --kill-after=30s 10m "$tools/native-image" -Ob --exact-reachability-metadata \
    -march=compatibility --parallelism=2 -J-Xmx2200m "${java_args[@]}" -o "$binary" \
    2>&1 | tee "$work/$arrangement-native-build.log"
  mkdir "$work/$arrangement-fresh-run"
  (cd "$work/$arrangement-fresh-run" && run_contract "$arrangement-native" "$binary" \
    -XX:MissingRegistrationReportingMode=Exit)
  sha256sum "$jar" "$binary"
  printf '[native-test] PASS run=%s runtime=distribution case=%s[%s]\n' \
    "${work##*/}" "$main" "$arrangement"
done
