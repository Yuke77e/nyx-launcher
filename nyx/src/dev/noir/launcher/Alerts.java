package dev.noir.launcher;

/** When to warn: engine too hot, battery weak, risk of ice. Pure logic (tests/A.java). */
final class Alerts {
    static final int NONE = 0, HOT = 1, CHARGE = 2, BATTERY = 3, FROST = 4;
    /** a low voltage must last this long: cranking and a sleeping dongle are not faults */
    static final long HOLD_MS = 20_000;

    /** Thresholds chosen in the settings; 0 (or -100 for the frost) switches that warning off. */
    int hotFrom = 105;
    float chargeUnder = 12.8f, batteryUnder = 11.8f;
    int frostFrom = 3;

    private boolean hotSaid, chargeSaid, batterySaid, frostSaid;
    private long chargeSince, batterySince;

    /** A new trip: everything may be said again. */
    void reset() { hotSaid = chargeSaid = batterySaid = frostSaid = false; chargeSince = batterySince = 0; java.util.Arrays.fill(tyreSaid, false); }

    private final boolean[] tyreSaid = new boolean[4];

    /**
     * The wheel (0 to 3: front left, front right, rear left, rear right) that has just become critically soft, or -1.
     * @param bar NaN = unknown; front and rear are the wanted pressures
     */
    int tyre(float[] bar, float front, float rear) {
        for (int i = 0; i < 4; i++) {
            float aim = i < 2 ? front : rear, p = bar[i];
            if (Float.isNaN(p)) continue;
            boolean soft = p < 1.2f || p < aim - .45f;
            if (soft && !tyreSaid[i]) { tyreSaid[i] = true; return i; }
            if (p >= aim - .25f) tyreSaid[i] = false;
        }
        return -1;
    }

    /**
     * @param water   °C, Integer.MIN_VALUE = unknown
     * @param volts   <= 0 = unknown
     * @param running 1 engine turning, 0 stopped, -1 unknown
     * @param ext     outside °C, NaN = unknown
     * @return the alert to raise now (one at a time), or NONE
     */
    int check(long now, int water, float volts, int running, double ext) {
        if (water > -40 && hotFrom > 0) {
            if (water >= hotFrom && !hotSaid) { hotSaid = true; return HOT; }
            if (water < hotFrom - 5) hotSaid = false;
        }
        boolean low = volts > 0 && running == 1 && volts < chargeUnder;
        if (!low) chargeSince = 0; else if (chargeSince == 0) chargeSince = now;
        if (volts >= chargeUnder + 0.4f) chargeSaid = false;
        if (low && !chargeSaid && now - chargeSince >= HOLD_MS) { chargeSaid = true; return CHARGE; }
        boolean weak = volts > 0 && running == 0 && volts < batteryUnder;
        if (!weak) batterySince = 0; else if (batterySince == 0) batterySince = now;
        if (volts >= batteryUnder + 0.5f) batterySaid = false;
        if (weak && !batterySaid && now - batterySince >= HOLD_MS) { batterySaid = true; return BATTERY; }
        if (!Double.isNaN(ext) && frostFrom > -100) {
            if (ext <= frostFrom && !frostSaid) { frostSaid = true; return FROST; }
            if (ext > frostFrom + 2) frostSaid = false;
        }
        return NONE;
    }
}
