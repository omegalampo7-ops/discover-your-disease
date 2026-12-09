import sqlite3, collections, math

db = sqlite3.connect('/tmp/build/assets/disease.db')
q = lambda s, a=(): db.execute(s, a).fetchone()[0]

print('selectable with NULL cat:', q('SELECT count(*) FROM terms WHERE selectable=1 AND cat IS NULL'))
print('sample:', db.execute('SELECT en, ar FROM terms WHERE selectable=1 AND cat IS NULL LIMIT 10').fetchall())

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


def rank(hps, matched_first):
    sel = [hp2id[h] for h in hps]
    w = [math.log(1.0 + nDis / max(1, q('SELECT ndis FROM terms WHERE id=?', (s,)))) for s in sel]
    ws = sum(w)
    acc = {}
    for i, s in enumerate(sel):
        best = {}
        for t in desc(s):
            for dis, f in db.execute('SELECT dis, freq FROM ann WHERE term=?', (t,)):
                if dis not in best or f > best[dis]:
                    best[dis] = f
        for dis, f in best.items():
            e = acc.setdefault(dis, [0.0, 0])
            e[0] += (0.5 if f < 0 else min(1.0, f / 100.0)) * w[i]
            e[1] += 1
    if matched_first:
        key = lambda kv: (-kv[1][1], -kv[1][0] / ws, kv[0])
    else:
        key = lambda kv: (-kv[1][0] / ws, -kv[1][1], kv[0])
    return sorted(acc.items(), key=key), ws, len(sel)


cases = [('fever+rash+joint', ['HP:0001945', 'HP:0000988', 'HP:0002829']),
         ('cough+fever+dyspnea', ['HP:0012735', 'HP:0001945', 'HP:0002094']),
         ('headache+nausea+photo', ['HP:0002315', 'HP:0002018', 'HP:0000613']),
         ('chestpain+dyspnea+sweat', ['HP:0100749', 'HP:0002094', 'HP:0000975']),
         ('thirst+urine+wtloss', ['HP:0001959', 'HP:0000103', 'HP:0001824'])]

for mf in (True, False):
    print('\n######## matched_first =', mf)
    for name, hps in cases:
        rows, ws, n = rank(hps, mf)
        print('\n==', name, '| results', len(rows))
        for dis, (sc, m) in rows[:3]:
            d = db.execute('SELECT en, ar, src, ext FROM dis WHERE id=?', (dis,)).fetchone()
            print('  %d/%d  %3.0f%%  %s | %s (%s:%s)' % (m, n, 100 * sc / ws, (d[1] or '-')[:20], d[0][:42], d[2], d[3]))
