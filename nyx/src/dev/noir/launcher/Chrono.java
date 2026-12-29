package dev.noir.launcher;

/**
 * Two stopwatches between chosen speeds (0-100 and 80-120 unless changed in the settings), from the
 * speed samples (OBD a few times a second, or GPS once a second). Crossings are interpolated between
 * two samples. Pure logic (tests/C.java).
 */
final class Chrono {
    static final long GAP_MS = 3000, LIMIT_MS = 60_000;

    interface Sink { void onResult(int which, float seconds, float margin); }
    Sink sink;

    /** from 0 = from a standstill */
    final int[] from = { 0, 80 }, to = { 100, 120 };

    private long pt;
    private int pv = -1;
    private final Run[] runs = { new Run(), new Run() };

    private static final class Run {
        boolean on, haveStart;
        long zeroAt, firstAt, t0, gap;
        int firstV, peak;
    }

    void set(int which, int a, int b) { from[which] = a; to[which] = b; runs[which] = new Run(); }
    boolean running(int which) { return runs[which].on; }

    /** Seconds since the start of the run in progress, -1 when none. */
    float elapsed(int which, long now) {
        Run r = runs[which];
        if (!r.on) return -1;
        return Math.max(0, (now - (r.haveStart ? r.t0 : r.firstAt)) / 1000f);
    }

    void reset() { pv = -1; runs[0] = new Run(); runs[1] = new Run(); }

    void feed(int v, long now) {
        if (v < 0) return;
        long dt = now - pt;
        if (pv >= 0 && dt <= 0) return;
        if (pv < 0 || dt > GAP_MS) {
            reset();
            pv = v; pt = now;
            if (v == 0) runs[0].zeroAt = runs[1].zeroAt = now;
            return;
        }
        for (int i = 0; i < 2; i++) {
            if (from[i] == 0) standing(i, v, now, dt); else rolling(i, v, now, dt);
        }
        pv = v; pt = now;
    }

    private void standing(int i, int v, long now, long dt) {
        Run r = runs[i];
        if (v == 0) { r.on = false; r.zeroAt = now; return; }
        if (!r.on) {
            if (pv != 0 || r.zeroAt == 0) return;
            r.on = true; r.haveStart = false; r.firstAt = now; r.firstV = v; r.peak = v; r.gap = dt;
        } else if (!r.haveStart) {
            // the car left between the last zero and the first movement: extend the first slope back
            long guess = v > r.firstV ? r.firstAt - (long) (r.firstV * (double) (now - r.firstAt) / (v - r.firstV)) : (r.zeroAt + r.firstAt) / 2;
            r.t0 = Math.max(r.zeroAt, Math.min(r.firstAt, guess));
            r.haveStart = true;
        }
        r.gap = Math.max(r.gap, dt);
        r.peak = Math.max(r.peak, v);
        if (v >= to[i] && r.haveStart) {
            long end = cross(to[i], v, now);
            r.on = false; r.zeroAt = 0;
            if (sink != null) sink.onResult(i, (end - r.t0) / 1000f, r.gap / 2000f);
        } else if (v < r.peak - 8 || now - r.firstAt > LIMIT_MS) { r.on = false; r.zeroAt = 0; }
    }

    private void rolling(int i, int v, long now, long dt) {
        Run r = runs[i];
        if (!r.on) {
            if (pv < from[i] && v >= from[i] && v < to[i]) { r.on = r.haveStart = true; r.t0 = cross(from[i], v, now); r.gap = dt; }
            return;
        }
        r.gap = Math.max(r.gap, dt);
        if (v >= to[i]) {
            long end = cross(to[i], v, now);
            r.on = false;
            if (sink != null) sink.onResult(i, (end - r.t0) / 1000f, r.gap / 2000f);
        } else if (v < from[i] - 4 || now - r.t0 > LIMIT_MS) r.on = false;
    }

    private long cross(int target, int v, long now) {
        return v == pv ? now : pt + Math.round((now - pt) * (double) (target - pv) / (v - pv));
    }
}
