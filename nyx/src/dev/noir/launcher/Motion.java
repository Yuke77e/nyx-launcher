package dev.noir.launcher;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.TimeInterpolator;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;

/**
 * How much the interface moves (everything, only what answers a touch, or nothing) and in what manner.
 * Both are set for each theme.
 */
final class Motion {
    static final int FULL = 0, LIGHT = 1, NONE = 2;
    static final String[] NAMES = { "Complètes", "Légères", "Non" };
    static int level = NONE;

    static final int SUBTLE = 0, CALM = 1, SPRINGY = 2, SNAPPY = 3, PLAYFUL = 4;
    static final String[] STYLES = { "Discret", "Calme", "Ressort", "Vif", "Joueur" };
    static int style = SUBTLE;
    /** things lean under the finger instead of only sinking */
    static boolean relief;

    /** starts fast, lands softly */
    static final PathInterpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);

    private static final float[] PACE = { 1, 1.9f, 1.4f, 0.85f, 1.6f };
    /** for what travels, and for small rewards; the damping and speed of each style are those of Keyframery's motion styles */
    private static final TimeInterpolator[] MOVE = { EASE, EASE, new Spring(0.68f, 10.2f), new Spring(0.85f, 8.0f), new Spring(0.56f, 9.7f) };
    private static final TimeInterpolator[] POP = { EASE, new Spring(0.80f, 8.0f), new Spring(0.50f, 13.8f), new Spring(0.68f, 9.6f), new Spring(0.37f, 15.0f) };

    /** A weight on a spring, let go at 0 and at rest at 1. */
    private static final class Spring implements TimeInterpolator {
        private final float damp, speed, turn, end;
        Spring(float damping, float omega) {
            damp = damping * omega;
            speed = omega * (float) Math.sqrt(1 - damping * damping);
            turn = damp / speed;
            end = at(1);
        }
        private float at(float t) { return 1 - (float) (Math.exp(-damp * t) * (Math.cos(speed * t) + turn * Math.sin(speed * t))); }
        @Override public float getInterpolation(float t) { return at(t) + (1 - end) * t; }
    }

    static TimeInterpolator move() { return MOVE[style]; }
    static TimeInterpolator pop() { return POP[style]; }
    static long time(int ms) { return Math.round(ms * PACE[style]); }
    private static boolean springs() { return style >= SPRINGY; }

    /** scenery that moves by itself */
    static boolean ambient() { return level == FULL; }
    static boolean on() { return level != NONE; }

    /** Brings a view from where it was put to its place: it fades in plainly, only what travels may overshoot. */
    private static void settle(View v, int ms, int delay) {
        if (!springs()) {
            v.animate().alpha(1).translationX(0).translationY(0).scaleX(1).scaleY(1).setStartDelay(delay).setDuration(time(ms)).setInterpolator(EASE)
                    .withEndAction(new Undelay(v)).start();
            return;
        }
        v.animate().alpha(1).setStartDelay(delay).setDuration(time(ms) / 2).setInterpolator(EASE).withEndAction(new Undelay(v)).start();
        ObjectAnimator a = ObjectAnimator.ofPropertyValuesHolder(v, PropertyValuesHolder.ofFloat(View.TRANSLATION_X, 0), PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, 0),
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1), PropertyValuesHolder.ofFloat(View.SCALE_Y, 1));
        a.setInterpolator(move());
        a.setStartDelay(delay);
        a.setDuration(time(ms));
        a.start();
    }

    private static void put(View v, float x, float y, float size) {
        v.setAlpha(0);
        v.setTranslationX(x);
        v.setTranslationY(y);
        v.setScaleX(size);
        v.setScaleY(size);
    }

    /** The children come in one after the other, rising a little. */
    static void arrive(ViewGroup g, int each) { arrive(g, each, 0); }

    /** @param side 1: from the right, -1: from the left, 0: from below */
    static void arrive(ViewGroup g, int each, int side) {
        if (!on()) return;
        for (int i = 0; i < g.getChildCount(); i++) {
            View v = g.getChildAt(i);
            if (surface(v)) continue;
            put(v, side * Ui.u(56), side == 0 ? Ui.u(24) : 0, 0.97f);
            settle(v, 380, (int) time(i * each));
        }
    }

    /** A page takes its place. */
    static void rise(View v) { from(v, 0); }

    /** A page comes from the side one went to. */
    static void from(View v, int side) {
        if (!on()) return;
        put(v, side * Ui.u(48), side == 0 ? Ui.u(20) : 0, 1);
        settle(v, 280, 0);
    }

    /** A small window opens. */
    static void pop(View v) {
        if (!on()) return;
        put(v, 0, 0, 0.92f);
        settle(v, 220, 0);
    }

    // ---- under the finger

    /** A tile is held at this point. */
    static void hold(View v, float x, float y) {
        if (!on() || !relief || surface(v)) { v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).start(); return; }
        float w = Math.max(1, v.getWidth()), h = Math.max(1, v.getHeight());
        // the same travel at the edges whatever the size
        float ax = Math.min(8, 1500f * Ui.scale / w), ay = Math.min(8, 1500f * Ui.scale / h);
        v.animate().rotationY((x / w * 2 - 1) * ax).rotationX((1 - y / h * 2) * ay).scaleX(0.985f).scaleY(0.985f).setDuration(160).setInterpolator(EASE).start();
    }

    static void letGo(View v) {
        if (!on() || !relief || surface(v)) { v.animate().scaleX(1f).scaleY(1f).setDuration(140).start(); return; }
        v.animate().rotationX(0).rotationY(0).scaleX(1f).scaleY(1f).setDuration(time(420)).setInterpolator(pop()).start();
    }

    /** A button goes down or comes back. */
    static void press(View v, boolean down) {
        if (!on()) return;
        float to = !down ? 1 : relief ? 1.07f : 0.94f;
        v.animate().scaleX(to).scaleY(to).setStartDelay(0).setDuration(down ? 110 : time(380)).setInterpolator(down ? EASE : pop()).start();
    }

    /** A 3D or video surface doesn't fade and lags behind: those tiles are simply there. */
    static boolean surface(View v) {
        if (v instanceof android.view.SurfaceView) return true;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) if (surface(((ViewGroup) v).getChildAt(i))) return true;
        return false;
    }

    /** The delay stays in the view's animator: it would hold back the answer to the next touch. */
    private static final class Undelay implements Runnable {
        private final View v;
        Undelay(View v) { this.v = v; }
        @Override public void run() { v.animate().setStartDelay(0); }
    }

    private Motion() {}
}
