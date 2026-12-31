package dev.noir.launcher;

import android.content.SharedPreferences;

/**
 * The reversing lines and the distance marks, in parts of the picture (0 = left or top, 1 = right or bottom).
 * The marks stand where the driver puts them: until then they are an estimate for a rear window camera that sees the ground from about 2 m.
 */
final class DashMarks {
    static final int[] METRES = {20, 30, 50};                      // tenths of a metre from the bumper
    static final float[] HEIGHTS = {.80f, .65f, .51f};
    static final int WIDTH = 42, NARROW = 42, BOTTOM = 80, TOP = 50;

    /** left and right of the lines from their middle, at the bottom and at the top */
    final float mid, half, halfTop, bottom, top;
    final int[] d = new int[3];
    final float[] y = new float[3];

    DashMarks(SharedPreferences p) {
        mid = .5f + p.getInt("dashGuideX", 0) / 100f;
        half = p.getInt("dashGuideW", WIDTH) / 200f;
        halfTop = half * p.getInt("dashGuideT", NARROW) / 100f;
        bottom = p.getInt("dashGuideB", BOTTOM) / 100f;
        top = Math.min(bottom - .05f, 1 - p.getInt("dashGuideH", TOP) / 100f);
        for (int i = 0; i < 3; i++) {
            d[i] = p.getInt("dashMarkD" + i, METRES[i]);
            y[i] = p.getFloat("dashMarkY" + i, HEIGHTS[i]);
        }
    }

    /** half width between the lines at a height, also past their ends */
    float half(float at) { return Math.max(.01f, half + (halfTop - half) * (bottom - at) / (bottom - top)); }

    /** 0 nearer than the first mark, 1 up to the second, 2 beyond */
    int zone(float at) { return at > y[0] + .001f ? 0 : at > y[1] + .001f ? 1 : 2; }

    static String metres(int tenths) { return (tenths % 10 == 0 ? "" + tenths / 10 : tenths / 10 + "," + tenths % 10) + " m"; }

    /** keeps the marks in order, the nearest lowest */
    float limit(int i, float at) {
        float low = i == 0 ? .99f : y[i - 1] - .03f, high = i == 2 ? .15f : y[i + 1] + .03f;
        return Math.max(high, Math.min(low, at));
    }

    /**
     * Height of another distance, from the three marks in place. Flat ground seen by a level camera follows
     * y = (a d + b) / (d + c); three points give a, b and c. NaN when they don't fit any ground.
     */
    float height(float dist) {
        double[][] m = new double[3][];
        for (int i = 0; i < 3; i++) m[i] = new double[]{d[i], 1, -y[i], (double) y[i] * d[i]};
        double det = det(m, 0, 1, 2);
        if (Math.abs(det) < 1e-9) return Float.NaN;
        double a = det(m, 3, 1, 2) / det, b = det(m, 0, 3, 2) / det, c = det(m, 0, 1, 3) / det;
        // the horizon above the marks, and nearer always lower
        if (a >= y[2] || a * c - b >= 0 || d[0] + c <= 0 || dist + c <= 0) return Float.NaN;
        return (float) ((a * dist + b) / (dist + c));
    }

    /** tenths of a metre from the bumper at a height of the picture, NaN when the marks fit no ground */
    float distance(float at) {
        double[][] m = new double[3][];
        for (int i = 0; i < 3; i++) m[i] = new double[]{d[i], 1, -y[i], (double) y[i] * d[i]};
        double det = det(m, 0, 1, 2);
        if (Math.abs(det) < 1e-9) return Float.NaN;
        double a = det(m, 3, 1, 2) / det, b = det(m, 0, 3, 2) / det, c = det(m, 0, 1, 3) / det;
        if (a >= y[2] || a * c - b >= 0 || d[0] + c <= 0 || at <= a + .01) return Float.NaN;
        return (float) Math.max(0, (b - at * c) / (at - a));
    }

    /** W203 wheelbase, rear axle to bumper, half the width between the lines (m); steering ratio: rounded, to be tuned with "Courbure" */
    static final float BASE = 2.715f, REAR = 1f, HALF = .9f, RATIO = 15f;

    /** How far the path has moved sideways at a height, in parts of the picture's width. steer: degrees, left > 0; reversing. NaN past a quarter turn. */
    float bend(float at, float steer, boolean mirrored, float strength) {
        if (Math.abs(steer) < 2) return 0;
        float s = distance(at);
        if (Float.isNaN(s)) return 0;
        s = Math.min(s / 10f, 12) + REAR;
        double r = BASE / Math.tan(Math.toRadians(Math.min(42, Math.abs(steer) / RATIO) * strength));      // radius at the rear axle
        if (s > .9 * r) return Float.NaN;       // the car has turned across the picture: nothing honest to draw there
        double side = r - Math.sqrt(r * r - s * s);
        // wheel to the left: the tail goes to the car's left, which is on the left only in a mirrored picture
        return (float) (Math.signum(steer) * (mirrored ? -1 : 1) * side * half(at) / HALF);
    }

    private static double det(double[][] m, int i, int j, int k) {
        return m[0][i] * (m[1][j] * m[2][k] - m[1][k] * m[2][j]) - m[0][j] * (m[1][i] * m[2][k] - m[1][k] * m[2][i])
                + m[0][k] * (m[1][i] * m[2][j] - m[1][j] * m[2][i]);
    }

    /** another distance for one mark, which moves to where that distance should be */
    static void distance(SharedPreferences p, int i, int by) {
        DashMarks m = new DashMarks(p);
        int to = m.d[i] + by;
        if (to < (i == 0 ? 5 : m.d[i - 1] + 5) || to > (i == 2 ? 100 : m.d[i + 1] - 5)) return;
        float at = m.height(to);
        SharedPreferences.Editor e = p.edit().putInt("dashMarkD" + i, to);
        if (!Float.isNaN(at)) e.putFloat("dashMarkY" + i, m.limit(i, at));
        e.apply();
    }

    /**
     * The marks were 1, 2 and 3 m until 3.39. A driver who already placed one keeps all three as they were;
     * only what was changed is stored, so the rest is written down here, once.
     */
    static void keep(SharedPreferences p) {
        if (p.contains("dashMarkKept")) return;
        int[] d = {10, 20, 30};
        float[] y = {.80f, .60f, .505f};
        boolean placed = false;
        for (int i = 0; i < 3; i++) placed |= p.contains("dashMarkD" + i) || p.contains("dashMarkY" + i);
        SharedPreferences.Editor e = p.edit().putBoolean("dashMarkKept", true);
        for (int i = 0; placed && i < 3; i++)
            e.putInt("dashMarkD" + i, p.getInt("dashMarkD" + i, d[i])).putFloat("dashMarkY" + i, p.getFloat("dashMarkY" + i, y[i]));
        e.apply();
    }

    static void reset(SharedPreferences p) {
        SharedPreferences.Editor e = p.edit();
        for (String k : new String[]{"X", "W", "T", "B", "H"}) e.remove("dashGuide" + k);
        for (int i = 0; i < 3; i++) e.remove("dashMarkD" + i).remove("dashMarkY" + i);
        e.apply();
    }

    // ---- handles to drag: 0 to 2 the marks, 3 bottom corner, 4 top corner, 5 middle

    static final float GRIP = .93f;

    float gripX(int k, boolean right) { return k < 3 ? GRIP : k == 5 ? mid : mid + (right ? 1 : -1) * (k == 3 ? half : halfTop); }
    float gripY(int k) { return k < 3 ? y[k] : k == 4 ? top : bottom; }

    /** the handle under a finger, or -1; aspect = height over width of the picture */
    int grip(float x, float at, float aspect, boolean marks, boolean lines) {
        int best = -1;
        double least = .09;
        for (int k = 0; k < 6; k++) {
            if (k < 3 ? !marks : !lines) continue;
            for (int s = 0; s < 2; s++) {
                double r = Math.hypot(x - gripX(k, s == 1), (at - gripY(k)) * aspect);
                if (r < least) { least = r; best = k; }
            }
        }
        // a mark can also be taken anywhere along its line
        if (best < 0 && marks) for (int k = 0; k < 3; k++) if (Math.abs(at - y[k]) < .03f) best = k;
        return best;
    }

    void drag(SharedPreferences p, int k, float x, float at) {
        SharedPreferences.Editor e = p.edit();
        if (k < 3) e.putFloat("dashMarkY" + k, limit(k, at)).putInt("dashMarkD" + k, d[k]);
        else if (k == 5) e.putInt("dashGuideX", clamp((x - .5f) * 100, -30, 30));
        else if (k == 3) e.putInt("dashGuideW", clamp(Math.abs(x - mid) * 200, 20, 100)).putInt("dashGuideB", clamp(at * 100, 60, 100));
        else e.putInt("dashGuideT", clamp(Math.abs(x - mid) / half * 100, 10, 100)).putInt("dashGuideH", clamp((1 - at) * 100, 20, 80));
        e.apply();
    }

    private static int clamp(float v, int min, int max) { return Math.max(min, Math.min(max, Math.round(v))); }
}
