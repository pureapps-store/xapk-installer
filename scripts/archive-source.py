#!/usr/bin/env python3
"""Create a source snapshot and identify the exact inputs by SHA-256."""
import argparse
import gzip
import hashlib
import io
from pathlib import Path
import subprocess
import tarfile

EXCLUDED_TOP = {".codegraph", ".cursor", "release"}
EXCLUDED_FILES = {"brand.properties", "key.properties", "local.properties"}


def git(*args):
    return subprocess.check_output(("git", *args), cwd=ROOT)


def contents(path):
    info = tarfile.TarInfo(f"pureapps-installer/{path}")
    raw = (ROOT / path).read_bytes()
    info.size = len(raw)
    info.mode = 0o755 if (ROOT / path).stat().st_mode & 0o100 else 0o644
    return info, raw


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    options = parser.parse_args()
    ROOT = Path(__file__).resolve().parent.parent
    tracked = git("ls-files", "--cached", "--others", "--exclude-standard", "-z").decode().split("\0")
    options.output.parent.mkdir(parents=True, exist_ok=True)
    entries = []
    with options.output.open("wb") as stream, gzip.GzipFile(fileobj=stream, filename="", mode="wb", mtime=0) as gzip_stream:
        with tarfile.open(fileobj=gzip_stream, mode="w|") as archive:
            for entry in sorted(set(tracked)):
                if not entry:
                    continue
                path = Path(entry)
                source = ROOT / path
                if (path.parts[0] in EXCLUDED_TOP or path.name in EXCLUDED_FILES or
                        path.suffix in {".jks", ".keystore", ".apk", ".aab"} or not source.is_file()):
                    continue
                if source.is_symlink():
                    raise SystemExit(f"Unexpected symlink in complete source snapshot: {path}")
                info, raw = contents(path)
                archive.addfile(info, io.BytesIO(raw))
                entries.append(f"{hashlib.sha256(raw).hexdigest()}  {path}")
            scope = "working tree" if git("status", "--porcelain").strip() else "clean source checkout"
            body = "\n".join([
                f"git HEAD {git('rev-parse', 'HEAD').decode().strip()}",
                f"snapshot scope {scope}",
                "",
                *entries,
                "",
            ]).encode()
            info = tarfile.TarInfo("pureapps-installer/SOURCE-MANIFEST.txt")
            info.size = len(body)
            archive.addfile(info, io.BytesIO(body))
    print(f"{len(entries)} source files archived to {options.output}")
