#!/usr/bin/env python3
"""Check the keyboard conversion projection against the shipped SQLite database."""
from pathlib import Path
import re
import sqlite3
import sys
import tempfile
import unicodedata

root = Path(__file__).resolve().parents[1]
java = (root / "app/src/main/java/dev/kotoba/launcher/OfflineDictionary.java").read_text()
query = re.search(r'KANA_CONVERSION_QUERY\s*=\s*"""(.*?)"""', java, re.S)[1]
sys.path.insert(0, str(root / "scripts"))
from assemble_dictionary import assemble


def folded(text):
    return "".join(chr(ord(c) - 0x60) if "ァ" <= c <= "ヶ" else c
                   for c in unicodedata.normalize("NFKC", text))


with tempfile.TemporaryDirectory() as temp:
    path = assemble(Path(temp) / "jmdict-v1.db")
    with sqlite3.connect(path.as_uri() + "?mode=ro", uri=True) as db:
        plan = [r[-1] for r in db.execute("EXPLAIN QUERY PLAN " + query, ("きょう", 40))]
        assert any("SEARCH lookup USING PRIMARY KEY (key=?)" in line for line in plan), plan
        assert not any("SCAN e" in line for line in plan), plan
        for key, word in (("きょう", "今日"), ("がっこう", "学校"), ("らーめん", "ラーメン")):
            rows = db.execute(query, (key, 40)).fetchall()
            assert len(rows) <= 40 and all(len(row) == 2 for row in rows), key
            converted = list(dict.fromkeys(w for w, r in rows if folded(r) == key))[:5]
            assert word in converted, (key, converted)
        assert not db.execute(query, ("ゖゖゖゖゖゖゖゖ", 40)).fetchall()
print("Indexed dictionary kana conversion passed; no gloss reads")
