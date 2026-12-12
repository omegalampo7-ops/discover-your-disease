package com.lampo.discoverdisease;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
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
    private boolean savedToHistory = false;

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
        head.setBackground(Ui.hero(this));
        head.setPadding(p, p, p, p);
        TextView back = Ui.text(this, "رجوع ‹", 14, 0xFFCDE7E6, false);
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
        head.addView(back);
        TextView title = Ui.text(this, "  أمراض مرتبطة بأعراضك", 21, 0xFFFFFFFF, true);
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
        sum.addView(Ui.text(this, "الأعراض اللي اخترتها (" + Ui.arNum(sel.length) + ")", 13, Ui.TEXT2, false));
        sum.addView(Ui.text(this, names.toString(), 15, Ui.TEXT, true));
        final String symptomsLine = names.toString();
        TextView share = Ui.button(this, "شارك النتيجة", 0xFFCBDDE0, 0xFF1F4B4A);
        share.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { shareResult(symptomsLine); }
        });
        sum.addView(share, Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 0, 10, 0, 0));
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
            // فلاج أفكار إيذاء النفس لوحده مش حالة إسعاف: كارت هادي ورقم خط الدعم، مش كارت الطوارئ الأحمر
            boolean hasSuicide = redIds.contains(SUICIDE_FLAG);
            boolean hasOther = redIds.size() > (hasSuicide ? 1 : 0);
            boolean supportOnly = hasSuicide && !hasOther;
            StringBuilder sb = new StringBuilder();
            // رقم واحد في الشاشة الواحدة بشكل واحد: أي أرقام جوه نص المصدر تتحول عربي-هندي
            for (String s : redLines) sb.append(Ui.digitsIn(s)).append("\n");
            LinearLayout card = Ui.card(this);
            if (supportOnly) {
                card.setBackground(Ui.round(0xFFEAF6F5, Ui.PRIMARY, 14, this));
                card.addView(Ui.text(this, "لازم تكلم حد", 18, Ui.PRIMARY, true));
                card.addView(Ui.text(this, "مش لازم تعدّي ده لوحدك. كلم حد قريب منك، أو اتصل بخط دعم الصحة النفسية في مصر — مجاني وبيرد عليك حد.", 14, Ui.TEXT, false));
                // رقمين: الخط الحالي ١٦٣٢٨ الأول، والخط القديم اللي لسه شغال تحته
                card.addView(Ui.text(this, "١٦٣٢٨", 22, Ui.PRIMARY, true));
                card.addView(Ui.text(this, sb.toString().trim(), 13, Ui.TEXT2, false));
                TextView call = Ui.button(this, "اتصل بـ ١٦٣٢٨", Ui.PRIMARY, 0xFFFFFFFF);
                call.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { Ui.dial(ResultsActivity.this, "16328"); } });
                card.addView(call, Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 0, 10, 0, 0));
                card.addView(Ui.text(this, "أو ٠٨٠٠٨٨٨٠٧٠٠", 18, Ui.PRIMARY, true), Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 0, 10, 0, 0));
                TextView call2 = Ui.button(this, "اتصل بـ ٠٨٠٠٨٨٨٠٧٠٠", Ui.PRIMARY, 0xFFFFFFFF);
                call2.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { Ui.dial(ResultsActivity.this, "08008880700"); } });
                card.addView(call2, Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 0, 8, 0, 0));
            } else {
                card.setBackground(Ui.round(Ui.DANGER_LIGHT, Ui.DANGER, 14, this));
                card.addView(Ui.text(this, "علامات خطر — اتصل بالإسعاف ١٢٣", 17, Ui.DANGER, true));
                if (hasSuicide) card.addView(Ui.text(this, "وللضغط النفسي: ١٦٣٢٨ أو ٠٨٠٠٨٨٨٠٧٠٠", 14, Ui.DANGER, true));
                card.addView(Ui.text(this, sb.toString().trim(), 14, Ui.TEXT, false));
                TextView call = Ui.button(this, "اتصل بالإسعاف ١٢٣", Ui.DANGER, 0xFFFFFFFF);
                call.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { Ui.dial(ResultsActivity.this, "123"); } });
                card.addView(call, Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 0, 10, 0, 0));
            }
            headBox.addView(card, Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 0, 0, 0, 8));
        }

        // المنهجية: سطر واحد ظاهر دايمًا + التفاصيل مطوية تحت «إزاي بنحسب النتيجة»
        LinearLayout note = Ui.card(this);
        final LinearLayout howBody = new LinearLayout(this);
        howBody.setOrientation(LinearLayout.VERTICAL);
        howBody.setVisibility(View.GONE);
        howBody.addView(Ui.text(this, "مبني على " + Ui.arNum(store.meta.get("n_dis")) + " مرض: " + Ui.arNum(store.meta.get("n_dis_hpo")) + " مرض نادر/وراثي موثّق (Human Phenotype Ontology) و" + Ui.arNum(store.meta.get("n_dis_common")) + " حالة شائعة (أعراضها من ويكيداتا، CC0).", 13, Ui.TEXT2, false));
        howBody.addView(Ui.text(this, "ده مش كل الأمراض: حالات شائعة زي ارتفاع ضغط الدم والسمنة غالباً من غير أعراض أصلاً، ولو العرض بسيط ومش في القائمة لازم تكشف عند دكتور.", 13, Ui.TEXT2, false));
        howBody.addView(Ui.text(this, "الفهرس ده بيوصف ارتباطات مسجّلة في المصادر العلمية بين أعراض وأمراض — مش احتمال إصابة شخص بعينه، ومش تقدير لحالتك.", 13, Ui.TEXT2, false));
        howBody.addView(Ui.text(this, "مرتبة أبجدياً بالاسم اللي شايفه: اللي ليه اسم عربي الأول بالترتيب الأبجدي العربي، وبعده اللي مالوش اسم عربي بالترتيب الإنجليزي. الترتيب مش معناه إن اللي فوق أقرب ليك.", 13, Ui.TEXT2, false));
        final TextView howToggle = Ui.text(this, "إزاي بنحسب النتيجة ›", 14, Ui.PRIMARY, true);
        howToggle.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean show = howBody.getVisibility() != View.VISIBLE;
                howBody.setVisibility(show ? View.VISIBLE : View.GONE);
                howToggle.setText(show ? "إخفاء الشرح ‹" : "إزاي بنحسب النتيجة ›");
            }
        });
        howToggle.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        note.addView(howToggle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        note.addView(Ui.text(this, "مرجع تعليمي مش تشخيص — مش تقدير لحالتك.", 12, Ui.TEXT2, false));
        note.addView(howBody);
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
        Ui.padStatusBar(head);
        Ui.padNavBar(list);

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
                if (!r.d.enSub().isEmpty())
                    texts.addView(Ui.text(ResultsActivity.this, r.d.enSub(), 11, Ui.TEXT2, false));
                top.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                card.addView(top);

                LinearLayout pills = new LinearLayout(ResultsActivity.this);
                pills.setOrientation(LinearLayout.HORIZONTAL);
                pills.setPadding(0, Ui.dp(ResultsActivity.this, 8), 0, Ui.dp(ResultsActivity.this, 6));
                TextView kind = Ui.pill(ResultsActivity.this, r.d.kindLabel(), 11,
                        r.d.common() ? Ui.ACCENT : Ui.CHIP_BG, r.d.common() ? 0xFFFFFFFF : Ui.TEXT2, true);
                pills.addView(kind);
                String matchTxt = r.matched == 1
                        ? ("عرض واحد من " + Ui.arNum(sel.length))
                        : (Ui.arNum(r.matched) + " من " + Ui.arNum(sel.length) + " أعراض");
                TextView sub = Ui.pill(ResultsActivity.this, matchTxt, 11, Ui.PRIMARY_LIGHT, Ui.PRIMARY, true);
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                plp.setMargins(Ui.dp(ResultsActivity.this, 6), 0, 0, 0);
                pills.addView(sub, plp);
                card.addView(pills);

                String src = r.d.srcLabel();
                card.addView(Ui.text(ResultsActivity.this, "المصدر: " + src + " · " + r.d.src + ":" + r.d.ext, 11, Ui.TEXT2, false));
                card.addView(Ui.text(ResultsActivity.this, "التفاصيل والمصدر ›", 12, Ui.PRIMARY, true));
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
                        if (!savedToHistory) {
                            savedToHistory = true;
                            saveToHistory(res);
                        }
                        loading.setVisibility(View.GONE);
                        adapter.notifyDataSetChanged();
                        if (emptyTxt != null) emptyTxt.setVisibility(res.isEmpty() ? View.VISIBLE : View.GONE);
                        if (moreTxt != null) {
                            if (!res.isEmpty() && store.lastTotal > res.size()) {
                                moreTxt.setText("بيّن أول " + Ui.arNum(res.size()) + " من " + Ui.arNum(store.lastTotal) + " مرض مرتبط بالأعراض دي — ضيّق الاختيار بأعراض أكتر.");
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

    private void saveToHistory(List<Store.Res> res) {
        try {
            StringBuilder sym = new StringBuilder();
            for (int i = 0; i < sel.length; i++) {
                if (i > 0) sym.append(" • ");
                sym.append(store.nameAr(sel[i]));
            }
            StringBuilder top = new StringBuilder();
            int n = Math.min(3, res.size());
            for (int i = 0; i < n; i++) {
                if (i > 0) top.append(" • ");
                top.append(res.get(i).d.label());
            }
            History.add(this, sel, sym.toString(), top.length() == 0 ? "" : "أول أمراض مرتبطة: " + top, store.lastTotal);
        } catch (Throwable t) { }
    }

    private void shareResult(String symptomsLine) {
        StringBuilder sb = new StringBuilder();
        sb.append("اختبار أعراض من تطبيق «اكتشف مرضك»\n");
        sb.append("الأعراض اللي اخترتها: ").append(symptomsLine).append("\n");
        if (!results.isEmpty()) {
            sb.append("أول أمراض مرتبطة بيها:\n");
            int n = Math.min(5, results.size());
            for (int i = 0; i < n; i++) sb.append("• ").append(results.get(i).d.label()).append("\n");
        }
        sb.append("\nمطابقة أو عدم مطابقة مش معناها إثبات أو نفي لأي مرض. ده مرجع تعليمي مش تشخيص.");
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, sb.toString());
        try {
            startActivity(Intent.createChooser(i, "شارك النتيجة"));
        } catch (Exception e) {
            android.widget.Toast.makeText(this, "مفيش تطبيق يقدر يشارك", android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    private void showDetail(Store.Res r) {
        int n = r.detail.size();
        int[] mt = new int[n], mf = new int[n];
        int i = 0;
        for (Map.Entry<Integer, Integer> e : r.detail.entrySet()) {
            mt[i] = e.getKey();
            mf[i] = e.getValue();
            i++;
        }
        Intent it = new Intent(this, DiseaseActivity.class);
        it.putExtra(DiseaseActivity.EXTRA_DIS, r.d.id);
        it.putExtra(DiseaseActivity.EXTRA_TERMS, mt);
        it.putExtra(DiseaseActivity.EXTRA_FREQS, mf);
        it.putExtra(DiseaseActivity.EXTRA_SELN, sel.length);
        startActivity(it);
    }
}
