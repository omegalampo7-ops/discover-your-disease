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
EXCL=set([(q,l) for q,l in [
 ('Q12152','swelling'),('Q12192','snoring'),('Q12199','kaposi sarcoma'),
 ('Q84263196','erectile dysfunction'),('Q156103','heartburn'),('Q83319','delusion'),
 ('Q47790','risus sardonicus'),('Q36956','lagophthalmos'),('Q131755','aphasia'),
 ('Q29496','angina pectoris')]])

wd=json.load(open('/tmp/wd_key.json'))
dis_en=set(r[0].lower() for r in c.execute('select en from dis'))
idx={}
for tid,(_,en,ar,syn,cat,ndis,sel) in terms.items():
    keys=[en]+([s for s in re.split(r'[;|]',syn) if s.strip()] if syn else [])
    for k in keys:
        k=common.norm(k)
        if k and ((k not in idx) or (sel,ndis)>(idx[k][1],idx[k][2])): idx[k]=[tid,sel,ndis]


# ---- official-source layer: US government pages, public domain. Curated by hand from the page text.
GOV = [
 dict(src='CDC', ext='https://www.cdc.gov/stroke/signs-symptoms/', qid='Q12202',
      en='stroke', ar='\u0633\u0643\u062a\u0629 \u062f\u0645\u0627\u063a\u064a\u0629',
      terms=[963,1658,376,949,2399,5789,964,1700,942,1655]),
 dict(src='CDC', ext='https://www.cdc.gov/epilepsy/about/', qid='Q41571',
      en='epilepsy', ar='\u0635\u0631\u0639',
      terms=[934,964,7702,6149,2770]),
 dict(src='CDC', ext='https://www.cdc.gov/emotional-well-being/managing-difficult-emotions/sadness-depression.html', qid='Q42844',
      en='major depressive disorder', ar='\u0627\u0636\u0637\u0631\u0627\u0628 \u0627\u0643\u062a\u0626\u0627\u0628\u064a',
      terms=[545,2790,10615,561,542,7037,10433,1682,8719]),
 dict(src='NIDDK', ext='https://www.niddk.nih.gov/health-information/kidney-disease/chronic-kidney-disease-ckd/what-is-chronic-kidney-disease', qid='Q736715',
      en='chronic kidney disease', ar='\u0645\u0631\u0636 \u0627\u0644\u0643\u0644\u0649 \u0627\u0644\u0645\u0632\u0645\u0646',
      terms=[743,2790,1436,1432,7037,10615,10433,79,757,2399,733,1283,2394,10583,1500]),
 dict(src='NIDDK', ext='https://www.niddk.nih.gov/health-information/liver-disease/cirrhosis/symptoms-causes', qid='Q147778',
      en='liver cirrhosis', ar='\u062a\u0634\u0645\u0639 \u0627\u0644\u0643\u0628\u062f',
      terms=[7037,984,757,2790,1283,1435,1443,2254,2394,751,1332,964,10433,1682,1606,743,1093,10168,728]),
 dict(src='NHLBI', ext='https://www.nhlbi.nih.gov/health/sleep-apnea/symptoms', qid='Q213600',
      en='sleep apnea', ar='\u0627\u0646\u0642\u0637\u0627\u0639 \u0627\u0644\u0646\u0641\u0633 \u0627\u0644\u0646\u0648\u0645\u064a',
      terms=[1508,7686,943,178,7037,1655,10615,10503,12]),
 dict(src='NHLBI', ext='https://www.nhlbi.nih.gov/health/anemia/iron-deficiency-anemia', qid='Q954674',
      en='iron deficiency anemia', ar='\u0641\u0642\u0631 \u0627\u0644\u062f\u0645 \u0627\u0644\u0646\u0627\u062c\u0645 \u0639\u0646 \u0639\u0648\u0632 \u0627\u0644\u062d\u062f\u064a\u062f',
      terms=[7037,1500,10583,1658,9591,753]),
 dict(src='NIAMS', ext='https://www.niams.nih.gov/health-topics/osteoporosis', qid='Q165328',
      en='osteoporosis', ar='\u0647\u0634\u0627\u0634\u0629 \u0627\u0644\u0639\u0638\u0627\u0645',
      terms=[2410,1980,1954]),
 dict(src='NEI', ext='https://www.nei.nih.gov/eye-health-information/eye-conditions-and-diseases/glaucoma', qid='Q159701',
      en='glaucoma', ar='\u0632\u0631\u0642',
      terms=[4659,433,10725,1436,7667,474,470]),
]

cat_list=[]; unmapped={}
for q in common.INCLUDE:
    v=wd.get(q)
    if not v or not v.get('ar'): continue
    hits={}
    for lab in v['sym']:
        if any(w in lab.lower() for w in common.SKIP_WORDS): continue
        if (q, lab.strip().lower()) in EXCL: unmapped[lab]=unmapped.get(lab,0)+1; continue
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
for g in GOV:
    did=next_id; next_id+=1
    c.execute('insert into dis(id,en,ar,src,ext,n,enabled,en_n,ar_n,kind) values(?,?,?,?,?,?,1,?,?,1)',
              (did,g['en'],g['ar'],g['src'],g['ext'],len(g['terms']),common.norm(g['en']),common.norm(g['ar'])))
    for t in g['terms']:
        assert terms[t][6]==1, ('not selectable', t)
        c.execute('insert into ann(term,dis,freq) values(?,?,?)',(t,did,-1))
    cat_list.append(dict(g, id=did))

# --- second label pass: clear machine-translation errors (2.3)
AR_FIX2={
 1779:'نمط صرعي في رسم المخ (هايبساريثميا)',
 1870:'عظام دودية في دروز الجمجمة',
 632:'قصور الغدة الجار درقية',
 644:'فرط نشاط الغدة الجار درقية',
 4765:'فرط نشاط الغدة الجار درقية الأولي',
 651:'قصور الغدة الجار درقية الكاذب',
 6849:'فرط تنسج الكريات الحمراء',
 6850:'نقص تنسج الكريات الحمراء',
 7444:'التهاب موضع تطعيم BCG',
 2155:'تشوه ماديلونج (تشوه في الرسغ)',
 7064:'بدء مبكر لنشاط الغدة الكظرية',
 660:'خلل في محور الوطاء والغدة النخامية',
 6543:'الغدة النخامية الخلفية في موضع شاذ',
 3326:'عدم تخلق الغدة الصعترية (التيموس)',
 3631:'نقص تنسج الغدة الدرقية',
 1160:'قلب رئوي (تضخم القلب الأيمن بسبب مرض رئوي)',
 6021:'اتساع حوض الكلية الجنيني',
 3181:'الرجوع الوريدي الرئوي الشاذ الكامل',
 3987:'إطالة مركب QRS',
 2208:'نقص شامل في الغلوبولين المناعي',
 8287:'ارتفاع مستوى الببتيد C',
 10472:'انحناء الجذع للأمام (كامبتوكورميا)',
 7434:'استمرار فيروس EBV في الدم',
 1170:'جذع شرياني مشترك',
 10268:'تشوه شرياني وريدي',
 1395:'التهاب الكلية الأنبوبي الخلالي',
 4354:'الثعلبة الشاملة',
 76:'ضمور الكلية (نفرونوفثيسيس)',
 1477:'نوبة توترية ارتجاجية ثنائية الجانب',
 4298:'نوبة توترية ارتجاجية ثنائية الجانب ببداية بؤرية',
 7616:'نوبة توترية ارتجاجية ثنائية الجانب ببداية معممة',
 4311:'نوبة بؤرية',
 9553:'رقة الجسم الثفني',
 953:'شكل غير طبيعي للجسم الثفني',
 4320:'ضمور الجسم الثفني',
 4144:'خلل تنسج الجسم الثفني',
 989:'غياب الحاجز الشفاف',
 10584:'انخماص الرئة (انخماص)',
 787:'ورم وعائي دموي',
 426:'التهاب مشيمي شبكي (كولوبوما)',
 1978:'التواء المفاصل المتعدد الخلقي',
 1133:'كلام أنفي (خنف)',
 1282:'إبهام القدم الأروح (انحراف إبهام القدم)',
 2416:'نقص الميلين في الجهاز العصبي المركزي',
 4285:'فقدان الميالين في الجهاز العصبي المركزي',
 845:'جفاف القرنية والملتحمة',
 2057:'فرط بيليروبين الدم المترافق',
 410:'حثل المخاريط والقضبان',
 4310:'التصلب الجانبي الضموري',
 4269:'ضمور العضلات الشوكي',
 2004:'خلل في العضلة العاصرة للمثانة',
 848:'اختلاف لون القزحية',
 619:'قصور الغدد التناسلية المرتفع بالغونادوتروبين',
 2734:'انخفاض تركيز الغلوبولين المناعي IgG في الدم',
 2013:'انخفاض تركيز الغلوبولين المناعي IgM في الدم',
 2284:'زيادة تركيز الغلوبولين المناعي IgG في الدم',
 1966:'التهابات متكررة في الجهاز التنفسي السفلي',
 2029:'انقطاع النفس الانسدادي النومي',
 4752:'ارتفاع متوسط في الكرياتين كيناز',
 10035:'نشاط غير طبيعي للكرياتين كيناز في الدم',
 4842:'انخفاض نشاط المركب الرابع في الميتوكوندريا',
 6670:'انخفاض نشاط المركب الثالث في الميتوكوندريا',
 383:'بطء حركات العين السكادية',
 6494:'عيب الحاجز البطيني حول الغشاء',
 1186:'عيب الحاجز الأذيني الثانوي',
 1250:'قدم فحجاء ثنائية (قدم مخروطية)',
 4465:'خطوط راحية مستعرضة مفردة في الكفين',
 50:'نقص تنسج الشفرين الكبيرين',
 813:'عدم تخلق الجلد الخلقي',
 4395:'احمرار جلدي سُمّاكي خلقي غير فقاعي',
 629:'نقص سكر الدم مع فرط الأنسولين',
 105:'فقدان الصوديوم عبر الكلى',
 1721:'علامة الضرس في التصوير بالرنين المغناطيسي',
 7644:'شخير',
 8308:'صفير في الصدر',
 10725:'ألم في العين',
 8719:'أفكار إيذاء النفس أو الانتحار',
 498:'رؤية مزدوجة (الشفع)',
 277:'طنين في الأذن',
 8036:'طفح داخلي في الفم (إينانثيما)',
 8550:'اختلال التذوق',
 6779:'تورم عام بالجسم (أناساركا)',
 173:'تشنج الفك (تريزموس)',
 1828:'جوع مفرط وأكل زائد',
 1044:'تليف كبدي مجهري',
 1501:'انتفاخ الرئة (إمفيزيما)',
 1170:'جذع شرياني مشترك',
 2192:'رسم قلب غير طبيعي',
}
import re as _re
def _dedupe(txt):
    w=txt.split()
    out=[]
    for x in w:
        if out and x==out[-1]: continue
        out.append(x)
    return ' '.join(out)
AR_FIX3={762: 'الورم الوعائي الشعري الوجهي', 2002: 'انشقاق المثانة', 2464: 'قصر القامة البسيط', 2929: 'ثنية أخمصية طولية عميقة', 2960: 'تسرع القلب فوق البطيني', 3554: 'محدودية بسط المرفق وبطح الساعد', 3562: 'التحام عظام المشط الرابع والخامس', 3584: 'تأخر تهوئة النتوء الخشائي', 3691: 'التحام السلاميات القريب في الأصابع', 3777: 'القاطع المركزي الفكي الأوسط المنفرد', 3820: 'عظام طويلة شديدة الأنبوبية', 4037: 'الساركوما العضلية الملساء الجلدية', 4046: 'سرطان الخلايا الكلوية ذو الخلايا الصافية', 4048: 'الورم الشحمي العضلي الوعائي الكلوي', 4210: 'قيلة دماغية أنفية حجاجية', 4271: 'القيلة النخاعية السحائية القذالية', 4329: 'غياب خلقي موضعي للجلد', 4417: 'نقص وفرط تصبغ بقعي', 4571: 'التهاب القزحية والجسم الهدبي غير الحبيبي', 4727: 'عظم العقب ثنائي الأجزاء', 4756: 'تضخم خلايا قشرة الكظر', 4782: 'توسع الأوعية اللمفية في الغدة الدرقية', 4856: 'تعظم رسغي غير طبيعي', 4936: 'ضيق بين السويقات الصدري القطني', 5143: 'الحثل العضلي الكتفي العضدي', 5193: 'اللسان في وضع خلفي', 5240: 'مشاش كاذب في عظم المشط', 5386: 'شعرانية قطنية عجزية', 5406: 'سلاميات اليد مثلثة الشكل', 5536: 'عدم تخلق عظم المشط الثاني', 5538: 'عدم تخلق عظم المشط الثالث', 5540: 'عدم تخلق عظم المشط الرابع', 5542: 'عدم تخلق عظم المشط الخامس', 5859: 'وحمة لهبية في الجفن', 5886: 'شذوذ جيبي شعري عجزي عصعصي', 5888: 'عود وريدي رئوي شاذ', 5978: 'ورم لمفي كيسي جنيني', 6414: 'تنكس زجاجي شبكي ثلجي', 6679: 'انخفاض يورات البول', 6702: 'انعدام النطف غير الانسدادي', 7060: 'تكلس كلوي نخاعي', 7061: 'تكلس كلوي قشري', 7113: 'تيبس المفصل الصدغي الفكي', 7114: 'طقطقة المفصل الصدغي الفكي', 7301: 'الغدة النخامية الأمامية المنتبذة', 7668: 'احتقان سطحي فوق الصلبة', 7799: 'توسع الشعيرات حول الأظافر', 8111: 'ولادة مهبلية بعد القيصرية', 8112: 'فرط السلاميات في الأصابع', 8460: 'التهاب الأصابع', 8461: 'التهاب أصابع القدم', 8662: 'ورم كيسي عرقي', 9103: 'تليف حول الكبيبات', 9202: 'نوبات حركية بؤرية متكررة', 9347: 'رئة يمنى ثنائية الفص', 9505: 'قصبة رغامية', 9824: 'تجويف حقي ثلاثي الشعب', 9916: 'تكوّن فجوات في الخلايا الكيراتينية', 10580: 'ضخامة أصابع اليد', 10783: 'قيلة سحائية قطنية عجزية', 10966: 'نقص البرولين في الدم', 11035: 'إيجابية الأجسام المضادة للديسموغلين-1', 11042: 'إيجابية الأجسام المضادة لـLABD97', 11239: 'ارتفاع نسبة الألدوستيرون إلى الرينين', 11420: 'خلع المفصل الصدغي الفكي', 11472: 'تسمك قشرة الترقوة'}
import collections as _col
STOPWORDS_TRAILING={'من','في','أو','على','مع','إلى','عن','و','ال','ثم','بين','خلال','بعد','قبل'}
def _trim_trailing_dup(txt):
    if '/' in txt or ' أو ' in txt: return txt
    w=txt.split()
    if len(w)<3: return txt
    cnt=_col.Counter(w)
    if w[-1] in [k for k,v in cnt.items() if v>1] and w[-2] not in STOPWORDS_TRAILING:
        return ' '.join(w[:-1])
    return txt
for tid,txt in AR_FIX3.items():
    c.execute('update terms set ar=? where id=?',(txt,tid))
for tid,txt in AR_FIX2.items():
    c.execute('update terms set ar=? where id=?',(txt,tid))
def _trim_trailing_phrase(txt):
    if '/' in txt or ' أو ' in txt: return txt
    w=txt.split()
    if len(w)<4: return txt
    head, tail = w[:-2], w[-2:]
    for i in range(len(head)-1):
        if head[i:i+2]==tail and (i==0 or head[i-1] not in STOPWORDS_TRAILING):
            return ' '.join(head)
    return txt
for tid,ar in c.execute("select id,ar from terms where ar<>''").fetchall():
    d=_trim_trailing_phrase(_trim_trailing_dup(_dedupe(ar)))
    if d!=ar: c.execute('update terms set ar=? where id=?',(d,tid))
AR_FIX={433:'\u0628\u0642\u0639\u0629 \u0639\u0645\u064a\u0627\u0621 \u0641\u064a \u0645\u062c\u0627\u0644 \u0627\u0644\u0646\u0638\u0631',
        9591:'\u0628\u0631\u0648\u062f\u0629 \u0627\u0644\u0623\u0637\u0631\u0627\u0641',
        1980:'\u062a\u0642\u0648\u0633 \u0627\u0644\u0638\u0647\u0631 (\u062d\u062f\u0628\u0629)',
        1954:'\u0643\u0633\u0648\u0631 \u0645\u062a\u0643\u0631\u0631\u0629',
        7702:'\u0627\u0644\u062a\u062d\u062f\u064a\u0642 \u0641\u064a \u0627\u0644\u0641\u0631\u0627\u063a',
        6149:'\u0646\u0648\u0628\u0629 \u063a\u064a\u0627\u0628 (\u0633\u0631\u062d\u0627\u0646 \u0642\u0635\u064a\u0631)',
        2770:'\u0627\u0646\u062e\u0641\u0627\u0636 \u0645\u0633\u062a\u0648\u0649 \u0627\u0644\u0648\u0639\u064a',
        10168:'\u0628\u0648\u0644 \u063a\u0627\u0645\u0642 \u0627\u0644\u0644\u0648\u0646',
        751:'\u0633\u0647\u0648\u0644\u0629 \u0638\u0647\u0648\u0631 \u0627\u0644\u0643\u062f\u0645\u0627\u062a',
        4659:'\u0641\u0642\u062f\u0627\u0646 \u0645\u062c\u0627\u0644 \u0627\u0644\u0631\u0624\u064a\u0629 \u0627\u0644\u062c\u0627\u0646\u0628\u064a',
        10725:'\u0623\u0644\u0645 \u0641\u064a \u0627\u0644\u0639\u064a\u0646'}
for tid,txt in AR_FIX.items():
    c.execute('update terms set ar=? where id=?',(txt,tid))
touched=set(t for d in cat_list for t in d['terms'])
for t in touched:
    n=c.execute('select count(*) from ann where term=?',(t,)).fetchone()[0]
    c.execute('update terms set ndis=? where id=?',(n,t))
n_dis=c.execute('select count(*) from dis').fetchone()[0]
n_ann=c.execute('select count(*) from ann').fetchone()[0]
meta={'n_dis':str(n_dis),'n_dis_enabled':str(n_dis),'n_ann':str(n_ann),'n_dis_common':str(len(rows)),
      'n_dis_hpo':str(n_dis-len(rows)),
      'common_symptoms_source':'Wikidata P780 (CC0) - https://www.wikidata.org/ ; per-condition QID in dis.ext',
      'gov_source_note':'CDC / NIDDK / NHLBI / NIAMS / NEI (U.S. government, public domain) - full page URL in dis.ext'}
for k,v in meta.items():
    c.execute('insert into meta(key,value) values(?,?) on conflict(key) do update set value=excluded.value',(k,v))
c.commit(); c.execute('VACUUM'); c.close()
with open(DB,'rb') as f, gzip.open('/tmp/build/assets/disease.db.gz','wb',6) as g: g.write(f.read())
json.dump(rows, open('/tmp/build/common_catalogue.json','w'), ensure_ascii=False, indent=1)
print('conditions', len(rows), 'dis total', n_dis, 'ann total', n_ann)
print('db bytes', os.path.getsize(DB), 'gz bytes', os.path.getsize('/tmp/build/assets/disease.db.gz'))
print('unmapped labels', len(unmapped))
