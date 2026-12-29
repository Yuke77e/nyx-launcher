package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.Shader;

/** Lagon: an island on the horizon, clear water in front of it, the sand showing through near the shore. */
final class VistaReef extends Vista {
    private static final int[][] DARK = {
        { 0xFF04121C, 0xFF07283A, 0xFF11505F, 0xFFEFFFFB, 0xFF0E3F4E, 0xFF0A2F3C, 0xFF0B3440, 0xFF0B5E6C },
        { 0xFF1A2342, 0xFF7A4A66, 0xFFF0A070, 0xFFFFE4BE, 0xFF4A3D58, 0xFF2C3048, 0xFF4A3F48, 0xFF2D7480 },
        { 0xFF0A4767, 0xFF1C7793, 0xFF8FD3D6, 0xFFFFF8DC, 0xFF2E7F8C, 0xFF1C5F6C, 0xFF7E9A88, 0xFF14A0AC },
        { 0xFF18303A, 0xFF365560, 0xFF7E9AA0, 0xFFDCEBEC, 0xFF3E606A, 0xFF2A474F, 0xFF3C4F50, 0xFF33747E } };
    private static final int[][] LIGHT = {
        { 0xFF7FA9C4, 0xFF9CC4D3, 0xFFCDE4E6, 0xFFFFFFFF, 0xFF7BA3B2, 0xFF90B6C0, 0xFFE2E6DA, 0xFF73B9C4 },
        { 0xFFA9A8D6, 0xFFF3B7A6, 0xFFFFE2BC, 0xFFFF8A50, 0xFFB48E9C, 0xFFC7A6AC, 0xFFF6E6D2, 0xFF8CC8C8 },
        { 0xFF6CC3E6, 0xFFA3DDEA, 0xFFEAFAF6, 0xFFFFC64E, 0xFF5FA9A6, 0xFF7CBDB4, 0xFFF8EFD8, 0xFF3FC6CC },
        { 0xFFA5BBC3, 0xFFC0D0D5, 0xFFE2EAEB, 0xFFFFFFFF, 0xFF87A2A8, 0xFF9DB5B9, 0xFFE9E7DC, 0xFF8FBFC4 } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }

    @Override void back(Canvas c) {
        sky(c);
        stars(c, tone(0xFFFFFFFF), 0.9f);
        if (seen <= 0) return;
        glow(c, discX, discY, discR * 6.5f, ink[DISC], 0.52f * seen);
        p.setColor(alpha(ink[DISC], Math.min(1, seen * 1.2f)));
        c.drawCircle(discX, discY, discR * 0.92f, p);
    }

    private float sea;

    @Override void front(Canvas c) {
        float end = h * ground;
        sea = small ? h : end + s * 0.05f;
        // two islands
        Path isle = massif(w * 0.36f, hz + s * 0.03f, s * (summit() - 0.05f), 0.86f, hz);
        c.save();
        c.clipRect(0, 0, w, hz);
        fill(c, skyline(3, hz + s * 0.03f, s * 0.11f, 3.1f, 0, h), down(hz - s * 0.10f, hz, mix(ink[LIT], ink[LOW], 0.45f), mix(ink[LIT], ink[LOW], 0.70f)));
        fill(c, isle, down(hz - s * 0.24f, hz, ink[LIT], mix(ink[HILL], ink[LOW], 0.18f)));
        c.restore();
        // the water: deep far away, clear over the sand
        p.setColor(0xFFFFFFFF);
        int clear = mix(ink[WATER], tone(0xFFFFFFFF), light ? 0.45f : 0.16f + 0.18f * day);
        p.setShader(new LinearGradient(0, hz, 0, sea, new int[] { mix(ink[WATER], ink[TOP], 0.50f), ink[WATER], mix(clear, ink[TREE], 0.35f) }, new float[] { 0, 0.42f, 1 }, Shader.TileMode.CLAMP));
        c.drawRect(0, hz, w, h + 1, p);
        p.setShader(null);
        c.save();
        c.clipRect(0, hz, w, h);
        c.scale(1, -0.45f, 0, hz);
        fill(c, isle, down(hz - s * 0.24f, hz, alpha(ink[HILL], 0), alpha(ink[HILL], 0.55f)));
        c.restore();
        p.setColor(alpha(tone(0xFFFFFFFF), light ? 0.75f : 0.30f));
        c.drawRect(0, hz - Math.max(1, s * 0.0014f), w, hz + Math.max(1, s * 0.0014f), p);
        if (small) return;
        // the beach is the ground the words are on
        Path shore = skyline(9, end + s * 0.020f, s * 0.050f, 2.3f, 0, h + 2);
        fill(c, shore, down(end - s * 0.03f, end + s * 0.06f, mix(ink[TREE], ink[GROUND], 0.25f), ink[GROUND]));
        trace(c, shore, alpha(tone(0xFFFFFFFF), light ? 0.95f : 0.42f), Math.max(1.2f, s * 0.0060f));
    }

    /** Swells coming in, closer and flatter towards the horizon; threads of light in them. */
    @Override void land(Canvas c, float t) {
        float end = small ? h : h * ground - s * 0.015f;
        int white = tone(0xFFFFFFFF);
        for (int i = 0; i < 9; i++) {
            float a = frac(i / 9f + t * 0.020f), q = a * a, y = hz + (end - hz) * q;
            line.setStrokeWidth(Math.max(1, s * (0.0012f + 0.0034f * q)));
            line.setColor(alpha(white, (light ? 0.62f : 0.20f + 0.16f * day) * Math.min(1, a * 3) * Math.min(1, (1 - a) * 4)));
            float step = s * 0.05f;
            Path o = new Path();
            boolean on = false;
            for (float x = -step; x <= w + step; x += step) {
                boolean here = hash(i * 3 + (int) ((x / s + a * 0.5f) / (0.16f + 0.24f * q)), 44) > 0.36f;
                float yy = y + s * 0.012f * q * (float) Math.sin(x / s * (22 - 12 * q) + i * 2 + t * 0.6f);
                if (here && on) o.lineTo(x, yy); else if (here) o.moveTo(x, yy);
                on = here;
            }
            c.drawPath(o, line);
        }
        if (!wet(code) && !snowy(code) && code != 3) glitter(c, t);
    }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float r = b.width() / 2;
        p.setColor(gone ? accent : alpha(ink[INK], 0.20f));
        c.drawRoundRect(b, r, r, p);
    }
}
