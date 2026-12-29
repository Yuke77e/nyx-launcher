package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RectF;

/** Galet: flat tones, everything round, a sun with scallops that turns slowly. */
final class VistaPebbles extends Vista {
    private static final int[][] DARK = {
        { 0xFF1E2733, 0xFF1E2733, 0xFF1E2733, 0xFFEDE6C6, 0xFF33414F, 0xFF31493B, 0xFF263A2D, 0xFF2B4657 },
        { 0xFF5C3B33, 0xFF5C3B33, 0xFF5C3B33, 0xFFFFC58C, 0xFF84544A, 0xFF68593A, 0xFF424A28, 0xFF945F4D },
        { 0xFF35606E, 0xFF35606E, 0xFF35606E, 0xFFFFD583, 0xFF5B8E8A, 0xFF62824A, 0xFF425C34, 0xFF5296A4 },
        { 0xFF383F39, 0xFF383F39, 0xFF383F39, 0xFFCBD1C0, 0xFF525C53, 0xFF4A5642, 0xFF37402F, 0xFF52605E } };
    private static final int[][] LIGHT = {
        { 0xFFC3CCE9, 0xFFC3CCE9, 0xFFC3CCE9, 0xFFFFFBEA, 0xFFAFB9DE, 0xFFB2CFB2, 0xFFCBDDBD, 0xFFA6BEE0 },
        { 0xFFFFD8BC, 0xFFFFD8BC, 0xFFFFD8BC, 0xFFEE7E4E, 0xFFF3BCA2, 0xFFE0CA97, 0xFFDDE3B4, 0xFFF6BFA9 },
        { 0xFFC7E8EE, 0xFFC7E8EE, 0xFFC7E8EE, 0xFFFFBE3D, 0xFFA5D6CE, 0xFFB7D392, 0xFFD3E6B4, 0xFF94D0DD },
        { 0xFFDADFD5, 0xFFDADFD5, 0xFFDADFD5, 0xFFF6F7EF, 0xFFC1C9BE, 0xFFC5D1B5, 0xFFD7E0CB, 0xFFB9C7C8 } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }
    @Override int[] inks() {
        int[] c = super.inks();
        c[GROUND] = mix(c[TREE], pal.card, 0.70f);
        c[CLOUD] = c[CLOUD2] = light ? mix(c[TOP], 0xFFFFFFFF, 0.70f) : mix(c[TOP], tone(0xFFFFFFFF), 0.22f);
        return c;
    }
    @Override int shade() { return 0; }
    @Override float round() { return 1.5f; }

    /** A disc of radius 1 with this many scallops. */
    static Path cookie(int lobes, float deep) {
        Path q = new Path();
        for (int i = 0; i <= 180; i++) {
            double a = Math.PI * 2 * i / 180, r = 1 - deep + deep * Math.cos(a * lobes);
            if (i == 0) q.moveTo((float) (r * Math.cos(a)), (float) (r * Math.sin(a))); else q.lineTo((float) (r * Math.cos(a)), (float) (r * Math.sin(a)));
        }
        q.close();
        return q;
    }
    private static final Path SUN = cookie(12, 0.055f), FLAKE = cookie(6, 0.13f);

    @Override void back(Canvas c) {
        c.drawColor(ink[TOP]);
        if (day < 0.6f && cover < 0.95f) for (int i = 0; i < shape.stars.length; i += 12) {
            p.setColor(alpha(ink[INK], (0.25f + 0.5f * shape.stars[i + 2]) * (1 - day / 0.6f) * (1 - cover * 0.6f) * past(shape.stars[i + 1])));
            c.drawCircle(shape.stars[i], shape.stars[i + 1], s * (0.003f + 0.005f * shape.stars[i + 2]), p);
        }
    }

    @Override void air(Canvas c, float t) {
        if (seen <= 0) return;
        int col = mix(ink[TOP], ink[DISC], Math.min(1, seen * 1.2f));
        c.save();
        c.translate(discX, discY);
        float r = discR * 1.12f;
        if (sun) {
            p.setColor(mix(ink[TOP], col, 0.26f));
            c.drawCircle(0, 0, r * 1.62f, p);
            c.rotate(t * 4);
            c.scale(r, r);
            p.setColor(col);
            c.drawPath(SUN, p);
        } else {
            p.setColor(col);
            c.drawCircle(0, 0, r, p);
            p.setColor(mix(col, ink[TOP], 0.30f));
            c.drawCircle(-r * 0.30f, -r * 0.20f, r * 0.26f, p);
            c.drawCircle(r * 0.32f, r * 0.14f, r * 0.19f, p);
            c.drawCircle(-r * 0.08f, r * 0.50f, r * 0.14f, p);
        }
        c.restore();
    }

    private void stone(Canvas c, float cx, float base, float half, float tall, int colour) {
        p.setColor(colour);
        // rounder at the shoulders than an ellipse
        Path q = new Path();
        q.moveTo(cx - half, base + tall);
        q.lineTo(cx - half, base);
        q.cubicTo(cx - half, base - tall * 0.66f, cx - half * 0.58f, base - tall, cx, base - tall);
        q.cubicTo(cx + half * 0.58f, base - tall, cx + half, base - tall * 0.66f, cx + half, base);
        q.lineTo(cx + half, base + tall);
        q.close();
        c.drawPath(q, p);
    }

    @Override void front(Canvas c) {
        float end = h * ground;
        c.save();
        c.clipRect(0, 0, w, hz + 1);
        for (float x = w * 0.30f; ; x += s * 1.5f) {
            stone(c, x, hz, s * 0.27f, s * Math.min(0.30f, summit() + 0.025f), ink[LIT]);
            stone(c, x + s * 0.34f, hz, s * 0.25f, s * 0.130f, mix(ink[LIT], ink[HILL], 0.45f));
            stone(c, x - s * 0.36f, hz, s * 0.24f, s * 0.15f, mix(ink[LIT], ink[HILL], 0.6f));
            stone(c, x + s * 0.72f, hz, s * 0.30f, s * 0.115f, ink[HILL]);
            stone(c, x + s * 1.08f, hz, s * 0.22f, s * 0.20f, mix(ink[LIT], ink[HILL], 0.3f));
            if (x > w) break;
        }
        // round trees by the water
        for (int i = 0; i < 7; i++) {
            float r = s * (0.018f + 0.022f * hash(i, 31)), x = w - s * (0.03f + 0.062f * i) - s * 0.02f * hash(i, 32);
            p.setColor(mix(ink[HILL], ink[TREE], 0.35f + 0.6f * hash(i, 33)));
            c.drawRoundRect(new RectF(x - r, hz - r * 3.2f, x + r, hz + r), r, r, p);
        }
        c.restore();
        p.setColor(ink[WATER]);
        c.drawRect(0, hz, w, h, p);
        // the near bank
        c.save();
        c.clipRect(0, hz, w, h);
        for (float x = w * 0.16f; ; x += s * 1.3f) {
            stone(c, x, end + s * 0.02f, s * 0.34f, s * 0.070f, ink[TREE]);
            stone(c, x + s * 0.62f, end + s * 0.02f, s * 0.42f, s * 0.045f, mix(ink[TREE], ink[HILL], 0.25f));
            if (x > w) break;
        }
        c.restore();
        if (small) return;
        p.setColor(ink[GROUND]);
        float r = s * 0.085f;
        c.drawRoundRect(new RectF(0, end + s * 0.004f, w, h + r * 2), r, r, p);
        p.setColor(ink[TREE]);
        // the corners left by the rounded ground are the bank's
        Path q = new Path(), g = new Path();
        q.addRect(0, end + s * 0.004f, w, end + s * 0.004f + r, Path.Direction.CW);
        g.addRoundRect(new RectF(0, end + s * 0.004f, w, h + r * 2), r, r, Path.Direction.CW);
        q.op(g, Path.Op.DIFFERENCE);
        c.drawPath(q, p);
    }

    @Override void mist(Canvas c, float t) { bands(c, t, mix(ink[TOP], light ? 0xFFFFFFFF : ink[INK], light ? 0.75f : 0.30f), 0.88f, 1); }

    /** Waves as the progress of a track is drawn. */
    @Override void land(Canvas c, float t) {
        float end = h * ground;
        for (int i = 0; i < 3; i++) {
            float y = hz + (end - hz) * (0.24f + 0.22f * i), l = s * (0.16f + 0.07f * i), len = s * (0.040f + 0.010f * i), amp = s * 0.0055f, go = t * (0.5f + 0.1f * i);
            for (int j = 0; j < Math.max(1, Math.round(w / s * 1.3f)); j++) {
                float x0 = i == 1 ? discX - l / 2 : frac(hash(i * 7 + j, 34) + j * 0.37f) * (w - l);
                wing.reset();
                for (int q = 0; q <= 24; q++) {
                    float x = x0 + l * q / 24, dy = y + amp * (float) Math.sin((x - x0) / len * 6.2832f + go * 3);
                    if (q == 0) wing.moveTo(x, dy); else wing.lineTo(x, dy);
                }
                boolean lit = i == 1 && j == 0 && seen > 0.5f;
                trace(c, wing, lit ? ink[DISC] : mix(ink[WATER], light ? 0xFFFFFFFF : ink[INK], light ? 0.55f : 0.30f), s * 0.0095f);
                if (i == 1) break;
            }
        }
    }

    @Override Bitmap cloud(int kind, int[] k) {
        Bitmap b = sheet(kind);
        Canvas c = new Canvas(b);
        p.setColor(k[CLOUD]);
        float cw = b.getWidth(), ch = b.getHeight(), r = ch * 0.22f;
        c.drawRoundRect(new RectF(0, ch - r * 2, cw, ch), r, r, p);
        c.drawRoundRect(new RectF(cw * 0.16f, ch - r * 3.4f, cw * (kind == 1 ? 0.80f : 0.62f), ch - r * 0.4f), r * 1.5f, r * 1.5f, p);
        if (kind != 1) c.drawCircle(cw * 0.60f, ch - r * 2.2f, r * 1.5f, p);
        return b;
    }

    @Override void rain(Canvas c, float t) {
        int n = Math.round((14 + 34 * fall(code)) * Math.min(2.2f, w / s));
        float g = h * ground;
        for (int i = 0; i < n; i++) {
            float z = hash(i, 11), a = hash(i, 12) + t * (0.8f + 0.5f * z), y = frac(a) * (g + s * 0.1f) - s * 0.05f, x = hash(i + (int) Math.floor(a) * 13, 13) * (w + s * 0.06f), l = s * (0.024f + 0.018f * z);
            line.setColor(alpha(mix(ink[WATER], light ? ink[INK] : 0xFFFFFFFF, light ? 0.22f : 0.42f), 0.90f * past(y)));
            line.setStrokeWidth(s * 0.0100f);
            if (y + l > g) continue;
            c.drawLine(x, y, x - l * 0.16f, y + l, line);
        }
    }

    @Override void snow(Canvas c, float t) {
        int n = Math.round((18 + 30 * fall(code)) * Math.min(2.2f, w / s));
        float g = h * ground;
        int white = light ? 0xFFFFFFFF : mix(ink[TOP], 0xFFFFFFFF, 0.82f);
        for (int i = 0; i < n; i++) {
            float z = hash(i, 18), y = frac(hash(i, 19) + t * (0.05f + 0.05f * z)) * (g + s * 0.06f) - s * 0.03f, x = frac(hash(i, 20) + 0.012f * (float) Math.sin(t * 0.8f + i)) * w, r = s * (0.006f + 0.010f * z);
            p.setColor(alpha(white, past(y)));
            c.save();
            c.translate(x, y);
            c.rotate(t * 20 * (z - 0.5f) + i * 40);
            c.scale(r, r);
            c.drawPath(FLAKE, p);
            c.restore();
        }
    }

    @Override void bar(Canvas c, RectF b, boolean gone) {
        float grow = b.width() * 0.16f, r = b.width() / 2 + grow;
        p.setColor(gone ? accent : alpha(ink[INK], 0.18f));
        box.set(b.left - grow, Math.min(b.top, b.bottom - r * 2), b.right + grow, b.bottom);
        c.drawRoundRect(box, r, r, p);
    }
}
