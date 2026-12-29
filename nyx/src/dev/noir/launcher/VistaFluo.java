package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Path;

/** Fluo: the little scene the car stereos of the nineties played on their display: an island, a swell, a dolphin that leaps. */
final class VistaFluo extends Vista {
    @Override int[][] keys() { return null; }
    @Override int shade() { return 0; }
    @Override float round() { return 0.2f; }

    @Override int[] inks() {
        float d = daylight(hour, rise, set), bad = code == 3 || foggy() || wet(code) || snowy(code) ? 0.35f : 0;
        int g = page ? pal.bg : pal.card, on = light ? lit(0xFF4300D6) : mix(lit(0xFF3CFFD0), pal.text2, bad), hot = lit(light ? 0xFF00836A : 0xFFA98BFF);
        int[] c = new int[14];
        java.util.Arrays.fill(c, g);
        c[TOP] = mix(g, light ? 0xFFFFFFFF : on, light ? 0.20f * d : 0.02f + 0.05f * d);
        c[MID] = mix(g, light ? 0xFFFFFFFF : on, light ? 0.08f * d : 0.04f + 0.08f * d);
        c[INK] = pal.text;
        c[DISC] = hot;
        c[LIT] = on;
        c[HILL] = mix(g, on, 0.55f);
        c[TREE] = mix(g, on, light ? 0.12f : 0.10f);
        c[WATER] = mix(g, on, light ? 0.10f : 0.09f);
        c[CLOUD] = mix(g, light ? on : pal.text, 0.62f); c[CLOUD2] = mix(g, on, 0.34f);
        return c;
    }

    @Override float discY(float q) { return super.discY(q) + (small ? s * 0.040f : 0); }

    /** from one dot to the next, and how much of it is lit */
    private float cell() { return Math.max(4, s * (small ? 0.0125f : 0.0098f)); }
    private static final float FULL = 0.80f;

    private void dot(Canvas c, int i, int j, float q) { c.drawRect(i * q, j * q, (i + FULL) * q, (j + FULL) * q, p); }

    @Override void back(Canvas c) {
        c.drawColor(ink[GROUND]);
        p.setColor(0xFFFFFFFF);
        p.setShader(down(0, hz, ink[TOP], ink[MID]));
        c.drawRect(0, 0, w, hz, p);
        p.setShader(null);
        float q = cell();
        // the dots that are out can be made out
        p.setColor(alpha(ink[LIT], light ? 0.050f : 0.045f));
        for (int j = 0; j * q < h * ground; j++) for (int i = 0; i * q < w; i++) dot(c, i, j, q);
        if (day < 0.6f && cover < 0.95f) for (int i = 0; i < shape.stars.length; i += 9) {
            p.setColor(alpha(ink[LIT], (0.35f + 0.6f * shape.stars[i + 2]) * (1 - day / 0.6f) * past(shape.stars[i + 1])));
            dot(c, (int) (shape.stars[i] / q), (int) (shape.stars[i + 1] / q), q);
        }
        if (seen <= 0) return;
        float r = discR * (sun ? small ? 1.12f : 1.35f : 1.05f);
        if (!light) glow(c, discX, discY, r * 3, ink[DISC], 0.20f * seen);
        p.setColor(alpha(ink[DISC], Math.min(1, 0.25f + seen)));
        for (int j = (int) ((discY - r) / q); j * q < discY + r; j++) for (int i = (int) ((discX - r) / q); i * q < discX + r; i++) {
            float x = (i + 0.5f) * q - discX, y = (j + 0.5f) * q - discY;
            if (x * x + y * y > r * r || !sun && (x + r * 0.55f) * (x + r * 0.55f) + (y + r * 0.2f) * (y + r * 0.2f) < r * r * 0.72f) continue;
            if (sun && y > 0 && Math.round(y / q) % 3 == 0) continue;
            dot(c, i, j, q);
        }
    }

    /** two palms on a hump of sand */
    private static final String[] ISLE = {
        "....xx..xx..........", "..xxxxxxxxxx........", ".xx..xxxx..xx.......", ".x..xx.x.x..x..xx...", "...xx..x..x..xxxxxx.", "...x...x....xx.xx.xx", ".......xx...x.xx.x.x", "........x......x....", "........x.....xx....", "........xx....x.....", "....xxxxxxxxxxxxxx..", "..xxxxxxxxxxxxxxxxxx" };

    private int isle, sea;

    @Override void front(Canvas c) {
        float q = cell(), end = h * ground;
        int n = (int) (w / q) + 1;
        sea = Math.round(hz / q);
        // far heights, their crest brighter
        for (int i = 0; i < n; i++) {
            int tall = Math.round((small ? 0.62f : 1) * s * (0.030f + 0.135f * massif(((i + 0.5f) * q - w * 0.76f) / s / 1.2f)) / q) - 2;
            for (int j = 0; j < tall; j++) {
                float y = (sea - 1 - j) * q;
                p.setColor(ink[GROUND]);
                c.drawRect(i * q, y, (i + 1) * q, y + q, p);
                p.setColor(j == tall - 1 ? ink[LIT] : (i + j) % 2 == 0 ? mix(ink[TREE], ink[HILL], 0.75f) : mix(ink[TREE], ink[HILL], 0.20f));
                if (j > tall - 4 || (i + j) % 2 == 0) dot(c, i, sea - 1 - j, q);
            }
        }
        isle = (int) (w * (small ? 0.06f : 0.08f) / q);
        p.setColor(ink[GROUND]);
        c.drawRect(0, sea * q, w, h + 1, p);
        if (ISLE.length * q < hz * 0.36f) for (int j = 0; j < ISLE.length; j++) for (int i = 0; i < ISLE[j].length(); i++) if (ISLE[j].charAt(i) == 'x') {
            float x = (isle + i) * q, y = (sea - ISLE.length + j) * q;
            p.setColor(ink[GROUND]); c.drawRect(x, y, x + q, y + q, p);
            p.setColor(ink[LIT]); dot(c, isle + i, sea - ISLE.length + j, q);
        }
        p.setColor(alpha(ink[LIT], light ? 0.050f : 0.045f));
        for (int j = sea; j * q < (small ? h : end); j++) for (int i = 0; i < n; i++) dot(c, i, j, q);
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.05f, end, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.05f, w, h + 1, p);
        p.setShader(null);
    }

    /** The dolphin, its outline when it goes level to the right, 1 for a length of 1. */
    private static boolean fish(float x, float y) {
        if (x < -0.56f || x > 0.56f) return false;
        float spine = -0.10f * (1 - 4 * x * x * 0.8f), thick = x > 0.36f ? 0.050f * (1 - (x - 0.36f) / 0.22f) + 0.022f : 0.135f * (float) Math.pow(Math.max(0, Math.min(1, (x + 0.50f) / 0.55f)), 0.8) * (x > 0.10f ? 1 - 0.55f * (x - 0.10f) / 0.26f : 1) + 0.012f;
        if (Math.abs(y - spine) < thick) return true;
        if (x > -0.12f && x < 0.10f && y < spine && y > spine - thick - 0.15f * (0.10f - x) / 0.22f && y > spine - 0.27f) return true;           // the fin
        if (x > 0.02f && x < 0.18f && y > spine && y < spine + thick + 0.12f * (0.18f - x) / 0.16f) return true;
        return x < -0.40f && Math.abs(y - spine) < 0.030f + (-0.40f - x) * 0.95f && Math.abs(y - spine) > (-0.48f - x) * 1.2f;                     // the tail
    }

    @Override void land(Canvas c, float t) {
        float q = cell(), end = small ? h : h * ground;
        int n = (int) (w / q) + 1, rows = (int) ((end - sea * q) / q);
        // the swell: crests that travel, wider apart as they come near
        for (int j = 0; j < rows; j++) {
            float z = j / (float) Math.max(1, rows), fade = small ? 1 : Math.min(1, (1 - z) * 3.2f);
            for (int i = 0; i < n; i++) {
                float v = (float) Math.sin(i * q / s * (26 - 15 * z) + j * 1.9f + t * (0.7f + 1.1f * z) * (j % 2 == 0 ? 1 : 0.7f)) + 0.6f * (float) Math.sin(i * q / s * 7.3f - t * 0.5f + j * 0.8f);
                if (v < 0.80f) continue;
                p.setColor(alpha(ink[LIT], Math.min(1, (v - 0.55f) * 0.95f) * fade * (0.55f + 0.45f * z)));
                dot(c, i, sea + j, q);
            }
        }
        if (seen > 0.5f) {
            // what the light leaves on the water
            p.setColor(alpha(ink[DISC], 0.75f * seen));
            for (int j = 0; j < Math.min(rows, 9); j++) { int half = (int) (1.5f + 2.2f * Math.abs((float) Math.sin(j * 1.7f + t * 1.3f))); if (j % 2 == 0) for (int i = -half; i <= half; i++) dot(c, (int) (discX / q) + i, sea + j, q); }
        }
        // out, over, in again
        float turn = frac(t / 7.5f), a = turn / 0.40f, mid = w * (small ? 0.55f : 0.50f), span = s * 0.34f, high = s * (small ? 0.18f : 0.17f), size = s * (small ? 0.150f : 0.130f), water = sea * q + (end - sea * q) * (small ? 0.40f : 0.34f);
        if (a < 1) {
            float x = mid + span * (a - 0.5f), y = water + s * 0.050f - high * 4 * a * (1 - a) * 1.12f, lean = (float) Math.atan2(-high * 4 * (1 - 2 * a) * 1.12f, span), cos = (float) Math.cos(lean), sin = (float) Math.sin(lean);
            int from = (int) ((x - size * 0.62f) / q), to = (int) ((x + size * 0.62f) / q), up = (int) ((y - size * 0.62f) / q), down = (int) ((y + size * 0.62f) / q);
            for (int j = up; j <= down; j++) for (int i = from; i <= to; i++) {
                float dx = ((i + 0.5f) * q - x) / size, dy = ((j + 0.5f) * q - y) / size, u = dx * cos + dy * sin, v = -dx * sin + dy * cos;
                if ((j + 0.5f) * q > water || !fish(u, v)) continue;
                p.setColor(ink[GROUND]); c.drawRect(i * q, j * q, (i + 1) * q, (j + 1) * q, p);
                p.setColor(v > -0.03f && u > -0.3f ? mix(ink[LIT], light ? 0xFFFFFFFF : 0xFFFFFFFF, light ? 0.35f : 0.55f) : ink[LIT]);
                dot(c, i, j, q);
            }
        }
        // drops where it left and where it went in
        for (int k = 0; k < 2; k++) {
            float b = turn - (k == 0 ? 0.03f : 0.37f);
            if (b < 0 || b > 0.14f) continue;
            b /= 0.14f;
            float x = mid + span * (k == 0 ? -0.40f : 0.40f);
            p.setColor(alpha(ink[LIT], 1 - b * b));
            for (int i = -4; i <= 4; i++) {
                float px = x + i * s * 0.013f * (0.6f + b), py = water - s * 0.075f * (1 - 0.14f * Math.abs(i)) * 4 * b * (1 - b) * (0.7f + 0.3f * hash(i + 9, 95));
                dot(c, (int) (px / q), (int) (py / q), q);
            }
        }
    }

    @Override Bitmap cloud(int kind, int[] k) {
        float q = cell();
        int nx = Math.max(6, Math.round(s * WIDE[kind] * (cover >= 1 ? 1.5f : 1) / q)), ny = Math.max(3, Math.round(nx * 0.42f)), z = Math.max(2, Math.round(q * Math.max(0.5f, detail)));
        Bitmap mask = Bitmap.createBitmap(nx, ny, Bitmap.Config.ARGB_8888), b = Bitmap.createBitmap(nx * z, ny * z, Bitmap.Config.ARGB_8888);
        Path f = puff(kind, nx, ny);
        p.setColor(0xFFFFFFFF);
        new Canvas(mask).drawPath(f, p);
        Canvas c = new Canvas(b);
        for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) {
            if (mask.getPixel(i, j) >>> 24 < 128) continue;
            p.setColor(k[GROUND]);
            c.drawRect(i * z, j * z, (i + 1) * z, (j + 1) * z, p);
            p.setColor(mix(k[CLOUD2], k[CLOUD], 1 - j / (float) ny));
            c.drawRect(i * z, j * z, (i + FULL) * z, (j + FULL) * z, p);
        }
        return b;
    }

    @Override void rain(Canvas c, float t) {
        int n = Math.round((26 + 60 * fall(code)) * Math.min(2.2f, w / s));
        float q = cell();
        for (int i = 0; i < n; i++) {
            float z = hash(i, 11), a = hash(i, 12) + t * (0.8f + 0.5f * z);
            int x = (int) (hash(i + (int) Math.floor(a) * 13, 13) * w / q), y = (int) (frac(a) * h * ground / q);
            for (int k = 0; k < 3; k++) { p.setColor(alpha(ink[LIT], (0.85f - 0.25f * (2 - k)) * past(y * q))); dot(c, x, y + k, q); }
        }
    }

    @Override void snow(Canvas c, float t) {
        int n = Math.round((36 + 60 * fall(code)) * Math.min(2.2f, w / s));
        float q = cell();
        for (int i = 0; i < n; i++) {
            float z = hash(i, 18), y = frac(hash(i, 19) + t * (0.04f + 0.05f * z)) * h * ground;
            p.setColor(alpha(ink[INK], (0.45f + 0.5f * z) * past(y)));
            dot(c, (int) (frac(hash(i, 20) + 0.012f * (float) Math.sin(t * 0.8f + i)) * w / q), (int) (y / q), q);
        }
    }

    @Override void mist(Canvas c, float t) {
        float q = cell();
        for (int j = 0; j < 8; j++) {
            int row = sea - 9 + 2 * j, l = (int) (w * (0.30f + 0.35f * hash(j, 38)) / q), x = (int) ((w * (hash(j, 39) * 0.9f - 0.1f) + s * 0.08f * (float) Math.sin(t * 0.12f + j * 1.7f)) / q);
            p.setColor(alpha(ink[CLOUD], 0.75f));
            for (int i = x; i < x + l; i++) dot(c, i, row, q);
        }
    }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float q = Math.max(2, Ui.u(4));
        for (float y = b.bottom; y > b.top; y -= q) { p.setColor(gone ? accent : alpha(ink[INK], 0.24f)); c.drawRect(b.left, Math.max(b.top, y - q * 0.72f), b.right, y, p); }
    }
}
