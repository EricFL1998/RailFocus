import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import Mock

from scripts.publish_update import build_manifest, publish


class UpdatePublicationTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.apk = Path(folder.name) / "RailFocus-3.3.apk"
        self.apk.write_bytes(b"apk")
        self.release = {
            "tag_name": "3.3", "draft": False, "prerelease": False,
            "body": "改进沿途天气", "assets": [{"name": self.apk.name, "size": 3}],
        }
        self.badging = "package: name='com.railfocus.focus' versionCode='18' versionName='3.3'"

    def test_upload_order_and_manifest(self):
        data = build_manifest(self.release, self.apk, self.badging)
        self.assertEqual("3.3", data["version"])
        self.assertEqual(18, data["versionCode"])
        self.assertEqual(3, data["fileSize"])
        self.assertEqual(64, len(data["sha256"]))
        self.assertEqual("https://dl.railfocus.cn/RailFocus-3.3.apk", data["downloadUrl"])
        client = Mock()
        publish(client, "bucket", self.apk, json.dumps(data).encode())
        apk, manifest = client.put_object.call_args_list
        self.assertEqual(self.apk.name, apk.kwargs["Key"])
        self.assertEqual("latest.json", manifest.kwargs["Key"])
        self.assertIn("max-age=60", manifest.kwargs["CacheControl"])
        self.assertEqual(data, json.loads(manifest.kwargs["Body"]))

    def test_failed_apk_does_not_replace_manifest(self):
        client = Mock()
        client.put_object.side_effect = OSError("offline")
        with self.assertRaises(OSError):
            publish(client, "bucket", self.apk, b"{}")
        self.assertEqual(1, client.put_object.call_count)
        self.assertEqual(self.apk.name, client.put_object.call_args.kwargs["Key"])

    def test_mismatched_and_debug_builds_are_rejected(self):
        for badging in (self.badging.replace("3.3", "3.2"), self.badging.replace("railfocus", "other"),
                        self.badging + "\napplication-debuggable"):
            with self.assertRaises(ValueError):
                build_manifest(self.release, self.apk, badging)
        self.release["assets"][0]["digest"] = "sha256:wrong"
        with self.assertRaises(ValueError):
            build_manifest(self.release, self.apk, self.badging)

    def test_only_stable_numeric_releases(self):
        for change in ({"draft": True}, {"prerelease": True}, {"tag_name": "3..3"}):
            with self.assertRaises(ValueError):
                build_manifest(self.release | change, self.apk, self.badging)
