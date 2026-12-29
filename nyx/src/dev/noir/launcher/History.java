package dev.noir.launcher;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Every fault the engine computer has shown: when, at what mileage, when it left and how. */
final class History {
    private History() { }

    static final class Entry {
        String code;
        long from, to;                                   // to: 0 while still there
        int km = -1;                                     // -1 unknown
        boolean about, cleared, back, sure;              // about: mileage from the last fill; back: had already gone once; sure: confirmed
    }

    /** prefs "dtcLog": JSON array, oldest first */
    private static JSONArray log(SharedPreferences p) {
        try { return new JSONArray(p.getString("dtcLog", "[]")); } catch (JSONException e) { return new JSONArray(); }
    }

    private static final long CLEARING = 10 * 60_000L;

    /** an erase was asked for: codes that leave now were erased, not gone by themselves */
    static void clearing(SharedPreferences p) { p.edit().putLong("dtcCleared", System.currentTimeMillis()).apply(); }

    /** @param since code to the time it was first seen, for each code present now; stored: the confirmed ones */
    static void record(SharedPreferences p, JSONObject since, List<String> present, List<String> stored, long at) {
        try {
            JSONArray a = log(p);
            boolean cleared = at - p.getLong("dtcCleared", 0) < CLEARING, changed = false;
            List<String> open = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (o.optLong("to") != 0) continue;
                if (present.contains(o.getString("c"))) {
                    open.add(o.getString("c"));
                    if (!o.optBoolean("s") && stored.contains(o.getString("c"))) { o.put("s", true); changed = true; }
                    continue;
                }
                o.put("to", at).put("cl", cleared);
                changed = true;
            }
            for (String c : present) if (!open.contains(c)) {
                JSONObject o = new JSONObject().put("c", c).put("from", since.optLong(c, at)).put("s", stored.contains(c));
                if (Esp.km > 0) o.put("km", Esp.km);
                else if (Car.odometer > 0) o.put("km", Math.round(Car.odometer));
                else {
                    List<Fuel.Fill> f = Fills.parse(p.getString("fills", "[]"));
                    for (int i = f.size() - 1; i >= 0; i--) if (f.get(i).odo > 0) { o.put("km", Math.round(f.get(i).odo)).put("about", true); break; }
                }
                open.add(c);
                a.put(o);
                changed = true;
            }
            if (!changed) return;
            while (a.length() > 200) a.remove(0);
            p.edit().putString("dtcLog", a.toString()).apply();
        } catch (JSONException ignored) {}
    }

    /** newest first */
    static List<Entry> read(SharedPreferences p) {
        List<Entry> l = new ArrayList<>();
        List<String> had = new ArrayList<>();
        JSONArray a = log(p);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            Entry e = new Entry();
            e.code = o.optString("c"); e.from = o.optLong("from"); e.to = o.optLong("to");
            e.km = o.optInt("km", -1); e.about = o.optBoolean("about"); e.cleared = o.optBoolean("cl"); e.sure = o.optBoolean("s");
            e.back = had.contains(e.code);
            had.add(e.code);
            l.add(0, e);
        }
        return l;
    }

    static List<Entry> demo() {
        long now = System.currentTimeMillis(), day = 86_400_000L;
        String[] code = { "P0524", "P0401", "P0087", "P0401", "P0380" };
        int[] from = { 0, 2, 0, 40, 90 }, to = { -1, -1, -1, 12, 85 }, km = { 214_380, 214_260, 214_380, 212_900, 209_800 };
        List<Entry> l = new ArrayList<>();
        for (int i = 0; i < code.length; i++) {
            Entry e = new Entry();
            e.code = code[i]; e.from = now - from[i] * day; e.to = to[i] < 0 ? 0 : now - to[i] * day; e.km = km[i];
            e.cleared = i == 3; e.back = i == 1; e.sure = i != 2;
            l.add(e);
        }
        return l;
    }
}
