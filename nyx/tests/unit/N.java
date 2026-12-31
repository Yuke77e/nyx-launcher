package dev.noir.launcher;
import java.util.*;
/** java -ea dev.noir.launcher.N : cold engine, fill-ups, engine starts. */
public class N {
    static void eq(Object a, Object b) { if (!a.equals(b)) throw new AssertionError("\n attendu " + a + "\n obtenu  " + b); System.out.println("ok " + b); }
    static long t = 1000;
    static int drive(Refuel r, int sec, int pct, int noise) { int best = 0; for (int i = 0; i < sec; i++) { t += 1000; best = Math.max(best, r.feed(pct + (noise == 0 ? 0 : i % (2 * noise + 1) - noise), 50, t, t)); } return best; }
    static void still(Refuel r, int sec, int pct) { for (int i = 0; i < sec; i++) { t += 1000; r.feed(pct, 0, t, t); } }
    static android.content.SharedPreferences prefs() { return (android.content.SharedPreferences) java.lang.reflect.Proxy.newProxyInstance(N.class.getClassLoader(), new Class[] { android.content.SharedPreferences.class }, new java.lang.reflect.InvocationHandler() { public Object invoke(Object o, java.lang.reflect.Method m, Object[] a) { return a[1]; } }); }
    /** side 0 none, 1 left, 2 right, 3 both */
    static String go(Forgot f, int sec, int v, boolean brake, int side, int after) { String r = ""; for (int i = 1; i <= sec; i++) { t += 1000; int x = f.check(v, brake, (side & 1) > 0 && i % 4 != 0, (side & 2) > 0 && i % 4 != 0, t, true, after); if (x > 0) r += i + ":" + x + " "; } return r; }
    public static void main(String[] a) {
        Cold c = new Cold(); String s = "";
        for (int w : new int[] { -10, 20, 30, 40, 60, 79 }) s += (int) c.limit(w, 0, 2500, 4200) + " ";
        eq("2500 2500 2800 3100 3600 3885 ", s);
        eq(3900f, c.limit(80, 10_000, 2500, 4200)); eq(3900f, c.limit(85, 189_000, 2500, 4200)); eq(0f, c.limit(85, 190_000, 2500, 4200));
        eq(0f, c.limit(72, 200_000, 2500, 4200)); eq(3375f, c.limit(59, 0, 2500, 4200) - 200f); eq(4000f, c.limit(79, 0, 3000, 4200));
        eq(0f, c.limit(20, 0, 0, 4200)); eq(0f, c.limit(Integer.MIN_VALUE, 0, 2500, 4200));
        c = new Cold(); eq(0f, c.limit(88, 0, 2500, 4200)); eq(0f, c.limit(70, 0, 2500, 4200));
        c = new Cold(); assert !c.over(3000, 2500, 0) && !c.over(3000, 2500, 1900) && c.over(3000, 2500, 2100) && !c.over(3000, 2500, 9000) && !c.over(2000, 2500, 70_000) && !c.over(3000, 2500, 71_000) && c.over(3000, 2500, 73_100) && !c.over(4000, 0, 200_000);

        Refuel r = new Refuel(); eq(0, drive(r, 300, 20, 3)); eq(20, r.ref); r.stop(); int up = drive(r, 120, 72, 3); eq(52, up); eq(0, drive(r, 600, 71, 3));
        r.stop(); eq(0, drive(r, 120, 75, 2)); eq(0, drive(r, 120, 90, 0)); r.stop(); eq(0, drive(r, 120, 60, 0)); still(r, 60, 75); eq(0, drive(r, 120, 75, 0)); still(r, 120, 75); eq(10, drive(r, 120, 85, 0));
        Refuel q = new Refuel(); q.ref = 30; q.refAt = 5; eq(40, drive(q, 90, 70, 0)); eq(0, new Refuel().feed(-1, 50, 0, 0));

        Starts z = new Starts(); String l = "C:id=1700000000,avant=12.5,min=10.8,sec=1.0,eau=66";
        assert z.add(l, 7) && !z.add(l, 8) && !z.add("C:id=x", 9) && !z.add("C:", 9) && !z.weak(11f); eq(10.8f, z.last().low); eq(66, z.last().water);
        assert z.add("C:id=2,avant=12.1,min=9.2,sec=1.4", 9) && !z.weak(9.5f) && z.add("C:id=3,avant=12.0,min=9.1,sec=1.6,eau=-4", 10) && z.weak(9.5f) && !z.weak(0) && !z.weak(9f);
        Starts y = new Starts(); y.load(z.save()); eq(z.save(), y.save()); eq(3, y.all.size()); y.load(""); eq(0, y.all.size()); y.load("junk|1;2"); eq(0, y.all.size());
        for (int i = 0; i < 400; i++) y.add("C:id=" + (i + 1) + ",avant=12,min=10,sec=1", i); eq(300, y.all.size());
        eq("", go(new Forgot(), 24, 130, false, 1, 300)); eq("30:2 ", go(new Forgot(), 60, 50, false, 1, 400)); eq("35:2 ", go(new Forgot(), 120, 54, false, 1, 500)); eq("26:3 ", go(new Forgot(), 60, 130, false, 2, 500)); eq("", go(new Forgot(), 200, 54, false, 3, 500)); eq("", go(new Forgot(), 200, 54, false, 1, 0));
        eq("", go(new Forgot(), 90, 0, true, 1, 300)); eq("", go(new Forgot(), 90, 8, true, 0, 500)); eq("3:1 33:1 63:1 ", go(new Forgot(), 80, 30, true, 0, 500));
        Forgot f = new Forgot(); String z2 = ""; for (int i = 0; i < 20; i++) z2 += go(f, 20, 50, false, 1, 300) + go(f, 5, 50, false, 0, 300); eq("", z2);
        eq("3l", Wheel.key("B:08=2")); eq("6s", Wheel.key("B:40=1")); assert Wheel.key("B:0C=1") == null && Wheel.key("B:00=1") == null && Wheel.key("B:08=3") == null;
        Map<String, String> k = Wheel.load("3l=cam;6s=cp:accept;9s=x;junk"); eq("3l=cam;6s=cp:accept", Wheel.save(k)); eq("Long : gauche, en bas ▼", Wheel.name("3l")); eq(0, Wheel.load("").size());
        DashMarks g = new DashMarks(prefs()); for (int i = 0; i < 3; i++) assert Math.abs(g.distance(g.y[i]) - g.d[i]) < .1 : g.distance(g.y[i]);
        eq(0f, g.bend(.65f, 0, true, 1)); assert g.bend(.65f, 180, true, 1) < 0 && g.bend(.65f, 180, false, 1) > 0 && g.bend(.65f, -180, true, 1) > 0;
        String b = ""; for (float at : new float[] { .8f, .65f, .51f }) for (int w : new int[] { 90, 360, 540 }) b += String.format(Locale.US, "%.2f m ", g.bend(at, w, false, 1) / g.half(at) * DashMarks.HALF); System.out.println("ecart a 2, 3 et 5 m pour 90, 360, 540 deg : " + b);
        System.out.println("N ok");
    }
}
