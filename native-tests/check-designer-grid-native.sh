#!/usr/bin/env bash
# Package exactly the FXML exported by check-designer-grid.py and run it without a JVM.
set -euo pipefail

root=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
reactor=$(cd -- "${1:?Supply the reactor exported by check-designer-grid.py}" && pwd)
shift

view=fixture/grid/Catalog.fxml
expected='Lighting Department'
grep -q 'attribute="department"' "$reactor/app/src/main/resources/$view"
"$root/mvnw" -B -ntp -f "$reactor/pom.xml" -Pnative-linux-aarch64 "$@" clean package

jar="$reactor/app/target/designer-grid-1.jar"
unzip -p "$jar" "$view" | cmp "$reactor/app/src/main/resources/$view" -
if unzip -Z -1 "$jar" | grep -E 'GridPreview\.class|META-INF/neitzel-fx-designer/examples\.properties'; then
  echo 'Preview classes or descriptors leaked into the application JAR' >&2
  exit 1
fi

evidence=$(mktemp -d "$reactor/app/target/native-grid.XXXXXX")
echo "Native test evidence: $evidence"
mkdir "$evidence/runtime"
cp -a "$reactor/app/target/app/." "$evidence/runtime/"
sha256sum "$reactor/app/src/main/resources/$view" "$jar" "$reactor/stock/target/designer-grid-stock-1.jar" \
  > "$evidence/inputs.sha256"
cd "$evidence/runtime"
find . -type f -print0 | sort -z | xargs -0 sha256sum > "$evidence/distribution.sha256"
env -u JAVA_HOME -u GRAALVM_HOME -u LD_LIBRARY_PATH ldd ./designer-grid > "$evidence/linkage.log" 2>&1
env -u JAVA_HOME -u GRAALVM_HOME -u LD_LIBRARY_PATH timeout --kill-after=5s 45s \
  xvfb-run -a ./designer-grid -XX:MissingRegistrationReportingMode=Exit "$expected" 2>&1 \
  | tee "$evidence/strict-launch.log"
