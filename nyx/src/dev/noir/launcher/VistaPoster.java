package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Path;

/** Héritage: a travel poster of the fifties, printed in a few flat inks; an old saloon on the winding road. */
final class VistaPoster extends VistaWay {
    private static final int[][] DARK = {
        { 0xFF141D2B, 0xFF24364A, 0xFF52677A, 0xFFFFF0C8, 0xFF2B4152, 0xFF1D3036, 0xFF122022, 0xFF4B5258 },
        { 0xFF3B1E2E, 0xFF97403A, 0xFFF29A4E, 0xFFFFE2A0, 0xFF7E4344, 0xFF4B3636, 0xFF262321, 0xFF8A6A58 },
        { 0xFF11506A, 0xFF2F8794, 0xFFF0DDA8, 0xFFFFF0C4, 0xFF5F9A94, 0xFF5A8250, 0xFF2D4A2E, 0xFFCDB68C },
        { 0xFF2A3338, 0xFF4C5A5E, 0xFF939C94, 0xFFE8E2D0, 0xFF5E6E70, 0xFF47594C, 0xFF243029, 0xFF8C8878 } };
    private static final int[][] LIGHT = {
        { 0xFF8FA0AE, 0xFFB2BCBE, 0xFFE2DDC6, 0xFFFFFDF0, 0xFF879A9E, 0xFF8C9C82, 0xFFB4BC9A, 0xFFE3D9BE },
        { 0xFFDFA98C, 0xFFF2C38E, 0xFFFBE3B0, 0xFFE8542E, 0xFFC99478, 0xFFB29C6E, 0xFFC6B884, 0xFFEFE0BC },
        { 0xFF7CC0BC, 0xFFB2DAC4, 0xFFF6EBC4, 0xFFF07F2E, 0xFF7FB4A4, 0xFF94AE66, 0xFFB9C680, 0xFFF1E4C0 },
        { 0xFFABB4AE, 0xFFC6CBBE, 0xFFE6E2CC, 0xFFFFFFFF, 0xFF98A49E, 0xFF9CA88A, 0xFFBCC2A2, 0xFFE4DCC4 } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }

    @Override void back(Canvas c) {
        // five inks, one under the other
        for (int i = 0; i < 6; i++) {
            float a = i / 5f;
            p.setColor(a < 0.55f ? mix(ink[TOP], ink[MID], a / 0.55f) : mix(ink[MID], ink[LOW], (a - 0.55f) / 0.45f));
            c.drawRect(0, i == 0 ? 0 : hz * (0.40f + 0.115f * i), w, h, p);
        }
        stars(c, tone(0xFFFFF0C8), 0.8f);
        if (seen <= 0) return;
        for (int i = 3; i >= 0; i--) {
            p.setColor(alpha(ink[DISC], i == 0 ? Math.min(1, seen * 1.2f) : (light ? 0.20f : 0.13f) * seen));
            c.drawCircle(discX, discY, discR * (1 + 0.62f * i), p);
        }
    }

    @Override float middle(float a) { float b = 1 - a; return w * (0.46f + 0.26f * (float) Math.sin(b * 5.4f) * b * (0.35f + 0.65f * a) + 0.03f * a); }
    @Override float half(float a) { return Math.max(w, s) * (0.004f + 0.20f * a * a); }

    /** A flat hill, its sunny back a lighter ink. */
    private void hill(Canvas c, int seed, float base, float tall, float freq, int colour, float lit) {
        Path q = skyline(seed, base, tall, freq, 0, h + s);
        p.setColor(mix(colour, ink[LOW], lit));
        c.drawPath(q, p);
        c.save();
        c.clipPath(q);
        c.translate(sun ? (discX > w / 2 ? -1 : 1) * s * 0.055f : s * 0.05f, s * 0.020f);
        p.setColor(colour);
        c.drawPath(q, p);
        c.restore();
    }

    private void poplar(Canvas c, float x, float y, float hi, int colour) {
        p.setColor(colour);
        box.set(x - hi * 0.13f, y - hi, x + hi * 0.13f, y - hi * 0.08f);
        c.drawOval(box, p);
        c.drawRect(x - hi * 0.018f, y - hi * 0.2f, x + hi * 0.018f, y, p);
        p.setColor(mix(colour, ink[LOW], 0.22f));
        box.set(x - hi * 0.13f, y - hi, x + hi * 0.01f, y - hi * 0.08f);
        c.drawOval(box, p);
    }

    @Override void front(Canvas c) {
        float end = h * ground;
        foot = end + s * 0.05f;
        p.setColor(ink[LIT]);
        c.drawPath(massif(w * 0.36f, hz + s * 0.01f, s * summit(), 1.1f, h + s), p);
        if (snowy(code) || day > 0.5f) {
            Path cap = massif(w * 0.36f, hz + s * 0.01f, s * summit(), 1.1f, h + s);
            c.save();
            c.clipPath(cap);
            c.clipRect(0, 0, w, hz - s * summit() * 0.68f);
            p.setColor(mix(ink[LIT], tone(0xFFFFFFFF), 0.62f));
            c.drawPath(cap, p);
            c.restore();
        }
        hill(c, 3, hz + s * 0.020f, s * 0.12f, 3.6f, mix(ink[HILL], ink[LIT], 0.40f), 0.22f);
        hill(c, 8, hz + s * 0.050f, s * 0.09f, 2.8f, ink[HILL], 0.18f);
        // the plain and its fields
        p.setColor(mix(ink[HILL], ink[TREE], 0.55f));
        c.drawRect(0, hz + s * 0.030f, w, h + 1, p);
        for (int i = 0; i < 4; i++) {
            float y = hz + s * (0.040f + 0.045f * i * (1 + 0.35f * i));
            Path f = new Path();
            f.moveTo(0, y + s * 0.02f * (i % 2)); f.quadTo(w * 0.5f, y - s * 0.03f, w, y + s * 0.02f * (1 - i % 2)); f.lineTo(w, h + 1); f.lineTo(0, h + 1); f.close();
            p.setColor(mix(mix(ink[HILL], ink[TREE], 0.45f + 0.18f * i), ink[LOW], i % 2 == 0 ? 0.13f : 0));
            c.drawPath(f, p);
        }
        strip(c, -1, 1, 0.10f, 1.15f, ink[WATER]);
        strip(c, 0.55f, 1, 0.10f, 1.15f, mix(ink[WATER], ink[TREE], 0.22f));
        for (int i = 0; i < 9; i++) { float a = 0.16f + 0.94f * (float) Math.pow(i / 9f, 1.5), b = a + 0.045f * (0.4f + a); strip(c, -0.05f, 0.05f, a, b, mix(ink[WATER], tone(0xFFFFFFFF), light ? 0.75f : 0.45f)); }
        float[] at = { 0.20f, 0.30f, 0.43f, 0.62f, 0.86f };
        for (float a : at) for (int side = -1; side <= 1; side += 2) poplar(c, middle(a) + side * (half(a) * 1.35f + s * 0.012f), down(a) + s * 0.004f, s * (0.045f + 0.17f * a * a), mix(ink[TREE], 0xFF000000, light ? 0.30f : 0.20f));
        sink(c, end);
    }

    /** The saloon comes towards us, a round roof and two round lamps. */
    @Override void land(Canvas c, float t) {
        float a = frac(t * 0.075f), q = 0.14f + a * a * 0.96f, x = middle(q) - 0.42f * half(q), y = down(q), k = half(q) * 0.34f;
        float fade = Math.min(1, (1 - a) * 8) * Math.min(1, a * 8);
        if (small && y > h || k < 0.6f || fade <= 0) return;
        int body = alpha(tone(light ? 0xFFA8301C : 0xFFB8452B), fade), dark = alpha(tone(0xFF1C1512), fade), lamp = alpha(tone(0xFFFFF0C4), fade);
        if (day < 0.6f) for (int i = -1; i <= 1; i += 2) { p.setColor(alpha(tone(0xFFFFE6A8), 0.20f * fade * (1 - day))); c.drawCircle(x + i * k * 0.66f, y - k * 0.52f, k * 1.1f, p); }
        p.setColor(dark);
        for (int i = -1; i <= 1; i += 2) { box.set(x + i * k * 0.72f - k * 0.16f, y - k * 0.30f, x + i * k * 0.72f + k * 0.16f, y); c.drawRoundRect(box, k * 0.06f, k * 0.06f, p); }
        p.setColor(body);
        box.set(x - k * 0.70f, y - k * 1.42f, x + k * 0.70f, y - k * 0.40f);
        c.drawRoundRect(box, k * 0.46f, k * 0.46f, p);
        box.set(x - k, y - k * 0.92f, x + k, y - k * 0.16f);
        c.drawRoundRect(box, k * 0.32f, k * 0.32f, p);
        p.setColor(dark);
        box.set(x - k * 0.54f, y - k * 1.26f, x + k * 0.54f, y - k * 0.90f);
        c.drawRoundRect(box, k * 0.18f, k * 0.18f, p);
        // the upright grille between the lamps
        p.setColor(alpha(tone(0xFFE4DED0), fade));
        box.set(x - k * 0.20f, y - k * 0.86f, x + k * 0.20f, y - k * 0.26f);
        c.drawRoundRect(box, k * 0.08f, k * 0.08f, p);
        c.drawRect(x - k * 0.96f, y - k * 0.26f, x + k * 0.96f, y - k * 0.17f, p);
        p.setColor(lamp);
        for (int i = -1; i <= 1; i += 2) c.drawCircle(x + i * k * 0.62f, y - k * 0.56f, k * 0.19f, p);
    }

    /** Clouds in two inks. */
    @Override Bitmap cloud(int kind, int[] k) {
        Bitmap b = sheet(kind);
        Canvas c = new Canvas(b);
        Path q = puff(kind, b.getWidth(), b.getHeight());
        p.setColor(k[CLOUD2]);
        c.drawPath(q, p);
        c.clipPath(q);
        c.translate(-b.getWidth() * 0.03f, -b.getHeight() * 0.13f);
        p.setColor(k[CLOUD]);
        c.drawPath(q, p);
        return b;
    }

    @Override void mist(Canvas c, float t) { bands(c, t, ink[LOW], 0.8f, 1); }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float r = b.width() * 0.5f;
        p.setColor(gone ? accent : alpha(ink[INK], 0.24f));
        c.drawRoundRect(b, r, r, p);
    }
}
