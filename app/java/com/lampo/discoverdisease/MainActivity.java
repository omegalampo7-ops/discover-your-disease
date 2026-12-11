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
    private TextView countText, goButton, pickedHeader, listNote;
    private LinearLayout pickedBar;
    private ListView list;
    private View loading;
    private View diseaseWrap, diseaseDivider;
    private TextView loadTxt;
    private android.widget.ProgressBar loadBar;
    private TextView loadPct;
    private static final int DISEASE_OPEN_DP = 120;    // سقف القسم عشان قائمة الأعراض تفضل باينة
    private static final int DISEASE_CLOSED_DP = 30;
    private boolean diseaseCollapsed = false;

    private LinearLayout catBar, quickBar;
    private HorizontalScrollView catScroll, quickScroll;
    private static final String[] QUICK = {"سخونية", "كحة", "صداع", "وجع في البطن", "ترجيع", "إسهال",
            "دوخة", "تعب وإجهاد", "ضيق نفس", "وجع في المفاصل", "طفح جلدي", "رجفة"};

    private EditText searchBox;

    private static long T0 = System.nanoTime();

    private static long ms(long t) { return (System.nanoTime() - t) / 1000000L; }

    private static void log(String what) {
        android.util.Log.i("DYD", what + "  (+" + ms(T0) + " ms since onCreate)");
    }

    @Override protected void onDestroy() {
        try { searchWorker.shutdownNow(); } catch (Throwable t) { }
        super.onDestroy();
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        T0 = System.nanoTime();
        try {
            android.os.StrictMode.setThreadPolicy(new android.os.StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads().detectDiskWrites().detectCustomSlowCalls()
                    .penaltyLog().build());
        } catch (Throwable t) { }
        log("onCreate start");
        getWindow().setStatusBarColor(Ui.PRIMARY);
        store = Store.get(this);
        buildUi();
        log("buildUi done");
        // Diagnostic path for the CI run: adb can not type Arabic, so the activity can be asked to put a
        // prepared string into the same search box a person types into. Same widget, same TextWatcher,
        // same search call — only the input method differs, and every keystroke logs compute/ui/count.
        final String bench = getIntent() == null ? null : getIntent().getStringExtra("dydbench");
        if (bench != null && bench.length() > 0) {
            final String[] parts = bench.split(",");
            final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
            h.postDelayed(new Runnable() {
                int i = 0;
                public void run() {
                    if (i >= parts.length || searchBox == null) { log("dydbench done"); return; }
                    log("dydbench set \"" + parts[i] + "\"");
                    searchBox.setText(parts[i]);
                    i++;
                    h.postDelayed(this, 1500);
                }
            }, 6000);
        }
        if (store.ready) { if (loading != null) loading.setVisibility(View.GONE); refresh(); log("first frame ready (index already loaded)"); maybeDisclaimer(); return; }
        new Thread(new Runnable() {
            public void run() {
                try {
                    long t = System.nanoTime();
                    store.load(new Store.Progress() {
                        public void step(int pct, String label) { setLoadUi(pct, label); }
                    });
                    log("store.load finished in " + ms(t) + " ms");
                    setLoadUi(100, "جاهز");
                    final long t2 = System.nanoTime();
                    runOnUiThread(new Runnable() {
                        public void run() {
                            long t3 = System.nanoTime();
                            loading.setVisibility(View.GONE);
                            refresh();
                            log("overlay hidden + list bound in " + ms(t3) + " ms (queued " + ms(t2) + " ms)");
                            maybeDisclaimer();
                            log("disclaimer shown");
                        }
                    });
                    long t4 = System.nanoTime();
                    store.ensureText();
                    log("ensureText " + ms(t4) + " ms");
                    t4 = System.nanoTime();
                    store.ensureNorm();
                    log("ensureNorm " + ms(t4) + " ms");
                    t4 = System.nanoTime();
                    store.ensureKeys();
                    log("ensureKeys " + ms(t4) + " ms (search sort keys ready)");
                    t4 = System.nanoTime();
                    store.ensureHeavy();
                    log("ensureHeavy " + ms(t4) + " ms");
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            if (loadTxt != null) loadTxt.setText("مش قادر أحمّل الفهرس: " + e.getMessage() + "\nاقفل التطبيق وافتحه تاني.");
                        }
                    });
                }
            }
        }).start();
    }

    /** تحديث شاشة التحميل من أي thread. */
    private void setLoadUi(final int pct, final String label) {
        runOnUiThread(new Runnable() {
            public void run() {
                try {
                    if (loadBar != null) loadBar.setProgress(pct);
                    if (loadPct != null) loadPct.setText(Ui.arNum(pct) + "٪");
                    if (loadTxt != null && label != null && label.length() > 0) loadTxt.setText(label);
                } catch (Throwable t) { }
            }
        });
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        // header
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setBackground(Ui.hero(this));
        int p = Ui.dp(this, 16);
        head.setPadding(p, p, p, Ui.dp(this, 40));
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.text(this, "اكتشف مرضك", 23, 0xFFFFFFFF, true);
        topRow.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView mine = Ui.text(this, "سجلي", 11, 0xFFFFFFFF, true);
        mine.setBackground(Ui.round(0x33FFFFFF, 0x88FFFFFF, 18, this));
        mine.setPadding(Ui.dp(this, 11), Ui.dp(this, 5), Ui.dp(this, 11), Ui.dp(this, 5));
        mine.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { startActivity(new Intent(MainActivity.this, HistoryActivity.class)); }
        });
        topRow.addView(mine);
        TextView about = Ui.text(this, "عن التطبيق", 11, 0xFFFFFFFF, true);
        about.setBackground(Ui.round(0x33FFFFFF, 0x88FFFFFF, 18, this));
        about.setPadding(Ui.dp(this, 11), Ui.dp(this, 5), Ui.dp(this, 11), Ui.dp(this, 5));
        about.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { startActivity(new Intent(MainActivity.this, AboutActivity.class)); }
        });
        topRow.addView(about);
        head.addView(topRow);
        TextView sub = Ui.text(this, "مرجع تعليمي أوفلاين — مش تشخيص", 12, 0xFFCFE9E6, false);
        sub.setPadding(0, Ui.dp(this, 4), 0, 0);
        head.addView(sub);
        root.addView(head);

        // emergency strip
        LinearLayout dangerCard = new LinearLayout(this);
        dangerCard.setOrientation(LinearLayout.HORIZONTAL);
        dangerCard.setGravity(Gravity.CENTER_VERTICAL);
        dangerCard.setBackground(Ui.round(Ui.DANGER_LIGHT, 0xFFF6C9C9, 16, this));
        Ui.lift(dangerCard, 3);
        int dcx = Ui.dp(this, 12), dcy = Ui.dp(this, 10);
        dangerCard.setPadding(dcx, dcy, dcx, dcy);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.setMargins(p, Ui.dp(this, 10), p, 0);
        TextView badge = Ui.text(this, "!", 18, 0xFFFFFFFF, true);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(Ui.round(Ui.DANGER, Ui.DANGER, 17, this));
        dangerCard.addView(badge, new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34)));
        LinearLayout dangerTexts = new LinearLayout(this);
        dangerTexts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams dtlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        dtlp.setMarginStart(Ui.dp(this, 10));   // المسافة بين العلامة والنص في RTL
        dangerTexts.addView(Ui.text(this, "علامات خطر؟ اتصل بالإسعاف", 13, Ui.DANGER, true));
        dangerTexts.addView(Ui.text(this, "ألم صدر · ضيق نفس شديد · علامات جلطة — ١٢٣", 11, 0xFF8A3A36, false));
        dangerCard.addView(dangerTexts, dtlp);
        dangerCard.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { Ui.dial(MainActivity.this, "123"); }
        });
        root.addView(dangerCard, dlp);

        // search
        LinearLayout searchWrap = new LinearLayout(this);
        searchWrap.setOrientation(LinearLayout.HORIZONTAL);
        searchWrap.setGravity(Gravity.CENTER_VERTICAL);
        searchWrap.setBackground(Ui.round(Ui.CARD, Ui.LINE, 16, this));
        Ui.lift(searchWrap, 4);
        int swx = Ui.dp(this, 12), swy = Ui.dp(this, 6);
        searchWrap.setPadding(swx, swy, swx, swy);
        searchWrap.addView(new Ui.Magnifier(this, Ui.TEXT2), new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22)));
        EditText search = new EditText(this);
        searchBox = search;
        search.setHint("دوّر بعرض أو باسم مرض: سخونية، كحة، إنفلونزا…");
        search.setTextSize(14);
        search.setSingleLine(true);
        search.setTypeface(Ui.typeface(this, false));
        search.setTextColor(Ui.TEXT);
        search.setHintTextColor(Ui.TEXT2);
        search.setBackgroundColor(0x00000000);
        search.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), 0, Ui.dp(this, 6));
        search.setTextDirection(View.TEXT_DIRECTION_RTL);
        search.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        LinearLayout.LayoutParams etlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        searchWrap.addView(search, etlp);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.setMargins(p, Ui.dp(this, 12), p, Ui.dp(this, 6));
        root.addView(searchWrap, sp);

        // دليل الأمراض: مدخل تاني للتطبيق من غير ما تختار أعراض
        LinearLayout browseRow = new LinearLayout(this);
        browseRow.setOrientation(LinearLayout.HORIZONTAL);
        browseRow.setGravity(Gravity.CENTER_VERTICAL);
        browseRow.setBackground(Ui.round(Ui.CARD, Ui.LINE, 14, this));
        Ui.lift(browseRow, 2);
        int brx = Ui.dp(this, 12), bry = Ui.dp(this, 9);
        browseRow.setPadding(brx, bry, brx, bry);
        LinearLayout browseTexts = new LinearLayout(this);
        browseTexts.setOrientation(LinearLayout.VERTICAL);
        browseTexts.addView(Ui.text(this, "دليل الأمراض", 14, Ui.TEXT, true));
        browseTexts.addView(Ui.text(this, "دوّر باسم المرض في كل الأمراض المسجلة", 11, Ui.TEXT2, false));
        browseRow.addView(browseTexts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        browseRow.addView(Ui.text(this, "›", 20, Ui.PRIMARY, true));
        browseRow.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { startActivity(new Intent(MainActivity.this, BrowseActivity.class)); }
        });
        LinearLayout.LayoutParams brp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brp.setMargins(p, 0, p, Ui.dp(this, 6));
        root.addView(browseRow, brp);

        // قسم الأمراض بالاسم بيتحط تحت قائمة الأعراض (شوف تحت) — الأولوية في شاشة الأعراض للعرض
        diseaseBox = new LinearLayout(this);
        diseaseBox.setOrientation(LinearLayout.VERTICAL);
        diseaseBox.setVisibility(View.GONE);
        diseaseBox.setBackgroundColor(Ui.CARD);
        diseaseBox.setPadding(p, Ui.dp(this, 8), p, Ui.dp(this, 10));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                query = s.toString();
                searchHandler.removeCallbacks(searchTask);
                searchStart = System.nanoTime();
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
        hs.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        hs.setClipToPadding(false);
        hs.addView(catBar);
        catScroll = hs;
        root.addView(hs, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // quick picks: the everyday symptoms, one tap
        quickBar = new LinearLayout(this);
        quickBar.setOrientation(LinearLayout.HORIZONTAL);
        quickBar.setPadding(p, 0, p, 0);
        HorizontalScrollView qs = new HorizontalScrollView(this);
        qs.setHorizontalScrollBarEnabled(false);
        qs.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        qs.setClipToPadding(false);
        qs.addView(quickBar);
        quickScroll = qs;
        root.addView(qs, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // selected symptoms: chips on top, each removable with one tap
        pickedHeader = Ui.text(this, "", 12, Ui.TEXT2, true);
        pickedHeader.setPadding(p, Ui.dp(this, 8), p, Ui.dp(this, 2));
        root.addView(pickedHeader);
        HorizontalScrollView phs = new HorizontalScrollView(this);
        phs.setHorizontalScrollBarEnabled(false);
        pickedBar = new LinearLayout(this);
        pickedBar.setOrientation(LinearLayout.HORIZONTAL);
        pickedBar.setPadding(p, 0, p, Ui.dp(this, 4));
        phs.addView(pickedBar);
        root.addView(phs, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        listNote = Ui.text(this, "", 12, Ui.TEXT2, false);
        listNote.setPadding(p, 0, p, Ui.dp(this, 2));
        root.addView(listNote);

        list = new ListView(this);
        list.setDividerHeight(0);
        list.setBackgroundColor(Ui.BG);

        LinearLayout loadBox = new LinearLayout(this);
        loadBox.setOrientation(LinearLayout.VERTICAL);
        loadBox.setGravity(Gravity.CENTER);
        loadBox.setBackgroundColor(Ui.BG);
        loadBox.addView(Ui.spinner(this), new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42)));
        loadTxt = Ui.text(this, "بنجهز الفهرس… أول مرة بس، خد ثانية.", 15, Ui.TEXT2, false);
        loadTxt.setGravity(Gravity.CENTER);
        loadTxt.setPadding(Ui.dp(this, 24), Ui.dp(this, 12), Ui.dp(this, 24), 0);
        loadBox.addView(loadTxt);
        loadBar = Ui.progressBar(this);
        LinearLayout.LayoutParams lbp = new LinearLayout.LayoutParams(Ui.dp(this, 180), Ui.dp(this, 8));
        lbp.setMargins(0, Ui.dp(this, 14), 0, 0);
        loadBox.addView(loadBar, lbp);
        loadPct = Ui.text(this, "٠٪", 12, Ui.TEXT2, false);
        loadPct.setGravity(Gravity.CENTER);
        loadPct.setPadding(0, Ui.dp(this, 6), 0, 0);
        loadBox.addView(loadPct);
        loading = loadBox;

        android.widget.FrameLayout content = new android.widget.FrameLayout(this);
        content.addView(list, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        content.addView(loading, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // آخر صف في القائمة بيتقطع نصه على الحد، فبيبان كسطر رمادي مقطوع فوق قسم الأمراض
        View listFade = new View(this);
        android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00FFFFFF, 0xFFFFFFFF});
        listFade.setBackground(gd);
        android.widget.FrameLayout.LayoutParams fp = new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 18));
        fp.gravity = Gravity.BOTTOM;
        content.addView(listFade, fp);

        // خط فاصل رفيع فوق قسم الأمراض
        diseaseDivider = new View(this);
        diseaseDivider.setBackgroundColor(Ui.LINE);
        diseaseDivider.setVisibility(View.GONE);

        // القسم بيتقفل على ارتفاع محدود عشان الكيبورد ميزغطش قائمة الأعراض
        android.widget.ScrollView dbScroll = new android.widget.ScrollView(this);
        dbScroll.setVerticalScrollBarEnabled(false);
        dbScroll.addView(diseaseBox);
        dbScroll.setVisibility(View.GONE);
        diseaseWrap = dbScroll;

        LinearLayout contentCol = new LinearLayout(this);
        contentCol.setOrientation(LinearLayout.VERTICAL);
        contentCol.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        contentCol.addView(diseaseDivider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(this, 1))));
        contentCol.addView(diseaseWrap, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, DISEASE_OPEN_DP)));
        root.addView(contentCol, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // bottom bar
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackgroundColor(Ui.CARD);
        bar.setPadding(p, Ui.dp(this, 8), p, Ui.dp(this, 10));
        countText = Ui.text(this, "اختار عرضين على الأقل", 12, Ui.TEXT2, false);
        countText.setGravity(Gravity.CENTER);
        bar.addView(countText);
        goButton = Ui.button(this, "شوف النتيجة", 0xFFCBDDE0, 0xFF7C8F93);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.setMargins(0, Ui.dp(this, 6), 0, 0);
        bar.addView(goButton, bp);
        goButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openResults(); }
        });
        root.addView(bar);

        setContentView(root);
        Ui.padStatusBar(head);
        Ui.padNavBar(bar);

        adapter = new BaseAdapter() {
            public int getCount() { return shown.size(); }
            public Object getItem(int i) { return i >= 0 && i < shown.size() ? shown.get(i) : null; }
            public long getItemId(int i) { return i >= 0 && i < shown.size() ? shown.get(i).id : -1L; }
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
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            public void onScrollStateChanged(AbsListView v, int state) {
                if (state == AbsListView.OnScrollListener.SCROLL_STATE_TOUCH_SCROLL) hideKeyboard();
            }
            public void onScroll(AbsListView v, int first, int visible, int total) {
                if (total > 0 && first + visible >= total - 8) loadMore();
            }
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

    /**
     * أول الشيبس يبان من أوله. في RTL محتوى الصف بيبدأ من اليمين، فـscrollX = 0 هو آخر الصف
     * مش أوله — علشان كده بنروح لأقصى سكرول (اللي هو البداية).
     */
    private void startOfRow(final View row) {
        if (!(row instanceof HorizontalScrollView)) return;
        final HorizontalScrollView h = (HorizontalScrollView) row;
        h.post(new Runnable() {
            public void run() {
                View child = h.getChildAt(0);
                if (child == null) return;
                h.scrollTo(Math.max(0, child.getWidth() - h.getWidth()), 0);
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

    private boolean quickDone = false;

    private void fillQuick() {
        if (quickBar == null || quickDone || store.meta.isEmpty()) return;
        quickDone = true;
        new Thread(new Runnable() {
            public void run() {
                final List<Store.Term> hits = new ArrayList<Store.Term>();
                for (String label : QUICK) {
                    List<Store.Term> h = store.search(label, 0, 1);
                    if (!h.isEmpty()) hits.add(h.get(0));
                }
                runOnUiThread(new Runnable() { public void run() { addQuickChips(hits); startOfRow(quickScroll); } });
            }
        }).start();
    }

    private void addQuickChips(List<Store.Term> hits) {
        if (quickBar == null) return;
        for (Store.Term t0 : hits) {
            final Store.Term t = t0;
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
        startOfRow(catScroll);
    }

    private static final int PAGE = 80;
    private int shownTotal = 0;
    private boolean loadingPage = false;

    private final java.util.concurrent.ExecutorService searchWorker = java.util.concurrent.Executors.newSingleThreadExecutor();
    private volatile int searchGen = 0;
    private volatile long searchStart = 0;

    private void refresh() { refresh0(); }

    /**
     * البحث كله بيتحسب على خيط واحد في الخلفية — مفيش أي فلترة أو ترتيب على خيط الواجهة.
     * كل حرف بيزوّد رقم جيل، وأي نتيجة قديمة بتوصل بعد ما المستخدم كتب حرف جديد بتترمي.
     */
    private void refresh0() {
        if (!store.ready) return;
        final int gen = ++searchGen;
        final String q = query == null ? "" : query;
        final int c0 = cat;
        final long t0 = System.nanoTime();
        searchWorker.execute(new Runnable() {
            public void run() {
                final Store.Hit h;
                final List<Store.Term> rows;
                final List<Store.Disease> dh;
                try {
                    h = store.searchTerms(q, c0);
                    rows = store.termsFrom(h.ids, 0, PAGE);
                    dh = store.searchDiseases(q, 3);
                } catch (Throwable t) { return; }
                final long compute = System.nanoTime() - t0;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (gen != searchGen) return;
                        long tu = System.nanoTime();
                        applySearch(rows, h.total, dh, q);
                        long ui = System.nanoTime() - tu;
                        long fromKey = searchStart > 0 ? (System.nanoTime() - searchStart) / 1000000L : -1;
                        log("search \"" + q + "\" " + q.length() + " chars cat " + c0 + " total=" + h.total
                                + " compute=" + (compute / 1000000L) + " ms ui=" + (ui / 1000000L)
                                + " ms fromKey=" + fromKey + " ms");
                    }
                });
            }
        });
    }

    /** كل اللي بيلمس الواجهة: بيعرض نتيجة جاهزة، من غير أي حساب. */
    private void applySearch(List<Store.Term> rows, int total, List<Store.Disease> dh, String q) {
        if (loading != null) loading.setVisibility(View.GONE);
        fillCats();
        fillQuick();
        shown = new ArrayList<Store.Term>(rows);
        shownTotal = total;
        if (listNote != null) {
            if (!q.isEmpty() && shownTotal == 0) {
                listNote.setText("مفيش تطابق في القاعدة. ده مش معناه إن مفيش مرض — جرّب كلمة تانية أو راجع دكتور.");
            } else {
                listNote.setText(q.isEmpty() ? ("كل الأعراض: " + Ui.arNum(shownTotal) + " عرض — استخدم البحث للوصول السريع")
                        : ("نتايج البحث: " + Ui.arNum(shownTotal) + " عرض"));
            }
        }
        if (adapter != null) adapter.notifyDataSetChanged();
        // setSelection(0) على قائمة فاضية بينده getItemId(0) قبل ما العدد الجديد يتطبق → IndexOutOfBoundsException
        if (list != null && !shown.isEmpty()) list.setSelection(0);
        showDiseaseMatches(dh, q);
        updatePicked();
    }

    /** تحميل الصفحة اللي بعدها من غير ما الشاشة تتعلق. */
    private void loadMore() {
        if (loadingPage || shown.size() >= shownTotal) return;
        loadingPage = true;
        final String q = query;
        final int c0 = cat;
        final int off = shown.size();
        new Thread(new Runnable() {
            public void run() {
                final List<Store.Term> more = store.page(q, c0, off, PAGE);
                runOnUiThread(new Runnable() {
                    public void run() {
                        loadingPage = false;
                        if (!q.equals(query) || c0 != cat) return;
                        shown.addAll(more);
                        if (adapter != null) adapter.notifyDataSetChanged();
                    }
                });
            }
        }).start();
    }

    private final android.os.Handler searchHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable searchTask = new Runnable() { public void run() { refresh(); } };

    private void applyDiseaseHeight() {
        if (diseaseWrap == null) return;
        ViewGroup.LayoutParams lp = diseaseWrap.getLayoutParams();
        if (lp == null) return;
        lp.height = Ui.dp(this, diseaseCollapsed ? DISEASE_CLOSED_DP : DISEASE_OPEN_DP);
        diseaseWrap.setLayoutParams(lp);
    }

    private void showDiseaseBox(boolean show) {
        if (diseaseBox != null) diseaseBox.setVisibility(show ? View.VISIBLE : View.GONE);
        if (diseaseWrap != null) diseaseWrap.setVisibility(show ? View.VISIBLE : View.GONE);
        if (diseaseDivider != null) diseaseDivider.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private List<Store.Disease> diseaseHits;
    private String diseaseQuery = "";

    /** الأمراض اللي اسمها فيه اللي كتبته — تحت قائمة الأعراض، مش فوقها. بترسم نتيجة محسوبة في الخلفية. */
    private void showDiseaseMatches(List<Store.Disease> hits, String query0) {
        if (diseaseBox == null) return;
        String q = query0 == null ? "" : query0.trim();
        if (q.length() < 2 || store.meta.isEmpty() || hits == null || hits.isEmpty()) {
            diseaseHits = null; diseaseQuery = q;
            diseaseBox.removeAllViews();
            showDiseaseBox(false);
            return;
        }
        diseaseHits = hits; diseaseQuery = q;
        renderDiseaseMatches();
        showDiseaseBox(true);
    }

    private void renderDiseaseMatches() {
        if (diseaseBox == null || diseaseHits == null) return;
        final String q = diseaseQuery;
        diseaseBox.removeAllViews();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setBackgroundColor(Ui.CARD);
        TextView headTxt = Ui.text(this, "أمراض اسمها فيه \"" + q + "\" — من دليل الأمراض", 12, Ui.TEXT2, true);
        head.addView(headTxt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(Ui.text(this, diseaseCollapsed ? "افتح ›" : "طيّ ‹", 12, Ui.PRIMARY, true));
        head.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                diseaseCollapsed = !diseaseCollapsed;
                applyDiseaseHeight();
                renderDiseaseMatches();
            }
        });
        diseaseBox.addView(head);
        if (diseaseCollapsed) return;
        for (final Store.Disease d : diseaseHits) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackground(Ui.round(Ui.CARD, Ui.LINE, 10, this));
            row.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
            row.addView(Ui.text(this, d.label(), 14, Ui.TEXT, true));
            if (!d.enSub().isEmpty()) row.addView(Ui.text(this, d.enSub(), 11, Ui.TEXT2, false));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { showDisease(d); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, Ui.dp(this, 4), 0, 0);
            diseaseBox.addView(row, lp);
        }
        TextView all = Ui.text(this, "شوف كل الأمراض اللي اسمها فيه ›", 13, Ui.PRIMARY, true);
        all.setPadding(0, Ui.dp(this, 8), 0, 0);
        all.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent it = new Intent(MainActivity.this, BrowseActivity.class);
                it.putExtra(BrowseActivity.EXTRA_QUERY, q);
                startActivity(it);
            }
        });
        diseaseBox.addView(all);
    }

    private void showDisease(final Store.Disease d) {
        Intent it = new Intent(this, DiseaseActivity.class);
        it.putExtra(DiseaseActivity.EXTRA_DIS, d.id);
        startActivity(it);
    }

    private void hideKeyboard() {
        View v = getCurrentFocus();
        if (v == null) return;
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
        v.clearFocus();
    }

    private static class Row {
        View root;
        TextView box, title, sub, cnt;
    }

    private Row buildRow() {
        Row r = new Row();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(Ui.round(Ui.CARD, Ui.LINE, 18, this));
        int q = Ui.dp(this, 12);
        row.setPadding(q, q, q, q);
        // الهوامش جوه ListView بتضيع (ListView بيستبدل LayoutParams)، فالكارت كان لازق في حرف الشاشة
        android.widget.FrameLayout wrap = new android.widget.FrameLayout(this);
        wrap.setPadding(Ui.dp(this, 12), Ui.dp(this, 5), Ui.dp(this, 12), Ui.dp(this, 5));
        Ui.lift(row, 4);

        r.box = Ui.glyph(this, "", 15, 0xFFFFFFFF);
        r.box.setGravity(Gravity.CENTER);
        row.addView(r.box, new LinearLayout.LayoutParams(Ui.dp(this, 28), Ui.dp(this, 28)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.setMargins(Ui.dp(this, 10), 0, Ui.dp(this, 8), 0);
        r.title = Ui.text(this, "", 15, Ui.TEXT, true);
        r.sub = Ui.text(this, "", 11, Ui.TEXT2, false);
        texts.addView(r.title);
        texts.addView(r.sub);
        row.addView(texts, tp);

        r.cnt = Ui.text(this, "", 10, Ui.TEXT2, false);
        r.cnt.setGravity(Gravity.CENTER);
        r.cnt.setSingleLine(true);
        r.cnt.setIncludeFontPadding(false);
        r.cnt.setMinWidth(Ui.dp(this, 46));
        r.cnt.setBackground(Ui.round(Ui.CHIP_BG, Ui.CHIP_BG, 10, this));
        int cbx = Ui.dp(this, 10), cby = Ui.dp(this, 4);
        r.cnt.setPadding(cbx, cby, cbx, cby);
        row.addView(r.cnt);
        wrap.addView(row, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        r.root = wrap;
        return r;
    }

    private void bindRow(Row r, Store.Term t) {
        boolean sel = picked.containsKey(t.id);
        r.box.setText(sel ? "✓" : "");
        r.box.setBackground(Ui.round(sel ? Ui.PRIMARY : 0xFFFFFFFF, sel ? Ui.PRIMARY : Ui.LINE, 14, MainActivity.this));
        r.title.setText(t.label());
        if (t.ar == null || t.ar.isEmpty()) {
            r.sub.setText("الاسم العربي غير متوفر");
            r.sub.setVisibility(View.VISIBLE);
        } else if (!t.enSub().isEmpty()) {
            r.sub.setText(t.enSub());
            r.sub.setVisibility(View.VISIBLE);
        } else {
            r.sub.setVisibility(View.GONE);
        }
        r.cnt.setText(Ui.arNum(t.ndis) + " مرض");
        r.root.setContentDescription(t.label() + (sel ? " — مختار" : ""));
    }

    private void updatePicked() {
        if (pickedBar != null) {
            pickedBar.removeAllViews();
            pickedHeader.setText(picked.isEmpty() ? "لسه مختارتش حاجة — علّم على الأعراض اللي عندك"
                    : "المختار (" + Ui.arNum(picked.size()) + ") — دوس على ✕ تشيل العرض");
            for (final Store.Term t : picked.values()) {
                LinearLayout chip = new LinearLayout(MainActivity.this);
                chip.setOrientation(LinearLayout.HORIZONTAL);
                chip.setGravity(Gravity.CENTER_VERTICAL);
                chip.setBackground(Ui.round(Ui.PRIMARY, Ui.PRIMARY, 16, MainActivity.this));
                int cx = Ui.dp(MainActivity.this, 10), cy = Ui.dp(MainActivity.this, 6);
                chip.setPadding(cx, cy, cx, cy);
                TextView name = Ui.text(MainActivity.this, t.label(), 13, 0xFFFFFFFF, true);
                chip.addView(name);
                TextView x = Ui.glyph(MainActivity.this, "✕", 12, 0xFFFFFFFF);
                x.setPaddingRelative(Ui.dp(MainActivity.this, 6), 0, 0, 0);
                chip.addView(x);
                chip.setContentDescription(t.label() + " — امسح");
                chip.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        picked.remove(t.id);
                        adapter.notifyDataSetChanged();
                        updatePicked();
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, 0, Ui.dp(MainActivity.this, 6), 0);
                pickedBar.addView(chip, lp);
            }
            if (!picked.isEmpty()) {
                TextView clear = Ui.text(MainActivity.this, "امسح الكل", 12, Ui.TEXT2, true);
                clear.setPadding(Ui.dp(MainActivity.this, 8), Ui.dp(MainActivity.this, 6), Ui.dp(MainActivity.this, 8), Ui.dp(MainActivity.this, 6));
                clear.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        picked.clear();
                        adapter.notifyDataSetChanged();
                        updatePicked();
                        android.widget.Toast.makeText(MainActivity.this, "اتمسح الكل", android.widget.Toast.LENGTH_SHORT).show();
                    }
                });
                pickedBar.addView(clear);
            }
        }
        int n = picked.size();
        if (n == 0) countText.setText("اختار عرضين على الأقل");
        else if (n == 1) countText.setText("(اخترت عرض واحد من ٢)");
        else countText.setText("جاهز — اخترت " + Ui.arNum(n) + " أعراض");
        goButton.setBackground(Ui.round(n >= 2 ? Ui.PRIMARY : 0xFFCBDDE0, 0, 24, this));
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

    /** الدايلوج بيتقرا ويتكتب في الخلفية: قراية SharedPreferences على المين ثريد بتوقف الواجهة. */
    private void maybeDisclaimer() {
        new Thread(new Runnable() {
            public void run() {
                boolean ack = false;
                try { ack = getSharedPreferences("store", 0).getBoolean("ack", false); } catch (Throwable t) { }
                if (ack) return;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (isFinishing()) return;
                        showDisclaimer();
                    }
                });
            }
        }).start();
    }

    private void showDisclaimer() {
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
                        new Thread(new Runnable() {
                            public void run() {
                                try { getSharedPreferences("store", 0).edit().putBoolean("ack", true).apply(); } catch (Throwable t) { }
                            }
                        }).start();
                    }
                })
                .setCancelable(false)
                .show();
    }
}