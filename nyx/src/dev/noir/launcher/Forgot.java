package dev.noir.launcher;

/** Driving with the parking brake on, or with an indicator left on. Pure logic (tests/N.java). */
final class Forgot {
    static final int NONE = 0, BRAKE = 1, LEFT = 2, RIGHT = 3;
    private static final long AGAIN = 30_000, GAP = 2500, TURN_MS = 25_000;
    private long last = -1, brakeAt = -1, brakeSaid = -1, sideAt, sideSince;
    private int side;
    private double metres;
    private boolean sideSaid;

    /** about once a second. @param after metres with the same indicator before it is said, 0 = never */
    int check(int speed, boolean brake, boolean left, boolean right, long t, boolean brakeOn, int after) {
        double step = last < 0 || t - last > 5000 || speed < 0 ? 0 : speed / 3.6 * (t - last) / 1000;
        last = t;
        int now = left == right ? 0 : left ? LEFT : RIGHT;       // both: hazard lights, wanted
        if (left && right) side = 0;
        else if (now != 0) {
            if (now != side || t - sideAt > GAP) { side = now; metres = 0; sideSaid = false; sideSince = t; }
            sideAt = t;
        } else if (t - sideAt > GAP) side = 0;
        if (side != 0) metres += step;
        if (!brake || speed < 10) brakeAt = -1;
        else {
            if (brakeAt < 0) brakeAt = t;
            if (brakeOn && t - brakeAt >= 2000 && (brakeSaid < 0 || t - brakeSaid >= AGAIN)) { brakeSaid = t; return BRAKE; }
        }
        // a long overtaking on the motorway covers ground quickly: the time counts too
        if (after > 0 && side != 0 && !sideSaid && speed >= 20 && metres >= after && t - sideSince >= TURN_MS) { sideSaid = true; return side; }
        return NONE;
    }
}
