#!/usr/bin/env python3
"""Verify the optimized query's ranked results against the shipped offline database."""
from pathlib import Path
import random
import re
import sqlite3
import statistics
import time
import sys
import tempfile

root = Path(__file__).resolve().parents[1]
src = (root / 'app/src/main/java/dev/kotoba/launcher/OfflineDictionary.java').read_text()
new = re.search(r'PREFIX_QUERY\s*=\s*"""(.*?)"""', src, re.S).group(1)
old = ('SELECT e.id,e.writing,e.reading,e.gloss FROM lookup l JOIN entries e ON l.id=e.id '
       'WHERE l.key>? AND l.key<? ORDER BY l.priority DESC,length(l.key),l.key LIMIT 55')
sys.path.insert(0, str(root / 'scripts'))
from assemble_dictionary import assemble

temp = tempfile.TemporaryDirectory()
db = assemble(Path(temp.name) / 'jmdict-v1.db')
with sqlite3.connect(db.as_uri() + '?mode=ro', uri=True) as conn:
    assert conn.execute('SELECT count(*) FROM lookup l LEFT JOIN entries e '
                        'ON e.id=l.id WHERE e.id IS NULL').fetchone() == (0,)
    keys = [row[0] for row in conn.execute('SELECT key FROM lookup GROUP BY key LIMIT 9000 OFFSET 15000')]
    rng = random.Random(42)
    prefixes = list('あかさたなはまやらわがじでふほきしよねぬ日人学大')
    prefixes.extend(key[:rng.randrange(1, min(len(key), 5) + 1)] for key in rng.sample(keys, 500))
    for q in prefixes:
        args = (q, q + '\uffff')
        assert conn.execute(old, args).fetchall() == conn.execute(new, args).fetchall(), q
    print(f'{len(prefixes)} ranked prefix cases exactly match')
    for q in ('し', 'か', 'あ', 'ちょう'):
        args = (q, q + '\uffff')
        timings = [[], []]
        for i in range(60):
            for j in (i % 2, (i + 1) % 2):
                start = time.perf_counter()
                conn.execute((old, new)[j], args).fetchall()
                timings[j].append((time.perf_counter() - start) * 1000)
        print(f'{q}: host SQLite median {statistics.median(timings[0]):.3f} ms'
              f' → {statistics.median(timings[1]):.3f} ms')
