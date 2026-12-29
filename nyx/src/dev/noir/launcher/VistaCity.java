package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.Path;

/** Tokyo: towers with their windows lit, signs of neon, the street a mirror after the rain. */
final class VistaCity extends Vista {
    private static final int[][] DARK = {
        { 0xFF07061A, 0xFF1A1040, 0xFF552063, 0xFFFFE9F4, 0xFF221A4A, 0xFF150F33, 0xFF0C0820, 0xFF0B0820 },
        { 0xFF1D0F3A, 0xFF7A2266, 0xFFFF7A6A, 0xFFFFDDB4, 0xFF4B2159, 0xFF2B1540, 0xFF150B26, 0xFF1C0F30 },
        { 0xFF24317C, 0xFF5A5CB8, 0xFFE6B0D6, 0xFFFFF4DC, 0xFF5C5FA6, 0xFF3B3B7C, 0xFF20204E, 0xFF2C2C60 },
        { 0xFF1C1B34, 0xFF3A3658, 0xFF7C7296, 0xFFE4DEEE, 0xFF46426A, 0xFF2D2A4C, 0xFF19172F, 0xFF211E3A } };
    private static final int[][] LIGHT = {
        { 0xFFA49ACB, 0xFFC5B4DC, 0xFFEFD6E8, 0xFFFFFFFF, 0xFFA99CCB, 0xFF8F82B6, 0xFFB9AED2, 0xFFCDC3E2 },
        { 0xFFC4A6DA, 0xFFF4B6CC, 0xFFFFDCC4, 0xFFFF5F8E, 0xFFC9A3C6, 0xFFAE88B6, 0xFFCFB6D2, 0xFFE4CBDC },
        { 0xFFA2BCF2, 0xFFCFD0F6, 0xFFFBE4F0, 0xFFFF9E5E, 0xFFB0B4E0, 0xFF9596CC, 0xFFBFBEE2, 0xFFD5D4F0 },
        { 0xFFB4B2C8, 0xFFCAC7D8, 0xFFE6E3EC, 0xFFFFFFFF, 0xFFABA8C0, 0xFF9592AE, 0xFFBDBACC, 0xFFD2CFDE } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }

    private int pink() { return tone(light ? 0xFFE0468F : 0xFFFF4FA3); }
    private int cyan() { return tone(light ? 0xFF2F9CCB : 0xFF35DDFF); }
    private int violet() { return tone(light ? 0xFF8A5CFF : 0xFFA98BFF); }

    @Override void back(Canvas c) {
        sky(c);
        stars(c, tone(0xFFFFFFFF), 0.55f);
        if (seen <= 0) return;
        glow(c, discX, discY, discR * 5, ink[DISC], (light ? 0.42f : 0.34f) * seen);
        p.setColor(alpha(ink[DISC], Math.min(1, seen * 1.2f)));
        c.drawCircle(discX, discY, discR * 1.05f, p);
    }

    private float street;

    /** A row of buildings standing on this line. */
    private void row(Canvas c, int seed, float base, float low, float high, float wide, int colour, float lit) {
        float x = -s * 0.03f;
        for (int i = 0; x < w; i++) {
            float bw = s * wide * (0.55f + 0.9f * hash(i, seed)), bh = s * (low + (high - low) * (float) Math.pow(hash(i, seed + 1), 1.4)), top = base - bh;
            p.setColor(0xFFFFFFFF);
            p.setShader(down(top, base, colour, mix(colour, ink[LOW], light ? 0.24f : 0.14f)));
            c.drawRect(x, top, x + bw, h + 1, p);
            p.setShader(null);
            p.setColor(colour);
            int kind = (int) (hash(i, seed + 2) * 5);
            if (kind == 0) { c.drawRect(x + bw * 0.46f, top - bh * 0.22f, x + bw * 0.46f + Math.max(1, s * 0.0035f), top, p); p.setColor(alpha(tone(0xFFFF4A5A), 0.9f)); c.drawCircle(x + bw * 0.46f + s * 0.0018f, top - bh * 0.22f, Math.max(1, s * 0.0045f), p); }
            else if (kind == 1) c.drawRect(x + bw * 0.22f, top - s * 0.018f, x + bw * 0.68f, top + 1, p);
            else if (kind == 2) { Path q = new Path(); q.moveTo(x, top + 1); q.lineTo(x + bw, top - s * 0.030f); q.lineTo(x + bw, top + 1); q.close(); c.drawPath(q, p); }
            // windows, some of them lit
            float cell = s * 0.0145f, m = cell * 0.6f;
            int cols = Math.max(1, (int) ((bw - m) / cell)), rows = (int) ((bh - m) / (cell * 1.12f));
            float gap = (bw - cols * cell) / 2;
            for (int a = 0; a < cols; a++) for (int b = 0; b < rows; b++) {
                float z = hash(a * 31 + b * 7 + i * 97, seed + 3);
                boolean on = z < lit;
                p.setColor(on ? alpha(z < lit * 0.12f ? pink() : z < lit * 0.24f ? cyan() : tone(light ? 0xFFFFF3DC : 0xFFFFDFA6), light ? 0.85f : 0.55f + 0.40f * hash(a + b * 13, seed + 4)) : alpha(light ? 0xFFFFFFFF : 0xFF000000, light ? 0.20f : 0.22f));
                float xx = x + gap + a * cell + cell * 0.22f, yy = top + m + b * cell * 1.12f;
                c.drawRect(xx, yy, xx + cell * 0.56f, yy + cell * 0.56f, p);
            }
            x += bw + s * 0.004f * (1 + 3 * hash(i, seed + 5));
        }
    }

    /** A tube along this outline: its light around it, then itself. */
    private void tube(Canvas c, Path q, int colour, float wide, float a) {
        line.setStrokeJoin(android.graphics.Paint.Join.ROUND);
        for (int i = 0; i < 4; i++) trace(c, q, alpha(colour, a * (i == 3 ? 1 : light ? 0.10f : 0.13f)), i == 3 ? wide : wide * (6.5f - 1.8f * i));
        if (!light) trace(c, q, alpha(0xFFFFFFFF, 0.65f * a), wide * 0.35f);
    }

    /** One vertical sign: a frame and three strokes that could be words. */
    private void sign(Canvas c, float x, float top, float wide, float tall, int colour, int with, float a) {
        p.setColor(alpha(mix(ink[TREE], 0xFF000000, light ? 0 : 0.3f), light ? 0.55f : 0.9f));
        box.set(x, top, x + wide, top + tall);
        c.drawRoundRect(box, wide * 0.22f, wide * 0.22f, p);
        Path f = new Path();
        f.addRoundRect(box, wide * 0.22f, wide * 0.22f, Path.Direction.CW);
        tube(c, f, colour, Math.max(1, wide * 0.07f), a);
        Path q = new Path();
        int n = Math.max(2, Math.round(tall / wide / 0.95f));
        for (int i = 0; i < n; i++) {
            float y = top + tall * (i + 0.5f) / n, r = wide * 0.24f, cx = x + wide / 2;
            int kind = (int) (hash(i, 90 + n) * 4);
            if (kind == 0) q.addCircle(cx, y, r, Path.Direction.CW);
            else if (kind == 1) { q.moveTo(cx - r, y - r); q.lineTo(cx + r, y - r); q.moveTo(cx, y - r); q.lineTo(cx, y + r); }
            else if (kind == 2) { q.moveTo(cx - r, y); q.lineTo(cx + r, y); q.moveTo(cx - r * 0.6f, y - r); q.lineTo(cx + r * 0.6f, y - r); q.moveTo(cx + r, y); q.lineTo(cx - r * 0.5f, y + r); }
            else { q.moveTo(cx - r, y - r); q.lineTo(cx + r, y + r); q.moveTo(cx + r, y - r); q.lineTo(cx - r, y + r); }
        }
        tube(c, q, with, Math.max(1, wide * 0.08f), a);
    }

    private final float[][] signs = { { 0.13f, 0.20f, 0.030f, 0.125f }, { 0.52f, 0.17f, 0.026f, 0.100f }, { 0.80f, 0.23f, 0.034f, 0.150f } };

    @Override void front(Canvas c) {
        float end = h * ground, dusk = 1 - day;
        street = small ? hz + s * 0.055f : hz + s * 0.045f;
        float base = street, lit = light ? 0.26f : 0.20f + 0.36f * dusk + (cover >= 1 ? 0.08f : 0);
        // the lattice tower
        float tx = w * 0.36f, th = s * (small ? 0.40f : 0.34f), tb = th * 0.17f;
        row(c, 11, base, 0.09f, 0.22f, 0.075f, mix(ink[LIT], ink[LOW], 0.18f), lit * 0.55f);
        int iron = mix(ink[HILL], tone(0xFFFF5B4A), light ? 0.75f : 0.55f + 0.30f * dusk);
        glow(c, tx, base - th * 0.55f, th * 0.55f, tone(0xFFFF6A5A), (light ? 0.10f : 0.22f) * (0.4f + 0.6f * dusk));
        Path q = new Path();
        for (int side = -1; side <= 1; side += 2) { q.moveTo(tx + side * tb, base); q.quadTo(tx + side * tb * 0.30f, base - th * 0.42f, tx + side * tb * 0.06f, base - th * 0.88f); }
        for (int i = 1; i < 9; i++) { float a = i / 9f, y = base - th * 0.88f * a, r = tb * (0.06f + 0.94f * (float) Math.pow(1 - a, 1.9)), a2 = (i + 1) / 9f, y2 = base - th * 0.88f * a2, r2 = tb * (0.06f + 0.94f * (float) Math.pow(1 - Math.min(1, a2), 1.9)); q.moveTo(tx - r, y); q.lineTo(tx + r, y); if (i < 8) { q.moveTo(tx - r, y); q.lineTo(tx + r2, y2); q.moveTo(tx + r, y); q.lineTo(tx - r2, y2); } }
        q.moveTo(tx, base - th * 0.86f); q.lineTo(tx, base - th);
        trace(c, q, iron, Math.max(1, s * 0.0036f));
        p.setColor(iron);
        c.drawRect(tx - tb * 0.46f, base - th * 0.40f, tx + tb * 0.46f, base - th * 0.365f, p);
        c.drawRect(tx - tb * 0.20f, base - th * 0.70f, tx + tb * 0.20f, base - th * 0.675f, p);
        row(c, 23, base, 0.05f, 0.17f, 0.095f, mix(ink[HILL], ink[LIT], 0.18f), lit);
        row(c, 41, base, 0.025f, 0.085f, 0.13f, ink[TREE], lit * 1.15f);
        for (int i = 0; i < signs.length; i++) { float[] g = signs[i]; sign(c, w * g[0], base - s * g[1], s * g[2] * 1.15f, s * g[3], i == 1 ? cyan() : i == 2 ? violet() : pink(), i == 0 ? cyan() : pink(), light ? 0.9f : 0.55f + 0.45f * dusk); }
        // the street: what stands over it, upside down
        p.setColor(0xFFFFFFFF);
        p.setShader(down(base, Math.max(base + 1, small ? h : end), mix(ink[WATER], ink[LOW], light ? 0.30f : 0.22f), ink[WATER]));
        c.drawRect(0, base, w, h + 1, p);
        p.setShader(null);
        float deep = (small ? h : end + s * 0.03f) - base;
        for (int i = 0; i < Math.round(26 * w / s); i++) {
            float x = w * hash(i, 71), z = hash(i, 72), l = deep * (0.35f + 0.65f * hash(i, 73));
            int col = z < 0.25f ? pink() : z < 0.5f ? cyan() : z < 0.6f ? violet() : tone(light ? 0xFFFFFFFF : 0xFFFFDFA6);
            p.setColor(0xFFFFFFFF);
            p.setShader(down(base, base + l, alpha(col, (light ? 0.26f : 0.12f + 0.22f * dusk) * (0.4f + 0.6f * hash(i, 74))), alpha(col, 0)));
            float r = s * (0.0025f + 0.007f * hash(i, 75));
            c.drawRect(x - r, base, x + r, base + l, p);
        }
        for (int i = 0; i < signs.length; i++) {
            float[] g = signs[i];
            int col = i == 1 ? cyan() : i == 2 ? violet() : pink();
            p.setShader(down(base, base + deep, alpha(col, light ? 0.38f : 0.30f + 0.25f * dusk), alpha(col, 0)));
            c.drawRect(w * g[0], base, w * g[0] + s * g[2] * 1.15f, base + deep, p);
        }
        p.setShader(null);
        p.setColor(alpha(ink[LOW], light ? 0.7f : 0.35f));
        c.drawRect(0, base - Math.max(1, s * 0.002f), w, base + Math.max(1, s * 0.002f), p);
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.05f, end + s * 0.03f, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.05f, w, h + 1, p);
        p.setShader(null);
    }

    /** The water stirs, a sign winks, a train crosses. */
    @Override void land(Canvas c, float t) {
        float deep = (small ? h : h * ground) - street;
        for (int i = 0; i < 16; i++) {
            float a = (i + 0.5f) / 16, y = street + deep * a * a, x = w * hash(i, 77) + s * 0.05f * (float) Math.sin(t * (0.25f + 0.2f * hash(i, 78)) + i * 2.3f), l = s * (0.05f + 0.16f * hash(i, 79)) * (0.4f + a);
            line.setColor(alpha(i % 3 == 0 ? pink() : i % 3 == 1 ? cyan() : tone(0xFFFFFFFF), (light ? 0.30f : 0.20f) * (0.55f + 0.45f * (float) Math.sin(t * 0.9f + i * 1.7f)) * (small ? 1 : 1 - a * 0.8f)));
            line.setStrokeWidth(Math.max(1, s * (0.0015f + 0.003f * a)));
            c.drawLine(x - l, y, x + l, y, line);
        }
        float x = w * 1.3f - frac(t * 0.045f) * w * 2.1f, y = street - s * 0.030f, l = s * 0.42f;
        if (x < w && x + l > 0) {
            p.setColor(mix(ink[TREE], tone(0xFFFFFFFF), light ? 0.5f : 0.16f));
            box.set(x, y - s * 0.020f, x + l, y);
            c.drawRoundRect(box, s * 0.006f, s * 0.006f, p);
            p.setColor(tone(0xFFFFF0C8));
            for (int i = 0; i < 14; i++) { float q = x + l * (i + 0.25f) / 14; c.drawRect(q, y - s * 0.0155f, q + l * 0.045f, y - s * 0.0075f, p); }
        }
        float wink = hash((int) (t * 7), 80);
        if (wink > 0.90f && !light) { float[] g = signs[1]; p.setColor(alpha(ink[TREE], 0.65f)); box.set(w * g[0], street - s * g[1], w * g[0] + s * g[2] * 1.15f, street - s * (g[1] - g[3])); c.drawRoundRect(box, s * 0.006f, s * 0.006f, p); }
    }

    @Override void mist(Canvas c, float t) { bands(c, t, mix(ink[LOW], ink[MID], 0.4f), 0.55f, 1); }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float r = b.width() / 2;
        if (gone && !light) { p.setColor(alpha(accent, 0.22f)); box.set(b.left - r * 0.7f, b.top - r * 0.7f, b.right + r * 0.7f, b.bottom + r * 0.7f); c.drawRoundRect(box, r * 1.7f, r * 1.7f, p); }
        p.setColor(gone ? accent : alpha(ink[INK], 0.22f));
        c.drawRoundRect(b, r, r, p);
    }
}
