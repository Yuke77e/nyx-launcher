package dev.noir.launcher;
public class I {
    static void ok(String n, boolean b) { if (!b) throw new AssertionError(n); System.out.println("ok " + n); }
    static boolean sound(String screen) {
        boolean[][] used = new boolean[7][4];
        for (String l : screen.split("\n")) {
            String[] p = l.split("\\|", -1);
            if (p.length != 6) return false;
            int x = Integer.parseInt(p[1]), y = Integer.parseInt(p[2]), w = Integer.parseInt(p[3]), h = Integer.parseInt(p[4]);
            if (x < 0 || y < 0 || w < 1 || h < 1 || x + w > 7 || y + h > 4) return false;
            for (int i = x; i < x + w; i++) for (int j = y; j < y + h; j++) { if (used[i][j]) return false; used[i][j] = true; }
        }
        return true;
    }
    public static void main(String[] z) {
        for (int i = 0; i < NightSpec.PRESETS.length; i++) ok("preset " + i + " fits without overlap", sound(NightSpec.preset(i)));
        for (String v : new String[] { "clock", "speed,clock", "speed,clock,water", "speed,rpm,water,fuel" }) {
            ok("old screen " + v, sound(NightSpec.fromValues(v, true)) && NightSpec.fromValues(v, false).split("\n").length == v.split(",").length);
        }
        String a = NightSpec.set(NightSpec.set("", "c", "2"), "g", "1");
        ok("options", NightSpec.num(a, "c", -1) == 2 && NightSpec.num(a, "g", 0) == 1 && NightSpec.num(a, "w", 7) == 7);
        ok("replaced, not doubled", NightSpec.num(NightSpec.set(a, "c", "-1"), "c", 0) == -1 && NightSpec.set(a, "c", "3").indexOf("c=") == NightSpec.set(a, "c", "3").lastIndexOf("c="));
        ok("text kept on one line", NightSpec.get(NightSpec.set("", "x", "a;b|c\nd"), "x", "").equals("a,b/c d"));
    }
}
