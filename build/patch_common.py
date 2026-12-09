# -*- coding: utf-8 -*-
import json, sqlite3, re, shutil, gzip, os, sys
sys.path.insert(0,'/tmp/build')
import common

DB='/tmp/build/assets/disease.db'
BK='/tmp/build/assets/disease.db.precommon'
if not os.path.exists(BK): shutil.copy2(DB, BK)
shutil.copy2(BK, DB)
c=sqlite3.connect(DB)
terms={r[0]:r for r in c.execute('select id,en,ar,syn,cat,ndis,selectable from terms')}

BLOCK_NAMES=['Hepatitis','Opportunistic infection','Kaposi sarcoma','Lymphoma','Intestinal perforation',
             'Meningitis','Pancreatitis','Orchitis','Epididymitis','Pain','Precordial pain','Necrosis','Increase']
block=set()
for n in BLOCK_NAMES:
    for r in c.execute("select id from terms where lower(en)=?",(n.lower(),)): block.add(r[0])
KEEP={1438}

wd=json.load(open('/tmp/wd_key.json'))
dis_en=set(r[0].lower() for r in c.execute('select en from dis'))
idx={}
for tid,(_,en,ar,syn,cat,ndis,sel) in terms.items():
    keys=[en]+([s for s in re.split(r'[;|]',syn) if s.strip()] if syn else [])
    for k in keys:
        k=common.norm(k)
        if k and ((k not in idx) or (sel,ndis)>(idx[k][1],idx[k][2])): idx[k]=[tid,sel,ndis]
cat_list=[]; unmapped={}
for q in common.INCLUDE:
    v=wd.get(q)
    if not v or not v.get('ar'): continue
    hits={}
    for lab in v['sym']:
        if any(w in lab.lower() for w in common.SKIP_WORDS): continue
        key=lab.strip().lower()
        tid=common.SYN.get(key)
        if tid is None:
            tid=idx.get(common.norm(re.sub(r'\s*\(.*?\)\s*','',lab)),[None])[0]
        if not tid or terms[tid][6]!=1 or tid in block:
            unmapped[lab]=unmapped.get(lab,0)+1; continue
        if tid not in KEEP and terms[tid][1].lower() in dis_en:
            unmapped[lab]=unmapped.get(lab,0)+1; continue
        hits[tid]=lab
    if len(hits)<2: continue
    cat_list.append({'qid':q,'ar':v['ar'],'en':v['en'],'terms':sorted(hits)})

c.execute('ALTER TABLE dis ADD COLUMN kind INTEGER DEFAULT 0')
c.execute('UPDATE dis SET kind=0')
next_id=c.execute('select max(id) from dis').fetchone()[0]+1
rows=[]
for d in cat_list:
    did=next_id; next_id+=1
    c.execute('insert into dis(id,en,ar,src,ext,n,enabled,en_n,ar_n,kind) values(?,?,?,?,?,?,1,?,?,1)',
              (did,d['en'],d['ar'],'WD',d['qid'],len(d['terms']),common.norm(d['en']),common.norm(d['ar'])))
    for t in d['terms']:
        c.execute('insert into ann(term,dis,freq) values(?,?,?)',(t,did,-1))
    d['id']=did; rows.append(d)
touched=set(t for d in cat_list for t in d['terms'])
for t in touched:
    n=c.execute('select count(*) from ann where term=?',(t,)).fetchone()[0]
    c.execute('update terms set ndis=? where id=?',(n,t))
n_dis=c.execute('select count(*) from dis').fetchone()[0]
n_ann=c.execute('select count(*) from ann').fetchone()[0]
meta={'n_dis':str(n_dis),'n_dis_enabled':str(n_dis),'n_ann':str(n_ann),'n_dis_common':str(len(rows)),
      'n_dis_hpo':str(n_dis-len(rows)),
      'common_symptoms_source':'Wikidata P780 (CC0) - https://www.wikidata.org/ ; per-condition QID in dis.ext'}
for k,v in meta.items():
    c.execute('insert into meta(key,value) values(?,?) on conflict(key) do update set value=excluded.value',(k,v))
c.commit(); c.execute('VACUUM'); c.close()
with open(DB,'rb') as f, gzip.open('/tmp/build/assets/disease.db.gz','wb',6) as g: g.write(f.read())
json.dump(rows, open('/tmp/build/common_catalogue.json','w'), ensure_ascii=False, indent=1)
print('conditions', len(rows), 'dis total', n_dis, 'ann total', n_ann)
print('db bytes', os.path.getsize(DB), 'gz bytes', os.path.getsize('/tmp/build/assets/disease.db.gz'))
print('unmapped labels', len(unmapped))
