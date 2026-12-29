package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;

/** Projection: the land as thin lines of light on the windscreen, the horizon and its marks, the road running in. */
final class VistaWire extends Vista {
    @Override int[][] keys() { return null; }
    @Override int shade() { return 0; }
    @Override float round() { return 0.5f; }

    @Override int[] inks() {
        float d = daylight(hour, rise, set), bad = code == 3 || foggy() || wet(code) || snowy(code) ? 0.35f : 0;
        int g = page ? pal.bg : pal.card, on = mix(lit(light ? 0xFF0D6E66 : 0xFF7DF9D8), pal.text2, bad);
        int[] c = new int[14];
        java.util.Arrays.fill(c, g);
        c[TOP] = g;
        c[MID] = mix(g, on, 0.02f + 0.03f * d);
        c[LOW] = mix(g, on, 0.05f + 0.07f * d);
        c[INK] = pal.text;
        c[DISC] = pal.second;
        c[LIT] = on;
        c[HILL] = mix(g, on, 0.55f);
        c[TREE] = mix(g, on, 0.28f);
        c[WATER] = mix(g, on, 0.70f);
        c[CLOUD] = mix(g, pal.text, 0.60f); c[CLOUD2] = mix(g, on, 0.30f);
        return c;
    }

    private float hair() { return Math.max(1, s * 0.0030f); }

    @Override void back(Canvas c) {
        sky(c);
        line.setStrokeCap(Paint.Cap.BUTT);
        if (day < 0.6f && cover < 0.95f) for (int i = 0; i < shape.stars.length; i += 6) {
            p.setColor(alpha(ink[INK], 0.75f * shape.stars[i + 2] * (1 - day / 0.6f) * past(shape.stars[i + 1])));
            c.drawCircle(shape.stars[i], shape.stars[i + 1], Math.max(0.8f, s * 0.0022f), p);
        }
        // the ladder: short lines at each height over the horizon
        for (int i = 1; i < 5; i++) {
            float y = hz - s * 0.075f * i, half = s * (i % 2 == 0 ? 0.050f : 0.028f), x = w * 0.90f;
            line.setColor(alpha(ink[HILL], 0.8f * past(y)));
            line.setStrokeWidth(hair());
            c.drawLine(x - half, y, x + half, y, line);
            if (i % 2 == 0) { c.drawLine(x - half, y, x - half, y + s * 0.010f, line); c.drawLine(x + half, y, x + half, y + s * 0.010f, line); }
        }
        if (seen > 0) {
            float r = discR * 0.70f, a = Math.min(1, 0.35f + seen), q = r * 1.75f, l = r * 0.55f;
            Path ring = new Path();
            ring.addCircle(discX, discY, r, Path.Direction.CW);
            p.setColor(alpha(ink[DISC], (sun ? 0.28f : 0.10f) * a));
            c.drawCircle(discX, discY, r, p);
            trace(c, ring, alpha(ink[DISC], a), hair() * 1.6f);
            if (!sun) { Path m = new Path(); m.addArc(new android.graphics.RectF(discX - r * 0.5f, discY - r, discX + r * 0.5f, discY + r), 90, 180); trace(c, m, alpha(ink[DISC], a), hair() * 1.3f); }
            // held in a frame, as a target is
            Path f = new Path();
            for (int i = 0; i < 4; i++) { float dx = i % 2 == 0 ? -1 : 1, dy = i < 2 ? -1 : 1; f.moveTo(discX + dx * q, discY + dy * (q - l)); f.lineTo(discX + dx * q, discY + dy * q); f.lineTo(discX + dx * (q - l), discY + dy * q); }
            trace(c, f, alpha(ink[LIT], 0.75f * a), hair() * 1.2f);
        }
        line.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override void front(Canvas c) {
        float end = h * ground, peak = w * 0.38f, tall = s * summit();
        line.setStrokeJoin(Paint.Join.ROUND);
        for (int k = 0; k < 2; k++) {
            float base = hz + (k == 0 ? 0 : s * 0.012f);
            int n = Math.max(8, Math.round(w / s * (k == 0 ? 17 : 13)));
            float[] x = new float[n + 1], y = new float[n + 1];
            for (int i = 0; i <= n; i++) {
                x[i] = w * i / n + (i == 0 || i == n ? 0 : (hash(i, 44 + k) - 0.5f) * w / n * 0.6f);
                y[i] = base - (k == 0 ? tall * massif((x[i] - peak) / s / 1.05f) * (0.86f + 0.22f * hash(i, 46)) : s * (0.018f + 0.070f * ridge(x[i] / s * 5, 21, 0.9f)));
            }
            Path q = new Path();
            q.moveTo(-1, h + 1);
            for (int i = 0; i <= n; i++) q.lineTo(x[i], y[i]);
            q.lineTo(w + 1, h + 1); q.close();
            p.setColor(0xFFFFFFFF);
            fill(c, q, down(hz - tall, hz, mix(ink[GROUND], ink[LIT], k == 0 ? 0.10f : 0.07f), ink[GROUND]));
            // its faces: down to a second line, then to the foot
            float[] my = new float[n + 1], mx = new float[n + 1];
            for (int i = 0; i <= n; i++) { mx[i] = x[i] + (hash(i, 48 + k) - 0.5f) * w / n * 0.5f; my[i] = y[i] + (base - y[i]) * (0.40f + 0.25f * hash(i, 50 + k)); }
            Path f = new Path();
            for (int i = 0; i <= n; i++) {
                f.moveTo(x[i], y[i]); f.lineTo(mx[i], my[i]); f.lineTo(x[i], base);
                if (i < n) { f.moveTo(x[i], y[i]); f.lineTo(mx[i + 1], my[i + 1]); f.moveTo(mx[i], my[i]); f.lineTo(mx[i + 1], my[i + 1]); f.moveTo(mx[i], my[i]); f.lineTo(x[i + 1], base); }
            }
            trace(c, f, alpha(ink[TREE], k == 0 ? 0.95f : 0.8f), Math.max(1, hair() * 0.75f));
            Path top = new Path();
            for (int i = 0; i <= n; i++) if (i == 0) top.moveTo(x[i], y[i]); else top.lineTo(x[i], y[i]);
            trace(c, top, k == 0 ? ink[WATER] : ink[HILL], hair() * (k == 0 ? 1.6f : 1.2f));
        }
        p.setColor(ink[GROUND]);
        c.drawRect(0, hz + s * 0.012f, w, h + 1, p);
        line.setColor(ink[LIT]);
        line.setStrokeWidth(hair() * 1.4f);
        c.drawLine(0, hz + s * 0.012f, w, hz + s * 0.012f, line);
    }

    /** The road, and lines across it that come nearer. */
    @Override void land(Canvas c, float t) {
        float top = hz + s * 0.012f, end = small ? h : h * ground, deep = end - top, x = w * 0.5f, near = Math.max(w, s) * 0.34f;
        line.setStrokeCap(Paint.Cap.BUTT);
        for (int side = -1; side <= 1; side += 2) {
            line.setStrokeWidth(hair() * 1.5f);
            line.setShader(down(top, end, ink[LIT], alpha(ink[LIT], small ? 0.5f : 0)));
            line.setColor(0xFFFFFFFF);
            c.drawLine(x + side * s * 0.008f, top, x + side * near, end, line);
            line.setStrokeWidth(Math.max(1, hair() * 0.8f));
            line.setShader(down(top, end, ink[TREE], alpha(ink[TREE], small ? 0.5f : 0)));
            for (int i = 2; i < 6; i++) c.drawLine(x + side * s * 0.008f * i, top, x + side * near * i * 0.95f, end, line);
        }
        line.setShader(null);
        for (int i = 0; i < 9; i++) {
            float z = i + 1 - frac(t * 0.55f), a = 1 / (0.20f + z * 0.80f);
            if (a > 1) continue;
            float y = top + deep * a, fade = small ? 0.8f : 1 - a;
            line.setColor(alpha(ink[TREE], fade));
            line.setStrokeWidth(Math.max(1, hair() * 0.8f));
            c.drawLine(0, y, w, y, line);
            // the dash in the middle of the road
            float b = 1 / (0.20f + (z + 0.45f) * 0.80f), r0 = s * 0.0012f + s * 0.010f * a, r1 = s * 0.0012f + s * 0.010f * b;
            Path q = new Path();
            q.moveTo(x - r0, y); q.lineTo(x + r0, y); q.lineTo(x + r1, top + deep * b); q.lineTo(x - r1, top + deep * b); q.close();
            p.setColor(alpha(ink[DISC], fade));
            c.drawPath(q, p);
        }
        line.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override Bitmap cloud(int kind, int[] k) {
        Bitmap b = sheet(kind);
        Canvas c = new Canvas(b);
        float cw = b.getWidth(), ch = b.getHeight(), t = Math.max(1, hair() * 1.2f * Math.max(0.5f, detail));
        Path q = puff(kind, cw, ch);
        fill(c, q, down(0, ch, mix(k[GROUND], k[LIT], 0.14f), k[GROUND]));
        trace(c, q, k[CLOUD], t);
        return b;
    }

    @Override void rain(Canvas c, float t) {
        int n = Math.round((26 + 56 * fall(code)) * Math.min(2.2f, w / s));
        line.setStrokeWidth(hair());
        for (int i = 0; i < n; i++) {
            float z = hash(i, 11), a = hash(i, 12) + t * (0.9f + 0.6f * z), y = frac(a) * h * ground, x = hash(i + (int) Math.floor(a) * 13, 13) * w, l = s * (0.024f + 0.034f * z);
            line.setColor(alpha(ink[LIT], (0.30f + 0.50f * z) * past(y)));
            c.drawLine(x, y, x, y + l, line);
        }
    }

    @Override void snow(Canvas c, float t) {
        int n = Math.round((30 + 50 * fall(code)) * Math.min(2.2f, w / s));
        line.setStrokeWidth(hair() * 0.9f);
        for (int i = 0; i < n; i++) {
            float z = hash(i, 18), y = frac(hash(i, 19) + t * (0.04f + 0.05f * z)) * h * ground, x = hash(i, 20) * w, r = s * (0.0035f + 0.0040f * z);
            line.setColor(alpha(ink[INK], (0.45f + 0.5f * z) * past(y)));
            c.drawCircle(x, y, r, line);
        }
    }

    @Override void mist(Canvas c, float t) {
        line.setStrokeWidth(hair());
        line.setPathEffect(new DashPathEffect(new float[] { s * 0.09f, s * 0.03f }, t * s * 0.012f));
        line.setColor(alpha(ink[LIT], 0.5f));
        for (int j = 0; j < 8; j++) { float y = hz - s * 0.15f + s * 0.032f * j, x = w * 0.3f * hash(j, 39); c.drawLine(x, y, x + w * (0.45f + 0.3f * hash(j, 38)), y, line); }
        line.setPathEffect(null);
    }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float x = b.centerX(), r = Math.max(1, Ui.u(1.4f));
        p.setColor(gone ? alpha(accent, 0.24f) : alpha(ink[INK], 0.10f));
        c.drawRect(b, p);
        p.setColor(gone ? accent : alpha(ink[INK], 0.55f));
        c.drawRect(b.left, b.top, b.right, b.top + r * 1.6f, p);
    }
}
