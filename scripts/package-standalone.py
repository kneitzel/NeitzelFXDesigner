#!/usr/bin/env python3
"""Build and inventory a macOS app image and archive for qualification."""
import argparse
import hashlib
import json
import os
import platform
import plistlib
import subprocess
import sys
from pathlib import Path
from xml.etree import ElementTree

ROOT = Path(__file__).resolve().parent.parent
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--java-home', type=Path, required=True)
parser.add_argument('--destination', type=Path, default=ROOT / 'target/distribution')
args = parser.parse_args()
if platform.system() != 'Darwin':
    parser.error('This packaging slice qualifies macOS only')

java = args.java_home.resolve()
destination = args.destination.resolve()
app = destination / 'NeitzelFXDesigner.app'
manifest = destination / 'package-manifest.json'
archive = destination / 'NeitzelFXDesigner-macos.zip'
for output in (app, manifest, archive):
    if output.exists() or output.is_symlink():
        parser.error(f'Refusing to replace existing output: {output}')

env = dict(os.environ, JAVA_HOME=str(java))

def run(command):
    subprocess.run(command, cwd=ROOT, env=env, check=True)

run([java / 'bin/java', '-version'])
run([sys.executable, ROOT / 'scripts/check-neitzellib-artifact.py', '--resolve'])
run([ROOT / 'mvnw', '-B', '-ntp', '-pl', 'designer-standalone', '-am', 'install', '-Djpackage.skip=false'])
built_app = ROOT / 'designer-standalone/target/app' / app.name
destination.mkdir(parents=True, exist_ok=True)
run(['/usr/bin/ditto', built_app, app])

inventory = {str(file.relative_to(app)): hashlib.sha256(file.read_bytes()).hexdigest()
             for file in sorted(app.rglob('*')) if file.is_file()}
pom = ElementTree.parse(ROOT / 'pom.xml')
with (app / 'Contents/Info.plist').open('rb') as plist:
    bundle = plistlib.load(plist)
manifest.write_text(json.dumps({
    'platform': platform.platform(),
    'architecture': platform.machine(),
    'applicationVersion': pom.findtext('{http://maven.apache.org/POM/4.0.0}version'),
    'bundleVersion': bundle['CFBundleShortVersionString'],
    'source': subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip(),
    'workingTreeDirty': bool(subprocess.check_output(['git', 'status', '--porcelain'], cwd=ROOT, text=True).strip()),
    'javaRelease': (java / 'release').read_text(),
    'files': inventory,
}, indent=2) + '\n')
run(['/usr/bin/ditto', '-c', '-k', '--sequesterRsrc', '--keepParent', app, archive])
print(app)
