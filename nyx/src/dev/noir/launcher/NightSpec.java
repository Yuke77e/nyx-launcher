package dev.noir.launcher;

import java.util.ArrayList;
import java.util.List;

/** The night screen as text: one element per line, "type|x|y|w|h|k=v;k=v" on the same 7 x 4 grid as the home. Pure logic (tests/I.java). */
final class NightSpec {
    static String get(String arg, String key, String def) {
        for (String p : arg.split(";")) if (p.startsWith(key + "=")) return p.substring(key.length() + 1);
        return def;
    }

    static int num(String arg, String key, int def) {
        try { return Integer.parseInt(get(arg, key, "")); } catch (NumberFormatException e) { return def; }
    }

    static String set(String arg, String key, String value) {
        StringBuilder b = new StringBuilder();
        for (String p : arg.split(";")) if (!p.isEmpty() && !p.startsWith(key + "=")) b.append(p).append(';');
        return b.append(key).append('=').append(clean(value)).toString();
    }

    /** A free text must not break the line format. */
    static String clean(String s) { return s.replace(';', ',').replace('|', '/').replace('\n', ' '); }

    static final String[] PRESETS = { "Épuré", "Compteurs", "Complet", "Juste l'heure" };

    static String preset(int i) {
        switch (i) {
            case 1: return "speed|0|0|3|3|g=1\nrpm|4|0|3|3|g=1\ngear|3|1|1|2|\nwater|0|3|2|1|g=2;t=1\nclock|2|3|3|1|\nfuel|5|3|2|1|t=1\n";
            case 2: return "clock|0|0|3|2|\ndate|0|2|3|1|\nspeed|3|0|4|3|\nrpm|0|3|2|1|t=1\nwater|2|3|2|1|t=1\nmusic|4|3|3|1|\n";
            case 3: return "clock|1|0|5|3|\ndate|1|3|5|1|\n";
            default: return "speed|0|0|4|4|\nclock|4|1|3|2|\n";
        }
    }

    /** The screen of 3.14 and 3.15 (a list of values in a row) as elements. */
    static String fromValues(String csv, boolean big) {
        List<String> k = new ArrayList<>();
        for (String s : csv.split(",")) if (!s.isEmpty() && k.size() < 4) k.add(s);
        String[][] at = { { "1|0|5|4" }, { "0|0|4|4", "4|1|3|2" }, { "0|1|2|2", "2|1|3|2", "5|1|2|2" }, { "0|0|3|2", "3|0|4|2", "0|2|3|2", "3|2|4|2" } };
        if (k.equals(java.util.Arrays.asList("speed", "clock"))) return big ? preset(0) : "speed|0|1|4|2|\nclock|4|1|3|2|s=80\n";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < k.size(); i++) b.append(k.get(i)).append('|').append(at[k.size() - 1][i]).append('|').append(big ? "" : "s=80").append('\n');
        return b.toString();
    }
}
