package dev.noir.launcher;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * Which launcher is the home screen: Nyx, or the one the unit came with. That needs root, which Nyx does not have:
 * leger.sh (assets/secours, run once by hand, then at every start in place of noir-boot.sh) does it. Nyx leaves the
 * word "nyx" or "secours" in the file "ordre", read every 5 s, and the script says where it is in a system property.
 * The script also brings the unit's launcher back by itself when Nyx is missing or keeps crashing. It never disables
 * that launcher: doing so (3.61 to 3.63) was followed by SystemUI crashing in a loop on the unit.
 */
final class Stock {
    /** nyx or origine; empty when the script does not run, anything else: the script is an older one */
    private static final String STATE = "debug.nyx.launcher";
    /** To be typed by hand on the unit: the shell finds the rest. */
    static final String COMMAND = "sh /sdcard/Android/data/dev.n*/f*/leger.sh";
    private static boolean asked;

    private static File folder(Context c) { return c.getExternalFilesDir(null); }

    /** Puts the script where a root shell can read it. */
    static void unpack(final Context c) {
        new Thread("secours") { @Override public void run() {
            File d = folder(c);
            if (d == null) return;
            File part = new File(d, "leger.sh.part");
            try (InputStream in = c.getAssets().open("secours/leger.sh"); FileOutputStream out = new FileOutputStream(part)) {
                byte[] b = new byte[8192]; int n;
                while ((n = in.read(b)) > 0) out.write(b, 0, n);
            } catch (Exception e) { part.delete(); return; }
            part.renameTo(new File(d, "leger.sh"));
        } }.start();
    }

    static boolean order(Context c, String word) {
        File d = folder(c);
        if (d == null) return false;
        File part = new File(d, "ordre.part");
        try (FileOutputStream out = new FileOutputStream(part)) { out.write(word.getBytes("US-ASCII")); }
        catch (Exception e) { return false; }
        return part.renameTo(new File(d, "ordre"));
    }

    /** Rows of the section "Système". */
    static void settings(final MainActivity m) {
        if (m.skip) return;
        final String now = Backcar.get(STATE);
        final boolean stock = now.equals("origine");
        if (!stock && !now.equals("nyx")) {
            m.choiceRow(asked ? "À taper une fois en root :\n" + COMMAND : "Écran d'accueil", new String[] { now.isEmpty() ? "Installer le secours" : "Mettre à jour le secours" },
                    asked ? 0 : -1, new MainActivity.Choice() { @Override public void choose(int w) { asked = !asked; m.fillSettings(); } });
            return;
        }
        m.choiceRow("Écran d'accueil", new String[] { "Nyx", "Launcher d'origine" }, stock ? 1 : 0, new MainActivity.Choice() {
            @Override public void choose(int w) {
                if (w == 0 && stock) send(m, "nyx", "Nyx revient à l'accueil"); else if (w == 1 && !stock) send(m, "secours", "Launcher d'origine à l'accueil");
            } });
    }

    private static void send(final MainActivity m, String word, String said) {
        m.toast(order(m, word) ? said : "Ordre impossible à écrire");
        m.settingsBody.postDelayed(new Runnable() { @Override public void run() {
            if (m.settingsBody != null && m.settingsBody.isShown()) m.fillSettings(); } }, 8000);
    }
}
