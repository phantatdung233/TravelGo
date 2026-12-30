import hashlib
import json
import os
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest.mock import patch

from publish import (
    DEFAULT_ASSETS,
    build_latest_document,
    package_baseline,
    resolve_credentials_path,
)


class PublishToolTests(unittest.TestCase):
    def test_packages_reproducibly_and_builds_latest_document(self):
        with tempfile.TemporaryDirectory() as tmp:
            first_zip = Path(tmp) / "first.zip"
            second_zip = Path(tmp) / "second.zip"
            first_info = package_baseline(
                DEFAULT_ASSETS,
                first_zip,
                version_override="1.0.1",
                released_at_override="2026-12-16T00:00:00+07:00",
            )
            second_info = package_baseline(
                DEFAULT_ASSETS,
                second_zip,
                version_override="1.0.1",
                released_at_override="2026-12-16T00:00:00+07:00",
            )

            self.assertEqual(first_zip.read_bytes(), second_zip.read_bytes())
            self.assertEqual(first_info, second_info)
            self.assertEqual(first_info["version"], "1.0.1")
            self.assertEqual(first_info["sizeBytes"], first_zip.stat().st_size)
            self.assertEqual(
                first_info["sha256"],
                hashlib.sha256(first_zip.read_bytes()).hexdigest(),
            )
            self.assertEqual(first_info["storagePath"], "baseline/baseline-1.0.1.zip")

            with zipfile.ZipFile(first_zip) as archive:
                self.assertEqual(
                    archive.namelist(),
                    ["manifest.json", "stops.json", "directions.json", "routes.json"],
                )
                packed_manifest = json.loads(archive.read("manifest.json").decode("utf-8"))
                self.assertEqual(packed_manifest["version"], "1.0.1")
                self.assertEqual(packed_manifest["releasedAt"], "2026-12-16T00:00:00+07:00")

            # Original asset manifest must remain untouched.
            original_manifest = json.loads((DEFAULT_ASSETS / "manifest.json").read_text(encoding="utf-8"))
            self.assertEqual(original_manifest["version"], "1.0.0")

            latest_doc = build_latest_document(first_info, "gs://travelgo-demo.appspot.com/")
            self.assertEqual(
                latest_doc,
                {
                    "version": "1.0.1",
                    "releasedAt": "2026-12-16T00:00:00+07:00",
                    "sizeBytes": first_info["sizeBytes"],
                    "sha256": first_info["sha256"],
                    "url": "gs://travelgo-demo.appspot.com/baseline/baseline-1.0.1.zip",
                },
            )

    def test_rejects_invalid_semver_or_missing_file_or_checksum_mismatch(self):
        with tempfile.TemporaryDirectory() as tmp:
            out_zip = Path(tmp) / "out.zip"
            with self.assertRaisesRegex(ValueError, "Invalid semver"):
                package_baseline(DEFAULT_ASSETS, out_zip, version_override="v1.0.1")

            incomplete = Path(tmp) / "incomplete"
            incomplete.mkdir()
            (incomplete / "manifest.json").write_text("{}", encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "Missing required baseline file"):
                package_baseline(incomplete, out_zip)

            corrupted = Path(tmp) / "corrupted"
            corrupted.mkdir()
            for name in ("manifest.json", "stops.json", "directions.json", "routes.json"):
                (corrupted / name).write_bytes((DEFAULT_ASSETS / name).read_bytes())
            (corrupted / "stops.json").write_bytes(b"[]\n")
            with self.assertRaisesRegex(ValueError, "Size or checksum mismatch"):
                package_baseline(corrupted, out_zip)

    def test_resolve_credentials_requires_env_var(self):
        with patch.dict(os.environ, {}, clear=True):
            with self.assertRaisesRegex(ValueError, "GOOGLE_APPLICATION_CREDENTIALS"):
                resolve_credentials_path()

        with patch.dict(os.environ, {"GOOGLE_APPLICATION_CREDENTIALS": "/nonexistent/key.json"}, clear=True):
            with self.assertRaisesRegex(ValueError, "not found"):
                resolve_credentials_path()


if __name__ == "__main__":
    unittest.main()
