package com.lampo.discoverdisease;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * شاشة المرض: الأعراض اللي انت اخترتها وموجودة فيه، أعلى الأعراض المسجلة للمرض في المصدر،
 * ولينكات المصدر الرسمي. بتفتح من شاشة النتايج ومن دليل الأمراض.
 */
public class DiseaseActivity extends Activity {

    public static final String EXTRA_DIS = "dis";
    public static final String EXTRA_TERMS = "mt";
    public static final String EXTRA_FREQS = "mf";
    public static final String EXTRA_SELN = "seln";

    private Store store;
    private int did;
    private int[] mt, mf;
    private int seln;
    private LinearLayout box;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.rtl(getWindow().getDecorView());
        getWindow().setStatusBarColor(Ui.PRIMARY);
        store = Store.get(this);
        did = getIntent().getIntExtra(EXTRA_DIS, 0);
        mt = getIntent().getIntArrayExtra(EXTRA_TERMS);
        mf = getIntent().getIntArrayExtra(EXTRA_FREQS);
        seln = getIntent().getIntExtra(EXTRA_SELN, 0);
        if (mt == null) mt = new int[0];
        if (mf == null) mf = new int[0];

        if (store.meta.isEmpty()) {
            final TextView waitTxt = Ui.text(this, "بنجهز الفهرس…", 15, Ui.TEXT2, false);
            waitTxt.setGravity(Gravity.CENTER);
            LinearLayout waitBox = new LinearLayout(this);
            waitBox.setOrientation(LinearLayout.VERTICAL);
            waitBox.setGravity(Gravity.CENTER);
            waitBox.setBackgroundColor(Ui.BG);
            waitBox.addView(waitTxt);
            setContentView(waitBox);
            new Thread(new Runnable() {
                public void run() {
                    try { store.load(); } catch (Exception e) { }
                    runOnUiThread(new Runnable() { public void run() { recreate(); } });
                }
            }).start();
            return;
        }
        build();
    }

    private void build() {
        final Store.Disease d = store.disease(did);
        if (d == null) { finish(); return; }
        int p = Ui.dp(this, 14);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        // الهيدر: الاسم العربي كبير، الإنجليزي تحته، ونوع المرض على الشمال
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setBackground(Ui.hero(this));
        head.setPadding(p, p, p, Ui.dp(this, 22));

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = Ui.text(this, "رجوع ‹", 14, 0xFFCDE7E6, false);
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
        topRow.addView(back, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topRow.addView(Ui.pill(this, d.kindLabel(), 11, 0x33FFFFFF, 0xFFFFFFFF, true));
        head.addView(topRow);

        String nm = d.label();
        TextView name = Ui.text(this, nm, nm.length() > 34 ? 18 : 22, 0xFFFFFFFF, true);
        name.setPadding(0, Ui.dp(this, 8), 0, 0);
        head.addView(name);
        if (!d.enSub().isEmpty()) head.addView(Ui.text(this, d.enSub(), 13, 0xFFCDE7E6, false));
        // العدد ده عدد العلامات اللي المصدر بيسجلها للمرض (نفس اللي تحت في القايمة)،
        // ولما يبقى صفر مفيش جملة أصلاً — «٠» لوحدها في نص عربي بتتقري نقطة.
        final int nTerms = store.diseaseTermCount(did);
        if (nTerms > 0) {
            head.addView(Ui.text(this, "المصدر مسجّل فيه " + Ui.arNum(nTerms) + " علامة ومصطلح مرتبط بالمرض", 12, 0xFFCFE9E6, false));
        }
        root.addView(head);

        ScrollView sc = new ScrollView(this);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(p, p, p, Ui.dp(this, 24));
        sc.addView(box);
        root.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        Ui.padStatusBar(head);
        Ui.padNavBar(sc);

        // ١) الأعراض اللي انت اخترتها وموجودة في المرض
        if (mt.length > 0) {
            LinearLayout c = Ui.card(this);
            c.addView(Ui.text(this, "من الأعراض اللي اخترتها (" + Ui.arNum(mt.length) + " من " + Ui.arNum(seln) + ")", 14, Ui.TEXT, true));
            for (int i = 0; i < mt.length; i++) addSymptom(c, store.nameAr(mt[i]), i < mf.length ? mf[i] : -1, true, true);
            box.addView(c, cardLp());
        }

        // ٢) أعلى الأعراض المسجلة للمرض نفسه في المصدر
        Set<Integer> skip = new HashSet<Integer>();
        for (int t : mt) skip.add(t);
        List<int[]> rows = new ArrayList<int[]>();
        List<int[]> all = store.symptomsOf(did, 120);
        for (int i = 0; i < all.size(); i++) {
            int[] a = all.get(i);
            if (!skip.contains(a[0])) rows.add(a);
        }
        LinearLayout other = Ui.card(this);
        other.addView(Ui.text(this, "علامات ومصطلحات مرتبطة في المصدر", 14, Ui.TEXT, true));
        int cap = Math.min(14, rows.size());
        boolean anyFreq = false;
        for (int i = 0; i < cap; i++) if (rows.get(i)[1] >= 0) anyFreq = true;
        for (int i = 0; i < cap; i++) addSymptom(other, store.nameAr(rows.get(i)[0]), rows.get(i)[1], false, anyFreq);
        int rest = nTerms - mt.length - cap;
        if (rest > 0) other.addView(Ui.text(this, "و" + Ui.arNum(rest) + " علامة/مصطلح تاني مسجل في المصدر — افتح المصدر تحت تشوفهم كلهم.", 12, Ui.TEXT2, false));
        if (anyFreq) other.addView(Ui.text(this, "التكرار ده زي ما المصدر بيقوله، ومش معناه احتمال إصابتك.", 12, Ui.TEXT2, false));
        else other.addView(Ui.text(this, "المصدر ده مش بيحدد نسبة تكرار العلامات، فمذكورة من غير نسبة.", 12, Ui.TEXT2, false));
        box.addView(other, cardLp());

        // ٣) المصدر واللينكات
        LinearLayout src = Ui.card(this);
        src.addView(Ui.text(this, "المصدر الرسمي", 14, Ui.TEXT, true));
        src.addView(Ui.text(this, d.sourceLine(), 12, Ui.TEXT2, false));
        final String url = d.url();
        TextView srcBtn = Ui.button(this, d.common() ? "افتح الحالة على ويكيداتا (CC0)" : "افتح المصدر الرسمي (" + d.srcLabel() + ")", Ui.PRIMARY, 0xFFFFFFFF);
        srcBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { Ui.open(DiseaseActivity.this, url); } });
        src.addView(srcBtn, Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 0, 10, 0, 6));
        final String ml = d.medlineUrl();
        TextView mlBtn = Ui.button(this, "اقرأ عن المرض على MedlinePlus", Ui.PRIMARY_LIGHT, Ui.PRIMARY);
        mlBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { Ui.open(DiseaseActivity.this, ml); } });
        src.addView(mlBtn, Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 0, 0, 0, 6));
        TextView shareBtn = Ui.button(this, "شارك المرض", 0xFFCBDDE0, 0xFF1F4B4A);
        shareBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { share(d); } });
        src.addView(shareBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(src, cardLp());

        // ٤) التنبيه التعليمي
        LinearLayout note = Ui.card(this);
        note.addView(Ui.text(this, "ده مرجع تعليمي مش تشخيص. وجود عرض في المرض مش معناه إنك مصاب بيه، وغياب عرض مش معناه إنه مستبعد. أي قرار طبي مع دكتور.", 12, Ui.TEXT2, false));
        box.addView(note, cardLp());
    }

    private void addSymptom(LinearLayout card, String name, int freq, boolean chosen, boolean showFreq) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, Ui.dp(this, 8), 0, 0);
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        TextView n = Ui.text(this, name, 14, Ui.TEXT, chosen);
        line.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (showFreq) {
            TextView f = Ui.text(this, store.freqLabel(freq), 11, chosen ? Ui.PRIMARY : Ui.TEXT2, false);
            line.addView(f);
        }
        row.addView(line);
        if (freq >= 0) {
            Ui.Bar bar = new Ui.Bar(this, Math.min(1f, freq / 100f));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 6));
            blp.setMargins(0, Ui.dp(this, 5), 0, 0);
            row.addView(bar, blp);
        }
        card.addView(row);
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, Ui.dp(this, 10));
        return lp;
    }

    private void share(Store.Disease d) {
        StringBuilder sb = new StringBuilder();
        sb.append(d.label());
        if (d.ar != null && !d.ar.isEmpty()) sb.append(" (").append(d.en).append(")");
        sb.append("\nالمصدر: ").append(d.srcLabel()).append("\n").append(d.url());
        sb.append("\n\nمن تطبيق «اكتشف مرضك» — مرجع تعليمي مش تشخيص.");
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, sb.toString());
        try {
            startActivity(Intent.createChooser(i, "شارك المرض"));
        } catch (Exception e) {
            Toast.makeText(this, "مفيش تطبيق يقدر يشارك", Toast.LENGTH_SHORT).show();
        }
    }
}
