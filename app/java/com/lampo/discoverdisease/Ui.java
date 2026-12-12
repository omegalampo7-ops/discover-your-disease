package com.lampo.discoverdisease;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Small view helpers: colours, rounded cards, Arabic-first text. */
public class Ui {

    public static final int BG = 0xFFF4F6F8;
    public static final int CARD = 0xFFFFFFFF;
    public static final int PRIMARY = 0xFF0F766E;
    public static final int PRIMARY_DARK = 0xFF0B5A55;
    public static final int PRIMARY_LIGHT = 0xFFE6F2F1;
    public static final int ACCENT = 0xFFB45309;
    public static final int ACCENT_LIGHT = 0xFFFEF3E2;
    public static final int DANGER = 0xFFDC2626;
    public static final int DANGER_LIGHT = 0xFFFEF2F2;
    public static final int TEXT = 0xFF0F1B23;
    public static final int TEXT2 = 0xFF5C6E77;
    public static final int LINE = 0xFFE6EBEF;
    public static final int CHIP_BG = 0xFFF1F5F8;

    private static android.graphics.Typeface F_REG, F_BOLD;

    /** خط Cairo المضمّن: الخط الافتراضي للعربية في أندرويد شكله ضعيف. */
    public static android.graphics.Typeface typeface(Context c, boolean bold) {
        try {
            if (bold) {
                if (F_BOLD == null) F_BOLD = android.graphics.Typeface.createFromAsset(c.getAssets(), "fonts/Cairo-Bold.ttf");
                return F_BOLD;
            }
            if (F_REG == null) F_REG = android.graphics.Typeface.createFromAsset(c.getAssets(), "fonts/Cairo-Regular.ttf");
            return F_REG;
        } catch (Throwable t) {
            return android.graphics.Typeface.DEFAULT;
        }
    }

    /** ظل خفيف للكروت (API 21+). */
    public static void lift(View v, float dp) {
        try { v.setElevation(dp(v.getContext(), dp)); } catch (Throwable t) { }
    }

    /** خلفية الهيدر: تدرج لأسفل مع زوايا سفلية مستديرة. */
    public static GradientDrawable hero(Context c) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{PRIMARY, PRIMARY_DARK});
        g.setCornerRadii(new float[]{0, 0, 0, 0, dp(c, 24), dp(c, 24), dp(c, 24), dp(c, 24)});
        return g;
    }

    /** حبة (pill) بلون خلفية ونص. */
    /**
     * اتجاه النص على حسب اللي جواه: العربي RTL، والإنجليزي اللي مالهوش حروف عربية LTR.
     * من غير ده الاسم الإنجليزي اللي بيبدأ بأرقام زي «45,X/46,XY …» بيتقلب ويبان مكسور.
     */
    public static void dir(TextView t, String s) {
        boolean ar = Core.isArabic(s);
        // الاتجاه بس — المحاذاة زي ما الشاشة محدداها، عشان السطر الإنجليزي يفضل في مكانه
        t.setTextDirection(ar ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);
    }

    public static TextView pill(Context c, String label, float sp, int fill, int textColor, boolean bold) {
        TextView t = new TextView(c);
        t.setText(label);
        t.setTextSize(sp);
        t.setTextColor(textColor);
        t.setTypeface(typeface(c, bold));
        t.setTextDirection(View.TEXT_DIRECTION_RTL);
        t.setBackground(round(fill, 0, 20, c));
        int px = dp(c, 12), py = dp(c, 7);
        t.setPadding(px, py, px, py);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    public static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    public static GradientDrawable round(int fill, int stroke, float radiusDp, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        if (stroke != 0) g.setStroke(dp(c, 1), stroke);
        return g;
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(typeface(c, bold));
        t.setLineSpacing(dp(c, 3), 1f);
        dir(t, s);
        return t;
    }

    public static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(CARD, LINE, 20, c));
        lift(l, 4);
        int p = dp(c, 14);
        l.setPadding(p, p, p, p);
        return l;
    }

    public static LinearLayout.LayoutParams lp(int w, int h, Context c) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams margins(LinearLayout.LayoutParams p, Context c, float l, float t, float r, float b) {
        p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        return p;
    }

    public static void open(Context c, String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Exception e) {
            Toast.makeText(c, "مفيش تطبيق يقدر يفتح اللينك ده", Toast.LENGTH_SHORT).show();
        }
    }

    public static void dial(Context c, String number) {
        try {
            Intent i = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Exception e) {
            Toast.makeText(c, "مش قادر أفتح لوحة الاتصال", Toast.LENGTH_SHORT).show();
        }
    }

    public static TextView button(Context c, String label, int fill, int textColor) {
        TextView b = new TextView(c);
        b.setText(label);
        b.setTextSize(16);
        b.setTextColor(textColor);
        b.setGravity(Gravity.CENTER);
        b.setTypeface(typeface(c, true));
        b.setBackground(round(fill, 0, 12, c));
        int p = dp(c, 12);
        b.setPadding(p, p, p, p);
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    /** A thin match bar. */
    public static class Bar extends View {
        private float frac;
        public Bar(Context c, float frac) {
            super(c);
            this.frac = Math.max(0f, Math.min(1f, frac));
        }
        @Override protected void onDraw(android.graphics.Canvas canvas) {
            int h = getHeight(), w = getWidth();
            android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            p.setColor(LINE);
            canvas.drawRoundRect(0, 0, w, h, h / 2f, h / 2f, p);
            p.setColor(frac >= 0.66f ? 0xFF2E7D32 : frac >= 0.4f ? 0xFFE08A00 : 0xFFB3261E);
            float fw = Math.max(h, w * frac);
            // في واجهة عربية الشريط بيمتلا من اليمين
            boolean rtl = false;
            try { rtl = getLayoutDirection() == android.view.View.LAYOUT_DIRECTION_RTL; } catch (Throwable t) { }
            if (rtl) canvas.drawRoundRect(w - fw, 0, w, h, h / 2f, h / 2f, p);
            else canvas.drawRoundRect(0, 0, fw, h, h / 2f, h / 2f, p);
        }
    }

    public static View spacer(Context c, int h) {
        View v = new View(c);
        v.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, h), c));
        return v;
    }

    /** شريط الحالة: أندرويد ١٥ بيرسم التطبيق تحت الشريط، فبنزود حشو الهيدر من فوق بدل ما يتغطى. */
    public static void padStatusBar(final View v) {
        final int l = v.getPaddingLeft(), t = v.getPaddingTop(), r = v.getPaddingRight(), b = v.getPaddingBottom();
        v.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            public WindowInsets onApplyWindowInsets(View view, WindowInsets in) {
                int top = 0;
                try { top = in.getSystemWindowInsetTop(); } catch (Throwable e) { }
                view.setPadding(l, t + top, r, b);
                return in;
            }
        });
    }

    /** شريط التنقل تحت: بنزود حشو آخر عنصر عشان ما يتغطاش. */
    public static void padNavBar(final View v) {
        final int l = v.getPaddingLeft(), t = v.getPaddingTop(), r = v.getPaddingRight(), b = v.getPaddingBottom();
        v.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            public WindowInsets onApplyWindowInsets(View view, WindowInsets in) {
                int bot = 0;
                try { bot = in.getSystemWindowInsetBottom(); } catch (Throwable e) { }
                view.setPadding(l, t, r, b + bot);
                return in;
            }
        });
    }

    public static android.widget.ProgressBar spinner(Context c) {
        android.widget.ProgressBar pb = new android.widget.ProgressBar(c);
        pb.setIndeterminate(true);
        try { pb.getIndeterminateDrawable().setColorFilter(PRIMARY, android.graphics.PorterDuff.Mode.SRC_IN); } catch (Throwable e) { }
        return pb;
    }

    /** شريط تقدم أفقي (0-100) بلون التطبيق. */
    public static android.widget.ProgressBar progressBar(Context c) {
        android.widget.ProgressBar pb = new android.widget.ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setProgress(0);
        try {
            pb.setProgressTintList(android.content.res.ColorStateList.valueOf(PRIMARY));
            pb.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(LINE));
        } catch (Throwable e) { }
        return pb;
    }

    public static void rtl(View v) {
        v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
    }

    /**
     * الفورميتر الوحيد للأرقام في التطبيق: أرقام عربية-هندية وفاصل آلاف «٬».
     * 3 -> ٣ · 11536 -> ١١٬٥٣٦ · 2026 -> ٢٬٠٢٦ (التواريخ بتتنسّق قبله بـdateAr).
     */
    public static String arNum(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length() + 4);
        int i = 0;
        while (i < s.length()) {
            char ch = s.charAt(i);
            if (ch < '0' || ch > '9') { b.append(ch); i++; continue; }
            int j = i;
            while (j < s.length() && s.charAt(j) >= '0' && s.charAt(j) <= '9') j++;
            String run = s.substring(i, j);
            int start = b.length();
            int digits = 0;
            for (int k = 0; k < run.length(); k++) {
                if (digits > 0 && (run.length() - k) % 3 == 0) b.append('\u066c');   // ٬
                b.append((char) ('\u0660' + (run.charAt(k) - '0')));
                digits++;
            }
            i = j;
        }
        return b.toString();
    }

    public static String arNum(int n) { return arNum(Integer.toString(n)); }

    /** تحويل أي أرقام جوه نص لأرقام عربية-هندية من غير فاصل آلاف (أرقام التليفون والتواريخ). */
    public static String digitsIn(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch >= '0' && ch <= '9') b.append((char) ('\u0660' + (ch - '0')));
            else b.append(ch);
        }
        return b.toString();
    }

    /** تحويل الأرقام لسنة/يوم من غير فاصل آلاف (التواريخ مش أعداد) */
    public static String digits(int n) {
        String v = Integer.toString(n);
        StringBuilder b = new StringBuilder(v.length());
        for (int i = 0; i < v.length(); i++) b.append((char) ('\u0660' + (v.charAt(i) - '0')));
        return b.toString();
    }

    private static final String[] AR_MONTHS = {"يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
            "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"};

    /** تاريخ بصيغة ISO (2026-09-01) -> «١ سبتمبر ٢٠٢٦». مكتوب بالكلام عشان البيدي ميتصرفش فيه. */
    public static String dateAr(String iso) {
        if (iso == null) return "";
        String v = iso.trim();
        if (v.length() < 10) return v;
        try {
            int y = Integer.parseInt(v.substring(0, 4));
            int m = Integer.parseInt(v.substring(5, 7));
            int d = Integer.parseInt(v.substring(8, 10));
            if (m < 1 || m > 12) return v;
            return digits(d) + " " + AR_MONTHS[m - 1] + " " + digits(y);
        } catch (Throwable t) {
            return v;
        }
    }

    /** رموز (✓ ✕) مش موجودة في خط Cairo: بنرسمها بخط النظام. */
    public static TextView glyph(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    /** أيقونة بحث صغيرة مرسومة، عشان مفيش رمز ماغنيفاير في الخط. */
    public static class Magnifier extends View {
        private final android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        public Magnifier(Context c, int color) {
            super(c);
            pt.setColor(color);
            pt.setStyle(android.graphics.Paint.Style.STROKE);
            pt.setStrokeWidth(dp(c, 2));
            pt.setStrokeCap(android.graphics.Paint.Cap.ROUND);
        }
        @Override protected void onDraw(android.graphics.Canvas cv) {
            float r = Math.min(getWidth(), getHeight()) * 0.30f;
            float cx = getWidth() * 0.44f, cy = getHeight() * 0.42f;
            cv.drawCircle(cx, cy, r, pt);
            cv.drawLine(cx + r * 0.72f, cy + r * 0.72f, getWidth() * 0.86f, getHeight() * 0.86f, pt);
        }
    }
}
