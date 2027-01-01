"""Build identity and release checks. Python 3.10+, standard library only."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import subprocess

ANCHOR = "aae1277a214820e9ba06d00b1c4f7a082a25c1d1"  # last main at 0.9.1 (10)
PACKAGE = "io.github.thiagojosetj.flowgym"
SIGNER = "9f15544fca484d8a8666698e8a6e0f8bf82cfe24e822b987627eaf9416117048"
REPOSITORY = "thiagojosetj/flowgym"
PERMISSIONS = {"android.permission." + name for name in (
    "ACCESS_NETWORK_STATE", "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_HEALTH",
    "HIGH_SAMPLING_RATE_SENSORS", "INTERNET", "POST_NOTIFICATIONS", "RECEIVE_BOOT_COMPLETED",
    "REQUEST_INSTALL_PACKAGES", "UPDATE_PACKAGES_WITHOUT_USER_ACTION", "VIBRATE", "WAKE_LOCK"
)} | {PACKAGE + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"}


def version(history):
    # Count only main commits. A merge of a long-lived PR is still one update.
    if ANCHOR not in history:
        raise ValueError("Missing first-parent anchor. Fetch the complete main history.")
    distance = history.index(ANCHOR)
    if not 1 <= distance <= 2_099_999_990:
        raise ValueError("A release must follow the 0.9.1 anchor.")
    return 10 + distance, f"0.10.{distance - 1}"


def identity():
    history = subprocess.check_output(
        ["git", "rev-list", "--first-parent", "HEAD"], text=True, cwd=Path(__file__).resolve().parent).splitlines()
    code, name = version(history)
    return history[0], code, name


def verify_output(badging, signature, code, name):
    expected = f"package: name='{PACKAGE}' versionCode='{code}' versionName='{name}' "
    if not badging.startswith(expected) or "application-debuggable" in badging:
        raise ValueError("Unexpected application, version or debug manifest.")
    permissions = [line for line in badging.splitlines() if line.startswith("uses-permission")]
    if sorted(permissions) != sorted(f"uses-permission: name='{p}'" for p in PERMISSIONS):
        raise ValueError("Unexpected or missing permission in release.")
    # Build tools print either 'Signer #1' or 'V3.0 Signer' depending on their version.
    signers = re.findall(r"certificate SHA-256 digest:\s*([a-fA-F0-9]{64})", signature)
    if "Number of signers: 1" not in signature.splitlines() or signers != [SIGNER]:
        raise ValueError("Unexpected release signing certificate.")


def verify(apk, code, name):
    if not apk.is_file() or apk.is_symlink() or not 0 < apk.stat().st_size <= 50 * 1024 * 1024:
        raise ValueError("Missing or invalid release APK.")
    home = Path(os.environ["ANDROID_HOME"]) / "build-tools"
    build_tools = next((home / version for version in ("37.0.0", "36.0.0")
                        if (home / version / "lib/apksigner.jar").is_file()), None)
    if build_tools is None:
        raise ValueError("Android Build Tools 37 or 36 required.")
    aapt = build_tools / ("aapt2.exe" if os.name == "nt" else "aapt2")
    signature = subprocess.check_output(
        ["java", "-jar", build_tools / "lib/apksigner.jar", "verify", "--verbose",
         "--print-certs", apk], encoding="utf-8")
    badging = subprocess.check_output([aapt, "dump", "badging", apk], encoding="utf-8")
    verify_output(badging, signature, code, name)
    return hashlib.sha256(apk.read_bytes()).hexdigest()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", type=Path)
    parser.add_argument("--github", action="store_true")
    args = parser.parse_args()
    sha, code, name = identity()
    if args.github:
        if sha != os.environ["GITHUB_SHA"]:
            raise SystemExit("Checkout differs from workflow commit.")
        with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as output:
            print(f"code={code}\nname={name}", file=output)
        with open(os.environ["GITHUB_ENV"], "a", encoding="utf-8") as output:
            print(f"FLOWGYM_RELEASE_CODE={code}", file=output)
    if args.apk:
        print(f"{verify(args.apk, code, name)}  FlowGym.apk")
    elif not args.github:
        print(code)
