package com.lampo.discoverdisease;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class AboutActivity extends Activity {

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.rtl(getWindow().getDecorView());
        getWindow().setStatusBarColor(Ui.PRIMARY);
        Store s = Store.get(this);
        int p = Ui.dp(this, 14);
        if (s.meta.isEmpty()) {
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
                    try { s.load(); } catch (Exception e) { }
                    runOnUiThread(new Runnable() { public void run() { recreate(); } });
                }
            }).start();
            return;
        }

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
        head.addView(Ui.text(this, "  عن التطبيق والمصادر", 19, 0xFFFFFFFF, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(head);

        ScrollView sc = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(p, p, p, p);
        sc.addView(box);
        root.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        Ui.padStatusBar(head);
        Ui.padNavBar(sc);

        add(box, "التطبيق ده إيه", "تختار الأعراض اللي عندك، والتطبيق يعرض الأمراض المسجّلة علمياً اللي فيها الأعراض دي، مرتبة حسب مدى توافقها. كل مرض معاه مصدره الرسمي ولينك يفتح.\n\nالتطبيق معلومات بس: مش بيشخّص، ومش بيقول إن عندك المرض بشكل مؤكد، ومفيهوش جرعات أدوية ولا نصايح علاج. أي قرار علاجي مع الدكتور.");
        add(box, "الفهرس", "عدد الحالات: " + num("n_dis") + "\nمنها " + num("n_dis_hpo") + " مرض نادر/وراثي موثّق (HPO) و" + num("n_dis_common") + " حالة شائعة\nعدد روابط حالة↔عرض: " + num("n_ann") + "\nعدد الأعراض: " + num("n_terms") + " (منها " + num("n_terms_ar") + " باسم عربي)\nمنها " + num("n_terms_pickable") + " عرض قابل للاختيار، وفيه " + num("n_terms_nolink") + " عرض في الفهرس مفيش ليهم ولا مرض مرتبط فمش بيظهروا في القايمة\n\nالأمراض النادرة مكتوبة باسمها العلمي بالإنجليزي، لأن مفيش اسم عربي رسمي معتمد ليها في المصادر المفتوحة. الأمراض الشائعة مكتوبة بالعربي.\n\nده مش كل أمراض الدنيا: دي الحالات اللي ليها توثيق للأعراض. حالات شائعة كتير لسه مش موجودة (زي ارتفاع ضغط الدم والسكتة الدماغية)، ولو عرضك مش موجود لازم تكشف عند دكتور.");
        add(box, "Human Phenotype Ontology (HPO)", "المصدر الأساسي لربط الأعراض بالأمراض.\nنسخة الأونتولوجي: " + dt("hpo_ontology_version") + "\nنسخة الروابط: " + dt("hpo_annotation_version") + "\n\nإقرار: المنتج ده بيستخدم Human Phenotype Ontology (HPO). حقوق HPO محفوظة لمشروع HPO، والاستخدام بإذن ترخيصهم: https://hpo.jax.org/app/license\n\nالاستشهاد: " + s.meta.get("hpo_citation") + "\n\nمحتوى HPO المستخدم هنا مش متغيّر، وعلاقاته المنطقية زي ما هي.");
        add(box, "أسماء الأعراض بالعربي", s.meta.get("ar_labels_source") + ". الأعراض الشائعة اتراجعت واتصلحت يدوياً، والباقي زي ما المصدر نشرها.");
        add(box, "Orphanet", "بيانات الأمراض النادرة وروابطها. الترخيص: CC BY 4.0 — https://www.orphadata.com/\n" + s.meta.get("orphanet_license"));
        add(box, "MedlinePlus", "لينكات للقراءة بس، مفيش نص منسوخ. المصدر: U.S. National Library of Medicine. \"Source: National Library of Medicine\".");
        add(box, "Wikidata (CC0) — الحالات الشائعة", "أسماء الحالات الشائعة بالعربي، وقوائم أعراضها، من Wikidata تحت ترخيص CC0 — https://www.wikidata.org/\nكل حالة شائعة معاها رقم العنصر بتاعها (QID) في خانة المصدر، وتقدر تفتحها وتشوف الأعراض ومصادرها.\n\nعدد الحالات الشائعة في الفهرس: " + num("n_dis_common") + "\n\nوأسماء الأمراض النادرة بالعربي كمان من Wikidata: " + num("n_dis_ar") + " من " + num("n_dis_hpo") + ". الباقي بيتعرض بالاسم العلمي الإنجليزي زي ما هو في المصدر، لأننا مش بنخترع ترجمات طبية.");
        add(box, "مصادر رسمية للحالات الشائعة (ملك عام)", "أعراض حالات زي السكتة الدماغية والصرع والاكتئاب وقصور الكلى المزمن وتليف الكبد وانقطاع النفس النومي وأنيميا نقص الحديد وهشاشة العظام والزرق مأخوذة من صفحات حكومية أمريكية ملك عام: CDC، NIDDK/NIH، NHLBI/NIH، NIAMS/NIH، NEI/NIH. لينك الصفحة اللي اتاخدت منها الأعراض موجود جوه تفاصيل كل حالة.\n\nفيه حالات شائعة مالهاش أعراض أصلاً (ارتفاع ضغط الدم، السمنة) فمش موجودة في الفهرس عن قصد: التطبيق بيدور بالأعراض، والحالتين دول بيتكشفوا بقياس الضغط والوزن عند الدكتور.");
        add(box, "أرقام الطوارئ في مصر", "الإسعاف: ١٢٣\nالشرطة: ١٢٢\nخط دعم الصحة النفسية: ١٦٣٢٨ (الخط الحالي)\nونفس الخط على ٠٨٠٠٨٨٨٠٧٠٠ (لسه شغال)");
        add(box, "النسخة", "نسخة التطبيق: " + Ui.arNum(versionName()) + " (" + Ui.arNum(versionCode()) + ")\nالفهرس اتبني: " + dt("built"));
        setContentView(root);
    }

    /** رقم من الميتاداتا بالفورميتر الوحيد: ١٢٬٩٣٧ */
    private String num(String key) { return Ui.arNum(Store.get(this).meta.get(key)); }

    /** تاريخ من الميتاداتا مكتوب بالكلام: ١ سبتمبر ٢٠٢٦ */
    private String dt(String key) { return Ui.dateAr(Store.get(this).meta.get(key)); }

    private String versionName() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return "?"; }
    }

    private int versionCode() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode; } catch (Exception e) { return 0; }
    }

    private void add(LinearLayout box, String title, String body) {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, title, 16, Ui.PRIMARY, true));
        TextView t = Ui.text(this, body, 13, Ui.TEXT, false);
        t.setPadding(0, Ui.dp(this, 6), 0, 0);
        card.addView(t);
        box.addView(card, Ui.margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), this, 0, 0, 0, 8));
    }
}
