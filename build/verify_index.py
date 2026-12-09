"""Invariants over the shipped index. Fails loudly; prints the numbers it checked."""
import sqlite3, sys, collections

DB = '/tmp/build/assets/disease.db'
db = sqlite3.connect(DB)
q = lambda s, a=(): db.execute(s, a).fetchone()[0]
fails = []

def check(name, ok, detail=''):
    print('%-52s %s %s' % (name, 'OK ' if ok else 'FAIL', detail))
    if not ok:
        fails.append(name)

n_dis = q('SELECT count(*) FROM dis')
n_ann = q('SELECT count(*) FROM ann')
n_terms = q('SELECT count(*) FROM terms')
check('disease count = 12,937', n_dis == 12937, n_dis)
check('annotation count = 268,029', n_ann == 268029, n_ann)
check('symptom count = 11,560', n_terms == 11560, n_terms)

check('every disease has at least one symptom',
      q('SELECT count(*) FROM dis d WHERE NOT EXISTS (SELECT 1 FROM ann a WHERE a.dis=d.id)') == 0)
check('no disease without a source id',
      q("SELECT count(*) FROM dis WHERE src NOT IN ('OMIM','ORPHA','DECIPHER','WD','CDC','NIDDK','NHLBI','NIAMS','NEI') OR ext=''") == 0)
check('70 common conditions (61 WD + 9 official)',
      q("SELECT count(*) FROM dis WHERE kind=1") == 70, q("SELECT count(*) FROM dis WHERE kind=1"))
check('official-source rows carry a full URL',
      q("SELECT count(*) FROM dis WHERE src IN ('CDC','NIDDK','NHLBI','NIAMS','NEI') AND ext NOT LIKE 'http%'") == 0)
check('every Wikidata row has a QID', q("SELECT count(*) FROM dis WHERE src='WD' AND ext NOT GLOB 'Q[0-9]*'") == 0)
check('every HPO row is marked rare', q("SELECT count(*) FROM dis WHERE src IN ('OMIM','ORPHA','DECIPHER') AND kind<>0") == 0)
check('no duplicate Wikidata items', q("SELECT count(*) FROM (SELECT ext FROM dis WHERE src='WD' GROUP BY ext HAVING count(*)>1)") == 0)
check('every common condition has >= 2 symptoms',
      q("SELECT count(*) FROM dis d WHERE d.src='WD' AND (SELECT count(*) FROM ann a WHERE a.dis=d.id) < 2") == 0)
check('every common-condition symptom is pickable',
      q("SELECT count(*) FROM ann a JOIN dis d ON d.id=a.dis JOIN terms t ON t.id=a.term WHERE d.src='WD' AND t.selectable<>1") == 0)
check('no duplicate disease-symptom pairs',
      q('SELECT count(*) FROM (SELECT term,dis FROM ann GROUP BY term,dis HAVING count(*)>1)') == 0)
check('frequencies are -1 or 1..100',
      q('SELECT count(*) FROM ann WHERE freq<>-1 AND (freq<1 OR freq>100)') == 0)
check('every annotation points at a real disease',
      q('SELECT count(*) FROM ann a WHERE NOT EXISTS (SELECT 1 FROM dis d WHERE d.id=a.dis)') == 0)
check('every annotation points at a real symptom',
      q('SELECT count(*) FROM ann a WHERE NOT EXISTS (SELECT 1 FROM terms t WHERE t.id=a.term)') == 0)

ar_terms = q("SELECT count(*) FROM terms WHERE ar<>''")
check('Arabic labels >= 11,400', ar_terms >= 11400, ar_terms)
ar_dis = q("SELECT count(*) FROM dis WHERE ar<>''")
check('Arabic disease names >= 3,000', ar_dis >= 3000, ar_dis)

reds = [r[0] for r in db.execute('SELECT hp FROM red')]
check('13 red flags', len(reds) == 13, len(reds))
missing = [h for h in reds if q('SELECT count(*) FROM terms WHERE hp=?', (h,)) == 0]
check('every red flag exists in the index', not missing, missing)
noar = [h for h in reds if q("SELECT count(*) FROM terms WHERE hp=? AND ar<>''", (h,)) == 0]
check('every red flag has an Arabic label', not noar, noar)
check('red flag notes present', q("SELECT count(*) FROM red WHERE note=''") == 0)

check('23 body-system categories', q('SELECT count(*) FROM cats') == 23)
check('every symptom in a category or a root',
      q('SELECT count(*) FROM terms WHERE selectable=1 AND cat IS NULL') == 0)

bad_links = q("SELECT count(*) FROM dis WHERE (src='ORPHA' AND ext NOT GLOB '[0-9]*') OR (src='OMIM' AND ext NOT GLOB '[0-9]*')")
check('source ids are numeric (links resolve)', bad_links == 0, bad_links)

check('HPO versions recorded',
      q("SELECT value FROM meta WHERE key='hpo_annotation_version'") == '2026-09-02')

# --- the ranking the app runs, reproduced on the shipped data
hp2id = {r[0]: r[1] for r in db.execute('SELECT hp, id FROM terms')}
par = {r[0]: r[1] for r in db.execute('SELECT id, parent FROM terms')}
kids = collections.defaultdict(list)
for c, p in par.items():
    if p:
        kids[p].append(c)
nDis = q('SELECT count(*) FROM dis WHERE enabled=1')

def desc(t):
    out, st = [t], [t]
    while st:
        x = st.pop()
        for k in kids[x]:
            out.append(k); st.append(k)
    return out

def rank(hps):
    sel = [hp2id[h] for h in hps]
    w = [__import__('math').log(1.0 + nDis / max(1, q('SELECT ndis FROM terms WHERE id=?', (s,)))) for s in sel]
    ws = sum(w)
    acc = {}
    for i, s in enumerate(sel):
        best = {}
        for t in desc(s):
            for dis, f in db.execute('SELECT dis, freq FROM ann WHERE term=?', (t,)):
                if dis not in best or f > best[dis]:
                    best[dis] = f
        for dis, f in best.items():
            e = acc.setdefault(dis, [0.0, 0, {}])
            e[0] += (0.5 if f < 0 else min(1.0, f / 100.0)) * w[i]
            e[1] += 1
            e[2][s] = f
    rows = sorted(acc.items(), key=lambda kv: (-kv[1][1], -kv[1][0] / ws, kv[0]))
    return rows, ws, len(sel)

cases = [
    ('fever + rash + joint pain', ['HP:0001945', 'HP:0000988', 'HP:0002829']),
    ('cough + fever + breathlessness', ['HP:0012735', 'HP:0001945', 'HP:0002094']),
    ('headache + nausea + light sensitivity', ['HP:0002315', 'HP:0002018', 'HP:0000613']),
    ('chest pain + breathlessness + sweating', ['HP:0100749', 'HP:0002094', 'HP:0000975']),
    ('thirst + urination + weight loss', ['HP:0001959', 'HP:0000103', 'HP:0001824']),
]
for name, hps in cases:
    rows, ws, nsel = rank(hps)
    top = rows[0] if rows else None
    ok = bool(rows) and top[1][1] == nsel and 0 < top[1][0] / ws <= 1
    dis = db.execute('SELECT en, src, ext FROM dis WHERE id=?', (top[0],)).fetchone() if top else None
    check('ranking: %s' % name, ok,
          '%d results, top=%s (%s:%s) %.0f%%' % (len(rows), dis[0][:40] if dis else '-', dis[1], dis[2], 100 * top[1][0] / ws) if top else 'no results')

print()
print('FAILURES:', fails if fails else 'none')
sys.exit(1 if fails else 0)
