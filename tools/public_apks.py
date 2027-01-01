"""Prepare two verified public FlowGym APKs, without any signing secrets."""
import argparse
import json
import os
from pathlib import Path
import re
import subprocess
from release import REPOSITORY, verify

# First official build that contains the in-app updater.
BASE_CODE = 19


def metadata(resource):
    return json.loads(subprocess.check_output(
        ["gh", "api", f"repos/{REPOSITORY}/releases/{resource}"], encoding="utf-8",
        timeout=40))


def apk_info(release):
    match = re.fullmatch(r"v0\.10\.(0|[1-9][0-9]{0,9})", release["tag_name"])
    if not match or release["draft"] or release["prerelease"]:
        raise ValueError("Expected a published stable FlowGym release.")
    code = int(match[1]) + 11
    assets = [item for item in release["assets"] if item["name"] == "FlowGym.apk"]
    if len(assets) != 1 or not BASE_CODE <= code <= 2_100_000_000:
        raise ValueError("Expected one updatable APK.")
    asset = assets[0]
    url = f"https://github.com/{REPOSITORY}/releases/download/{match[0]}/FlowGym.apk"
    if (asset["state"] != "uploaded" or type(asset["size"]) is not int
            or not 0 < asset["size"] <= 50 * 1024 * 1024
            or asset["browser_download_url"] != url or not re.fullmatch("sha256:[0-9a-f]{64}", asset["digest"])):
        raise ValueError("Unexpected public release asset.")
    return code, url, asset["digest"][7:], asset["size"]


def download(info, target):
    code, url, digest, size = info
    subprocess.run(["curl", "--fail", "--silent", "--show-error", "--location", "--proto", "=https",
                    "--retry", "2", "--max-time", "90", "--max-filesize", "52428800",
                    "-o", str(target), url], check=True)
    if target.stat().st_size != size or verify(target, code, f"0.10.{code - 11}") != digest:
        raise ValueError("Downloaded APK differs from the signed release.")


def prepare(directory, expected=None, digest=None):
    old = apk_info(metadata("tags/v0.10.8"))
    release = metadata("latest")
    new = apk_info(release)
    if old[0] != BASE_CODE or new[0] <= BASE_CODE:
        raise ValueError("Two compatible releases with increasing versions are required.")
    if expected is not None and (not re.fullmatch("[0-9a-f]{40}", expected)
                                 or release["target_commitish"] != expected or new[2] != digest):
        raise ValueError("The public update must belong to this main build.")
    directory.mkdir(exist_ok=False)
    download(old, directory / "base.apk")
    download(new, directory / "current.apk")
    (directory / "code").write_text(str(new[0]), encoding="ascii")
    print(f"Verified official APKs {old[0]} and {new[0]} before emulator startup.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("directory", type=Path)
    args = parser.parse_args()
    if (os.getenv("GITHUB_REPOSITORY") != REPOSITORY
            or os.getenv("RUNNER_ENVIRONMENT") != "github-hosted"):
        raise SystemExit("Only public releases on the hosted test runner are supported.")
    if os.environ["GITHUB_EVENT_NAME"] == "push":
        prepare(args.directory, os.environ["GITHUB_SHA"], os.environ["PUBLISHED_DIGEST"])
    elif os.environ["GITHUB_EVENT_NAME"] == "pull_request":
        prepare(args.directory)
    else:
        raise SystemExit("Unsupported trigger.")
