package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.Path;

/** Studio: the hills are the traces of an oscilloscope, the sun is a knob that says how far the day has gone, sixteen keys at the foot. */
final class VistaSynth extends Vista {
    private static final int[][] DARK = {
        { 0xFF100F0D, 0xFF161411, 0xFF241E18, 0xFFF2E9D8, 0xFF1D1915, 0xFF191612, 0xFF13110F, 0xFFFF8A3A },
        { 0xFF1C1310, 0xFF43241A, 0xFFB2542A, 0xFFFFD79A, 0xFF33211A, 0xFF241914, 0xFF16110E, 0xFFFFB24A },
        { 0xFF2B3436, 0xFF56635F, 0xFFB9AF95, 0xFFFFF3D8, 0xFF423D34, 0xFF2C2822, 0xFF191713, 0xFFFFA24E },
        { 0xFF1A1A18, 0xFF32312D, 0xFF5E5A51, 0xFFE4DDCE, 0xFF2D2A25, 0xFF22201C, 0xFF161512, 0xFFD08A5A } };
    private static final int[][] LIGHT = {
        { 0xFFB4ADA0, 0xFFCAC3B5, 0xFFE6DECF, 0xFFFFFFFF, 0xFFCFC8BA, 0xFFDAD3C5, 0xFFE6DFD2, 0xFFC4500C },
        { 0xFFCDB19E, 0xFFEFC39C, 0xFFFBE3BC, 0xFFF08A2A, 0xFFDDC8B0, 0xFFE4D6C2, 0xFFEBE2D4, 0xFFC4400C },
        { 0xFFB2CACC, 0xFFD3DED8, 0xFFF5EEDC, 0xFFF7A72E, 0xFFD8D6C8, 0xFFE0DBCD, 0xFFEAE4D7, 0xFFC4500C },
        { 0xFFB9B4AA, 0xFFCDC8BD, 0xFFE4DED2, 0xFFFFFFFF, 0xFFCFC9BE, 0xFFD9D3C7, 0xFFE4DED2, 0xFFA8643A } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }
    @Override float round() { return 0.35f; }

    @Override void back(Canvas c) {
        sky(c);
        // the grid of the screen
        float q = s * 0.075f;
        p.setColor(alpha(ink[INK], light ? 0.10f : 0.055f));
        for (float x = discX % q; x < w; x += q) c.drawRect(x, 0, x + Math.max(1, s * 0.0014f), hz, p);
        for (float y = hz; y > 0; y -= q) { p.setColor(alpha(ink[INK], (light ? 0.10f : 0.055f) * past(y))); c.drawRect(0, y, w, y + Math.max(1, s * 0.0014f), p); }
        stars(c, tone(0xFFF6E9D0), 0.6f);
        if (seen <= 0) return;
        float a = Math.min(1, seen * 1.2f), r = discR * 0.92f;
        glow(c, discX, discY, discR * 4.6f, ink[DISC], (light ? 0.36f : 0.30f) * seen);
        // the marks around it: lit as far as the day, or the night, has gone
        float gone = Math.max(0, Math.min(1, way));
        for (int i = 0; i <= 10; i++) {
            double g = Math.toRadians(-135 + 27 * i);
            float x = (float) Math.sin(g), y = -(float) Math.cos(g);
            line.setColor(alpha(i / 10f <= gone + 0.02f ? ink[WATER] : ink[INK], i / 10f <= gone + 0.02f ? a : 0.35f * a));
            line.setStrokeWidth(Math.max(1, s * 0.0042f));
            c.drawLine(discX + x * r * 1.22f, discY + y * r * 1.22f, discX + x * r * 1.42f, discY + y * r * 1.42f, line);
        }
        p.setColor(alpha(ink[DISC], a));
        c.drawCircle(discX, discY, r, p);
        line.setColor(alpha(mix(ink[DISC], 0xFF000000, light ? 0.16f : 0.22f), a));
        line.setStrokeWidth(Math.max(1, s * 0.0034f));
        c.drawCircle(discX, discY, r * 0.80f, line);
        double g = Math.toRadians(-135 + 270 * gone);
        line.setColor(alpha(light && ink[DISC] == 0xFFFFFFFF ? 0xFF2A261E : 0xFF241C12, a));
        line.setStrokeWidth(Math.max(1.4f, s * 0.0070f));
        c.drawLine(discX + (float) Math.sin(g) * r * 0.22f, discY - (float) Math.cos(g) * r * 0.22f, discX + (float) Math.sin(g) * r * 0.82f, discY - (float) Math.cos(g) * r * 0.82f, line);
    }

    /** Height of one of the traces, at rest; t: they run. */
    private float wave(int row, float x, float t) {
        float a = x / s, calm = 0.55f + 0.45f * (float) Math.sin(a * (1.3f + 0.5f * row) + row * 2.1f + 0.4f);
        float v = 0.60f * (float) Math.sin(a * (9 + 3 * row) + t * (0.7f - 0.2f * row) + row) + 0.28f * (float) Math.sin(a * (21 + 5 * row) - t * 1.1f) + 0.12f * (float) Math.sin(a * 47 + t * 2.0f + row);
        return base(row) - s * TALL[row] * (0.45f + 0.55f * calm) * (0.62f + 0.38f * v);
    }
    private static final float[] TALL = { 0.185f, 0.135f, 0.085f };
    private float base(int row) { return hz + s * (0.020f + 0.036f * row); }
    private final Path path = new Path();
    private Path trace(int row, float t, boolean closed) {
        path.reset();
        float step = Math.max(2, s * 0.011f);
        for (float x = -step; x <= w + step * 2; x += step) if (x == -step) path.moveTo(x, wave(row, x, t)); else path.lineTo(x, wave(row, x, t));
        if (closed) { path.lineTo(w + step * 2, h + s); path.lineTo(-step, h + s); path.close(); }
        return path;
    }

    private float keysTop() { return hz + s * (small ? 0.110f : 0.112f); }

    @Override void front(Canvas c) {
        float end = small ? h + 1 : h * ground, y = keysTop();
        // under the keys, the edge of the panel
        p.setColor(0xFFFFFFFF);
        p.setShader(down(y - s * 0.030f, y, mix(ink[TREE], 0xFFFFFFFF, light ? 0.35f : 0.05f), ink[TREE]));
        c.drawRect(0, y - s * 0.022f, w, h + 1, p);
        p.setShader(null);
        p.setColor(alpha(0xFF000000, light ? 0.18f : 0.55f));
        c.drawRect(0, y - s * 0.024f, w, y - s * 0.020f, p);
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.025f, end, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.025f, w, h + 1, p);
        p.setShader(null);
    }

    /** What runs on the screen, before the clouds hide it. */
    @Override void land(Canvas c, float t) {
        c.save();
        c.clipRect(0, 0, w, keysTop() - s * 0.022f);
        for (int row = 0; row < 3; row++) {
            int body = row == 0 ? ink[LIT] : row == 1 ? ink[HILL] : ink[TREE], pen = row == 0 ? ink[WATER] : mix(ink[WATER], tone(light ? 0xFF8A6400 : 0xFFF2C431), row * 0.5f);
            Path q = trace(row, t * 0.8f, true);
            fill(c, q, down(base(row) - s * TALL[row], base(row) + s * 0.05f, mix(body, pen, light ? 0.20f : 0.22f), body));
            q = trace(row, t * 0.8f, false);
            trace(c, q, alpha(pen, light ? 0.16f : 0.20f), s * 0.016f);
            trace(c, q, alpha(pen, 0.92f), Math.max(1.4f, s * 0.0052f));
        }
        c.restore();
        // sixteen keys, one after the other
        float y = keysTop(), end = small ? h : h * ground, hi = Math.min(s * 0.070f, end - y - s * 0.012f), in = s * 0.03f, gap = s * 0.010f;
        if (hi < s * 0.02f) return;
        int n = w > s * 1.7f ? 32 : 16, now = (int) (t * 4) % n;
        float wide = (w - 2 * in - gap * (n - 1)) / n;
        for (int i = 0; i < n; i++) {
            float x = in + i * (wide + gap);
            int full = Waveform.key(i % 16 / 4, 0);
            boolean on = i == now, beat = hash(i % 16, 77) > 0.45f;
            box.set(x, y, x + wide, y + hi);
            p.setColor(mix(full, 0xFF000000, light ? 0.24f : 0.55f));
            c.drawRoundRect(box, s * 0.006f, s * 0.006f, p);
            box.set(x, y, x + wide, y + hi * 0.86f);
            p.setColor(mix(full, light ? 0xFFFFFFFF : ink[TREE], light ? on ? 0 : 0.12f : on && beat ? 0 : beat ? 0.34f : 0.55f));
            c.drawRoundRect(box, s * 0.006f, s * 0.006f, p);
            p.setColor(on ? 0xFFFFFFFF : 0x73000000);
            c.drawCircle(x + wide / 2, y + hi * 0.20f, Math.min(s * 0.0056f, wide * 0.18f), p);
        }
    }
}
