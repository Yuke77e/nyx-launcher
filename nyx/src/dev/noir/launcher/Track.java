package dev.noir.launcher;

/**
 * Where the current track is. The player's own figure is used, except after a short power cut (starting the engine):
 * CarPlay then comes back on the same track counting from zero, so the count goes on from where it was.
 * Plain Java, no Android: see tests/T.java. Times in ms; "now" is SystemClock.elapsedRealtime().
 */
final class Track {
    private static final long NEAR_ZERO = 6000, CUT_LASTS = 60_000, SLACK = 3000;

    private String key;
    private boolean playing;             // last report
    private long pos, stamp, at;         // last report, and when it was seen here
    private float speed = 1f;
    private long add;                    // what the player forgot
    private boolean guessed;             // new title, the position still the previous one's: counted here
    private long ghost, ghostAt;         // where the previous track would be by now, for as long as the player goes on giving that
    private float ghostSpeed;            // 0: it stands still
    private long lost = -1;              // position before the interruption, -1 if none is pending
    private String lostKey;
    private long cutAt = Long.MIN_VALUE / 2;

    private long back, backAt = Long.MIN_VALUE / 2;      // last return to zero taken as wanted

    /** Something was interrupted: accessory power, OBD link. The player may have started over just before we hear of it. */
    void cut(long now) {
        cutAt = now;
        if (add == 0 && now - backAt < 15_000) add = back;
        backAt = Long.MIN_VALUE / 2;
    }

    /** Same, with the media session gone: remembers where we were. */
    void gone(long now) {
        if (key != null) { lost = shown(now); lostKey = key; }
        key = null; add = 0; backAt = Long.MIN_VALUE / 2;
        cutAt = now;
    }

    /** After a restart of the launcher: the last position it had saved. */
    void restore(String k, long p, long now) { lostKey = k; lost = p; cutAt = now; }

    String key() { return key; }
    boolean playing() { return playing; }

    /** Position by the last report. */
    long shown(long now) { return Math.max(0, pos + add + (playing ? (long) ((now - at) * speed) : 0)); }

    private static String title(String k) { int i = k.indexOf('\n'); return i < 0 ? k : k.substring(0, i); }

    /** Is this still the count of the track before? Some players go on with it, or date it anew, long after the title has changed. */
    private boolean haunted(long p, long real, long now) {
        return real > NEAR_ZERO && (Math.abs(p - pos) < 1500 || Math.abs(real - ghost - (long) ((now - ghostAt) * ghostSpeed)) < SLACK);
    }

    /** @param age ms since the player stamped this position, -1 if its stamp can't be trusted */
    long update(String k, boolean play, long p, long t, float sp, long age, long now) {
        boolean same = k.equals(key);
        if (same && play == playing && p == pos && t == stamp && sp == speed) return shown(now);
        long told = p + (play && age > 0 ? (long) (age * sp) : 0);
        // CarPlay names the next track before (or without ever) giving its position: it starts at zero
        if (!same && key != null && !title(k).equals(title(key))) {
            if (!guessed) { ghost = shown(now) - add; ghostAt = now; ghostSpeed = playing ? speed : 0; }
            if (p == pos && t == stamp || haunted(p, told, now)) {
                key = k; playing = play; speed = sp; pos = p; stamp = t; at = now; add = -p; guessed = true;
                lost = -1; lostKey = null; backAt = Long.MIN_VALUE / 2;
                return shown(now);
            }
        }
        if (!same && key != null && p == pos && t == stamp && title(k).equals(title(key))) { key = k; if (play == playing && sp == speed) return shown(now); same = true; }   // artist filled in late
        if (same && guessed && (p == pos && t == stamp || haunted(p, told, now))) {      // only play or pause changed, or the old count goes on
            long here = shown(now);
            add = here - p; pos = p; stamp = t; at = now; playing = play; speed = sp;
            if (!play && ghostSpeed > 0) { ghost += (long) ((now - ghostAt) * ghostSpeed); ghostAt = now; ghostSpeed = 0; }
            else if (play && ghostSpeed == 0) { ghostAt = now; ghostSpeed = sp; }
            return here;
        }
        long before = same ? shown(now) : k.equals(lostKey) ? lost : -1;
        if (guessed) { guessed = false; add = 0; }
        long real = told;      // what the player says now
        if (before > real + SLACK && real < NEAR_ZERO && (now - cutAt < CUT_LASTS || same && play && !playing && pos > NEAR_ZERO)) {
            add = before - real;
        } else if (same && before > real + SLACK && real < NEAR_ZERO) {
            add = 0; back = before - real; backAt = now;      // "previous", unless a cut is announced right after
        } else if (!same || Math.abs(real + add - before) > SLACK) add = 0;      // another track, a seek, or the true position at last
        if (!same) backAt = Long.MIN_VALUE / 2;
        if (!same || add != 0 || real >= NEAR_ZERO) { lost = -1; lostKey = null; }
        key = k; playing = play; pos = p; stamp = t; speed = sp;
        at = now - (play && age > 0 ? age : 0);
        return shown(now);
    }
}
