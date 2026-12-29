package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.Shader;

/** Apex: a circuit at this hour, its kerbs, its floodlights, a car a lap ahead. */
final class VistaTrack extends VistaWay {
    private static final int[][] DARK = {
        { 0xFF07080B, 0xFF10131A, 0xFF242832, 0xFFFFF6DC, 0xFF1A1E27, 0xFF12151B, 0xFF0C0E11, 0xFF17191D },
        { 0xFF1A1420, 0xFF59293A, 0xFFF0703A, 0xFFFFDDA0, 0xFF3C2230, 0xFF25181F, 0xFF120E10, 0xFF241D1E },
        { 0xFF0F3357, 0xFF2C6A96, 0xFFA9C9D6, 0xFFFFF6D8, 0xFF3E6076, 0xFF2B4A44, 0xFF18261E, 0xFF35393E },
        { 0xFF1B2026, 0xFF353C45, 0xFF69717A, 0xFFDFE2E4, 0xFF3C444D, 0xFF2A3036, 0xFF16191C, 0xFF2A2D31 } };
    private static final int[][] LIGHT = {
        { 0xFF98A2B6, 0xFFB5BDCB, 0xFFDDDFE4, 0xFFFFFFFF, 0xFF8892A5, 0xFF9BA5AE, 0xFFC5CBCB, 0xFFA9ADB4 },
        { 0xFFB2A8C6, 0xFFF0B49C, 0xFFFFDFB0, 0xFFFF7A34, 0xFFBE9298, 0xFFC4A8A0, 0xFFD6CDBE, 0xFFB5ABA8 },
        { 0xFF7FC0EA, 0xFFB4DBF0, 0xFFF0F6F6, 0xFFFFC23E, 0xFF8AAEC2, 0xFF93BA9A, 0xFFBAD0AE, 0xFFA6ABB1 },
        { 0xFFB0B7BF, 0xFFC8CED3, 0xFFE5E8EA, 0xFFFFFFFF, 0xFF98A2AB, 0xFFABB4B4, 0xFFC9CECB, 0xFFA2A7AC } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }

    @Override void back(Canvas c) {
        sky(c);
        stars(c, tone(0xFFFFFFFF), 0.7f);
        if (seen <= 0) return;
        glow(c, discX, discY, discR * 5.5f, ink[DISC], (light ? 0.46f : 0.38f) * seen);
        p.setColor(alpha(ink[DISC], Math.min(1, seen * 1.2f)));
        c.drawCircle(discX, discY, discR * 0.86f, p);
    }

    @Override void front(Canvas c) {
        float end = h * ground, dusk = 1 - day;
        foot = end + s * 0.05f;
        fill(c, massif(w * 0.68f, hz + s * 0.01f, s * summit() * 0.92f, 1.15f, h + s), down(hz - s * 0.28f, hz, ink[LIT], mix(ink[LIT], ink[LOW], 0.40f)));
        fill(c, skyline(4, hz + s * 0.012f, s * 0.075f, 5.4f, 0.1f, h + s), down(hz - s * 0.08f, hz, ink[HILL], mix(ink[HILL], ink[LOW], 0.18f)));
        // the grass, the stand, its roof
        p.setColor(0xFFFFFFFF);
        p.setShader(down(hz, foot, mix(ink[TREE], ink[LOW], 0.22f), ink[TREE]));
        c.drawRect(0, hz, w, h + 1, p);
        p.setShader(null);
        float sx = w * 0.05f, sw = Math.min(w * 0.30f, s * 0.42f), sh = s * 0.075f;
        p.setColor(mix(ink[HILL], 0xFF000000, light ? 0.18f : 0.30f));
        Path stand = new Path();
        stand.moveTo(sx, hz + s * 0.010f); stand.lineTo(sx, hz - sh); stand.lineTo(sx + sw, hz - sh * 0.45f); stand.lineTo(sx + sw, hz + s * 0.010f); stand.close();
        c.drawPath(stand, p);
        for (int i = 0; i < 42; i++) {
            float a = hash(i, 51), b = hash(i, 52);
            p.setColor(alpha(tone(i % 5 == 0 ? 0xFFFFD400 : i % 7 == 0 ? 0xFFFF4A2E : 0xFFFFFFFF), light ? 0.55f : 0.30f + 0.35f * dusk));
            c.drawCircle(sx + sw * (0.04f + 0.92f * a), hz - (sh * (0.86f - 0.52f * a)) * (0.15f + 0.75f * b), Math.max(0.8f, s * 0.0032f), p);
        }
        line.setColor(mix(ink[HILL], tone(0xFFFFFFFF), light ? 0.55f : 0.32f));
        line.setStrokeWidth(Math.max(1.4f, s * 0.008f));
        c.drawLine(sx - s * 0.012f, hz - sh * 1.12f, sx + sw * 1.06f, hz - sh * 0.56f, line);
        // asphalt, white lines, kerbs
        strip(c, -1.22f, 1.22f, 0, 1.12f, mix(ink[TREE], ink[WATER], 0.55f));
        strip(c, -1, 1, 0, 1.12f, ink[WATER]);
        strip(c, -0.42f, 0.02f, 0.02f, 1.12f, alpha(0xFF000000, light ? 0.07f : 0.20f));
        int red = tone(light ? 0xFFDB3323 : 0xFFE63A26), white = tone(light ? 0xFFFFFFFF : mix(0xFF8E9298, 0xFFF4F4F2, 0.35f + 0.65f * day));
        for (int side = -1; side <= 1; side += 2) {
            strip(c, side * 0.965f, side * 1, 0.02f, 1.12f, alpha(white, 0.9f));
            for (int i = 0; i < 26; i++) { float a = i / 26f, b = (i + 1) / 26f; a = a * a * 1.12f; b = b * b * 1.12f; if (b < 0.02f) continue; strip(c, side * 1.0f, side * 1.13f, a, b, i % 2 == 0 ? red : white); }
        }
        // floodlights when the light goes
        for (int i = 0; i < 3; i++) {
            float x = w * (0.42f + 0.24f * i), top = hz - s * (0.17f - 0.02f * i);
            line.setColor(alpha(mix(ink[HILL], 0xFF000000, 0.2f), 0.9f));
            line.setStrokeWidth(Math.max(1, s * 0.0034f));
            c.drawLine(x, hz + s * 0.012f, x, top, line);
            p.setColor(mix(mix(ink[HILL], tone(0xFFFFFFFF), 0.35f), tone(0xFFFFF6DC), dusk));
            box.set(x - s * 0.020f, top - s * 0.006f, x + s * 0.020f, top + s * 0.006f);
            c.drawRoundRect(box, s * 0.002f, s * 0.002f, p);
            glow(c, x, top, s * 0.16f, tone(0xFFFFF1C8), 0.42f * dusk * (light ? 0.6f : 1));
        }
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.02f, end + s * 0.05f, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.02f, w, h + 1, p);
        p.setShader(null);
    }

    /** One car going away, its rear lamp first a spot, then gone behind the bend. */
    @Override void land(Canvas c, float t) {
        float a = 1 - frac(t * 0.13f), q = 0.05f + a * a * 0.95f, x = middle(q) - 0.18f * half(q), y = down(q), k = half(q) * 0.13f;
        float fade = Math.min(1, (1 - a) * 9) * Math.min(1, a * 9);
        if (small && y > h || k < 0.6f) return;
        p.setColor(alpha(tone(light ? 0xFF1B1D21 : 0xFF0B0C0E), fade));
        box.set(x - k, y - k * 0.72f, x + k, y);
        c.drawRoundRect(box, k * 0.22f, k * 0.22f, p);
        box.set(x - k * 0.62f, y - k * 1.10f, x + k * 0.62f, y - k * 0.5f);
        c.drawRoundRect(box, k * 0.26f, k * 0.26f, p);
        p.setColor(alpha(tone(0xFFFFD400), fade));
        c.drawRect(x - k * 0.13f, y - k * 1.10f, x + k * 0.13f, y - k * 0.30f, p);
        for (int i = -1; i <= 1; i += 2) {
            p.setColor(alpha(tone(0xFFFF3A28), 0.28f * fade));
            c.drawCircle(x + i * k * 0.74f, y - k * 0.46f, k * 0.42f, p);
            p.setColor(alpha(tone(0xFFFF5A44), fade));
            c.drawCircle(x + i * k * 0.74f, y - k * 0.46f, k * 0.15f, p);
        }
    }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float lean = Math.min(b.width() * 0.45f, b.height() * 0.3f);
        Path q = new Path();
        q.moveTo(b.left + lean, b.top); q.lineTo(b.right + lean * 0.4f, b.top); q.lineTo(b.right - lean * 0.4f, b.bottom); q.lineTo(b.left - lean * 0.2f, b.bottom); q.close();
        p.setColor(gone ? accent : alpha(ink[INK], 0.22f));
        c.drawPath(q, p);
    }
}
