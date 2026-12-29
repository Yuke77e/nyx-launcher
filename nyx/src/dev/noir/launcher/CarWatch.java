package dev.noir.launcher;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What the car itself complains about (bulbs, levels, pads) and the windows left open. Pure logic (tests/W.java). */
final class CarWatch {
    /** key, title, words, seconds it must last, 1 = must be seen at once and at every start */
    private static final String[][] FAULTS = {
            { "bfluid", "Liquide de frein bas", "À vérifier avant de rouler", "5", "1" }, { "pads", "Plaquettes de frein usées", "À remplacer", "5", "" },
            { "coollow", "Liquide de refroidissement bas", "À compléter moteur froid", "20", "" }, { "ps", "Huile de direction basse", "À compléter", "20", "" },
            { "washlow", "Lave-glace bas", "À remplir", "20", "" },
            { "blbl", "", "Croisement gauche", "3", "" }, { "blbr", "", "Croisement droit", "3", "" }, { "bhbl", "", "Plein phare gauche", "3", "" }, { "bhbr", "", "Plein phare droit", "3", "" },
            { "bsl", "", "Stop gauche", "3", "" }, { "bsr", "", "Stop droit", "3", "" }, { "bs3", "", "Troisième stop", "3", "" },
            { "btfl", "", "Clignotant avant gauche", "3", "" }, { "btfr", "", "Clignotant avant droit", "3", "" }, { "btrl", "", "Clignotant arrière gauche", "3", "" }, { "btrr", "", "Clignotant arrière droit", "3", "" },
            { "brl", "", "Feu arrière gauche", "3", "" }, { "brr", "", "Feu arrière droit", "3", "" }, { "bfl", "", "Antibrouillard avant gauche", "3", "" }, { "bfr", "", "Antibrouillard avant droit", "3", "" },
            { "bpl1", "", "Éclairage de plaque gauche", "3", "" }, { "bpl2", "", "Éclairage de plaque droit", "3", "" } };
    static final String BULB = "Ampoule à vérifier";
    static final String[] PANES = { "avant gauche", "avant droite", "arrière gauche", "arrière droite" }, GLASS = { "fl", "fr", "rl", "rr" };
    /** settings: how often the same thing is said again; -1 never said, 0 at every start */
    static final long[] AGAIN = { -1, 7 * 86_400_000L, 86_400_000L, 0 };
    /** found together: said together */
    private static final long GATHER = 4000;

    static final class Say {
        final String title, words; final boolean serious;
        Say(String t, String w, boolean s) { title = t; words = w; serious = s; }
    }

    /** when each fault was last said (wall clock); kept by the caller */
    final Map<String, Long> said = new HashMap<>();
    boolean dirty;
    private final Map<String, Long> since = new HashMap<>();
    private final Set<String> thisTrip = new HashSet<>(), now = new HashSet<>();
    private final List<String[]> waiting = new ArrayList<>();
    private long waitingAt;
    private final boolean[] open = new boolean[4];
    private int key = -1;
    private long wetSince, dryAt;
    private boolean wetSaid;

    private static String[] of(String k) { for (String[] f : FAULTS) if (f[0].equals(k)) return f; return null; }

    /** present and lasting: a level that moves in a bend, a bulb read while it lights, do not count */
    synchronized void faults(Set<String> present, long t) {
        since.keySet().retainAll(present);
        now.retainAll(present);
        for (String k : present) {
            String[] f = of(k);
            if (f == null) continue;
            Long s = since.get(k);
            if (s == null) since.put(k, s = t);
            if (t - s >= Integer.parseInt(f[3]) * 1000L) now.add(k);
        }
    }

    /** what to say now about the faults, or null. t: running clock, wall: date, again: from AGAIN */
    synchronized Say due(long t, long wall, long again) {
        if (key != 1) return null;
        for (String k : now) {
            String[] f = of(k);
            boolean grave = f[4].equals("1");
            if (thisTrip.contains(k) || again < 0 && !grave) continue;
            Long s = said.get(k);
            thisTrip.add(k);
            if (!grave && s != null && wall >= s && wall - s < again) continue;
            if (waiting.isEmpty()) waitingAt = t;
            waiting.add(f);
            if (grave) waitingAt = t - GATHER;      // no waiting for that one
        }
        if (waiting.isEmpty() || t - waitingAt < GATHER) return null;
        boolean grave = false, bulbs = true;
        String words = "";
        int n = waiting.size(), shown = n > 4 ? 3 : n;
        for (int i = 0; i < n; i++) {
            String[] f = waiting.get(i);
            said.put(f[0], wall);
            grave |= f[4].equals("1");
            bulbs &= f[1].isEmpty();
            if (i < shown) words += (i == 0 ? "" : ", ") + small(f[1].isEmpty() ? f[2] : f[1], i > 0);
        }
        if (n > shown) words += " et " + (n - shown) + " autres";
        dirty = true;
        String[] one = waiting.get(0);
        waiting.clear();
        if (n == 1) return new Say(one[1].isEmpty() ? BULB : one[1], one[2], grave);
        return new Say(bulbs ? n + " ampoules à vérifier" : n + " points à vérifier", words, grave);
    }

    private static String small(String s, boolean yes) { return yes ? s.substring(0, 1).toLowerCase(java.util.Locale.FRANCE) + s.substring(1) : s; }

    /** windows and ignition as just read. @return what to say, or null */
    synchronized Say glass(boolean[] panes, boolean on, boolean atStop) {
        System.arraycopy(panes, 0, open, 0, 4);
        boolean off = key == 1 && !on;
        if (on && key != 1) { thisTrip.clear(); since.clear(); now.clear(); waiting.clear(); wetSaid = false; wetSince = 0; }
        key = on ? 1 : 0;
        if (!on) { since.clear(); now.clear(); waiting.clear(); }
        return off && atStop && count() > 0 ? new Say(count() > 1 ? count() + " vitres ouvertes" : "Vitre ouverte", panes(), false) : null;
    }

    /** rain that lasts while a window is open: said once, again only after ten dry minutes */
    synchronized Say rain(boolean wet, long t) {
        if (!wet || key != 1) { wetSince = 0; if (dryAt == 0) dryAt = t; if (t - dryAt > 600_000) wetSaid = false; return null; }
        dryAt = 0;
        if (wetSince == 0) wetSince = t;
        if (wetSaid || count() == 0 || t - wetSince < 5000) return null;
        wetSaid = true;
        return new Say("Il pleut, " + (count() > 1 ? count() + " vitres ouvertes" : "une vitre ouverte"), panes(), false);
    }

    private int count() { int n = 0; for (boolean b : open) if (b) n++; return n; }

    private String panes() {
        String s = "";
        for (int i = 0; i < 4; i++) if (open[i]) s += (s.isEmpty() ? "" : ", ") + PANES[i];
        return small(s, false).substring(0, 1).toUpperCase(java.util.Locale.FRANCE) + s.substring(1);
    }

    /** one line for the car page: the first thing and how many more, "" when all is well */
    synchronized String line() {
        String first = "";
        int n = 0;
        if (key == 1) for (String[] f : FAULTS) if (now.contains(f[0])) { if (n++ == 0) first = f[1].isEmpty() ? BULB + " : " + small(f[2], true) : f[1]; }
        return n > 1 ? first + " +" + (n - 1) : first;
    }

    String save() { StringBuilder b = new StringBuilder(); for (Map.Entry<String, Long> e : said.entrySet()) b.append(e.getKey()).append('=').append(e.getValue()).append(';'); return b.toString(); }
    void load(String s) { for (String e : s.split(";")) { int q = e.indexOf('='); if (q > 0) try { said.put(e.substring(0, q), Long.parseLong(e.substring(q + 1))); } catch (NumberFormatException ignored) {} } }
}
