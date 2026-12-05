#!/usr/bin/env python3
"""Reassemble the checked-in gzip parts and verify the shipped SQLite asset."""
import gzip
import hashlib
from pathlib import Path
import shutil
import sqlite3
import struct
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


def write_daily_index(database: Path, output: Path) -> None:
    # Generate compact ordinal checkpoints at build time. JMdict's reserved ID
    # 9999999 is a project-version record, not Japanese vocabulary.
    stride = 32
    first_ids = []
    count = 0
    with sqlite3.connect(database.resolve().as_uri() + "?mode=ro", uri=True) as db:
        for (entry_id,) in db.execute("SELECT id FROM entries WHERE id<>9999999 ORDER BY id"):
            if count % stride == 0:
                first_ids.append(entry_id)
            count += 1
    if not count:
        raise ValueError("Daily dictionary is empty")
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_bytes(struct.pack(f">4sII{len(first_ids)}I", b"HDW1", stride, count, *first_ids))


if __name__ == "__main__":
    if len(sys.argv) not in (2, 3):
        sys.exit("Usage: python3 scripts/assemble_dictionary.py OUTPUT.db [DAILY_INDEX.bin]")
    db = assemble(Path(sys.argv[1]))
    if len(sys.argv) == 3:
        write_daily_index(db, Path(sys.argv[2]))
