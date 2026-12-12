package com.lampo.discoverdisease;

import android.content.Context;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * الفهرس الأوفلاين: ملف ثنائي مُسبق البناء جوّه الـAPK، بيتقرا بالبايت على طول.
 *
 * مفيش نسخ ولا فك ضغط ولا بناء وقت التشغيل، ومفيش تحميل لكل حاجة في الذاكرة:
 * الفتح بيقرا شجرة الأعراض (أرقام) بس، والقائمة بتتجاب صفحة صفحة، والأمراض
 * المرتبطة بتتحسب وقت ما تدوس «شوف النتيجة».
 */
public class Store {

    public static class Term {
        public int id;
        public String hp, en, ar, syn;
        public int cat, ndis, parent;
        public boolean selectable;
        public String label() {
            if (ar == null || ar.trim().isEmpty()) return en;
            if (Core.arabicNameTooShort(ar)) return en;      // عرض عربي مفهوم جواه رقم بيفضل عربي
            return ar;
        }

        /** الاسم الإنجليزي تحت العربي — بيتخفي لو مكرر أو فيه حروف عربية. */
        public String enSub() {
            if (en == null || en.trim().isEmpty()) return "";
            if (Core.isArabic(en)) return "";
            if (ar != null && !ar.trim().isEmpty() && ar.trim().equalsIgnoreCase(en.trim())) return "";
            if (Core.arabicNameTooShort(ar)) return "";
            return en;
        }
    }

    public static class Cat {
        public int id, n;
        public String ar, en;
    }

    public static class Disease {
        public int id, n, kind;
        public String en, ar, src, ext;
        /** الاسم اللي بيتعرض: العربي لو نضيف، وإلا الإنجليزي (العربي المكسور مش بيتعرض كعنوان). */
        public String label() {
            if (ar == null || ar.trim().isEmpty()) return en;
            if (Core.arabicNameDirty(ar)) return en;
            return ar;
        }
        public boolean common() { return kind == 1; }
        public String kindLabel() { return kind == 1 ? "حالة شائعة" : "نوع نادر"; }

        /** الاسم الإنجليزي اللي يتعرض تحت العربي — بيتخفي لو مكرر أو فيه حروف عربية. */
        public String enSub() {
            if (en == null || en.trim().isEmpty()) return "";
            if (Core.isArabic(en)) return "";
            if (ar != null && !ar.trim().isEmpty() && ar.trim().equalsIgnoreCase(en.trim())) return "";
            if (Core.arabicNameDirty(ar)) return "";      // العنوان بقى إنجليزي، فمفيش سطر تاني
            return en;
        }

        /** سطر المصدر من غير تكرار: «OMIM:612227» بدل «OMIM · OMIM:612227». */
        public String sourceLine() {
            String lab = srcLabel();
            if (ext == null || ext.trim().isEmpty()) return lab;
            String id = src + ":" + ext;
            if (lab.equalsIgnoreCase(src) || id.startsWith(lab + ":")) return id;
            return lab + " · " + id;
        }
        public String srcLabel() {
            if ("WD".equals(src)) return "حالات شائعة — ويكيداتا";
            if ("CDC".equals(src)) return "CDC (ملك عام)";
            if ("NIDDK".equals(src)) return "NIDDK/NIH (ملك عام)";
            if ("NHLBI".equals(src)) return "NHLBI/NIH (ملك عام)";
            if ("NIAMS".equals(src)) return "NIAMS/NIH (ملك عام)";
            if ("NEI".equals(src)) return "NEI/NIH (ملك عام)";
            if ("ORPHA".equals(src)) return "Orphanet";
            if ("OMIM".equals(src)) return "OMIM";
            if ("DECIPHER".equals(src)) return "DECIPHER";
            return src;
        }
        public String url() {
            if (ext != null && ext.startsWith("http")) return ext;
            if ("WD".equals(src)) return "https://www.wikidata.org/wiki/" + ext;
            if ("ORPHA".equals(src)) return "https://www.orpha.net/en/disease/detail/" + ext;
            if ("OMIM".equals(src)) return "https://www.omim.org/entry/" + ext;
            if ("DECIPHER".equals(src)) return "https://www.deciphergenomics.org/";
            return "https://www.orphadata.com/";
        }
        public String medlineUrl() {
            return "https://vsearch.nlm.nih.gov/vivisimo/cgi-bin/query-meta?v%3Aproject=medlineplus&v%3Asources=medlineplus-bundle&query=" + android.net.Uri.encode(en);
        }
    }

    public static class Res {
        public int did;
        public Disease d;
        public double score;
        public int matched;
        public Map<Integer, Integer> detail = new HashMap<Integer, Integer>();
    }

    private static Store inst;
    public static synchronized Store get(Context c) {
        if (inst == null) inst = new Store(c.getApplicationContext());
        return inst;
    }

    private final Context ctx;
    private Bin bin;
    public Map<String, String> meta = new HashMap<String, String>();
    public volatile boolean ready = false;
    public int nTerms, nDis;
    private int[] parent, cat, ndis, nameOff, enOff, normOff, order, termOrder, tStart, dStart, dNameOff, dArOff, dExtOff, dSrcOff, dNormOff, dN;
    private byte[] flags, dKind;
    private int[] kidStart, kidList;
    private String[] termNorm;      // نصوص البحث المطبّعة لكل عرض
    private String[] termKey;       // الاسم المطبّع اللي بيترتب عليه البحث
    private int[] alphaRank;        // ترتيب كل عرض في الترتيب الأبجدي الكامل (مرة واحدة)
    private int[] alphaId;          // العكس: الرتبة → رقم العرض
    private String[] disNorm;       // أسماء الأمراض المطبّعة للبحث بالاسم (مرة واحدة)
    private boolean textLoaded = false;
    public List<Cat> cats = new ArrayList<Cat>();
    public List<Term> redFlags = new ArrayList<Term>();
    public List<String> redNotes = new ArrayList<String>();
    private final Map<Integer, String> nameCache = new HashMap<Integer, String>();

    private Store(Context c) { ctx = c; }

    /** تقدّم التحميل: الشاشة بتعرضه عشان مفيش لحظة شاشة فاضية. */
    public interface Progress { void step(int pct, String label); }

    public void load() throws Exception { load(null); }

    public synchronized void load(Progress p) throws Exception {
        if (bin != null) { if (p != null) p.step(100, "جاهز"); return; }
        if (p != null) p.step(8, "بفتح ملف الفهرس…");
        Bin b = new Bin(ctx, "idx.bin");
        int nT = b.nTerms, nD = b.nDis;
        if (p != null) p.step(28, "بقرا شجرة الأعراض…");
        int[] par = b.ints(Bin.S_PARENT, nT);
        int[] ctl = b.ints(Bin.S_CAT, nT);
        int[] ndl = b.ints(Bin.S_NDIS, nT);
        byte[] flg = b.bytes(Bin.S_FLAGS, 0, nT);
        int[] noff = b.ints(Bin.S_NAME_OFF, nT);
        int[] eoff = b.ints(Bin.S_EN_OFF, nT);
        int[] xoff = b.ints(Bin.S_NORM_OFF, nT);
        int nSel = 0;
        for (int i = 1; i < nT; i++) if ((flg[i] & 1) != 0) nSel++;
        int[] tord = b.ints(Bin.S_TORDER, nSel);

        if (p != null) p.step(58, "بجهز التصنيفات…");
        bin = b;
        nTerms = nT - 1;
        nDis = nD - 1;
        parent = par; cat = ctl; ndis = ndl; flags = flg;
        nameOff = noff; enOff = eoff; normOff = xoff;
        termOrder = tord;

        // cats
        int nCats = b.nCats;
        int[] cid = b.ints(Bin.S_CAT_ID, nCats);
        int[] cn = b.ints(Bin.S_CAT_N, nCats);
        int[] car = b.ints(Bin.S_CAT_AR, nCats);
        int[] cen = b.ints(Bin.S_CAT_EN, nCats);
        for (int i = 0; i < nCats; i++) {
            Cat c = new Cat();
            c.id = cid[i]; c.n = cn[i];
            c.ar = b.str(Bin.S_CAT_BLOB, car[i]);
            c.en = b.str(Bin.S_CAT_BLOB, cen[i]);
            cats.add(c);
        }

        // meta
        int nM = b.nMeta;
        int[] mk = b.ints(Bin.S_META_K, nM);
        int[] mv = b.ints(Bin.S_META_V, nM);
        for (int i = 0; i < nM; i++) {
            meta.put(b.str(Bin.S_META_BLOB, mk[i]), b.str(Bin.S_META_BLOB, mv[i]));
        }

        // red flags
        int nR = b.nRed;
        int[] rt = b.ints(Bin.S_RED_TERM, nR);
        int[] rn = b.ints(Bin.S_RED_NOTE, nR);
        for (int i = 0; i < nR; i++) {
            Term t = term(rt[i]);
            if (t != null) { redFlags.add(t); redNotes.add(b.str(Bin.S_RED_BLOB, rn[i])); }
        }

        if (p != null) p.step(72, "برتب الشجرة…");
        // children CSR
        int[] kidCount = new int[nTerms + 2];
        for (int id = 1; id <= nTerms; id++) {
            int pa = parent[id];
            if (pa > 0 && pa <= nTerms) kidCount[pa]++;
        }
        kidStart = new int[nTerms + 2];
        int acc = 0;
        for (int id = 1; id <= nTerms + 1; id++) { kidStart[id] = acc; acc += id <= nTerms ? kidCount[id] : 0; }
        kidList = new int[acc];
        int[] fill = new int[nTerms + 2];
        for (int id = 1; id <= nTerms; id++) {
            int pa = parent[id];
            if (pa > 0 && pa <= nTerms) {
                kidList[kidStart[pa] + fill[pa]] = id;
                fill[pa]++;
            }
        }
        ready = true;
        if (p != null) p.step(82, "بجهز البحث…");
    }

    /** جداول الأمراض بتتقري أول مرة بس، وقت ما نحتاجها — مش على مسار أول فتحة. */
    private synchronized void ensureDisArrays() {
        if (order != null || bin == null) return;
        try {
            int nD = nDis + 1;
            order = bin.ints(Bin.S_ORDER, bin.nRows);
            dStart = bin.ints(Bin.S_DSTART, nD + 1);
            dNameOff = bin.ints(Bin.S_DNAME_OFF, nD);
            dArOff = bin.ints(Bin.S_DAR_OFF, nD);
            dExtOff = bin.ints(Bin.S_DEXT_OFF, nD);
            dSrcOff = bin.ints(Bin.S_DSRC_OFF, nD);
            dNormOff = bin.ints(Bin.S_DNORM_OFF, nD);
            dN = bin.ints(Bin.S_DN, nD);
            dKind = bin.bytes(Bin.S_DKIND, 0, nD);
        } catch (Throwable t) { }
    }

    /** جدول إسناد الأعراض بالأمراض — بيتقري أول مرة وقت الترتيب بس. */
    private synchronized void ensureRankArrays() {
        if (tStart != null || bin == null) return;
        try { tStart = bin.ints(Bin.S_TSTART, nTerms + 2); } catch (Throwable t) { }
    }

    /** تحميل نصوص الأعراض مرة واحدة في الخلفية (بعد ما الشاشة تظهر). */
    public void ensureText() {
        try {
            bin.loadBlob(Bin.S_NAME);
            bin.loadBlob(Bin.S_EN);
            textLoaded = true;
        } catch (Throwable t) { }
    }

    /** تحميل باقي الأقسام في الخلفية بعد ما الشاشة تظهر: التفاصيل والنتايج بتفتح على طول. */
    public void ensureHeavy() {
        try {
            bin.loadBlob(Bin.S_DNAME);
            bin.loadBlob(Bin.S_DAR);
            bin.loadBlob(Bin.S_DEXT);
            bin.loadBlob(Bin.S_DSRC);
            bin.loadBlob(Bin.S_DNORM);
            bin.loadBlob(Bin.S_TDIS);
            bin.loadBlob(Bin.S_TFREQ);
            bin.loadBlob(Bin.S_DTERM);
            bin.loadBlob(Bin.S_DFREQ);
        } catch (Throwable t) { }
    }

    /** تحميل نصوص البحث المطبّعة (البحث بيحتاجها). */
    public synchronized void ensureNorm() {
        if (termNorm != null || bin == null) return;
        try {
            byte[] blob = bin.loadBlob(Bin.S_NORM);
            String[] out = new String[nTerms + 1];
            for (int id = 1; id <= nTerms; id++) {
                int off = normOff[id];
                if (off < 0 || off >= blob.length) { out[id] = ""; continue; }
                int end = off;
                while (end < blob.length && blob[end] != 0) end++;
                try { out[id] = new String(blob, off, end - off, "UTF-8"); } catch (Exception e) { out[id] = ""; }
            }
            termNorm = out;
        } catch (Throwable t) { }
    }

    public boolean normReady() { return termNorm != null; }

    public Term term(int id) {
        if (id < 1 || id > nTerms) return null;
        Term t = new Term();
        t.id = id;
        t.parent = parent[id];
        t.cat = cat[id];
        t.ndis = ndis[id];
        t.selectable = (flags[id] & 1) != 0;
        t.ar = nameAr0(id);
        t.en = nameEn0(id);
        return t;
    }

    private String nameAr0(int id) {
        try { return bin.str(Bin.S_NAME, nameOff[id]); } catch (Throwable t) { return ""; }
    }

    private String nameEn0(int id) {
        try { return bin.str(Bin.S_EN, enOff[id]); } catch (Throwable t) { return ""; }
    }

    public String nameAr(int id) {
        if (id < 1 || id > nTerms) return "";
        String v = nameCache.get(id);
        if (v != null) return v;
        String s = nameAr0(id);
        if (s == null || s.isEmpty()) s = nameEn0(id);
        if (nameCache.size() > 6000) nameCache.clear();
        nameCache.put(id, s);
        return s;
    }

    public String nameEn(int id) {
        if (id < 1 || id > nTerms) return "";
        return nameEn0(id);
    }

    public Term byHp(String hp) {
        // مبقتش مستخدمة: أعلام الخطر بقت بأرقامها في الفهرس
        return null;
    }

    private boolean matches(int id, String nq, int cat0) {
        if ((flags[id] & 1) == 0) return false;
        if (cat0 > 0 && cat[id] != cat0) return false;
        if (nq.length() == 0) return true;
        String n = termNorm == null ? "" : termNorm[id];
        return n != null && n.indexOf(nq) >= 0;
    }

    public boolean keysReady() { return alphaRank != null; }

    /**
     * مرة واحدة في الخلفية: الاسم المطبّع لكل عرض + الترتيب الأبجدي الكامل.
     * بعد كده ترتيب نتايج البحث بقى مقارنة أرقام (long) مش مقارنة نصوص في كل ضغطة حرف.
     */
    public synchronized void ensureKeys() {
        if (alphaRank != null || bin == null || termOrder == null) return;
        try {
            ensureText();
            final int n = nTerms + 1;
            final String[] key = new String[n];
            final boolean[] ar = new boolean[n];
            for (int id = 1; id <= nTerms; id++) {
                String t = nameAr0(id);
                if (t == null) t = "";
                key[id] = Core.norm(t);
                ar[id] = Core.isArabic(t);
            }
            Integer[] ids = new Integer[nTerms];
            for (int i = 0; i < nTerms; i++) ids[i] = i + 1;
            java.util.Arrays.sort(ids, new java.util.Comparator<Integer>() {
                public int compare(Integer x, Integer y) {
                    if (ar[x] != ar[y]) return ar[x] ? -1 : 1;
                    int c = key[x].compareTo(key[y]);
                    if (c != 0) return c;
                    return nameAr(x).compareToIgnoreCase(nameAr(y));
                }
            });
            int[] rank = new int[n];
            int[] inv = new int[nTerms];
            for (int i = 0; i < nTerms; i++) { rank[ids[i]] = i; inv[i] = ids[i]; }
            alphaRank = rank; alphaId = inv; termKey = key;
        } catch (Throwable t) { }
    }

    /** نتيجة بحث الأعراض كاملة: الأرقام مرتبة + العدد الإجمالي، محسوبة مرة واحدة. */
    public static class Hit {
        public int[] ids = new int[0];
        public int total;
    }

    /** كل الأعراض المطابقة، بترتيب العرض: اللي اسمه يبدأ بالبحث الأول، وبعده الأكثر شيوعاً، وبعده أبجدياً. */
    public Hit searchTerms(String q, int cat0) {
        Hit h = new Hit();
        if (termOrder == null) return h;
        String nq = Core.norm(q == null ? "" : q);
        if (nq.length() == 0) {
            int[] buf = new int[termOrder.length];
            int n = 0;
            for (int i = 0; i < termOrder.length; i++) {
                int id = termOrder[i];
                if ((flags[id] & 1) == 0) continue;
                if (cat0 > 0 && cat[id] != cat0) continue;
                buf[n++] = id;
            }
            h.ids = java.util.Arrays.copyOf(buf, n);
            h.total = n;
            return h;
        }
        ensureNorm();
        ensureKeys();
        if (alphaRank == null) {
            // احتياطي: نفس الترتيب القديم لو المفاتيح لسه ما اتبنتش
            java.util.List<Integer> out = new java.util.ArrayList<Integer>();
            for (int i = 0; i < termOrder.length; i++) {
                int id = termOrder[i];
                if (matches(id, nq, cat0)) out.add(id);
            }
            if (out.size() > 1) {
                final String fq = nq;
                java.util.Collections.sort(out, new java.util.Comparator<Integer>() {
                    public int compare(Integer x, Integer y) {
                        String na = termNorm == null ? "" : termNorm[x];
                        String nb = termNorm == null ? "" : termNorm[y];
                        boolean sa = na != null && na.startsWith(fq);
                        boolean sb = nb != null && nb.startsWith(fq);
                        if (sa != sb) return sa ? -1 : 1;
                        if (ndis[x] != ndis[y]) return ndis[y] - ndis[x];
                        return Core.compareNames(nameAr(x), nameAr(y));
                    }
                });
            }
            int[] ids = new int[out.size()];
            for (int i = 0; i < ids.length; i++) ids[i] = out.get(i);
            h.ids = ids;
            h.total = ids.length;
            return h;
        }
        long[] keys = new long[termOrder.length];
        int n = 0;
        for (int i = 0; i < termOrder.length; i++) {
            int id = termOrder[i];
            if (!matches(id, nq, cat0)) continue;
            // نفس اختبار «اسمه يبدأ بالبحث» اللي المطابقة بتستخدمه بالحرف
            String tn = termNorm == null ? "" : termNorm[id];
            int prefix = (tn != null && tn.startsWith(nq)) ? 0 : 1;
            int nd = ndis[id];
            if (nd > 60000) nd = 60000;
            keys[n++] = ((long) prefix << 56) | ((long) (60000 - nd) << 32) | (alphaRank[id] & 0xFFFFFFFFL);
        }
        h.total = n;
        java.util.Arrays.sort(keys, 0, n);
        int[] ids = new int[n];
        for (int i = 0; i < n; i++) ids[i] = alphaId[(int) (keys[i] & 0xFFFFFFFFL)];
        h.ids = ids;
        return h;
    }

    /** صفحة من الأرقام المرتبة، بقت من غير أي إعادة حساب. */
    public List<Term> termsFrom(int[] ids, int offset, int limit) {
        List<Term> out = new ArrayList<Term>();
        if (ids == null) return out;
        int from = Math.max(0, offset);
        for (int i = from; i < ids.length && out.size() < limit; i++) {
            Term t = term(ids[i]);
            if (t != null) out.add(t);
        }
        return out;
    }

    /** صفحة من الأعراض القابلة للاختيار. */
    public List<Term> page(String q, int cat0, int offset, int limit) {
        return termsFrom(searchTerms(q, cat0).ids, offset, limit);
    }

    public List<Term> search(String q, int cat0, int limit) {
        return page(q, cat0, 0, limit > 0 ? limit : 100000);
    }

    public int countMatches(String q, int cat0) {
        return searchTerms(q, cat0).total;
    }

    public int countWhere(int cat0) { return countMatches("", cat0); }

    public List<Integer> descendants(int root) {
        List<Integer> out = new ArrayList<Integer>();
        if (root < 1 || root > nTerms) return out;
        List<Integer> stack = new ArrayList<Integer>();
        out.add(root); stack.add(root);
        while (!stack.isEmpty()) {
            int cur = stack.remove(stack.size() - 1);
            for (int k = kidStart[cur]; k < kidStart[cur + 1]; k++) {
                int kid = kidList[k];
                out.add(kid);
                stack.add(kid);
            }
        }
        return out;
    }

    /** الأمراض المرتبطة بالأعراض المختارة، مرتبة أبجدياً على الاسم اللي المستخدم بيقراه. */
    public List<Res> rank(int[] sel) {
        List<Res> out = new ArrayList<Res>();
        lastTotal = 0;
        if (sel == null || sel.length == 0) return out;
        ensureRankArrays();
        ensureDisArrays();
        double[] w = new double[sel.length];
        double wsum = 0;
        for (int i = 0; i < sel.length; i++) {
            w[i] = Core.weight(nDis, ndis[sel[i]]);
            wsum += w[i];
        }
        Map<Integer, Res> acc = new HashMap<Integer, Res>();
        for (int i = 0; i < sel.length; i++) {
            Map<Integer, Integer> best = bestForTerm(sel[i]);
            for (Map.Entry<Integer, Integer> en : best.entrySet()) {
                Res r = acc.get(en.getKey());
                if (r == null) { r = new Res(); r.did = en.getKey(); acc.put(en.getKey(), r); }
                int f = en.getValue();
                r.score += Core.presence(f) * w[i];
                r.matched++;
                r.detail.put(sel[i], f);
            }
        }
        for (Res r : acc.values()) r.score = Core.score(r.score, wsum);
        out.addAll(acc.values());
        lastTotal = out.size();
        List<Res> all = new ArrayList<Res>();
        for (Res r : out) {
            r.d = disease(r.did);
            if (r.d != null) all.add(r);
        }
        java.util.Collections.sort(all, new java.util.Comparator<Res>() {
            public int compare(Res a, Res b) {
                // الحالات الشائعة الأول: اللي عنده سخونية لازم يشوف الإنفلونزا قبل استسقاء الرئة في المرتفعات
                boolean ca = a.d.common(), cb = b.d.common();
                if (ca != cb) return ca ? -1 : 1;
                int c = Core.compareNames(a.d.label(), b.d.label());
                if (c != 0) return c;
                // نفس الاسم من مصدرين: Orphanet قبل OMIM، عشان الدمج ياخد مصدر ثابت
                boolean oa = "ORPHA".equals(a.d.src), ob = "ORPHA".equals(b.d.src);
                if (oa != ob) return oa ? -1 : 1;
                return 0;
            }
        });
        // نفس المرض ممكن يوصل من مصدرين (Orphanet و OMIM) — صف واحد بس للمستخدم
        List<Res> uniq = new ArrayList<Res>(all.size());
        java.util.HashSet<String> seenNames = new java.util.HashSet<String>();
        for (Res r : all) {
            String key = Core.norm(r.d.label());
            if (key.length() == 0) key = Core.norm(r.d.en);
            if (!seenNames.add(key)) continue;
            uniq.add(r);
        }
        all = uniq;
        lastTotal = all.size();
        int keep = Math.min(all.size(), 300);
        return new ArrayList<Res>(all.subList(0, keep));
    }

    /**
     * أعلى تكرار لكل مرض بيحتوي العرض ده أو أي عرض تحته في الشجرة.
     * المصدر بيربط الأمراض بأعراض محددة، فالعرض العام لازم يشمل كل اللي تحته.
     */
    private Map<Integer, Integer> bestForTerm(int termId) {
        Map<Integer, Integer> best = new HashMap<Integer, Integer>();
        if (termId < 1 || termId > nTerms) return best;
        List<Integer> ids = descendants(termId);
        byte[] db = bin.blob(Bin.S_TDIS);
        byte[] fb = bin.blob(Bin.S_TFREQ);
        for (int k = 0; k < ids.size(); k++) {
            int t = ids.get(k);
            int start = tStart[t];
            int count = tStart[t + 1] - start;
            if (count <= 0) continue;
            try {
                int[] dis = (db != null) ? Bin.ushortsOf(db, start, count) : bin.ushorts(Bin.S_TDIS, start, count);
                int[] frq = (fb != null) ? Bin.int8sOf(fb, start, count) : bin.int8s(Bin.S_TFREQ, start, count);
                for (int i = 0; i < count; i++) {
                    Integer cur = best.get(dis[i]);
                    if (cur == null || frq[i] > cur) best.put(dis[i], frq[i]);
                }
            } catch (Throwable e) { }
        }
        return best;
    }

    public int lastTotal;

    private boolean disTextLoaded = false;

    /** نصوص الأمراض (الاسم/العربي/المصدر/اللينك) — بنحمّلها مرة واحدة عشان الدليل والنتايج ما يعملوش قراية لكل صف. */
    private void ensureDiseaseText() {
        if (disTextLoaded || bin == null) return;
        try {
            bin.loadBlob(Bin.S_DNAME);
            bin.loadBlob(Bin.S_DAR);
            bin.loadBlob(Bin.S_DEXT);
            bin.loadBlob(Bin.S_DSRC);
        } catch (Throwable t) { }
        disTextLoaded = true;
    }

    /** أسماء الأمراض المطبّعة للبحث — بتتقري مرة واحدة بدل ما تتكوّن من جديد في كل ضغطة حرف. */
    public synchronized void ensureDisNorm() {
        if (disNorm != null || bin == null) return;
        try {
            ensureDisArrays();
            byte[] blob = bin.loadBlob(Bin.S_DNORM);
            String[] out = new String[nDis + 1];
            for (int id = 1; id <= nDis; id++) {
                int off = dNormOff[id];
                if (off < 0 || off >= blob.length) { out[id] = ""; continue; }
                int end = off;
                while (end < blob.length && blob[end] != 0) end++;
                out[id] = new String(blob, off, end - off, "UTF-8");
            }
            disNorm = out;
        } catch (Throwable t) { }
    }

    public Disease disease(int id) {
        if (id < 1 || id > nDis) return null;
        ensureDisArrays();
        ensureDiseaseText();
        Disease d = new Disease();
        d.id = id;
        d.n = dN[id];
        d.kind = dKind[id];
        try {
            d.ar = bin.str(Bin.S_DAR, dArOff[id]);
            d.en = bin.str(Bin.S_DNAME, dNameOff[id]);
            d.src = bin.str(Bin.S_DSRC, dSrcOff[id]);
            d.ext = bin.str(Bin.S_DEXT, dExtOff[id]);
        } catch (Throwable t) { }
        if (d.en == null) d.en = "";
        return d;
    }

    /** عدد العلامات/المصطلحات اللي المصدر بيسجلها للمرض. */
    public int diseaseTermCount(int did) {
        if (did < 1 || did > nDis) return 0;
        ensureDisArrays();
        if (dStart == null || did + 1 >= dStart.length) return 0;
        return Math.max(0, dStart[did + 1] - dStart[did]);
    }

    /** أعراض المرض من المصدر، الأعلى تكراراً الأول: {termId, freq, nameAr}. */
    public List<String[]> symptomsNamed(int did, int limit) {
        List<String[]> out = new ArrayList<String[]>();
        if (did < 1 || did > nDis) return out;
        ensureDisArrays();
        int start = dStart[did];
        int count = dStart[did + 1] - start;
        if (count <= 0) return out;
        try {
            int[] terms = bin.ushorts(Bin.S_DTERM, start, count);
            int[] frq = bin.int8s(Bin.S_DFREQ, start, count);
            Integer[] idx = new Integer[count];
            for (int i = 0; i < count; i++) idx[i] = i;
            final int[] f0 = frq;
            final int[] t0 = terms;
            java.util.Arrays.sort(idx, new java.util.Comparator<Integer>() {
                public int compare(Integer a, Integer b) {
                    if (f0[a] != f0[b]) return f0[b] - f0[a];
                    return t0[a] - t0[b];
                }
            });
            int n = Math.min(limit, count);
            for (int i = 0; i < n; i++) {
                int k = idx[i];
                out.add(new String[]{Integer.toString(terms[k]), Integer.toString(frq[k]), nameAr(terms[k])});
            }
        } catch (Throwable t) { }
        return out;
    }

    public List<int[]> symptomsOf(int did, int limit) {
        List<int[]> out = new ArrayList<int[]>();
        List<String[]> named = symptomsNamed(did, limit);
        for (String[] s : named) out.add(new int[]{Integer.parseInt(s[0]), Integer.parseInt(s[1])});
        return out;
    }

    /** دليل الأمراض: كل الأمراض بترتيب أبجدي متحسوب وقت البناء. */
    private List<Disease> allDis;

    public synchronized List<Disease> allDiseases() {
        if (allDis != null) return allDis;
        ensureDisArrays();
        ensureDiseaseText();
        ensureDisNorm();
        List<Disease> out = new ArrayList<Disease>(order.length);
        for (int i = 0; i < order.length; i++) {
            Disease d = disease(order[i]);
            if (d != null) out.add(d);
        }
        allDis = out;
        return allDis;
    }

    /** بحث في الدليل بالاسم العربي أو الإنجليزي. limit<=0 يعني كل النتايج. */
    public List<Disease> filterAll(String q, int limit) {
        List<Disease> all = allDiseases();
        String nq = Core.norm(q == null ? "" : q);
        List<Disease> out = new ArrayList<Disease>();
        if (nq.length() == 0) {
            for (int i = 0; i < all.size(); i++) {
                out.add(all.get(i));
                if (limit > 0 && out.size() >= limit) break;
            }
            return out;
        }
        for (int i = 0; i < all.size(); i++) {
            Disease d = all.get(i);
            if (matchesDisease(d.id, nq)) {
                out.add(d);
                if (limit > 0 && out.size() >= limit) break;
            }
        }
        return out;
    }

    private boolean matchesDisease(int id, String nq) {
        if (disNorm != null) {
            String v = disNorm[id];
            return v != null && v.indexOf(nq) >= 0;
        }
        try {
            byte[] blob = bin.loadBlob(Bin.S_DNORM);
            int off = dNormOff[id];
            if (off < 0 || off >= blob.length) return false;
            int end = off;
            while (end < blob.length && blob[end] != 0) end++;
            String s = new String(blob, off, end - off, "UTF-8");
            return s.indexOf(nq) >= 0;
        } catch (Throwable t) {
            return false;
        }
    }

    /** بحث بالاسم في صندوق البحث الرئيسي. */
    public List<Disease> searchDiseases(String q, int limit) {
        return filterAll(q, limit);
    }

    public String freqLabel(int f) { return Core.freqLabel(f); }
}
