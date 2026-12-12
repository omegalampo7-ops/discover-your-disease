import re, json, sqlite3, collections, os, sys, datetime

D = os.environ.get('DYD_DATA', '/downloads/')
if not D.endswith('/'): D += '/'
OUT = os.environ.get('DYD_DB', '/tmp/build/assets/disease.db')
NO_OMIM = '--no-omim' in sys.argv

# ---------------- ontology
terms = {}
cur = None
def flush(t):
    if t and t['id']:
        terms[t['id']] = t
for line in open(D + 'hp.obo', encoding='utf-8'):
    line = line.rstrip('\n')
    if line == '[Term]':
        flush(cur)
        cur = {'id': None, 'name': None, 'syn': [], 'isa': [], 'alt': [], 'obs': False, 'def': ''}
        continue
    if cur is None:
        continue
    if line.startswith('id: '):
        cur['id'] = line[4:].strip()
    elif line.startswith('name: '):
        cur['name'] = line[6:].strip()
    elif line.startswith('alt_id: '):
        cur['alt'].append(line[8:].strip())
    elif line.startswith('is_a: '):
        cur['isa'].append(line[6:].split()[0])
    elif line.startswith('is_obsolete: true'):
        cur['obs'] = True
    elif line.startswith('def: '):
        m = re.match(r'def: "(.*?)"', line)
        cur['def'] = m.group(1) if m else ''
flush(cur)

ar = {}
for i, line in enumerate(open(D + 'hp-ar.babelon.tsv', encoding='utf-8')):
    if i == 0:
        continue
    p = line.rstrip('\n').split('\t')
    if len(p) >= 7 and p[3] == 'rdfs:label' and p[4] == 'ar' and p[6] == 'OFFICIAL':
        ar[p[2]] = p[5]

# ---------------- annotations
dis = collections.OrderedDict()
for line in open(D + 'phenotype.hpoa', encoding='utf-8'):
    if line.startswith('#'):
        continue
    p = line.rstrip('\n').split('\t')
    if p[0] == 'database_id' or len(p) < 12:
        continue
    if p[10] != 'P':
        continue
    if p[2] and 'NOT' in p[2].upper():
        continue
    d = dis.setdefault(p[0], {'name': p[1], 'ph': {}})
    d['ph'][p[3]] = p[7]

FREQ_TERM = {'HP:0040280': 100, 'HP:0040281': 90, 'HP:0040282': 55, 'HP:0040283': 17, 'HP:0040284': 2}
def freq_pct(f):
    if not f:
        return -1
    f = f.strip()
    if f in FREQ_TERM:
        return FREQ_TERM[f]
    if f == 'HP:0040285':
        return 0
    m = re.match(r'^(\d+)\s*/\s*(\d+)$', f)
    if m and int(m.group(2)) > 0:
        return max(1, min(100, round(100.0 * int(m.group(1)) / int(m.group(2)))))
    m = re.match(r'^([\d.]+)\s*%$', f)
    if m:
        return max(1, min(100, round(float(m.group(1)))))
    return -1

# ---------------- categories
ROOT = 'HP:0000118'
catids = {t['id']: t['name'] for t in terms.values() if ROOT in t['isa'] and not t['obs']}
CAT_AR = {
    'HP:0000119': 'الكلى والمسالك والجهاز التناسلي',
    'HP:0000152': 'الرأس والرقبة',
    'HP:0000478': 'العين والنظر',
    'HP:0000598': 'الودن والسمع',
    'HP:0000707': 'المخ والأعصاب',
    'HP:0000769': 'الثدي',
    'HP:0000818': 'الغدد والهرمونات',
    'HP:0001197': 'الحمل والولادة',
    'HP:0001507': 'النمو والطول والوزن',
    'HP:0001574': 'الجلد والشعر والأظافر',
    'HP:0001608': 'الصوت والكلام',
    'HP:0001626': 'القلب والدورة الدموية',
    'HP:0001871': 'الدم',
    'HP:0001939': 'الأيض والتمثيل الغذائي',
    'HP:0002086': 'الجهاز التنفسي',
    'HP:0002664': 'الأورام',
    'HP:0002715': 'المناعة',
    'HP:0025031': 'الجهاز الهضمي',
    'HP:0025142': 'أعراض عامة (حرارة، تعب، وجع)',
    'HP:0025354': 'خصائص الخلايا',
    'HP:0033127': 'العضلات والعظام والمفاصل',
    'HP:0040064': 'الأطراف',
    'HP:0045027': 'الصدر والقفص الصدري',
}
def category_of(hp):
    seen = 0
    t = terms.get(hp)
    while t and seen < 30:
        for parent in t['isa']:
            if parent in catids:
                return parent
        t = terms.get(t['isa'][0]) if t['isa'] else None
        seen += 1
    return None

# ---------------- curated Egyptian synonyms (HPO id -> words)
SYN = {
    'HP:0001945': 'سخونية,حرارة,سخونة',
    'HP:0002315': 'صداع,وجع في الراس',
    'HP:0002013': 'ترجيع,استفراغ,قيء',
    'HP:0002014': 'اسهال,نزلة معوية',
    'HP:0002027': 'مغص,وجع في البطن',
    'HP:0012378': 'تعب,اجهاد,خمول',
    'HP:0002321': 'دوخة,دايخ,لفة في الدماغ',
    'HP:0002094': 'ضيق نفس,نهجان,مش قادر اتنفس',
    'HP:0100749': 'وجع في الصدر,الم في الصدر',
    'HP:0000988': 'طفح,حساسية جلدية,بقع',
    'HP:0002829': 'وجع في المفاصل,روماتيزم',
    'HP:0003418': 'وجع في الضهر,الم اسفل الظهر',
    'HP:0001945 ': 'سخونية',
    'HP:0002018': 'غثيان,لوعة,ميل للترجيع',
    'HP:0002019': 'امساك,مش قادر ادخل الحمام',
    'HP:0000622': 'زغللة,تشويش في النظر',
    'HP:0000989': 'هرش,حكة',
    'HP:0000365': 'ضعف السمع,مش سامع كويس',
    'HP:0000360': 'طنين,وش في الودن',
    'HP:0003401': 'تنميل,خدر',
    'HP:0001337': 'رعشة,رجفة',
    'HP:0001250': 'تشنجات,صرع,نوبة',
    'HP:0001279': 'اغماء,غشيان,وقعة',
    'HP:0002076': 'صداع نصفي,شقيقة',
    'HP:0001959': 'عطش,عايز اشرب كتير',
    'HP:0000103': 'تبول كتير,بول كتير',
    'HP:0000790': 'دم في البول',
    'HP:0002573': 'دم في البراز',
    'HP:0000952': 'اصفرار,صفار في العين',
    'HP:0001824': 'نزول وزن,رجعت رفيع',
    'HP:0001962': 'خفقان,قلبي بيدق بسرعة',
    'HP:0000969': 'ورم,تورم,انتفاخ',
    'HP:0001596': 'تساقط الشعر,الشعر بيقع',
    'HP:0002354': 'نسيان,الذاكرة ضعيفة',
    'HP:0000739': 'قلق,توتر',
    'HP:0000716': 'اكتئاب,مزاج وحش',
    'HP:0100785': 'ارق,مش قادر انام',
    'HP:0003326': 'وجع في العضلات,شد عضلي',
    'HP:0012735': 'كحة,سعال',
    'HP:0031417': 'رشح,مناخير بتسيل',
    'HP:0001742': 'زور,انف مسدود',
    'HP:0100518': 'حرقان في البول',
    'HP:0025143': 'رجفة,قشعريرة,برد',
    'HP:0410281': 'حموضة,عسر هضم',
    'HP:0030828': 'تزييق في الصدر,صفير',
    'HP:0000017': 'تبول بالليل',
    'HP:0002248': 'دم في الترجيع',
    'HP:0002249': 'براز اسود',
    'HP:0002105': 'دم مع الكحة',
    'HP:0002301': 'شلل نصفي,ضعف في ناحية',
    'HP:0002381': 'مش قادر اتكلم,فقدان الكلام',
    'HP:0001350': 'كلام متلخبط,بطء في الكلام',
    'HP:0000961': 'زرقة,الشفايف بقت زرقة',
    'HP:0031179': 'تيبس في الرقبة,الرقبة مش بتلف',
    'HP:0000613': 'حساسية للنور,النور بيوجعني',
    'HP:0031589': 'افكار انتحارية,عايز اموت',
}

# ---------------- red flags
RED = [
    ('HP:0100749', 'ألم في الصدر', 'ألم الصدر ممكن يكون من القلب. متستناش.'),
    ('HP:0002094', 'ضيق نفس', 'ضيق النفس الشديد أو المفاجئ محتاج إسعاف.'),
    ('HP:0002105', 'دم مع الكحة', 'دم مع الكحة محتاج فحص عاجل.'),
    ('HP:0002248', 'دم في الترجيع', 'دم في الترجيع علامة نزيف.'),
    ('HP:0002249', 'براز أسود', 'البراز الأسود ممكن يكون نزيف في المعدة.'),
    ('HP:0002301', 'شلل نصفي أو ضعف في ناحية', 'ده ممكن يكون جلطة. الوقت عامل فرق.'),
    ('HP:0002381', 'فقدان القدرة على الكلام', 'ده ممكن يكون جلطة. الوقت عامل فرق.'),
    ('HP:0001350', 'كلام متلخبط', 'ده ممكن يكون جلطة. الوقت عامل فرق.'),
    ('HP:0001279', 'إغماء', 'فقدان الوعي محتاج تقييم فوراً.'),
    ('HP:0001250', 'تشنجات', 'أول تشنج أو تشنج طويل محتاج إسعاف.'),
    ('HP:0000961', 'زرقة في الجلد أو الشفايف', 'نقص أكسجين محتمل.'),
    ('HP:0031179', 'تيبس في الرقبة', 'مع حرارة ممكن يكون التهاب سحايا.'),
    ('HP:0031589', 'أفكار إيذاء النفس', 'كلم حد فوراً واطلب مساعدة. في مصر: 16328 أو 08008880700.'),
]

# ---------------- wikidata arabic names
wd_omim, wd_orph = {}, {}
WD = os.environ.get('DYD_WD', '/tmp/build/wd.json')
if os.path.exists(WD):
    for b in json.load(open(WD))['results']['bindings']:
        if 'omim' in b:
            wd_omim[b['omim']['value']] = b['ar']['value']
        if 'orph' in b:
            wd_orph[b['orph']['value']] = b['ar']['value']

# ---------------- build db
os.makedirs(os.path.dirname(OUT), exist_ok=True)
if os.path.exists(OUT):
    os.remove(OUT)
db = sqlite3.connect(OUT)
db.execute('PRAGMA page_size=4096')
db.execute('CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)')
db.execute('CREATE TABLE cats(id INTEGER PRIMARY KEY, hp TEXT, ar TEXT, en TEXT, n INTEGER)')
db.execute('CREATE TABLE terms(id INTEGER PRIMARY KEY, hp TEXT, en TEXT, ar TEXT, syn TEXT, cat INTEGER, parent INTEGER, ndis INTEGER, selectable INTEGER)')
db.execute('CREATE TABLE dis(id INTEGER PRIMARY KEY, en TEXT, ar TEXT, src TEXT, ext TEXT, n INTEGER, enabled INTEGER)')
db.execute('CREATE TABLE ann(term INTEGER, dis INTEGER, freq INTEGER)')
db.execute('CREATE TABLE red(hp TEXT, title TEXT, note TEXT)')

cat_index = {}
for i, hp in enumerate(sorted(catids)):
    cat_index[hp] = i + 1
    db.execute('INSERT INTO cats VALUES(?,?,?,?,0)', (i + 1, hp, CAT_AR.get(hp, catids[hp]), catids[hp]))

used = collections.Counter()
for d in dis.values():
    for h in d['ph']:
        used[h] += 1

# curated Arabic overrides by exact HPO English name
import ar_over
by_en = {}
for _hp, _t in terms.items():
    by_en.setdefault(_t['name'], _hp)
ARFIX = {}
_unmatched = []
for _name, _lab in ar_over.AR_FIX.items():
    _hp = by_en.get(_name)
    if _hp and _hp in used:
        ARFIX[_hp] = _lab
    else:
        _unmatched.append(_name)
print('AR_FIX applied', len(ARFIX), 'unmatched', len(_unmatched), _unmatched[:20])

term_index = {}
parent_of = {}
rows = []
for i, hp in enumerate(sorted(used)):
    tid = i + 1
    term_index[hp] = tid
    t = terms.get(hp)
    if not t:
        continue
    cat = category_of(hp)
    par = t['isa'][0] if t['isa'] else None
    parent_of[hp] = par
    selectable = 0 if (hp in catids or hp == ROOT) else 1
    rows.append((tid, hp, t['name'], ARFIX.get(hp, ar.get(hp, '')), SYN.get(hp, '').replace('?', '').strip(','),
                 cat_index.get(cat) if cat else None, None, used[hp], selectable))
db.executemany('INSERT INTO terms VALUES(?,?,?,?,?,?,?,?,?)', rows)
# second pass: parent id where parent is itself a shipped term
for r in rows:
    hp = r[1]
    par = parent_of.get(hp)
    if par and par in term_index:
        db.execute('UPDATE terms SET parent=? WHERE id=?', (term_index[par], r[0]))

dis_index = {}
for i, (did, d) in enumerate(dis.items()):
    dis_index[did] = i + 1
    src, ext = did.split(':', 1)
    arname = ''
    if src == 'ORPHA':
        arname = wd_orph.get(ext, '')
    elif src == 'OMIM':
        arname = wd_omim.get(ext, '')
    enabled = 0 if (NO_OMIM and src == 'OMIM') else 1
    db.execute('INSERT INTO dis VALUES(?,?,?,?,?,?,?)',
               (i + 1, d['name'], arname, src, ext, len(d['ph']), enabled))

ann_rows = []
for did, d in dis.items():
    di = dis_index[did]
    for hp, f in d['ph'].items():
        if hp in term_index:
            ann_rows.append((term_index[hp], di, freq_pct(f)))
db.executemany('INSERT INTO ann VALUES(?,?,?)', ann_rows)

for hp, title, note in RED:
    db.execute('INSERT INTO red VALUES(?,?,?)', (hp, title, note))

meta = {
    'app': 'اكتشف مرضك',
    'package': 'com.lampo.discoverdisease',
    'hpo_ontology_version': '2026-09-01',
    'hpo_annotation_version': '2026-09-02',
    'hpo_citation': 'Kohler S, et al. The Human Phenotype Ontology project. Nucleic Acids Res. 2014;42:D966-D974. doi:10.1093/nar/gkt1026',
    'hpo_license': 'HPO project license: https://hpo.jax.org/app/license',
    'ar_labels_source': 'HPO official Arabic translation (hpo-translations, 2026)',
    'orphanet_license': 'Orphanet / Orphadata, CC BY 4.0 - https://www.orphadata.com/',
    'medlineplus': 'MedlinePlus, U.S. National Library of Medicine (links only)',
    'wikidata_license': 'Wikidata, CC0 (Arabic disease display names only)',
    'built': os.environ.get('DYD_BUILD_DATE') or datetime.date.today().isoformat(),
    'n_dis': str(len(dis)),}
# كل رقم في الميتاداتا بيتحسب من الجداول نفسها، مش من عدّاد جانبي بيتنسى
_q = lambda sql: db.execute(sql).fetchone()[0]
meta['n_dis'] = str(_q("SELECT count(*) FROM dis WHERE enabled=1"))
meta['n_dis_enabled'] = str(_q("SELECT count(*) FROM dis WHERE enabled=1"))
# عمود kind بيتضاف في patch_common.py؛ لو لسه مش موجود منسيبش الرقم غلط
_has_kind = any(r[1] == 'kind' for r in db.execute("PRAGMA table_info(dis)"))
if _has_kind:
    meta['n_dis_common'] = str(_q("SELECT count(*) FROM dis WHERE enabled=1 AND kind=1"))
    meta['n_dis_hpo'] = str(_q("SELECT count(*) FROM dis WHERE enabled=1 AND kind<>1"))
meta['n_dis_ar'] = str(_q("SELECT count(*) FROM dis WHERE enabled=1 AND ar IS NOT NULL AND ar<>''"))
meta['n_terms'] = str(_q("SELECT count(*) FROM terms"))
meta['n_terms_pickable'] = str(_q("SELECT count(*) FROM terms WHERE selectable=1"))
meta['n_terms_nolink'] = str(_q("SELECT count(*) FROM terms WHERE COALESCE(selectable,0)<>1"))
meta['n_terms_ar'] = str(_q("SELECT count(*) FROM terms WHERE ar IS NOT NULL AND ar<>''"))
meta['n_ann'] = str(_q("SELECT count(*) FROM ann"))
for k, v in meta.items():
    db.execute('INSERT INTO meta VALUES(?,?)', (k, v))
db.execute('CREATE INDEX idx_ann_term ON ann(term)')
db.execute('CREATE INDEX idx_ann_dis ON ann(dis)')
db.commit()
db.execute('VACUUM')
db.close()

# verify by reading back
db = sqlite3.connect(OUT)
q = lambda s: db.execute(s).fetchone()[0]
print('FILE', OUT, os.path.getsize(OUT), 'bytes')
print('dis', q('SELECT count(*) FROM dis'), 'ann', q('SELECT count(*) FROM ann'), 'terms', q('SELECT count(*) FROM terms'))
print('terms with ar', q("SELECT count(*) FROM terms WHERE ar<>''"), 'dis with ar', q("SELECT count(*) FROM dis WHERE ar<>''"))
print('selectable', q('SELECT count(*) FROM terms WHERE selectable=1'))
print('cats', q('SELECT count(*) FROM cats'), 'red', q('SELECT count(*) FROM red'))
print('red missing arabic:', [r[0] for r in db.execute("SELECT hp FROM red") if r[0] not in ar])
print('red not in terms:', [r[0] for r in db.execute("SELECT hp FROM red") if r[0] not in term_index])
print('syn hits:', q("SELECT count(*) FROM terms WHERE syn<>''"))
print('sample cat counts:', db.execute('SELECT c.ar, count(t.id) FROM cats c JOIN terms t ON t.cat=c.id GROUP BY c.id ORDER BY 2 DESC LIMIT 5').fetchall())
