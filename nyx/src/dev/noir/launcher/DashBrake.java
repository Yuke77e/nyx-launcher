package dev.noir.launcher;

/** Hard braking, seen in the car's speed: about one figure a second, from the engine plug or the GPS. */
final class DashBrake {
    private final float[] v = new float[16];
    private final long[] t = new long[16];
    private int n;

    /** ms and km/h of a new figure; least in m/s². True when the car has slowed that hard over about a second or more. */
    boolean step(long at, float kmh, float least) {
        if (n > 0 && at <= t[(n - 1) % 16]) return false;
        // a hole in the figures: nothing to compare with
        if (n > 0 && at - t[(n - 1) % 16] > 2500) n = 0;
        v[n % 16] = kmh;
        t[n % 16] = at;
        n++;
        for (int i = n - 2; i >= Math.max(0, n - 16); i--) {
            long dt = at - t[i % 16];
            float drop = v[i % 16] - kmh;
            if (dt < 900) continue;
            if (dt > 2600) break;
            if (v[i % 16] >= 25 && drop >= 15 && drop / 3.6f / (dt / 1000f) >= least) { n = 0; return true; }
        }
        return false;
    }
}
