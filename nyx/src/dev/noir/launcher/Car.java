package dev.noir.launcher;

import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.provider.Settings;
import android.view.View;

/**
 * Car data from the CAN box, as the vendor vehicle app (com.qf.vehicle) shares it:
 * broadcast com.qf.vehicle.action.DATA_SHARE with a byte[] (type 2 = car body, 3 = doors),
 * sent only to packages listed in Settings.Global KeyAllPackages that set <pkg>KeyShare… = 1.
 * Writing those needs WRITE_SECURE_SETTINGS (granted once with adb).
 */
final class Car {
    static final String ACTION_SHARE = "com.qf.vehicle.action.DATA_SHARE";
    static final String EXTRA_SHARE = "extra_DATA_SHARE";
    static final String ACTION_SWA = "com.qf.vehicle.action.swa";

    interface Listener { void onCarChanged(boolean doorsChanged); }

    // state (static: survives the activity being recreated)
    static int speed = -1, rpm = -1;
    static float fuel = -1, odometer = -1;
    /** FL, FR, RL, RR, tailgate, bonnet */
    static final boolean[] open = new boolean[6];
    static boolean lowBeam, highBeam, fogFront, fogRear, turnL, turnR, hazard, sideLights, handbrake, belt;
    static int angle = 0;
    /** the head unit's own reverse signal, the one that brings up the rear camera */
    static boolean backcar;
    /** the head unit's reverse property (Backcar) */
    static volatile boolean camera;

    /** properties of the head unit that changed, for the diagnostic page (kept apart: broadcasts would push them out) */
    static final java.util.LinkedList<String> changes = new java.util.LinkedList<>();
    static void note(String s) {
        synchronized (changes) {
            changes.addFirst(android.text.format.DateFormat.format("HH:mm:ss", System.currentTimeMillis()) + "  " + s);
            while (changes.size() > 40) changes.removeLast();
        }
    }
    static boolean hasAngle;
    static long lastBody, lastDoors, lastAngle;
    static String lastFrame = "";

    static Listener listener;

    // ---- debug: everything the vendor apps broadcast that we can hear
    static final String[] SPY = {
            "com.qf.action.ACC_ON", "com.qf.action.ACC_OFF", "com.qf.action.READY_GO_SLEEP",
            "com.qf.action.BACKCAR_START", "com.qf.action.BACKCAR_STOP", "com.qf.action.headlight_state",
            "com.qf.action.VOLUME_CHANGED", "com.qf.action.car_volume_changed", "com.qf.action.car_backlight_changed",
            "com.qf.action.bt.call.state", "com.qf.action.BT_STATE", "com.qf.action.bt.music",
            "com.qf.action.PHONE_CALL_START", "com.qf.action.PHONE_CALL_END",
            "com.qf.action.NAVI_SOUND_START", "com.qf.action.NAVI_SOUND_STOP",
            "com.qf.vehicle.action.OriginalCarState", "com.qf.vehicle.action.RADAR", "com.qf.vehicle.action.PARKING_ASSISTANCE",
            "com.qf.vehicle.action.DOOR_WINDOW", "com.qf.vehicle.action.SHOW_CAR_WARNNING", "com.qf.vehicle.action.TEMP_STRING",
            "com.qf.vehicle.action.CAR_VOLUME", "com.qf.vehicle.action_CAN_DOOR_WINDOW" };
    static final java.util.LinkedList<String> log = new java.util.LinkedList<>();
    static final java.util.Map<String, Integer> counts = new java.util.TreeMap<>();

    static void logEvent(Intent i) {
        String a = i.getAction();
        Integer n = counts.get(a);
        counts.put(a, n == null ? 1 : n + 1);
        // speed frames arrive many times a second: keep only one in 20 in the list
        if (n != null && ACTION_SHARE.equals(a) && n % 20 != 0) {
            byte[] b = i.getByteArrayExtra(EXTRA_SHARE);
            if (b == null || b.length < 2 || b[1] == 2) return;
        }
        StringBuilder sb = new StringBuilder();
        sb.append(android.text.format.DateFormat.format("HH:mm:ss", System.currentTimeMillis())).append("  ")
                .append(a.replace("com.qf.vehicle.action.", "veh.").replace("com.qf.action.", "qf."));
        android.os.Bundle x = i.getExtras();
        if (x != null) {
            for (String k : x.keySet()) {
                Object v = x.get(k);
                sb.append("\n      ").append(k).append(" = ");
                if (v instanceof byte[]) sb.append(hex((byte[]) v, 64));
                else sb.append(String.valueOf(v));
            }
        }
        log.addFirst(sb.toString());
        while (log.size() > 60) log.removeLast();
    }

    interface AccListener { void onAcc(boolean on); }
    static AccListener accListener;
    static boolean accOn = true;

    // ---- trip computer: distance is integrated from the CAN speed (the box sends no odometer)
    static double tripKm;
    static long tripDriveMs, tripStart;
    static int tripMax;
    private static long lastSpeedAt = 0;
    private static int lastSpeed = 0;

    /** Noir's own counters since it was installed: distance, and distance and litres while the estimate ran. */
    static double totalKm, estKm, estL;

    static void integrate(int v, long now) {
        if (v < 0 || v > 300) return;
        if (tripStart == 0) tripStart = now;
        if (lastSpeedAt > 0) {
            long dt = now - lastSpeedAt;
            if (dt > 0 && dt < 3000) {   // longer gaps (box asleep, launcher paused) are skipped
                double d = (lastSpeed + v) / 2.0 * dt / 3_600_000.0;
                tripKm += d;
                double l = burn.feed(lastSpeed, v, dt / 1000.0, turning(v, now), water()) * fuelCal;
                tripFuelL += l;
                if (!Bench.active) { totalKm += d; estKm += d; estL += l; if (l > 0) learn(l); }
                if (v > 0 || lastSpeed > 0) tripDriveMs += dt;
            } else if (dt >= 3000) { burn.cut(); shape = 0; }
        }
        if (v > tripMax) tripMax = v;
        curve(v, now);
        if (chronoArmed && !Bench.active) chrono.feed(v, now);
        lastSpeed = v;
        lastSpeedAt = now;
    }

    static final Chrono chrono = new Chrono();
    static boolean chronoArmed;

    // ---- recorded run (null when none)
    static Essai essai;

    static void record(long now) {
        if (essai == null || Bench.active) return;
        boolean obd = now - Obd.lastObd < 10_000;
        float b = Obd.boostBar();
        float[] f = new float[Essai.N];
        f[Essai.SPEED] = now - speedAt() < 3000 && speed >= 0 ? speed : Float.NaN;
        f[Essai.RPM] = now - lastRpm < 3000 ? rpm : Float.NaN;
        f[Essai.BOOST] = obd && !Float.isNaN(b) ? Math.max(0f, b) : Float.NaN;
        f[Essai.AIR] = obd && Obd.maf >= 0 ? Obd.maf : Float.NaN;
        f[Essai.LOAD] = obd && Obd.load >= 0 ? Obd.load : Float.NaN;
        f[Essai.INTAKE] = obd && Obd.intake > -40 ? Obd.intake : Float.NaN;
        f[Essai.WATER] = water() > -40 ? water() : Float.NaN;
        essai.add(now, f);
    }

    // ---- live history for the charts (last ~5 min, one sample per OBD cycle)
    static final int HN = 600;
    static final long[] hT = new long[HN];
    static final float[] hRpm = new float[HN], hBoost = new float[HN], hSpeed = new float[HN], hLoad = new float[HN], hWater = new float[HN];
    static int hHead, hCount;

    static void sample(long now) {
        lastSample = now;
        boolean obd = obdFresh();
        int i = hHead;
        hT[i] = now;
        hRpm[i] = now - lastRpm < 10_000 ? rpm : Float.NaN;
        float b = obd ? Obd.boostBar() : Float.NaN;
        hBoost[i] = Float.isNaN(b) ? Float.NaN : Math.max(0f, b);
        hSpeed[i] = now - speedAt() < 10_000 ? speed : Float.NaN;
        hLoad[i] = obd && Obd.load >= 0 ? Obd.load : Float.NaN;
        hWater[i] = water() > -40 ? water() : Float.NaN;
        hHead = (hHead + 1) % HN;
        if (hCount < HN) hCount++;
    }

    // ---- speed curve of the current trip (one point per 15 s, halved when full)
    static final java.util.ArrayList<Float> tripCurve = new java.util.ArrayList<>();
    static long curveAt; static float curveSum; static int curveN; static int curveStep = 15_000;

    static void curve(int v, long now) {
        curveSum += v; curveN++;
        if (curveAt == 0) curveAt = now;
        if (now - curveAt >= curveStep) {
            tripCurve.add(curveSum / curveN);
            curveSum = 0; curveN = 0; curveAt = now;
            if (tripCurve.size() >= 240) {
                java.util.ArrayList<Float> h = new java.util.ArrayList<>();
                for (int k = 0; k + 1 < tripCurve.size(); k += 2) h.add((tripCurve.get(k) + tripCurve.get(k + 1)) / 2f);
                tripCurve.clear(); tripCurve.addAll(h);
                curveStep *= 2;
            }
        }
    }

    static void resetTrip() {
        tripCurve.clear(); curveAt = 0; curveSum = 0; curveN = 0; curveStep = 15_000;
        tripFuelL = 0;
        tripKm = 0; tripDriveMs = 0; tripMax = 0; tripStart = System.currentTimeMillis();
        lastSpeedAt = 0;
    }

    static String tripState() { return tripKm + ";" + tripDriveMs + ";" + tripStart + ";" + tripMax + ";" + tripFuelL; }

    static void loadTrip(String st) {
        if (st == null) return;
        try {
            String[] p = st.split(";");
            tripKm = Double.parseDouble(p[0]); tripDriveMs = Long.parseLong(p[1]);
            tripStart = Long.parseLong(p[2]); tripMax = Integer.parseInt(p[3]);
            if (p.length > 4) tripFuelL = Double.parseDouble(p[4]);
        } catch (Exception ignored) {}
    }

    /** Speed from the unit's GPS, used when the CAN box sends none (W203 + LZ box). */
    static long lastGps;
    static boolean speedFromGps;

    static long lastRpm;
    static String speedSource = "";

    // ---- the car's own CAN, through the ESP32: comes before everything else
    static long lastCan, lastSample;
    /** 0 P, 1 R, 2 N, 3 D, -1 not told */
    private static int lever = -1, canWater = Integer.MIN_VALUE, canRange = -1;
    private static float canVolts = -1;

    static boolean canFresh() { return System.currentTimeMillis() - lastCan < 3000; }
    static boolean obdFresh() { return System.currentTimeMillis() - Obd.lastObd < 10_000; }

    static void can(java.util.Map<String, Float> m) {
        long now = System.currentTimeMillis();
        lastCan = now;
        Float v = m.get("v"), r = m.get("rpm"), w = m.get("eau"), u = m.get("volt"), g = m.get("g"), h = m.get("hand"), a = m.get("range");
        canWater = w == null ? Integer.MIN_VALUE : Math.round(w);
        canVolts = u == null ? -1 : u;
        canRange = a == null ? -1 : Math.round(a);
        lever = g == null ? -1 : Math.round(g);
        if (h != null) handbrake = h > 0.5f;
        if (r != null) { rpm = Math.round(r); lastRpm = now; }
        if (v != null) {
            speed = Math.round(v);
            speedFromGps = false;
            speedSource = "CAN";
            lastCanSpeed = now;
            integrate(speed, now);
            if (r != null) updateGear(speed, rpm);
        }
        if (!obdFresh()) {
            fuelLh = r == null ? -1 : rpm == 0 ? 0 : burn.rate < 0 ? -1 : (float) burn.rate * fuelCal;
            shapeAt = 0;
            if (now - lastSample >= 500) sample(now);
        }
        record(now);
        if (listener != null) listener.onCarChanged(false);
    }

    /** water in °C, MIN_VALUE when unknown */
    static int water() { return canFresh() && canWater > -41 ? canWater : obdFresh() ? Obd.coolant : Integer.MIN_VALUE; }
    /** at the battery, -1 when unknown */
    static float volts() { return canFresh() && canVolts > 0 ? canVolts : obdFresh() ? Obd.volts : -1; }
    /** the range the car itself works out, km, -1 when unknown */
    static int range() { return canFresh() ? canRange : -1; }
    static boolean fuelKnown() { return fuelLh >= 0 && (obdFresh() || canFresh()); }

    /** the lever as the car tells it, with the gear worked out in D; "--" when unknown */
    static String gearName() {
        long now = System.currentTimeMillis();
        String d = gear > 0 ? "D" + gear : "D";
        if (canFresh() && lever >= 0) return lever == 3 ? speed >= 5 ? d : "D" : "PRN".substring(lever, lever + 1);
        if (!obdFresh() || now - lastRpm >= 10_000) return "--";
        return speed < 5 ? rpm > 0 ? "N/P" : "--" : d;
    }

    /** From the OBD dongle: preferred over GPS (exact and instant). */
    static void obd(int kmh, int r) {
        long now = System.currentTimeMillis();
        if (canFresh()) { kmh = -1; r = now - lastRpm < 3000 ? rpm : r; }
        if (r >= 0) { rpm = r; lastRpm = now; updateFuel(r, now); }
        sample(now);
        if (kmh >= 0 && now - lastBody > 3000) {
            speed = kmh;
            speedFromGps = false;
            speedSource = "OBD";
            lastObdSpeed = now;
            integrate(kmh, now);
            if (r >= 0) updateGear(kmh, r);
        }
        record(now);
        if (listener != null) listener.onCarChanged(false);
    }

    static long lastObdSpeed, lastCanSpeed;

    // ---- gear (722.6 five-speed auto): engine rpm per km/h = K x gear ratio, K learned in top gear
    static final float[] GEARS = { 3.932f, 2.408f, 1.486f, 1.0f, 0.830f };
    /** rpm per (km/h x gear ratio): axle 2.65 and ~1.99 m tyres to start with, refined on the road. */
    static float gearK = 22.2f;
    static int gear;          // 1..5, 0 = unknown (stopped, converter slipping)
    private static int gearCand, gearSeen;

    static void updateGear(int kmh, int r) {
        if (kmh < 8 || r < 400) { gear = 0; gearSeen = 0; return; }
        float ratio = r / (float) kmh;
        // steady fast cruising is 5th with the converter locked: learn K from it
        if (kmh >= 85) {
            float k5 = ratio / GEARS[4];
            if (k5 > gearK * 0.8f && k5 < gearK * 1.25f) gearK = gearK * 0.98f + k5 * 0.02f;
        }
        int best = 0;
        double err = 9;
        for (int g = 0; g < 5; g++) {
            double e = Math.abs(Math.log(ratio / (gearK * GEARS[g])));
            if (e < err) { err = e; best = g + 1; }
        }
        if (err > Math.log(1.16)) best = 0;   // between ratios: shifting or converter slip
        if (best == gearCand) gearSeen++; else { gearCand = best; gearSeen = 1; }
        if (gearSeen >= 2) gear = best;
    }

    // ---- fuel: this diesel has no fuel-rate PID. The litres come from Burn (what moving the car takes), with the OBD or with
    // the GPS alone; the figure of the moment follows the load, which sees the slopes, held to the same average.
    static float fuelCal = 1.0f;
    static float fuelLh = -1;
    static double tripFuelL;
    private static final Burn burn = new Burn();
    private static long shapeAt;
    /** litres of the open stretch as the load tells them, then both over the last kilometres */
    private static double shape, byLoad = 0.25, byBurn = 0.40;

    /** Engine speed now: read, or the one of the gear it must be in. */
    private static double turning(int v, long now) { return now - lastRpm < 3000 ? rpm : Burn.guess(v, gearK, GEARS); }

    private static void learn(double litres) {
        if (shape > 0 && lastSpeed > 3) {
            byLoad = byLoad * 0.995 + shape;
            byBurn = byBurn * 0.995 + litres / fuelCal;
        }
        shape = 0;
    }

    static void updateFuel(int r, long now) {
        int ld = Obd.load;
        if (r <= 0 || ld < 0) { fuelLh = r == 0 ? 0 : -1; shapeAt = 0; return; }
        // injections/s x quantity per stroke, the load being ~44 % at idle; overrun = nothing
        float l = ld / 100f;
        float q = 6f + 44f * Math.max(0f, Math.min(1f, (l - 0.44f) / 0.56f));
        if (r > 1100 && l < 0.30f) q = 0f;
        float lh = r * 2f / 60f * q * 3600f / 1e6f / 0.835f;   // mg -> kg/h -> L/h
        if (shapeAt > 0 && now - shapeAt < 5000) shape += lh * (now - shapeAt) / 3_600_000.0;
        shapeAt = now;
        fuelLh = fuelCal * (speed < 3 ? (float) Burn.idle(r, water()) : lh * (float) Math.max(0.6, Math.min(3, byBurn / byLoad)));
    }

    /** L/100 km right now, or -1 when stopped. */
    static float fuelL100() { return speed >= 5 && fuelLh >= 0 ? fuelLh * 100f / speed : -1; }

    static float tripL100() { return tripKm >= 1 ? (float) (tripFuelL * 100 / tripKm) : -1; }

    static void gpsSpeed(int kmh) {
        long now = System.currentTimeMillis();
        if (now - lastBody < 3000 || now - lastObdSpeed < 3000 || now - lastCanSpeed < 3000) return;   // CAN / OBD speed wins
        speed = kmh;
        speedFromGps = true;
        speedSource = "GPS";
        lastGps = now;
        integrate(kmh, now);
        if (listener != null) listener.onCarChanged(false);
    }

    /** When the current speed value was last updated (CAN or GPS). */
    static long speedAt() { return Math.max(Math.max(lastBody, lastGps), Math.max(lastObdSpeed, lastCanSpeed)); }

    static int avgSpeed() { return tripDriveMs < 60_000 ? 0 : (int) Math.round(tripKm / (tripDriveMs / 3_600_000.0)); }

    static final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            try { logEvent(i); } catch (Exception ignored) {}
            if ("com.qf.action.ACC_ON".equals(i.getAction()) || "com.qf.action.ACC_OFF".equals(i.getAction())) {
                accOn = "com.qf.action.ACC_ON".equals(i.getAction());
                if (!accOn && backcar) { backcar = false; if (listener != null) listener.onCarChanged(false); }
                if (accListener != null) accListener.onAcc(accOn);
                return;
            }
            if ("com.qf.action.BACKCAR_START".equals(i.getAction()) || "com.qf.action.BACKCAR_STOP".equals(i.getAction())) {
                backcar = "com.qf.action.BACKCAR_START".equals(i.getAction());
                if (backcar && Bench.active && Bench.demo < 0) Bench.stop();   // the real gearbox wins over a forgotten test
                if (listener != null) listener.onCarChanged(false);
                return;
            }
            if (!ACTION_SWA.equals(i.getAction()) && !ACTION_SHARE.equals(i.getAction())) return;
            if (ACTION_SWA.equals(i.getAction())) {
                angle = i.getIntExtra("extra_angle", 0);
                hasAngle = true;
                lastAngle = System.currentTimeMillis();
                if (listener != null) listener.onCarChanged(false);
                return;
            }
            byte[] b = i.getByteArrayExtra(EXTRA_SHARE);
            if (b == null || b.length < 3) return;
            lastFrame = hex(b, 12);
            if (b[1] == 2 && b.length >= 11) {
                highBeam = bit(b[2], 7); lowBeam = bit(b[2], 6); fogFront = bit(b[2], 5); fogRear = bit(b[2], 4);
                turnR = bit(b[2], 3); turnL = bit(b[2], 2); hazard = bit(b[2], 1);
                sideLights = bit(b[3], 7);
                belt = bit(b[5], 3);
                handbrake = bit(b[6], 4);
                if (!canFresh()) {
                    speedFromGps = false;
                    speedSource = "";
                    speed = u16(b, 7);
                    rpm = u16(b, 9);
                    lastRpm = System.currentTimeMillis();
                    integrate(speed, System.currentTimeMillis());
                }
                if (b.length >= 18) {
                    fuel = u16(b, 11) / 10f;
                    odometer = (((b[15] & 255) << 16) | ((b[16] & 255) << 8) | (b[17] & 255)) / 10f;
                }
                lastBody = System.currentTimeMillis();
                if (listener != null) listener.onCarChanged(false);
            } else if (b[1] == 3) {
                boolean changed = false;
                boolean[] to = Bench.active ? Bench.real : open;
                for (int k = 0; k < 6; k++) {
                    boolean o = bit(b[2], 7 - k);
                    changed |= to[k] != o;
                    to[k] = o;
                }
                // a real door moves: the car is right, a forgotten test bench must not hide it
                if (changed && Bench.active && Bench.demo < 0) Bench.stop();
                lastDoors = System.currentTimeMillis();
                if (!Bench.active) OverDoors.heard(open);
                if (listener != null) listener.onCarChanged(true);
            }
        }
    };

    static boolean bit(byte v, int n) { return ((v >> n) & 1) == 1; }
    static int u16(byte[] b, int i) { return ((b[i] & 255) << 8) | (b[i + 1] & 255); }

    static String hex(byte[] b, int max) {
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < Math.min(b.length, max); k++) sb.append(String.format("%02X ", b[k] & 255));
        return sb.toString().trim();
    }

    static void register(Context c) {
        IntentFilter f = new IntentFilter(ACTION_SHARE);
        for (String a : SPY) f.addAction(a);
        f.addAction(ACTION_SWA);
        c.registerReceiver(receiver, f);
    }

    static void unregister(Context c) {
        try { c.unregisterReceiver(receiver); } catch (Exception ignored) {}
    }

    /** Asks the vehicle app to share with us. False when Noir lacks WRITE_SECURE_SETTINGS. */
    /** Ask the vendor vehicle app (com.qf.vehicle) not to pop up its door window while Noir shows the doors.
     *  It checks Settings.Global "<pkg>KeyIfHideDoorView" for every package in KeyAllPackages. */
    static void hideVendorDoorPopup(Context c, boolean hide) {
        try {
            Settings.Global.putInt(c.getContentResolver(), c.getPackageName() + "KeyIfHideDoorView", hide ? 1 : 0);
        } catch (Exception ignored) {}
    }

    static boolean enableSharing(Context c) {
        ContentResolver r = c.getContentResolver();
        String pkg = c.getPackageName();
        try {
            String all = Settings.Global.getString(r, "KeyAllPackages");
            if (all == null || all.isEmpty()) all = pkg;
            else if (!("," + all + ",").contains("," + pkg + ",")) all = all + "," + pkg;
            Settings.Global.putString(r, "KeyAllPackages", all);
            Settings.Global.putInt(r, pkg + "KeyShareCarbodyState", 1);
            Settings.Global.putInt(r, pkg + "KeyShareDoorWindow", 1);
            return true;
        } catch (SecurityException e) {
            return sharingEnabled(c);
        }
    }

    static boolean sharingEnabled(Context c) {
        ContentResolver r = c.getContentResolver();
        String pkg = c.getPackageName();
        String all = Settings.Global.getString(r, "KeyAllPackages");
        return all != null && ("," + all + ",").contains("," + pkg + ",")
                && Settings.Global.getInt(r, pkg + "KeyShareCarbodyState", 0) == 1
                && Settings.Global.getInt(r, pkg + "KeyShareDoorWindow", 0) == 1;
    }

    static boolean anyOpen() {
        for (boolean o : open) if (o) return true;
        return false;
    }

    static String openSummary() {
        String[] names = { "porte avant gauche", "porte avant droite", "porte arrière gauche", "porte arrière droite", "hayon", "capot" };
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < 6; k++) if (open[k]) sb.append(sb.length() == 0 ? "" : ", ").append(names[k]);
        if (sb.length() == 0) return "Tout est fermé";
        return Character.toUpperCase(sb.charAt(0)) + sb.substring(1) + (countOpen() > 1 ? " ouverts" : (open[0] || open[1] || open[2] || open[3] ? " ouverte" : " ouvert"));
    }

    static int countOpen() {
        int n = 0;
        for (boolean o : open) if (o) n++;
        return n;
    }

    /** Headlights on (MCU property / broadcast, or CAN low beam); set by the activity. */
    static boolean headlights;

    static boolean turnLeftNow() { return Lamps.has(Lamps.LEFT); }
    static boolean turnRightNow() { return Lamps.has(Lamps.RIGHT); }

    /**
     * Top view of the W203 estate (proportions taken from the blueprint, drawn by hand):
     * headlights light up with a beam, tail lights glow, indicators blink, open doors,
     * bonnet and tailgate show in the accent colour. Coordinates: x in body widths from
     * the centre line, y in body lengths from the nose.
     */
    static final class TopView extends View {
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path p = new Path();
        float cx, top, W, L;
        boolean small;

        TopView(Context c) {
            super(c);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeJoin(Paint.Join.ROUND);
            line.setStrokeCap(Paint.Cap.ROUND);
        }

        float X(float nx) { return cx + nx * W; }
        float Y(float ny) { return top + ny * L; }
        void m(float x, float y) { p.moveTo(X(x), Y(y)); }
        void l(float x, float y) { p.lineTo(X(x), Y(y)); }
        void q(float x1, float y1, float x, float y) { p.quadTo(X(x1), Y(y1), X(x), Y(y)); }

        // Rendered from the 3D model by tools/car3d/layers.py, with light masks.
        static android.graphics.Bitmap bmp, headM, tailM;
        static final float IMG_Y0 = 42f, IMG_LEN = 675f, IMG_CX = 188.5f, RATIO = 675f / 255f;
        static final float FD0 = 0.345f, FD1 = 0.545f, RD1 = 0.76f;
        final Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        static android.graphics.Bitmap load(Context c, String n) {
            try (java.io.InputStream in = c.getAssets().open("car/" + n)) {
                return android.graphics.BitmapFactory.decodeStream(in);
            } catch (Exception e) { return null; }
        }

        @Override protected void onDraw(Canvas c) {
            if (bmp == null) {
                bmp = load(getContext(), "car_top.png");
                headM = load(getContext(), "car_top_head.png");
                tailM = load(getContext(), "car_top_tail.png");
                if (bmp == null) return;
            }
            float vw = getWidth(), vh = getHeight();
            small = vh < Ui.u(260);
            L = Math.min(vh * (small ? 0.9f : 0.80f), vw / 1.8f * RATIO);
            W = L / RATIO;
            cx = vw / 2f;
            top = (vh - L) / 2f + (small ? 0 : L * 0.07f);
            int acc = Ui.ACCENT;
            float sw = Math.max(1.5f, W * 0.012f);
            long t = android.os.SystemClock.uptimeMillis();
            boolean blinkOn = (t / 380) % 2 == 0;
            boolean tl = turnLeftNow(), tr = turnRightNow();
            android.graphics.Shader.TileMode CL = android.graphics.Shader.TileMode.CLAMP;

            // headlight beams in front of the car
            if ((Lamps.has(Lamps.LOW) || Lamps.has(Lamps.HIGH)) && !small) {
                for (int sg = -1; sg <= 1; sg += 2) {
                    float hx = X(sg * 0.35f), hy = Y(0.04f);
                    fill.setShader(new android.graphics.RadialGradient(hx, hy, L * (Lamps.has(Lamps.HIGH) ? 0.26f : 0.18f),
                            Ui.isLight ? 0x6690B8FF : 0x88D8E8FF, 0x00D8E8FF, CL));
                    p.reset();
                    p.moveTo(hx - sg * W * 0.08f, hy);
                    float far = Lamps.has(Lamps.HIGH) ? -0.25f : -0.17f;
                    p.lineTo(X(sg * 0.02f), Y(far));
                    p.lineTo(X(sg * 0.74f), Y(far + 0.02f));
                    p.lineTo(hx + sg * W * 0.08f, hy);
                    p.close();
                    c.drawPath(p, fill);
                    fill.setShader(null);
                }
            }
            // tail light glow behind
            if (headlights) {
                for (int sg = -1; sg <= 1; sg += 2) {
                    float tx = X(sg * 0.37f), ty = Y(0.97f), rr = W * (small ? 0.35f : 0.5f);
                    fill.setShader(new android.graphics.RadialGradient(tx, ty, rr, 0x99FF2A1E, 0x00FF2A1E, CL));
                    c.drawCircle(tx, ty, rr, fill);
                    fill.setShader(null);
                }
            }

            // the car itself
            float k = L / IMG_LEN;
            RectF dst = new RectF(cx - IMG_CX * k, top - IMG_Y0 * k, 0, 0);
            dst.right = dst.left + bmp.getWidth() * k;
            dst.bottom = dst.top + bmp.getHeight() * k;
            bp.setColorFilter(null);
            c.drawBitmap(bmp, null, dst, bp);
            if (headlights) {
                if (headM != null) {
                    bp.setColorFilter(new android.graphics.PorterDuffColorFilter(0xFFE8F2FF, android.graphics.PorterDuff.Mode.SRC_IN));
                    c.drawBitmap(headM, null, dst, bp);
                }
                if (tailM != null) {
                    bp.setColorFilter(new android.graphics.PorterDuffColorFilter(0xFFFF3B2E, android.graphics.PorterDuff.Mode.SRC_IN));
                    c.drawBitmap(tailM, null, dst, bp);
                }
                bp.setColorFilter(null);
            }

            // bonnet / tailgate open: accent tint
            if (open[5]) {
                p.reset();
                m(0, 0.012f); q(0.33f, 0.012f, 0.44f, 0.05f); q(0.48f, 0.12f, 0.46f, 0.25f); q(0, 0.24f, -0.46f, 0.25f);
                q(-0.48f, 0.12f, -0.44f, 0.05f); q(-0.33f, 0.012f, 0, 0.012f); p.close();
                fill.setColor(acc); fill.setAlpha(110); c.drawPath(p, fill); fill.setAlpha(255);
                line.setStyle(Paint.Style.STROKE); line.setColor(acc); line.setStrokeWidth(sw * 1.6f); c.drawPath(p, line);
            }
            if (open[4]) {
                p.reset(); m(-0.36f, 0.86f); l(0.36f, 0.86f); l(0.40f, 1.06f); q(0, 1.075f, -0.40f, 1.06f); p.close();
                fill.setColor(acc); fill.setAlpha(110); c.drawPath(p, fill); fill.setAlpha(255);
                line.setColor(acc); line.setStrokeWidth(sw * 1.6f); c.drawPath(p, line);
            }

            // doors (front ones carry the mirror), hinged at their front edge
            door(c, -1, FD0, FD1, true, open[0], acc, sw);
            door(c, 1, FD0, FD1, true, open[1], acc, sw);
            door(c, -1, FD1, RD1, false, open[2], acc, sw);
            door(c, 1, FD1, RD1, false, open[3], acc, sw);

            // indicators: front corners, mirrors, rear corners
            for (int sg = -1; sg <= 1; sg += 2) {
                if (!((sg < 0 ? tl : tr) && blinkOn)) continue;
                float[][] spots = { { 0.43f, 0.06f }, { 0.40f, 0.955f }, { 0.58f, 0.37f } };
                for (int i = 0; i < spots.length; i++) {
                    if (i == 2 && open[sg < 0 ? 0 : 1]) continue;
                    float ix = X(sg * spots[i][0]), iy = Y(spots[i][1]), rr = W * 0.16f;
                    fill.setShader(new android.graphics.RadialGradient(ix, iy, rr, 0xCCFF9A1F, 0x00FF9A1F, CL));
                    c.drawCircle(ix, iy, rr, fill);
                    fill.setShader(null);
                    fill.setColor(0xFFFFB347);
                    c.drawCircle(ix, iy, W * 0.03f, fill);
                }
            }
            if (tl || tr) postInvalidateDelayed(190);
        }

        private void door(Canvas c, int sg, float y0, float y1, boolean mirror, boolean isOpen, int acc, float sw) {
            if (!isOpen) return;
            float hx = X(sg * 0.49f), hy = Y(y0), len = (y1 - y0) * L, th = W * 0.065f;
            // hide the folded body mirror, the door below carries it
            if (mirror) {
                fill.setColor(Ui.CARD);
                c.drawRect(Math.min(X(sg * 0.51f), X(sg * 0.66f)), Y(0.335f), Math.max(X(sg * 0.51f), X(sg * 0.66f)), Y(0.41f), fill);
            }
            // the opening left in the body
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeCap(Paint.Cap.ROUND);
            line.setColor(0xFF050505); line.setStrokeWidth(W * 0.05f);
            c.drawLine(hx - sg * W * 0.02f, hy + len * 0.04f, hx - sg * W * 0.02f, hy + len * 0.96f, line);
            line.setColor(acc); line.setStrokeWidth(sw * 1.4f);
            c.drawLine(hx, hy, hx, hy + len, line);
            c.save();
            c.rotate(-sg * 38f, hx, hy);
            RectF r = new RectF(Math.min(hx, hx + sg * th), hy, Math.max(hx, hx + sg * th), hy + len);
            fill.setShader(new android.graphics.LinearGradient(r.left, 0, r.right, 0,
                    sg < 0 ? 0xFF8E9196 : 0xFFD9DCE0, sg < 0 ? 0xFFD9DCE0 : 0xFF8E9196, android.graphics.Shader.TileMode.CLAMP));
            c.drawRoundRect(r, th / 2, th / 2, fill);
            fill.setShader(null);
            line.setColor(acc); line.setStrokeWidth(sw * 1.4f);
            c.drawRoundRect(r, th / 2, th / 2, line);
            if (mirror) {
                p.reset();
                float my = hy + L * 0.02f, mx = hx + sg * th;
                p.moveTo(mx, my); p.lineTo(mx + sg * W * 0.09f, my + L * 0.015f);
                p.quadTo(mx + sg * W * 0.11f, my + L * 0.03f, mx + sg * W * 0.07f, my + L * 0.034f);
                p.lineTo(mx, my + L * 0.026f); p.close();
                fill.setColor(0xFFC4C7CC); c.drawPath(p, fill);
                line.setStrokeWidth(sw); c.drawPath(p, line);
            }
            c.restore();
        }
    }
}
