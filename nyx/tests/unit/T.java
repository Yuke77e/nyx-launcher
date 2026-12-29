package dev.noir.launcher;
/** java -ea: the position after a cut, a restart, a seek, "previous". */
public class T {
    static void eq(String n, long got, long want) { if (Math.abs(got - want) > 50) throw new AssertionError(n + " " + got + " != " + want); System.out.println("ok " + n + " " + got); }
    static Track playing() { Track t = new Track(); t.update("a", true, 0, 1, 1, 0, 1000); eq("plays", t.update("a", true, 0, 1, 1, -1, 101_000), 100_000); return t; }
    public static void main(String[] z) {
        Track t = playing(); t.cut(101_000); eq("cut, count from 0", t.update("a", true, 0, 2, 1, 0, 103_000), 102_000); eq("goes on", t.update("a", true, 0, 2, 1, -1, 113_000), 112_000);
        eq("pause keeps it", t.update("a", false, 10_000, 3, 1, 0, 113_000), 112_000); eq("play keeps it", t.update("a", true, 10_000, 4, 1, 0, 120_000), 112_000);
        eq("true position arrives", t.update("a", true, 140_000, 5, 1, 0, 121_000), 140_000);
        t = playing(); eq("previous button", t.update("a", true, 0, 2, 1, 0, 103_000), 0);
        t = playing(); t.gone(101_000); eq("session back", t.update("a", true, 0, 2, 1, 0, 110_000), 100_000); eq("previous after it", t.update("a", true, 0, 3, 1, 0, 180_000), 0);
        t = playing(); t.gone(101_000); eq("another track", t.update("b", true, 0, 2, 1, 0, 110_000), 0);
        t = playing(); t.gone(101_000); eq("true position at once", t.update("a", true, 104_000, 2, 1, 0, 110_000), 104_000);
        t = playing(); t.update("a", false, 100_000, 2, 1, 0, 101_000); eq("paused then 0", t.update("a", true, 0, 3, 1, 0, 103_000), 100_000);
        t = playing(); t.update("a", false, 0, 2, 1, 0, 101_000); eq("back to 0 while paused", t.update("a", true, 0, 3, 1, 0, 103_000), 0);
        t = new Track(); t.restore("a", 90_000, 5000); eq("launcher restarted", t.update("a", true, 1000, 1, 1, 0, 6000), 90_000);
        t = new Track(); t.restore("a", 90_000, 5000); eq("restarted, player right", t.update("a", true, 95_000, 1, 1, 0, 6000), 95_000);
        t = playing(); t.cut(101_000); t.update("a", true, 0, 2, 1, 0, 102_000); eq("late 'previous'", t.update("a", true, 0, 3, 1, 0, 200_000), 0);
        t = playing(); t.update("a", true, 0, 2, 1, 0, 101_000); t.cut(104_000); eq("cut heard late", t.shown(104_000), 103_000);
        t = playing(); eq("next title, old position", t.update("b\nx", true, 0, 1, 1, 0, 101_000), 0); eq("it counts", t.update("b\nx", true, 0, 1, 1, -1, 111_000), 10_000);
        eq("paused there", t.update("b\nx", false, 0, 1, 1, -1, 121_000), 20_000); eq("stays", t.shown(150_000), 20_000);
        eq("its position arrives", t.update("b\nx", true, 45_000, 9, 1, 0, 150_000), 45_000);
        // LIVI goes on with the old count after the title has changed: dated anew, ticking, or standing still
        t = playing(); eq("next title, old count dated anew", t.update("b\nx", true, 100_000, 7, 1, 0, 101_000), 0);
        for (int i = 1; i <= 30; i++) eq("old count ticks " + i, t.update("b\nx", true, 100_000 + i * 1000, 7 + i, 1, 0, 101_000 + i * 1000), i * 1000);
        eq("the true one at last", t.update("b\nx", true, 33_000, 99, 1, 0, 133_000), 33_000); eq("followed", t.update("b\nx", true, 34_000, 100, 1, 0, 134_000), 34_000);
        t = playing(); t.update("b\nx", true, 100_000, 7, 1, 0, 101_000);
        for (int i = 1; i <= 30; i++) eq("old count stands still " + i, t.update("b\nx", true, 100_000, 7 + i, 1, 0, 101_000 + i * 1000), i * 1000);
        eq("paused", t.update("b\nx", false, 100_000, 50, 1, -1, 141_000), 40_000); eq("still paused", t.update("b\nx", false, 100_000, 51, 1, -1, 161_000), 40_000);
        eq("again", t.update("b\nx", true, 100_000, 52, 1, 0, 161_000), 40_000); eq("goes on", t.shown(166_000), 45_000);
        t = playing(); t.update("b\nx", true, 100_000, 7, 1, 0, 101_000); eq("third title, old count", t.update("c\nx", true, 105_000, 8, 1, 0, 106_000), 0); eq("third counts", t.shown(116_000), 10_000);
        t = playing(); eq("right at once", t.update("b\nx", true, 400, 7, 1, 0, 101_000), 400); eq("right later", t.update("b\nx", true, 5400, 8, 1, 0, 106_000), 5400);
        t = playing(); eq("begins in the middle", t.update("b\nx", true, 60_000, 7, 1, 0, 101_000), 60_000);
        t = playing(); eq("artist filled in late", t.update("a\nname", true, 0, 1, 1, -1, 101_000), 100_000);
        t = playing(); eq("seek back", t.update("a", true, 50_000, 2, 1, 0, 102_000), 50_000);
    }
}
