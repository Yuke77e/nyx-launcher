package dev.noir.launcher;

import android.os.SystemClock;

/**
 * Test bench: plays the ESP32, the doors, the speed and the weather while the real ones are missing.
 * Lights and values are written as the ESP32's own text lines and go through Esp.parse, so the whole path is tested.
 * The trip computer, the journal and the OBD values are never fed with these numbers.
 */
final class Bench {
    static final long MAX_MS = 10 * 60_000L;
    static volatile boolean active;
    static long until;

    static final String[] LAMP_NAMES = { "Veilleuses", "Croisement", "Plein phare", "Antibr. avant", "Antibr. arrière", "Cligno gauche", "Cligno droit", "Recul", "Freins" };
    static final int[] LAMP_BITS = { Lamps.PARK, Lamps.LOW, Lamps.HIGH, Lamps.FOG_F, Lamps.FOG_R, Lamps.LEFT, Lamps.RIGHT, Lamps.REVERSE, Lamps.BRAKE };
    static final String[] DOOR_NAMES = { "Porte AV G", "Porte AV D", "Porte AR G", "Porte AR D", "Coffre", "Capot" };
    static final int[] SPEEDS = { 0, 10, 30, 50, 90, 130 };
    static final String[] SCENES = { "Réel", "Studio", "Pluie", "Gel", "Neige", "Nuit", "Coucher soleil" };
    static final float[] EXT = { 21f, 9f, 2.5f, -5f };
    static final int[] STEER = { 480, 180, 0, -180, -480 };
    static final String[] STEER_NAMES = { "À fond à gauche", "Gauche", "Droit", "Droite", "À fond à droite" };
    static final int[] CABIN = { 0, 10, 21 };
    static final String[] WIPERS = { "Arrêt", "Un coup", "Intermittent", "Lent", "Rapide" };
    static final String[] REAR = { "Arrêt", "Intermittent", "Lavage" };
    static final int[] FUEL = { 100, 50, 8 };

    static int lamps, speed, scene, fuel, cabin, wiper, rear, steer;
    private static long strokeAt;      // last stroke of the pretended wipers      // scene 0 = the real weather
    static float ext;
    static final boolean[] real = new boolean[6];      // what the car says while the bench holds the doors
    private static int kmBefore = -1;

    static void start() {
        if (active) return;
        lamps = 0; radar = 0; travel = motion = 0; light = 0; drops = 0; speed = 0; scene = 0; ext = 9f; fuel = 50; cabin = 0; wiper = 0; rear = 0; steer = 0; strokeAt = 0; demo = -1;
        Glass.hold();
        System.arraycopy(Car.open, 0, real, 0, 6);
        kmBefore = Esp.km;
        until = SystemClock.uptimeMillis() + MAX_MS;
        active = true;
    }

    static void stop() {
        if (!active) return;
        active = false; demo = -1;
        System.arraycopy(real, 0, Car.open, 0, 6);
        Esp.reset(kmBefore);
        Glass.release();
    }

    /** Called a few times a second while active; false once it has ended. */
    static boolean tick() {
        if (!active) return false;
        long now = SystemClock.uptimeMillis();
        if (now > until) { stop(); return false; }
        if (demo >= 0 && now >= demoNext) demoStep(now);
        // indicators flash on the bus as they do in the car
        boolean flash = (now / 380) % 2 == 0;
        park(now);
        for (String l : lines(flash)) Esp.parse(l, true);
        return true;
    }

    /** The ESP32's messages for the current state. */
    static String[] lines(boolean flash) {
        return new String[] {
                "S:can=1", parking(),
                "U:nt=" + (light == 1 ? 1 : 0) + ",dk=0,tu=" + (light == 2 ? 1 : 0), "W:rs=" + DROP_LEVEL[drops],
                "L:hb=" + b(Lamps.HIGH) + ",lb=" + b(Lamps.LOW) + ",ff=" + b(Lamps.FOG_F) + ",rf=" + b(Lamps.FOG_R)
                        + ",tl=" + (flash ? b(Lamps.LEFT) : 0) + ",tr=" + (flash ? b(Lamps.RIGHT) : 0)
                        + ",pk=" + b(Lamps.PARK) + ",br=" + b(Lamps.BRAKE),
                "R:rev=" + b(Lamps.REVERSE), "E:ext=" + ext + ",int=" + cabin, "W:mv=" + (wiping() ? 1 : 0) + ",hr=" + (cabin > 0 ? 1 : 0) + ",ri=" + (rear == 1 ? 1 : 0) + ",rw=" + (rear == 2 ? 1 : 0), "V:deg=" + steer, "F:fuel=" + fuel, "O:km=312345" };
    }

    /** New surroundings start from a car that has not been wiped nor heated. */
    static void setScene(int s) { if (s != scene) { scene = s; Glass.fresh(); } }

    /** index in WIPERS */
    static void setWiper(int w) { wiper = w; strokeAt = 0; }

    /** Blades away from rest, as the car would report them. */
    private static boolean wiping() {
        long now = SystemClock.uptimeMillis(), every = wiper == 2 ? 5000 : wiper == 3 ? 1500 : 1000;
        if (wiper == 0) return false;
        if (strokeAt == 0 || wiper != 1 && now - strokeAt >= every) strokeAt = now;
        return now - strokeAt < (wiper == 4 ? 500 : 750);
    }

    private static int b(int bit) { return (lamps & bit) != 0 ? 1 : 0; }

    static void toggleLamp(int i) {
        demo = -1;
        int bit = LAMP_BITS[i];
        lamps ^= bit;
        // same logic as the switch: dipped needs side lights, main beam needs dipped
        if ((lamps & bit) != 0) {
            if (bit == Lamps.LOW || bit == Lamps.FOG_F || bit == Lamps.FOG_R) lamps |= Lamps.PARK;
            if (bit == Lamps.HIGH) lamps |= Lamps.PARK | Lamps.LOW;
        } else {
            if (bit == Lamps.PARK) lamps &= ~(Lamps.LOW | Lamps.HIGH | Lamps.FOG_F | Lamps.FOG_R);
            if (bit == Lamps.LOW) lamps &= ~Lamps.HIGH;
        }
    }

    // ---- automatic demo: everything one after the other
    static int demo = -1;
    /** windscreen sensor: 0 day, 1 night, 2 tunnel; rain sensor: wiper level it asks for */
    static int light, drops;
    static final String[] LIGHT = { "Jour", "Nuit", "Tunnel" }, DROPS = { "Sec", "Bruine", "Pluie", "Averse" };
    static final int[] DROP_LEVEL = { 0, 3, 7, 12 };
    /** parking obstacle of the test: 0 none, 1 in front, 2 behind */
    static int radar;
    private static long radarAt;
    static final String[] RADAR = { "Aucun obstacle", "Obstacle devant", "Obstacle derrière" };
    static void setRadar(int r) {
        if (r != radar) { lamps &= ~Lamps.BRAKE; if (radar == 2) lamps &= ~Lamps.REVERSE; }
        radar = r; radarAt = SystemClock.uptimeMillis(); travelBase = 0; cycle = 0;
    }

    /*
     * The car drives up to a post that stays where it is: 1,9 m away at 1,6 km/h, it brakes when the sensors
     * turn red and stops at 25 cm. Everything follows from the time alone, so that road, post and arcs agree at
     * every frame.
     */
    static final float FROM = 1.90f, RED = Radar.NEAR / 100f, STOP = 0.25f, PACE = 1.6f / 3.6f, CYCLE = 10f;

    /** metres to the post, t seconds into an approach */
    static float ahead(float t) {
        float cruise = (FROM - RED) / PACE, brake = 2f * (RED - STOP) / PACE;
        if (t < cruise) return FROM - PACE * t;
        float u = Math.min(brake, t - cruise);
        return RED - PACE * u + PACE * u * u / (2f * brake);
    }

    /** metres per second at that moment */
    static float pace(float t) {
        float cruise = (FROM - RED) / PACE, brake = 2f * (RED - STOP) / PACE;
        return t < cruise ? PACE : Math.max(0f, PACE * (1f - (t - cruise) / brake));
    }

    /** metres of road gone by (negative in reverse) and speed (m/s, negative in reverse), as of the last park() */
    static volatile float travel, motion;
    private static float travelBase;
    private static int cycle;

    /** Moves the car to where it is now: sensors, brake lights, road. */
    static synchronized void park(long now) {
        if (!active || radar == 0) return;
        float since = (now - radarAt) / 1000f, t = since % CYCLE, way = radar == 1 ? 1f : -1f;
        int c = (int) (since / CYCLE);
        if (c != cycle) { travelBase = (travelBase + way * (FROM - STOP) * (c - cycle)) % (Car3DView.ROAD * 100f); cycle = c; }
        float d = ahead(t), v = pace(t);
        travel = travelBase + way * (FROM - d);
        motion = way * v;
        speed = v > 0.02f ? 2 : 0;
        if (d <= RED + 0.001f) lamps |= Lamps.BRAKE; else lamps &= ~Lamps.BRAKE;
        if (radar == 2) lamps |= Lamps.REVERSE;
        int near = Math.round(d * 100);
        int[] z = { -1, -1, -1, -1, -1, -1, -1, -1 };
        int k = radar == 1 ? 0 : 4;
        z[k] = near + 90; z[k + 1] = near + 40; z[k + 2] = near + 8; z[k + 3] = near;
        Radar.set(z, SystemClock.elapsedRealtime());
    }

    private static String parking() {
        if (radar == 0) return "P:none=0";
        StringBuilder s = new StringBuilder("P:");
        for (int k = 0; k < 8; k++) {
            int d = Radar.cm(k, SystemClock.elapsedRealtime());
            if (d >= 0) s.append(Radar.KEYS[k]).append('=').append(d).append(',');
        }
        return s.length() > 2 ? s.toString() : "P:none=0";
    }
    static boolean hello;      // set when a greeting must be played
    private static long demoNext;
    private static final int P = Lamps.PARK, C = Lamps.PARK | Lamps.LOW;
    /** caption, lamps, door (-1 none), speed, scene, seconds, then if needed: wipers (index in WIPERS), cabin temperature, steering wheel, rear wiper (index in REAR) */
    private static final Object[][] DEMO = {
            { "Accueil au contact", 0, -1, 0, 0, 6 },
            { "Veilleuses", P, -1, 0, 0, 3 }, { "Croisement", C, -1, 0, 0, 3 }, { "Plein phare", C | Lamps.HIGH, -1, 0, 0, 3 },
            { "Antibrouillards", C | Lamps.FOG_F | Lamps.FOG_R, -1, 0, 0, 3 },
            { "Clignotant gauche", Lamps.LEFT, -1, 0, 0, 4 }, { "Clignotant droit", Lamps.RIGHT, -1, 0, 0, 4 },
            { "Warnings", Lamps.LEFT | Lamps.RIGHT, -1, 0, 0, 4 },
            { "Porte avant gauche", 0, 0, 0, 0, 4 }, { "Porte avant droite", 0, 1, 0, 0, 4 },
            { "Porte arrière gauche", 0, 2, 0, 0, 4 }, { "Porte arrière droite", 0, 3, 0, 0, 4 },
            { "Coffre", P, 4, 0, 0, 5 }, { "Freins", P | Lamps.BRAKE, 4, 0, 0, 3 }, { "Capot", 0, 5, 0, 0, 5 }, { "Tout fermé", 0, -1, 0, 0, 4 },
            { "Volant à gauche", C, -1, 0, 0, 4, 0, 0, 480 }, { "Volant à droite", C, -1, 0, 0, 4, 0, 0, -480 },
            { "50 km/h", C, -1, 50, 0, 6 }, { "130 km/h", C, -1, 130, 0, 6 }, { "Marche arrière", C | Lamps.REVERSE, -1, 6, 0, 5 },
            { "Radars avant", C, -1, 6, 0, 10, 0, 0, 0, 0, 1 }, { "Radars arrière", C | Lamps.REVERSE, -1, 4, 0, 10, 0, 0, 0, 0, 2 },
            { "Capteur : tunnel", 0, -1, 30, 0, 7, 0, 0, 0, 0, 0, 2 }, { "Capteur : sortie du tunnel", 0, -1, 30, 0, 5 },
            { "Capteur de pluie : averse", C, -1, 30, 0, 8, 0, 0, 0, 0, 0, 0, 3 },
            { "Pluie, essuie-glaces intermittents", C, -1, 0, 2, 9, 2 }, { "Pluie, 50 km/h, essuie-glaces", C, -1, 50, 2, 7, 3 },
            { "Pluie, essuie-glace arrière", C, -1, 0, 2, 9, 3, 0, 0, 1 },
            { "Gel", 0, -1, 0, 3, 4 }, { "Dégivrage, habitacle à 21 °C", 0, -1, 0, 3, 16, 0, 21 },
            { "Neige", C, -1, 0, 4, 5 }, { "Neige : un coup d'essuie-glace", C, -1, 0, 4, 6, 1 }, { "Neige, essuie-glaces lents", C, -1, 0, 4, 6, 3 },
            { "Nuit", C, -1, 0, 5, 5 }, { "Coucher de soleil", 0, -1, 0, 6, 5 } };

    static void startDemo() { demo = -1; demoStep(SystemClock.uptimeMillis()); }

    /** The rear wiper can only be seen from behind. */
    static boolean showsRear() { return active && demo >= 0 && rear > 0; }

    static String demoText() { return demo < 0 ? null : (demo + 1) + "/" + DEMO.length + " · " + DEMO[demo][0]; }

    private static void demoStep(long now) {
        demo++;
        if (demo >= DEMO.length) { stop(); return; }      // over: back to the real car
        Object[] d = DEMO[demo];
        lamps = (Integer) d[1];
        for (int k = 0; k < 6; k++) Car.open[k] = k == (Integer) d[2];
        speed = (Integer) d[3];
        setScene((Integer) d[4]);
        setWiper(d.length > 6 ? (Integer) d[6] : 0);
        cabin = d.length > 7 ? (Integer) d[7] : 0;
        steer = d.length > 8 ? (Integer) d[8] : 0;
        rear = d.length > 9 ? (Integer) d[9] : 0;
        setRadar(d.length > 10 ? (Integer) d[10] : 0);
        light = d.length > 11 ? (Integer) d[11] : 0;
        drops = d.length > 12 ? (Integer) d[12] : 0;
        hello = demo == 0;
        demoNext = now + (Integer) d[5] * 1000L;
        until = now + MAX_MS;
    }

    private Bench() {}
}
