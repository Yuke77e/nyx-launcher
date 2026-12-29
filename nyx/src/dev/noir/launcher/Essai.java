package dev.noir.launcher;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A recorded run: engine values against time, started and stopped by the driver. */
final class Essai {
    static final int N = 7;
    static final int SPEED = 0, RPM = 1, BOOST = 2, AIR = 3, LOAD = 4, INTAKE = 5, WATER = 6;
    static final String[] NAMES = { "Vitesse", "Régime", "Turbo", "Débit d'air", "Charge", "Admission", "Eau" };
    static final String[] KEYS = { "speed", "rpm", "boost", "air", "load", "intake", "water" };
    static final String[] UNITS = { "km/h", "tr/min", "bar", "g/s", "%", "°C", "°C" };
    static final String[] FMT = { "%.0f", "%.0f", "%.2f", "%.0f", "%.0f", "%.0f", "%.0f" };
    static final long MAX_MS = 5 * 60_000L;
    static final int KEEP = 30;

    long start;
    /** milliseconds since start */
    final List<Integer> t = new ArrayList<>();
    final List<float[]> v = new ArrayList<>();

    static int key(String k) {
        for (int i = 0; i < N; i++) if (KEYS[i].equals(k)) return i;
        return BOOST;
    }

    int size() { return t.size(); }
    float seconds() { return t.isEmpty() ? 0 : t.get(t.size() - 1) / 1000f; }

    void add(long now, float[] values) {
        t.add((int) (now - start));
        v.add(values);
    }

    float[] column(int m) {
        float[] a = new float[v.size()];
        for (int i = 0; i < a.length; i++) a[i] = v.get(i)[m];
        return a;
    }

    float[] times() {
        float[] a = new float[t.size()];
        for (int i = 0; i < a.length; i++) a[i] = t.get(i) / 1000f;
        return a;
    }

    /** { min, max } of a column, or null when it has no value. */
    float[] range(int m) {
        float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
        for (float[] r : v) if (!Float.isNaN(r[m])) { lo = Math.min(lo, r[m]); hi = Math.max(hi, r[m]); }
        return hi < lo ? null : new float[] { lo, hi };
    }

    JSONObject json() throws org.json.JSONException {
        JSONObject o = new JSONObject();
        o.put("start", start);
        JSONArray ta = new JSONArray(), va = new JSONArray();
        for (int i = 0; i < t.size(); i++) {
            ta.put((int) t.get(i));
            JSONArray r = new JSONArray();
            for (float f : v.get(i)) r.put(Float.isNaN(f) ? JSONObject.NULL : (Object) (Math.round(f * 100) / 100.0));
            va.put(r);
        }
        o.put("t", ta);
        o.put("v", va);
        return o;
    }

    static Essai parse(JSONObject o) throws org.json.JSONException {
        Essai e = new Essai();
        e.start = o.getLong("start");
        JSONArray ta = o.getJSONArray("t"), va = o.getJSONArray("v");
        for (int i = 0; i < ta.length() && i < va.length(); i++) {
            JSONArray r = va.getJSONArray(i);
            float[] f = new float[N];
            for (int k = 0; k < N; k++) f[k] = k < r.length() && !r.isNull(k) ? (float) r.getDouble(k) : Float.NaN;
            e.t.add(ta.getInt(i));
            e.v.add(f);
        }
        return e;
    }

    /** French spreadsheet: semicolons and decimal commas. */
    String csv() {
        StringBuilder sb = new StringBuilder("temps (s)");
        for (int k = 0; k < N; k++) sb.append(';').append(NAMES[k]).append(" (").append(UNITS[k]).append(')');
        sb.append('\n');
        for (int i = 0; i < t.size(); i++) {
            sb.append(String.format(Locale.FRANCE, "%.2f", t.get(i) / 1000f));
            for (int k = 0; k < N; k++) {
                sb.append(';');
                float f = v.get(i)[k];
                if (!Float.isNaN(f)) sb.append(String.format(Locale.FRANCE, k == BOOST ? "%.2f" : "%.0f", f));
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    // ---- files: <dir>/<start>.json

    static File file(File dir, long start) { return new File(dir, start + ".json"); }

    void save(File dir) throws Exception {
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(file(dir, start))) { out.write(json().toString().getBytes("UTF-8")); }
        List<Long> all = list(dir);
        for (int i = KEEP; i < all.size(); i++) file(dir, all.get(i)).delete();
    }

    /** Start times of the stored runs, newest first. */
    static List<Long> list(File dir) {
        List<Long> a = new ArrayList<>();
        String[] names = dir.list();
        if (names != null) for (String n : names) {
            if (!n.endsWith(".json")) continue;
            try { a.add(Long.parseLong(n.substring(0, n.length() - 5))); } catch (NumberFormatException ignored) {}
        }
        java.util.Collections.sort(a, java.util.Collections.reverseOrder());
        return a;
    }

    static Essai load(File dir, long start) {
        File f = file(dir, start);
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()];
            int at = 0, n;
            while (at < b.length && (n = in.read(b, at, b.length - at)) > 0) at += n;
            return parse(new JSONObject(new String(b, 0, at, "UTF-8")));
        } catch (Exception e) { return null; }
    }
}
