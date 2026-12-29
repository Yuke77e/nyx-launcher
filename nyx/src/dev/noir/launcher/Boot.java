package dev.noir.launcher;

/** Start-up and speed-warning decisions. Pure logic (tests/H.java). */
final class Boot {
    /** a shorter stop (cranking, a restart at the fuel pump) does not count as a new start */
    static final long MIN_OFF_MS = 30_000;

    /** after the ignition comes back: was the car off long enough to start over? offAt 0 = never heard */
    static boolean longEnough(long now, long offAt) { return offAt > 0 && now - offAt >= MIN_OFF_MS; }

    /**
     * Was music playing when the car was switched off? With "ignition off" heard, the answer noted then;
     * otherwise (power cut) it was, if the last time seen playing is close to the last time seen alive.
     */
    static boolean resume(boolean offSeen, boolean noted, long aliveAt, long playedAt) {
        if (offSeen) return noted;
        return playedAt > 0 && aliveAt - playedAt < 30_000;
    }

    /** Beeps when the speed passes the limit, then again every repeat while above it (0 = once). */
    static final class SpeedWarn {
        private boolean over;
        private long saidAt;

        boolean check(long now, int speed, int limit, long repeatMs) {
            if (limit <= 0) { over = false; return false; }
            if (speed < 0) return false;
            if (speed <= limit - 3) { over = false; return false; }   // a few km/h of slack, no stutter at the limit
            if (speed <= limit) return false;
            if (!over || repeatMs > 0 && now - saidAt >= repeatMs) { over = true; saidAt = now; return true; }
            return false;
        }
    }

    /** Eight French compass points. */
    static String point(float deg) {
        String[] p = { "N", "NE", "E", "SE", "S", "SO", "O", "NO" };
        return p[((Math.round(deg / 45f) % 8) + 8) % 8];
    }
}
