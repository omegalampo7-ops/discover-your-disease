package com.lampo.discoverdisease;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** دليل الأمراض: كل الأمراض المسجلة بالأسماء، بحث بالعربي أو الإنجليزي، من غير ما تختار أعراض. */
public class BrowseActivity extends Activity {

    /** لو جاي من شاشة الأعراض بكلمة بحث، الدليل بيفتح بيها على طول. */
    public static final String EXTRA_QUERY = "q";

    private Store store;
    private final List<Store.Disease> shown = new ArrayList<Store.Disease>();
    private BaseAdapter adapter;
    private TextView note;
    private ListView list;
    private TextView loading;
    private String query = "";
    private boolean ready = false;

    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable task = new Runnable() { public void run() { apply(); } };

    private final java.util.concurrent.ExecutorService worker = java.util.concurrent.Executors.newSingleThreadExecutor();
    private volatile int gen = 0;
    private volatile long keyAt = 0;

    private static void log(String what) {
        android.util.Log.i("DYD", what);
    }

    @Override protected void onDestroy() {
        try { worker.shutdownNow(); } catch (Throwable t) { }
        super.onDestroy();
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.rtl(getWindow().getDecorView());
        getWindow().setStatusBarColor(Ui.PRIMARY);
        store = Store.get(this);
        buildUi();
        new Thread(new Runnable() {
            public void run() {
                try { store.load(); } catch (Exception e) { }
                try { store.allDiseases(); } catch (Throwable t) { }
                try { store.ensureKeys(); } catch (Throwable t) { }
                runOnUiThread(new Runnable() {
                    public void run() {
                        ready = true;
                        if (loading != null) loading.setVisibility(View.GONE);
                        apply();
                    }
                });
            }
        }).start();
    }

    private void buildUi() {
        int p = Ui.dp(this, 14);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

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
        topRow.addView(Ui.pill(this, "دليل الأمراض", 11, 0x33FFFFFF, 0xFFFFFFFF, true));
        head.addView(topRow);
        TextView title = Ui.text(this, "دوّر باسم المرض", 22, 0xFFFFFFFF, true);
        title.setPadding(0, Ui.dp(this, 8), 0, 0);
        head.addView(title);
        head.addView(Ui.text(this, "كل الأمراض المسجلة في المصادر — بالعربي أو الإنجليزي، من غير ما تختار أعراض.", 12, 0xFFCFE9E6, false));
        root.addView(head);

        LinearLayout searchWrap = new LinearLayout(this);
        searchWrap.setOrientation(LinearLayout.HORIZONTAL);
        searchWrap.setGravity(Gravity.CENTER_VERTICAL);
        searchWrap.setBackground(Ui.round(Ui.CARD, Ui.LINE, 16, this));
        Ui.lift(searchWrap, 4);
        int swx = Ui.dp(this, 12), swy = Ui.dp(this, 6);
        searchWrap.setPadding(swx, swy, swx, swy);
        searchWrap.addView(new Ui.Magnifier(this, Ui.TEXT2), new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22)));
        EditText search = new EditText(this);
        search.setHint("اكتب اسم المرض: سكري، أنيميا، التهاب…");
        try {
            String q0 = getIntent().getStringExtra(EXTRA_QUERY);
            if (q0 != null && !q0.isEmpty()) {
                search.setText(q0);
                search.setSelection(q0.length());
                query = q0;
            }
        } catch (Throwable t) { }
        search.setTextSize(14);
        search.setSingleLine(true);
        search.setTypeface(Ui.typeface(this, false));
        search.setTextColor(Ui.TEXT);
        search.setHintTextColor(Ui.TEXT2);
        search.setBackgroundColor(0x00000000);
        search.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), 0, Ui.dp(this, 6));
        searchWrap.addView(search, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.setMargins(p, Ui.dp(this, 12), p, Ui.dp(this, 4));
        root.addView(searchWrap, sp);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                query = s.toString();
                keyAt = System.nanoTime();
                handler.removeCallbacks(task);
                handler.postDelayed(task, 220);
            }
            public void afterTextChanged(Editable s) { }
        });

        note = Ui.text(this, "بجمع الأمراض…", 12, Ui.TEXT2, false);
        note.setPadding(p, 0, p, Ui.dp(this, 2));
        root.addView(note);

        list = new ListView(this);
        list.setDividerHeight(0);
        list.setBackgroundColor(Ui.BG);
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            public void onScrollStateChanged(AbsListView v, int state) {
                if (state == AbsListView.OnScrollListener.SCROLL_STATE_TOUCH_SCROLL) hideKeyboard();
            }
            public void onScroll(AbsListView v, int a, int b, int c) { }
        });

        loading = Ui.text(this, "بحمّل دليل الأمراض…", 15, Ui.TEXT2, false);
        loading.setGravity(Gravity.CENTER);
        loading.setBackgroundColor(Ui.BG);

        android.widget.FrameLayout content = new android.widget.FrameLayout(this);
        content.addView(list, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        content.addView(loading, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        Ui.padStatusBar(head);
        Ui.padNavBar(list);

        adapter = new BaseAdapter() {
            public int getCount() { return shown.size(); }
            public Object getItem(int i) { return shown.get(i); }
            public long getItemId(int i) { return shown.get(i).id; }
            public View getView(int i, View cv, ViewGroup parent) {
                Row r;
                if (cv != null && cv.getTag() instanceof Row) {
                    r = (Row) cv.getTag();
                } else {
                    r = buildRow();
                    cv = r.root;
                    cv.setTag(r);
                }
                bindRow(r, shown.get(i));
                return cv;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> a, View v, int i, long id) { open(shown.get(i)); }
        });
    }

    private static class Row {
        LinearLayout root;
        TextView name, en, kind, sub;
    }

    private Row buildRow() {
        Row r = new Row();
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.setMargins(Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4));
        card.setLayoutParams(cp);
        r.name = Ui.text(this, "", 16, Ui.TEXT, true);
        card.addView(r.name);
        r.en = Ui.text(this, "", 11, Ui.TEXT2, false);
        card.addView(r.en);
        LinearLayout pills = new LinearLayout(this);
        pills.setOrientation(LinearLayout.HORIZONTAL);
        pills.setPadding(0, Ui.dp(this, 8), 0, 0);
        r.kind = Ui.pill(this, "", 11, Ui.CHIP_BG, Ui.TEXT2, true);
        pills.addView(r.kind);
        r.sub = Ui.pill(this, "", 11, Ui.PRIMARY_LIGHT, Ui.PRIMARY, true);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.setMargins(Ui.dp(this, 6), 0, 0, 0);
        pills.addView(r.sub, plp);
        card.addView(pills);
        card.addView(Ui.text(this, "التفاصيل والمصدر ›", 12, Ui.PRIMARY, true));
        r.root = card;
        return r;
    }

    private void bindRow(Row r, Store.Disease d) {
        r.name.setText(d.label());
        boolean hasAr = d.ar != null && !d.ar.isEmpty();
        String enSub = d.enSub();
        r.en.setText(enSub);
        r.en.setVisibility(enSub.isEmpty() ? View.GONE : View.VISIBLE);
        r.kind.setText(d.kindLabel());
        r.kind.setBackground(Ui.round(d.common() ? Ui.ACCENT : Ui.CHIP_BG, 0, 20, this));
        r.kind.setTextColor(d.common() ? 0xFFFFFFFF : Ui.TEXT2);
        r.sub.setText(Ui.arNum(d.n) + " عرض موثّق");
    }

    /** الفلترة كلها في الخلفية؛ الواجهة بتستلم نتيجة جاهزة بس، وأي نتيجة قديمة بتترمي. */
    private void apply() {
        if (!ready) return;
        final int g = ++gen;
        final String q = query == null ? "" : query;
        final long t0 = System.nanoTime();
        worker.execute(new Runnable() {
            public void run() {
                final List<Store.Disease> hits;
                try { hits = store.filterAll(q, 0); } catch (Throwable t) { return; }
                final long compute = System.nanoTime() - t0;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (g != gen) return;
                        long tu = System.nanoTime();
                        shown.clear();
                        shown.addAll(hits);
                        if (q.trim().isEmpty()) {
                            note.setText("كل الأمراض: " + Ui.arNum(shown.size()) + " — مرتبة أبجدياً بالاسم العربي، واللي مالوش اسم عربي بالترتيب الإنجليزي.");
                        } else if (shown.isEmpty()) {
                            note.setText("مفيش مرض بالاسم ده في القاعدة. جرّب كلمة أقصر، أو دوّر بعرض من الشاشة الرئيسية.");
                        } else {
                            note.setText("نتايج البحث: " + Ui.arNum(shown.size()) + " مرض");
                        }
                        adapter.notifyDataSetChanged();
                        list.setSelection(0);
                        long ui = System.nanoTime() - tu;
                        long fromKey = keyAt > 0 ? (System.nanoTime() - keyAt) / 1000000L : -1;
                        log("dir search \"" + q + "\" total=" + hits.size() + " compute=" + (compute / 1000000L)
                                + " ms ui=" + (ui / 1000000L) + " ms fromKey=" + fromKey + " ms");
                    }
                });
            }
        });
    }

    private void open(Store.Disease d) {
        Intent i = new Intent(this, DiseaseActivity.class);
        i.putExtra(DiseaseActivity.EXTRA_DIS, d.id);
        startActivity(i);
    }

    private void hideKeyboard() {
        View v = getCurrentFocus();
        if (v == null) return;
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
        v.clearFocus();
    }
}
