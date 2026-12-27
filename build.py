"""Build a standalone Q10L test APK or run the JVM tests. No deployment step."""
import argparse
import hashlib
import os
from pathlib import Path
import subprocess
import tempfile
import urllib.request
import zipfile


ROOT = Path(__file__).resolve().parent
BUILD = ROOT / 'build'
SRC = ROOT / 'src/com/tclkey/mapper'
JSON_URL = ('https://repo.maven.apache.org/maven2/com/vaadin/external/google/'
            'android-json/0.0.20131108.vaadin1/android-json-0.0.20131108.vaadin1.jar')
JSON_SHA256 = 'dfb7bae2f404cfe0b72b4d23944698cb716b7665171812a0a4d0f5926c0fac79'


def run(*args):
    subprocess.run([str(arg) for arg in args], cwd=ROOT, check=True)


def jdk(name):
    return Path(os.environ['JAVA_HOME']) / 'bin' / name if 'JAVA_HOME' in os.environ else name


def test_dependency(work):
    # Use the Android JSON implementation on the host, never package it into the APK.
    jar = BUILD / 'android-json.jar'
    if jar.is_file() and hashlib.sha256(jar.read_bytes()).hexdigest() == JSON_SHA256:
        return jar
    candidate = work / jar.name
    with urllib.request.urlopen(JSON_URL, timeout=45) as response:
        candidate.write_bytes(response.read())
    if hashlib.sha256(candidate.read_bytes()).hexdigest() != JSON_SHA256:
        raise ValueError('Invalid test dependency')
    try:
        candidate.replace(jar)
    except OSError:
        # On Windows another build may already be using its verified copy.
        if not jar.is_file() or hashlib.sha256(jar.read_bytes()).hexdigest() != JSON_SHA256:
            raise
    return jar


def tests(work):
    jar = test_dependency(work)
    run(jdk('javac'), '--release', '8', '-encoding', 'UTF-8', '-cp', jar, '-d', work,
        SRC / 'KeySlot.java', SRC / 'KeyConfiguration.java', SRC / 'BackupFile.java',
        SRC / 'BootPolicy.java', SRC / 'WirelessSetting.java',
        *sorted((ROOT / 'tests').glob('*.java')))
    for test in sorted((ROOT / 'tests').glob('*Test.java')):
        run(jdk('java'), '-ea', '-cp', os.pathsep.join(map(str, [work, jar])),
            'com.tclkey.mapper.' + test.stem)


def local_test_key(work):
    key = BUILD / 'test.keystore'
    if not key.exists():
        candidate = work / key.name
        run(jdk('keytool'), '-genkeypair', '-noprompt', '-keystore', candidate,
            '-storepass', 'android', '-keypass', 'android', '-alias', 'androiddebugkey',
            '-dname', 'CN=Android Debug,O=Android,C=US', '-keyalg', 'RSA',
            '-keysize', '2048', '-validity', '3650')
        # Publish a complete key without replacing one created by a concurrent
        # build. POSIX rename would overwrite the winner; Windows rename won't.
        try:
            if os.name == 'nt':
                candidate.rename(key)
            else:
                os.link(candidate, key)
        except FileExistsError:
            if not key.is_file():
                raise
    return key


def apk(work, unsigned):
    home = os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT')
    if not home:
        raise SystemExit('Set ANDROID_HOME to your Android SDK directory')
    sdk = Path(home).resolve()
    tools = sdk / 'build-tools/34.0.0'
    android = sdk / 'platforms/android-34/android.jar'
    classes = work / 'classes'
    classes.mkdir()
    run(jdk('javac'), '--release', '8', '-encoding', 'UTF-8', '-classpath', android,
        '-d', classes, *sorted(SRC.glob('*.java')))
    run(jdk('jar'), 'cf', work / 'classes.jar', '-C', classes, '.')
    run(jdk('java'), '-cp', tools / 'lib/d8.jar', 'com.android.tools.r8.D8',
        '--min-api', '26', '--lib', android, '--output', work, work / 'classes.jar')
    run(tools / 'aapt2', 'compile', '--dir', 'res', '-o', work / 'res.zip')
    raw = work / 'base.apk'
    run(tools / 'aapt2', 'link', '-I', android, '--manifest', 'AndroidManifest.xml',
        '-o', raw, work / 'res.zip')
    with zipfile.ZipFile(raw, 'a', compression=zipfile.ZIP_DEFLATED) as archive:
        archive.write(work / 'classes.dex', 'classes.dex')
    aligned = work / 'aligned.apk'
    run(tools / 'zipalign', '-f', '4', raw, aligned)
    if unsigned:
        dest = BUILD / 'tcl-key-mapper-unsigned.apk'
        aligned.replace(dest)
    else:
        key = local_test_key(work)
        signer = [jdk('java'), '-jar', tools / 'lib/apksigner.jar']
        signed = work / 'signed.apk'
        run(*signer, 'sign', '--ks', key, '--ks-pass', 'pass:android',
            '--out', signed, aligned)
        run(*signer, 'verify', '--verbose', signed)
        dest = BUILD / 'tcl-key-mapper-test.apk'
        signed.replace(dest)
    print(dest, dest.stat().st_size, 'bytes')


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('action', choices=['test', 'apk', 'unsigned'])
    action = parser.parse_args().action
    BUILD.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=BUILD) as tmp:
        if action == 'test':
            tests(Path(tmp))
        else:
            apk(Path(tmp), action == 'unsigned')
