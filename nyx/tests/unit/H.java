package dev.noir.launcher;
public class H {
    static void ok(String n, boolean b) { if (!b) throw new AssertionError(n); System.out.println("ok " + n); }
    public static void main(String[] z) {
        ok("first ignition never heard off", !Boot.longEnough(100_000, 0));
        ok("cranking is not a start", !Boot.longEnough(100_000, 90_000));
        ok("a stop is", Boot.longEnough(100_000, 60_000));
        ok("ignition off heard: its answer", Boot.resume(true, true, 0, 0) && !Boot.resume(true, false, 100, 100));
        ok("power cut while playing", Boot.resume(false, false, 500_000, 495_000));
        ok("paused long before the cut", !Boot.resume(false, false, 500_000, 100_000));
        ok("never played", !Boot.resume(false, false, 10_000, 0));
        Boot.SpeedWarn w = new Boot.SpeedWarn();
        ok("off", !w.check(0, 200, 0, 0));
        ok("at the limit", !w.check(0, 110, 110, 0));
        ok("above", w.check(1000, 111, 110, 0));
        ok("once", !w.check(60_000, 130, 110, 0));
        ok("slack", !w.check(61_000, 108, 110, 0) && !w.check(62_000, 112, 110, 0));
        ok("again after slowing", !w.check(63_000, 107, 110, 0) && w.check(64_000, 112, 110, 0));
        ok("repeat", !w.check(70_000, 120, 110, 10_000) && w.check(74_000, 120, 110, 10_000));
        ok("unknown speed", !w.check(90_000, -1, 110, 10_000));
        ok("points", Boot.point(0).equals("N") && Boot.point(359).equals("N") && Boot.point(44).equals("NE") && Boot.point(270).equals("O") && Boot.point(-45).equals("NO"));
    }
}
