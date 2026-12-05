#!/usr/bin/env python3
"""Run the migrated Person Desk provider against the current Designer target worker."""
import argparse
import os
from pathlib import Path
import subprocess

from designer_version import VERSION

ROOT = Path(__file__).resolve().parent.parent
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--library", type=Path, required=True)
parser.add_argument("--target-java-home", type=Path, required=True)
args = parser.parse_args()
library = args.library.resolve()
example = library / "fx-example"
java = args.target_java_home.resolve()
env = dict(os.environ, JAVA_HOME=str(java))


def run(command, timeout, cwd=ROOT):
    return subprocess.run(list(map(str, command)), env=env, cwd=cwd, check=True, timeout=timeout)


run([library / "mvnw", "-B", "-ntp", "-f", example / "pom.xml", "-Pdesigner-preview",
     "test-compile", "org.apache.maven.plugins:maven-dependency-plugin:3.6.1:build-classpath",
     "-DincludeScope=test", "-Dmdep.outputFile=target/adapter-preview-runtime.txt"], 180, cwd=library)
target = example / "target"
tools = [ROOT / f"designer-{module}/target/designer-{module}-{VERSION}.jar"
         for module in ("target-tools", "contracts", "preview-api")]
classpath = os.pathsep.join([str(target / "test-classes"), str(target / "classes"),
                            *map(str, tools), (target / "adapter-preview-runtime.txt").read_text().strip()])
for mode in ("application", "desk", "row", "raw-context"):
    run([java / "bin/java", "--enable-native-access=ALL-UNNAMED", "-cp", classpath,
         ROOT / "integration-tests/fx-example/NeitzelAdapterPreviewCheck.java", mode], 45)
