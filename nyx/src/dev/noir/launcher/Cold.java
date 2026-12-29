package dev.noir.launcher;

/** How far a cold engine should be revved, from the water temperature. Pure logic (tests/N.java). My own careful figures, not the maker's. */
final class Cold {
    /** the oil warms after the water: what is left of the limit stays that long once the water is warm */
    static final long OIL_MS = 180_000;
    private static final int WARM = 80, COLD_AGAIN = 60;
    private boolean warm, seen;
    private long warmAt = -1, overAt = -1, saidAt = -1;

    /** @param base limit up to 20 °C, 0 = never. @return rpm the careful zone starts at, 0 = none */
    float limit(int water, long t, int base, float red) {
        if (base <= 0 || water < -40) return 0;
        if (water >= WARM) {
            if (!seen) warm = true;              // already warm when first heard
            if (!warm) { if (warmAt < 0) warmAt = t; if (t - warmAt >= OIL_MS) warm = true; }
        } else if (water < COLD_AGAIN) { warm = false; warmAt = -1; }
        seen = true;
        if (warm) return 0;
        float up = water <= 20 ? 0 : water <= 40 ? (water - 20) * 30f : water <= 60 ? 600 + (water - 40) * 25f : 1100 + (Math.min(water, WARM) - 60) * 15f;
        return Math.min(red - 200, base + up);
    }

    /** above the limit for two seconds; once a minute at most */
    boolean over(int rpm, float limit, long t) {
        if (limit <= 0 || rpm < limit) { overAt = -1; return false; }
        if (overAt < 0) overAt = t;
        if (t - overAt < 2000 || saidAt >= 0 && t - saidAt < 60_000) return false;
        saidAt = t;
        return true;
    }
}
