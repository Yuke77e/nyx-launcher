package dev.noir.launcher;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/** Ring of text lines shown on the diagnostic page. */
final class DashLog {
    private static final ArrayDeque<String> LINES = new ArrayDeque<String>();
    private DashLog() { }

    static synchronized void d(String s) {
        String t = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date());
        LINES.addLast(t + "  " + s);
        while (LINES.size() > 600) LINES.removeFirst();
    }

    static synchronized String all() {
        StringBuilder b = new StringBuilder();
        for (String l : LINES) b.append(l).append('\n');
        return b.toString();
    }
}
