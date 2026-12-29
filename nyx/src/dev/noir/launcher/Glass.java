package dev.noir.launcher;

/**
 * What happens on the windows of the 3D car: the front wipers, and the frost that melts with the heat of the cabin.
 * Shared by every 3D view. No Android class in here, so it can be tested on a PC.
 */
final class Glass {
    /** angle swept by the blades, rad (same value in the shader) */
    static final float SWEEP = 1.70f;
    /** the driver's blade stops earlier, along the pillar */
    static final float DRIVER = 0.7965f;
    static final float SLOW_S = 1.5f, FAST_S = 0.9f, NEVER = 600f;

    // ---- wipers
    private static long start = -1;            // uptime of the last stroke
    private static float gap = NEVER, len = SLOW_S;
    private static boolean once;

    /** One stroke, as soon as the current one is over. */
    static synchronized void wipeOnce() { once = true; }

    private static boolean out;
    private static long outAt;

    /**
     * The passenger arm gets longer on its way up, so that its blade reaches the far corner of the windscreen,
     * then shorter again so that it stays under the top edge.
     * Metres added for an angle of the blades (same formula in the shader).
     */
    static float reach(float a) {
        float d = a - 0.829f;
        return d < 0f ? 0.218f * (float) Math.exp(-d * d / 0.1296f) : 0.048f + 0.170f * (float) Math.exp(-d * d / 0.046f);
    }

    /** What the car says: blades away from their rest position or not. Each departure is one stroke here. */
    static synchronized void moving(boolean on, long now) {
        if (on && !out) {
            quick = outAt > 0 && now - outAt < 1250;
            outAt = now;
            once = true;
        }
        out = on;
    }
    private static boolean quick;

    /** Wipers not known: seconds from one stroke to the next for what falls (0..1), 0 = off. */
    static float every(float falling) {
        return falling <= 0f ? 0f : falling < 0.35f ? 9f : falling < 0.6f ? 6f : falling < 0.9f ? 4f : SLOW_S;
    }

    /** Starts a stroke when it is time; true while the blades move or are about to. */
    static synchronized boolean step(long now, float every) {
        float s = since(now);
        if (s >= len && (once || every > 0f && s >= every)) {
            gap = s;
            len = once && quick ? FAST_S : SLOW_S;
            start = now;
            once = quick = false;
            return true;
        }
        return s < len || once;
    }

    private static float since(long now) { return start < 0 ? NEVER : Math.min(NEVER, (now - start) / 1000f); }

    /** For the shader: seconds since the last stroke began, seconds between it and the one before, its length. */
    static synchronized void stroke(long now, float[] out) { out[0] = since(now); out[1] = gap; out[2] = len; }

    /** Angle of the blades above their rest position, rad. */
    static synchronized float angle(long now) {
        float s = since(now);
        return s >= len ? 0f : SWEEP * 0.5f * (1f - (float) Math.cos(2 * Math.PI * s / len));
    }

    // ---- rear wiper: the car tells its mode, not where the blade is, so the pace is ours
    /** angle swept on the rear window, rad (same value in the shader) */
    static final float SWEEP_REAR = 3.00f;
    static final float REAR_S = 1.6f, REAR_EVERY = 6f;
    private static long startRear = -1;
    private static float gapRear = NEVER;
    private static boolean interval, held2, onceRear;

    /** @param slow intermittent mode on  @param wash wipe / wash button held */
    static synchronized void rear(boolean slow, boolean wash) {
        if (slow && !interval || wash && !held2) onceRear = true;      // starts at once
        interval = slow;
        held2 = wash;
    }

    /** Starts a stroke of the rear wiper when it is time; true while it moves or is about to. */
    static synchronized boolean stepRear(long now) {
        float s = sinceRear(now);
        if (s >= REAR_S && (onceRear || held2 || interval && s >= REAR_EVERY)) {
            gapRear = s;
            startRear = now;
            onceRear = false;
            return true;
        }
        return s < REAR_S || onceRear;
    }

    private static float sinceRear(long now) { return startRear < 0 ? NEVER : Math.min(NEVER, (now - startRear) / 1000f); }

    static synchronized void strokeRear(long now, float[] out) { out[0] = sinceRear(now); out[1] = gapRear; out[2] = REAR_S; }

    /** Angle of the rear blade above its rest position, rad. */
    static synchronized float angleRear(long now) {
        float s = sinceRear(now);
        return s >= REAR_S ? 0f : SWEEP_REAR * 0.5f * (1f - (float) Math.cos(2 * Math.PI * s / REAR_S));
    }

    private static void stopRear() { startRear = -1; gapRear = NEVER; interval = held2 = onceRear = false; }

    // ---- frost: share already melted (0..1) of the windscreen, side windows, rear window, bonnet
    static final float[] melt = new float[4];
    private static final float[] SECONDS = { 240f, 420f, 300f, 900f };      // with full heat
    private static final float REFREEZE = 2400f;
    private static long heatAt;
    private static float[] held;

    /**
     * Lets the frost melt or come back.
     * @param heated  rear window heater: 1 on, 0 off, -1 unknown
     * @param cabin   air temperature inside, NaN when unknown: then guessed from the coolant, which feeds the heater
     * @param coolant NaN when the engine is off or unknown
     * @param cold    false when there is nothing to melt
     * @param rush    1 = real time, more on the test bench
     * @return true when it moved enough to be drawn again
     */
    static synchronized boolean heat(long now, int heated, float cabin, float coolant, boolean cold, float rush) {
        float dt = heatAt == 0 ? 0f : Math.max(0f, (now - heatAt) / 1000f);
        heatAt = now;
        float engine = Float.isNaN(coolant) ? 0f : Scene.clamp((coolant - 30f) / 45f);
        float air = Float.isNaN(cabin) ? engine : Scene.clamp(cabin / 20f);
        boolean moved = false;
        for (int k = 0; k < 4; k++) {
            float h = k == 3 ? engine : k == 2 && heated > 0 ? 1f : k == 2 && heated == 0 ? 0.3f * air : air, m = melt[k];
            if (!cold) m = 0f;
            else if (h > 0.02f) m += Math.min(dt, 5f) * rush * h / SECONDS[k];
            else m -= dt * rush / REFREEZE;
            m = Scene.clamp(m);
            if (m != melt[k]) { melt[k] = m; moved = true; }
        }
        return moved;
    }

    /**
     * The frost as drawn: it glides from one reading to the next instead of jumping.
     * Steps too small to be seen (the car in real time) are taken at once, so that nothing is redrawn for them.
     */
    static final class Ease {
        final float[] shown = new float[4];
        private final float[] to = new float[4], rate = new float[4];
        private long changed, last;

        /** @return true while there is still some way to go */
        boolean step(long now) {
            boolean first = last == 0, news = false, going = false;
            float dt = first ? 0f : Math.min(0.1f, (now - last) / 1000f);
            last = now;
            for (int k = 0; k < 4; k++) news |= melt[k] != to[k];
            float over = Math.max(0.1f, Math.min(1.2f, (now - changed) / 1000f)) * 1.1f;      // as long as the last reading took to come
            if (news) changed = now;
            for (int k = 0; k < 4; k++) {
                float t = melt[k];
                if (t != to[k]) {
                    if (first || t < to[k] || t - shown[k] < 0.006f) { shown[k] = t; rate[k] = 0f; }      // back to frozen, or tiny
                    else rate[k] = (t - shown[k]) / over;
                    to[k] = t;
                }
                if (shown[k] != to[k]) {
                    shown[k] = Math.min(to[k], shown[k] + rate[k] * dt);
                    going |= shown[k] != to[k];
                }
            }
            return going;
        }
    }

    /** Test bench: put the real state aside, start from a frozen car, give the real state back. */
    static synchronized void hold() { held = melt.clone(); fresh(); }
    static synchronized void fresh() { for (int k = 0; k < 4; k++) melt[k] = 0f; start = -1; gap = NEVER; once = out = quick = false; stopRear(); }
    static synchronized void release() { if (held != null) System.arraycopy(held, 0, melt, 0, 4); held = null; start = -1; gap = NEVER; once = out = quick = false; stopRear(); }

    static synchronized String save(long now) { return now + ";" + melt[0] + ";" + melt[1] + ";" + melt[2] + ";" + melt[3]; }

    /** Back after a stop of the launcher: the windows froze again meanwhile. */
    static synchronized void load(String s, long now) {
        if (heatAt != 0) return;      // same run: what we have is newer
        try {
            String[] p = s.split(";");
            float lost = Math.max(0f, (now - Long.parseLong(p[0])) / 1000f) / REFREEZE;
            for (int k = 0; k < 4; k++) melt[k] = Scene.clamp(Float.parseFloat(p[k + 1]) - lost);
        } catch (RuntimeException ignored) {}
    }

    private Glass() {}
}
