package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.Path;

/** Turbo: black ridges with a rim of embers, the sun a needle on the scale of a gauge. */
final class VistaBoost extends Vista {
    private static final int[][] DARK = {
        { 0xFF080808, 0xFF101011, 0xFF241A18, 0xFFFFF3E4, 0xFF1A1716, 0xFF121111, 0xFF0B0B0B, 0xFFFF5A2A },
        { 0xFF120C0C, 0xFF3E1A14, 0xFFE8562A, 0xFFFFC27A, 0xFF2E1A16, 0xFF1C1210, 0xFF0F0B0A, 0xFFFFA03A },
        { 0xFF1C2A34, 0xFF4A5E68, 0xFFC0B8AC, 0xFFFFF2DC, 0xFF3C3E40, 0xFF262728, 0xFF141414, 0xFFFFC890 },
        { 0xFF161616, 0xFF2C2B2B, 0xFF5E5A58, 0xFFE6E2DE, 0xFF302E2D, 0xFF201F1F, 0xFF121212, 0xFFC09A86 } };
    private static final int[][] LIGHT = {
        { 0xFFB0ACA8, 0xFFC8C4C0, 0xFFE6E1DC, 0xFFFFFFFF, 0xFFA8A29C, 0xFFB8B2AC, 0xFFD2CDC8, 0xFFD8501A },
        { 0xFFC8B0A6, 0xFFF0B49A, 0xFFFFDFB6, 0xFFFF6A2A, 0xFFC29A8C, 0xFFC8AC9E, 0xFFDCCFC4, 0xFFE0481A },
        { 0xFF9CC6DC, 0xFFC4DEE8, 0xFFF6F4EE, 0xFFFF9A3A, 0xFFA6B0B4, 0xFFBAB8B2, 0xFFD8D4CC, 0xFFE0702A },
        { 0xFFB8B4B0, 0xFFCECAC6, 0xFFE8E5E2, 0xFFFFFFFF, 0xFFA6A19C, 0xFFB6B1AC, 0xFFD0CCC8, 0xFFA86A4A } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }

    private float cx, cy, r;
    private void dial() { boolean wide = w > h * 1.4f; cx = small ? w * (wide ? 0.56f : 0.62f) : w * (wide ? 0.58f : 0.62f); cy = hz; r = Math.min(small ? h * 0.46f : hz * 0.44f, w * 0.36f); }

    /** The scale goes over the sky from left to right; where the sun, or the moon, is on its way. */
    @Override float discX(float q) { dial(); return cx - r * 0.80f * (float) Math.cos(Math.PI * Math.max(0, Math.min(1, q))); }
    @Override float discY(float q) { dial(); return cy - r * 0.80f * (float) Math.sin(Math.PI * Math.max(0.04f, Math.min(0.96f, q))); }

    @Override void back(Canvas c) {
        sky(c);
        stars(c, tone(0xFFFFE8D8), 0.6f);
        dial();
        // embers at the foot of the sky
        glow(c, cx, hz + s * 0.03f, r * 1.7f, ink[WATER], (light ? 0.30f : 0.46f) * (0.35f + 0.65f * seen));
        float q = Math.max(0, Math.min(1, super.way));
        line.setStrokeCap(android.graphics.Paint.Cap.BUTT);
        line.setStrokeWidth(Math.max(1.4f, s * 0.0052f));
        box.set(cx - r, cy - r, cx + r, cy + r);
        line.setColor(alpha(ink[INK], light ? 0.30f : 0.26f));
        c.drawArc(box, 180, 180, false, line);
        int red = lit(light ? 0xFFD8301A : 0xFFFF3B22);
        line.setColor(alpha(red, seen > 0 ? 1 : 0.6f));
        c.drawArc(box, 180, 180 * q, false, line);
        for (int i = 0; i <= 30; i++) {
            double a = Math.PI * i / 30;
            boolean big = i % 5 == 0;
            float in = r * (big ? 0.90f : 0.945f), x = (float) Math.cos(a), y = (float) Math.sin(a);
            line.setStrokeWidth(Math.max(1, s * (big ? 0.0046f : 0.0024f)));
            line.setColor(i / 30f <= q ? alpha(red, big ? 1 : 0.7f) : alpha(ink[INK], big ? 0.62f : 0.34f));
            c.drawLine(cx - r * 0.985f * x, cy - r * 0.985f * y, cx - in * x, cy - in * y, line);
        }
        if (seen <= 0) return;
        glow(c, discX, discY, discR * 4, ink[DISC], (light ? 0.42f : 0.40f) * seen);
        p.setColor(alpha(ink[DISC], Math.min(1, seen * 1.2f)));
        c.drawCircle(discX, discY, discR * 0.72f, p);
    }

    /** A ridge and the light behind it on its rim. */
    private void ridge(Canvas c, Path q, int top, int low, int rim, float a) {
        for (int i = 0; i < 3 && a > 0; i++) trace(c, q, alpha(rim, a * (i == 0 ? 0.14f : i == 1 ? 0.28f : 1)), s * (i == 0 ? 0.030f : i == 1 ? 0.014f : 0.0042f));
        fill(c, q, down(hz - s * 0.20f, hz + s * 0.06f, top, low));
    }

    @Override void front(Canvas c) {
        float end = h * ground, dusk = 1 - day, a = (light ? 0.60f : 0.42f + 0.40f * dusk) * (0.45f + 0.55f * seen);
        ridge(c, skyline(31, hz + s * 0.012f, s * 0.17f, 2.4f, 0.55f, h + s), ink[LIT], mix(ink[LIT], ink[LOW], light ? 0.30f : 0.10f), ink[WATER], a);
        ridge(c, skyline(17, hz + s * 0.060f, s * 0.12f, 3.6f, 0.5f, h + s), ink[HILL], mix(ink[HILL], ink[TREE], 0.5f), ink[WATER], a * 0.7f);
        ridge(c, skyline(8, hz + s * 0.115f, s * 0.085f, 4.6f, 0.45f, h + s), ink[TREE], mix(ink[TREE], ink[GROUND], small ? 0.2f : 0.7f), ink[WATER], a * 0.45f);
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.05f, end, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.05f, w, h + 1, p);
        p.setShader(null);
    }

    /** Sparks that rise from behind the ridges. */
    @Override void land(Canvas c, float t) {
        int n = Math.round(16 * Math.min(2.2f, w / s));
        for (int i = 0; i < n; i++) {
            float z = frac(hash(i, 91) + t * (0.05f + 0.05f * hash(i, 92))), x = w * hash(i + (int) Math.floor(hash(i, 91) + t * (0.05f + 0.05f * hash(i, 92))) * 7, 93) + s * 0.02f * (float) Math.sin(t * 0.9f + i), y = hz + s * 0.05f - z * s * 0.26f;
            p.setColor(alpha(ink[WATER], (float) Math.sin(Math.PI * z) * (light ? 0.55f : 0.75f) * past(y) * (wet(code) || snowy(code) ? 0.3f : 1)));
            c.drawCircle(x, y, s * (0.0016f + 0.0026f * hash(i, 94)), p);
        }
    }
}
