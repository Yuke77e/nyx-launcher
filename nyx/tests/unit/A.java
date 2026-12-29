package dev.noir.launcher;
public class A {
    static void eq(String n, int a, int b) { if (a != b) throw new AssertionError(n + " " + a + " != " + b); System.out.println("ok " + n); }
    public static void main(String[] z) {
        Alerts a = new Alerts(); int U = Integer.MIN_VALUE; double N = Double.NaN;
        eq("warm", a.check(0, 90, 14, 1, N), 0); eq("hot", a.check(1000, 106, 14, 1, N), Alerts.HOT); eq("once", a.check(2000, 107, 14, 1, N), 0);
        eq("near", a.check(3000, 102, 14, 1, N), 0); eq("not again", a.check(4000, 106, 14, 1, N), 0); a.check(5000, 90, 14, 1, N); eq("again", a.check(6000, 106, 14, 1, N), Alerts.HOT);
        eq("crank", a.check(10_000, U, 10.5f, 1, N), 0); eq("back", a.check(15_000, U, 14f, 1, N), 0);
        a.check(20_000, U, 12.4f, 1, N); eq("short", a.check(30_000, U, 12.4f, 1, N), 0); eq("charge", a.check(41_000, U, 12.4f, 1, N), Alerts.CHARGE); eq("once", a.check(70_000, U, 12.4f, 1, N), 0);
        a.check(80_000, U, 11.5f, 0, N); eq("battery", a.check(101_000, U, 11.5f, 0, N), Alerts.BATTERY);
        a.check(110_000, U, 11.5f, -1, N); eq("unknown engine", a.check(140_000, U, 11.5f, -1, N), 0);
        eq("frost", a.check(150_000, U, 14, 1, 2), Alerts.FROST); eq("once", a.check(151_000, U, 14, 1, 1), 0); a.reset(); eq("new trip", a.check(152_000, U, 14, 1, 1), Alerts.FROST);
        a.hotFrom = 0; a.frostFrom = -100; a.reset(); eq("off", a.check(160_000, 130, 14, 1, -10), 0);
    }
}
