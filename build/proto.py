import sqlite3, collections, math, sys

db = sqlite3.connect('/tmp/build/assets/disease.db')
db.row_factory = sqlite3.Row

# term tree
par = {}
name_ar = {}
for r in db.execute('SELECT id, hp, ar, en, parent FROM terms'):
    par[r['id']] = r['parent']
    name_ar[r['id']] = r['ar'] or r['en']
children = collections.defaultdict(list)
for c, p in par.items():
    if p:
        children[p].append(c)
hp2id = {r['hp']: r['id'] for r in db.execute('SELECT id, hp FROM terms')}

def descendants(tid):
    out = [tid]
    stack = [tid]
    while stack:
        t = stack.pop()
        for c in children.get(t, []):
            out.append(c)
            stack.append(c)
    return out

def rank(sel):
    ids = [hp2id[h] for h in sel]
    desc = {}
    for tid in ids:
        for d in descendants(tid):
            desc[d] = tid
    ph = ','.join('?' * len(desc))
    rows = db.execute('SELECT term, dis, freq FROM ann WHERE term IN (%s)' % ph, list(desc)).fetchall()
    best = collections.defaultdict(dict)  # dis -> sel_tid -> freq
    for r in rows:
        sid = desc[r['term']]
        f = r['freq'] if r['freq'] is not None else -1
        cur = best[r['dis']].get(sid)
        if cur is None or f > cur:
            best[r['dis']][sid] = f
    res = []
    for did, m in best.items():
        matched = len(m)
        cov = matched / len(ids)
        known = [v for v in m.values() if v >= 0]
        avgf = sum(known) / len(known) if known else 30.0
        score = cov * (0.35 + 0.65 * avgf / 100.0)
        res.append((score, cov, matched, avgf, did, m))
    res.sort(reverse=True)
    return res

def show(title, sel):
    print('\n==', title, [name_ar[hp2id[h]] for h in sel])
    for score, cov, matched, avgf, did, m in rank(sel)[:6]:
        d = db.execute('SELECT en, ar, src, ext FROM dis WHERE id=?', (did,)).fetchone()
        print('  %5.1f%%  %d/%d avgf=%3.0f  %s | %s (%s:%s)' % (score * 100, matched, len(sel), avgf,
              d['ar'] or '-', d['en'][:60], d['src'], d['ext']))
        print('        ', [(name_ar[s], v) for s, v in m.items()])

show('fever+rash+joint pain', ['HP:0001945', 'HP:0000988', 'HP:0002829'])
show('cough+fever+dyspnea', ['HP:0012735', 'HP:0001945', 'HP:0002094'])
show('headache+nausea+photophobia', ['HP:0002315', 'HP:0002018', 'HP:0000613'])
show('chest pain+dyspnea+sweating', ['HP:0100749', 'HP:0002094', 'HP:0000975'])
show('thirst+urination+weight loss', ['HP:0001959', 'HP:0000103', 'HP:0001824'])
