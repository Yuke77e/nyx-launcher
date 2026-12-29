package dev.noir.launcher;

/** Sees a fill-up from the level in the tank: the middle value over a minute of driving, before and after a stop. Pure logic (tests/N.java). */
final class Refuel {
    /** percent; less than that may be a slope or the float moving */
    static final int RISE = 8;
    private static final int COUNT = 20;
    private static final long EACH = 3000, STAND = 90_000;
    /** level and date of the last full minute of driving, kept by the caller */
    int ref = -1; long refAt;
    boolean dirty;
    private boolean stopped = true;
    private final int[] got = new int[COUNT];
    private int n;
    private long last = -EACH, standing = -1;

    /** ignition off */
    void stop() { stopped = true; n = 0; }

    /** @return the rise in percent when a fill-up shows, else 0 */
    int feed(int pct, int speed, long t, long wall) {
        if (pct < 0 || speed < 0) return 0;
        if (speed < 5) {
            if (standing < 0) standing = t;
            if (t - standing >= STAND && !stopped) stop();
            return 0;
        }
        standing = -1;
        if (t - last < EACH) return 0;
        last = t;
        got[n++] = pct;
        if (n < COUNT) return 0;
        n = 0;
        int[] s = got.clone();
        java.util.Arrays.sort(s);
        int now = s[COUNT / 2], rise = stopped && ref >= 0 ? now - ref : 0;
        stopped = false; ref = now; refAt = wall; dirty = true;
        return rise >= RISE ? rise : 0;
    }
}
