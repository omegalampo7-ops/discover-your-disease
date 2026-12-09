package com.lampo.discoverdisease;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import android.widget.Toast;
import android.content.Context;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;

public class MainActivity extends Activity {

    private Store store;
    private final Map<Integer, Store.Term> picked = new LinkedHashMap<Integer, Store.Term>();
    private List<Store.Term> shown = new ArrayList<Store.Term>();
    private int cat = 0;
    private String query = "";
    private LinearLayout diseaseBox;
    private BaseAdapter adapter;
    private TextView countText, goButton, selectedText, listNote;
    private ListView list;
    private View loading;
    private LinearLayout catBar, quickBar;
    private static final String[] QUICK = {"سخونية", "كحة", "صداع", "وجع في البطن", "ترجيع", "إسهال",
            "دوخة", "تعب وإجهاد", "ضيق نفس", "وجع في المفاصل", "طفح جلدي", "رجفة"};

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.rtl(getWindow().getDecorView());
        getWindow().setStatusBarColor(Ui.PRIMARY);
        store = Store.get(this);
        buildUi();
        if (!store.meta.isEmpty()) { refresh(); return; }
        new Thread(new Runnable() {
            public void run() {
                try {
                    store.load();
                    runOnUiThread(new Runnable() { public void run() { loading.setVisibility(View.GONE); refresh(); maybeDisclaimer(); } });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            loading.setVisibility(View.GONE);
                            Toast.makeText(MainActivity.this, "مشكلة في تحميل الفهرس: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        }).start();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        // header
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setBackgroundColor(Ui.PRIMARY);
        int p = Ui.dp(this, 14);
        head.setPadding(p, p, p, p);
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.text(this, "دليل الأعراض", 22, 0xFFFFFFFF, true);
        topRow.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView about = Ui.text(this, "عن التطبيق", 13, 0xFFCDE7E6, false);
        about.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6));
        about.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { startActivity(new Intent(MainActivity.this, AboutActivity.class)); }
        });
        topRow.addView(about);
        head.addView(topRow);
        TextView sub = Ui.text(this, "معلومات موثقة من مصادر طبية رسمية — مش تشخيص", 13, 0xFFCDE7E6, false);
        sub.setPadding(0, Ui.dp(this, 4), 0, 0);
        head.addView(sub);
        root.addView(head);

        // emergency strip
        TextView danger = Ui.text(this, "علامات خطر؟ ألم صدر، ضيق نفس شديد، علامات جلطة — اتصل بالإسعاف 123", 13, 0xFFFFFFFF, true);
        danger.setBackgroundColor(Ui.DANGER);
        danger.setGravity(Gravity.CENTER);
        danger.setPadding(p, Ui.dp(this, 10), p, Ui.dp(this, 10));
        danger.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { Ui.dial(MainActivity.this, "123"); }
        });
        root.addView(danger);

        // search
        EditText search = new EditText(this);
        search.setHint("دوّر على العرض: سخونية، كحة، وجع في البطن…");
        search.setTextSize(15);
        search.setSingleLine(true);
        search.setTextColor(Ui.TEXT);
        search.setHintTextColor(Ui.TEXT2);
        search.setBackground(Ui.round(Ui.CARD, Ui.LINE, 12, this));
        search.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.setMargins(p, Ui.dp(this, 10), p, Ui.dp(this, 6));
        root.addView(search, sp);

        diseaseBox = new LinearLayout(this);
        diseaseBox.setOrientation(LinearLayout.VERTICAL);
        diseaseBox.setVisibility(View.GONE);
        LinearLayout.LayoutParams dbp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dbp.setMargins(p, 0, p, Ui.dp(this, 6));
        root.addView(diseaseBox, dbp);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                query = s.toString();
                searchHandler.removeCallbacks(searchTask);
                searchHandler.postDelayed(searchTask, 250);
            }
            public void afterTextChanged(Editable s) { }
        });

        // categories (filled after the index loads)
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        catBar = new LinearLayout(this);
        catBar.setOrientation(LinearLayout.HORIZONTAL);
        catBar.setPadding(p, 0, p, 0);
        hs.addView(catBar);
        root.addView(hs, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // quick picks: the everyday symptoms, one tap
        quickBar = new LinearLayout(this);
        quickBar.setOrientation(LinearLayout.HORIZONTAL);
        quickBar.setPadding(p, 0, p, 0);
        HorizontalScrollView qs = new HorizontalScrollView(this);
        qs.setHorizontalScrollBarEnabled(false);
        qs.addView(quickBar);
        root.addView(qs, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // selected summary
        selectedText = Ui.text(this, "", 13, Ui.TEXT2, false);
        selectedText.setPadding(p, Ui.dp(this, 6), p, Ui.dp(this, 4));
        selectedText.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (picked.isEmpty()) return;
                picked.clear();
                updatePicked();
                adapter.notifyDataSetChanged();
                android.widget.Toast.makeText(MainActivity.this, "اتمسح الكل", android.widget.Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(selectedText);

        listNote = Ui.text(this, "", 12, Ui.TEXT2, false);
        listNote.setPadding(p, 0, p, Ui.dp(this, 2));
        root.addView(listNote);

        list = new ListView(this);
        list.setDividerHeight(0);
        list.setBackgroundColor(Ui.BG);

        loading = Ui.text(this, "بحمّل الفهرس… أول مرة بس، خد ثانية.", 15, Ui.TEXT2, false);
        ((TextView) loading).setGravity(Gravity.CENTER);
        loading.setBackgroundColor(Ui.BG);

        android.widget.FrameLayout content = new android.widget.FrameLayout(this);
        content.addView(list, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        content.addView(loading, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // bottom bar
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackgroundColor(Ui.CARD);
        bar.setPadding(p, Ui.dp(this, 8), p, Ui.dp(this, 10));
        countText = Ui.text(this, "اختار عرضين على الأقل", 12, Ui.TEXT2, false);
        countText.setGravity(Gravity.CENTER);
        bar.addView(countText);
        goButton = Ui.button(this, "شوف الأمراض اللي فيها نفس أعراضك", 0xFFCBDDE0, 0xFF7C8F93);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.setMargins(0, Ui.dp(this, 6), 0, 0);
        bar.addView(goButton, bp);
        goButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openResults(); }
        });
        root.addView(bar);

        setContentView(root);

        adapter = new BaseAdapter() {
            public int getCount() { return shown.size(); }
            public Object getItem(int i) { return shown.get(i); }
            public long getItemId(int i) { return shown.get(i).id; }
            public View getView(int i, View cv, ViewGroup parent) {
                Store.Term t = shown.get(i);
                LinearLayout row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setBackground(Ui.round(Ui.CARD, Ui.LINE, 12, MainActivity.this));
                int q = Ui.dp(MainActivity.this, 12);
                row.setPadding(q, q, q, q);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rp.setMargins(Ui.dp(MainActivity.this, 12), Ui.dp(MainActivity.this, 4), Ui.dp(MainActivity.this, 12), Ui.dp(MainActivity.this, 4));
                row.setLayoutParams(rp);
                row.setContentDescription(t.label() + (picked.containsKey(t.id) ? " — مختار" : ""));

                TextView box = Ui.text(MainActivity.this, picked.containsKey(t.id) ? "✓" : "", 15, 0xFFFFFFFF, true);
                box.setGravity(Gravity.CENTER);
                box.setBackground(Ui.round(picked.containsKey(t.id) ? Ui.PRIMARY : 0xFFFFFFFF, picked.containsKey(t.id) ? Ui.PRIMARY : Ui.LINE, 8, MainActivity.this));
                row.addView(box, new LinearLayout.LayoutParams(Ui.dp(MainActivity.this, 28), Ui.dp(MainActivity.this, 28)));

                LinearLayout texts = new LinearLayout(MainActivity.this);
                texts.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                tp.setMargins(Ui.dp(MainActivity.this, 10), 0, Ui.dp(MainActivity.this, 8), 0);
                texts.addView(Ui.text(MainActivity.this, t.label(), 16, Ui.TEXT, true));
                if (t.ar != null && !t.ar.isEmpty() && t.en != null && !t.en.equals(t.ar))
                    texts.addView(Ui.text(MainActivity.this, t.en, 11, Ui.TEXT2, false));
                row.addView(texts, tp);

                TextView cnt = Ui.text(MainActivity.this, t.ndis + "", 11, Ui.TEXT2, false);
                row.addView(cnt);
                return row;
            }
        };
        list.setAdapter(adapter);
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            public void onScrollStateChanged(AbsListView v, int state) {
                if (state == AbsListView.OnScrollListener.SCROLL_STATE_TOUCH_SCROLL) hideKeyboard();
            }
            public void onScroll(AbsListView v, int a, int b, int c) { }
        });
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> a, View v, int i, long id) {
                Store.Term t = shown.get(i);
                if (picked.containsKey(t.id)) picked.remove(t.id); else picked.put(t.id, t);
                hideKeyboard();
                updatePicked();
                adapter.notifyDataSetChanged();
            }
        });
    }

    private void addCatChip(LinearLayout parent, final int id, String label) {
        TextView chip = Ui.text(this, label, 13, cat == id ? 0xFFFFFFFF : Ui.TEXT, cat == id);
        chip.setBackground(Ui.round(cat == id ? Ui.PRIMARY : Ui.CARD, cat == id ? Ui.PRIMARY : Ui.LINE, 16, this));
        chip.setPadding(Ui.dp(this, 12), Ui.dp(this, 7), Ui.dp(this, 12), Ui.dp(this, 7));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        chip.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                cat = id;
                ViewGroup parent = (ViewGroup) v.getParent();
                for (int i = 0; i < parent.getChildCount(); i++) {
                    TextView c = (TextView) parent.getChildAt(i);
                    boolean on = i == (id == 0 ? 0 : indexOfCat(id) + 1);
                    c.setBackground(Ui.round(on ? Ui.PRIMARY : Ui.CARD, on ? Ui.PRIMARY : Ui.LINE, 16, MainActivity.this));
                    c.setTextColor(on ? 0xFFFFFFFF : Ui.TEXT);
                }
                refresh();
            }
        });
        parent.addView(chip, lp);
    }

    private int indexOfCat(int id) {
        for (int i = 0; i < store.cats.size(); i++) if (store.cats.get(i).id == id) return i;
        return -1;
    }

    private void fillQuick() {
        if (quickBar == null || quickBar.getChildCount() > 0 || store.meta.isEmpty()) return;
        for (String label : QUICK) {
            final java.util.List<Store.Term> hits = store.search(label, 0, 1);
            if (hits.isEmpty()) continue;
            final Store.Term t = hits.get(0);
            TextView chip = Ui.text(this, t.label(), 13, Ui.TEXT, false);
            chip.setBackground(Ui.round(Ui.PRIMARY_LIGHT, Ui.PRIMARY_LIGHT, 16, this));
            chip.setPadding(Ui.dp(this, 12), Ui.dp(this, 7), Ui.dp(this, 12), Ui.dp(this, 7));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, Ui.dp(this, 2), Ui.dp(this, 6), Ui.dp(this, 6));
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (!picked.containsKey(t.id)) picked.put(t.id, t);
                    hideKeyboard();
                    updatePicked();
                    adapter.notifyDataSetChanged();
                }
            });
            quickBar.addView(chip, lp);
        }
    }

    private void fillCats() {
        if (catBar == null || catBar.getChildCount() > 0) return;
        addCatChip(catBar, 0, "الكل");
        for (Store.Cat c : store.cats) addCatChip(catBar, c.id, c.ar);
    }

    private void refresh() {
        if (store.meta.isEmpty()) return;
        fillCats();
        fillQuick();
        shown = store.search(query, cat, 200);
        if (listNote != null) {
            int total = store.countWhere(cat);
            if (!query.isEmpty() && shown.isEmpty()) {
                listNote.setText("مفيش تطابق في القاعدة. ده مش معناه إن مفيش مرض — جرّب كلمة تانية أو راجع دكتور.");
            } else {
                listNote.setText(query.isEmpty() ? ("بيّن أكتر " + shown.size() + " عرض من " + total + " — استخدم البحث للباقي")
                        : ("نتايج البحث: " + shown.size() + " عرض"));
            }
        }
        if (adapter != null) adapter.notifyDataSetChanged();
        fillDiseaseMatches();
        updatePicked();
    }

    private final android.os.Handler searchHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable searchTask = new Runnable() { public void run() { refresh(); } };

    /** Diseases whose name matches what the user typed, shown above the symptom list. */
    private void fillDiseaseMatches() {
        if (diseaseBox == null) return;
        diseaseBox.removeAllViews();
        String q = query == null ? "" : query.trim();
        if (q.length() < 2 || store.meta.isEmpty()) { diseaseBox.setVisibility(View.GONE); return; }
        final java.util.List<Store.Disease> hits = store.searchDiseases(q, 5);
        if (hits.isEmpty()) { diseaseBox.setVisibility(View.GONE); return; }
        diseaseBox.addView(Ui.text(this, "أمراض فيها \"" + q + "\"", 12, Ui.TEXT2, true));
        for (final Store.Disease d : hits) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackground(Ui.round(Ui.CARD, Ui.LINE, 10, this));
            row.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
            row.addView(Ui.text(this, d.label(), 14, Ui.TEXT, true));
            if (d.ar != null && !d.ar.isEmpty()) row.addView(Ui.text(this, d.en, 11, Ui.TEXT2, false));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { showDisease(d); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, Ui.dp(this, 4), 0, 0);
            diseaseBox.addView(row, lp);
        }
        diseaseBox.setVisibility(View.VISIBLE);
    }

    private void showDisease(final Store.Disease d) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int p = Ui.dp(this, 16);
        box.setPadding(p, p, p, p);
        box.addView(Ui.text(this, d.label(), 17, Ui.TEXT, true));
        if (d.ar != null && !d.ar.isEmpty()) box.addView(Ui.text(this, d.en, 12, Ui.TEXT2, false));
        box.addView(Ui.text(this, d.kindLabel() + (d.common() ? " — أعراضها من ويكيداتا (CC0)" : " — مرض موثّق في قواعد الأمراض النادرة/الوراثية"), 11, Ui.TEXT2, false));
        box.addView(Ui.spacer(this, 6));
        box.addView(Ui.text(this, (d.common() ? "حالة مسجّلة في " : "مرض مسجّل في ") + d.srcLabel() + " · " + d.n + " عرض موثّق. ده مرجع تعليمي مش تشخيص، ولو عندك أعراض كشف عند دكتور.", 12, Ui.TEXT2, false));
        box.addView(Ui.spacer(this, 8));
        final String url = d.url();
        TextView srcBtn = Ui.button(this, d.common() ? "افتح الحالة على ويكيداتا (CC0)" : "افتح المصدر الرسمي (" + d.srcLabel() + ")", Ui.PRIMARY, 0xFFFFFFFF);
        srcBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { Ui.open(MainActivity.this, url); } });
        box.addView(srcBtn, Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 0, 4, 0, 4));
        final String ml = d.medlineUrl();
        TextView mlBtn = Ui.button(this, "اقرا عنه على MedlinePlus", Ui.PRIMARY_LIGHT, Ui.PRIMARY);
        mlBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { Ui.open(MainActivity.this, ml); } });
        box.addView(mlBtn, Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 0, 4, 0, 4));
        new AlertDialog.Builder(this)
                .setView(box)
                .setPositiveButton("تمام", null)
                .show();
    }

    private void hideKeyboard() {
        View v = getCurrentFocus();
        if (v == null) return;
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
        v.clearFocus();
    }

    private void updatePicked() {
        StringBuilder sb = new StringBuilder();
        for (Store.Term t : picked.values()) {
            if (sb.length() > 0) sb.append(" • ");
            sb.append(t.label());
        }
        selectedText.setText(picked.isEmpty() ? "لسه مختارتش حاجة" : "المختار (" + picked.size() + "): " + sb);
        int n = picked.size();
        countText.setText(n < 2 ? "اختار عرضين على الأقل (مختار " + n + ")" : "مختار " + n + " عرض — جاهز");
        goButton.setBackground(Ui.round(n >= 2 ? Ui.PRIMARY : 0xFFCBDDE0, 0, 12, this));
        goButton.setTextColor(n >= 2 ? 0xFFFFFFFF : 0xFF7C8F93);
    }

    private void openResults() {
        if (picked.size() < 2) {
            new AlertDialog.Builder(this)
                    .setMessage("اختار عرضين على الأقل علشان النتيجة تبقى ليها معنى.")
                    .setPositiveButton("تمام", null).show();
            return;
        }
        int[] sel = new int[picked.size()];
        int i = 0;
        for (Integer id : picked.keySet()) sel[i++] = id;
        Intent in = new Intent(this, ResultsActivity.class);
        in.putExtra("sel", sel);
        startActivity(in);
    }

    private void maybeDisclaimer() {
        SharedPreferences sp = getSharedPreferences("store", 0);
        if (sp.getBoolean("ack", false)) return;
        new AlertDialog.Builder(this)
                .setTitle("قبل ما تبدأ — اقرا ده")
                .setMessage("التطبيق ده معلومات طبية موثقة، ومش بديل عن الدكتور.\n\n"
                        + "• مش بيشخّص ومش بيقول إن عندك المرض ده بشكل مؤكد.\n"
                        + "• بيعرض الأمراض المسجّلة علمياً اللي فيها الأعراض اللي انت اختارتها، وكل مرض معاه مصدره الرسمي.\n"
                        + "• مفيش جرعات أدوية ولا نصايح علاج هنا.\n"
                        + "• مطابقة أو عدم مطابقة مش معناها إثبات أو نفي لأي مرض. ده مرجع تعليمي مش تشخيص.\n"
                        + "• لو عندك ألم في الصدر، ضيق نفس شديد، أو علامات جلطة، سيب التطبيق واتصل بالإسعاف فوراً (123 في مصر).\n\n"
                        + "الفهرس مبني على Human Phenotype Ontology — 12,867 مرض مسجّل علمياً بأعراضه الموثقة. ده مش كل الأمراض في الدنيا.")
                .setPositiveButton("فهمت، يلا", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        getSharedPreferences("store", 0).edit().putBoolean("ack", true).commit();
                    }
                })
                .setCancelable(false)
                .show();
    }
}
