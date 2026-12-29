package dev.noir.launcher;
/** java -ea: stopwatches on a steady acceleration of known duration. */
public class C {
    static String got = "";
    static void eq(String n, double a, double b, double tol) { if (Math.abs(a - b) > tol) throw new AssertionError(n + " " + a + " != " + b); System.out.println("ok " + n + " " + a); }
    static float[] out = new float[2];
    static Chrono make() { Chrono c = new Chrono(); out[0] = out[1] = -1; c.sink = new Chrono.Sink() { public void onResult(int w, float s, float m) { out[w] = s; } }; return c; }
    /** stands still until t=5 s, then 10 km/h per second */
    static void ramp(Chrono c, int step, int top) { for (int t = 0; t <= 5000 + top * 100; t += step) c.feed((int) Math.max(0, (t - 5000) / 100.0), 1_000_000 + t); }
    public static void main(String[] z) {
        Chrono c = make(); ramp(c, 200, 140); eq("0-100 fine", out[0], 10, 0.15); eq("80-120 fine", out[1], 4, 0.1);
        c = make(); ramp(c, 1000, 140); eq("0-100 gps", out[0], 10, 0.6); eq("80-120 gps", out[1], 4, 0.2);
        c = make(); ramp(c, 330, 90); eq("not reached", out[0], -1, 0); eq("still running", c.running(0) ? 1 : 0, 1, 0);
        c = make(); for (int t = 0; t < 20_000; t += 200) c.feed(t < 5000 ? 0 : t < 9000 ? (t - 5000) / 100 : 20, t + 1000); eq("lifted off", c.running(0) ? 1 : 0, 0, 0);
        c = make(); c.feed(0, 1000); c.feed(5, 1200); c.feed(60, 9000); eq("gap aborts", c.running(0) ? 1 : 0, 0, 0);
        c = make(); c.set(0, 0, 50); c.set(1, 60, 90); ramp(c, 250, 100); eq("0-50", out[0], 5, 0.15); eq("60-90", out[1], 3, 0.1);
        c = make(); for (int t = 0; t < 10_000; t += 200) c.feed(100 + t / 400, t + 1000); eq("already above 80", out[1], -1, 0);
    }
}
