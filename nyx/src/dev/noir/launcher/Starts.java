package dev.noir.launcher;

import java.util.ArrayList;
import java.util.List;

/** Every engine start: the voltage before, the lowest one, how long it took. Pure logic (tests/N.java). */
final class Starts {
    static final class Start { long id, time; float before, low, sec; int water = Integer.MIN_VALUE; }
    static final int KEEP = 300;
    final List<Start> all = new ArrayList<>();

    Start last() { return all.isEmpty() ? null : all.get(all.size() - 1); }

    /** C:id=1700000000,avant=12.4,min=10.6,sec=1.2,eau=60, said again every second. @return true for a new one */
    boolean add(String line, long wall) {
        Start s = new Start();
        try {
            for (String kv : line.substring(2).split(",")) {
                int q = kv.indexOf('=');
                String k = kv.substring(0, q), v = kv.substring(q + 1);
                if (k.equals("id")) s.id = Long.parseLong(v);
                else if (k.equals("avant")) s.before = Float.parseFloat(v);
                else if (k.equals("min")) s.low = Float.parseFloat(v);
                else if (k.equals("sec")) s.sec = Float.parseFloat(v);
                else if (k.equals("eau")) s.water = Integer.parseInt(v);
            }
        } catch (RuntimeException e) { return false; }
        if (s.id == 0 || s.low < 4 || s.low > 16) return false;
        for (int i = all.size() - 1; i >= 0 && i >= all.size() - 5; i--) if (all.get(i).id == s.id) return false;
        s.time = wall;
        all.add(s);
        while (all.size() > KEEP) all.remove(0);
        return true;
    }

    /** twice in a row under the limit: one cold morning says little */
    boolean weak(float under) {
        int n = all.size();
        return under > 0 && n >= 2 && all.get(n - 1).low < under && all.get(n - 2).low < under;
    }

    String save() {
        StringBuilder b = new StringBuilder();
        for (Start s : all) b.append(s.id).append(';').append(s.time).append(';').append(s.before).append(';').append(s.low).append(';').append(s.sec).append(';').append(s.water).append('|');
        return b.toString();
    }

    void load(String text) {
        all.clear();
        for (String l : text.split("\\|")) try {
            String[] p = l.split(";");
            Start s = new Start();
            s.id = Long.parseLong(p[0]); s.time = Long.parseLong(p[1]); s.before = Float.parseFloat(p[2]); s.low = Float.parseFloat(p[3]); s.sec = Float.parseFloat(p[4]); s.water = Integer.parseInt(p[5]);
            all.add(s);
        } catch (RuntimeException ignored) {}
    }
}
