package dev.noir.launcher;

/**
 * Shows the other lens and checks it on the picture itself, since these cameras answer "OK" to commands they ignore.
 * Finds by itself, once, which manner works on this camera.
 */
abstract class DashSwap {
    static final int DONE = 0, FAILED = 1, MOVING = 2, DARK = 3, STOPPED = 4;
    static final float SAME = .85f, OTHER = .7f;

    final DashCam.Way[] ways;
    /** the one that works, -1 unknown */
    int way;

    DashSwap(DashCam.Way[] ways, int way) { this.ways = ways; this.way = way >= 0 && way < ways.length ? way : -1; }

    /** a small copy of the next picture, or null when none comes */
    abstract float[] glance(int ms);
    /** sends the lens command; false when the camera refuses it */
    abstract boolean send(DashCam.Way w, boolean back);
    /** closes the stream, sends the command when there is one, opens the stream (of the rear by address when byUrl); true at its first picture */
    abstract boolean reopen(DashCam.Way closedCommand, boolean back, DashCam.Way byUrl);
    abstract void found(int way);
    abstract void trying(int i, int of);
    /** false once the driver has asked for something else */
    abstract boolean wanted();
    abstract void nap(int ms);

    private boolean apply(DashCam.Way w, boolean back) {
        switch (w.when) {
            case DashCam.KEEP: return send(w, back);
            case DashCam.REOPEN: return send(w, back) && reopen(null, back, null);
            case DashCam.CLOSED: return reopen(w, back, null);
        }
        return reopen(null, back, back ? w : null);
    }

    /** waits for two pictures in a row that agree with each other, unlike (or like) the known one */
    private boolean becomes(float[] known, boolean same, int tries, float least) {
        float[] last = null;
        for (int i = 0; i < tries; i++) {
            float[] t = glance(500);
            if (t != null && (same ? DashLook.like(known, t) > SAME : DashLook.like(known, t) < OTHER && DashLook.contrast(t) >= least)) {
                if (last != null && DashLook.like(last, t) > OTHER) return true;
                last = t;
            } else last = null;
            nap(120);
        }
        return false;
    }

    /** To the rear or the front. before = the lens on show now, null when unknown. */
    int go(boolean back, float[] before) {
        if (way < 0) return back ? search() : DONE;
        for (int i = 0; i < 2; i++) {
            boolean ok = apply(ways[way], back);
            if (ok && (before == null || DashLook.contrast(before) < 6 || becomes(before, false, 10, 0))) return DONE;
            if (!wanted()) return STOPPED;
        }
        return FAILED;
    }

    /** Tries each manner from the front view, standing still; keeps the one that shows another view and comes back. */
    private int search() {
        float[] front = glance(1000);
        nap(900);
        float[] again = glance(1000);
        if (front == null || again == null) return FAILED;
        if (DashLook.contrast(front) < 6) return DARK;
        if (DashLook.like(front, again) < .95f) return MOVING;
        for (int i = 0; i < ways.length; i++) {
            DashCam.Way w = ways[i];
            if (!wanted()) return STOPPED;
            trying(i + 1, ways.length);
            boolean ok = apply(w, true), other = ok && becomes(front, false, 14, 4);
            DashLog.d("Essai arrière « " + w.name + " » : " + (!ok ? "refusé" : other ? "autre image" : "même image"));
            boolean home = apply(w, false) && becomes(front, true, 14, 0);
            if (other && home) {
                way = i;
                found(i);
                return go(true, front);
            }
            // moved off, or the camera stays on the rear: the comparison means nothing any more
            if (!home && ok) {
                nap(500);
                float[] t = glance(1000);
                if (t == null || DashLook.like(front, t) < SAME) return MOVING;
            }
        }
        return FAILED;
    }
}
