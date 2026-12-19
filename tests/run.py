"""Run the Android 11 regression suite without a device or a signing key."""
import hashlib
import os
import shutil
from pathlib import Path
import subprocess
import tempfile
from urllib.request import urlopen
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
CACHE = Path(os.getenv("FIXOW_TEST_CACHE", Path.home() / ".cache/fixow-tests"))
ANDROID = Path(os.environ["ANDROID_JAR"]).resolve()
AAPT = Path(os.environ["BUILD_TOOLS"]).resolve() / ("aapt2.exe" if os.name == "nt" else "aapt2")


for script in (ROOT / "assets").glob("*.sh"):
    if b"\r" in script.read_bytes():
        raise ValueError("Android shell assets require LF line endings: " + str(script))


def dependencies(lib):
    CACHE.mkdir(parents=True, exist_ok=True)
    for line in (ROOT / "tests/deps.sha256").read_text().splitlines():
        checksum, url = line.split()
        path = CACHE / url.rsplit("/", 1)[1]
        if not path.exists():
            print("Downloading", path.name, flush=True)
            with urlopen(url, timeout=90) as source:
                data = source.read()
            if hashlib.sha256(data).hexdigest() != checksum:
                raise ValueError("Checksum mismatch: " + path.name)
            path.write_bytes(data)
        elif hashlib.sha256(path.read_bytes()).hexdigest() != checksum:
            raise ValueError("Checksum mismatch: " + str(path))
        if path.suffix == ".aar":
            with ZipFile(path) as aar:
                (lib / (path.stem + ".jar")).write_bytes(aar.read("classes.jar"))
        else:
            shutil.copyfile(path, lib / path.name)


def run(*args):
    subprocess.run(args, cwd=ROOT, check=True)


with tempfile.TemporaryDirectory() as tmp:
    work = Path(tmp)
    lib, classes = work / "lib", work / "classes"
    lib.mkdir()
    classes.mkdir()
    dependencies(lib)
    run(AAPT, "compile", "--dir", "res", "-o", work / "res.zip")
    run(AAPT, "link", "-o", work / "base.apk", "--manifest", "AndroidManifest.xml",
        "-I", ANDROID, "--java", work, "-A", "assets", work / "res.zip")
    run("javac", "-encoding", "UTF-8", "--release", "11", "-classpath", ANDROID, "-sourcepath", "stubs",
        "-d", classes, *sorted(ROOT.glob("src/cn/classfruit/fixow/*.java")),
        work / "cn/classfruit/fixow/R.java")
    cp = os.pathsep.join((str(classes), str(lib / "*")))
    run("javac", "-encoding", "UTF-8", "--release", "11", "-cp", str(ANDROID) + os.pathsep + cp,
        "-d", classes, *sorted(ROOT.glob("tests/*Test.java")))
    # Give Robolectric the same compiled layout, strings and drawable IDs as the app.
    props = classes / "com/android/tools/test_config.properties"
    props.parent.mkdir(parents=True, exist_ok=True)
    props.write_text(f"android_merged_manifest={ROOT.as_posix()}/AndroidManifest.xml\n"
                     f"android_merged_resources={ROOT.as_posix()}/res\n"
                     f"android_merged_assets={ROOT.as_posix()}/assets\n"
                     f"android_resource_apk={work.as_posix()}/base.apk\n"
                     "android_custom_package=cn.classfruit.fixow\n")
    for model in ("OWW221", "OWW211", "OWW212"):
        print("Android 11 / " + model, flush=True)
        run("java", "-Dfixow.test.model=" + model, "-Drobolectric.usePreinstrumentedJars=false",
            "-Drobolectric.offline=true", "-Drobolectric.dependency.dir=" + str(lib),
            "-cp", cp, "org.junit.runner.JUnitCore",
            "cn.classfruit.fixow.FixOwTest", "cn.classfruit.fixow.AppListPermissionTest",
            "cn.classfruit.fixow.WatchUiTest")
