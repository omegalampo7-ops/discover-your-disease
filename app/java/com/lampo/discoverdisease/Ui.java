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
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Small view helpers: colours, rounded cards, Arabic-first text. */
public class Ui {

    public static final int BG = 0xFFF4F7F8;
    public static final int CARD = 0xFFFFFFFF;
    public static final int PRIMARY = 0xFF0E6E6C;
    public static final int PRIMARY_LIGHT = 0xFFE0F0EF;
    public static final int DANGER = 0xFFB3261E;
    public static final int DANGER_LIGHT = 0xFFFFE8E6;
    public static final int TEXT = 0xFF14232A;
    public static final int TEXT2 = 0xFF5B6D74;
    public static final int LINE = 0xFFDCE5E7;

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
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setTextDirection(View.TEXT_DIRECTION_RTL);
        t.setLineSpacing(dp(c, 3), 1f);
        return t;
    }

    public static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(CARD, LINE, 14, c));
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
        b.setTypeface(b.getTypeface(), android.graphics.Typeface.BOLD);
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
            canvas.drawRoundRect(0, 0, Math.max(h, w * frac), h, h / 2f, h / 2f, p);
        }
    }

    public static View spacer(Context c, int h) {
        View v = new View(c);
        v.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, h), c));
        return v;
    }

    public static void rtl(View v) {
        v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
    }
}
