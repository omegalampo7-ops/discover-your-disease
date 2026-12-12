#!/usr/bin/env python3
"""يبني assets/idx.bin — فهرس ثنائي مُسبق البناء بيتقرا من جوه الـAPK على طول.

مفيش نسخ ولا فك ضغط ولا بناء وقت التشغيل: التطبيق بيفتح الملف من الـAPK
ويقرا الشريحة اللي محتاجها بالبايت.
"""
import sqlite3, struct, unicodedata, os, sys, time

DB = os.environ.get('DYD_DB', '/tmp/build/assets/disease.db')
OUT = os.environ.get('DYD_IDX', '/tmp/build/app/assets/idx.bin')
MAGIC = 0x44594431   # "DYD1"
VERSION = 2
NSEC = 48
SEP = '\x01'   # فاصل جوّه نص البحث: بايت مش بيفصل النص عند القراية


def norm(s):
    if not s:
        return ''
    s = s.lower()
    s = unicodedata.normalize('NFKD', s)
    s = ''.join(ch for ch in s if unicodedata.category(ch) not in ('Mn', 'Mc', 'Me'))
    for a, b in (('أ', 'ا'), ('إ', 'ا'), ('آ', 'ا'), ('ة', 'ه'), ('ى', 'ي'), ('ئ', 'ي'), ('ؤ', 'و')):
        s = s.replace(a, b)
    return s.strip()


def is_arabic(s):
    return any('\u0600' <= ch <= '\u06ff' for ch in (s or ''))


def cmp_names(a, b):
    aa, ab = is_arabic(a), is_arabic(b)
    if aa != ab:
        return -1 if aa else 1
    c = (norm(a) > norm(b)) - (norm(a) < norm(b))
    if c:
        return c
    return (a.lower() > b.lower()) - (a.lower() < b.lower())


class Blob:
    def __init__(self):
        self.buf = bytearray()
        self.offs = []
        self.index = {}

    def add(self, s):
        if s is None:
            self.offs.append(-1)
            return -1
        if s in self.index:
            self.offs.append(self.index[s])
            return self.index[s]
        self.index[s] = len(self.buf)
        self.offs.append(len(self.buf))
        self.buf += s.encode('utf-8') + b'\x00'
        return self.index[s]


def i32(vals):
    return struct.pack('<%di' % len(vals), *vals)


def i8(vals):
    return bytes((v + 256) % 256 for v in vals)


def u16(vals):
    return struct.pack('<%dH' % len(vals), *vals)


def main():
    t0 = time.time()
    db = sqlite3.connect(DB)
    c = db.cursor()
    meta = dict(c.execute("SELECT key, value FROM meta").fetchall())

    terms = c.execute("SELECT id, hp, en, ar, syn, cat, parent, ndis, selectable FROM terms ORDER BY id").fetchall()
    max_term = max(r[0] for r in terms)
    nT = max_term + 1
    parent = [0] * nT
    cat = [0] * nT
    ndis = [0] * nT
    flags = [0] * nT
    name = Blob(); name_off = [0] * nT
    en_b = Blob(); en_off = [0] * nT
    nrm = Blob(); nrm_off = [0] * nT
    hp_to_id = {}
    for tid, hp, en, ar, syn, ct, pa, nd, sel in terms:
        parent[tid] = pa or 0
        cat[tid] = ct or 0
        ndis[tid] = nd or 0
        flags[tid] = 1 if sel else 0
        name_off[tid] = name.add(ar if ar else en)
        en_off[tid] = en_b.add(en)
        nrm_off[tid] = nrm.add(norm(ar) + SEP + norm(en) + SEP + norm(syn))
        if hp:
            hp_to_id[hp] = tid

    # annotations by term, and by disease
    ann = c.execute("SELECT term, dis, freq FROM ann").fetchall()
    by_term = {}
    by_dis = {}
    for t, d, f in ann:
        by_term.setdefault(t, []).append((d, f))
        by_dis.setdefault(d, []).append((t, f))
    term_start = [0] * (nT + 1)
    a_term_dis = []
    a_term_freq = []
    for t in range(nT):
        rows = sorted(by_term.get(t, []))
        term_start[t] = len(a_term_dis)
        for d, f in rows:
            a_term_dis.append(d)
            a_term_freq.append(f)
    term_start[nT] = len(a_term_dis)

    dis = c.execute("SELECT id, en, ar, src, ext, n, kind FROM dis WHERE enabled=1 ORDER BY id").fetchall()
    # الأرقام في الميتاداتا بتتحسب من الصفوف اللي بتتكتب فعلاً، مش من رقم حد كتبه بإيده
    n_common = sum(1 for r in dis if r[6] == 1)
    meta['n_dis'] = str(len(dis))
    meta['n_dis_enabled'] = str(len(dis))
    meta['n_dis_common'] = str(n_common)
    meta['n_dis_hpo'] = str(len(dis) - n_common)
    meta['n_dis_ar'] = str(sum(1 for r in dis if r[2]))
    meta['n_terms'] = str(len(terms))
    meta['n_terms_pickable'] = str(sum(1 for r in terms if r[8]))
    meta['n_terms_nolink'] = str(sum(1 for r in terms if not r[8]))
    meta['n_terms_ar'] = str(sum(1 for r in terms if r[3]))
    meta['n_ann'] = str(len(ann))
    max_dis = max(r[0] for r in dis)
    nD = max_dis + 1
    d_name = Blob(); d_name_off = [-1] * nD
    d_ar = Blob(); d_ar_off = [-1] * nD
    d_ext = Blob(); d_ext_off = [-1] * nD
    d_src = Blob(); d_src_off = [-1] * nD
    d_n = [0] * nD
    d_kind = [0] * nD
    d_norm = Blob(); d_norm_off = [-1] * nD
    dis_rows = []
    for did, en, ar, src, ext, n, kind in dis:
        label = ar if ar else en
        # خانة الاسم الإنجليزي تبقى الاسم الإنجليزي الحقيقي — زمان كانت بتتكتب فيها التسمية
        # (يعني العربي لو موجود)، فالتطبيق كان بيطبع الاسم مرتين على ٣٬١٣٥ مرض.
        d_name_off[did] = d_name.add(en if en else label)
        d_ar_off[did] = d_ar.add(ar if ar else None)
        d_ext_off[did] = d_ext.add(ext)
        d_src_off[did] = d_src.add(src)
        d_n[did] = n
        d_kind[did] = kind
        d_norm_off[did] = d_norm.add(norm(label) + SEP + norm(en))
        dis_rows.append((did, label))
    dis_start = [0] * (nD + 1)
    a_dis_term = []
    a_dis_freq = []
    for did in range(nD):
        rows = sorted(by_dis.get(did, []))
        dis_start[did] = len(a_dis_term)
        for t, f in rows:
            a_dis_term.append(t)
            a_dis_freq.append(f)
    dis_start[nD] = len(a_dis_term)

    cats = c.execute("SELECT id, ar, en, n FROM cats ORDER BY id").fetchall()
    cat_blob = Blob()
    cat_id, cat_n, cat_ar, cat_en = [], [], [], []
    cat_counts = {}
    for tid, hp, en, ar, syn, ct, pa, nd, sel in terms:
        if sel:
            cat_counts[ct] = cat_counts.get(ct, 0) + 1
    for cid, ar, en, n in cats:
        cat_id.append(cid); cat_n.append(cat_counts.get(cid, 0))
        cat_ar.append(cat_blob.add(ar)); cat_en.append(cat_blob.add(en))

    red = c.execute("SELECT hp, title, note FROM red").fetchall()
    red_blob = Blob()
    red_term, red_note = [], []
    for hp, title, note in red:
        tid = hp_to_id.get(hp)
        if tid is None:
            continue
        red_term.append(tid); red_note.append(red_blob.add(note))

    meta_blob = Blob()
    mkeys = sorted(meta.keys())
    mk = [meta_blob.add(k) for k in mkeys]
    mv = [meta_blob.add(meta[k]) for k in mkeys]

    order = [did for did, label in sorted(dis_rows, key=lambda r: _Key(r[1]))]

    # ترتيب عرض الأعراض: اللي بيظهر في أمراض أكتر الأول (الأكثر شيوعاً في المصدر)
    term_order = [tid for tid in range(1, nT) if flags[tid] & 1]
    term_order.sort(key=lambda t: (-ndis[t], t))

    secs = {
        0: i32(parent),
        1: i32(cat),
        2: i32(ndis),
        3: bytes(flags),
        4: i32(name_off), 5: bytes(name.buf),
        6: i32(en_off), 7: bytes(en_b.buf),
        8: i32(nrm_off), 9: bytes(nrm.buf),
        10: i32(term_start), 11: u16(a_term_dis), 12: i8(a_term_freq),
        13: i32(dis_start), 14: u16(a_dis_term), 15: i8(a_dis_freq),
        16: i32(d_name_off), 17: bytes(d_name.buf),
        18: i32(d_ar_off), 19: bytes(d_ar.buf),
        20: i32(d_ext_off), 21: bytes(d_ext.buf),
        22: i32(d_src_off), 23: bytes(d_src.buf),
        24: i32(d_n), 25: bytes(d_kind),
        26: i32(d_norm_off), 27: bytes(d_norm.buf),
        28: i32(cat_id), 29: i32(cat_n), 30: i32(cat_ar), 31: i32(cat_en), 32: bytes(cat_blob.buf),
        33: i32(red_term), 34: i32(red_note), 35: bytes(red_blob.buf),
        36: i32(mk), 37: i32(mv), 38: bytes(meta_blob.buf),
        39: i32(order),
        40: i32(term_order),
    }

    head = struct.pack('<6i', MAGIC, VERSION, nT, nD, len(a_term_dis), len(dis_rows))
    head += struct.pack('<i', len(cat_id)) + struct.pack('<i', len(red_term)) + struct.pack('<i', len(mkeys))
    table_len = NSEC * 8
    body = bytearray()
    base = len(head) + table_len
    table = bytearray()
    for i in range(NSEC):
        data = secs.get(i, b'')
        table += struct.pack('<2i', base + len(body), len(data))
        body += data
    with open(OUT, 'wb') as f:
        f.write(head)
        f.write(table)
        f.write(body)
    print('terms', nT - 1, 'dis', len(dis_rows), 'ann', len(a_term_dis),
          'cats', len(cat_id), 'red', len(red_term), 'meta', len(mkeys))
    print('idx.bin', os.path.getsize(OUT), 'bytes in %.1fs' % (time.time() - t0))
    # sanity: sizes of the big sections
    for i, nm in ((9, 'termNormBlob'), (5, 'termNameBlob'), (17, 'disNameBlob'), (11, 'annTermDis'), (14, 'annDisTerm')):
        print('  %-14s %8.0f KB' % (nm, len(secs[i]) / 1024.0))


def _Key(s):
    # ترتيب أبجدي زي Core.compareNames: عربي الأول، وبعدين تطبيع
    return (0 if is_arabic(s) else 1, norm(s), s.lower())


if __name__ == '__main__':
    main()
