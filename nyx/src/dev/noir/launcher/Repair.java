package dev.noir.launcher;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** CarPlay does not start: open the access to the Apple chip again and restart LIVI, or run the whole start script again. */
final class Repair {
    private static final String D = "/data/local/tmp", T = "/data/data/com.termux/files/usr";
    private static volatile boolean busy;

    /** installs the guard (assets/secours/puce.sh) the first time, then runs it */
    static String command(String script, String order) {
        return "grep -q '^# puce v2' " + D + "/puce.py 2>/dev/null || sh '" + script + "' vite >/dev/null 2>&1; [ -f " + D + "/puce.py ] || echo '! Script puce.sh non installé'; "
                + "LD_LIBRARY_PATH=" + T + "/lib " + T + "/bin/python3 " + D + "/puce.py " + order;
    }

    static void ask(final MainActivity m, final boolean all) {
        if (busy) return;
        busy = true;
        m.toast(all ? "Tout le script est relancé…" : "Réparation en cours…");
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread("repair") {
            @Override public void run() {
                String r;
                try { r = said(Adb.run(command(script(m), all ? "--tout" : "--repare"), 60_000)); }
                catch (Exception e) { r = "Accès root du poste introuvable"; }
                final String text = r;
                busy = false;
                main.post(new Runnable() { @Override public void run() { m.toast(text); } });
            }
        }.start();
    }

    private static final long LATE_MS = 600_000;
    private static boolean checked;

    /** The start script of the unit (boot.sh): Termux:Boot is not always woken by Android, Nyx always is. The script itself refuses to run twice. */
    static void atStart(final MainActivity m) {
        if (checked || m.prefs.getInt("bootScript", 1) == 0 || android.os.SystemClock.elapsedRealtime() > LATE_MS) return;
        checked = true;
        final Context c = m.getApplicationContext();
        final java.lang.ref.WeakReference<MainActivity> shown = new java.lang.ref.WeakReference<MainActivity>(m);
        Thread t = new Thread("boot-script") {
            @Override public void run() {
                try {
                    for (int i = 0; i < 40; i++) {
                        try { answer(shown, said(Adb.run(command(script(c), "--demarre"), 60_000))); return; }
                        catch (java.io.IOException e) { sleep(3_000); }
                    }
                } catch (InterruptedException ignored) { }
            }
        };
        t.setDaemon(true);
        t.start();
    }
    private static void answer(final java.lang.ref.WeakReference<MainActivity> to, final String text) {
        if (!text.startsWith("Script de démarrage")) return;
        new Handler(Looper.getMainLooper()).post(new Runnable() { @Override public void run() { MainActivity m = to.get(); if (m != null) m.toast(text); } });
    }

    /** the script answers with a line starting with "! "; anything else is an error of the shell */
    static String said(String out) {
        for (String l : out.split("\n")) if (l.startsWith("! ")) return l.substring(2).trim();
        return "Le script n'a pas répondu";
    }

    private static String script(Context c) throws java.io.IOException {
        File f = new File(c.getExternalFilesDir(null), "puce.sh");
        InputStream in = c.getAssets().open("secours/puce.sh");
        FileOutputStream out = new FileOutputStream(f);
        try { byte[] b = new byte[8192]; for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n); } finally { in.close(); out.close(); }
        return f.getPath();
    }
}
