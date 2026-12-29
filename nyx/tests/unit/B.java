package dev.noir.launcher;
import java.util.*;
/** Burn against the figures published for the car (NEDC: 9.6 / 5.9 / 7.2 L/100). */
public class B {
    static final float[] G = { 3.932f, 2.408f, 1.486f, 1.0f, 0.830f };
    // {km/h at the end, seconds}
    static final double[][] CITY = {{0,11},{15,4},{15,8},{0,5},{0,21},{32,12},{32,24},{0,11},{0,21},{50,26},{50,12},{35,8},{35,13},{0,12},{0,7}};
    static final double[][] ROAD = {{0,20},{70,41},{70,50},{50,8},{50,69},{70,13},{70,50},{100,35},{100,30},{120,20},{120,10},{0,34},{0,20}};
    static double t, L, km; static int water;
    static Burn b;
    /** read as the unit does: whole km/h, every 0.7 to 1.6 s */
    static void run(double[][] c, Random r, boolean rpm) {
        double v = 0, next = 0, clock = 0, seen = 0, at = 0;
        for (double[] s : c) { double v0 = v; for (double x = 0; x < s[1]; x += 0.1) { v = v0 + (s[0] - v0) * x / s[1]; clock += 0.1; t += 0.1;
            if (clock >= next) { double now = Math.round(v), dt = clock - at; double e = rpm ? Math.max(780, Burn.guess(now, 22.2f, G)) : Burn.guess(now, 22.2f, G);
                L += b.feed(seen, now, dt, e, water); km += (seen + now) / 7200 * dt; seen = now; at = clock; next = clock + 0.7 + r.nextDouble() * 0.9; if (water >= 0) water = (int) Math.min(85, 23 + t / 10); } } v = s[0]; }
    }
    static double l100() { return L * 100 / km; }
    static void zero(int w) { t = L = km = 0; water = w; b = new Burn(); }
    static void near(String n, double a, double min, double max) { System.out.printf("%s %.2f%n", n, a); if (a < min || a > max) throw new AssertionError(n); }
    public static void main(String[] z) {
        Random r = new Random(4);
        zero(23); for (int i = 0; i < 4; i++) run(CITY, r, true); near("town, cold start (9.6)", l100(), 8.6, 10.6);
        double l = L, k = km; L = km = 0; run(ROAD, r, true); near("road (5.9)", l100(), 5.3, 6.5); L += l; km += k; near("both (7.2)", l100(), 6.5, 7.9);
        for (int v : new int[] { 50, 70, 90, 110, 130 }) { zero(85); run(new double[][] {{v,1},{v,900}}, r, true); near("steady " + v, l100(), 3, 8); }
        // 114 km of open road with some towns
        for (boolean e : new boolean[] { true, false }) { zero(85); for (int i = 0; km < 114; i++) { run(new double[][] {{80,18},{80,150},{90,8},{88,120},{50,12},{50,60},{90,20},{90,200},{110,15},{112,180},{60,15},{60,40},{0,10},{0,15}}, r, e); } near("114 km" + (e ? "" : ", engine speed not heard"), l100(), 4.5, 6.5); }
        near("idle L/h", Burn.idle(780, 85), 0.45, 0.8); near("stopped", Burn.idle(0, 85), 0, 0);
        zero(85); run(new double[][] {{0,600}}, r, false); near("parked, GPS only", L, 0, 0);
        // rounding of the speed must not cost litres
        zero(85); b = new Burn(); double a = 0; for (int i = 0; i < 3000; i++) { int p = 90 + (i & 1); a += b.feed(p, 90 + (i + 1 & 1), 1, 1660, 85); } double q = 0; b = new Burn(); for (int i = 0; i < 3000; i++) q += b.feed(90.5, 90.5, 1, 1660, 85); near("jitter", a / q, 0.98, 1.02);
    }
}
