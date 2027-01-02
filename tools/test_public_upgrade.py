"""Test the public update proof with synthetic metadata, UI and shell responses only."""
from contextlib import redirect_stdout
import hashlib
import io
import os
from pathlib import Path
from subprocess import CompletedProcess
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import call, patch

import check_public_upgrade as ui
import public_apks as apks
from release import PACKAGE, REPOSITORY

SHA = "c" * 40
DIGEST = hashlib.sha256(b"test").hexdigest()
HOST = {"CI": "true", "GITHUB_ACTIONS": "true", "RUNNER_OS": "Linux",
        "RUNNER_ENVIRONMENT": "github-hosted", "ANDROID_SERIAL": ui.SERIAL,
        "GITHUB_REPOSITORY": REPOSITORY}
PACKAGES = "\n".join(f"package:android.test{i}" for i in range(21))
LOCATION = f"/data/app/~~R9g-X_A==/{PACKAGE}-KH3a_c==/base.apk"


def release(code=20):
    tag = f"v0.10.{code - 11}"
    url = f"https://github.com/{REPOSITORY}/releases/download/{tag}/FlowGym.apk"
    return {"tag_name": tag, "draft": False, "prerelease": False, "target_commitish": SHA,
            "assets": [{"name": "FlowGym.apk", "state": "uploaded", "size": 4,
                        "digest": "sha256:" + DIGEST, "browser_download_url": url}]}


def node(key="button1", package=ui.INSTALLER, text="Update"):
    return {"package": package, "resource-id": "android:id/" + key, "text": text,
            "enabled": "true", "clickable": "true", "bounds": "[32,350][200,410]"}


class PublicDownloads(unittest.TestCase):
    def test_rejects_ambiguous_unstable_or_incompatible_editions(self):
        current = release()
        for override in [dict(tag_name="v0.10.09"), dict(prerelease=True), dict(draft=True),
                         dict(assets=[]), dict(assets=current["assets"] * 2), release(18)]:
            with self.subTest(override=override), self.assertRaises(ValueError):
                apks.apk_info(current | override)

    def test_rejects_unexpected_attachments(self):
        for field, value in [("state", "new"), ("size", 0), ("size", True), ("size", 52428801),
                             ("browser_download_url", "https://github.com/other/FlowGym.apk"),
                             ("name", "Flowgym.apk"), ("digest", "sha256:abc")]:
            candidate = release()
            candidate["assets"][0][field] = value
            with self.subTest(field=field, value=value), self.assertRaises(ValueError):
                apks.apk_info(candidate)

    def test_requires_upgrade_and_exact_main_publication_before_download(self):
        with TemporaryDirectory() as temp, patch.object(apks, "download") as download:
            for old, new, commit, digest in [(20, 21, SHA, DIGEST), (19, 19, SHA, DIGEST),
                                              (19, 20, "a" * 40, DIGEST), (19, 20, SHA, None),
                                              (19, 20, SHA, "a" * 64)]:
                with patch.object(apks, "metadata", side_effect=[release(old), release(new)]), \
                        self.assertRaises(ValueError):
                    apks.prepare(Path(temp) / "test", commit, digest)
            download.assert_not_called()

    def test_both_official_versions_are_checked_before_announcing_target(self):
        with TemporaryDirectory() as temp, patch.object(apks, "metadata", side_effect=[release(19), release()]), \
                patch.object(apks.subprocess, "run") as command, patch.object(apks, "verify") as verify:
            directory = Path(temp) / "test"
            command.side_effect = lambda args, check: Path(args[-2]).write_bytes(b"test")
            verify.return_value = DIGEST
            apks.prepare(directory, SHA, DIGEST)
            self.assertEqual([call(directory / "base.apk", 19, "0.10.8"),
                              call(directory / "current.apk", 20, "0.10.9")], verify.call_args_list)
            self.assertEqual("20", (directory / "code").read_text(encoding="ascii"))

    def test_digest_size_and_signing_failures_stop_preparation(self):
        with TemporaryDirectory() as temp, patch.object(apks.subprocess, "run"), \
                patch.object(apks, "verify") as verify:
            target = Path(temp) / "file"
            for content, result, error in [(b"truncated", DIGEST, None), (b"test", "b" * 64, None),
                                            (b"test", DIGEST, ValueError("signer"))]:
                target.write_bytes(content)
                verify.return_value, verify.side_effect = result, error
                with self.assertRaises(ValueError):
                    apks.download(apks.apk_info(release()), target)


class HostedEmulator(unittest.TestCase):
    def test_no_adb_on_local_runner_or_with_external_transport(self):
        with patch.object(ui, "adb") as adb, patch.object(ui.sys, "platform", "linux"):
            for env in [{}, HOST | {"ANDROID_SERIAL": "device"}, HOST | {"ADB_SERVER_SOCKET": "tcp:host"},
                        HOST | {"RUNNER_ENVIRONMENT": "self-hosted"}, HOST | {"GITHUB_REPOSITORY": "x/y"}]:
                with patch.dict(os.environ, env, clear=True), self.assertRaises(SystemExit):
                    ui.ready()
            adb.assert_not_called()

    @patch.dict(os.environ, HOST, clear=True)
    @patch.object(ui.sys, "platform", "linux")
    def test_only_a_clean_booted_virtual_device_is_allowed(self):
        for outputs in [["device", "0"], ["device", "1", "0"], ["device", "1", "1", "3"],
                        ["device", "1", "1", "0", ""],
                        ["device", "1", "1", "0", PACKAGES + "\npackage:" + PACKAGE]]:
            with patch.object(ui, "adb", side_effect=outputs), self.assertRaises(SystemExit):
                ui.ready()
        with patch.object(ui, "adb", side_effect=["device", "1", "1", "0", PACKAGES]):
            ui.ready()

    def test_installed_bytes_must_match_the_exact_public_package_and_version(self):
        with TemporaryDirectory() as temp, patch.object(ui, "version", return_value=20):
            apk = Path(temp) / "file"
            apk.write_bytes(b"test")
            with patch.object(ui, "shell", side_effect=["package:" + LOCATION, DIGEST + "  " + LOCATION]):
                ui.check_installed(apk, 20)
            for path, version, digest in [(LOCATION, 19, DIGEST), (LOCATION, 20, "d" * 64),
                                         (LOCATION.replace(PACKAGE, PACKAGE + ".debug"), 20, DIGEST),
                                         (LOCATION.replace("~~R9g-X_A==", ".."), 20, DIGEST)]:
                with patch.object(ui, "shell", side_effect=["package:" + path, digest + "  " + path]), \
                        self.assertRaises(SystemExit):
                    ui.check_installed(apk, version)

    def test_ui_checks_package_unique_target_and_nonempty_bounds(self):
        button = node("update_install", PACKAGE)
        self.assertIsNone(ui.find([node("update_install")], "update_install"))
        self.assertIsNone(ui.find([button | {"enabled": "false"}], "update_install"))
        with self.assertRaises(SystemExit):
            ui.find([button, button], "update_install")
        with patch.object(ui, "shell") as shell:
            for invalid in [{"clickable": "false"}, {"bounds": "[22,32][22,50]"}, {"bounds": "invalid"}]:
                with self.assertRaises(SystemExit):
                    ui.tap(button | invalid)
            shell.assert_not_called()
            ui.tap(button)
            shell.assert_called_once_with("input", "tap", "116", "380")

    @patch.object(ui.time, "sleep")
    def test_confirmation_requires_the_installer_exact_title_and_action(self, _sleep):
        title = node("title", text="FlowGym")
        with patch.object(ui, "tap") as tap:
            for prompt in [[node(), node("title", text="Wrong app")], [node(text="Install"), title],
                           [node(), node("title", PACKAGE, "FlowGym")], [node(package=PACKAGE), title]]:
                with patch.object(ui, "version", side_effect=[19, 20]), \
                        patch.object(ui, "screen", return_value=prompt), self.assertRaises(SystemExit):
                    ui.await_install(20)
            tap.assert_not_called()
            with patch.object(ui, "version", side_effect=[19, 19, 20]), \
                    patch.object(ui, "screen", return_value=[title, node()]):
                ui.await_install(20)
            tap.assert_called_once_with(node())

    @patch.dict(os.environ, {"ANDROID_HOME": "/test/sdk"})
    @patch.object(ui.subprocess, "run")
    def test_scheduler_query_is_scoped_and_only_accepts_known_api_35_responses(self, run):
        query = [Path("/test/sdk/platform-tools/adb"), "-s", "emulator-5556", "shell", "cmd",
                 "jobscheduler", "get-job-state", "-u", "0", PACKAGE, "18271"]
        missing = b"unknown(u0a123/jid18271)\n"
        error = f"Could not find job 18271 in package {PACKAGE} / user 0\n".encode()
        run.return_value = CompletedProcess([], 23, missing, error)
        self.assertFalse(ui.scheduled())
        run.assert_called_once_with(query, capture_output=True, timeout=45)
        with self.assertRaises(SystemExit):
            ui.adb("get-state")  # the special case must stay local to this read-only query
        for status in (b"waiting\n", b"pending ready\n", b"active\n"):
            run.return_value = CompletedProcess([], 0, status, b"")
            self.assertTrue(ui.scheduled())
        for code, out, err in [(0, b"", b""), (0, missing, error), (1, missing, error),
                               (1, b"", b"device offline"), (0, b"no-component\n", b""),
                               (23, b"unknown(package)\n", error), (23, b"unknown(u0a123/jid2)\n", error),
                               (23, b"unknown(u1a123/jid18271)\n", error), (23, missing, b"wrong package"),
                               (24, b"unknown(package)\n", b"Package not found")]:
            with self.subTest(code=code, out=out), self.assertRaises(SystemExit):
                run.return_value = CompletedProcess([], code, out, err)
                ui.scheduled()

    def exercise_consent(self, states, title=None, cancel="Cancelar", allow="Ativar"):
        events = []
        dialog = title or node("title", PACKAGE, "Ativar atualizações automáticas?")
        schedule = iter(states)

        def control(key, checked=None, **kwargs):
            text = {"button2": cancel, "button1": allow}.get(key, "")
            events.append((key, checked))
            return node(key, PACKAGE, text)

        def scheduled():
            present = next(schedule)
            events.append(("job", present))
            return present

        with patch.object(ui, "screen", return_value=[dialog]), patch.object(ui, "tap") as tap, \
                patch.object(ui, "wait_for", side_effect=control), \
                patch.object(ui, "scheduled", side_effect=scheduled):
            tap.side_effect = lambda n: events.append(("tap", n["resource-id"].split("/")[-1]))
            ui.verify_automatic_consent()
        return events

    def test_job_is_absent_even_while_consent_is_pending_and_removed_after_opt_out(self):
        self.assertEqual([
            ("open_updates", None), ("tap", "open_updates"),
            ("update_automatic", "false"), ("job", False), ("tap", "update_automatic"),
            ("button2", None), ("job", False), ("tap", "button2"),
            ("update_automatic", "false"), ("job", False), ("tap", "update_automatic"),
            ("button1", None), ("job", False), ("tap", "button1"),
            ("update_automatic", "true"), ("job", True), ("tap", "update_automatic"),
            ("update_automatic", "false"), ("job", False)],
            self.exercise_consent([False, False, False, False, True, False]))

    def test_neither_the_switch_alone_nor_an_unrelated_prompt_is_evidence_of_consent(self):
        valid = [False, False, False, False, True, False]
        for i in range(len(valid)):
            wrong = valid.copy()
            wrong[i] = not wrong[i]
            with self.subTest(job_step=i), self.assertRaises(SystemExit):
                self.exercise_consent(wrong)
        for override in [dict(title=node("title", PACKAGE, "Outra confirmação")),
                         dict(title=node("title", ui.INSTALLER, "Ativar atualizações automáticas?")),
                         dict(cancel="Permitir"), dict(allow="Sim")]:
            with self.subTest(override=override), self.assertRaises(SystemExit):
                self.exercise_consent(valid, **override)

    @patch.object(ui, "verify_automatic_consent")
    def test_cancel_preserves_the_old_install_and_both_settings_survive_the_real_handoff(self, consent):
        with TemporaryDirectory() as temp, patch.object(ui, "ready"), patch.object(ui, "settings"), \
                patch.object(ui, "adb", return_value="Success") as adb, patch.object(ui, "shell") as shell, \
                patch.object(ui, "tap") as tap, patch.object(ui, "wait_for") as wait, \
                patch.object(ui, "check_installed") as installed, patch.object(ui, "await_install") as confirm, \
                patch.object(ui, "screen", return_value=[node("title", PACKAGE, "Permitir a instalação pelo FlowGym?")]):
            old, new = Path(temp) / "old", Path(temp) / "new"
            old.touch()
            new.touch()
            events = []

            def control(key, *args, **kwargs):
                text = {"button2": "Cancelar", "update_status": "Nova versão (20)"}.get(key, "")
                return node(key, PACKAGE, text)

            wait.side_effect = control
            tap.side_effect = lambda n: events.append(n["resource-id"].split("/")[-1])
            shell.side_effect = lambda *args: events.append("allow")
            installed.side_effect = lambda path, version: events.append(version)
            confirm.side_effect = lambda code: events.append("confirm")
            consent.side_effect = lambda: events.append("consent")
            ui.upgrade(old, new, 19, 20)
            consent.assert_called_once_with()
            adb.assert_called_once_with("install", "--user", "0", str(old.resolve()))
            shell.assert_called_once_with("appops", "set", "--user", "0", PACKAGE,
                                          "REQUEST_INSTALL_PACKAGES", "allow")
            self.assertEqual([19, "theme_dark", "unit_lb", "open_updates", "update_check", "update_install",
                              "button2", 19, "allow", "update_install", "confirm", 20, "consent"], events)
            self.assertEqual([call("theme_dark", "true"), call("unit_lb", "true", scroll=True)],
                             wait.call_args_list[-2:])
            self.assertEqual([call(old, 19), call(old, 19), call(new, 20)], installed.call_args_list)

    def test_manual_update_cannot_pass_without_android_confirmation(self):
        with patch.object(ui, "version", return_value=20), self.assertRaises(SystemExit):
            ui.await_install(20)


if __name__ == "__main__":
    # Keep the mocked success messages out of CI. Only the hosted job proves a public update.
    with redirect_stdout(io.StringIO()):
        unittest.main()
