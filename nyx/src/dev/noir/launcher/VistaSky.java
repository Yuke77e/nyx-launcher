package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.Shader;

/** Ciel: mostly sky, hills one behind the other in the haze, nothing else. */
final class VistaSky extends Vista {
    private static final int[][] DARK = {
        { 0xFF05070F, 0xFF0E1630, 0xFF25345A, 0xFFF6F2E2, 0xFF1C2948, 0xFF131C34, 0xFF0B1120, 0xFF162140 },
        { 0xFF211C48, 0xFF80405F, 0xFFF29658, 0xFFFFDDA6, 0xFF6E3E5C, 0xFF432A48, 0xFF1C1428, 0xFF5A3450 },
        { 0xFF0C3568, 0xFF22639A, 0xFF86B8D2, 0xFFFFF5D4, 0xFF4F86A8, 0xFF2F6080, 0xFF14303F, 0xFF4684A4 },
        { 0xFF202B36, 0xFF3C4C59, 0xFF74858F, 0xFFDFE7EA, 0xFF4C5D69, 0xFF344450, 0xFF172028, 0xFF44545F } };
    private static final int[][] LIGHT = {
        { 0xFF8FA0C4, 0xFFB3BFD9, 0xFFE0E4EE, 0xFFFFFFFF, 0xFF98A8C8, 0xFFB0BCD4, 0xFFD9DFEA, 0xFFA6B4CE },
        { 0xFFA3A8DE, 0xFFF3B8AE, 0xFFFFE2B8, 0xFFFF9048, 0xFFC79CAE, 0xFFDAB6B6, 0xFFF1E1D8, 0xFFD2A8B0 },
        { 0xFF64B6F0, 0xFFA4D7F5, 0xFFF0F8FB, 0xFFFFC542, 0xFF86B9D4, 0xFFA6CCDC, 0xFFDDECF0, 0xFF94C2D8 },
        { 0xFFA3B2BE, 0xFFBECAD2, 0xFFE4EAED, 0xFFFFFFFF, 0xFF92A3AF, 0xFFAAB8C1, 0xFFDBE2E6, 0xFF9EADB8 } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }

    @Override void back(Canvas c) {
        sky(c);
        stars(c, tone(0xFFFFFFFF), 1);
        if (seen <= 0) return;
        glow(c, discX, discY, discR * 6.5f, ink[DISC], (light ? 0.60f : 0.42f) * seen);
        p.setColor(alpha(ink[DISC], Math.min(1, seen * 1.2f)));
        c.drawCircle(discX, discY, discR * 0.96f, p);
    }

    @Override void front(Canvas c) {
        float end = h * ground;
        // five ridges: each one nearer, darker and out of the haze
        for (int i = 0; i < 5; i++) {
            float a = i / 4f, base = hz + s * 0.02f + (end - hz) * a * 0.92f;
            int crest = a < 0.5f ? mix(mix(ink[LIT], ink[LOW], 0.42f), ink[HILL], a * 2) : mix(ink[HILL], ink[TREE], a * 2 - 1);
            Path q = i == 0 ? massif(w * 0.34f, base, s * summit(), 1.1f, h + s) : skyline(3 + i * 4, base + s * 0.02f, s * (0.13f - 0.012f * i), 4.4f - 0.5f * i, 0.10f - 0.02f * i, h + s);
            fill(c, q, down(base - s * 0.16f, base + s * 0.08f, crest, mix(crest, ink[LOW], 0.40f * (1 - a) + 0.06f)));
        }
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.015f, end + s * 0.05f, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.015f, w, h + 1, p);
        p.setShader(null);
    }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float r = b.width() / 2;
        p.setColor(gone ? accent : alpha(ink[INK], 0.22f));
        c.drawRoundRect(b, r, r, p);
    }
}
