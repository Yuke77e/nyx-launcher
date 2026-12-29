package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Path;

/** Digital 80: the landscape on a display that only knows bars: summits as columns that light up, a sun cut into stripes. */
final class VistaBars extends Vista {
    @Override int[][] keys() { return null; }
    @Override int shade() { return 0; }
    @Override float round() { return 0.3f; }

    @Override int[] inks() {
        float d = daylight(hour, rise, set), bad = code == 3 || foggy() || wet(code) || snowy(code) ? 0.35f : 0;
        int g = page ? pal.bg : pal.card, on = light ? pal.text : mix(lit(0xFF3DF5C4), pal.text2, bad), hot = light ? pal.text : mix(pal.second, pal.text2, bad * 0.6f);
        int[] c = new int[14];
        java.util.Arrays.fill(c, g);
        c[TOP] = mix(g, light ? 0xFFFFFFFF : on, light ? 0.16f * d : 0.015f + 0.05f * d);
        c[MID] = mix(g, light ? 0xFFFFFFFF : on, light ? 0.06f * d : 0.03f + 0.07f * d);
        c[INK] = pal.text;
        c[DISC] = hot;
        c[LIT] = on;
        c[HILL] = mix(g, on, light ? 0.42f : 0.50f);
        c[TREE] = mix(g, on, light ? 0.20f : 0.20f);
        c[WATER] = hot;
        c[CLOUD] = mix(g, light ? on : pal.text, light ? 0.62f : 0.60f); c[CLOUD2] = mix(g, on, 0.32f);
        return c;
    }

    @Override void back(Canvas c) {
        c.drawColor(ink[GROUND]);
        p.setColor(0xFFFFFFFF);
        p.setShader(down(0, hz, ink[TOP], ink[MID]));
        c.drawRect(0, 0, w, hz, p);
        p.setShader(null);
        if (day < 0.6f && cover < 0.95f) for (int i = 0; i < shape.stars.length; i += 6) {
            float x = shape.stars[i], y = shape.stars[i + 1], r = s * (0.0022f + 0.003f * shape.stars[i + 2]);
            p.setColor(alpha(ink[LIT], 0.75f * shape.stars[i + 2] * (1 - day / 0.6f) * past(y)));
            c.drawRect(x - r * 1.8f, y - r * 0.6f, x + r * 1.8f, y + r * 0.6f, p);
        }
        if (seen <= 0) return;
        float r = discR * (sun ? 1.35f : 1.05f), a = Math.min(1, 0.3f + seen);
        if (!light) glow(c, discX, discY, r * 3, ink[DISC], 0.22f * seen);
        c.save();
        Path q = new Path();
        q.addCircle(discX, discY, r, Path.Direction.CW);
        c.clipPath(q);
        p.setColor(alpha(ink[DISC], a));
        // stripes, thinner towards the foot; the moon has them only on one side
        int n = 9;
        for (int i = 0; i < n; i++) { float y0 = discY - r + 2 * r * i / n; c.drawRect(sun ? discX - r : discX - r * 0.15f, y0, discX + r, y0 + 2 * r / n * (0.90f - 0.055f * i), p); }
        c.restore();
    }

    private float step, wide, cell;
    private float[] far, near;

    @Override void front(Canvas c) {
        float end = h * ground, peak = w * 0.36f, tall = s * summit() * 1.05f, foot = hz + s * (small ? 0.03f : 0.02f);
        step = Math.max(4, s * 0.026f); wide = step * 0.72f; cell = Math.max(3, s * 0.0135f);
        int n = (int) (w / step) + 2;
        far = new float[n]; near = new float[n];
        for (int i = 0; i < n; i++) {
            float x = (i + 0.5f) * step;
            far[i] = Math.round(tall * massif((x - peak) / s / 1.1f) / cell);
            near[i] = Math.round(s * (0.030f + 0.060f * ridge(x / s * 4.2f, 9, 0.2f)) / cell);
        }
        p.setColor(ink[GROUND]);
        for (int i = 0; i < n; i++) c.drawRect(i * step, foot - Math.max(far[i], near[i]) * cell, (i + 1) * step + 1, h + 1, p);
        for (int i = 0; i < n; i++) for (int j = 0; j < Math.max(far[i], near[i]); j++) {
            boolean front = j < near[i];
            float y = foot - (j + 1) * cell;
            p.setColor(front ? ink[LIT] : j >= far[i] - 1 ? mix(ink[HILL], ink[LIT], snowy(code) ? 1 : 0.55f) : mix(ink[TREE], ink[HILL], j / Math.max(1, far[i])));
            c.drawRect(i * step, y, i * step + wide, y + cell * 0.70f, p);
        }
        // the ground: bars that lie down, wider apart as they come near
        float y = foot + cell * 0.6f, gap = cell * 1.1f;
        for (int j = 0; y < end + s * 0.02f && y < h; j++) {
            p.setColor(mix(ink[HILL], ink[GROUND], Math.min(1, (y - foot) / Math.max(1, (small ? h : end) - foot)) * (small ? 0.6f : 1)));
            c.drawRect(0, y, w, y + Math.max(1, gap * 0.16f), p);
            y += gap;
            gap *= 1.28f;
        }
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.05f, end, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.05f, w, h + 1, p);
        p.setShader(null);
    }

    /** A light runs over the near columns, as on a level meter. */
    @Override void land(Canvas c, float t) {
        if (near == null) return;
        float foot = hz + s * (small ? 0.03f : 0.02f), at = frac(t * 0.09f) * (near.length + 14) - 7;
        for (int i = 0; i < near.length; i++) {
            float a = 1 - Math.abs(i - at) / 6;
            if (a <= 0) continue;
            p.setColor(alpha(ink[WATER], a));
            for (int j = 0; j < near[i]; j++) { float y = foot - (j + 1) * cell; c.drawRect(i * step, y, i * step + wide, y + cell * 0.70f, p); }
        }
    }

    @Override Bitmap cloud(int kind, int[] k) {
        Bitmap b = sheet(kind);
        Canvas c = new Canvas(b);
        float cw = b.getWidth(), ch = b.getHeight();
        int rows = 7;
        Path q = puff(kind, cw, ch);
        p.setColor(k[GROUND]);
        c.drawPath(q, p);
        c.clipPath(q);
        for (int i = 0; i < rows; i++) { p.setColor(mix(k[CLOUD2], k[CLOUD], i / (rows - 1f))); c.drawRect(0, ch * i / rows, cw, ch * (i + 0.62f) / rows, p); }
        return b;
    }

    @Override void rain(Canvas c, float t) {
        int n = Math.round((30 + 60 * fall(code)) * Math.min(2.2f, w / s));
        float g = h * ground, col = s * 0.026f, thick = Math.max(1.5f, s * 0.0045f);
        for (int i = 0; i < n; i++) {
            float z = hash(i, 11), a = hash(i, 12) + t * (0.8f + 0.5f * z), l = s * (0.018f + 0.022f * z), y = (float) Math.floor(frac(a) * g / cell) * cell, x = (float) Math.floor(hash(i + (int) Math.floor(a) * 13, 13) * w / col) * col;
            p.setColor(alpha(i % 6 == 0 ? ink[WATER] : ink[LIT], (0.40f + 0.5f * z) * past(y)));
            c.drawRect(x, y, x + thick, y + l, p);
        }
    }

    @Override void snow(Canvas c, float t) {
        int n = Math.round((36 + 60 * fall(code)) * Math.min(2.2f, w / s));
        for (int i = 0; i < n; i++) {
            float z = hash(i, 18), y = frac(hash(i, 19) + t * (0.04f + 0.05f * z)) * h * ground, x = hash(i, 20) * w, r = s * (0.003f + 0.0035f * z);
            p.setColor(alpha(ink[INK], (0.45f + 0.5f * z) * past(y)));
            c.drawRect(x - r * 1.6f, y - r * 0.6f, x + r * 1.6f, y + r * 0.6f, p);
        }
    }

    @Override void mist(Canvas c, float t) {
        for (int j = 0; j < 9; j++) {
            float y = hz - s * 0.15f + s * 0.028f * j, l = s * (0.10f + 0.08f * hash(j, 38)), gap = l * 0.35f, x = -frac(t * 0.02f * (1 + hash(j, 39)) + hash(j, 40)) * (l + gap);
            p.setColor(alpha(ink[CLOUD], 0.7f));
            for (; x < w; x += l + gap) c.drawRect(x, y, x + l, y + Math.max(1, s * 0.010f), p);
        }
    }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float q = Math.max(2, Ui.u(5));
        for (float y = b.bottom; y > b.top; y -= q) { p.setColor(gone ? accent : alpha(ink[INK], 0.24f)); c.drawRect(b.left, Math.max(b.top, y - q * 0.66f), b.right, y, p); }
    }
}
