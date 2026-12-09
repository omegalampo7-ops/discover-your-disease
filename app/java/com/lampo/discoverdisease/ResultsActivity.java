package com.lampo.discoverdisease;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ResultsActivity extends Activity {

    private static final int SUICIDE_FLAG = 8719;   // HP:0031589 أفكار إيذاء النفس
    private Store store;
    private int[] sel;
    private List<Store.Res> results = new ArrayList<Store.Res>();
    private BaseAdapter adapter;
    private TextView loading;
    private TextView emptyTxt;
    private TextView moreTxt;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.rtl(getWindow().getDecorView());
        getWindow().setStatusBarColor(Ui.PRIMARY);
        store = Store.get(this);
        sel = getIntent().getIntArrayExtra("sel");
        if (sel == null) sel = new int[0];
        if (store.meta.isEmpty()) {
            // النظام قفل التطبيق وفتح الشاشة دي على طول: لازم نحمّل الفهرس الأول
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

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int p = Ui.dp(this, 14);

        // header
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setBackgroundColor(Ui.PRIMARY);
        head.setPadding(p, p, p, p);
        TextView back = Ui.text(this, "رجوع ›", 14, 0xFFCDE7E6, false);
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
        head.addView(back);
        TextView title = Ui.text(this, "  أمراض مرتبطة بأعراضك", 19, 0xFFFFFFFF, true);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(head);

        // summary + emergency (header of the results list so everything scrolls together)
        LinearLayout headBox = new LinearLayout(this);
        headBox.setOrientation(LinearLayout.VERTICAL);
        headBox.setPadding(p, p, p, 0);

        StringBuilder names = new StringBuilder();
        for (int i = 0; i < sel.length; i++) {
            if (i > 0) names.append(" • ");
            names.append(store.nameAr(sel[i]));
        }
        LinearLayout framing = Ui.card(this);
        framing.addView(Ui.text(this, "مطابقة أو عدم مطابقة مش معناها إثبات أو نفي لأي مرض. ده مرجع تعليمي مش تشخيص.", 13, Ui.TEXT, true));
        headBox.addView(framing, Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 0, 0, 0, 8));

        LinearLayout sum = Ui.card(this);
        sum.addView(Ui.text(this, "الأعراض اللي اخترتها (" + sel.length + ")", 13, Ui.TEXT2, false));
        sum.addView(Ui.text(this, names.toString(), 15, Ui.TEXT, true));
        headBox.addView(sum, Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 0, 0, 0, 8));

        // emergency red flags
        Set<Integer> redIds = new LinkedHashSet<Integer>();
        List<String> redLines = new ArrayList<String>();
        for (int i = 0; i < store.redFlags.size(); i++) {
            Store.Term rf = store.redFlags.get(i);
            for (int s : sel) {
                if (s == rf.id || store.descendants(s).contains(rf.id)) {
                    if (redIds.add(rf.id)) redLines.add("• " + rf.label() + ": " + store.redNotes.get(i));
                }
            }
        }
        if (!redLines.isEmpty()) {
            // فلاج أفكار إيذاء النفس لوحده مش حالة إسعاف: العنوان والرقم بيتغيروا لخط الدعم النفسي
            boolean hasSuicide = redIds.contains(SUICIDE_FLAG);
            boolean hasOther = redIds.size() > (hasSuicide ? 1 : 0);
            boolean supportOnly = hasSuicide && !hasOther;
            LinearLayout card = Ui.card(this);
            card.setBackground(Ui.round(Ui.DANGER_LIGHT, Ui.DANGER, 14, this));
            card.addView(Ui.text(this, supportOnly ? "علامات خطر — كلم حد أو اتصل بخط الدعم" : "علامات خطر — اتصل بالإسعاف حالاً", 16, Ui.DANGER, true));
            if (supportOnly) {
                card.addView(Ui.text(this, "خط دعم الصحة النفسية في مصر: 08008880700", 15, Ui.DANGER, true));
            } else {
                card.addView(Ui.text(this, "رقم الإسعاف في مصر: 123", 15, Ui.DANGER, true));
                if (hasSuicide) card.addView(Ui.text(this, "وللضغط النفسي: خط الدعم 08008880700", 14, Ui.DANGER, true));
            }
            StringBuilder sb = new StringBuilder();
            for (String s : redLines) sb.append(s).append("\n");
            card.addView(Ui.text(this, sb.toString().trim(), 14, Ui.TEXT, false));
            final String dialNum = supportOnly ? "08008880700" : "123";
            TextView call = Ui.button(this, supportOnly ? "اتصل بخط الدعم 08008880700" : "اتصل بالإسعاف 123", Ui.DANGER, 0xFFFFFFFF);
            call.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { Ui.dial(ResultsActivity.this, dialNum); } });
            card.addView(call, Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 0, 10, 0, 0));
            headBox.addView(card, Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 0, 0, 0, 8));
        }

        LinearLayout note = Ui.card(this);
        note.addView(Ui.text(this, "مبني على " + store.meta.get("n_dis") + " مرض: " + store.meta.get("n_dis_hpo") + " مرض نادر/وراثي موثّق (Human Phenotype Ontology) و" + store.meta.get("n_dis_common") + " حالة شائعة (أعراضها من ويكيداتا، CC0). "
                + "ده مش كل الأمراض: حالات شائعة زي ارتفاع ضغط الدم والسمنة غالباً من غير أعراض أصلاً، ولو العرض بسيط ومش في القائمة لازم تكشف عند دكتور.", 13, Ui.TEXT2, false));
        note.addView(Ui.text(this, "الفهرس ده بيوصف ارتباطات مسجّلة في المصادر العلمية بين أعراض وأمراض — مش احتمال إصابة شخص بعينه، ومش تقدير لحالتك.", 13, Ui.TEXT2, false));
        note.addView(Ui.text(this, "مرتبة أبجدياً بالاسم اللي شايفه: اللي ليه اسم عربي الأول بالترتيب الأبجدي العربي، وبعده اللي مالوش اسم عربي بالترتيب الإنجليزي. الترتيب مش معناه إن اللي فوق أقرب ليك. اختار من النتايج اللي تشوفه محتاج تسأل عنه دكتور.", 13, Ui.TEXT2, false));
        headBox.addView(note, Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 0, 0, 0, 8));
        moreTxt = Ui.text(this, "", 12, Ui.TEXT2, false);
        moreTxt.setVisibility(View.GONE);
        headBox.addView(moreTxt, Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 0, 0, 0, 8));

        emptyTxt = Ui.text(this, "مفيش تطابق في القاعدة.\nده مش معناه إن مفيش مرض — راجع دكتور.", 15, Ui.TEXT, true);
        emptyTxt.setVisibility(View.GONE);
        headBox.addView(emptyTxt, Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 0, 0, 0, 8));

        ListView list = new ListView(this);
        list.setDividerHeight(0);
        list.addHeaderView(headBox, null, false);
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        loading = Ui.text(this, "بترتب الأمراض…", 14, Ui.TEXT2, false);
        loading.setGravity(Gravity.CENTER);
        root.addView(loading);

        setContentView(root);

        adapter = new BaseAdapter() {
            public int getCount() { return results.size(); }
            public Object getItem(int i) { return results.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View cv, ViewGroup parent) {
                Store.Res r = results.get(i);
                LinearLayout card = Ui.card(ResultsActivity.this);
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                cp.setMargins(Ui.dp(ResultsActivity.this, 12), Ui.dp(ResultsActivity.this, 4), Ui.dp(ResultsActivity.this, 12), Ui.dp(ResultsActivity.this, 4));
                card.setLayoutParams(cp);

                LinearLayout top = new LinearLayout(ResultsActivity.this);
                top.setOrientation(LinearLayout.HORIZONTAL);
                top.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout texts = new LinearLayout(ResultsActivity.this);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.addView(Ui.text(ResultsActivity.this, r.d.label(), 16, Ui.TEXT, true));
                if (r.d.ar != null && !r.d.ar.isEmpty())
                    texts.addView(Ui.text(ResultsActivity.this, r.d.en, 11, Ui.TEXT2, false));
                top.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                card.addView(top);

                TextView sub = Ui.text(ResultsActivity.this, r.matched + " من " + sel.length + " أعراض موجودة في المرض ده", 12, Ui.TEXT2, false);
                sub.setPadding(0, Ui.dp(ResultsActivity.this, 4), 0, Ui.dp(ResultsActivity.this, 6));
                card.addView(sub);


                TextView kind = Ui.text(ResultsActivity.this, r.d.kindLabel(), 11, r.d.common() ? 0xFF0F6E5C : Ui.TEXT2, true);
                card.addView(kind);

                String src = r.d.srcLabel();
                card.addView(Ui.text(ResultsActivity.this, "المصدر: " + src + " · " + r.d.src + ":" + r.d.ext, 11, Ui.TEXT2, false));
                return card;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> a, View v, int i, long id) { showDetail(results.get(i)); }
        });

        new Thread(new Runnable() {
            public void run() {
                final List<Store.Res> res = store.rank(sel);
                java.util.Collections.sort(res, new java.util.Comparator<Store.Res>() {
                    public int compare(Store.Res a, Store.Res b) {
                        return Core.compareNames(a.d.label(), b.d.label());
                    }
                });
                runOnUiThread(new Runnable() {
                    public void run() {
                        results = res;
                        loading.setVisibility(View.GONE);
                        adapter.notifyDataSetChanged();
                        if (emptyTxt != null) emptyTxt.setVisibility(res.isEmpty() ? View.VISIBLE : View.GONE);
                        if (moreTxt != null) {
                            if (!res.isEmpty() && store.lastTotal > res.size()) {
                                moreTxt.setText("بيّن أول " + res.size() + " من " + store.lastTotal + " مرض مرتبط بالأعراض دي — ضيّق الاختيار بأعراض أكتر.");
                                moreTxt.setVisibility(View.VISIBLE);
                            } else {
                                moreTxt.setVisibility(View.GONE);
                            }
                        }
                    }
                });
            }
        }).start();
    }

    private void showDetail(Store.Res r) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int p = Ui.dp(this, 16);
        box.setPadding(p, p, p, p);

        box.addView(Ui.text(this, r.d.label(), 17, Ui.TEXT, true));
        if (r.d.ar != null && !r.d.ar.isEmpty()) box.addView(Ui.text(this, r.d.en, 12, Ui.TEXT2, false));
        box.addView(Ui.text(this, r.d.kindLabel() + (r.d.common() ? "" : " — مرض موثّق في قواعد الأمراض النادرة/الوراثية"), 11, Ui.TEXT2, false));
        box.addView(Ui.spacer(this, 8));
        box.addView(Ui.text(this, "الأعراض اللي انت اخترتها وموجودة في المرض ده:", 13, Ui.TEXT2, false));
        for (Map.Entry<Integer, Integer> e : r.detail.entrySet()) {
            String line = "• " + store.nameAr(e.getKey()) + " — " + store.freqLabel(e.getValue());
            box.addView(Ui.text(this, line, 14, Ui.TEXT, false));
        }
        box.addView(Ui.spacer(this, 10));
        box.addView(Ui.text(this, (r.d.common() ? "الحالة دي متسجلة بـ" : "المرض ده متسجل بـ") + r.d.n + " عرض في المصدر. التفاصيل والمصدر الرسمي من اللينكات تحت.", 12, Ui.TEXT2, false));
        box.addView(Ui.spacer(this, 8));

        final String url = r.d.url();
        TextView srcBtn = Ui.button(this, r.d.common() ? "افتح الحالة على ويكيداتا (CC0)" : "افتح المصدر الرسمي (" + r.d.srcLabel() + ")", Ui.PRIMARY, 0xFFFFFFFF);
        srcBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { Ui.open(ResultsActivity.this, url); } });
        box.addView(srcBtn, Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 0, 4, 0, 4));

        final String ml = r.d.medlineUrl();
        TextView mlBtn = Ui.button(this, "اقرا عن المرض على MedlinePlus", Ui.PRIMARY_LIGHT, Ui.PRIMARY);
        mlBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { Ui.open(ResultsActivity.this, ml); } });
        box.addView(mlBtn, Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 0, 4, 0, 4));

        ScrollView sc = new ScrollView(this);
        sc.addView(box);
        new AlertDialog.Builder(this).setView(sc).setPositiveButton("إغلاق", null).show();
    }
}
