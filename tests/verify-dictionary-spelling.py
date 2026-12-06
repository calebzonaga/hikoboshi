#!/usr/bin/env python3
"""Compare Java-generated typo candidates against the exact bundled SQLite indexes."""
import ast
from pathlib import Path
import sqlite3
import subprocess
import sys
import tempfile
import unicodedata

ROOT = Path(__file__).resolve().parents[1]
CLASSPATH = sys.argv[1]
CASES = (
    ("dicitonary", "dictionary", True),
    ("dictionay", "dictionary", True),
    ("rrestaurant", "restaurant", True),
    ("restuarant", "restaurant", True),
    ("housr", "house", True),
    ("colorr", "color", True),
    ("ひらがあ", "ひらがな", False),
    ("こにんちは", "こんにちは", False),
    ("しんかんんせん", "しんかんせん", False),
    ("しひんかんせん", "しんかんせん", False),
    ("ｼﾝｶﾝﾝｾﾝ", "しんかんせん", False),
)


def variants(raw):
    output = subprocess.check_output(
        ["java", "-cp", CLASSPATH, "dev.kotoba.launcher.DictionarySpellingTest", "--variants", raw],
        text=True, encoding="utf-8")
    return {term: int(cost) for term, cost in
            (line.split("\t") for line in output.splitlines())}


def verify_iteration_marks(db):
    # Load only the builder's pure normalizer, without rebuilding or opening JMdict source.
    builder = ast.parse((ROOT / "scripts/build_dictionary.py").read_text(encoding="utf-8"))
    function = next(n for n in builder.body if isinstance(n, ast.FunctionDef) and n.name == "norm")
    scope = {"unicodedata": unicodedata}
    exec(compile(ast.Module(body=[function], type_ignores=[]), "dictionary norm", "exec"), scope)
    norm = scope["norm"]
    marks = ("ヽ", "ヾ", "ゝ", "ゞ")
    existing = db.execute("SELECT key FROM lookup WHERE " + " OR ".join("key LIKE ?" for _ in marks),
                          tuple(f"%{mark}%" for mark in marks))
    assert all(norm(key) == key for (key,) in existing), "Changing an existing key needs a corpus migration"
    cases = {"イスヾ": 5000899, "コヽロ": 5741604, "ヽ": 1000000, "ヾ": 1000010,
             "ゝ": 1000020, "ゞ": 1000030}
    for raw, expected in cases.items():
        assert db.execute("SELECT id FROM lookup WHERE key=? ORDER BY priority DESC,id LIMIT 1",
                          (norm(raw),)).fetchone() == (expected,), raw
    assert db.execute("SELECT 1 FROM lookup WHERE key=?", (norm("イスヽ"),)).fetchone() is None


with tempfile.TemporaryDirectory() as temporary:
    database = Path(temporary) / "dictionary.db"
    subprocess.run([sys.executable, str(ROOT / "scripts/assemble_dictionary.py"), str(database)], check=True)
    with sqlite3.connect(database.as_uri() + "?mode=ro", uri=True) as db:
        verify_iteration_marks(db)
        db.execute("CREATE VIRTUAL TABLE IF NOT EXISTS temp.spelling_terms USING fts4aux(main,english)")
        examined = 0
        for raw, corrected, english in CASES:
            if english:
                ordinary = db.execute("SELECT 1 FROM english WHERE english MATCH ? LIMIT 1",
                                      (f'"{raw}*"',)).fetchone()
            else:
                normal = "しんかんんせん" if raw == "ｼﾝｶﾝﾝｾﾝ" else raw
                ordinary = db.execute("SELECT 1 FROM lookup WHERE key>=? AND key<? LIMIT 1",
                                      (normal, normal + "\uffff")).fetchone()
            assert ordinary is None, raw
            edits = variants(raw)
            keys = list(edits)
            examined += len(keys)
            found = []
            for start in range(0, len(keys), 96):
                group = keys[start : start + 96]
                question_marks = "(" + ",".join("?" for _ in group) + ")"
                if english:
                    sql = ("SELECT term,0,documents FROM temp.spelling_terms WHERE term IN "
                           + question_marks + " AND col='*'")
                else:
                    sql = ("SELECT key,max(priority),count(*) FROM lookup WHERE key IN "
                           + question_marks + " GROUP BY key")
                for term, priority, count in db.execute(sql, group):
                    assert term in edits and count > 0
                    found.append((edits[term], -priority, -count, term))
                if start == 0:
                    plan = db.execute("EXPLAIN QUERY PLAN " + sql, group).fetchall()
                    expected = "VIRTUAL TABLE INDEX 1:" if english else "SEARCH lookup USING PRIMARY KEY"
                    assert any(expected in row[-1] for row in plan), plan
            labels = [ranked[-1] for ranked in sorted(found)[:3]]
            assert corrected in labels, (raw, corrected, labels)
        assert db.execute("SELECT 1 FROM lookup WHERE key='こんにちわ'").fetchone()
        assert db.execute("SELECT 1 FROM lookup WHERE key>='ひらが' AND key<'ひらが\uffff'").fetchone()
        assert not variants("漢字がまじる") and not variants("dog cat")
        print(f"Dictionary spelling: {len(CASES)} real corpus misses, {examined:,} bounded exact vocabulary probes; "
              "ordinary kana variants/prefixes remain valid.")
