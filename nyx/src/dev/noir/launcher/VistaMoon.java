package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.Shader;

/** Montre: the window of a moon phase: lacquer with engraved stars, a disc of gold, waves cut by a rose engine. */
final class VistaMoon extends Vista {
    private static final int[][] DARK = {
        { 0xFF050B18, 0xFF0B1E3C, 0xFF17406E, 0xFFF3D9A0, 0xFF16406E, 0xFF103055, 0xFF0A1F3A, 0xFFE4C68C },
        { 0xFF1B1A34, 0xFF5A3A54, 0xFFD88A62, 0xFFFFE0A0, 0xFF2C3E66, 0xFF1E2E52, 0xFF101C36, 0xFFFFD79A },
        { 0xFF11365E, 0xFF2C6A9C, 0xFF9CC8DC, 0xFFFFEDB8, 0xFF2A6694, 0xFF1B4A74, 0xFF0E2A48, 0xFFF4E0B0 },
        { 0xFF16202E, 0xFF2E4054, 0xFF60768A, 0xFFE4DCC4, 0xFF33495E, 0xFF243748, 0xFF14212E, 0xFFC4BA9C } };
    private static final int[][] LIGHT = {
        { 0xFF8C9CBE, 0xFFB0BCD4, 0xFFDDE2EA, 0xFFFFFFFF, 0xFFA2B2D0, 0xFFBFCADE, 0xFFE0E5EC, 0xFF1E3A78 },
        { 0xFFB6A2B4, 0xFFEBB9A4, 0xFFFCE6CC, 0xFFF08A3A, 0xFFC0B8CC, 0xFFD4CFDC, 0xFFEAE8EC, 0xFF3A3A78 },
        { 0xFF9CC2E4, 0xFFC6DDEE, 0xFFF4F6F4, 0xFFF4B23E, 0xFFAEC6E0, 0xFFCAD8E8, 0xFFE8ECF0, 0xFF1E3A78 },
        { 0xFFACB4C0, 0xFFC6CCD4, 0xFFE4E7EA, 0xFFFFFFFF, 0xFFB0BAC6, 0xFFC8CFD8, 0xFFE2E6EA, 0xFF4A5A78 } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }
    private int gold() { return ink[WATER]; }

    @Override void back(Canvas c) {
        sky(c);
        // the sunray of the lacquer, turned around the disc
        c.save();
        c.clipRect(0, 0, w, hz + s * 0.05f);
        float far = (float) Math.hypot(w, h);
        for (int i = 0; i < 90; i++) {
            double a = Math.PI * 2 * i / 90;
            float k = hash(i, 52);
            line.setColor(alpha(k > 0.5f || light ? 0xFFFFFFFF : 0xFF000000, (light ? 0.13f : 0.045f) * Math.abs(k - 0.5f) * 2 * (0.25f + 0.75f * seen)));
            line.setStrokeWidth(far * 0.03f);
            c.drawLine(discX + (float) Math.cos(a) * discR * 2, discY + (float) Math.sin(a) * discR * 2, discX + (float) Math.cos(a) * far, discY + (float) Math.sin(a) * far, line);
        }
        c.restore();
        // stars of four points, cut in the disc
        if (day < 0.6f && cover < 0.95f) for (int i = 0; i < shape.stars.length; i += 3) {
            float x = shape.stars[i], y = shape.stars[i + 1], z = shape.stars[i + 2], r = s * (0.0030f + 0.0085f * z * z), a = (0.35f + 0.65f * z) * (1 - day / 0.6f) * (1 - cover * 0.6f) * past(y);
            Path q = new Path();
            for (int j = 0; j < 8; j++) { double g = Math.PI * j / 4; float d = j % 2 == 0 ? r : r * 0.28f, px = x + d * (float) Math.sin(g), py = y - d * (float) Math.cos(g); if (j == 0) q.moveTo(px, py); else q.lineTo(px, py); }
            q.close();
            p.setColor(alpha(light ? 0xFFFFFFFF : gold(), a));
            c.drawPath(q, p);
        }
        if (seen <= 0) return;
        float a = Math.min(1, seen * 1.2f), r = discR * 1.06f;
        glow(c, discX, discY, discR * 5, ink[DISC], (light ? 0.42f : 0.36f) * seen);
        if (sun) {
            // rays engraved all around it
            for (int i = 0; i < 48; i++) {
                double g = Math.PI * 2 * i / 48;
                float d = r * (i % 2 == 0 ? 1.42f : 1.26f), x = (float) Math.sin(g), y = -(float) Math.cos(g);
                line.setColor(alpha(light ? mix(ink[DISC], 0xFF000000, 0.10f) : ink[DISC], a * (i % 2 == 0 ? 0.85f : 0.5f)));
                line.setStrokeWidth(Math.max(1, s * 0.0028f));
                c.drawLine(discX + x * r * 1.12f, discY + y * r * 1.12f, discX + x * d, discY + y * d, line);
            }
        }
        p.setColor(alpha(0xFF000000, a));
        p.setShader(new LinearGradient(discX - r, discY - r, discX + r, discY + r, mix(ink[DISC], 0xFFFFFFFF, light ? 0.40f : 0.45f), mix(ink[DISC], tone(0xFF9A6A24), light ? 0.22f : 0.42f), Shader.TileMode.CLAMP));
        c.drawCircle(discX, discY, r, p);
        p.setShader(null);
        if (!sun) for (int i = 0; i < 5; i++) {
            float q = r * (0.10f + 0.13f * hash(i, 71)), g = 6.28f * hash(i, 72), d = r * 0.60f * hash(i, 73);
            p.setColor(alpha(light ? 0xFF8A98B8 : tone(0xFF7A521C), 0.24f * a));
            c.drawCircle(discX + d * (float) Math.cos(g), discY + d * (float) Math.sin(g), q, p);
        }
        line.setColor(alpha(light ? mix(ink[DISC], 0xFF000000, 0.18f) : mix(ink[DISC], 0xFFFFFFFF, 0.35f), 0.8f * a));
        line.setStrokeWidth(Math.max(1, s * 0.0026f));
        c.drawCircle(discX, discY, r, line);
    }

    /** A swell covered with the scales of a rose engine, its crest a thread of gold. */
    private void swell(Canvas c, Path q, int colour, float top, float cell, float strength) {
        for (int i = 2; i > 0; i--) trace(c, q, alpha(0xFF000000, light ? 0.035f : 0.12f), s * 0.014f * i);
        fill(c, q, down(top, top + s * 0.30f, mix(colour, 0xFFFFFFFF, light ? 0.30f : 0.12f), mix(colour, 0xFF000000, light ? 0 : 0.30f)));
        c.save();
        c.clipPath(q);
        line.setStrokeWidth(Math.max(0.8f, s * 0.0019f));
        int row = 0;
        for (float y = top; y < Math.min(h, h * ground) + cell; y += cell * 0.5f, row++) for (float x = row % 2 == 0 ? 0 : cell; x < w + cell * 2; x += cell * 2) {
            // the scales nearer the light shine more
            float d = Math.abs(x - discX) / (s * 0.5f), a = strength * (0.35f + 0.65f * (float) Math.exp(-d * d) * (0.3f + 0.7f * seen));
            for (int k = 0; k < 3; k++) { float r = cell * (1 - 0.30f * k); line.setColor(alpha(light ? 0xFF24406E : gold(), a * (1 - 0.25f * k))); box.set(x - r, y - r * 0.72f + cell, x + r, y + r * 0.72f + cell); c.drawArc(box, 180, 180, false, line); }
        }
        c.restore();
        trace(c, q, alpha(gold(), light ? 0.75f : 0.90f), Math.max(1, s * 0.0036f));
    }

    @Override void front(Canvas c) {
        float end = h * ground;
        swell(c, skyline(33, hz + s * 0.030f, s * 0.17f, 1.7f, 0, h + s), ink[LIT], hz - s * 0.15f, s * 0.036f, light ? 0.30f : 0.26f);
        swell(c, skyline(9, hz + s * 0.080f, s * 0.11f, 2.1f, 0, h + s), ink[HILL], hz - s * 0.04f, s * 0.044f, light ? 0.28f : 0.24f);
        swell(c, skyline(21, hz + s * 0.140f, s * 0.07f, 1.5f, 0, h + s), ink[TREE], hz + s * 0.06f, s * 0.054f, light ? 0.24f : 0.20f);
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.06f, end, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.06f, w, h + 1, p);
        p.setShader(null);
    }

    /** The light slides along the crests as the wrist turns. */
    @Override void land(Canvas c, float t) {
        float end = small ? h : h * ground - s * 0.06f;
        for (int i = 0; i < 14; i++) {
            float x = frac(hash(i, 81) + t * 0.006f) * w, y = hz + s * 0.02f + (end - hz - s * 0.02f) * hash(i, 82), a = (float) Math.pow(Math.max(0, Math.sin(t * (0.5f + 0.4f * hash(i, 83)) + i * 2.3f)), 6), d = Math.abs(x - discX) / (s * 0.6f);
            if (y < hz + s * 0.05f) continue;
            a *= (float) Math.exp(-d * d) * (light ? 0.8f : 0.6f) * seen;
            if (a < 0.02f) continue;
            p.setColor(alpha(0xFFFFFFFF, a));
            c.drawCircle(x, y, s * 0.0034f, p);
        }
    }
}
