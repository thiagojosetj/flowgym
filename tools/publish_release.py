"""Publish a previously verified main build. Executed only in CI."""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess

from release import REPOSITORY, identity


def gh(*args):
    return subprocess.check_output(["gh", *args, "--repo", REPOSITORY], text=True)


def api(resource):
    return json.loads(subprocess.check_output(
        ["gh", "api", f"repos/{REPOSITORY}/{resource}"], text=True))


def check_tip(sha):
    if sha != os.environ["GITHUB_SHA"] or api("commits/main")["sha"] != sha:
        raise ValueError("This commit is no longer at the tip of main.")


def publish(sha, code, name):
    check_tip(sha)
    tag = "v" + name
    digest = hashlib.sha256(Path("FlowGym.apk").read_bytes()).hexdigest()
    expected = f"{digest}  FlowGym.apk\n"
    if Path("SHA256SUMS.txt").read_text(encoding="utf-8") != expected:
        raise ValueError("The verified APK changed.")
    page = 1
    while True:
        entries = api(f"releases?per_page=100&page={page}")
        for entry in entries:
            if entry["tag_name"] == tag:
                if (not entry["draft"] and not entry["prerelease"] and entry["target_commitish"] == sha
                        and any(a["name"] == "FlowGym.apk" and a.get("digest") == "sha256:" + digest
                                for a in entry["assets"])):
                    print("Release already available.")
                    return
                raise ValueError("A different release already owns this tag.")
            if entry["draft"] or entry["prerelease"] or entry["tag_name"] == "v0.9.1":
                continue
            current = re.fullmatch(r"v0\.10\.(\d+)", entry["tag_name"])
            if not current or int(current[1]) >= code - 11:
                raise ValueError("Refusing to replace a newer or unknown release.")
        if len(entries) < 100:
            break
        page += 1
    download = f"https://github.com/{REPOSITORY}/releases/download/{tag}/FlowGym.apk"
    notes = (f"Android 9 ou posterior · versão {name} ({code})\n\n"
             f"[Baixar FlowGym.apk]({download})\n\n"
             "Abra o APK e escolha **Atualizar**. Mantenha a instalação anterior caso o Android "
             "recuse a atualização. A versão de teste tem armazenamento separado. "
             "Faça um backup local com senha antes de trocar de instalação.\n\n"
             f"Origem na main em [\u0060{sha[:10]}\u0060](https://github.com/{REPOSITORY}/commit/{sha}).\n\n"
             f"SHA-256 do APK \u0060{digest}\u0060")
    check_tip(sha)
    print(gh("release", "create", tag, "FlowGym.apk", "SHA256SUMS.txt", "--target", sha,
             "--latest", "--title", f"FlowGym {name} ({code})", "--notes", notes))


if __name__ == "__main__":
    if (os.environ["GITHUB_REPOSITORY"] != REPOSITORY or os.environ["GITHUB_EVENT_NAME"] != "push"
            or os.environ["GITHUB_REF"] != "refs/heads/main"):
        raise SystemExit("Unexpected workflow context.")
    publish(*identity())
