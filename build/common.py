# -*- coding: utf-8 -*-
"""Build the 'common conditions' layer (Wikidata P780 symptoms, CC0) on top of the HPO index."""
import json, sqlite3, re, unicodedata, sys

def norm(s):
    if not s: return ''
    s = s.lower(); s = unicodedata.normalize('NFKD', s)
    s = ''.join(ch for ch in s if not unicodedata.combining(ch))
    for a,b in [('\u0623','\u0627'),('\u0625','\u0627'),('\u0622','\u0627'),('\u0629','\u0647'),
                ('\u0649','\u064a'),('\u0626','\u064a'),('\u0624','\u0648')]:
        s = s.replace(a,b)
    return s.strip()

# English lay/clinical label -> our HPO term id (verified by hand against the index)
SYN = {
 'chills':7584,'night sweats':7978,'malaise':9587,'cough':7305,'dyspnea':1500,'hemoptysis':1509,
 'chest pain':10583,'nasal congestion':1229,'wheeze':8308,'snoring':7644,'apnea':1508,
 'respiratory failure':2035,'sore throat':7727,'tonsillitis':7727,'runny nose':8640,'sneeze':7556,
 'tinnitus':277,'deafness':281,'headache':1655,'photophobia':465,'neck stiffness':8510,
 'meningism signs':8510,'meningeal syndrome':8510,'nausea':1436,'vomiting':1432,'diarrhea':1433,
 'constipation':1437,'abdominal pain':1443,'abdominal discomfort':1443,'abdominal cramps':8971,
 'epigastric pain':10808,'heartburn':1438,'gastroesophageal reflux':1438,'hematemesis':1614,
 'melena':1615,'gastrointestinal bleeding':1606,'flatulence':9494,'jaundice':728,'ascites':1093,
 'hepatomegaly':1607,'splenomegaly':1231,'lymphadenopathy':1921,'enlargement of lymph nodes':1921,
 'rash':756,'maculopapular rash':10091,'malar rash':7652,'itch':757,'erythema':5896,'petechia':741,
 'vesicle':10733,'blister':4691,'mouth ulcer':131,'oral ulcer':131,'depigmentation':774,
 'urticaria':784,'dry skin':733,'papule':10730,'swelling':743,'edema':743,'anasarka':6779,
 'joint swelling':1025,'joint pain':1996,'muscle pain':2346,'back pain':2410,'bone pain':1875,
 'pelvic pain':9744,'neck pain':8312,'breast lump':9099,'erectile dysfunction':10503,
 'vaginal discharge':9745,'muscle weakness':984,'muscle atrophy':2254,'muscle cramp':2394,
 'spasm':2394,'paralysis':2448,'paresis':2448,'tremor':994,'gait abnormality':963,
 'contracture':9835,'paresthesia':2399,'numbness':2399,'hypoesthesia':9561,'dizziness':1658,
 'vertigo':1658,'tachycardia':1161,'bradycardia':1171,'hypotension':1845,'cyanosis':735,
 'cardiac arrest':1194,'heart arrhythmia':6490,'palpitation':1388,'dehydration':1371,'thirst':1385,
 'polydipsia':1385,'polyuria':86,'polyphagia':1828,'hematuria':601,'dysuria':10408,
 'confusion of consciousness':964,'delirium':8555,'dementia':553,'memory loss that disrupts daily life':1682,
 'confusion with time and space':964,'cognitive dysfunction':10433,'hallucination':562,
 'auditory hallucination':5059,'delusion':570,'psychosis':540,'mania':10588,'depression':545,
 'depressive syndrome':545,'anxiety':563,'irritability':561,'agitation':544,'insomnia':10615,
 'hypersomnia':943,'apathy':565,'hyperactivity':575,'impulsivity':10551,'echolalia':5721,
 'anosmia':338,'ageusia':185,'xerostomia':178,'trismus':173,'dysphagia':1434,'mydriasis':6390,
 'hypoxemia':7069,'visual impairment':376,'diplopia':497,'red eye':7667,'blurred vision':474,
 'conjunctivitis':379,'bleeding':1332,'enanthem':8036,'nasal septal perforation':9441,'nosebleed':317,
 'continuous fever':9431,'intermittent fever':9061,'remittent fever':9061,'undulant fever':1381,
 'low-grade fever':6145,'periodic fever':9061,'malaise ':9587,'saliva secretion':None,
}

# Wikidata QID -> include in the common catalogue
INCLUDE = """Q84263196 Q83319 Q12199 Q154869 Q47790 Q131755 Q30953 Q12090 Q36956 Q156050 Q180266
Q181923 Q11081 Q44727 Q6853 Q38404 Q2840 Q12125 Q12156 Q79793 Q156103 Q12204 Q47912 Q176741
Q41112 Q182155 Q12192 Q12195 Q208414 Q157661 Q128581 Q181257 Q134859 Q48143 Q540571 Q101896
Q29496 Q133823 Q181754 Q221668 Q219223 Q838966 Q124407 Q12152 Q155857 Q1472 Q35869 Q223591
Q221159 Q11088 Q133087 Q179945 Q121041 Q11085 Q172941 Q167178 Q199804 Q188297 Q127724 Q3025883
Q183134 Q42844 Q39222""".split()

# clinical wording we deliberately leave out: it is a finding/sign, not a pickable symptom
SKIP_WORDS = ('symptom','sign','triad','lines','hump')

def build(db_path, out_path, wd_json='/tmp/wd_key.json', min_sym=2):
    c = sqlite3.connect(db_path)
    terms = {r[0]: r for r in c.execute('select id,en,ar,syn,cat,ndis,selectable from terms')}
    idx = {}
    for tid,(_,en,ar,syn,cat,ndis,sel) in terms.items():
        keys = [en] + ([s for s in re.split(r'[;|]', syn) if s.strip()] if syn else [])
        for k in keys:
            k = norm(k)
            if k and ((k not in idx) or (sel,ndis) > (idx[k][1],idx[k][2])): idx[k] = [tid,sel,ndis]
    dis_en = set(r[0].lower() for r in c.execute('select en from dis'))
    wd = json.load(open(wd_json))
    cat, unmapped = [], {}
    for q in INCLUDE:
        v = wd.get(q)
        if not v or not v.get('ar'): 
            print('MISSING wd data', q); continue
        hits = {}
        for lab in v['sym']:
            if any(w in lab.lower() for w in SKIP_WORDS): continue
            key = lab.strip().lower()
            tid = SYN.get(key)
            if tid is None:
                tid = idx.get(norm(re.sub(r'\s*\(.*?\)\s*','',lab)), [None])[0]
            if tid and terms[tid][6] == 1:
                hits[tid] = lab
            else:
                unmapped.setdefault(lab, 0); unmapped[lab] += 1
        for t in list(hits):
            if terms[t][1].lower() in dis_en: del hits[t]
        if len(hits) < min_sym:
            print('TOO FEW', q, v['en'], len(hits)); continue
        cat.append({'qid':q,'ar':v['ar'],'en':v['en'],'terms':sorted(hits),'src':{t:hits[t] for t in hits}})
    print('conditions kept', len(cat))
    print('unmapped labels', len(unmapped))
    return c, terms, cat, unmapped

if __name__ == '__main__':
    c, terms, cat, unmapped = build('assets/disease.db', 'x')
    for d in cat:
        print(f"{d['qid']:10s} {len(d['terms'])} {d['ar']} | {d['en']}")
        print('     ', '; '.join(f"{terms[t][2]}" for t in d['terms']))
    print('--- unmapped ---')
    print('; '.join(f'{k}({v})' for k,v in sorted(unmapped.items(), key=lambda x:-x[1])[:80]))
