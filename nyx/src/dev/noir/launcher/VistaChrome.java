package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/** Mercure: a sea of liquid metal, a polished ball over it, a film of oil on both. */
final class VistaChrome extends Vista {
    private static final int[][] DARK = {
        { 0xFF060609, 0xFF0D0D14, 0xFF242236, 0xFFF3F2FF, 0xFF6F78B8, 0xFF54487E, 0xFF0B0B10, 0xFF2A2A3C },
        { 0xFF120C18, 0xFF38213C, 0xFF9A5A66, 0xFFFFE3CE, 0xFFC08496, 0xFF7C4E7E, 0xFF120E16, 0xFF6A4152 },
        { 0xFF10141E, 0xFF2A3548, 0xFF7F92AC, 0xFFFFFFFF, 0xFF9DB4D6, 0xFF6C76A8, 0xFF10131A, 0xFF546480 },
        { 0xFF0E0F13, 0xFF22242B, 0xFF50545F, 0xFFD9DCE4, 0xFF7E838F, 0xFF575B68, 0xFF0F1014, 0xFF3A3D47 } };
    private static final int[][] LIGHT = {
        { 0xFFB6B9CC, 0xFFCBCDDC, 0xFFE2E0EC, 0xFFFFFFFF, 0xFF9FA6C8, 0xFFB7B2D2, 0xFFEFEFF5, 0xFFC0C2D4 },
        { 0xFFCDBFDC, 0xFFEBCBD0, 0xFFFBE4D6, 0xFFFFA37C, 0xFFD3A3B0, 0xFFDDBBD0, 0xFFF6EDF0, 0xFFE4C3CA },
        { 0xFFC2CEE0, 0xFFDAE2EC, 0xFFF4F5F8, 0xFFFFFFFF, 0xFFA3B6D2, 0xFFBDC6DC, 0xFFF2F4F8, 0xFFC4CFDF },
        { 0xFFC3C6CD, 0xFFD5D7DC, 0xFFEAEBEE, 0xFFFFFFFF, 0xFFA9ADB7, 0xFFBFC2CA, 0xFFEDEEF1, 0xFFC6C9D0 } };
    /** the film: what colour the light takes from one side to the other */
    private static final int[] FILM = { 0xFF7E90FF, 0xFFC98CFF, 0xFFFF9EB8, 0xFFFFCF9A, 0xFF97EBD6 };

    @Override int[][] keys() { return light ? LIGHT : DARK; }

    @Override void back(Canvas c) {
        sky(c);
        stars(c, tone(0xFFFFFFFF), 0.7f);
        if (seen <= 0) return;
        glow(c, discX, discY, discR * 5.5f, ink[DISC], (light ? 0.55f : 0.34f) * seen);
        float r = discR * 1.12f, a = Math.min(1, seen * 1.2f);
        // the ball mirrors the sky above, the ground below
        Path ball = new Path();
        ball.addCircle(discX, discY, r, Path.Direction.CW);
        int white = tone(0xFFFFFFFF), dark = light ? mix(ink[HILL], white, 0.15f) : ink[TREE];
        p.setColor(0xFFFFFFFF);
        p.setShader(new LinearGradient(discX - r * 0.4f, discY - r, discX + r * 0.3f, discY + r, new int[] { alpha(white, a), alpha(mix(ink[DISC], ink[LIT], 0.45f), a), alpha(dark, a), alpha(tone(FILM[1]), a), alpha(white, a * 0.9f) }, new float[] { 0, 0.44f, 0.58f, 0.80f, 1 }, Shader.TileMode.CLAMP));
        c.drawPath(ball, p);
        p.setShader(new RadialGradient(discX - r * 0.36f, discY - r * 0.48f, r * 0.55f, alpha(white, a), alpha(white, 0), Shader.TileMode.CLAMP));
        c.drawPath(ball, p);
        p.setShader(null);
    }

    /** One swell of metal: a bright crest, a dark band, what it mirrors, and the film running across. */
    private void swell(Canvas c, Path q, float top, float foot, float bright) {
        int white = tone(0xFFFFFFFF), dark = light ? mix(ink[HILL], ink[GROUND], 0.2f) : ink[TREE], mid = light ? mix(ink[LIT], white, 0.35f) : mix(ink[LIT], ink[TREE], 0.55f);
        p.setColor(0xFFFFFFFF);
        p.setShader(new LinearGradient(0, top, w * 0.10f, foot, new int[] { mix(ink[LIT], white, bright), mid, dark, mix(dark, ink[HILL], light ? 0.3f : 0.75f), dark }, new float[] { 0, 0.16f, 0.36f, 0.62f, 1 }, Shader.TileMode.CLAMP));
        c.drawPath(q, p);
        int[] film = new int[FILM.length];
        for (int i = 0; i < film.length; i++) film[i] = alpha(tone(FILM[i]), light ? 0.24f : 0.30f);
        p.setShader(new LinearGradient(0, top, w, foot, film, null, Shader.TileMode.CLAMP));
        c.drawPath(q, p);
        p.setShader(null);
        for (int i = 0; i < film.length; i++) film[i] = mix(tone(FILM[i]), white, 0.62f);
        line.setColor(0xFFFFFFFF);
        line.setShader(new LinearGradient(0, 0, w, 0, film, null, Shader.TileMode.CLAMP));
        line.setStrokeWidth(Math.max(1.2f, s * 0.0052f));
        c.drawPath(q, line);
        line.setShader(null);
    }

    @Override void front(Canvas c) {
        float end = h * ground;
        swell(c, massif(w * 0.36f, hz + s * 0.015f, s * summit(), 1.05f, h + s), hz - s * 0.28f, end, 0.75f);
        swell(c, skyline(5, hz + (end - hz) * 0.42f, s * 0.13f, 3.4f, 0, h + s), hz - s * 0.05f, end, 0.55f);
        swell(c, skyline(9, end - s * 0.005f, s * 0.085f, 2.5f, 0, h + s), end - s * 0.09f, end + s * 0.16f, 0.45f);
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.02f, end + s * 0.07f, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.02f, w, h + 1, p);
        p.setShader(null);
    }

    /** A gleam sliding along the metal. */
    @Override void land(Canvas c, float t) {
        float x = (frac(t * 0.045f) * 1.6f - 0.3f) * w, end = h * ground;
        glow(c, x, hz + (end - hz) * 0.45f, s * 0.22f, tone(FILM[(int) (t * 0.045f) % FILM.length]), light ? 0.20f : 0.17f);
    }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float r = b.width() / 2;
        p.setColor(gone ? accent : alpha(ink[INK], 0.20f));
        c.drawRoundRect(b, r, r, p);
    }
}
