package dev.noir.launcher;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.net.Socket;

/**
 * CAN B data from the ESP32, relayed by the serial daemon on 127.0.0.1:3160, one text line per message:
* P:fl=35,fml=80,...,rr=120 parking distances in cm (one line per reading; a zone left out is clear)
 * L:hb=1,lb=1,ff=0,rf=0,tl=0,tr=0 (optional pk, br)  E:ext=7.5  F:fuel=42  O:km=123456  R:rev=0  S:can=1
 * Optional: E:int=21.0 (cabin temperature), W:mv=1 (wipers away from their rest position)  W:hr=1 (rear window heater)
 * W:ri=1 (rear wiper, intermittent)  W:rw=1 (rear wipe / wash button held)
 * V:deg=-120 (steering wheel angle, left > 0)
 * J:{...} answers to "learn ..." (Learn.java), "live ..." and "rec ..." (CanLive.java), "tel ..." (Tel.java): the only things Nyx sends on this link
 * M:v=52,rpm=1800,eau=84,volt=14.2,g=3,hand=0,range=520 (speed, engine, water, battery, lever 0 P 1 R 2 N 3 D, handbrake, the car's own range)
 * G:key=1,fl=0,fr=1,rl=0,rr=0 (ignition, windows open)  D:bsl=1,washlow=1 or D:none=0 (what the car complains about, see CarWatch)
 * C:id=1700000000,avant=12.4,min=10.6,sec=1.2,eau=60 (the last engine start: battery before, lowest while cranking, seconds, water)
 * B:08=1 (steering wheel button, bit of 0x1A8: 1 short press, 2 long press)
 * U:nt=1,dk=0,tu=0 (rain and light sensor: night, dusk, tunnel)  W:rs=2 (wiper level the rain sensor asks for, 0 none)
 */
final class Esp {
    static final int PORT = 3160;
    private static final long STALE = 5000, TURN_HOLD = 900;
    static volatile String status = "absent", lastLine = "";
    static volatile float ext = Float.NaN;
    private static volatile float cabin = Float.NaN;
    private static volatile float steer;
    private static volatile boolean heater, rearSlow, rearWash;
    private static volatile long cabinAt, wiperAt, heaterAt, steerAt, rearAt;
    static Runnable onMotion;
    private static volatile boolean night, dusk, tunnel;
    private static volatile long lightAt, rainAt, dimSince;
    private static volatile int rain;
    private static boolean dim, dimWanted;

    /** the car's light sensor is heard */
    static boolean lightKnown() { return lightAt > 0 && SystemClock.elapsedRealtime() - lightAt < STALE; }
    /** dark outside (night, dusk, tunnel); a change has to last 3 s, so that a bridge does not flip the screen */
    static synchronized boolean dim() {
        long now = SystemClock.elapsedRealtime();
        if (!lightKnown()) return dim = dimWanted = false;
        boolean d = night || dusk || tunnel;
        if (d != dimWanted) { dimWanted = d; dimSince = now; }
        if (dimSince == 0 || now - dimSince >= 3000) dim = d;
        return dim;
    }
    /** wiper level asked by the rain sensor, -1 when not sent */
    static int rain() { return rainAt > 0 && SystemClock.elapsedRealtime() - rainAt < STALE ? rain : -1; }
    static volatile int fuel = -1, km = -1;
    static volatile long extAt, fuelAt, linkAt;
    private static volatile int base;
    private static volatile boolean rev;
    private static volatile long lampsAt, leftAt = -10_000, rightAt = -10_000;
    private static boolean started;
    static Runnable onChange;
    private static final Handler main = new Handler(Looper.getMainLooper());

    static boolean lampsFresh() { return lampsAt > 0 && SystemClock.elapsedRealtime() - lampsAt < STALE; }
    static boolean linked() { return linkAt > 0 && SystemClock.elapsedRealtime() - linkAt < STALE; }

    /** cabin temperature, NaN when not sent */
    static float cabin() { return cabinAt > 0 && SystemClock.elapsedRealtime() - cabinAt < 60_000 ? cabin : Float.NaN; }
    /** the car itself says when its wipers move */
    static boolean wipersKnown() { return wiperAt > 0 && SystemClock.elapsedRealtime() - wiperAt < STALE; }
    /** nothing heard for a while: the rear wiper stops */
    static boolean rearKnown() {
        if (rearAt > 0 && SystemClock.elapsedRealtime() - rearAt < STALE) return true;
        if (rearSlow || rearWash) { rearSlow = rearWash = false; Glass.rear(false, false); }
        return false;
    }
    /** rear window heater: 1 on, 0 off, -1 when not sent */
    static int heater() { return heaterAt > 0 && SystemClock.elapsedRealtime() - heaterAt < STALE ? heater ? 1 : 0 : -1; }
    /** steering wheel, degrees, left > 0; straight ahead when not sent */
    static float steer() { return steerAt > 0 && SystemClock.elapsedRealtime() - steerAt < STALE ? steer : 0f; }

    /** the angle is learned and heard */
    static boolean steerKnown() { return steerAt > 0 && SystemClock.elapsedRealtime() - steerAt < STALE; }

    static int lamps() {
        long now = SystemClock.elapsedRealtime();
        int s = base;
        // the bus may carry the flashing itself: hold it, the views blink on their own
        if (now - leftAt < TURN_HOLD) s |= Lamps.LEFT;
        if (now - rightAt < TURN_HOLD) s |= Lamps.RIGHT;
        if (rev) s |= Lamps.REVERSE;
        return s;
    }

    interface Watched { void car(boolean glass, java.util.Set<String> up); }
    static Watched onWatch;
    static Started onKey;
    interface Started { void start(String line); }
    static Started onStart;

    interface Told { void line(String json); }
    static volatile Told onLearn;
    private static volatile java.io.OutputStream out;
    private static volatile Thread reader;
    static boolean connected() { return out != null; }
    /** try the daemon now, not in up to a minute */
    static void kick() { Thread t = reader; if (t != null && out == null) t.interrupt(); }
    static void send(final String line) {
        final java.io.OutputStream o = out;
        if (o == null) return;
        new Thread("esp send") { @Override public void run() {
            try { synchronized (o) { o.write((line + "\n").getBytes("UTF-8")); o.flush(); } } catch (Exception ignored) {} } }.start();
    }

    /** the driver's choice, kept by kombi.py too: distances read by themselves in reverse and at walking pace */
    static void radarAuto(boolean on) { send("radar auto " + (on ? 1 : 0)); }

    /** what the cluster shows when nothing plays */
    static void idle(android.content.SharedPreferences p) {
        String a = p.getString("idleA", "eau"), b = p.getString("idleB", "volt"), s = a.isEmpty() ? "" : b.isEmpty() || b.equals(a) ? a : a + "," + b;
        send("repos " + (s.isEmpty() ? "-" : s));
    }

    static synchronized void start() {
        if (started) return;
        started = true;
        Thread t = new Thread("esp") {
            @Override public void run() {
                long wait = 5000;
                while (true) {
                    Socket s = new Socket();
                    try {
                        s.connect(new InetSocketAddress("127.0.0.1", PORT), 2000);
                        s.setSoTimeout(15_000);
                        status = "connecté";
                        wait = 5000;
                        BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), "US-ASCII"), 1024);
                        out = s.getOutputStream();
                        android.content.SharedPreferences p = Dash.prefs;
                        if (p != null && p.contains("radarAuto")) radarAuto(p.getBoolean("radarAuto", true));
                        if (p != null && (p.contains("idleA") || p.contains("idleB"))) idle(p);
                        send("tel etat");
                        String l;
                        while ((l = r.readLine()) != null) {
                            l = l.trim();
                            if (l.startsWith("J:")) { if (Tel.line(l.substring(2))) continue; Told t = onLearn; if (t != null) t.line(l.substring(2)); continue; }
                            if (!parse(l, false)) continue;
                            final boolean motion = l.startsWith("V") || l.startsWith("W") || l.startsWith("P");      // often: only the 3D car follows
                            main.post(new Runnable() { @Override public void run() { Runnable c = motion ? onMotion : onChange; if (c != null) c.run(); } });
                        }
                    } catch (Exception ignored) {
                    } finally {
                        try { s.close(); } catch (Exception ignored) {}
                    }
                    out = null; Tel.forget();
                    status = "absent";
                    if (!Bench.active) lampsAt = 0;
                    try { Thread.sleep(wait); } catch (InterruptedException ignored) {}
                    wait = Math.min(60_000, wait * 2);
                }
            }
        };
        t.setDaemon(true);
        reader = t;
        t.start();
    }

    private static final String[] TYRES = { "fl", "fr", "rl", "rr" };
    private static final float[] tyres = { Float.NaN, Float.NaN, Float.NaN, Float.NaN };
    private static long tyreAt;
    /** bar, NaN without news for ten minutes */
    static float tyre(int i) { return tyreAt > 0 && SystemClock.elapsedRealtime() - tyreAt < 600_000 ? tyres[i] : Float.NaN; }

    /** Forget everything (end of the test bench). */
    static void reset(int kmBefore) {
        Radar.clear();
        tyreAt = 0; java.util.Arrays.fill(tyres, Float.NaN);
        base = 0; rev = false; lampsAt = 0; leftAt = rightAt = -10_000; linkAt = extAt = fuelAt = cabinAt = wiperAt = heaterAt = steerAt = rearAt = 0; rearSlow = rearWash = false;
        ext = cabin = Float.NaN; lightAt = rainAt = dimSince = 0; night = dusk = tunnel = dim = dimWanted = false; fuel = -1; km = kmBefore; lastLine = "";
    }

    /** true when something visible changed; the test bench keeps the real lines out while it runs */
    static boolean parse(String l, boolean bench) {
        if (Bench.active != bench) return false;
        if (l.length() < 3 || l.charAt(1) != ':') return false;
        long now = SystemClock.elapsedRealtime();
        linkAt = now;
        if (l.startsWith("G:") || l.startsWith("D:")) {
            final java.util.HashSet<String> up = new java.util.HashSet<>();
            for (String kv : l.substring(2).split(",")) if (kv.endsWith("=1")) up.add(kv.substring(0, kv.length() - 2));
            final boolean glass = l.charAt(0) == 'G';
            main.post(new Runnable() { @Override public void run() { Watched w = onWatch; if (w != null && !Bench.active) w.car(glass, up); } });
            return false;
        }
        if (l.startsWith("B:")) {
            final String line = l;
            main.post(new Runnable() { @Override public void run() { Started s = onKey; if (s != null && !Bench.active) s.start(line); } });
            return false;
        }
        if (l.startsWith("C:")) {
            final String line = l;
            main.post(new Runnable() { @Override public void run() { Started s = onStart; if (s != null && !Bench.active) s.start(line); } });
            return false;
        }
        if (l.startsWith("M:")) {
            final java.util.HashMap<String, Float> m = new java.util.HashMap<>();
            for (String kv : l.substring(2).split(",")) {
                int q = kv.indexOf('=');
                if (q > 0) try { m.put(kv.substring(0, q), Float.parseFloat(kv.substring(q + 1))); } catch (NumberFormatException ignored) {}
            }
            main.post(new Runnable() { @Override public void run() { if (!Bench.active) Car.can(m); } });
            return false;
        }
        lastLine = l;
        int before = lamps();
        char type = l.charAt(0);
        int b = 0;
        boolean lampLine = false;
        if (type == 'T') tyreAt = now;
        int[] park = type == 'P' ? new int[] { -1, -1, -1, -1, -1, -1, -1, -1 } : null;
        for (String kv : l.substring(2).split(",")) {
            int q = kv.indexOf('=');
            if (q <= 0) continue;   // raw frames of the listening firmware also start with F:
            String k = kv.substring(0, q).trim();
            float v;
            try { v = Float.parseFloat(kv.substring(q + 1).trim()); } catch (NumberFormatException e) { continue; }
            boolean on = v > 0.5f;
            if (park != null) {
                for (int z = 0; z < 8; z++) if (k.equals(Radar.KEYS[z]) && v >= 0 && v < 1000) park[z] = Math.round(v);
                continue;
            }
            if (type == 'T') {     // tyre pressure in bar: T:fl=2.2,fr=2.2,rl=2.4,rr=2.4
                for (int z = 0; z < 4; z++) if (k.equals(TYRES[z]) && v >= 0 && v < 8) tyres[z] = v;
                continue;
            }
            if (type == 'L') {
                lampLine = true;
                if (k.equals("hb") && on) b |= Lamps.HIGH;
                else if (k.equals("lb") && on) b |= Lamps.LOW;
                else if (k.equals("pk") && on) b |= Lamps.PARK;
                else if (k.equals("br") && on) b |= Lamps.BRAKE;
                else if (k.equals("ff") && on) b |= Lamps.FOG_F;
                else if (k.equals("rf") && on) b |= Lamps.FOG_R;
                else if (k.equals("tl") && on) leftAt = now;
                else if (k.equals("tr") && on) rightAt = now;
            } else if (type == 'U' && (k.equals("nt") || k.equals("dk") || k.equals("tu"))) {
                boolean first = !lightKnown();
                lightAt = now;
                if (k.equals("nt")) night = on; else if (k.equals("dk")) dusk = on; else tunnel = on;
                if (first) { dimSince = 0; dimWanted = on; }       // the first reading counts at once
            }
            else if (type == 'W' && k.equals("rs") && v >= 0 && v <= 15) { rain = Math.round(v); rainAt = now; }
            else if (type == 'E' && k.equals("ext") && v > -60 && v < 80) { ext = v; extAt = now; }
            else if (type == 'E' && k.equals("int") && v > -60 && v < 80) { cabin = v; cabinAt = now; }
            else if (type == 'W' && k.equals("mv")) { wiperAt = now; Glass.moving(on, SystemClock.uptimeMillis()); }
            else if (type == 'W' && k.equals("ri")) { rearSlow = on; rearAt = now; Glass.rear(rearSlow, rearWash); }
            else if (type == 'W' && k.equals("rw")) { rearWash = on; rearAt = now; Glass.rear(rearSlow, rearWash); }
            else if (type == 'W' && k.equals("hr")) { heater = on; heaterAt = now; }
            else if (type == 'V' && k.equals("deg") && v > -1100 && v < 1100) { steer = v; steerAt = now; }
            else if (type == 'F' && k.equals("fuel") && v >= 0 && v <= 100) { fuel = Math.round(v); fuelAt = now; }
            else if (type == 'O' && k.equals("km") && v > 0) km = parseKm(kv.substring(q + 1).trim(), km);
            else if (type == 'R' && k.equals("rev")) rev = on;
            else if (type == 'S' && k.equals("can") && !on) { base = 0; rev = false; lampsAt = 0; }
        }
        if (lampLine) { base = b; lampsAt = now; }
        if (park != null) Radar.set(park, now);
        return type != 'L' && type != 'R' || lamps() != before;
    }

    /** a float has no room for 123456,7 km: keep the integer part exactly */
    private static int parseKm(String s, int old) {
        try { return (int) Double.parseDouble(s); } catch (NumberFormatException e) { return old; }
    }
}
