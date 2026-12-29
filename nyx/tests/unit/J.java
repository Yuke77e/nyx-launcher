package dev.noir.launcher;
public class J {
    static void ok(String n, boolean b) { if (!b) throw new AssertionError(n); System.out.println("ok " + n); }
    public static void main(String[] z) {
        ok("turns", NavLogic.angle(1) == -90 && NavLogic.angle(2) == 90 && NavLogic.angle(49) == -45 && NavLogic.angle(3) == 0);
        ok("shapes", NavLogic.shape(30) == NavLogic.ROUNDABOUT && NavLogic.exit(30) == 3 && NavLogic.exit(46) == 19 && NavLogic.exit(6) == 0
                && NavLogic.shape(12) == NavLogic.ARRIVE && NavLogic.shape(2) == NavLogic.TURN);
        NavLogic.Warn w = new NavLogic.Warn();
        ok("far", !w.check(true, 2, "A", 900, 300));
        ok("near", w.check(true, 2, "A", 300, 300));
        ok("once", !w.check(true, 2, "A", 100, 300));
        ok("next maneuver", w.check(true, 1, "B", 200, 300));
        ok("straight says nothing", !w.check(true, 3, "C", 50, 300));
        ok("off", !w.check(true, 2, "D", 50, 0) && !w.check(false, 2, "D", 50, 300));
        ok("again on a new route", w.check(true, 1, "B", 200, 300));
        ok("iso", NavLogic.iso("1970-01-01T00:01:00Z") == 60_000 && NavLogic.iso("1970-01-01T01:00:00.500+01:00") == 0 && NavLogic.iso("nope") == -1);
        ok("metres", NavLogic.metres(47).equals("45 m") && NavLogic.metres(354).equals("350 m") && NavLogic.metres(1240).equals("1,2 km") && NavLogic.metres(-1).equals(""));
    }
}
