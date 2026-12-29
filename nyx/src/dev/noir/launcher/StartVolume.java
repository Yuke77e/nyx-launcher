package dev.noir.launcher;

import android.content.SharedPreferences;

/**
 * The volume when the unit starts. The unit forgets the media volume when its power is cut and takes
 * persist.sys.main_volume instead (12 out of 32 from the factory), long before any launcher runs; coming out of
 * sleep it also lowers the volume to that value. So the last volume is kept there while driving.
 */
final class StartVolume {
    static final String NOW = "sys.media.vol", START = "persist.sys.main_volume", ACC = "sys.qf.is.acc.on";
    static final int UNIT = 0, LAST = 1, FIXED = 2, TOP = 32;
    static final int[] MAX = { 0, 8, 12, 16, 20 };

    static SharedPreferences prefs;
    /** the unit did not take the last value written */
    static volatile boolean refused;
    private static int seen = -1, failed = -1;

    static int mode(SharedPreferences p) { return p.getInt("startVol", LAST); }
    static int fixed(SharedPreferences p) { return p.getInt("startVolAt", 6); }

    /** What the unit should start with, -1 to leave it as it is. 0 becomes 1: silence would look like a fault. */
    static int wanted(int mode, int now, int fixed, int max, boolean accOn) {
        int v = mode == FIXED ? fixed : mode == LAST && accOn && now >= 0 && now <= TOP ? now : -1;
        if (v < 0) return -1;
        if (mode == LAST && max > 0) v = Math.min(v, max);
        return Math.max(1, Math.min(TOP, v));
    }

    private static int number(String s) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return -1; }
    }

    /** Every two seconds, off the main thread. */
    static synchronized void check() {
        SharedPreferences p = prefs;
        if (p == null) return;
        int now = number(Backcar.get(NOW)), start = number(Backcar.get(START)), mode = mode(p);
        boolean settled = now == seen;                    // not while the knob is still turning
        seen = now;
        int v;
        if (mode == UNIT) {
            v = p.getInt("startVolWas", -1);              // back to what the unit had
            if (v < 0) return;
            if (v == start) { p.edit().remove("startVolWas").apply(); return; }
        } else {
            v = settled || mode == FIXED ? wanted(mode, now, fixed(p), p.getInt("startVolMax", 0), !"false".equals(Backcar.get(ACC))) : -1;
            if (v < 0 || v == start) return;
            if (!p.contains("startVolWas") && start >= 0) p.edit().putInt("startVolWas", start).apply();
        }
        if (v == failed) return;                          // refused once: no use asking again and again
        try { Runtime.getRuntime().exec(new String[] { "setprop", START, String.valueOf(v) }).waitFor(); } catch (Exception ignored) {}
        refused = number(Backcar.get(START)) != v;
        failed = refused ? v : -1;
    }

    static void settings(final MainActivity m) {
        final SharedPreferences p = m.prefs;
        final int mode = mode(p);
        m.choiceRow("Volume au démarrage", new String[] { "Celui du poste", "Comme avant", "Fixe" }, mode, new MainActivity.Choice() {
            @Override public void choose(int w) { p.edit().putInt("startVol", w).apply(); m.fillSettings(); } });
        if (mode == LAST) {
            String[] n = new String[MAX.length];
            int sel = -1;
            for (int i = 0; i < n.length; i++) { n[i] = MAX[i] == 0 ? "Non" : "" + MAX[i]; if (MAX[i] == p.getInt("startVolMax", 0)) sel = i; }
            m.choiceRow("Le limiter à", n, sel, new MainActivity.Choice() {
                @Override public void choose(int w) { p.edit().putInt("startVolMax", MAX[w]).apply(); m.fillSettings(); } });
        }
        if (mode == FIXED) m.choiceRow("Volume fixe : " + fixed(p) + " sur " + TOP, new String[] { "−", "+" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) {
                p.edit().putInt("startVolAt", Math.max(1, Math.min(TOP, fixed(p) + (w == 0 ? -1 : 1)))).apply(); m.fillSettings(); } });
        if (refused) m.choiceRow("Le poste refuse ce réglage", new String[0], -1, null);
    }
}
