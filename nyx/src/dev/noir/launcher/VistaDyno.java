package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.Path;

/** Banc d'essai: heights drawn as the curves of a rolling road, one run after the other, on squared paper. */
final class VistaDyno extends Vista {
    private static final int[][] DARK = {
        { 0xFF0C0F12, 0xFF11161B, 0xFF1C242D, 0xFFE8EDF2, 0xFF1B222A, 0xFF151B21, 0xFF101418, 0xFFFF5A4D },
        { 0xFF17151C, 0xFF382630, 0xFF9C5648, 0xFFFFD49A, 0xFF33272E, 0xFF231D23, 0xFF141518, 0xFFFF6A54 },
        { 0xFF14344E, 0xFF2C5E80, 0xFF88AEC0, 0xFFFFF4D8, 0xFF35576C, 0xFF24404F, 0xFF152029, 0xFFFF6E5E },
        { 0xFF181D22, 0xFF2C343C, 0xFF56616B, 0xFFDDE2E7, 0xFF303941, 0xFF222930, 0xFF14181C, 0xFFE0705F } };
    private static final int[][] LIGHT = {
        { 0xFFB6BAC4, 0xFFCDD0D6, 0xFFE8E8E8, 0xFFFFFFFF, 0xFFD0D3D8, 0xFFDDDFE0, 0xFFEBEBE8, 0xFFCF2A1E },
        { 0xFFCDC2CE, 0xFFF2CDB8, 0xFFFDEBCC, 0xFFFF7A3A, 0xFFEBD3C6, 0xFFF2E2D4, 0xFFF6EDE0, 0xFFCF2A1E },
        { 0xFFB4D6EA, 0xFFD2E7F1, 0xFFF8F8F2, 0xFFFFB43C, 0xFFDCE7EA, 0xFFE8EEEC, 0xFFF3F3EC, 0xFFCF2A1E },
        { 0xFFC4C8CC, 0xFFD8DADC, 0xFFEEEDEA, 0xFFFFFFFF, 0xFFD6D8DA, 0xFFE2E3E3, 0xFFEEEDEA, 0xFFB4473C } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }
    @Override float round() { return 0.3f; }

    @Override void back(Canvas c) {
        sky(c);
        // squared paper
        float q = s * 0.052f, base = hz + s * 0.02f;
        for (int i = 0; i * q < w; i++) { p.setColor(alpha(ink[INK], (light ? 0.10f : 0.075f) * (i % 5 == 0 ? 1.8f : 1))); c.drawRect(i * q, 0, i * q + 1, base, p); }
        for (int j = 0; base - j * q > 0; j++) { float y = base - j * q; p.setColor(alpha(ink[INK], (light ? 0.10f : 0.075f) * (j % 5 == 0 ? 1.8f : 1) * past(y))); c.drawRect(0, y, w, y + 1, p); }
        stars(c, tone(0xFFFFFFFF), 0.6f);
        if (seen <= 0) return;
        glow(c, discX, discY, discR * 4.5f, ink[DISC], (light ? 0.38f : 0.30f) * seen);
        p.setColor(alpha(ink[DISC], Math.min(1, seen * 1.2f)));
        c.drawCircle(discX, discY, discR * 0.74f, p);
        // read off on both axes
        line.setColor(alpha(ink[INK], 0.42f));
        line.setStrokeWidth(Math.max(1, s * 0.0020f));
        line.setPathEffect(new android.graphics.DashPathEffect(new float[] { s * 0.010f, s * 0.008f }, 0));
        c.drawLine(discX, discY + discR * 1.1f, discX, hz, line);
        c.drawLine(discX - discR * 1.1f, discY, discX - s * 0.26f, discY, line);
        line.setPathEffect(null);
        line.setStrokeWidth(Math.max(1, s * 0.0028f));
        c.drawCircle(discX, discY, discR * 1.05f, line);
    }

    /** One of the runs: it climbs, holds, and drops; its place, its height, its breadth. */
    private float run(int row, float x) {
        float at = (x - w * X[row]) / (s * WIDE_[row]) ;
        float up = 1 / (1 + (float) Math.exp(-at * 7)), fall = at > 0.46f ? 1 - 0.62f * smooth((at - 0.46f) / 0.60f) : 1;
        return base(row) - s * TALL[row] * (0.12f + 0.88f * up) * fall - s * 0.006f * (float) Math.sin(at * 9 + row);
    }
    private float base(int row) { return hz + s * (0.012f + 0.034f * row); }
    private static final float[] X = { 0.18f, 0.62f, 0.34f, 0.80f, 0.10f }, WIDE_ = { 0.40f, 0.34f, 0.44f, 0.36f, 0.50f }, TALL = { 0.235f, 0.190f, 0.150f, 0.115f, 0.070f };

    private Path curve(int row, boolean closed) {
        Path o = new Path();
        float step = Math.max(2, s * 0.012f);
        if (closed) o.moveTo(-step, h + s); else o.moveTo(-step, run(row, -step));
        for (float x = -step; x <= w + step * 2; x += step) o.lineTo(x, run(row, x));
        if (closed) { o.lineTo(w + step * 2, h + s); o.close(); }
        return o;
    }

    private int pen(int row) { return row % 2 == 0 ? ink[WATER] : tone(light ? 0xFF1B57B0 : 0xFF5AA6FF); }

    @Override void front(Canvas c) {
        float end = h * ground, big = small || w > h * 1.4f ? 1 : 0.8f;
        c.save();
        c.scale(1, big, 0, hz);
        for (int row = 0; row < 5; row++) {
            Path q = curve(row, true);
            int body = mix(mix(ink[LIT], ink[TREE], row / 4f), ink[LOW], 0.10f * (1 - row / 4f));
            fill(c, q, down(base(row) - s * TALL[row], base(row) + s * 0.05f, mix(body, pen(row), light ? 0.16f : 0.20f), body));
            // earlier runs under the last one
            c.save();
            c.clipPath(q);
            for (int k = 1; k < 4; k++) { c.save(); c.translate(0, k * s * 0.017f); trace(c, curve(row, false), alpha(pen(row), (light ? 0.34f : 0.30f) - 0.07f * k), Math.max(1, s * 0.0022f)); c.restore(); }
            c.restore();
            trace(c, curve(row, false), alpha(pen(row), 0.55f + 0.11f * row), Math.max(1.4f, s * (0.0036f + 0.0008f * row)));
        }
        c.restore();
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.06f, end, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.06f, w, h + 1, p);
        p.setShader(null);
    }

    /** The needle of the bench follows two of the curves. */
    @Override void land(Canvas c, float t) {
        float big = small || w > h * 1.4f ? 1 : 0.8f;
        for (int i = 0; i < 2; i++) {
            int row = i == 0 ? 0 : 3;
            float q = frac(t * 0.045f + 0.5f * i), x = w * (-0.05f + 1.10f * q), y = hz + (run(row, x) - hz) * big, a = Math.min(1, Math.min(q, 1 - q) * 9);
            // hidden behind the curves before it
            boolean hidden = false;
            for (int k = row + 1; k < 5; k++) if (hz + (run(k, x) - hz) * big < y) hidden = true;
            if (hidden) continue;
            line.setColor(alpha(pen(row), 0.45f * a));
            line.setStrokeWidth(Math.max(1, s * 0.0020f));
            c.drawLine(x, y - s * 0.030f, x, y + s * 0.030f, line);
            p.setColor(alpha(pen(row), 0.28f * a)); c.drawCircle(x, y, s * 0.018f, p);
            p.setColor(alpha(light ? 0xFFFFFFFF : ink[INK], a)); c.drawCircle(x, y, s * 0.0088f, p);
            p.setColor(alpha(pen(row), a)); c.drawCircle(x, y, s * 0.0052f, p);
        }
    }
}
