package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.Shader;

/** Cocon: a cabin among the firs, its windows lit when the evening comes, smoke rising straight up. */
final class VistaCabin extends Vista {
    private static final int[][] DARK = {
        { 0xFF1A1220, 0xFF2F2132, 0xFF5E3F46, 0xFFFFEAC8, 0xFF3E2C3A, 0xFF2E2029, 0xFF1F1519, 0xFF2A1D22 },
        { 0xFF3A2036, 0xFF8E4850, 0xFFF39A66, 0xFFFFE0AE, 0xFF704250, 0xFF4B2C38, 0xFF2B1A20, 0xFF452A30 },
        { 0xFF453F5A, 0xFF7C5E6C, 0xFFDBA682, 0xFFFFF0CE, 0xFF8A6A74, 0xFF5F4A50, 0xFF33292A, 0xFF5A4646 },
        { 0xFF3A3338, 0xFF62565A, 0xFF9A8A86, 0xFFEFE2D6, 0xFF655658, 0xFF4A3E40, 0xFF2A2324, 0xFF473B3C } };
    private static final int[][] LIGHT = {
        { 0xFFB7A6C2, 0xFFD3BCC8, 0xFFF1DCD2, 0xFFFFFFFF, 0xFFB89FB0, 0xFFC9B0B4, 0xFFE9D6C8, 0xFFD6BFBC },
        { 0xFFE0A9B0, 0xFFF8C6A8, 0xFFFFE8C2, 0xFFF0843C, 0xFFD69C9A, 0xFFE0B09E, 0xFFF3DCC4, 0xFFEAC3AC },
        { 0xFFF3CDB2, 0xFFF9E0C6, 0xFFFFF5E4, 0xFFF2AE4C, 0xFFDDB6A2, 0xFFC9B596, 0xFFEFE2C8, 0xFFE2CDB0 },
        { 0xFFCDBDB6, 0xFFDDD0C8, 0xFFF0E7DE, 0xFFFFFFFF, 0xFFC0ADA6, 0xFFCDBCB0, 0xFFE8DCCF, 0xFFD6C7BB } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }

    @Override void back(Canvas c) {
        sky(c);
        stars(c, tone(0xFFFFF0D8), 0.75f);
        if (seen <= 0) return;
        glow(c, discX, discY, discR * 6, ink[DISC], (light ? 0.55f : 0.40f) * seen);
        p.setColor(alpha(ink[DISC], Math.min(1, seen * 1.2f)));
        c.drawCircle(discX, discY, discR, p);
    }

    private float cx, cy, cs;

    private void fir(Canvas c, float x, float y, float hi, int colour) {
        Path q = new Path();
        for (int i = 0; i < 3; i++) {
            float top = y - hi * (1 - 0.24f * i), foot = y - hi * (0.52f - 0.20f * i), half = hi * (0.15f + 0.055f * i);
            q.moveTo(x, top);
            q.quadTo(x + half * 0.45f, foot - hi * 0.08f, x + half, foot);
            q.quadTo(x, foot + hi * 0.045f, x - half, foot);
            q.quadTo(x - half * 0.45f, foot - hi * 0.08f, x, top);
            q.close();
        }
        p.setColor(colour);
        c.drawPath(q, p);
        c.drawRect(x - hi * 0.022f, y - hi * 0.14f, x + hi * 0.022f, y, p);
        if (snowy(code)) {
            p.setColor(alpha(tone(0xFFFFFFFF), 0.75f));
            for (int i = 0; i < 3; i++) { float foot = y - hi * (0.52f - 0.20f * i), half = hi * (0.15f + 0.055f * i); Path k = new Path(); k.moveTo(x - half * 0.9f, foot - hi * 0.005f); k.quadTo(x - half * 0.3f, foot - hi * 0.09f, x, foot - hi * 0.06f); k.quadTo(x - half * 0.2f, foot, x - half * 0.9f, foot - hi * 0.005f); k.close(); c.drawPath(k, p); }
        }
    }

    @Override void front(Canvas c) {
        float end = h * ground, lit = Math.max(0.25f, 1 - day * 0.85f);
        fill(c, massif(w * 0.40f, hz + s * 0.02f, s * summit(), 1.15f, h + s), down(hz - s * 0.26f, hz + s * 0.02f, ink[LIT], mix(ink[LIT], ink[LOW], 0.45f)));
        fill(c, skyline(5, hz + s * 0.045f, s * 0.12f, 3.2f, 0, h + s), down(hz - s * 0.07f, end, mix(ink[HILL], ink[LIT], 0.35f), ink[HILL]));
        for (int i = 0; i < Math.round(9 * w / s); i++) fir(c, w * (i + 0.3f + 0.4f * hash(i, 81)) / Math.round(9 * w / s), hz + s * (0.035f + 0.025f * hash(i, 82)), s * (0.055f + 0.045f * hash(i, 83)), mix(ink[HILL], ink[TREE], 0.45f));
        Path near = skyline(12, end - s * 0.005f, s * 0.075f, 2.2f, 0, h + s);
        fill(c, near, down(end - s * 0.09f, end + s * 0.06f, mix(ink[TREE], ink[HILL], light ? 0.35f : 0.25f), ink[TREE]));
        // the cabin
        cs = s * 0.105f; cx = w * 0.66f; cy = end - s * 0.030f;
        int wall = mix(ink[TREE], tone(0xFF8A5636), light ? 0.72f : 0.30f + 0.25f * day), roof = mix(ink[TREE], tone(0xFF3A2019), light ? 0.70f : 0.55f);
        glow(c, cx, cy - cs * 0.35f, cs * 2.6f, tone(0xFFFFB45E), 0.42f * lit * (light ? 0.7f : 1));
        p.setColor(wall);
        c.drawRect(cx - cs * 0.62f, cy - cs * 0.62f, cx + cs * 0.62f, cy, p);
        p.setColor(roof);
        c.drawRect(cx + cs * 0.24f, cy - cs * 1.22f, cx + cs * 0.42f, cy - cs * 0.6f, p);
        Path r = new Path();
        r.moveTo(cx - cs * 0.84f, cy - cs * 0.54f); r.lineTo(cx, cy - cs * 1.24f); r.lineTo(cx + cs * 0.84f, cy - cs * 0.54f); r.close();
        p.setPathEffect(new android.graphics.CornerPathEffect(cs * 0.06f));
        c.drawPath(r, p);
        if (snowy(code)) { p.setColor(alpha(tone(0xFFFFFFFF), 0.9f)); Path k = new Path(); k.moveTo(cx - cs * 0.80f, cy - cs * 0.60f); k.lineTo(cx, cy - cs * 1.27f); k.lineTo(cx + cs * 0.80f, cy - cs * 0.60f); k.lineTo(cx, cy - cs * 1.10f); k.close(); c.drawPath(k, p); }
        p.setPathEffect(null);
        int warm = mix(mix(wall, 0xFF000000, 0.2f), tone(0xFFFFCE7E), lit);
        for (int i = 0; i < 2; i++) {
            float x = cx + cs * (i == 0 ? -0.40f : 0.14f);
            p.setColor(warm);
            box.set(x, cy - cs * 0.44f, x + cs * 0.26f, cy - cs * 0.14f);
            c.drawRoundRect(box, cs * 0.03f, cs * 0.03f, p);
            p.setColor(wall);
            c.drawRect(x + cs * 0.115f, cy - cs * 0.44f, x + cs * 0.145f, cy - cs * 0.14f, p);
        }
        for (float[] f : new float[][] { { -1.9f, 0.012f, 0.20f }, { -1.35f, 0.02f, 0.14f }, { 1.45f, 0.015f, 0.17f }, { 2.05f, 0.025f, 0.23f }, { -4.6f, 0.03f, 0.18f }, { -5.2f, 0.035f, 0.13f }, { -9.4f, 0.03f, 0.21f }, { 6.2f, 0.03f, 0.19f }, { 7.0f, 0.03f, 0.15f } })
            fir(c, cx + f[0] * cs, end + s * (f[1] - 0.02f), s * f[2], mix(ink[TREE], light ? tone(0xFF7A8A66) : 0xFF000000, light ? 0.55f : 0.28f));
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.012f, end + s * 0.045f, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.012f, w, h + 1, p);
        p.setShader(null);
    }

    @Override void land(Canvas c, float t) {
        if (cs == 0) return;
        for (int i = 0; i < 6; i++) {
            float a = frac(t * 0.07f + i / 6f), x = cx + cs * 0.33f + cs * (0.10f + 0.9f * a) * 0.35f * (float) Math.sin(a * 5 + t * 0.35f), y = cy - cs * (1.26f + 1.5f * a);
            p.setColor(alpha(mix(ink[LOW], 0xFFFFFFFF, light ? 0.6f : 0.35f), 0.38f * Math.min(1, a * 6) * (1 - a)));
            c.drawCircle(x, y, cs * (0.07f + 0.22f * a), p);
        }
    }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float r = b.width() / 2;
        p.setColor(gone ? accent : alpha(ink[INK], 0.20f));
        c.drawRoundRect(b, r, r, p);
    }
}
