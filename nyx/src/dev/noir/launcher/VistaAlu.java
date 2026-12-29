package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.SweepGradient;

/** Hi-fi: sheets of brushed metal one behind the other, the sun a knob turned on a lathe, a grille whose holes are lit around it. */
final class VistaAlu extends Vista {
    private static final int[][] DARK = {
        { 0xFF111112, 0xFF1A1A1B, 0xFF2C2B2A, 0xFFE9E4DA, 0xFF48474A, 0xFF343437, 0xFF1F1F20, 0xFFD9BC84 },
        { 0xFF1B1715, 0xFF42312A, 0xFFA56E4C, 0xFFFFDCA6, 0xFF5C4A42, 0xFF40353A, 0xFF232021, 0xFFFFC987 },
        { 0xFF26323A, 0xFF566872, 0xFFB7C1C2, 0xFFFFF3D6, 0xFF7C868C, 0xFF545C62, 0xFF2C3033, 0xFFE8C88C },
        { 0xFF1E2022, 0xFF3A3D40, 0xFF686B6D, 0xFFDDDCD8, 0xFF56595C, 0xFF3D4043, 0xFF232527, 0xFFB9A98A } };
    private static final int[][] LIGHT = {
        { 0xFFA9AAAE, 0xFFC2C3C5, 0xFFE0DFDC, 0xFFFFFFFF, 0xFFB9B9BA, 0xFFCDCDCB, 0xFFE4E3DF, 0xFF8A6A30 },
        { 0xFFC4AFA6, 0xFFE8C4A8, 0xFFFBE4C6, 0xFFE59A4A, 0xFFCDB6A6, 0xFFDCCBBD, 0xFFEBE4DA, 0xFF9A6A2A },
        { 0xFFA9C2D0, 0xFFCBDBE1, 0xFFF1F1EC, 0xFFF0B455, 0xFFBCC5C9, 0xFFD2D7D7, 0xFFE9E9E5, 0xFF8A6A30 },
        { 0xFFB2B5B8, 0xFFC9CBCC, 0xFFE5E4E1, 0xFFFFFFFF, 0xFFB7B9BA, 0xFFCBCCCB, 0xFFE2E1DE, 0xFF8A7A58 } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }

    @Override void back(Canvas c) {
        sky(c);
        stars(c, tone(0xFFF4EAD2), 0.7f);
        if (seen <= 0) return;
        glow(c, discX, discY, discR * 5, ink[DISC], (light ? 0.42f : 0.34f) * seen);
        // turned on a lathe: the light goes round with the eye
        float r = discR * 1.02f, a = Math.min(1, seen * 1.2f);
        int hi = mix(ink[DISC], 0xFFFFFFFF, light ? 0.35f : 0.55f), lo = mix(ink[DISC], 0xFF000000, light ? 0.10f : 0.34f);
        p.setColor(alpha(0xFF000000, a));
        p.setShader(new SweepGradient(discX, discY, new int[] { lo, hi, lo, mix(lo, hi, 0.45f), lo, hi, lo, mix(lo, hi, 0.45f), lo }, null));
        c.drawCircle(discX, discY, r, p);
        p.setShader(null);
        line.setStrokeWidth(Math.max(1, s * 0.0030f));
        line.setColor(alpha(hi, a));
        c.drawCircle(discX, discY, r, line);
        line.setStrokeWidth(Math.max(0.6f, s * 0.0010f));
        for (int i = 1; i < 6; i++) { line.setColor(alpha(lo, 0.35f * a)); c.drawCircle(discX, discY, r * i / 6, line); }
    }

    /** One sheet: its shadow on the one behind, its brushed face, the bright line of its cut edge. */
    private void sheet(Canvas c, Path q, int colour, float top, float deep, int seed) {
        for (int i = 3; i > 0; i--) trace(c, q, alpha(0xFF000000, light ? 0.030f : 0.10f), s * 0.014f * i);
        fill(c, q, down(top, top + deep, mix(colour, 0xFFFFFFFF, light ? 0.42f : 0.17f), mix(colour, 0xFF000000, light ? 0.02f : 0.24f)));
        c.save();
        c.clipPath(q);
        // where the light falls on the brushing, a broad sheen
        float x = discX + s * 0.10f * (seed % 3 - 1);
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(x - s * 0.42f, 0, x + s * 0.42f, 0, new int[] { 0, alpha(mix(ink[DISC], 0xFFFFFFFF, 0.5f), light ? 0.55f : 0.20f), 0 }, null, Shader.TileMode.CLAMP));
        c.drawRect(x - s * 0.42f, top - s * 0.2f, x + s * 0.42f, h, p);
        p.setShader(null);
        java.util.Random r = new java.util.Random(seed);
        for (float y = top - s * 0.06f; y < Math.min(h, top + deep * 2.4f); y += Math.max(1, s * 0.0034f)) {
            p.setColor(r.nextInt(2) == 0 ? alpha(0xFFFFFFFF, r.nextFloat() * (light ? 0.26f : 0.055f)) : alpha(0xFF000000, r.nextFloat() * (light ? 0.050f : 0.16f)));
            float a = r.nextFloat() * w * 0.6f - w * 0.2f, l = w * (0.3f + 0.7f * r.nextFloat());
            c.drawRect(a, y, a + l, y + Math.max(1, s * 0.0020f), p);
        }
        c.restore();
        trace(c, q, alpha(light ? 0xFFFFFFFF : mix(colour, 0xFFFFFFFF, 0.62f), light ? 0.95f : 0.85f), Math.max(1, s * 0.0036f));
    }

    @Override void front(Canvas c) {
        float end = h * ground;
        sheet(c, skyline(44, hz + s * 0.020f, s * 0.20f, 1.5f, 0, h + s), ink[LIT], hz - s * 0.16f, s * 0.24f, 11);
        sheet(c, skyline(12, hz + s * 0.070f, s * 0.13f, 1.9f, 0, h + s), ink[HILL], hz - s * 0.04f, s * 0.18f, 5);
        sheet(c, skyline(29, hz + s * 0.112f, s * 0.07f, 1.4f, 0, h + s), ink[TREE], hz + s * 0.06f, s * 0.18f, 7);
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.05f, end, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.05f, w, h + 1, p);
        p.setShader(null);
    }

    /** The holes of the grille on the nearest sheet; those the light reaches are gold, and breathe. */
    @Override void land(Canvas c, float t) {
        float q = s * 0.021f, top = hz + s * 0.118f, bottom = (small ? h : h * ground) - q * (small ? 0.5f : 1.0f);
        int rows = Math.min(4, (int) ((bottom - top) / q)), n = (int) (w / q) + 1;
        for (int j = 0; j < rows; j++) for (int i = 0; i < n; i++) {
            float x = (i + 0.5f) * q, y = top + j * q, d = Math.abs(x - discX) / (s * 0.34f), lit = (float) Math.exp(-d * d) * (0.35f + 0.65f * seen);
            lit *= 0.72f + 0.28f * (float) Math.sin(t * (1.1f + 0.5f * hash(i, 61)) + i * 1.7f);
            if (rows - j > rows * (0.35f + lit)) lit = 0;
            p.setColor(mix(light ? 0xFF5A5852 : 0xFF050505, ink[WATER], lit));
            c.drawCircle(x, y, s * 0.0056f, p);
        }
    }
}
