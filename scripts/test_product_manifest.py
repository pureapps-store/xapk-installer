"""Regression checks for the build-time merged-manifest reader."""

from pathlib import Path
import runpy
import tempfile
import unittest


read_manifest = runpy.run_path(str(Path(__file__).with_name("check-product-manifest.py")))["read_manifest"]


class ManifestReaderTest(unittest.TestCase):
    def read(self, payload):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "AndroidManifest.xml"
            path.write_bytes(payload)
            return read_manifest(path)

    def test_utf8_with_optional_bom(self):
        for prefix in (b"", b"\xef\xbb\xbf"):
            with self.subTest(prefix=prefix):
                self.assertEqual(self.read(prefix + b"<manifest/>").tag, "manifest")

    def test_rejects_non_build_inputs(self):
        for payload in (
            b"<!DOCTYPE manifest><manifest/>",
            b'<!ENTITY value "sample"><manifest/>',
            b"<manifest>\x00</manifest>",
            b"<manifest>\xff</manifest>",
        ):
            with self.subTest(payload=payload):
                with self.assertRaises(ValueError):
                    self.read(payload)

    def test_enforces_byte_limit_before_parsing(self):
        limit = 4 * 1024 * 1024
        payload = b"<manifest/>".ljust(limit)
        self.assertEqual(self.read(payload).tag, "manifest")
        with self.assertRaisesRegex(ValueError, "4 MiB"):
            self.read(payload + b" ")


if __name__ == "__main__":
    unittest.main()
