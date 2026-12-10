#!/usr/bin/env python3
"""Offline maintenance tool: derive a deterministic English T9 corpus from a pinned local wheel."""

import argparse
import gzip
import hashlib
import io
from pathlib import Path
import re
import zipfile

import msgpack  # Tested with 1.2.4; not a runtime or build-time app dependency.

WHEEL_SHA256 = "4b1c6ecffc6198be3396d5cf871c4423ca71c907c231348d352dd54d62b97473"
MEMBER = "wordfreq/data/small_en.msgpack.gz"
WORD = re.compile(r"(?:a|i|[a-z]{2,24})")
COUNT = 8192
MAX_UNPACKED = 512 * 1024


def derive(wheel: Path) -> bytes:
    with wheel.open("rb") as inp:
        actual = hashlib.file_digest(inp, "sha256").hexdigest()
        if actual != WHEEL_SHA256:
            raise ValueError("wrong wordfreq 3.1.1 wheel SHA-256")
        inp.seek(0)
        with zipfile.ZipFile(inp) as archive:
            with gzip.GzipFile(fileobj=io.BytesIO(archive.read(MEMBER))) as compressed:
                data = compressed.read(MAX_UNPACKED + 1)
    if len(data) > MAX_UNPACKED:
        raise ValueError("word data too large")
    packed = msgpack.unpackb(data, raw=False)
    if not isinstance(packed, list) or not packed or packed[0] != {"format": "cB", "version": 1}:
        raise ValueError("unexpected wordfreq data version")
    accepted = {}
    for band in packed[1:]:
        if not isinstance(band, list) or any(not isinstance(token, str) for token in band):
            raise ValueError("invalid word list band")
        # Upstream's approximate frequency order; preserve upstream order inside each band.
        for token in band:
            if WORD.fullmatch(token) and token not in accepted:
                accepted[token] = None
                if len(accepted) == COUNT:
                    return ("\n".join(accepted) + "\n").encode("ascii")
    raise ValueError("not enough valid entries")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("wheel", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    result = derive(args.wheel)
    args.output.write_bytes(result)
    print(f"{COUNT} words, {len(result)} bytes, sha256 {hashlib.sha256(result).hexdigest()}")
