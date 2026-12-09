package com.lampo.discoverdisease;

/** Plain-JVM tests for the logic the app runs. No Android, no emulator needed. */
public class TestCore {

    static int pass = 0;
    static int fail = 0;

    static void eq(String what, Object got, Object want) {
        if (got == null ? want == null : got.equals(want)) {
            pass++;
        } else {
            fail++;
            System.out.println("FAIL " + what + ": got " + got + " want " + want);
        }
    }

    static void near(String what, double got, double want) {
        if (Math.abs(got - want) < 1e-9) {
            pass++;
        } else {
            fail++;
            System.out.println("FAIL " + what + ": got " + got + " want " + want);
        }
    }

    public static void main(String[] a) {
        // --- Arabic search normalisation
        eq("norm alef", Core.norm("ألم"), "الم");
        eq("norm hamza-alef", Core.norm("إسهال"), "اسهال");
        eq("norm ta marbuta", Core.norm("حرارة"), "حراره");
        eq("norm ya", Core.norm("مستشفى"), "مستشفي");
        eq("norm diacritics", Core.norm("سُخونية"), "سخونيه");
        eq("norm english case", Core.norm("Fever"), "fever");
        eq("norm spaces", Core.norm("  كحة  "), "كحه");
        eq("norm null", Core.norm(null), "");

        // --- rarity weight: a symptom in every disease weighs less than a rare one
        double common = Core.weight(12867, 2544);   // seizure: 2544 diseases
        double rare = Core.weight(12867, 47);       // polyuria: 47 diseases
        eq("rare weighs more", rare > common, true);
        near("weight formula", Core.weight(1000, 100), Math.log(11.0));

        // --- presence from the source frequency
        near("presence 100", Core.presence(100), 1.0);
        near("presence 50", Core.presence(50), 0.5);
        near("presence unknown", Core.presence(-1), 0.5);
        near("presence over 100", Core.presence(140), 1.0);

        // --- score: two chosen symptoms, both present in the disease at 100% -> 1.0
        double w1 = Core.weight(1000, 100), w2 = Core.weight(1000, 10);
        double all = Core.presence(100) * w1 + Core.presence(100) * w2;
        near("score full match", Core.score(all, w1 + w2), 1.0);
        double half = Core.presence(100) * w1;
        near("score one of two", Core.score(half, w1 + w2), w1 / (w1 + w2));
        near("score empty", Core.score(0, 0), 0.0);
        eq("score clamps", Core.score(10, 1) <= 1.0, true);

        // --- ordering: score first, then matched count, then stable id
        eq("more matched symptoms first", Core.compare(0.9, 2, 5, 0.5, 3, 6) > 0, true);
        eq("then by score", Core.compare(0.5, 2, 9, 0.7, 2, 1) > 0, true);
        eq("order stable", Core.compare(0.5, 2, 1, 0.5, 2, 2) < 0, true);
        eq("order equal", Core.compare(0.5, 2, 2, 0.5, 2, 2), 0);

        // --- frequency wording
        eq("freq 100", Core.freqLabel(100), "موجود في كل الحالات");
        eq("freq 90", Core.freqLabel(90), "شائع جداً");
        eq("freq 55", Core.freqLabel(55), "شائع");
        eq("freq 17", Core.freqLabel(17), "أحياناً");
        eq("freq 2", Core.freqLabel(2), "نادر");
        eq("freq unknown", Core.freqLabel(-1), "النسبة مش محددة في المصدر");

        // --- ترتيب الأسماء المعروضة: العربي الأول، وبعدين الإنجليزي، وكل واحد أبجدي
        eq("sort arabic before latin", Core.compareNames("إنفلونزا", "Zika") < 0, true);
        eq("sort latin after arabic", Core.compareNames("Abnormal hair", "زكام") > 0, true);
        eq("sort hamza as alef", Core.compareNames("ألم", "برد") < 0, true);
        eq("sort arabic pair", Core.compareNames("برد", "سخونية") < 0, true);
        eq("sort latin pair", Core.compareNames("Abnormal hair", "Methylcrotonyl-CoA") < 0, true);
        eq("sort same", Core.compareNames("كحة", "كحة") == 0, true);
        eq("sort case insensitive", Core.compareNames("abnormal", "Abnormal") == 0, true);
        eq("isArabic arabic", Core.isArabic("كحة"), true);
        eq("isArabic latin", Core.isArabic("Fever"), false);

        System.out.println("\n" + pass + " passed, " + fail + " failed");
        if (fail > 0) System.exit(1);
    }
}
