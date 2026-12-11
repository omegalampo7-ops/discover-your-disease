package com.lampo.discoverdisease;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** سجل الاختبارات: كل اختبار عملته بتاريخه وأعراضه، وتقدر تفتحه تاني أو تمسحه. */
public class HistoryActivity extends Activity {

    private List<History.Entry> items = new ArrayList<History.Entry>();
    private BaseAdapter adapter;
    private TextView empty;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.rtl(getWindow().getDecorView());
        getWindow().setStatusBarColor(Ui.PRIMARY);
        try {
            setContentView(build());
        } catch (Throwable t) {
            // مفيش شاشة فاضية في أي حالة: لو حصل خطأ بنعرض رسالة وزر رجوع
            setContentView(fallback(t));
        }
    }

    private View build() {
        int p = Ui.dp(this, 14);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setBackgroundColor(Ui.PRIMARY);
        head.setPadding(p, p, p, p);
        TextView back = Ui.text(this, "رجوع ‹", 14, 0xFFCDE7E6, false);
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
        head.addView(back);
        head.addView(Ui.text(this, "  سجل الاختبارات", 19, 0xFFFFFFFF, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(head);

        LinearLayout note = Ui.card(this);
        note.addView(Ui.text(this, "ده سجل بالاختبارات اللي عملتها في التطبيق على الجهاز ده. مفيش حاجة بتطلع منه ولا بتتشارك مع حد غير لما انت تدوس «شارك».", 12, Ui.TEXT2, false));
        root.addView(note, Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 14, 10, 14, 6));

        empty = Ui.text(this, "لسه مفيش اختبارات محفوظة. اختار أعراض من الشاشة الرئيسية واضغط «شوف النتيجة» وهيتحفظ هنا.", 14, Ui.TEXT2, false);
        empty.setPadding(p, p, p, p);
        root.addView(empty);

        ListView list = new ListView(this);
        list.setDividerHeight(0);
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        adapter = new BaseAdapter() {
            public int getCount() { return items.size(); }
            public Object getItem(int i) { return items.get(i); }
            public long getItemId(int i) { return items.get(i).ts; }
            public View getView(int i, View cv, ViewGroup parent) {
                History.Entry e = items.get(i);
                LinearLayout card = Ui.card(HistoryActivity.this);
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                cp.setMargins(Ui.dp(HistoryActivity.this, 12), Ui.dp(HistoryActivity.this, 4), Ui.dp(HistoryActivity.this, 12), Ui.dp(HistoryActivity.this, 4));
                card.setLayoutParams(cp);
                card.addView(Ui.text(HistoryActivity.this, e.when(), 12, Ui.TEXT2, false));
                card.addView(Ui.text(HistoryActivity.this, e.symptoms, 15, Ui.TEXT, true));
                if (e.top != null && !e.top.isEmpty()) card.addView(Ui.text(HistoryActivity.this, e.top, 13, Ui.TEXT2, false));
                card.addView(Ui.text(HistoryActivity.this, "اضغط تفتح نفس الاختيار تاني", 11, Ui.PRIMARY, false));
                return card;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> a, View v, int i, long id) {
                History.Entry e = items.get(i);
                if (e.ids == null || e.ids.length < 2) return;
                Intent in = new Intent(HistoryActivity.this, ResultsActivity.class);
                in.putExtra("sel", e.ids);
                startActivity(in);
            }
        });

        // إجراء خطير شغال: إطار أحمر ونص أحمر، مش نفس رمادي الأزرار المعطّلة
        TextView clear = Ui.button(this, "امسح السجل كله", 0xFFFFFFFF, Ui.DANGER);
        clear.setBackground(Ui.round(0xFFFFF6F5, Ui.DANGER, 14, this));
        clear.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new android.app.AlertDialog.Builder(HistoryActivity.this)
                        .setMessage("تمسح كل الاختبارات المحفوظة؟")
                        .setNegativeButton("لا", null)
                        .setPositiveButton("امسح", new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface d, int w) {
                                new Thread(new Runnable() {
                                    public void run() {
                                        try { History.clear(HistoryActivity.this); } catch (Throwable t) { }
                                        reload();
                                    }
                                }).start();
                            }
                        }).show();
            }
        });
        root.addView(clear, Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 14, 6, 14, 14));

        Ui.padStatusBar(head);
        Ui.padNavBar(clear);
        reload();
        return root;
    }

    private View fallback(Throwable t) {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setBackgroundColor(Ui.PRIMARY);
        int p = Ui.dp(this, 14);
        head.setPadding(p, p, p, p);
        TextView back = Ui.text(this, "رجوع ‹", 14, 0xFFCDE7E6, false);
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
        head.addView(back);
        head.addView(Ui.text(this, "  سجل الاختبارات", 19, 0xFFFFFFFF, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(head);
        TextView msg = Ui.text(this, "مش قادر أفتح السجل دلوقتي. اقفل الشاشة وافتحها تاني.", 14, Ui.TEXT2, false);
        msg.setPadding(p, p, p, p);
        root.addView(msg);
        Ui.padStatusBar(head);
        return root;
    }

    /** قراية السجل من الـSharedPreferences في الخلفية، وبعدها تحديث الشاشة. */
    private void reload() {
        new Thread(new Runnable() {
            public void run() {
                final List<History.Entry> got;
                try {
                    got = History.list(HistoryActivity.this);
                } catch (Throwable t) {
                    return;
                }
                runOnUiThread(new Runnable() {
                    public void run() {
                        items = got;
                        if (adapter != null) adapter.notifyDataSetChanged();
                        if (empty != null) empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
                    }
                });
            }
        }).start();
    }
}
