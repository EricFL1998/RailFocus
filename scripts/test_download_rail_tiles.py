"""Offline regression tests for interruption and retry of cached PMTiles ranges."""

import gzip
import hashlib
import json
from pathlib import Path
import tempfile
from types import SimpleNamespace
import unittest
from unittest.mock import MagicMock, patch

from scripts import download_rail_tiles as tiles


class DownloadRailTilesTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.cache = Path(directory.name)
        self.client = MagicMock()
        for override in (patch.object(tiles, "CACHE", self.cache),
                         patch.object(tiles, "LOCAL", SimpleNamespace(client=self.client)),
                         patch.object(tiles.time, "sleep")):
            override.start()
            self.addCleanup(override.stop)
        first, last = gzip.compress(b"one"), gzip.compress(b"two")
        self.raw = first + b"gap" + last
        self.bad = self.raw[:-8] + bytes([self.raw[-8] ^ 1]) + self.raw[-7:]  # last tile CRC
        self.end = 100 + len(self.raw)
        self.item = [100, self.end, [[100, len(first), []], [self.end - len(last), len(last), []]]]
        self.target = self.cache / f"100-{len(self.raw)}.bin"
        self.digest = hashlib.sha256(self.raw).hexdigest()

    def response(self, body):
        result = MagicMock()
        result.__enter__.return_value = result
        result.status_code = 206
        result.headers = {"ETag": tiles.ETAG, "Content-Range": f"bytes 100-{self.end-1}/{tiles.LENGTH}"}
        result.content = body
        return result

    def test_reuse_valid_cache_with_or_without_saved_digest(self):
        self.target.write_bytes(self.raw)
        for checks in ({}, {"100": self.digest}):
            self.assertEqual(("100", self.digest), tiles.download(self.item, checks))
        self.client.get.assert_not_called()

    def test_replace_same_size_corrupt_cache_without_saved_digest(self):
        self.target.write_bytes(self.bad)
        self.client.get.return_value = self.response(self.raw)
        self.assertEqual(("100", self.digest), tiles.download(self.item, {}))
        self.client.get.assert_called_once()
        self.assertEqual(self.raw, self.target.read_bytes())

    def test_corrupt_response_is_retried_before_publication(self):
        def responses(*args, **kwargs):
            self.assertFalse(self.target.exists())
            return self.response(self.bad if self.client.get.call_count == 1 else self.raw)

        self.client.get.side_effect = responses
        self.assertEqual(("100", self.digest), tiles.download(self.item, {}))
        self.assertEqual(2, self.client.get.call_count)
        self.assertEqual(self.raw, self.target.read_bytes())

    def test_truncated_plan_is_rebuilt_once_and_reused(self):
        path = self.cache / "plan.json"
        path.write_bytes(b'{"url":')
        data = {"url": tiles.URL, "etag": tiles.ETAG, "ranges": [self.item]}
        with patch.object(tiles, "plan", return_value=data) as build:
            self.assertEqual(data, tiles.load_plan())
            self.assertEqual(data, tiles.load_plan())
            build.assert_called_once()
        self.assertEqual(data, json.loads(path.read_bytes()))
        self.assertFalse(path.with_suffix(".part").exists())
