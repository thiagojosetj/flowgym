"""Build the single-use test probe using only the Android SDK and a temporary test key."""
import os
from pathlib import Path
import secrets
import subprocess
import sys
from tempfile import TemporaryDirectory
from zipfile import ZIP_STORED, ZipFile


def build(destination):
    sdk = Path(os.environ["ANDROID_HOME"])
    tools = sdk / "build-tools/37.0.0"
    platform = sdk / "platforms/android-37.0/android.jar"
    sources = Path(__file__).resolve().parent
    aapt = tools / ("aapt2.exe" if os.name == "nt" else "aapt2")
    signer = tools / "lib/apksigner.jar"
    align = tools / ("zipalign.exe" if os.name == "nt" else "zipalign")
    with TemporaryDirectory() as temp:
        work = Path(temp)
        classes = work / "classes"
        classes.mkdir()

        def run(*cmd, env=None):
            subprocess.run(cmd, cwd=work, check=True, timeout=90, env=env)

        run("javac", "--release", "17", "-encoding", "UTF-8", "-classpath", platform,
            "-d", classes, sources / "WorkoutProbe.java")
        run("java", "-cp", tools / "lib/d8.jar", "com.android.tools.r8.D8", "--min-api", "35",
            "--lib", platform, "--output", work, *classes.rglob("*.class"))
        run(aapt, "link", "-I", platform, "--manifest", sources / "AndroidManifest.xml", "-o", "test.apk")
        with ZipFile(work / "test.apk", "a", ZIP_STORED) as apk:
            apk.write(work / "classes.dex", "classes.dex")

        run(align, "4", "test.apk", "aligned.apk")

        # No release key, debug profile or GitHub token is needed in this job.
        env = dict(os.environ, PROBE_PASSWORD=secrets.token_hex(24))
        run("keytool", "-genkeypair", "-alias", "probe", "-keystore", "test.p12", "-storetype", "PKCS12",
            "-keyalg", "RSA", "-keysize", "2048", "-validity", "1", "-dname", "CN=Disposable Test",
            "-storepass:env", "PROBE_PASSWORD", env=env)
        run("java", "-jar", signer, "sign", "--ks", "test.p12", "--ks-pass", "env:PROBE_PASSWORD",
            "--out", "signed.apk", "aligned.apk", env=env)
        run("java", "-jar", signer, "verify", "signed.apk")
        with destination.open("xb") as output:
            output.write((work / "signed.apk").read_bytes())


if __name__ == "__main__":
    build(Path(sys.argv[1]))
