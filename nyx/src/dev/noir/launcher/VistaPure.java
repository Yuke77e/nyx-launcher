package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.Path;

/** Électrique: three folds of land, a thread of light for a road, and what runs along it. */
final class VistaPure extends VistaWay {
    private static final int[][] DARK = {
        { 0xFF04060B, 0xFF091220, 0xFF16304C, 0xFFEAF6FF, 0xFF0E1D30, 0xFF0A1422, 0xFF060B13, 0xFF6BCDFF },
        { 0xFF0F1530, 0xFF3C3660, 0xFFE09A78, 0xFFFFE2B4, 0xFF2C3050, 0xFF1B2038, 0xFF0D111E, 0xFF9CD8FF },
        { 0xFF0F3868, 0xFF2F73A8, 0xFFBCDEEC, 0xFFFFF8E2, 0xFF4A86A8, 0xFF2C5A78, 0xFF162F44, 0xFFE6F8FF },
        { 0xFF161E28, 0xFF303E4C, 0xFF687A8A, 0xFFE2EAF0, 0xFF384858, 0xFF24303C, 0xFF131A22, 0xFFB4DCF2 } };
    private static final int[][] LIGHT = {
        { 0xFFA2B8D6, 0xFFC2D2E6, 0xFFE8EEF6, 0xFFFFFFFF, 0xFFA8BCD6, 0xFFBECDE0, 0xFFD8E1EC, 0xFF1E7FE0 },
        { 0xFFBCBCE2, 0xFFF4CCBC, 0xFFFFEBCC, 0xFFFF8A44, 0xFFD0B8CC, 0xFFD8CAD8, 0xFFE6DFE6, 0xFF1E7FE0 },
        { 0xFF8CC8F2, 0xFFBEE2F8, 0xFFF4FAFC, 0xFFFFCB52, 0xFFA8CFE6, 0xFFC0DCEA, 0xFFDAEAF2, 0xFF1476DC },
        { 0xFFBAC4CF, 0xFFD0D8E0, 0xFFEBEFF3, 0xFFFFFFFF, 0xFFB2BECA, 0xFFC4CDD6, 0xFFDBE1E7, 0xFF3A7CB8 } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }

    @Override float middle(float a) { float b = 1 - a; return w * (0.60f + 0.30f * (float) Math.sin(b * 4.9f + 0.4f) * b - 0.22f * a); }

    @Override void back(Canvas c) {
        sky(c);
        stars(c, tone(0xFFFFFFFF), 0.6f);
        // the last light along the horizon
        glow(c, w * 0.60f, hz, Math.max(w, s) * 0.55f, light ? 0xFFFFFFFF : mix(ink[LOW], ink[WATER], 0.4f), light ? 0.55f : 0.34f);
        if (seen <= 0) return;
        glow(c, discX, discY, discR * 5, ink[DISC], (light ? 0.40f : 0.32f) * seen);
        p.setColor(alpha(ink[DISC], Math.min(1, seen * 1.2f)));
        c.drawCircle(discX, discY, discR * 0.80f, p);
    }

    /** the road as a thread: from the crest down to the foot */
    private float[] px, py;

    private void lay(float end) {
        foot = end + s * 0.04f;
        int n = 72;
        if (px != null && px.length == n + 1) return;
        px = new float[n + 1]; py = new float[n + 1];
        for (int i = 0; i <= n; i++) { float a = (float) Math.pow(i / (float) n, 1.7); px[i] = middle(a); py[i] = hz + s * 0.052f + (foot - hz - s * 0.052f) * a; }
    }

    private void thread(Canvas c, float from, float to, int colour, float a, float wide) {
        // wider as it comes near
        int n = px.length - 1;
        line.setStrokeCap(android.graphics.Paint.Cap.ROUND);
        for (int i = Math.max(0, (int) (from * n)); i < Math.min(n, (int) Math.ceil(to * n)); i++) {
            float z = i / (float) n;
            line.setColor(alpha(colour, a * Math.min(1, z * 6)));
            line.setStrokeWidth(Math.max(1, wide * (0.25f + 1.9f * z * z)));
            c.drawLine(px[i], py[i], px[i + 1], py[i + 1], line);
        }
    }

    @Override void front(Canvas c) {
        float end = small ? h : h * ground;
        px = null;
        lay(end);
        fill(c, skyline(14, hz + s * 0.02f, s * 0.24f, 1.25f, 0, h + s), down(hz - s * 0.20f, hz + s * 0.05f, ink[LIT], mix(ink[LIT], ink[LOW], 0.42f)));
        Path mid = skyline(26, hz + s * 0.055f, s * 0.13f, 1.7f, 0, h + s);
        fill(c, mid, down(hz - s * 0.08f, hz + s * 0.10f, ink[HILL], mix(ink[HILL], ink[LOW], 0.20f)));
        trace(c, mid, alpha(mix(ink[LOW], 0xFFFFFFFF, light ? 0.6f : 0.15f), 0.30f), Math.max(1, s * 0.0022f));
        p.setColor(0xFFFFFFFF);
        p.setShader(down(hz + s * 0.045f, end, mix(ink[TREE], ink[HILL], 0.45f), ink[TREE]));
        c.drawPath(skyline(5, hz + s * 0.062f, s * 0.022f, 1.4f, 0, h + s), p);
        p.setShader(null);
        for (int i = 0; i < 4; i++) thread(c, 0, 1, ink[WATER], i == 3 ? light ? 0.75f : 0.62f : light ? 0.045f : 0.055f, s * (i == 3 ? 0.0040f : 0.040f - 0.012f * i));
        sink(c, h * ground);
    }

    /** Pulses along the thread, both ways. */
    @Override void land(Canvas c, float t) {
        lay(small ? h : h * ground);
        int green = tone(light ? 0xFF10A060 : 0xFF4CF0A0), head = light ? 0xFFFFFFFF : mix(ink[WATER], 0xFFFFFFFF, 0.6f), n = px.length - 1;
        for (int k = 0; k < 3; k++) {
            boolean coming = k != 1;
            float q = frac(t * (0.11f + 0.02f * k) + k * 0.37f), at = coming ? q : 1 - q, l = 0.16f, a = Math.min(1, Math.min(q, 1 - q) * 8);
            int col = k == 1 ? green : ink[WATER];
            for (int i = 0; i < 8; i++) { float f = at + (coming ? -1 : 1) * l * i / 8, g = at + (coming ? -1 : 1) * l * (i + 1) / 8; thread(c, Math.max(0, Math.min(f, g)), Math.min(1, Math.max(f, g)), col, a * (1 - i / 8f) * 0.9f, s * 0.0068f * (1 - i / 10f)); }
            int i = Math.min(n, Math.max(0, Math.round(at * n)));
            float z = i / (float) n, r = s * (0.0030f + 0.0085f * z * z);
            if (small ? py[i] > h : py[i] > h * ground) continue;
            p.setColor(alpha(col, 0.22f * a)); c.drawCircle(px[i], py[i], r * 4, p);
            p.setColor(alpha(head, a)); c.drawCircle(px[i], py[i], r, p);
        }
        sink(c, h * ground);
    }
}
