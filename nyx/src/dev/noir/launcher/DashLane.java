package dev.noir.launcher;

/**
 * The two lines of our lane. On a flat road a pixel x on row y lies (x - vanishing x) * height / (y - horizon)
 * metres to the side: painted lines pile up at one value whatever the row, so a histogram finds them.
 */
final class DashLane {
    private static final float RANGE = 4.5f, STEP = .05f;
    private static final int BINS = Math.round(2 * RANGE / STEP) + 1, SHIFTS = 7;

    /** metres from the middle of the car, left negative; NaN when not seen */
    float left = Float.NaN, right = Float.NaN;
    /** painted this very moment or just before: a line only kept from memory raises no alert */
    boolean leftFresh, rightFresh;
    /** how long a line stays when no paint shows: the gaps of a dashed line, seconds */
    private static final float HOLD = 3f;
    private final Side ls = new Side(), rs = new Side();

    /** what is remembered of one line */
    private static final class Side {
        float at = Float.NaN, seen, other = Float.NaN;
        int times;

        void reset() { at = other = Float.NaN; times = 0; }

        /** m = the line in this picture or NaN; a place far from the known one must show three times running */
        void see(float m, float t) {
            if (t < seen - 1) reset();
            if (!Float.isNaN(m)) {
                if (Float.isNaN(at) || Math.abs(m - at) < .45f) { at = Float.isNaN(at) ? m : at + .35f * (m - at); seen = t; times = 0; }
                else {
                    times = Math.abs(m - other) < .3f ? times + 1 : 1;
                    other = m;
                    if (times >= 3) { at = m; seen = t; times = 0; }
                }
            }
            if (t - seen > HOLD) at = Float.NaN;
        }
    }

    /** the vanishing x that fitted best, as a fraction of the width: follows bends and calibration errors */
    float vanish;
    /** how the road turns, 1 / radius in metres, to the right positive: a line lies at its value + curve * z * z / 2 at z metres */
    float curve;
    /** focal length of the lens in picture widths: turns a row into a distance ahead */
    float focal = .35f;
    private static final float[] BENDS = {0, -1 / 400f, 1 / 400f, -1 / 200f, 1 / 200f, -1 / 130f, 1 / 130f, -1 / 90f, 1 / 90f};
    private static final int TRIES = SHIFTS * 9;
    private final float[][] votes = new float[TRIES][BINS];
    private final int[][] rows = new int[TRIES][BINS], last = new int[TRIES][BINS];
    /** the bend chosen lately: an index in BENDS */
    private int bent;
    private int[] gray = new int[0];

    void reset() { left = right = Float.NaN; leftFresh = rightFresh = false; ls.reset(); rs.reset(); vanish = 0; curve = 0; bent = 0; }

    /** camH = metres above the road, bonnet = fraction of the height under which the picture shows our own car; t in seconds */
    void find(byte[] rgba, int w, int h, float horizon, float vx, float camH, float bonnet, float t) {
        if (gray.length < w) gray = new int[w];
        for (int s = 0; s < TRIES; s++) {
            java.util.Arrays.fill(votes[s], 0);
            java.util.Arrays.fill(rows[s], 0);
            java.util.Arrays.fill(last[s], -1);
        }
        float yh = horizon * h, cx = vx * w;
        int y0 = Math.round(yh + .07f * h), y1 = Math.min(h - 1, Math.round(bonnet * h)), n = 0;
        for (int y = y0; y < y1; y += 2, n++) {
            float mpp = camH / (y - yh);                 // metres per pixel on this row
            int mark = Math.max(2, Math.round(.16f / mpp));
            int a = Math.max(mark, Math.round(cx - RANGE / mpp)), b = Math.min(w - mark - 1, Math.round(cx + RANGE / mpp));
            int p = y * w * 4, sum = 0;
            for (int x = 0; x < w; x++, p += 4) gray[x] = ((rgba[p] & 255) * 5 + (rgba[p + 1] & 255) * 5 + (rgba[p + 2] & 255) * 2) / 12;
            for (int x = a; x < b; x++) sum += gray[x];
            int need = Math.max(14, sum / Math.max(1, b - a) / 6);
            for (int x = a; x < b; x++) {
                int g = gray[x], l = gray[x - mark], r = gray[x + mark];
                int d = g - Math.max(l, r);
                if (d < need || Math.abs(l - r) > d) continue;
                for (int s = 0; s < SHIFTS; s++) {
                    // shift of the vanishing point, up to 6 % of the width each way
                    float c = cx + (s - SHIFTS / 2) * .02f * w;
                    // the car's own middle stays at vx at the bottom of the picture
                    float m = (x - c) * mpp + (c - cx) * camH / (h - yh);
                    float z = mpp * focal * w, half = z * z / 2;      // metres ahead
                    for (int c2 = 0; c2 < BENDS.length; c2++) {
                        int k = Math.round((m - BENDS[c2] * half + RANGE) / STEP), j = c2 * SHIFTS + s;
                        if (k < 0 || k >= BINS) continue;
                        votes[j][k] += 1f / mark;
                        if (last[j][k] != n) { last[j][k] = n; rows[j][k]++; }
                    }
                }
            }
        }
        if (n == 0) return;
        float best = 0, bl = Float.NaN, br = Float.NaN;
        int bs = SHIFTS / 2;
        for (int s = 0; s < TRIES; s++) {
            int kl = track(s, ls, -3.2f, -.25f, n), kr = track(s, rs, .25f, 3.2f, n);
            float ml = kl < 0 ? Float.NaN : centre(s, kl), mr = kr < 0 ? Float.NaN : centre(s, kr);
            float vl = kl < 0 ? 0 : strength(s, kl), vr = kr < 0 ? 0 : strength(s, kr);
            if (kl >= 0 && kr >= 0) {
                float width = mr - ml;
                if (width < 2.4f || width > 4.6f) { if (vl > vr) { mr = Float.NaN; vr = 0; } else { ml = Float.NaN; vl = 0; } }
            }
            // a straight road and no correction are the likely ones: a bend has to fit clearly better
            int c2 = s / SHIFTS;
            float v = ((kl < 0 || Float.isNaN(ml) ? 0 : sharp(s, kl)) + (kr < 0 || Float.isNaN(mr) ? 0 : sharp(s, kr))) * (s % SHIFTS == SHIFTS / 2 ? 1.08f : 1) * (c2 == 0 ? 1.1f : 1) * (c2 == bent ? 1.08f : 1);
            if (v > best) { best = v; bl = ml; br = mr; bs = s; }
        }
        if (best > 0) {
            bent = bs / SHIFTS;
            curve += .3f * (BENDS[bent] - curve);
        }
        float nv = vx + (bs % SHIFTS - SHIFTS / 2) * .02f;
        vanish = vanish == 0 ? nv : vanish + .25f * (nv - vanish);
        ls.see(bl, t);
        rs.see(br, t);
        left = ls.at;
        right = rs.at;
        leftFresh = !Float.isNaN(left) && t - ls.seen < .8f;
        rightFresh = !Float.isNaN(right) && t - rs.seen < .8f;
    }

    /** a known line is looked for where it was, and there a fainter trace is enough */
    private int track(int s, Side side, float from, float to, int n) {
        if (!Float.isNaN(side.at)) {
            int k = peak(s, Math.max(from, side.at - .4f), Math.min(to, side.at + .4f), n, .07f);
            if (k >= 0) return k;
        }
        return peak(s, from, to, n, .13f);
    }

    private float strength(int s, int k) {
        float v = 0;
        for (int i = Math.max(0, k - 2); i <= Math.min(BINS - 1, k + 2); i++) v += votes[s][i];
        // sharp piles win: that is what tells the right vanishing point
        return v * v;
    }

    /** how tightly a pile holds together: what tells one bend from another */
    private float sharp(int s, int k) {
        float v = 0;
        for (int i = Math.max(0, k - 2); i <= Math.min(BINS - 1, k + 2); i++) v += votes[s][i] * votes[s][i];
        return v;
    }

    private float centre(int s, int k) {
        float v = 0, m = 0;
        for (int i = Math.max(0, k - 2); i <= Math.min(BINS - 1, k + 2); i++) { v += votes[s][i]; m += votes[s][i] * i; }
        return m / v * STEP - RANGE;
    }

    /** best supported line in the range, or -1; a dashed line only shows on part of the rows */
    private int peak(int s, float from, float to, int n, float need) {
        int a = Math.round((from + RANGE) / STEP), b = Math.round((to + RANGE) / STEP), best = -1;
        float bv = 0;
        for (int k = Math.max(1, a); k <= Math.min(BINS - 2, b); k++) {
            float v = strength(s, k);
            int r = Math.max(rows[s][k], Math.max(rows[s][k - 1], rows[s][k + 1]));
            if (v > bv && r > need * n) { bv = v; best = k; }
        }
        return best;
    }
}
