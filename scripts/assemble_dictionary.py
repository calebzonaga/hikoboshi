#!/usr/bin/env python3
"""Reassemble the checked-in gzip parts and verify the shipped SQLite asset."""
import gzip
import hashlib
from pathlib import Path
import shutil
import sys
import tempfile

PARTS = Path(__file__).resolve().parents[1] / "dictionary"


def assemble(output: Path) -> Path:
    expected, *names = (PARTS / "manifest.txt").read_text(encoding="ascii").splitlines()
    if not names or len(names) != len(set(names)) or any(Path(name).name != name for name in names):
        raise ValueError("Invalid dictionary manifest")
    output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryFile() as compressed:
        for name in names:
            with (PARTS / name).open("rb") as piece:
                shutil.copyfileobj(piece, compressed)
        compressed.seek(0)
        digest = hashlib.sha256()
        with tempfile.NamedTemporaryFile(dir=output.parent, delete=False) as tmp:
            temporary = Path(tmp.name)
            try:
                with gzip.GzipFile(fileobj=compressed) as stream:
                    for chunk in iter(lambda: stream.read(1024 * 1024), b""):
                        digest.update(chunk)
                        tmp.write(chunk)
                if digest.hexdigest() != expected:
                    raise ValueError("Offline dictionary checksum mismatch")
                tmp.close()
                temporary.replace(output)
            finally:
                temporary.unlink(missing_ok=True)
    return output


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit("Usage: python3 scripts/assemble_dictionary.py OUTPUT.db")
    assemble(Path(sys.argv[1]))
