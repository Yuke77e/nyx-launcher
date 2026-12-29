package dev.noir.launcher;

import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** What Noir does by itself when the car is switched on: open apps, then put the music back. */
final class Startup {
    static final int[] DELAYS = { 0, 5, 10, 20 };
    static final int MAX_APPS = 3;
    private static final long GAP_MS = 4000;
    /** once per process: the activity being recreated is not a start of the car */
    private static boolean booted;
    private static boolean resumeWanted;

    final MainActivity m;
    private final List<Runnable> pending = new ArrayList<>();
    private long ranAt = -60_000;
    private boolean counting;

    Startup(MainActivity m) { this.m = m; }

    private SharedPreferences track() { return m.getSharedPreferences("track", 0); }

    /** From the 5 s music timer: what a later start needs to know. */
    void note(boolean playing) {
        long now = System.currentTimeMillis();
        SharedPreferences.Editor e = track().edit().putLong("aliveAt", now);
        if (playing) e.putLong("playedAt", now);
        e.apply();
    }

    /** Read what was noted before the car was switched off, before the timer overwrites it. */
    private void recall() {
        SharedPreferences p = track();
        resumeWanted = Boot.resume(p.getBoolean("offSeen", false), p.getBoolean("resume", false), p.getLong("aliveAt", 0), p.getLong("playedAt", 0));
        p.edit().remove("offSeen").remove("resume").apply();
    }

    /** The unit has just booted (power was cut completely). */
    void created() {
        if (booted) return;
        booted = true;
        recall();
        if (SystemClock.elapsedRealtime() < 180_000 && on()) run();
    }

    void ignitionOff() {
        cancel();
        long now = System.currentTimeMillis();
        SharedPreferences p = track();
        p.edit().putBoolean("offSeen", true).putBoolean("resume", m.playing() || now - p.getLong("playedAt", 0) < 30_000).apply();
    }

    void ignitionOn(long offAt) {
        if (!Boot.longEnough(System.currentTimeMillis(), offAt)) return;
        recall();
        if (on()) run();
    }

    boolean on() { return m.prefs.getBoolean("startOn", false); }

    List<String> apps() {
        List<String> l = new ArrayList<>();
        for (String k : m.prefs.getString("startApps", "").split("\n")) if (!k.isEmpty()) l.add(k);
        return l;
    }

    private void later(Runnable r, long ms) { pending.add(r); m.ui.postDelayed(r, ms); }

    /** A touch during the countdown stops everything. */
    void touched() {
        if (!counting) return;
        cancel();
        m.toast("Démarrage automatique annulé");
    }

    void cancel() {
        for (Runnable r : pending) m.ui.removeCallbacks(r);
        pending.clear();
        counting = false;
    }

    /** The "Essayer" button: the sequence as if the car had just been switched on with music playing. */
    void test() { resumeWanted = true; ranAt = -60_000; run(); }

    private void run() {
        long now = SystemClock.elapsedRealtime();
        if (now - ranAt < 30_000) return;
        ranAt = now;
        cancel();
        final List<String> list = apps();
        long delay = m.prefs.getInt("startDelay", 5) * 1000L;
        if (delay > 0 && !list.isEmpty()) {
            counting = true;
            m.toast("Démarrage dans " + delay / 1000 + " s");
        }
        long at = delay;
        for (final String key : list) {
            later(new Runnable() { @Override public void run() { counting = false; open(key); } }, at);
            at += GAP_MS;
        }
        if (!list.isEmpty() && m.prefs.getInt("startAfter", 0) == 1)
            later(new Runnable() { @Override public void run() { home(); } }, at);
        if (m.prefs.getBoolean("startMusic", true) && resumeWanted) later(music(10), at + 1000);
    }

    private Runnable music(final int tries) {
        return new Runnable() {
            @Override public void run() {
                if (m.playing()) return;
                if (m.controller == null) m.bindMedia();
                if (m.controller != null) m.controller.getTransportControls().play();
                if (tries > 1) later(music(tries - 1), 3000);
            }
        };
    }

    private void open(String key) {
        ComponentName cn = ComponentName.unflattenFromString(key);
        if (cn == null) return;
        try {
            m.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(cn)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
        } catch (Exception e) { m.toast("Appli introuvable au démarrage"); }
    }

    private void home() {
        try { m.startActivity(new Intent(m, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (Exception ignored) {}
    }

    // ---- "display over other apps": lets Android open apps while Noir is not on screen

    boolean mayOpenFromBehind() {
        if (Build.VERSION.SDK_INT < 29) return true;
        try { return (Boolean) Class.forName("android.provider.Settings").getMethod("canDrawOverlays", android.content.Context.class).invoke(null, m); }
        catch (Exception e) { return false; }
    }

    void askOverlay() {
        try { m.startActivity(new Intent("android.settings.action.MANAGE_OVERLAY_PERMISSION", Uri.parse("package:" + m.getPackageName()))); }
        catch (Exception e) { m.toast("Ce poste n'a pas cet écran d'autorisation"); }
    }

    // ---- settings

    private String label(String key) {
        for (MainActivity.App a : m.apps) if (a.key().equals(key)) return a.label;
        return "Appli absente";
    }

    void settings() {
        m.section("Au démarrage de la voiture");
        StartVolume.settings(m);
        m.choiceRow("Démarrage automatique", new String[] { "Non", "Oui" }, on() ? 1 : 0, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putBoolean("startOn", w == 1).apply(); m.fillSettings(); } });
        if (!on()) return;
        final List<String> list = apps();
        String[] names = new String[list.size() + (list.size() < MAX_APPS ? 1 : 0)];
        for (int i = 0; i < list.size(); i++) names[i] = (i + 1) + ". " + label(list.get(i)) + "  ✕";
        if (list.size() < MAX_APPS) names[list.size()] = "+ Ajouter";
        m.choiceRow("Applis à ouvrir", names, -1, new MainActivity.Choice() {
            @Override public void choose(int w) {
                if (w < list.size()) { list.remove(w); saveApps(list); return; }
                m.pickApp(new MainActivity.AppPick() { @Override public void picked(MainActivity.App a) { list.add(a.key()); saveApps(list); } });
            }
        });
        String[] d = new String[DELAYS.length];
        int sel = -1;
        for (int i = 0; i < d.length; i++) { d[i] = DELAYS[i] == 0 ? "Aucun" : DELAYS[i] + " s"; if (DELAYS[i] == m.prefs.getInt("startDelay", 5)) sel = i; }
        m.choiceRow("Délai avant d'ouvrir", d, sel, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putInt("startDelay", DELAYS[w]).apply(); m.fillSettings(); } });
        m.choiceRow("Ensuite", new String[] { "Rester sur la dernière appli", "Revenir à l'accueil" }, m.prefs.getInt("startAfter", 0), new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putInt("startAfter", w).apply(); m.fillSettings(); } });
        m.choiceRow("Relancer la musique", new String[] { "Oui", "Non" }, m.prefs.getBoolean("startMusic", true) ? 0 : 1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putBoolean("startMusic", w == 0).apply(); m.fillSettings(); } });
        if (!mayOpenFromBehind())
            m.choiceRow("Autorisation « Superposition »", new String[] { "Autoriser" }, -1, new MainActivity.Choice() {
                @Override public void choose(int w) { askOverlay(); } });
        m.choiceRow("Tester sans la voiture", new String[] { "Essayer" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.showSettings(false); test(); } });
    }

    private void saveApps(List<String> l) {
        StringBuilder b = new StringBuilder();
        for (String k : l) b.append(k).append('\n');
        m.prefs.edit().putString("startApps", b.toString()).apply();
        m.fillSettings();
    }
}
