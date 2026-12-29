package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import java.util.Random;

/** Trame: the landscape printed in dots, large where it is bright. */
final class VistaDots extends Vista {
    @Override int[][] keys() { return null; }
    @Override boolean clear() { return !page; }
    @Override int shade() { return 0; }

    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap print;
    private float cell;

    VistaDots() { dot.setStrokeCap(Paint.Cap.ROUND); }

    @Override int[] inks() {
        int[] c = new int[14];
        java.util.Arrays.fill(c, pal.text2);
        c[INK] = pal.text;
        c[GROUND] = page ? pal.bg : pal.card;
        c[DISC] = accent;
        return c;
    }

    @Override void back(Canvas c) { }
    @Override void front(Canvas c) { }

    @Override void paint() {
        day = daylight(hour, rise, set);
        cover = cover(code);
        place();
        // the picture in greys, a few pixels for each dot
        cell = Math.max(Ui.scale * 6.4f, s / 74);
        int gw = Math.max(2, (int) Math.ceil(w / cell)), gh = Math.max(2, (int) Math.ceil(h / cell)), bw = gw * 3, bh = gh * 3;
        Bitmap grey = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        Canvas g = new Canvas(grey);
        g.scale(3 / cell, 3 / cell);
        picture(g);
        int[] px = new int[bw * bh];
        grey.getPixels(px, 0, bw, 0, 0, bw, bh);
        print = page(print);
        Canvas c = new Canvas(print);
        c.scale(detail, detail);
        if (page) c.drawColor(ink[GROUND]);
        float foot = h * ground;
        float[] v = new float[gw * gh];
        for (int i = 0; i < px.length; i++) v[i / bw / 3 * gw + i % bw / 3] += (px[i] & 255) / 2295f;
        for (int j = 0; j < gh; j++) for (int i = 0; i < gw; i++) {
            float x = (i + 0.5f) * cell, y = (j + 0.5f) * cell, q = y > foot && !small ? 0 : v[j * gw + i];
            float r = cell * (0.07f + 0.40f * q);
            dot.setColor(alpha(ink[INK], 0.22f + 0.74f * Math.min(1, q * 1.3f)));
            c.drawCircle(x, y, r, dot);
        }
        disc(c);
        back = print;
    }

    private static int grey(float v) { int g = Math.max(0, Math.min(255, Math.round(255 * v))); return 0xFF000000 | g << 16 | g << 8 | g; }

    /** The landscape in greys, for dots: bright faces, dark sides, nothing where the words are. */
    private void picture(Canvas c) {
        float lit = (0.58f + 0.42f * day) * (wet(code) ? 0.80f : foggy() ? 0.62f : 1), end = h * ground;
        c.drawColor(0xFF000000);
        p.setColor(0xFFFFFFFF);
        p.setShader(down(hz * 0.45f, hz, 0xFF000000, grey(0.26f * day * lit)));
        c.drawRect(0, 0, w, hz, p);
        p.setShader(null);
        if (day < 0.6f && cover < 0.95f) for (int i = 0; i < shape.stars.length; i += 6) {
            p.setColor(grey(0.75f * shape.stars[i + 2] * (1 - day / 0.6f) * past(shape.stars[i + 1])));
            float x = (float) Math.floor(shape.stars[i] / cell) * cell, y = (float) Math.floor(shape.stars[i + 1] / cell) * cell;
            c.drawRect(x, y, x + cell, y + cell, p);
        }
        fill(c, shape.mountain, down(hz - s * 0.30f, hz, grey(lit * (snowy(code) ? 1 : 0.95f)), grey(lit * 0.30f)));
        c.save();
        c.clipPath(shape.mountain);
        for (Path f : shape.facets) fill(c, f, down(hz - s * 0.30f, hz, grey(0.20f * lit), grey(0.10f)));
        c.restore();
        fill(c, shape.hills, down(hz - s * 0.09f, hz, grey(0.62f * lit), grey(0.16f)));
        p.setColor(0xFF000000);
        c.drawRect(0, hz, w, h, p);
        // the far shore upside down in the lake, broken by its own light
        c.save();
        c.clipRect(0, hz, w, end);
        c.scale(1, -0.70f, 0, hz);
        fill(c, shape.mountain, down(hz - s * 0.30f, hz, grey(0.05f), grey(0.34f * lit)));
        c.restore();
        Random r = new Random(11);
        for (int i = 0; i < 26 * w / s; i++) {
            float y = hz + (end - hz) * r.nextFloat(), x = r.nextFloat() * w, l = s * (0.04f + 0.12f * r.nextFloat());
            p.setColor(r.nextInt(3) == 0 ? 0xFF000000 : grey(0.30f * lit));
            c.drawRect(x - l, y, x + l, y + cell, p);
        }
        fill(c, shape.bigTrees, down(hz - s * 0.24f, hz, grey(0.50f * lit), grey(0.12f)));
        if (small) return;
        // the cabin: a white front, a lit window
        float x = w - s * 0.375f, b = hz + s * 0.008f, l = s * 0.135f;
        p.setColor(grey(0.45f * lit));
        c.drawRect(x + s * 0.045f, b - s * 0.045f, x + l, b, p);
        p.setColor(0xFF000000);
        c.drawRect(x + s * 0.02f, b - s * 0.082f, x + l, b - s * 0.045f, p);
        p.setColor(grey(0.98f));
        c.drawRect(x, b - s * 0.062f, x + s * 0.045f, b, p);
    }

    private void disc(Canvas c) {
        if (seen <= 0) return;
        float r = discR * 1.15f;
        for (int j = (int) ((discY - r) / cell) - 1; j <= (discY + r) / cell + 1; j++) for (int i = (int) ((discX - r) / cell) - 1; i <= (discX + r) / cell + 1; i++) {
            float x = (i + 0.5f) * cell, y = (j + 0.5f) * cell, d = (float) Math.hypot(x - discX, y - discY) / r, m = (float) Math.hypot(x - discX - r * 0.55f, y - discY + r * 0.35f) / r;
            if (y > hz || d > 1.05f || !sun && m < 0.80f) continue;
            dot.setColor(alpha(accent, Math.min(1, seen * 1.3f)));
            c.drawCircle(x, y, cell * 0.46f, dot);
        }
    }

    private float at(float v) { return ((float) Math.floor(v / cell) + 0.5f) * cell; }

    private void put(Canvas c, float x, float y, float size, float a) {
        dot.setColor(alpha(ink[INK], a * (y < hz ? past(y) : 1)));
        c.drawCircle(at(x), at(y), cell * size, dot);
    }

    @Override void draw(Canvas c, float t) {
        if (back == null) return;
        box.set(0, 0, w, h);
        pic.setAlpha(255);
        c.drawBitmap(back, null, box, pic);
        float foot = h * ground;
        // clouds: rows of dots that step from one column to the next
        int n = code == 0 ? 0 : Math.round((1 + 6 * cover) * Math.max(1, w / s * 0.75f));
        for (int i = 0; i < n; i++) {
            int rows = small ? 2 : 3 + (int) (3 * hash(i, 1)), half = rows * 2 + (int) (3 * hash(i, 6));
            float x = frac(hash(i, 2) * 0.35f + i / (float) n + t * (0.0020f + 0.0016f * hash(i, 3))) * (w + half * cell * 3) - half * cell * 1.5f, y = hz * (small ? 0.60f + 0.12f * hash(i, 4) : 0.44f + 0.26f * hash(i, 4));
            for (int j = 0; j < rows; j++) {
                float bulge = (float) Math.sqrt(1 - Math.pow((rows - 1 - j) / (float) rows, 2)) * half * (j == rows - 1 ? 1 : 0.62f + 0.38f * hash(i * 5 + j, 5)), off = j == rows - 1 ? 0 : (hash(i * 5 + j, 7) - 0.5f) * 3;
                for (float q = -bulge; q <= bulge; q++) put(c, x + (q + off) * cell, y + j * cell, 0.20f + 0.20f * j / rows, 0.70f);
            }
        }
        boolean calm = !wet(code) && !snowy(code);
        if (calm && code != 3) {
            int rows = (int) ((foot - hz) / cell);
            for (int j = 1; j < rows; j++) for (int q = -2; q <= 2; q++) {
                float a = (float) Math.sin(t * (1.0f + 0.6f * hash(j, q + 9)) + j * 1.7f + q * 2.1f);
                if (a > 0.1f * Math.abs(q) + 0.1f && Math.abs(q) <= 1 + j / 5) put(c, discX + q * cell, hz + (j + 0.5f) * cell, 0.18f + 0.26f * a, 0.35f + 0.6f * a);
            }
        }
        if (foggy()) for (int j = 0; j < 7; j++) for (float x = 0; x < w; x += cell * 2) put(c, x + j % 2 * cell, hz - s * 0.10f + j * cell * 2, 0.16f + 0.10f * (float) Math.sin(x / s * 5 + t * 0.4f + j), 0.55f);
        if (wet(code)) {
            int m = Math.round((16 + 38 * fall(code)) * Math.min(2.4f, w / s));
            for (int i = 0; i < m; i++) {
                float a = hash(i, 12) + t * (0.7f + 0.5f * hash(i, 11)), y = frac(a) * foot, x = hash(i + (int) Math.floor(a) * 13, 13) * w;
                for (int q = 0; q < 4 && y - q * cell > 0; q++) put(c, x, y - q * cell, 0.40f - 0.09f * q, 0.95f - 0.22f * q);
            }
        }
        if (snowy(code)) {
            int m = Math.round((24 + 50 * fall(code)) * Math.min(2.4f, w / s));
            for (int i = 0; i < m; i++) put(c, frac(hash(i, 20) + 0.02f * (float) Math.sin(t * 0.6f + i)) * w, frac(hash(i, 19) + t * (0.05f + 0.06f * hash(i, 18))) * foot, 0.28f + 0.20f * hash(i, 18), 0.95f);
        }
        if (stormy(code)) {
            float at = t % 6.5f;
            if (t == 0 || at < 0.45f) {
                int turn = (int) (t / 6.5f);
                float x = w * (0.18f + 0.40f * hash(turn, 21));
                for (int j = 0; j * cell < hz * 0.95f; j++) { x += cell * (Math.round(hash(turn * 9 + j, 22) * 2.4f) - 1); put(c, x, j * cell, 0.48f, 1); put(c, x + cell, j * cell, 0.34f, 0.8f); }
            }
        }
    }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float d = b.width(), step = d * 1.22f;
        p.setColor(gone ? accent : alpha(ink[INK], 0.28f));
        for (float y = b.bottom - d / 2; y > b.top + d * 0.1f || y == b.bottom - d / 2; y -= step) c.drawCircle(b.centerX(), y, d * 0.46f, p);
    }
}
