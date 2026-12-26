"""Offline recovery checks for the API 31/35 dependency cache."""
import io
import pathlib
import subprocess
import tempfile
import unittest
import zipfile
from unittest.mock import patch

import fetch


def archive(name, data):
    out = io.BytesIO()
    with zipfile.ZipFile(out, "w") as output:
        output.writestr(name, data)
    return out.getvalue()


class CacheTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = pathlib.Path(tmp.name)
        cache = patch.object(fetch, "CACHE", self.root)
        cache.start()
        self.addCleanup(cache.stop)
        self.jar = archive("test.txt", b"local")

    def test_cached_aar_repairs_missing_or_old_classes_without_downloading(self):
        (self.root / "monitor-1.aar").write_bytes(archive("classes.jar", self.jar))
        jar = self.root / "monitor-1.jar"
        with patch.object(fetch.subprocess, "run") as curl:
            for previous in (None, b"partial", archive("old.txt", b"old")):
                if previous is not None:
                    jar.write_bytes(previous)
                fetch.fetch("androidx.test:monitor:1:aar")
                self.assertEqual(jar.read_bytes(), self.jar)
            curl.assert_not_called()

    def test_truncated_jar_is_replaced_only_after_a_complete_download(self):
        jar = self.root / "junit-1.jar"
        jar.write_bytes(b"PK\x03\x04")

        def download(cmd, check):
            self.assertTrue(check)
            temp = pathlib.Path(cmd[cmd.index("-o") + 1])
            self.assertNotEqual(temp.suffix, ".jar")
            temp.write_bytes(self.jar)

        with patch.object(fetch.subprocess, "run", side_effect=download) as curl:
            fetch.fetch("junit:junit:1")
            fetch.fetch("junit:junit:1")
            curl.assert_called_once()
        self.assertEqual(jar.read_bytes(), self.jar)

    def test_failed_download_never_publishes_a_partial_archive(self):
        def interrupted(cmd, check):
            pathlib.Path(cmd[cmd.index("-o") + 1]).write_bytes(b"incomplete")
            raise subprocess.CalledProcessError(18, "curl")

        with patch.object(fetch.subprocess, "run", side_effect=interrupted):
            with self.assertRaises(subprocess.CalledProcessError):
                fetch.fetch("junit:junit:1")
        self.assertEqual(list(self.root.iterdir()), [])


if __name__ == "__main__":
    unittest.main()
