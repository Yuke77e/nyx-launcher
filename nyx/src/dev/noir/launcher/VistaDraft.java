package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;

/** Atelier: the landscape as an architect draws it: outlines, hatching on the sides in the shade, axes and measures. */
final class VistaDraft extends Vista {
    @Override int[][] keys() { return null; }
    @Override int shade() { return 0; }
    @Override float round() { return 0; }

    @Override int[] inks() {
        float d = daylight(hour, rise, set);
        int sheet = page ? pal.bg : pal.card;
        int[] c = new int[14];
        java.util.Arrays.fill(c, sheet);
        c[TOP] = mix(sheet, light ? 0xFFFFFFFF : pal.text, light ? 0 : 0.03f + 0.07f * d);
        c[MID] = mix(sheet, light ? pal.second : pal.text, light ? 0.02f + 0.04f * (1 - d) : 0.02f + 0.03f * d);
        c[INK] = pal.text;
        c[DISC] = accent;
        c[LIT] = mix(sheet, pal.text, 0.80f);
        c[HILL] = mix(sheet, pal.text, 0.58f);
        c[TREE] = mix(sheet, pal.text, 0.40f);
        c[SHADE] = mix(sheet, pal.text, 0.26f);
        c[CLOUD] = mix(sheet, pal.text, 0.72f); c[CLOUD2] = mix(sheet, pal.text, 0.34f);
        return c;
    }

    private float hair() { return Math.max(1, s * 0.0030f); }

    /** Slanted lines inside this outline, that far apart. */
    private void hatch(Canvas c, Path in, float left, float top, float right, float bottom, float apart, int colour) {
        c.save();
        c.clipPath(in);
        line.setColor(colour);
        line.setStrokeWidth(Math.max(1, hair() * 0.7f));
        for (float x = left - (bottom - top); x < right; x += apart) c.drawLine(x, bottom, x + (bottom - top), top, line);
        c.restore();
    }

    private void axes(Canvas c, float x, float y, float r, int colour) {
        line.setColor(colour);
        line.setStrokeWidth(Math.max(1, hair() * 0.8f));
        line.setPathEffect(new DashPathEffect(new float[] { s * 0.026f, s * 0.008f, s * 0.006f, s * 0.008f }, 0));
        c.drawLine(x - r, y, x + r, y, line);
        c.drawLine(x, y - r, x, y + r, line);
        line.setPathEffect(null);
    }

    /** A measure between two points of one height, its value left out: a word here would say nothing. */
    private void measure(Canvas c, float x0, float x1, float y, int colour) {
        float a = s * 0.014f;
        line.setColor(colour);
        line.setStrokeWidth(Math.max(1, hair() * 0.8f));
        c.drawLine(x0, y, x1, y, line);
        for (int i = 0; i < 2; i++) { float x = i == 0 ? x0 : x1, q = i == 0 ? 1 : -1; c.drawLine(x, y - a, x, y + a, line); c.drawLine(x, y, x + q * a, y - a * 0.35f, line); c.drawLine(x, y, x + q * a, y + a * 0.35f, line); }
    }

    @Override void back(Canvas c) {
        c.drawColor(ink[GROUND]);
        line.setStrokeCap(Paint.Cap.BUTT);
        p.setColor(0xFFFFFFFF);
        p.setShader(down(0, hz, ink[TOP], ink[MID]));
        c.drawRect(0, 0, w, hz, p);
        p.setShader(null);
        float end = h * ground, q = Ui.u(page ? 24 : 16);
        for (int i = 1; i * q < Math.max(w, end); i++) {
            line.setStrokeWidth(1);
            line.setColor(alpha(ink[INK], i % 5 == 0 ? 0.13f : 0.05f));
            if (i * q < w) c.drawLine(i * q, 0, i * q, end, line);
            if (i * q < end) c.drawLine(0, i * q, w, i * q, line);
        }
        if (day < 0.6f && cover < 0.95f) for (int i = 0; i < shape.stars.length; i += 6) {
            float x = shape.stars[i], y = shape.stars[i + 1], r = s * (0.003f + 0.005f * shape.stars[i + 2]);
            line.setStrokeWidth(Math.max(1, hair() * 0.7f));
            line.setColor(alpha(ink[INK], 0.8f * shape.stars[i + 2] * (1 - day / 0.6f) * past(y)));
            c.drawLine(x - r, y, x + r, y, line);
            c.drawLine(x, y - r, x, y + r, line);
        }
        // the arc of the day, drawn with compasses
        Path arc = new Path();
        for (int i = 0; i <= 48; i++) { float a = i / 48f; if (i == 0) arc.moveTo(discX(a), discY(a)); else arc.lineTo(discX(a), discY(a)); }
        trace(c, arc, alpha(ink[CLOUD2], 0.9f), Math.max(1, hair() * 0.7f));
        if (seen > 0) {
            float a = Math.min(1, 0.35f + seen), r = discR * 0.78f;
            axes(c, discX, discY, r * 1.75f, alpha(ink[DISC], 0.75f * a));
            p.setColor(ink[GROUND]);
            c.drawCircle(discX, discY, r, p);
            Path ring = new Path();
            ring.addCircle(discX, discY, r, Path.Direction.CW);
            if (sun) { p.setColor(alpha(ink[DISC], 0.20f * a)); c.drawCircle(discX, discY, r, p); }
            else hatch(c, ring, discX - r, discY - r, discX + r * 0.2f, discY + r, s * 0.012f, alpha(ink[DISC], 0.8f * a));
            trace(c, ring, alpha(ink[DISC], a), hair() * 1.5f);
            axes(c, discX, discY, r * 0.28f, alpha(ink[DISC], a));
        }
        line.setStrokeCap(Paint.Cap.ROUND);
    }

    /** An outline over what is behind it. */
    private void outline(Canvas c, Path q, int colour, float wide) { p.setColor(ink[GROUND]); c.drawPath(q, p); trace(c, q, colour, wide); }

    private float wheel, road;

    @Override void front(Canvas c) {
        float end = h * ground, peak = w * 0.34f, tall = s * summit();
        line.setStrokeJoin(Paint.Join.ROUND);
        Path m = massif(peak, hz + s * 0.012f, tall, 1.05f, h + s);
        p.setColor(ink[GROUND]);
        c.drawPath(m, p);
        // the side away from the light
        Path dark = new Path();
        dark.moveTo(peak, hz - tall * 1.1f); dark.lineTo(peak + s * 0.025f, hz - tall * 0.6f); dark.lineTo(peak - s * 0.03f, hz - tall * 0.3f); dark.lineTo(peak + s * 0.02f, hz + s); dark.lineTo(peak + s * 0.46f, hz + s); dark.lineTo(peak + s * 0.46f, hz - tall * 1.1f); dark.close();
        dark.op(m, Path.Op.INTERSECT);
        hatch(c, dark, peak - s * 0.05f, hz - tall * 1.1f, peak + s * 0.5f, hz + s * 0.05f, s * 0.017f, ink[TREE]);
        trace(c, m, ink[LIT], hair() * 1.4f);
        // height of the summit, taken beside it
        line.setColor(ink[SHADE]);
        Path n = skyline(6, hz + s * 0.040f, s * 0.080f, 3.4f, 0, h + s);
        outline(c, n, ink[HILL], hair() * 1.2f);
        // a house, front view
        float hs = s * (small ? 0.085f : 0.095f), hx = w * 0.72f, hy = small ? hz + s * 0.060f : hz + s * 0.075f;
        Path house = new Path();
        house.moveTo(hx - hs, hy); house.lineTo(hx - hs, hy - hs * 0.72f); house.lineTo(hx, hy - hs * 1.42f); house.lineTo(hx + hs, hy - hs * 0.72f); house.lineTo(hx + hs, hy); house.close();
        outline(c, house, ink[LIT], hair() * 1.5f);
        Path roof = new Path();
        roof.moveTo(hx - hs * 1.16f, hy - hs * 0.61f); roof.lineTo(hx, hy - hs * 1.42f); roof.lineTo(hx + hs * 1.16f, hy - hs * 0.61f);
        trace(c, roof, ink[INK], hair() * 1.9f);
        Path in = new Path();
        in.addRect(hx - hs * 0.66f, hy - hs * 0.56f, hx - hs * 0.22f, hy - hs * 0.18f, Path.Direction.CW);
        in.moveTo(hx - hs * 0.44f, hy - hs * 0.56f); in.lineTo(hx - hs * 0.44f, hy - hs * 0.18f);
        in.addRect(hx + hs * 0.20f, hy - hs * 0.60f, hx + hs * 0.56f, hy, Path.Direction.CW);
        if (day < 0.5f) { p.setColor(alpha(accent, 0.55f * (1 - day))); c.drawRect(hx - hs * 0.66f, hy - hs * 0.56f, hx - hs * 0.22f, hy - hs * 0.18f, p); }
        trace(c, in, ink[HILL], hair());
        measure(c, hx - hs, hx + hs, hy - hs * 1.68f, alpha(accent, 0.85f));
        // the ground, cut through, and the road on it
        road = hy + s * 0.055f;
        p.setColor(ink[GROUND]);
        c.drawRect(0, hy, w, h + 1, p);
        line.setColor(ink[INK]);
        line.setStrokeWidth(hair() * 1.9f);
        c.drawLine(0, hy, w, hy, line);
        if (!small) c.drawLine(0, road, w, road, line);
        Path cut = new Path();
        float deep = small ? h - hy : s * 0.045f, from = small ? hy : road;
        cut.addRect(0, from, w, from + deep, Path.Direction.CW);
        hatch(c, cut, 0, from, w, from + deep, s * 0.020f, ink[SHADE]);
        // trees as on a plan of a façade: a circle on a stick
        for (int i = 0; i < Math.round(4 * w / s); i++) {
            float x = w * (0.06f + 0.92f * hash(i, 61)), r = s * (0.018f + 0.014f * hash(i, 62)), y = hy - r * 2.2f;
            if (Math.abs(x - hx) < hs * 1.6f) continue;
            Path q = new Path();
            q.addCircle(x, y, r, Path.Direction.CW);
            outline(c, q, ink[HILL], hair() * 1.1f);
            hatch(c, q, x - r * 0.1f, y - r, x + r, y + r, s * 0.009f, ink[TREE]);
            line.setColor(ink[HILL]);
            line.setStrokeWidth(hair() * 1.2f);
            c.drawLine(x, hy, x, y + r, line);
        }
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.05f, end, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.05f, w, h + 1, p);
        p.setShader(null);
    }

    /** An estate car in outline goes along the road. */
    @Override void land(Canvas c, float t) {
        float k = s * (small ? 0.040f : 0.055f), y = small ? hz + s * 0.060f : road, x = -k * 3 + frac(t * 0.028f + 0.32f) * (w + k * 6);
        Path q = new Path();
        q.moveTo(x - k * 1.02f, y - k * 0.16f); q.lineTo(x - k * 1.04f, y - k * 0.46f); q.lineTo(x - k * 0.96f, y - k * 0.52f); q.lineTo(x - k * 0.74f, y - k * 0.80f); q.quadTo(x - k * 0.2f, y - k * 0.88f, x + k * 0.16f, y - k * 0.80f);
        q.lineTo(x + k * 0.48f, y - k * 0.54f); q.quadTo(x + k * 0.94f, y - k * 0.50f, x + k * 1.04f, y - k * 0.34f); q.lineTo(x + k * 1.04f, y - k * 0.16f); q.close();
        p.setColor(ink[GROUND]);
        c.drawPath(q, p);
        trace(c, q, accent, hair() * 1.4f);
        line.setStrokeWidth(hair());
        c.drawLine(x - k * 0.92f, y - k * 0.52f, x + k * 0.48f, y - k * 0.54f, line);
        c.drawLine(x - k * 0.16f, y - k * 0.86f, x - k * 0.16f, y - k * 0.20f, line);
        for (int i = -1; i <= 1; i += 2) {
            p.setColor(ink[GROUND]);
            c.drawCircle(x + i * k * 0.62f, y - k * 0.17f, k * 0.17f, p);
            box.set(x + i * k * 0.62f - k * 0.17f, y - k * 0.34f, x + i * k * 0.62f + k * 0.17f, y);
            c.drawOval(box, line);
            c.drawPoint(x + i * k * 0.62f, y - k * 0.17f, line);
        }
    }

    @Override Bitmap cloud(int kind, int[] k) {
        Bitmap b = sheet(kind);
        Canvas c = new Canvas(b);
        float cw = b.getWidth(), ch = b.getHeight(), t = Math.max(1, hair() * 1.3f * Math.max(0.5f, detail));
        Path q = puff(kind, cw, ch);
        p.setColor(k[GROUND]);
        c.drawPath(q, p);
        Path low = new Path();
        low.addRect(0, ch * 0.62f, cw, ch, Path.Direction.CW);
        low.op(q, Path.Op.INTERSECT);
        hatch(c, low, 0, ch * 0.62f, cw, ch, ch * 0.085f, k[CLOUD2]);
        trace(c, q, k[CLOUD], t);
        return b;
    }

    @Override void rain(Canvas c, float t) {
        int n = Math.round((30 + 60 * fall(code)) * Math.min(2.2f, w / s));
        float g = small ? h : road;
        line.setStrokeWidth(hair());
        for (int i = 0; i < n; i++) {
            float z = hash(i, 11), a = hash(i, 12) + t * (0.8f + 0.5f * z), y = frac(a) * g, x = hash(i + (int) Math.floor(a) * 13, 13) * (w + s * 0.2f) - y * 0.2f, l = s * (0.030f + 0.030f * z);
            line.setColor(alpha(i % 5 == 0 ? accent : ink[INK], (0.35f + 0.45f * z) * past(y)));
            c.drawLine(x, y, x - l * 0.2f, y + l, line);
        }
    }

    @Override void snow(Canvas c, float t) {
        int n = Math.round((26 + 44 * fall(code)) * Math.min(2.2f, w / s));
        line.setStrokeWidth(hair() * 0.9f);
        for (int i = 0; i < n; i++) {
            float z = hash(i, 18), y = frac(hash(i, 19) + t * (0.04f + 0.05f * z)) * h * ground, x = hash(i, 20) * w, r = s * (0.006f + 0.007f * z);
            line.setColor(alpha(ink[INK], (0.45f + 0.5f * z) * past(y)));
            for (int j = 0; j < 3; j++) { double a = j * Math.PI / 3 + i; float dx = r * (float) Math.cos(a), dy = r * (float) Math.sin(a); c.drawLine(x - dx, y - dy, x + dx, y + dy, line); }
        }
    }

    @Override void mist(Canvas c, float t) {
        line.setStrokeWidth(hair());
        line.setPathEffect(new DashPathEffect(new float[] { s * 0.05f, s * 0.018f }, t * s * 0.01f));
        line.setColor(alpha(ink[INK], 0.45f));
        for (int j = 0; j < 9; j++) { float y = hz - s * 0.16f + s * 0.030f * j, x = w * 0.3f * hash(j, 39); c.drawLine(x, y, x + w * (0.45f + 0.3f * hash(j, 38)), y, line); }
        line.setPathEffect(null);
    }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        p.setColor(gone ? accent : alpha(ink[INK], 0.10f));
        c.drawRect(b, p);
        line.setColor(gone ? accent : ink[TREE]);
        line.setStrokeWidth(Math.max(1, Ui.u(1.2f)));
        c.drawRect(b, line);
    }
}
