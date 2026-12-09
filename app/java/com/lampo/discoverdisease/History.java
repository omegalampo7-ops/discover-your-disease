package com.lampo.discoverdisease;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** سجل محلي للاختبارات اللي المستخدم عملها. مفيش إنترنت ومفيش أي حاجة بتطلع من الجهاز. */
public class History {

    public static class Entry {
        public long ts;
        public int[] ids;
        public String symptoms;
        public String top;
        public int total;

        public String when() {
            return new SimpleDateFormat("d MMM yyyy - h:mm a", new Locale("ar", "EG")).format(new Date(ts));
        }
    }

    private static final String PREF = "history";
    private static final String KEY = "log";
    private static final int MAX = 30;

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREF, 0);
    }

    public static void add(Context c, int[] ids, String symptoms, String top, int total) {
        try {
            JSONArray arr = read(c);
            JSONObject o = new JSONObject();
            o.put("ts", System.currentTimeMillis());
            JSONArray idArr = new JSONArray();
            for (int id : ids) idArr.put(id);
            o.put("ids", idArr);
            o.put("symptoms", symptoms);
            o.put("top", top);
            o.put("total", total);
            JSONArray out = new JSONArray();
            out.put(o);
            for (int i = 0; i < arr.length() && i < MAX - 1; i++) out.put(arr.get(i));
            sp(c).edit().putString(KEY, out.toString()).apply();
        } catch (Exception e) { }
    }

    public static List<Entry> list(Context c) {
        List<Entry> out = new ArrayList<Entry>();
        JSONArray arr = read(c);
        for (int i = 0; i < arr.length(); i++) {
            try {
                JSONObject o = arr.getJSONObject(i);
                Entry e = new Entry();
                e.ts = o.optLong("ts");
                e.symptoms = o.optString("symptoms");
                e.top = o.optString("top");
                e.total = o.optInt("total");
                JSONArray idArr = o.optJSONArray("ids");
                int n = idArr == null ? 0 : idArr.length();
                e.ids = new int[n];
                for (int k = 0; k < n; k++) e.ids[k] = idArr.getInt(k);
                out.add(e);
            } catch (Exception ex) { }
        }
        return out;
    }

    public static void clear(Context c) {
        sp(c).edit().remove(KEY).apply();
    }

    private static JSONArray read(Context c) {
        try { return new JSONArray(sp(c).getString(KEY, "[]")); } catch (Exception e) { return new JSONArray(); }
    }
}
