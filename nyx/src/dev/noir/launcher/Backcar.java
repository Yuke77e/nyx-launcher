package dev.noir.launcher;

import android.os.Handler;
import android.os.Looper;

/**
 * Reverse gear without the CAN: the head unit keeps it in a property (seen on the unit while its reversing
 * function is on; switched off, it says nothing). Its broadcast (Car) is heard too, but the property also
 * covers a start with the gear already in. Every property that changes is noted in the diagnostic page.
 */
final class Backcar {
    static final String PROP = "sys.qf.backcar_state";
    /** set by tools/nyx-recul.sh from the microcontroller's own message: works with the camera function off */
    static final String SCRIPT = "debug.nyx.reverse";
    private static boolean started;
    static Runnable onChange;

    static synchronized void start() {
        if (started) return;
        started = true;
        Thread t = new Thread("backcar") {
            @Override public void run() {
                java.util.Map<String, String> before = null;
                Handler main = new Handler(Looper.getMainLooper());
                for (int n = 0; ; n++) {
                    boolean on = "true".equals(get(PROP)) || "true".equals(get(SCRIPT));
                    if (on != Car.camera) {
                        Car.camera = on;
                        main.post(new Runnable() { @Override public void run() { if (onChange != null) onChange.run(); Dash.reverse(Car.camera); } });
                    }
                    if (n % 8 == 0) {
                        StartVolume.check();
                        java.util.Map<String, String> now = all();
                        if (before != null && !now.isEmpty()) note(before, now);
                        if (!now.isEmpty()) before = now;
                    }
                    // the volume is looked at more often: the bar must follow the knob
                    for (int k = 0; k < 4; k++) {
                        OverVolume.look();
                        try { Thread.sleep(62); } catch (InterruptedException e) { return; }
                    }
                }
            }
        };
        t.setDaemon(true);
        t.start();
    }

    private static java.lang.reflect.Method read;

    static String get(String key) {
        try {
            if (read == null) read = Class.forName("android.os.SystemProperties").getMethod("get", String.class);
            return (String) read.invoke(null, key);
        } catch (Exception e) { return ""; }
    }

    private static java.util.Map<String, String> all() {
        java.util.Map<String, String> m = new java.util.HashMap<>();
        try {
            Process p = Runtime.getRuntime().exec("getprop");
            java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()));
            String l;
            while ((l = r.readLine()) != null) {
                int q = l.indexOf("]: [");
                if (l.startsWith("[") && q > 0 && l.endsWith("]")) m.put(l.substring(1, q), l.substring(q + 4, l.length() - 1));
            }
            r.close();
        } catch (Exception ignored) {}
        return m;
    }

    private static void note(java.util.Map<String, String> a, java.util.Map<String, String> b) {
        for (java.util.Map.Entry<String, String> e : b.entrySet()) {
            String old = a.get(e.getKey());
            if (e.getValue().equals(old) || e.getKey().startsWith("debug.")) continue;
            // these two change all the time and would push out the rest
            if (e.getKey().equals("sys.qf.update_battery_power") || e.getKey().equals("persist.vendor.delta.time")) continue;
            Car.note(e.getKey() + " : " + (old == null ? "" : old) + " → " + e.getValue());
        }
    }
}
