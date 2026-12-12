#!/usr/bin/env python3
"""Fill Arabic disease names from Wikidata (CC0) by OMIM / Orphanet id, and add
normalized search columns so the app can search diseases in Arabic and English.

Wikidata queries used (run with curl, saved to /tmp/wd_omim.json, /tmp/wd_orph.json):
  SELECT ?omim ?label WHERE { ?item wdt:P492 ?omim . ?item rdfs:label ?label . FILTER(LANG(?label)="ar") }
  SELECT ?orph ?label WHERE { ?item wdt:P1550 ?orph . ?item rdfs:label ?label . FILTER(LANG(?label)="ar") }
"""
import json, re, sqlite3, sys, unicodedata

import os
DB = sys.argv[1] if len(sys.argv) > 1 else os.environ.get('DYD_DB','/tmp/build/assets/disease.db')


def norm(s):
    """Same rules as Core.norm in the app."""
    if not s:
        return ''
    s = s.lower()
    s = unicodedata.normalize('NFKD', s)
    s = ''.join(ch for ch in s if not unicodedata.combining(ch))
    s = (s.replace('\u0623', '\u0627').replace('\u0625', '\u0627').replace('\u0622', '\u0627')
          .replace('\u0629', '\u0647').replace('\u0649', '\u064a')
          .replace('\u0626', '\u064a').replace('\u0624', '\u0648'))
    return s.strip()


def load(path, key):
    out = {}
    with open(path, encoding='utf-8') as f:
        data = json.load(f)
    for row in data['results']['bindings']:
        k = row[key]['value'].strip()
        v = row['label']['value'].strip()
        if not k or not v:
            continue
        # keep the first label, prefer a shorter one when an id shows up twice
        if k not in out or len(v) < len(out[k]):
            out[k] = v
    return out


omim = load(os.environ.get('DYD_WD_OMIM','/tmp/wd_omim.json'), 'omim')
orph = load(os.environ.get('DYD_WD_ORPH','/tmp/wd_orph.json'), 'orph')
print('wikidata arabic labels: OMIM %d, Orphanet %d' % (len(omim), len(orph)))

con = sqlite3.connect(DB)
cur = con.cursor()

before = cur.execute("select count(*) from dis where ar is not null and ar<>''").fetchone()[0]
filled = 0
for ext, ar in omim.items():
    filled += cur.execute("update dis set ar=? where src='OMIM' and ext=? and (ar is null or ar='')",
                          (ar, ext)).rowcount
for ext, ar in orph.items():
    filled += cur.execute("update dis set ar=? where src='ORPHA' and ext=? and (ar is null or ar='')",
                          (ar, ext)).rowcount
after = cur.execute("select count(*) from dis where ar is not null and ar<>''").fetchone()[0]
print('arabic disease names: %d -> %d (filled %d)' % (before, after, filled))

cols = [r[1] for r in cur.execute("pragma table_info(dis)")]
if 'en_n' not in cols:
    cur.execute("alter table dis add column en_n text")
if 'ar_n' not in cols:
    cur.execute("alter table dis add column ar_n text")
rows = cur.execute("select id, en, ar from dis").fetchall()
cur.executemany("update dis set en_n=?, ar_n=? where id=?",
                [(norm(en), norm(ar), i) for i, en, ar in rows])
cur.execute("create index if not exists idx_dis_ar_n on dis(ar_n)")
cur.execute("create index if not exists idx_dis_en_n on dis(en_n)")
cur.execute("update meta set value=? where key='n_dis_ar'", (str(after),))
con.commit()
print('normalized columns + indexes ready; meta n_dis_ar =', after)
con.close()
