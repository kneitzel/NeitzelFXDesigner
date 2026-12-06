#!/usr/bin/env python3
"""Edit a clean H2 DataGrid consumer in the Designer and retain its exported reactor."""
import argparse
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "scripts"))
from designer_version import VERSION

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--target-java-home", type=Path, required=True)
parser.add_argument("--output", type=Path, required=True, help="New directory for the edited reactor")
parser.add_argument("--maven-repository", type=Path, help="Repository used to install the test dependencies")
args = parser.parse_args()
output = args.output.resolve()
shutil.copytree(ROOT / "native-tests/designer-grid", output, ignore=shutil.ignore_patterns("target"))
local = output / ".neitzel-fx-designer"
local.mkdir()
java = args.target_java_home.resolve()
(local / "runtimes.json").write_text(json.dumps({
    "schemaVersion": "1.0", "runtimes": {"java25": {"build": str(java), "target": str(java)}}
}))
standalone = ROOT / "designer-standalone/target"
runtime = (standalone / "smoke-classpath.txt").read_text().strip()
classpath = os.pathsep.join(map(str, (standalone / "test-classes", standalone / "classes", runtime)))
tools = os.pathsep.join(str(ROOT / f"designer-{name}/target/designer-{name}-{VERSION}.jar")
                        for name in ("target-tools", "contracts", "preview-api"))
(local / "host.properties").write_text(
    f"configuration=../neitzel-fx-designer.json\ncontext=fixture\nsettings=runtimes.json\n"
    f"maven={ROOT / 'mvnw'}\ntools={tools}\n"
)
maven_config = output / ".mvn/maven.config"
if args.maven_repository:
    maven_config.parent.mkdir()
    maven_config.write_text(f"-Dmaven.repo.local={args.maven_repository.resolve()}\n")
try:
    subprocess.run([
        str(java / "bin/java"), "--enable-native-access=ALL-UNNAMED", "-cp", classpath,
        "de.neitzel.fxdesigner.standalone.DesignerGridSmoke", str(local / "host.properties"),
        str(output / "app/src/main/resources/fixture/grid/Catalog.fxml")
    ], cwd=ROOT, timeout=160, check=True)
finally:
    if args.maven_repository:
        maven_config.unlink()
        maven_config.parent.rmdir()
