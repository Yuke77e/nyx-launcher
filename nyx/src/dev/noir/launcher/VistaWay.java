package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.Path;

/** A landscape with a way that goes from the foot of the picture to the horizon. */
abstract class VistaWay extends Vista {
    /** where the way leaves the picture */
    float foot;

    /** The middle of the way at this distance, 0 on the horizon, 1 at the foot; and half its width. */
    float middle(float a) { float b = 1 - a; return w * (0.50f + 0.17f * (float) Math.sin(b * 3.6f) * b - 0.03f * a); }
    float half(float a) { return Math.max(w, s) * (0.006f + 0.40f * a * a); }
    float down(float a) { return hz + (foot - hz) * a; }

    /** A strip along the way, from one share of its half width to another, between two distances. */
    void strip(Canvas c, float in, float out, float a, float b, int colour) {
        Path q = new Path();
        int n = Math.max(1, Math.round((b - a) * 18));
        for (int i = 0; i <= n; i++) { float d = a + (b - a) * i / n; if (i == 0) q.moveTo(middle(d) + in * half(d), down(d)); else q.lineTo(middle(d) + in * half(d), down(d)); }
        for (int i = n; i >= 0; i--) { float d = a + (b - a) * i / n; q.lineTo(middle(d) + out * half(d), down(d)); }
        q.close();
        p.setColor(colour);
        c.drawPath(q, p);
    }

    /** The picture runs into the ground of the words below it. */
    void sink(Canvas c, float end) {
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.02f, end + s * 0.05f, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.02f, w, h + 1, p);
        p.setShader(null);
    }
}
