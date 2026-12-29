package dev.noir.launcher;
import java.util.*;
/** java -ea dev.noir.launcher.W : bulbs, levels, windows. */
public class W {
    static CarWatch w; static long t = 1000, wall = 1_700_000_000_000L;
    static Set<String> s(String... k) { return new HashSet<>(Arrays.asList(k)); }
    static String run(int sec, long again, String... k) { String r = ""; for (int i = 0; i < sec; i++) { t += 1000; wall += 1000; w.faults(s(k), t); CarWatch.Say x = w.due(t, wall, again); if (x != null) r += "[" + x.title + " | " + x.words + (x.serious ? " !" : "") + "]"; } return r; }
    static CarWatch.Say key(boolean on, boolean... p) { boolean[] q = new boolean[4]; System.arraycopy(p, 0, q, 0, p.length); return w.glass(q, on, true); }
    static void eq(String a, String b) { if (!a.equals(b)) throw new AssertionError("\n attendu " + a + "\n obtenu  " + b); System.out.println("ok " + b); }
    static final long DAY = CarWatch.AGAIN[2];
    public static void main(String[] a) {
        w = new CarWatch(); eq("", run(30, DAY, "bsl")); key(true); eq("", w.line());
        eq("[Ampoule à vérifier | Stop gauche]", run(30, DAY, "bsl")); eq("Ampoule à vérifier : stop gauche", w.line()); eq("", run(60, DAY, "bsl"));
        key(false); key(true); eq("", run(30, DAY, "bsl")); key(false); wall += DAY; key(true); eq("[Ampoule à vérifier | Stop gauche]", run(30, DAY, "bsl"));
        key(false); key(true); eq("[Ampoule à vérifier | Stop gauche]", run(30, 0, "bsl")); key(false); key(true); eq("", run(30, -1, "bsl", "pads")); eq("[Liquide de frein bas | À vérifier avant de rouler !]", run(30, -1, "bsl", "bfluid"));
        w = new CarWatch(); key(true); for (int i = 0; i < 20; i++) eq2(run(3, DAY, "washlow") + run(1, DAY)); System.out.println("ok le niveau qui bouge ne dit rien");
        eq("[2 ampoules à vérifier | Stop gauche, stop droit]", order(run(20, DAY, "bsl", "bsr")));
        w = new CarWatch(); key(true); String r = run(40, DAY, "bsl", "bsr", "bs3", "brl", "brr", "pads"); System.out.println(r); assert r.contains("6 points à vérifier") && r.contains("et 3 autres");
        CarWatch q = new CarWatch(); q.load(w.save()); assert q.said.equals(w.said) && q.said.size() == 6;
        w = new CarWatch(); assert key(false, true) == null; assert key(true, true) == null; CarWatch.Say x = key(false, true); eq("Vitre ouverte / Avant gauche", x.title + " / " + x.words); assert key(false, true) == null;
        key(true); assert key(false) == null; key(true, false, true, false, true); x = key(false, false, true, false, true); eq("2 vitres ouvertes / Avant droite, arrière droite", x.title + " / " + x.words);
        key(true, false, false, true); t += 1000; assert w.rain(true, t) == null; x = w.rain(true, t + 6000); eq("Il pleut, une vitre ouverte / Arrière gauche", x.title + " / " + x.words); assert w.rain(true, t + 20000) == null; assert w.rain(false, t + 30000) == null; assert w.rain(true, t + 40000) == null && w.rain(true, t + 50000) == null;
        w.rain(false, t + 60000); w.rain(false, t + 700000); w.rain(true, t + 701000); assert w.rain(true, t + 707000) != null;
        System.out.println("W ok");
    }
    static void eq2(String r) { assert r.isEmpty() : r; }
    static String order(String r) { return r.replace("Stop droit, stop gauche", "Stop gauche, stop droit"); }
}
