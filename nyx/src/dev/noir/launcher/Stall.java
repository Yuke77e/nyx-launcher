package dev.noir.launcher;

import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Map;

/**
 * Watches for the moments when the interface answers nothing: what it was busy with is written down, to be read in the
 * settings (Système). A freeze on the unit can't be seen from anywhere else.
 */
final class Stall {
    private static final long BEAT = 500, LONG = 1500;
    private static final int KEPT = 6000;
    private static Handler watch;
    private static volatile long answered;
    private static volatile boolean asked;
    private static File file;

    static synchronized void start(Context c) {
        if (watch != null) return;
        file = new File(c.getFilesDir(), "gels.txt");
        HandlerThread t = new HandlerThread("stall", android.os.Process.THREAD_PRIORITY_BACKGROUND);
        t.start();
        watch = new Handler(t.getLooper());
        final Handler ui = new Handler(Looper.getMainLooper());
        final Runnable answer = new Runnable() { @Override public void run() { answered = SystemClock.uptimeMillis(); asked = false; } };
        watch.post(new Runnable() {
            private long at, last;
            private final StringBuilder seen = new StringBuilder();
            @Override public void run() {
                long now = SystemClock.uptimeMillis();
                // the unit itself slept, or this thread was held back: nothing to say
                boolean late = last > 0 && now - last > BEAT * 3;
                last = now;
                if (!asked) {
                    if (seen.length() > 0) { write(answered - at, seen.toString()); seen.setLength(0); }
                    asked = true;
                    at = now;
                    ui.post(answer);
                } else if (late) at = now;
                else if (now - at >= LONG && seen.length() < 2400) seen.append(busy());
                watch.postDelayed(this, BEAT);
            }
        });
    }

    /** What the threads that matter are doing now: the last calls of each. */
    private static String busy() {
        StringBuilder b = new StringBuilder();
        line(b, "ui", Looper.getMainLooper().getThread().getStackTrace());
        for (Map.Entry<Thread, StackTraceElement[]> e : Thread.getAllStackTraces().entrySet()) {
            String n = e.getKey().getName();
            if (n.equals("living") || n.equals("3d-texture") || n.startsWith("GLThread")) line(b, n, e.getValue());
        }
        return b.toString();
    }

    private static void line(StringBuilder b, String who, StackTraceElement[] s) {
        b.append(who).append(" :");
        int ours = 0;
        for (int i = 0; i < s.length && ours < 3; i++) {
            boolean mine = s[i].getClassName().startsWith("dev.noir");
            if (i > 1 && !mine) continue;
            if (mine) ours++;
            String c = s[i].getClassName();
            b.append(' ').append(c.substring(c.lastIndexOf('.') + 1)).append('.').append(s[i].getMethodName()).append(':').append(s[i].getLineNumber());
        }
        b.append('\n');
    }

    private static void write(long lasted, String what) {
        String all = android.text.format.DateFormat.format("dd/MM HH:mm:ss", System.currentTimeMillis()) + "  " + lasted / 100 / 10f + " s, Nyx " + MainActivity.VERSION + "\n" + what + "\n" + read();
        try {
            FileOutputStream o = new FileOutputStream(file);
            try { o.write(all.substring(0, Math.min(KEPT, all.length())).getBytes("UTF-8")); } finally { o.close(); }
        } catch (java.io.IOException ignored) { }
    }

    static String read() {
        if (file == null || !file.exists()) return "";
        try {
            java.io.FileInputStream in = new java.io.FileInputStream(file);
            try {
                byte[] b = new byte[(int) Math.min(file.length(), 4 * KEPT)];
                int n = 0;
                for (int k; n < b.length && (k = in.read(b, n, b.length - n)) > 0; ) n += k;
                return new String(b, 0, n, "UTF-8");
            } finally { in.close(); }
        } catch (java.io.IOException e) { return ""; }
    }

    static void settings(final MainActivity m) {
        if (m.skip) return;
        final String all = read();
        if (all.isEmpty()) return;
        android.widget.TextView t = Ui.text(m, Ui.regular, 15, Ui.TEXT_2);
        t.setSingleLine(false);
        t.setText(all.trim());
        t.setPadding(0, 0, 0, Ui.u(10));
        m.settingsBody.addView(t);
        m.choiceRow("Blocages relevés", new String[] { "Effacer" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) { file.delete(); m.fillSettings(); } });
    }

    private Stall() {}
}
