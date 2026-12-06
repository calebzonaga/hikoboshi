#!/usr/bin/env python3
"""Adapt JMdict Simplified English to Kotoba's indexed offline SQLite schema."""
import json, pathlib, re, sqlite3, sys, tarfile, unicodedata
src, dest = map(pathlib.Path, sys.argv[1:3])
with tarfile.open(src) as archive:
    doc=json.load(archive.extractfile(next(m for m in archive if m.name.endswith('.json'))))
if dest.exists(): dest.unlink()
db=sqlite3.connect(dest)
db.executescript("""
PRAGMA journal_mode=OFF;
PRAGMA user_version=1;
CREATE TABLE entries (id INTEGER PRIMARY KEY, writing TEXT NOT NULL, reading TEXT NOT NULL, gloss TEXT NOT NULL, priority INTEGER NOT NULL);
CREATE TABLE lookup (key TEXT NOT NULL, id INTEGER NOT NULL, priority INTEGER NOT NULL, PRIMARY KEY(key,id)) WITHOUT ROWID;
CREATE VIRTUAL TABLE english USING fts4(gloss, tokenize=unicode61);
""")
def norm(text):
    out = []
    for c in unicodedata.normalize('NFKC', text).lower():
        # Match query folding, but keep a standalone iteration mark distinct.
        word_iteration = c in 'ヽヾ' and out and 'ぁ' <= out[-1] <= 'ゖ'
        out.append(chr(ord(c) - 96) if 'ァ' <= c <= 'ヶ' or word_iteration else c)
    return ''.join(out)
for word in doc['words']:
    gloss=list(dict.fromkeys(g['text'] for s in word['sense'] for g in s['gloss'] if g.get('lang','eng')=='eng'))
    readings=word['kana']
    if not readings or not gloss: continue
    writings=word['kanji']
    priority=int(any(f['common'] for f in writings+readings))
    reading=max(readings,key=lambda r:r['common'])['text']
    eligible=[w for w in writings if any(r['text']==reading and ('*' in r['appliesToKanji'] or w['text'] in r['appliesToKanji']) for r in readings)]
    writing=max(eligible,key=lambda w:w['common'])['text'] if eligible else reading
    meaning='; '.join(gloss[:7])
    i=int(word['id'])
    db.execute('INSERT INTO entries VALUES(?,?,?,?,?)',(i,writing,reading,meaning,priority))
    db.execute('INSERT INTO english(docid,gloss) VALUES(?,?)',(i,'; '.join(gloss)))
    db.executemany('INSERT INTO lookup VALUES(?,?,?)',[(k,i,priority) for k in sorted({norm(f['text']) for f in writings+readings})])
db.commit()
assert db.execute('PRAGMA integrity_check').fetchone()==('ok',)
print(db.execute('select count(*) from entries').fetchone()[0], 'entries')
