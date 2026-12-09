package com.lampo.discoverdisease;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/** Offline index: HPO phenotype annotations, loaded into memory once. */
public class Store {

    public static class Term {
        public int id;
        public String hp, en, ar, syn;
        public int cat, ndis, parent;
        public boolean selectable;
        public String label() { return ar == null || ar.isEmpty() ? en : ar; }
    }

    public static class Cat {
        public int id, n;
        public String ar, en;
    }

    public static class Disease {
        public int id, n, kind;   // kind: 1 = حالة شائعة (Wikidata), 0 = مرض نادر/وراثي موثّق (HPO)
        public String en, ar, src, ext;
        public String label() { return ar == null || ar.isEmpty() ? en : ar; }
        public boolean common() { return kind == 1; }
        public String kindLabel() { return kind == 1 ? "حالة شائعة" : "نوع نادر"; }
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
        public double score;   // 0..1 weighted match
        public int matched;    // how many chosen symptoms the disease has
        public Map<Integer, Integer> detail = new HashMap<Integer, Integer>(); // termId -> freq percent (-1 unknown)
    }

    private static Store inst;
    public static synchronized Store get(Context c) {
        if (inst == null) inst = new Store(c.getApplicationContext());
        return inst;
    }

    private final Context ctx;
    private SQLiteDatabase db;
    public Map<String, String> meta = new HashMap<String, String>();
    public int nTerms, nDis;
    private String[] termEn, termAr, termSyn, termEnN, termArN, termSynN;
    private volatile boolean normReady = false;
    private int[] termCat, termNdis, termParent;
    private boolean[] termSel;
    private int[] annDis, annFreq, termStart;   // annotations, CSR by term id
    private int[] kidStart, kidList;            // children, CSR by parent id
    public List<Cat> cats = new ArrayList<Cat>();
    public List<Term> redFlags = new ArrayList<Term>();
    public List<String> redNotes = new ArrayList<String>();

    private Store(Context c) { ctx = c; }

    public synchronized void load() throws Exception {
        if (db != null) return;
        SharedPreferences sp = ctx.getSharedPreferences("store", 0);
        File f = new File(ctx.getFilesDir(), "disease.db");
        String want = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionName;
        if (!f.exists() || !want.equals(sp.getString("v", ""))) {
            copyAsset(f);
            sp.edit().putString("v", want).commit();
        }
        db = SQLiteDatabase.openDatabase(f.getPath(), null, SQLiteDatabase.OPEN_READONLY);
        Cursor m = db.rawQuery("SELECT key, value FROM meta", null);
        while (m.moveToNext()) meta.put(m.getString(0), m.getString(1));
        m.close();

        Cursor c1 = db.rawQuery("SELECT count(*) FROM dis WHERE enabled=1", null);
        if (c1.moveToFirst()) nDis = c1.getInt(0);
        c1.close();
        Cursor c2 = db.rawQuery("SELECT max(id) FROM terms", null);
        if (c2.moveToFirst()) nTerms = c2.getInt(0);
        c2.close();

        termEn = new String[nTerms + 1];
        termAr = new String[nTerms + 1];
        termSyn = new String[nTerms + 1];
        termEnN = new String[nTerms + 1];
        termArN = new String[nTerms + 1];
        termSynN = new String[nTerms + 1];
        termCat = new int[nTerms + 1];
        termNdis = new int[nTerms + 1];
        termParent = new int[nTerms + 1];
        termSel = new boolean[nTerms + 1];

        Cursor t = db.rawQuery("SELECT id, en, ar, syn, cat, parent, ndis, selectable FROM terms", null);
        while (t.moveToNext()) {
            int id = t.getInt(0);
            termEn[id] = t.getString(1);
            termAr[id] = t.getString(2);
            termSyn[id] = t.getString(3);
            termCat[id] = t.getInt(4);
            termParent[id] = t.getInt(5);
            termNdis[id] = t.getInt(6);
            termSel[id] = t.getInt(7) == 1;
        }
        t.close();

        Cursor cc = db.rawQuery("SELECT id, ar, en, n FROM cats ORDER BY id", null);
        while (cc.moveToNext()) {
            Cat c = new Cat();
            c.id = cc.getInt(0); c.ar = cc.getString(1); c.en = cc.getString(2); c.n = cc.getInt(3);
            cats.add(c);
        }
        cc.close();

        Cursor cr = db.rawQuery("SELECT hp, title, note FROM red", null);
        while (cr.moveToNext()) {
            Term tt = byHp(cr.getString(0));
            if (tt != null) { redFlags.add(tt); redNotes.add(cr.getString(2)); }
        }
        cr.close();

        // children CSR
        int[] kidCount = new int[nTerms + 2];
        for (int id = 1; id <= nTerms; id++) {
            int p = termParent[id];
            if (p > 0 && p <= nTerms) kidCount[p]++;
        }
        kidStart = new int[nTerms + 2];
        int acc = 0;
        for (int id = 1; id <= nTerms + 1; id++) { kidStart[id] = acc; acc += id <= nTerms ? kidCount[id] : 0; }
        kidList = new int[acc];
        int[] fill = new int[nTerms + 2];
        for (int id = 1; id <= nTerms; id++) {
            int p = termParent[id];
            if (p > 0 && p <= nTerms) {
                kidList[kidStart[p] + fill[p]] = id;
                fill[p]++;
            }
        }

        // annotations CSR by term
        Cursor a = db.rawQuery("SELECT term, dis, freq FROM ann ORDER BY term", null);
        int rows = a.getCount();
        annDis = new int[rows];
        annFreq = new int[rows];
        termStart = new int[nTerms + 2];
        int i = 0, lastTerm = 0;
        while (a.moveToNext()) {
            int term = a.getInt(0);
            while (lastTerm < term) { termStart[lastTerm + 1] = i; lastTerm++; }
            annDis[i] = a.getInt(1);
            annFreq[i] = a.getInt(2);
            i++;
        }
        while (lastTerm <= nTerms) { termStart[lastTerm + 1] = i; lastTerm++; }
        a.close();
    }

    private void copyAsset(File out) throws Exception {
        InputStream in = new GZIPInputStream(ctx.getAssets().open("disease.db.gz"), 1 << 16);
        OutputStream os = new FileOutputStream(out);
        byte[] buf = new byte[1 << 16];
        int r;
        while ((r = in.read(buf)) > 0) os.write(buf, 0, r);
        os.close();
        in.close();
    }

    public Term term(int id) {
        if (id < 1 || id > nTerms) return null;
        Term t = new Term();
        t.id = id; t.en = termEn[id]; t.ar = termAr[id]; t.syn = termSyn[id];
        t.cat = termCat[id]; t.ndis = termNdis[id]; t.parent = termParent[id]; t.selectable = termSel[id];
        return t;
    }

    public String nameAr(int id) { return id >= 1 && id <= nTerms && termAr[id] != null && !termAr[id].isEmpty() ? termAr[id] : termEn[id]; }
    public String nameEn(int id) { return id >= 1 && id <= nTerms ? termEn[id] : ""; }

    public Term byHp(String hp) {
        Cursor c = db.rawQuery("SELECT id FROM terms WHERE hp=?", new String[]{hp});
        Term r = null;
        if (c.moveToFirst()) r = term(c.getInt(0));
        c.close();
        return r;
    }

    private static String norm(String s) { return Core.norm(s); }

    /**
     * تطبيع نصوص البحث بيتم مرة واحدة، ومش في أول فتحة للتطبيق: أول فتحة بتعرض
     * القائمة على طول، والتطبيع بيتعمل في الخلفية قبل ما حد يكتب في البحث.
     */
    public synchronized void ensureNorm() {
        if (normReady) return;
        for (int id = 1; id <= nTerms; id++) {
            termEnN[id] = norm(termEn[id]);
            termArN[id] = norm(termAr[id]);
            termSynN[id] = norm(termSyn[id]);
        }
        normReady = true;
    }

    /** Arabic + Egyptian synonym + English substring search over the selectable symptoms. */
    public List<Term> search(String q, int cat, int limit) {
        ensureNorm();
        List<Term> out = new ArrayList<Term>();
        String nq = norm(q);
        for (int id = 1; id <= nTerms; id++) {
            if (!termSel[id]) continue;
            if (cat > 0 && termCat[id] != cat) continue;
            if (nq.isEmpty() || termArN[id].contains(nq) || termSynN[id].contains(nq) || termEnN[id].contains(nq)) {
                out.add(term(id));
            }
        }
        java.util.Collections.sort(out, new java.util.Comparator<Term>() {
            public int compare(Term a, Term b) { return b.ndis - a.ndis; }
        });
        if (limit > 0 && out.size() > limit) return new ArrayList<Term>(out.subList(0, limit));
        return out;
    }

    /** All term ids at or below the given term in the ontology. */
    public List<Integer> descendants(int root) {
        List<Integer> out = new ArrayList<Integer>();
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

    public List<Res> rank(int[] sel) {
        List<Res> out = new ArrayList<Res>();
        if (sel == null || sel.length == 0) return out;
        double[] w = new double[sel.length];
        double wsum = 0;
        for (int i = 0; i < sel.length; i++) {
            w[i] = Core.weight(nDis, termNdis[sel[i]]);
            wsum += w[i];
        }
        Map<Integer, Res> acc = new HashMap<Integer, Res>();
        for (int i = 0; i < sel.length; i++) {
            Map<Integer, Integer> best = new HashMap<Integer, Integer>();
            for (int t : descendants(sel[i])) {
                int s = termStart[t], e = termStart[t + 1];
                for (int k = s; k < e; k++) {
                    int d = annDis[k];
                    int f = annFreq[k];
                    Integer cur = best.get(d);
                    if (cur == null || f > cur) best.put(d, f);
                }
            }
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
        // مفيش ترتيب ولا قطع بالدرجة: بنجيب كل الأمراض المطابقة ونرتبها بالاسم
        Map<Integer, Disease> dm = diseasesFor(out);
        List<Res> all = new ArrayList<Res>();
        for (Res r : out) {
            r.d = dm.get(r.did);
            if (r.d != null) all.add(r);
        }
        java.util.Collections.sort(all, new java.util.Comparator<Res>() {
            public int compare(Res a, Res b) {
                return Core.compareNames(a.d.label(), b.d.label());
            }
        });
        int keep = Math.min(all.size(), 300);
        return new ArrayList<Res>(all.subList(0, keep));
    }

    /** Total matches before the display cap, so the screen can say how many were left out. */
    public int lastTotal;

    private Map<Integer, Disease> diseasesFor(List<Res> list) {
        Map<Integer, Disease> m = new HashMap<Integer, Disease>();
        for (int i = 0; i < list.size(); i += 400) {
            int end = Math.min(i + 400, list.size());
            StringBuilder sb = new StringBuilder("SELECT id, en, ar, src, ext, n, kind FROM dis WHERE id IN (");
            for (int j = i; j < end; j++) {
                if (j > i) sb.append(",");
                sb.append(list.get(j).did);
            }
            sb.append(")");
            Cursor c = db.rawQuery(sb.toString(), null);
            while (c.moveToNext()) {
                Disease d = new Disease();
                d.id = c.getInt(0); d.en = c.getString(1); d.ar = c.getString(2);
                d.src = c.getString(3); d.ext = c.getString(4); d.n = c.getInt(5); d.kind = c.getInt(6);
                m.put(d.id, d);
            }
            c.close();
        }
        return m;
    }

    /** Diseases whose Arabic or English name contains the query (normalized match). */
    public List<Disease> searchDiseases(String q, int limit) {
        List<Disease> out = new ArrayList<Disease>();
        String nq = norm(q);
        if (nq.isEmpty()) return out;
        Cursor c = db.rawQuery(
                "SELECT id, en, ar, src, ext, n, kind FROM dis WHERE enabled=1 AND (ar_n LIKE ? OR en_n LIKE ?) ORDER BY n DESC LIMIT ?",
                new String[]{"%" + nq + "%", "%" + nq + "%", Integer.toString(limit)});
        while (c.moveToNext()) {
            Disease d = new Disease();
            d.id = c.getInt(0); d.en = c.getString(1); d.ar = c.getString(2);
            d.src = c.getString(3); d.ext = c.getString(4); d.n = c.getInt(5); d.kind = c.getInt(6);
            out.add(d);
        }
        c.close();
        return out;
    }

    public Disease disease(int id) {
        Cursor c = db.rawQuery("SELECT id, en, ar, src, ext, n, kind FROM dis WHERE id=?", new String[]{Integer.toString(id)});
        Disease d = null;
        if (c.moveToFirst()) {
            d = new Disease();
            d.id = c.getInt(0); d.en = c.getString(1); d.ar = c.getString(2);
            d.src = c.getString(3); d.ext = c.getString(4); d.n = c.getInt(5); d.kind = c.getInt(6);
        }
        c.close();
        return d;
    }

    public String freqLabel(int f) { return Core.freqLabel(f); }

    /** أعراض المرض نفسه من المصدر، الأعلى تكراراً الأول: {termId, freqPercent}. */
    public List<int[]> symptomsOf(int did, int limit) {
        List<int[]> out = new ArrayList<int[]>();
        Cursor c = db.rawQuery("SELECT term, freq FROM ann WHERE dis=? ORDER BY freq DESC, term ASC LIMIT ?",
                new String[]{Integer.toString(did), Integer.toString(limit)});
        while (c.moveToNext()) out.add(new int[]{c.getInt(0), c.getInt(1)});
        c.close();
        return out;
    }

    /** كل الأمراض المفعلة، مرتبة بالاسم اللي المستخدم بيقراه. كاش لشاشة دليل الأمراض. */
    private List<Disease> allDis;
    private String[] allDisN;

    public synchronized List<Disease> allDiseases() {
        if (allDis != null) return allDis;
        List<Disease> out = new ArrayList<Disease>();
        Cursor c = db.rawQuery("SELECT id, en, ar, src, ext, n, kind FROM dis WHERE enabled=1", null);
        while (c.moveToNext()) {
            Disease dd = new Disease();
            dd.id = c.getInt(0); dd.en = c.getString(1); dd.ar = c.getString(2);
            dd.src = c.getString(3); dd.ext = c.getString(4); dd.n = c.getInt(5); dd.kind = c.getInt(6);
            out.add(dd);
        }
        c.close();
        java.util.Collections.sort(out, new java.util.Comparator<Disease>() {
            public int compare(Disease a, Disease b) { return Core.compareNames(a.label(), b.label()); }
        });
        String[] nm = new String[out.size()];
        for (int i = 0; i < out.size(); i++) nm[i] = Core.norm(out.get(i).label()) + "\u0000" + Core.norm(out.get(i).en);
        allDisN = nm;
        allDis = out;
        return allDis;
    }

    /** بحث في الدليل بالاسم العربي أو الإنجليزي. limit<=0 يعني كل النتايج. */
    public List<Disease> filterAll(String q, int limit) {
        List<Disease> all = allDiseases();
        String nq = Core.norm(q == null ? "" : q);
        List<Disease> out = new ArrayList<Disease>();
        for (int i = 0; i < all.size(); i++) {
            if (nq.isEmpty() || allDisN[i].contains(nq)) {
                out.add(all.get(i));
                if (limit > 0 && out.size() >= limit) break;
            }
        }
        return out;
    }

    public int countWhere(int cat) {
        int n = 0;
        for (int id = 1; id <= nTerms; id++) if (termSel[id] && (cat <= 0 || termCat[id] == cat)) n++;
        return n;
    }
}
