#!/usr/bin/env python3
"""Qualify the actual relocated macOS app launcher using an external Java test agent."""
import argparse,hashlib,json,os,shlex,subprocess,sys,tempfile,time,zipfile
from pathlib import Path
from native_crashes import NativeCrashGuard
from designer_version import VERSION

ROOT=Path(__file__).resolve().parent.parent
p=argparse.ArgumentParser(description=__doc__)
p.add_argument('--app',type=Path,required=True)
p.add_argument('--java-home',type=Path,required=True,help='Compiler for the external test agent only')
p.add_argument('--target-java-home',type=Path,required=True)
modes=('classpath','modulepath','invalid-configuration','missing-runtime','missing-tool')
p.add_argument('--mode',choices=('all',*modes),default='all')
p.add_argument('--timeout',type=int,default=300,help='Time in seconds for each installed app window')
a=p.parse_args()
if a.timeout < 1:
    p.error('--timeout must be positive')
manifest=json.loads((a.app.parent/'package-manifest.json').read_text())
for name,digest in manifest['files'].items():
    assert hashlib.sha256((a.app/name).read_bytes()).hexdigest()==digest, name
assert list((a.app/'Contents/runtime').rglob('legal')), 'Runtime legal notices missing'
evidence=Path(tempfile.mkdtemp(prefix='designer-package-check-')).resolve()
print('Evidence: '+str(evidence),flush=True)
app=evidence/'relocated application with spaces'/'NeitzelFXDesigner.app'
app.parent.mkdir()
subprocess.run(['/usr/bin/ditto','-x','-k',a.app.parent/'NeitzelFXDesigner-macos.zip',app.parent],check=True)
for name,digest in manifest['files'].items():
    assert hashlib.sha256((app/name).read_bytes()).hexdigest()==digest, 'Archive differs: '+name
launcher=app/'Contents/MacOS/NeitzelFXDesigner'
env=dict(os.environ,JAVA_HOME='/does/not/exist',PATH='/usr/bin:/bin')
for name in ('JAVA_TOOL_OPTIONS','JDK_JAVA_OPTIONS','_JAVA_OPTIONS','CLASSPATH'):env.pop(name,None)
version=subprocess.run([launcher,'--version'],env=env,text=True,capture_output=True,check=True)
assert str(app) in version.stdout,version
assert f'Neitzel FX Designer {VERSION};' in version.stdout, version
help_text=subprocess.check_output([launcher,'--help'],env=env,text=True)
for option in ('configuration','settings','context','maven','launch','help','version'):
    assert f'--{option}' in help_text, option
invalid=subprocess.run([launcher,'--unknown'],env=env,text=True,capture_output=True)
assert invalid.returncode==2 and 'Unknown' in invalid.stderr,invalid
(evidence/'cli.txt').write_text(version.stdout+help_text+invalid.stderr)
jars=list((app/'Contents/app').glob('*.jar'))
checks=ROOT/f"designer-kit-ui/target/designer-kit-ui-{VERSION}-tests.jar"
classes=evidence/'agent-classes';classes.mkdir()
subprocess.run([a.java_home/'bin/javac','-cp',os.pathsep.join(map(str,[*jars,checks])), '-d',classes,
                ROOT/'integration-tests/standalone/PackageProbe.java',
                ROOT/'designer-standalone/src/test/java/de/neitzel/fxdesigner/standalone/TextSelectionChecks.java'],check=True)
agent=evidence/'probe.jar'
with zipfile.ZipFile(agent,'w') as out:
    out.writestr('META-INF/MANIFEST.MF','Manifest-Version: 1.0\nPremain-Class: qualification.PackageProbe\n\n')
    for file in classes.rglob('*.class'):out.write(file,str(file.relative_to(classes)))
    with zipfile.ZipFile(checks) as source:
        for name in source.namelist():
            if name.endswith('.class'):out.writestr(name,source.read(name))
launcher_config=app/'Contents/app/NeitzelFXDesigner.cfg'
base_config=launcher_config.read_text()
crashes=NativeCrashGuard(ROOT)
for mode in (modes if a.mode=='all' else (a.mode,)):
    output=evidence/mode;output.mkdir()
    fixture=output/'project'
    subprocess.run([sys.executable,ROOT/'scripts/prepare-fixture-host.py','--destination',fixture,
                    '--target-java-home',a.target_java_home,'--mode','modulepath' if mode=='modulepath' else 'classpath'],check=True)
    document=fixture/'app/src/main/resources/fixture/components/Person.fxml'
    if mode=='missing-runtime':
        settings=fixture/'.neitzel-fx-designer/runtimes.json'
        values=json.loads(settings.read_text());values['runtimes']['java25']['build']='/missing/build-jdk'
        settings.write_text(json.dumps(values))
    # Only target runtime settings and Maven come from the project; worker tools come from the app.
    config=fixture/'neitzel-fx-designer.json'
    if mode=='invalid-configuration':config.write_text('{"schemaVersion":"999"}')
    maven=output/'external Maven'
    maven_log=output/'maven-runtime.txt'
    maven.write_text('#!/bin/sh\nset -eu\n'
                     + 'printf "%s\\n" "$JAVA_HOME" ' + shlex.quote(str(ROOT/'mvnw')) + ' >> '
                     + shlex.quote(str(maven_log)) + '\n'
                     + 'exec ' + shlex.quote(str(ROOT/'mvnw')) + ' "$@"\n')
    maven.chmod(0o755)
    args=[launcher,'--configuration',config,'--settings',fixture/'.neitzel-fx-designer/runtimes.json',
          '--context','fixture','--maven',maven,document]
    # Instrument only the packaged host. Environment-wide JVM options would also
    # inject the agent into Maven and target JVMs, violating the test boundary.
    options=[f'-javaagent:{agent}',f'-Dpackage.evidence={output}',f'-Dpackage.document={document}',
             f'-Dpackage.tools={app / "Contents/tools"}',f'-Dpackage.targetJdk={a.target_java_home.resolve()}',
             f'-Djavafx.cachedir={output / "native-cache"}']
    if mode=='invalid-configuration':options.append('-Dpackage.sourceOnly=true')
    if mode=='missing-runtime':options.append('-Dpackage.missingRuntime=true')
    if mode=='missing-tool':
        missing=app/'Contents/tools'/f'designer-preview-api-{VERSION}.jar'
        # Keep the JAR count unchanged with a real, unrelated archive.
        missing.unlink()
        (missing.parent/'unrelated.jar').write_bytes((app/'Contents/app'/'launcher.jar').read_bytes())
        options.extend(('-Dpackage.sourceOnly=true',f'-Dpackage.missingTool={missing}'))
    launcher_config.write_text(base_config+'\n'+''.join('java-options='+v+'\n' for v in options))
    with (output/'launcher.log').open('w') as log:
        process=subprocess.Popen(list(map(str,args)),env=env,cwd=output,stdout=log,stderr=subprocess.STDOUT)
        try:code=process.wait(timeout=a.timeout)
        except subprocess.TimeoutExpired:
            process.terminate();process.wait(timeout=15);raise
    assert code==0 and (output/'SUCCESS.txt').exists(), (output,(output/'launcher.log').read_text()[-6000:])
    if mode in ('classpath','modulepath'):
        assert maven_log.read_text().splitlines()[:2]==[str(a.target_java_home.resolve()),str(ROOT/'mvnw')]
        assert (output/'target-worker.txt').is_file(), 'External worker identity was not recorded'
    else:
        assert not maven_log.exists(), 'A setup failure started Maven'
    for pid in (output/'workers.txt').read_text().splitlines():
        until=time.monotonic()+10
        while time.monotonic()<until:
            try:os.kill(int(pid),0)
            except ProcessLookupError:break
            time.sleep(.1)
        else:raise AssertionError('Worker survived packaged host: '+pid)
    expected={}
    for jar in jars:
        with zipfile.ZipFile(jar) as archive:
            for name in archive.namelist():
                if name.endswith('.dylib'):expected.setdefault(Path(name).name,set()).add(hashlib.sha256(archive.read(name)).hexdigest())
    natives=list((output/'native-cache').rglob('*.dylib'))
    assert any(f.name=='libglass.dylib' for f in natives), 'Packaged JavaFX natives were not extracted'
    for file in natives:assert hashlib.sha256(file.read_bytes()).hexdigest() in expected.get(file.name,set()), file
    crashes.check()
    print('PASS packaged '+mode,flush=True)
print('Evidence: '+str(evidence),flush=True)
