package dev.noir.launcher;

import android.graphics.Canvas;

/** Endurance: a race of a whole day, the big wheel lit beside the track, lamps coming out of the dark. */
final class VistaCircuit extends VistaWay {
    private static final int[][] DARK = {
        { 0xFF04070D, 0xFF0A1322, 0xFF1C3049, 0xFFEAF4FF, 0xFF101C2C, 0xFF0B141F, 0xFF060B11, 0xFF161B22 },
        { 0xFF13182E, 0xFF44304A, 0xFFF08648, 0xFFFFDCA0, 0xFF362B40, 0xFF1F1B27, 0xFF0F0F14, 0xFF252428 },
        { 0xFF12406C, 0xFF3579A6, 0xFFB4D4E2, 0xFFFFF6DA, 0xFF45708A, 0xFF2C5044, 0xFF16291F, 0xFF383D43 },
        { 0xFF1A222B, 0xFF35424E, 0xFF6B7884, 0xFFE0E6EA, 0xFF3C4853, 0xFF29333A, 0xFF151B1E, 0xFF2B3035 } };
    private static final int[][] LIGHT = {
        { 0xFF8FA6C2, 0xFFB0C2D6, 0xFFDCE5EC, 0xFFFFFFFF, 0xFF8097B0, 0xFF93A6B0, 0xFFC0CCCF, 0xFFA5ACB5 },
        { 0xFFACAECF, 0xFFF1BB9C, 0xFFFFE1B2, 0xFFFF7A2E, 0xFFB99AA2, 0xFFBDAAA0, 0xFFD2CCBE, 0xFFB1ABA9 },
        { 0xFF74BCEA, 0xFFAEDAF2, 0xFFEFF6F8, 0xFFFFC23E, 0xFF84AEC6, 0xFF8FB99C, 0xFFB6CFAE, 0xFFA2A9B0 },
        { 0xFFADB8C2, 0xFFC6CFD6, 0xFFE4E9EC, 0xFFFFFFFF, 0xFF95A2AD, 0xFFA8B4B6, 0xFFC6CECC, 0xFF9FA6AD } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }

    // it comes over a rise, bends twice
    @Override float middle(float a) { float b = 1 - a; return w * (0.56f + 0.20f * (float) Math.sin(b * 4.4f + 0.5f) * b - 0.05f * a); }

    private float wx, wy, wr;

    @Override void back(Canvas c) {
        sky(c);
        stars(c, tone(0xFFFFFFFF), 0.9f);
        if (seen <= 0) return;
        glow(c, discX, discY, discR * 5, ink[DISC], (light ? 0.42f : 0.34f) * seen);
        p.setColor(alpha(ink[DISC], Math.min(1, seen * 1.2f)));
        c.drawCircle(discX, discY, discR * 0.82f, p);
    }

    @Override void front(Canvas c) {
        float end = h * ground, dusk = 1 - day;
        foot = end + s * 0.05f;
        wide();
        fill(c, skyline(12, hz + s * 0.012f, s * 0.11f, 2.6f, 0.05f, h + s), down(hz - s * 0.10f, hz, ink[LIT], mix(ink[LIT], ink[LOW], 0.35f)));
        // pines, close together
        java.util.Random r = new java.util.Random(24);
        android.graphics.Path wood = new android.graphics.Path();
        for (float x = -s * 0.02f; x < w + s * 0.02f; x += s * (0.010f + 0.012f * r.nextFloat())) {
            float tall = s * (0.030f + 0.034f * r.nextFloat()), half = tall * 0.24f;
            wood.moveTo(x, hz - tall); wood.lineTo(x + half, hz + s * 0.012f); wood.lineTo(x - half, hz + s * 0.012f); wood.close();
        }
        fill(c, wood, down(hz - s * 0.06f, hz, mix(ink[HILL], ink[LOW], 0.10f), ink[TREE]));
        // the light over the paddock, behind the trees
        glow(c, wx, hz, s * 0.30f, tone(0xFFFFC27A), 0.26f * dusk * (light ? 0.7f : 1));
        p.setColor(0xFFFFFFFF);
        p.setShader(down(hz, foot, mix(ink[TREE], ink[LOW], 0.16f), ink[TREE]));
        c.drawRect(0, hz, w, h + 1, p);
        p.setShader(null);
        // legs of the wheel
        line.setColor(mix(ink[HILL], tone(0xFFFFFFFF), light ? 0.55f : 0.30f));
        line.setStrokeWidth(Math.max(1.4f, s * 0.006f));
        c.drawLine(wx, wy, wx - wr * 0.52f, hz + s * 0.012f, line);
        c.drawLine(wx, wy, wx + wr * 0.52f, hz + s * 0.012f, line);
        strip(c, -1.20f, 1.20f, 0, 1.15f, mix(ink[TREE], ink[WATER], 0.5f));
        strip(c, -1, 1, 0, 1.15f, ink[WATER]);
        strip(c, -0.30f, 0.20f, 0.02f, 1.15f, alpha(0xFF000000, light ? 0.06f : 0.22f));
        int white = tone(light ? 0xFFFFFFFF : mix(0xFF8C949C, 0xFFF4F6F6, 0.35f + 0.65f * day)), blue = tone(light ? 0xFF4F9CC8 : 0xFF6FB4DA), orange = tone(0xFFFF7A1A);
        for (int side = -1; side <= 1; side += 2) {
            strip(c, side * 0.965f, side, 0.02f, 1.15f, alpha(white, 0.9f));
            for (int i = 0; i < 24; i++) { float a = i / 24f, b = (i + 1) / 24f; a = a * a * 1.15f; b = b * b * 1.15f; if (b >= 0.02f) strip(c, side, side * 1.12f, a, b, i % 2 == 0 ? blue : i % 4 == 1 ? orange : white); }
        }
        // boards before the bend
        for (int i = 0; i < 3; i++) {
            float a = 0.20f + 0.17f * i, x = middle(a) + half(a) * 1.42f, y = down(a), q = s * (0.018f + 0.040f * a);
            line.setColor(alpha(white, 0.8f)); line.setStrokeWidth(Math.max(1, q * 0.10f));
            c.drawLine(x, y, x, y - q * 1.3f, line);
            p.setColor(white);
            c.drawRect(x - q * 0.42f, y - q * 1.9f, x + q * 0.42f, y - q * 0.8f, p);
            p.setColor(tone(0xFF15191E));
            for (int j = 0; j <= 2 - i; j++) c.drawRect(x - q * 0.26f, y - q * (1.72f - 0.28f * j), x + q * 0.26f, y - q * (1.60f - 0.28f * j), p);
        }
        sink(c, end);
    }

    private void wide() { boolean flat = w > h * 1.4f; wr = s * (small ? 0.13f : 0.12f); wx = w * (small ? flat ? 0.36f : 0.22f : flat ? 0.24f : 0.20f); wy = hz - wr * 1.12f; }

    /** The wheel turns, and those who come have their lamps in our eyes. */
    @Override void land(Canvas c, float t) {
        if (wr <= 0) wide();
        float dusk = 1 - day;
        int rim = tone(light ? 0xFF7F93A4 : mix(0xFFB6C4D2, 0xFF8CCBEA, dusk));
        c.save();
        c.clipRect(0, 0, w, hz + s * 0.004f);
        if (!light) glow(c, wx, wy, wr * 1.7f, tone(0xFF8CCBEA), 0.20f * dusk);
        line.setColor(alpha(rim, 0.85f));
        line.setStrokeWidth(Math.max(1, s * 0.0036f));
        c.drawCircle(wx, wy, wr, line);
        line.setStrokeWidth(Math.max(1, s * 0.0018f));
        c.drawCircle(wx, wy, wr * 0.86f, line);
        int n = 14;
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n + t * 0.10f;
            float x = wx + wr * (float) Math.cos(a), y = wy + wr * (float) Math.sin(a);
            line.setColor(alpha(rim, 0.40f));
            c.drawLine(wx, wy, x, y, line);
            int col = tone(i % 2 == 0 ? 0xFFFF8A33 : light ? 0xFF3D8FBE : 0xFF9ED8F4);
            if (dusk > 0.2f) { p.setColor(alpha(col, 0.30f * dusk)); c.drawCircle(x, y, s * 0.012f, p); }
            p.setColor(col);
            c.drawCircle(x, y, Math.max(1.2f, s * 0.0058f), p);
        }
        p.setColor(rim);
        c.drawCircle(wx, wy, s * 0.008f, p);
        c.restore();
        for (int i = 0; i < 2; i++) {
            float q = frac(t * (0.085f + 0.02f * i) + 0.47f * i + 0.35f), a = 0.05f + 0.95f * q * q * q, x = middle(a) - (0.30f - 0.55f * i) * half(a), y = down(a), k = half(a) * 0.135f, on = Math.min(1, q * 6) * Math.min(1, (1 - q) * 8);
            if (y > h * ground + s * 0.02f && !small || on <= 0) continue;
            int lamp = tone(i == 0 ? 0xFFFFF4DC : 0xFFFFE07A);
            float bright = (0.35f + 0.65f * dusk) * on * (light ? 0.75f : 1);
            // the road lit in front of it
            box.set(x - k * 2.4f, y - k * 0.10f, x + k * 2.4f, y + k * 1.0f);
            p.setColor(alpha(lamp, 0.13f * bright));
            c.drawOval(box, p);
            p.setColor(alpha(tone(i == 0 ? light ? 0xFF6FB0D4 : 0xFF27475C : light ? 0xFFD8DCE0 : 0xFF2B3036), on));
            box.set(x - k, y - k * 0.62f, x + k, y);
            c.drawRoundRect(box, k * 0.24f, k * 0.24f, p);
            p.setColor(alpha(tone(0xFF0A0D11), on));
            box.set(x - k * 0.52f, y - k * 0.96f, x + k * 0.52f, y - k * 0.50f);
            c.drawRoundRect(box, k * 0.28f, k * 0.28f, p);
            for (int j = -1; j <= 1; j += 2) {
                float lx = x + j * k * 0.72f, ly = y - k * 0.36f, rr = Math.max(1.1f, k * 0.17f);
                p.setColor(alpha(lamp, 0.18f * bright)); c.drawCircle(lx, ly, rr * 5.0f, p);
                p.setColor(alpha(lamp, 0.35f * bright)); c.drawCircle(lx, ly, rr * 2.2f, p);
                p.setColor(alpha(lamp, on)); c.drawCircle(lx, ly, rr, p);
            }
        }
        sink(c, h * ground);
    }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float lean = Math.min(b.width() * 0.45f, b.height() * 0.3f);
        android.graphics.Path q = new android.graphics.Path();
        q.moveTo(b.left + lean, b.top); q.lineTo(b.right + lean * 0.4f, b.top); q.lineTo(b.right - lean * 0.4f, b.bottom); q.lineTo(b.left - lean * 0.2f, b.bottom); q.close();
        p.setColor(gone ? accent : alpha(ink[INK], 0.22f));
        c.drawPath(q, p);
    }
}
