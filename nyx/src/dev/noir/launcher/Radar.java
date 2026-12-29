package dev.noir.launcher;

/** Parking sensors as drawn around the 3D car: four zones at each end, distances in cm. No Android here: tests/unit/R.java. */
final class Radar {
    /** front left to right, then rear left to right (left = the driver's side) */
    static final String[] KEYS = { "fl", "fml", "fmr", "fr", "rl", "rml", "rmr", "rr" };
    static final int RANGE = 150, NEAR = 40, MID = 80, STALE_MS = 2000;
    /** settings: shown under this speed (km/h, 0 = never), and seen from above without asking */
    static volatile int limit = 20;
    static volatile boolean autoTop;
    /** settings: a post with a blinking light stands where the nearest obstacle is */
    static volatile boolean obstacle = true;

    private static final int[] cm = { -1, -1, -1, -1, -1, -1, -1, -1 };
    private static volatile long at;

    /** one whole reading: a zone that is not in it has nothing in front of it */
    static synchronized void set(int[] v, long now) { System.arraycopy(v, 0, cm, 0, 8); at = now; }

    static synchronized void clear() { java.util.Arrays.fill(cm, -1); at = 0; }

    /** distance in zone k, -1 = nothing within range or no recent reading */
    static synchronized int cm(int k, long now) { return at > 0 && now - at < STALE_MS && cm[k] >= 0 && cm[k] <= RANGE ? cm[k] : -1; }

    /** changes with every distance that shows: tells the camera when to draw again */
    static int print(long now) { int h = fresh(now) ? 1 : 0; for (int k = 4; k < 8; k++) h = h * 211 + cm(k, now) + 1; return h; }

    /** readings are coming in */
    static synchronized boolean fresh(long now) { return at > 0 && now - at < STALE_MS; }

    static String metres(int d) { return d < 100 ? d + " cm" : d / 100 + "," + (d % 100 < 10 ? "0" : "") + d % 100 + " m"; }

    static int nearest(long now) {
        int n = -1;
        for (int k = 0; k < 8; k++) { int d = cm(k, now); if (d >= 0 && (n < 0 || d < n)) n = d; }
        return n;
    }

    static boolean shown(float speed, long now) { return limit > 0 && speed <= limit && nearest(now) >= 0; }

    /** 0 red, 1 amber, 2 green */
    static int level(int d) { return d <= NEAR ? 0 : d <= MID ? 1 : 2; }

    /** the light blinks faster as it comes closer, and stays on when very close */
    static boolean lit(int d, long now) {
        if (d <= 30) return true;
        int period = 160 + d * 5;
        return now % period < period / 2;
    }

    /** nearest zone at one end (0 = front, 1 = rear), -1 = clear */
    static int closest(int end, long now) {
        int best = -1;
        for (int k = end * 4; k < end * 4 + 4; k++) if (cm(k, now) >= 0 && (best < 0 || cm(k, now) < cm(best, now))) best = k;
        return best;
    }

    // ---- the post: a short cylinder, its face towards the car at the measured distance
    static final int SIDES = 16;
    static final float POST = 0.09f, TALL = 0.55f;

    /** x and z of the post standing in zone k at d cm */
    static float[] place(int k, int d) {
        float end = k < 4 ? -1f : 1f;
        double a = Math.toRadians(-30 + 20 * (k % 4));
        return new float[] { (float) Math.sin(a) * 1.45f, end * (0.9f + (float) Math.cos(a) * 1.35f + d / 100f + POST) };
    }

    /** triangle strip of a cylinder, from height y0 to y1; (SIDES + 1) * 2 vertices */
    static void tube(float x, float z, float radius, float y0, float y1, float[] out) {
        for (int s = 0, i = 0; s <= SIDES; s++) {
            double a = 2 * Math.PI * s / SIDES;
            for (int e = 0; e < 2; e++) {
                out[i++] = x + (float) Math.cos(a) * radius;
                out[i++] = e == 0 ? y0 : y1;
                out[i++] = z + (float) Math.sin(a) * radius;
            }
        }
    }

    /** triangle fan of a flat disc at height y; SIDES + 2 vertices */
    static void cap(float x, float z, float radius, float y, float[] out) {
        out[0] = x; out[1] = y; out[2] = z;
        for (int s = 0, i = 3; s <= SIDES; s++) {
            double a = 2 * Math.PI * s / SIDES;
            out[i++] = x + (float) Math.cos(a) * radius;
            out[i++] = y;
            out[i++] = z + (float) Math.sin(a) * radius;
        }
    }

    // ---- shape on the ground, in the car's metres (front towards -z, left towards -x)
    static final int STEPS = 6;
    static final float WIDTH = 0.11f, GAP = 0.2f;

    /**
     * Triangle strip of zone k at r metres from the bumper, written into out from index i.
     * @return the next free index; (STEPS + 1) * 2 vertices of 3 floats are written
     */
    static int arc(int k, float r, float[] out, int i) {
        float end = k < 4 ? -1f : 1f;
        double from = Math.toRadians(-40 + 20 * (k % 4) + 1.5), span = Math.toRadians(17);
        for (int s = 0; s <= STEPS; s++) {
            double a = from + span * s / STEPS;
            for (int e = 0; e < 2; e++) {
                float rr = 1.35f + r + e * WIDTH;
                out[i++] = (float) (Math.sin(a) * rr);
                out[i++] = 0.03f;
                out[i++] = end * (0.9f + (float) Math.cos(a) * rr);
            }
        }
        return i;
    }
}
