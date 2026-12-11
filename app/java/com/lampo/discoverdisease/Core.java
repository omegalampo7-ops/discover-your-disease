package com.lampo.discoverdisease;

/**
 * Pure logic with no Android dependencies, so it can be compiled and tested on a plain JVM
 * (see ci/jvm/TestCore.java). The app and the tests run exactly this code.
 */
public final class Core {

    /** Arabic/Egyptian search normalisation: lowercase, strip diacritics, unify alef/ya/ta-marbuta. */
    public static String norm(String s) {
        if (s == null) return "";
        s = s.toLowerCase();
        s = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFKD);
        s = stripMarks(s);
        s = s.replace('\u0623', '\u0627').replace('\u0625', '\u0627').replace('\u0622', '\u0627')
             .replace('\u0629', '\u0647').replace('\u0649', '\u064a')
             .replace('\u0626', '\u064a').replace('\u0624', '\u0648');
        return s.trim();
    }

    /**
     * بيشيل علامات التشكيل بعد NFKD من غير regex: نفس نتيجة replaceAll("\p{M}") بس أسرع بكتير،
     * والبحث بيرتب آلاف الأسماء في كل ضغطة حرف.
     */
    public static String stripMarks(String s) {
        if (s == null) return "";
        int n = s.length();
        boolean has = false;
        for (int i = 0; i < n; i++) {
            int t = Character.getType(s.charAt(i));
            if (t == Character.NON_SPACING_MARK || t == Character.COMBINING_SPACING_MARK || t == Character.ENCLOSING_MARK) { has = true; break; }
        }
        if (!has) return s;
        StringBuilder b = new StringBuilder(n);
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            int t = Character.getType(c);
            if (t == Character.NON_SPACING_MARK || t == Character.COMBINING_SPACING_MARK || t == Character.ENCLOSING_MARK) continue;
            b.append(c);
        }
        return b.toString();
    }

    /** Inverse-document-frequency weight of a chosen symptom: rarer symptoms count for more. */
    public static double weight(int diseases, int diseasesWithSymptom) {
        return Math.log(1.0 + (double) diseases / Math.max(1, diseasesWithSymptom));
    }

    /** Frequency percent from the annotation (-1 = not stated by the source) mapped to a 0..1 share. */
    public static double presence(int freqPercent) {
        if (freqPercent < 0) return 0.5;
        if (freqPercent > 100) return 1.0;
        return freqPercent / 100.0;
    }

    /** Weighted match of one disease: matched share of the chosen symptoms, weighted by rarity. */
    public static double score(double weightedSum, double weightSum) {
        if (weightSum <= 0) return 0;
        double s = weightedSum / weightSum;
        if (s < 0) return 0;
        if (s > 1) return 1;
        return s;
    }

    /** Rank order: score, then how many chosen symptoms matched, then a stable id order. */
    public static int compare(double scoreA, int matchedA, int idA, double scoreB, int matchedB, int idB) {
        int c = matchedB - matchedA;          // diseases that explain more of your symptoms come first
        if (c != 0) return c;
        c = Double.compare(scoreB, scoreA);   // then the ones where those symptoms are most typical
        if (c != 0) return c;
        return idA - idB;
    }

    /**
     * الاسم العربي المكسور: فيه حروف لاتينية أو أرقام، أو الجزء العربي فيه أقل من ٣ حروف.
     * الأسماء دي بتتعرض بالإنجليزي بدل ما العربي المكسور يبقى عنوان.
     */
    public static boolean arabicNameDirty(String ar) {
        if (ar == null) return false;
        String v = ar.trim();
        if (v.isEmpty()) return false;
        int arLetters = 0;
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            if (c >= 0x0600 && c <= 0x06FF) { if (Character.isLetter(c)) arLetters++; continue; }
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) return true;
            if (c >= '0' && c <= '9') return true;
        }
        return arLetters < 3;
    }

    /**
     * الاسم العربي اللي مبقى اسم عربي أصلاً (أقل من ٣ حروف عربية) — زي «TSC2».
     * ده اللي بيتشال في الأعراض كمان؛ لكن عرض عربي مفهوم جواه رقم أو رمز لاتيني بيفضل عربي.
     */
    public static boolean arabicNameTooShort(String ar) {
        if (ar == null) return false;
        String v = ar.trim();
        if (v.isEmpty()) return false;
        int arLetters = 0;
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            if (c >= 0x0600 && c <= 0x06FF && Character.isLetter(c)) arLetters++;
        }
        return arLetters < 3;
    }

    /** True when the text contains Arabic letters (the app is Arabic-first, so those names come first). */
    public static boolean isArabic(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0x0600 && c <= 0x06FF) return true;
        }
        return false;
    }

    /**
     * Alphabetical order of the name the user actually reads.
     * Arabic names first (Arabic alphabetical order via norm, so hamza forms sort as alef),
     * then English-only names. Within one script it is a plain alphabetical order.
     */
    public static int compareNames(String a, String b) {
        boolean arA = isArabic(a), arB = isArabic(b);
        if (arA != arB) return arA ? -1 : 1;
        int c = norm(a).compareTo(norm(b));
        if (c != 0) return c;
        if (a == null) return b == null ? 0 : -1;
        return a.compareToIgnoreCase(b);
    }

    public static String freqLabel(int f) {
        if (f < 0) return "النسبة مش محددة في المصدر";
        if (f >= 100) return "موجود في كل الحالات";
        if (f >= 80) return "شائع جداً";
        if (f >= 30) return "شائع";
        if (f >= 5) return "أحياناً";
        return "نادر";
    }
}
