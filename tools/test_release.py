"""Exercise publishing without contacting GitHub, using signing credentials, or installing."""
import hashlib
import os
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

import publish_release as channels
import release


class ReleaseTests(unittest.TestCase):
    def test_first_parent_history_never_reuses_code_ten(self):
        self.assertEqual((11, "0.10.0"), release.version(["one", release.ANCHOR]))
        self.assertEqual((12, "0.10.1"), release.version(["two", "one", release.ANCHOR]))
        for invalid in [[], ["shallow"], [release.ANCHOR]]:
            with self.assertRaises(ValueError):
                release.version(invalid)

    def test_only_official_identity_and_expected_version(self):
        manifest = f"package: name='{release.PACKAGE}' versionCode='12' versionName='0.10.1' "
        manifest += "".join(f"\nuses-permission: name='{p}'" for p in sorted(release.PERMISSIONS))
        signature = "Number of signers: 1\nV3.0 Signer: certificate SHA-256 digest: " + release.SIGNER
        release.verify_output(manifest, signature, 12, "0.10.1")
        for bad in [manifest.replace("12", "11"), manifest.replace("0.10.1", "0.10.2"),
                    manifest.replace(release.PACKAGE, release.PACKAGE + ".debug"),
                    manifest + "\napplication-debuggable",
                    manifest + "\nuses-permission: name='android.permission.READ_CONTACTS'",
                    manifest.replace("android.permission.INTERNET", "android.permission.READ_SMS"),
                    manifest.rsplit("\n", 1)[0]]:
            with self.assertRaises(ValueError):
                release.verify_output(bad, signature, 12, "0.10.1")
        for wrong in [signature[:-1], signature.replace(release.SIGNER, "a" * 64),
                      signature.replace("signers: 1", "signers: 2"), signature + "\n" + signature]:
            with self.assertRaises(ValueError):
                release.verify_output(manifest, wrong, 12, "0.10.1")


@patch.dict(os.environ, {"GITHUB_SHA": "head"})
class PublicationTests(unittest.TestCase):
    def setUp(self):
        directory = TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.addCleanup(os.chdir, os.getcwd())
        os.chdir(directory.name)
        self.ref = {"ref": "refs/tags/v0.10.1", "object": {"type": "commit", "sha": "head"}}
        self.digest = hashlib.sha256(b"verified").hexdigest()
        Path("FlowGym.apk").write_bytes(b"verified")
        Path("SHA256SUMS.txt").write_text(self.digest + "  FlowGym.apk\n", encoding="utf-8")
        self.api = self.enterContext(patch.object(channels, "api"))
        self.gh = self.enterContext(patch.object(channels, "gh", return_value="published"))

    def test_upload_targets_tested_main_and_tag_not_latest_in_notes(self):
        self.api.side_effect = [{"sha": "head"}, [], {"sha": "head"}, [self.ref], {"sha": "head"}, [self.ref]]
        channels.publish("head", 12, "0.10.1")
        args = self.gh.call_args.args
        self.assertEqual(("release", "create", "v0.10.1", "FlowGym.apk", "SHA256SUMS.txt"), args[:5])
        self.assertEqual("head", args[args.index("--target") + 1])
        self.assertIn("--verify-tag", args)
        self.assertIn("/download/v0.10.1/FlowGym.apk", args[-1])

    def test_head_moving_before_upload_cannot_replace_the_release(self):
        self.api.side_effect = [{"sha": "head"}, [], {"sha": "newer"}]
        with self.assertRaises(ValueError):
            channels.publish("head", 12, "0.10.1")
        self.gh.assert_not_called()

    def test_replaced_apk_cannot_be_published(self):
        self.api.return_value = {"sha": "head"}
        Path("FlowGym.apk").write_bytes(b"changed")
        with self.assertRaises(ValueError):
            channels.publish("head", 12, "0.10.1")
        self.gh.assert_not_called()

    def test_newer_release_on_next_page_still_blocks_downgrade(self):
        entry = {"tag_name": "v0.10.4", "draft": False, "prerelease": False}
        self.api.side_effect = [{"sha": "head"}, [dict(entry, draft=True)] * 100, [entry]]
        with self.assertRaises(ValueError):
            channels.publish("head", 12, "0.10.1")
        self.gh.assert_not_called()

    def test_tag_must_resolve_to_the_exact_verified_commit(self):
        for kind, sha in [("tag", "head"), ("commit", "different")]:
            self.api.return_value = [{"ref": "refs/tags/v0.10.1", "object": {"type": kind, "sha": sha}}]
            with self.assertRaises(ValueError):
                channels.verify_tag("v0.10.1", "head", create=True)
        self.gh.assert_not_called()

    @patch.object(channels.subprocess, "run")
    def test_create_tag_once_and_read_it_back(self, create):
        self.api.side_effect = [[dict(self.ref, ref="refs/tags/v0.10.10")], [self.ref]]
        channels.verify_tag("v0.10.1", "head", create=True)
        create.assert_called_once()
        self.assertIn("sha=head", create.call_args.args[0])

    def test_retry_reuses_only_identical_release(self):
        for digest in (self.digest, "b" * 64):
            entry = {"tag_name": "v0.10.1", "target_commitish": "head", "draft": False,
                     "prerelease": False, "assets": [{"name": "FlowGym.apk", "digest": "sha256:" + digest}]}
            self.api.side_effect = [{"sha": "head"}, [entry], [self.ref]]
            if digest == self.digest:
                channels.publish("head", 12, "0.10.1")
            else:
                with self.assertRaises(ValueError):
                    channels.publish("head", 12, "0.10.1")
            self.gh.assert_not_called()


if __name__ == "__main__":
    unittest.main()
