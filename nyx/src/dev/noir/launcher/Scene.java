package dev.noir.launcher;

/**
 * What surrounds the 3D car: ground (dry, wet, frozen, snowy) and light (day, golden hour, night),
 * worked out from the weather and the sun. No Android class in here, so it can be tested on a PC.
 */
final class Scene {
    /** 0..1 */
    float wet, frost, snow, ground;
    /** what is falling right now, 0..1 */
    float rain, flakes;
    /** colour of the ambient light, of the sun, and where the sun stands */
    final float[] amb = { 1, 1, 1 }, sun = { 0, 0, 0 }, dir = { -0.5f, 0.6f, 0.6f };

    /** Shown by every 3D view; replaced as a whole. */
    static volatile Scene now = new Scene();
    /** km/h, 0 when parked or unknown */
    static volatile float speed;
    /** seconds between two strokes of the wipers, 0 = off */
    static volatile float wipe;
    /** steering wheel, degrees, left > 0 */
    static volatile float steer;
    /** steering wheel turns 14.5 times more than the front wheels, up to their stops */
    static float road(float deg) { return Math.max(-36f, Math.min(36f, deg / 14.5f)); }

    /** The neutral photo studio. */
    static Scene studio() { return new Scene(); }

    /** Test bench: 1 rain, 2 frost, 3 snow, 4 night, 5 sunset. */
    static Scene simulated(int w) {
        long h = 3600_000L;   // a day from 8:00 to 20:00
        long noon = 14 * h, night = 23 * h, dusk = 19 * h + 40 * 60_000L;
        switch (w) {
            case 1: return of(63, 9, noon, 8 * h, 20 * h);
            case 2: return of(0, -5, 10 * h, 8 * h, 20 * h);
            case 3: return of(73, -2, noon, 8 * h, 20 * h);
            case 4: return of(0, 9, night, 8 * h, 20 * h);
            case 5: return of(0, 15, dusk, 8 * h, 20 * h);
            default: return studio();
        }
    }

    /**
     * @param code WMO weather code, or -1 when unknown
     * @param temp outside temperature, NaN when unknown
     */
    static Scene of(int code, double temp, long now, long rise, long set) {
        Scene s = new Scene();
        // ground
        if (code == 45 || code == 48) s.wet = 0.35f;
        else if (code >= 51 && code <= 57) s.wet = 0.6f;
        else if (code == 61 || code == 66 || code == 80) s.wet = 0.8f;
        else if (code == 63 || code == 65 || code == 67 || code == 81 || code == 82 || code >= 95) s.wet = 1f;
        boolean snowing = (code >= 71 && code <= 77) || code == 85 || code == 86;
        if (snowing) s.snow = 1f;
        float ice = Double.isNaN(temp) ? 0f : clamp((float) (1.0 - temp) / 4f);
        if (code == 56 || code == 57 || code == 66 || code == 67) ice = Math.max(ice, 0.6f);
        s.ground = Math.max(ice, s.snow);
        s.frost = snowing ? Math.max(ice, 0.7f) : ice;
        if (ice > 0) s.wet *= 1f - 0.6f * ice;

        s.rain = code >= 51 && code <= 57 ? 0.25f : code == 61 || code == 66 || code == 80 ? 0.45f : code == 63 || code == 67 || code == 81 ? 0.75f
                : code == 65 || code == 82 || code >= 95 ? 1f : 0f;
        s.flakes = code == 71 ? 0.4f : code == 77 ? 0.5f : code == 85 ? 0.6f : code == 73 ? 0.75f : code == 75 || code == 86 ? 1f : 0f;

        // light: 0 night .. 1 full day, with a warm half hour around sunrise and sunset
        float up = (now - rise) / 60_000f, left = (set - now) / 60_000f;      // minutes
        float in = Math.min(up, left);
        float day = smooth(-35, 45, in), gold = (float) Math.exp(-(in - 8) * (in - 8) / (38f * 38f));
        boolean grey = code >= 3;
        float clear = grey ? 0.25f : code == 2 ? 0.7f : 1f;
        gold *= clear;
        float[] night = { 0.50f, 0.54f, 0.62f }, noon = grey ? new float[] { 0.90f, 0.93f, 0.97f } : new float[] { 1.00f, 1.00f, 0.99f },
                golden = { 0.92f, 0.83f, 0.77f };
        for (int k = 0; k < 3; k++) {
            float a = night[k] + (noon[k] - night[k]) * day;
            s.amb[k] = a + (golden[k] * (0.55f + 0.45f * day) - a) * gold * 0.8f;
        }
        // a wet night swallows the light: without this the car keeps the soft boxes of a studio in the rain
        float soak = 1f - 0.42f * (1f - day) * Math.max(s.wet, s.rain);
        for (int k = 0; k < 3; k++) s.amb[k] *= soak;
        float hi = smooth(5, 120, in) * clear, lo = gold * smooth(-12, 6, in);
        s.sun[0] = 0.42f * hi + 0.62f * lo; s.sun[1] = 0.40f * hi + 0.38f * lo; s.sun[2] = 0.35f * hi + 0.22f * lo;
        // the sun goes from one side of the car to the other, higher around noon
        float span = Math.max(1f, up + left), t = clamp(up / span), el = 0.16f + 0.95f * (float) Math.sin(Math.PI * t);
        float x = 0.95f * (float) Math.cos(Math.PI * t), z = -0.45f, n = (float) Math.sqrt(x * x + el * el + z * z);
        s.dir[0] = x / n; s.dir[1] = el / n; s.dir[2] = z / n;
        return s;
    }

    boolean same(Scene o) {
        float d = Math.abs(wet - o.wet) + Math.abs(frost - o.frost) + Math.abs(ground - o.ground) + Math.abs(snow - o.snow)
                + Math.abs(rain - o.rain) + Math.abs(flakes - o.flakes);
        for (int k = 0; k < 3; k++) d += Math.abs(amb[k] - o.amb[k]) + Math.abs(sun[k] - o.sun[k]) + Math.abs(dir[k] - o.dir[k]) * 0.3f;
        return d < 0.004f;
    }

    /** Turning speed of the wheels, rad/s (tyres of 0.316 m). */
    static float wheel(float kmh) { return Math.max(0f, kmh) / 3.6f / 0.316f; }

    static float clamp(float v) { return Math.max(0f, Math.min(1f, v)); }
    static float smooth(float a, float b, float x) { float t = clamp((x - a) / (b - a)); return t * t * (3 - 2 * t); }
}
