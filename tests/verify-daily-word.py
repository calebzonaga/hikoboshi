#!/usr/bin/env python3
"""Verify that the bundled daily index reaches the entire lexical corpus by primary key."""
from pathlib import Path
from random import Random
import sqlite3
import struct
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parents[1]
SQL = """SELECT id,writing,reading,gloss FROM entries WHERE id>=? AND id<? AND id<>9999999
         ORDER BY id LIMIT 1 OFFSET ?"""

with tempfile.TemporaryDirectory() as temp:
    database, blob = (Path(temp) / name for name in ("dictionary.db", "daily-index.bin"))
    subprocess.run([sys.executable, str(ROOT / "scripts/assemble_dictionary.py"),
                    str(database), str(blob)], check=True)
    payload = blob.read_bytes()
    magic, stride, count = struct.unpack_from(">4sII", payload)
    checkpoints = [value for (value,) in struct.iter_unpack(">I", payload[12:])]
    with sqlite3.connect(database) as db:
        ids = [entry for (entry,) in db.execute("SELECT id FROM entries WHERE id<>9999999 ORDER BY id")]
        assert magic == b"HDW1" and stride == 32 and count == len(ids) > 200_000
        assert checkpoints == ids[::stride]
        assert db.execute("SELECT MAX(n) FROM (SELECT COUNT(*) n FROM entries "
                          "WHERE id<>9999999 GROUP BY writing,reading)").fetchone()[0] <= 5
        assert db.execute("SELECT COUNT(*) FROM entries WHERE id<>9999999 AND "
                          "(writing='' OR reading='' OR gloss='')").fetchone()[0] == 0

        def parameters(rank):
            section, skip = divmod(rank, stride)
            end = checkpoints[section + 1] if section + 1 < len(checkpoints) else 2**31 - 1
            return checkpoints[section], end, skip

        selected = {0, 31, 32, count - 1}
        selected.update(Random(7398).sample(range(count), 4000))
        for rank in sorted(selected):
            assert db.execute(SQL, parameters(rank)).fetchone()[0] == ids[rank], rank
        plan = db.execute("EXPLAIN QUERY PLAN " + SQL, parameters(count - 1)).fetchall()
        assert len(plan) == 1 and "INTEGER PRIMARY KEY" in plan[0][-1], plan
    print(f"Daily dictionary: {count:,} lexical entries, {len(payload):,} B checkpoint index, "
          f"{len(selected):,} exact ordinal matches, one bounded primary-key range.")
