package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/** Console 2000: hills as the first consoles in three dimensions rendered them, round and shiny; a glossy ball for the sun, printed dots for the sky. */
final class VistaPlates extends Vista {
    private static final int[][] DARK = {
        { 0xFF0D1026, 0xFF1A2046, 0xFF36427C, 0xFFE6EDFF, 0xFF5A6AB0, 0xFF3A4786, 0xFF1F2850, 0xFFFFB52E },
        { 0xFF1E1636, 0xFF5A3560, 0xFFE07A5C, 0xFFFFC04A, 0xFF7A5C9C, 0xFF50407E, 0xFF292450, 0xFFFFB52E },
        { 0xFF2B4A9C, 0xFF5E86D2, 0xFFB4CEF2, 0xFFFFC23A, 0xFF6FB07A, 0xFF46905F, 0xFF2A6A4C, 0xFFFFB52E },
        { 0xFF242B48, 0xFF434C70, 0xFF7681A6, 0xFFDCE3F6, 0xFF5E6A92, 0xFF434D74, 0xFF2A3254, 0xFFE0A640 } };
    private static final int[][] LIGHT = {
        { 0xFF8E9FD2, 0xFFABB9E2, 0xFFD3DCF2, 0xFFFFFFFF, 0xFF8FA0D6, 0xFFA6B5E0, 0xFFC4CFEC, 0xFFF2A21C },
        { 0xFFB79CCB, 0xFFF0B6A4, 0xFFFFE2BC, 0xFFF58A2A, 0xFFB6A2D2, 0xFFC8B8DE, 0xFFDCD0EA, 0xFFF2A21C },
        { 0xFF7FB2F0, 0xFFAFD3F8, 0xFFE8F3FC, 0xFFF9B02A, 0xFF86CB92, 0xFFA2D8A8, 0xFFC2E6C4, 0xFFF2A21C },
        { 0xFF9BA7C4, 0xFFB6C0D6, 0xFFD9DFEA, 0xFFFFFFFF, 0xFF9CA9C6, 0xFFB2BDD4, 0xFFCDD5E4, 0xFFD99A3A } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }

    @Override void back(Canvas c) {
        sky(c);
        stars(c, 0xFFFFFFFF, 0.8f);
        // the dots of the print grow towards the ground
        float q = Math.max(4, s * 0.017f);
        for (int j = 0; j * q * 0.866f < hz; j++) {
            float y = j * q * 0.866f, k = Math.max(0, y / hz - 0.35f) / 0.65f;
            if (k <= 0) continue;
            p.setColor(alpha(light ? 0xFFFFFFFF : mix(ink[LOW], 0xFFFFFFFF, 0.30f), 0.42f * k));
            for (int i = 0; i * q < w + q; i++) c.drawCircle((i + (j % 2) * 0.5f) * q, y, q * 0.36f * k, p);
        }
        if (seen <= 0) return;
        float a = Math.min(1, seen * 1.2f), r = discR * 1.06f;
        glow(c, discX, discY, discR * 4.2f, ink[DISC], 0.40f * seen);
        ball(c, discX, discY, r, ink[DISC], a);
        if (!sun) return;
        // a ring of metal around it, as on a button of that time
        line.setStrokeWidth(Math.max(1.2f, s * 0.0070f));
        line.setColor(0xFF000000);
        line.setShader(new LinearGradient(discX - r, discY - r, discX + r, discY + r, alpha(0xFFFFFFFF, 0.9f * a), alpha(mix(ink[MID], 0xFF000000, 0.35f), 0.9f * a), Shader.TileMode.CLAMP));
        c.drawCircle(discX, discY, r * 1.24f, line);
        line.setShader(null);
    }

    private void ball(Canvas c, float x, float y, float r, int colour, float a) {
        p.setColor(0xFF000000);
        p.setShader(new RadialGradient(x - r * 0.30f, y - r * 0.40f, r * 1.55f, new int[] { alpha(mix(colour, 0xFFFFFFFF, 0.60f), a), alpha(colour, a), alpha(mix(colour, 0xFF000000, light ? 0.22f : 0.42f), a) }, new float[] { 0, 0.48f, 1 }, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, p);
        p.setShader(down(y - r * 0.88f, y - r * 0.05f, alpha(0xFFFFFFFF, 0.80f * a), 0x00FFFFFF));
        box.set(x - r * 0.62f, y - r * 0.90f, x + r * 0.62f, y - r * 0.05f);
        c.drawOval(box, p);
        p.setShader(null);
    }

    /** One dome: lit from the upper left, its edge bright, a soft shade where it meets the next one. */
    private void dome(Canvas c, float x, float base, float rx, float ry, int colour) {
        c.save();
        c.clipRect(0, 0, w, h);
        box.set(x - rx, base - ry, x + rx, base + ry);
        Path q = new Path();
        q.addOval(box, Path.Direction.CW);
        for (int i = 3; i > 0; i--) trace(c, q, alpha(0xFF000000, light ? 0.025f : 0.09f), s * 0.012f * i);
        p.setColor(0xFF000000);
        p.setShader(new RadialGradient(x - rx * 0.32f, base - ry * 0.80f, Math.max(rx, ry) * 1.50f, new int[] { mix(colour, 0xFFFFFFFF, light ? 0.62f : 0.40f), colour, mix(colour, 0xFF000000, light ? 0.14f : 0.46f) }, new float[] { 0, 0.42f, 1 }, Shader.TileMode.CLAMP));
        c.drawPath(q, p);
        p.setShader(null);
        // the reflection of a window, as every renderer of the time put on everything
        c.clipPath(q);
        box.set(x - rx * 0.74f, base - ry * 0.94f, x + rx * 0.20f, base - ry * 0.40f);
        p.setColor(0xFFFFFFFF);
        p.setShader(down(box.top, box.bottom, alpha(0xFFFFFFFF, light ? 0.62f : 0.30f), 0x00FFFFFF));
        c.drawOval(box, p);
        p.setShader(null);
        c.restore();
        box.set(x - rx, base - ry, x + rx, base + ry);
        line.setColor(0xFF000000);
        line.setShader(down(base - ry, base - ry * 0.35f, alpha(0xFFFFFFFF, light ? 0.95f : 0.62f), 0x00FFFFFF));
        line.setStrokeWidth(Math.max(1, s * 0.0036f));
        c.drawArc(box, 180, 180, false, line);
        line.setShader(null);
    }

    @Override void front(Canvas c) {
        float end = small ? h : h * ground, wide = Math.max(1, w / s);
        int n = Math.round(4 * wide);
        for (int i = 0; i <= n; i++) dome(c, w * (i + 0.2f) / n, hz + s * 0.10f, s * (0.17f + 0.07f * hash(i, 91)), s * (0.16f + 0.13f * hash(i, 92)), ink[LIT]);
        n = Math.round(3 * wide);
        for (int i = 0; i <= n; i++) dome(c, w * (i + 0.55f) / n, hz + s * 0.20f, s * (0.24f + 0.07f * hash(i, 93)), s * (0.16f + 0.08f * hash(i, 94)), ink[HILL]);
        // a little tree or two: a ball on a stick
        for (int i = 0; i < Math.round(3 * wide); i++) {
            float x = w * (0.10f + 0.84f * (i + 0.6f * hash(i, 95)) / Math.round(3 * wide)), y = hz + s * (0.075f + 0.02f * hash(i, 96)), r = s * (0.019f + 0.008f * hash(i, 97));
            p.setColor(mix(ink[TREE], 0xFF000000, light ? 0.45f : 0.35f));
            c.drawRect(x - r * 0.14f, y - r, x + r * 0.14f, y + r * 1.4f, p);
            ball(c, x, y - r * 1.5f, r, mix(ink[HILL], ink[TREE], 0.5f), 1);
        }
        n = Math.round(2 * wide);
        for (int i = 0; i <= n; i++) dome(c, w * (i + 0.1f) / n, hz + s * 0.34f, s * (0.42f + 0.08f * hash(i, 98)), s * (0.22f + 0.04f * hash(i, 99)), ink[TREE]);
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.05f, end, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.05f, w, h + 1, p);
        p.setShader(null);
        p.setColor(ink[GROUND]);
        c.drawRect(0, end, w, h + 1, p);
    }

    /** Coins of amber that turn above the hills. */
    @Override void land(Canvas c, float t) {
        if (wet(code) || snowy(code)) return;
        int n = Math.round(5 * Math.max(1, w / s));
        for (int i = 0; i < n; i++) {
            float x = w * (0.30f + 0.09f * i / Math.max(1, w / s)), y = hz + s * (0.030f - 0.040f * (float) Math.sin(Math.PI * (i % 5) / 4.0)), r = s * 0.0125f, turn = (float) Math.cos(t * 2.4f - i * 0.5f), q = Math.max(0.14f, Math.abs(turn));
            p.setColor(mix(ink[WATER], 0xFF000000, 0.30f));
            box.set(x - r * q - s * 0.0018f, y - r, x + r * q + s * 0.0018f, y + r);
            c.drawOval(box, p);
            p.setColor(mix(ink[WATER], 0xFFFFFFFF, 0.15f + 0.35f * q));
            box.set(x - r * q, y - r, x + r * q, y + r);
            c.drawOval(box, p);
            p.setColor(ink[WATER]);
            box.set(x - r * q * 0.62f, y - r * 0.66f, x + r * q * 0.62f, y + r * 0.66f);
            c.drawOval(box, p);
        }
    }
}
