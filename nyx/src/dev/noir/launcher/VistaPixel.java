package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Path;

/** Arcade: a road running to a striped sun, on a screen that has few dots and few colours. */
final class VistaPixel extends VistaWay {
    private static final int[][] DARK = {
        { 0xFF0E0A2C, 0xFF231450, 0xFF53298A, 0xFFFFF0C8, 0xFF2E1D66, 0xFF1E1448, 0xFF160F38, 0xFF241A4A },
        { 0xFF2A1458, 0xFF84287A, 0xFFFF7A5C, 0xFFFFD23E, 0xFF5A2676, 0xFF3A1C5C, 0xFF241446, 0xFF352458 },
        { 0xFF1C4CB4, 0xFF3C8CE0, 0xFF9CE0F0, 0xFFFFF0A0, 0xFF4468C0, 0xFF2A7A70, 0xFF1C5A4A, 0xFF4A4A6C },
        { 0xFF262446, 0xFF46446E, 0xFF807EA4, 0xFFE6E2F2, 0xFF4C4A78, 0xFF383660, 0xFF26244A, 0xFF383858 } };
    private static final int[][] LIGHT = {
        { 0xFFA79EDA, 0xFFC4B4E6, 0xFFECD6F0, 0xFFFFFFFF, 0xFF9486CC, 0xFFA698D2, 0xFFC4BAE2, 0xFFB2A8CE },
        { 0xFFC2A8E4, 0xFFFFB4C4, 0xFFFFDEA8, 0xFFFF7A5A, 0xFFC890C8, 0xFFC8A0CC, 0xFFD8C0DC, 0xFFBEAECC },
        { 0xFF7CC0F6, 0xFFACDEFA, 0xFFE8F8F4, 0xFFFFC22E, 0xFF92AEE8, 0xFF8ED0B0, 0xFFB4E2B8, 0xFFB0AED0 },
        { 0xFFB6B2D2, 0xFFCCC8E0, 0xFFE8E4F0, 0xFFFFFFFF, 0xFF9E9AC2, 0xFFAEAACC, 0xFFC8C4DE, 0xFFACA8C6 } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }
    @Override int shade() { return 0; }
    @Override float round() { return 0; }
    @Override float middle(float a) { return w * 0.50f; }
    @Override float half(float a) { return Math.max(w, s * 1.2f) * (0.010f + 0.46f * a); }

    @Override float discY(float q) { return super.discY(q) + (small ? s * 0.035f : 0); }

    /** side of one of its dots on the screen */
    private float dot() { return Math.max(3, Math.round(s * (small ? 0.0115f : 0.0085f))); }
    private float at(float v) { float q = dot(); return Math.round(v / q) * q; }

    @Override void paint() {
        // painted that small, without softening anything, then shown large
        float was = detail;
        detail = 1 / dot();
        p.setAntiAlias(false);
        line.setAntiAlias(false);
        pic.setFilterBitmap(false);
        super.paint();
        detail = was;
    }

    @Override void back(Canvas c) {
        // bands, and between two of them a row of dots of both
        float q = dot();
        int n = 9, rows = Math.max(1, Math.round((hz + q) / q));
        for (int j = 0; j <= rows; j++) {
            float a = j / (float) rows * (n - 1), f = frac(a);
            int one = band((int) a / (float) (n - 1)), two = band(Math.min(n - 1, (int) a + 1) / (float) (n - 1));
            p.setColor(one);
            c.drawRect(0, j * q, w, (j + 1) * q, p);
            if (f < 0.55f) continue;
            p.setColor(two);
            for (float x = f > 0.80f ? 0 : j % 2 * q; x < w; x += 2 * q) c.drawRect(x, j * q, x + q, (j + 1) * q, p);
            if (f > 0.80f && j % 2 == 0) for (float x = q; x < w; x += 4 * q) c.drawRect(x, j * q, x + q, (j + 1) * q, p);
        }
        if (day < 0.6f && cover < 0.95f) for (int i = 0; i < shape.stars.length; i += 6) {
            float x = at(shape.stars[i]), y = at(shape.stars[i + 1]);
            p.setColor(alpha(tone(i % 18 == 0 ? 0xFFFFD23E : 0xFFFFFFFF), (0.35f + 0.6f * shape.stars[i + 2]) * (1 - day / 0.6f) * past(y)));
            c.drawRect(x, y, x + q, y + q, p);
        }
        if (seen <= 0) return;
        float r = discR * (sun ? small ? 1.20f : 1.55f : 1.05f);
        p.setColor(alpha(ink[DISC], Math.min(1, seen * 1.2f)));
        for (float y = at(discY - r); y < discY + r; y += q) {
            float d = (y + q / 2 - discY) / r, x = r * (float) Math.sqrt(Math.max(0, 1 - d * d));
            // stripes cut out of its lower half
            if (sun && d > -0.05f && Math.round((y - discY) / q) % 4 >= 4 - Math.min(2, 1 + (int) (d * 2))) continue;
            float from = sun ? discX - x : discX - x + Math.max(0, x * 1.1f - r * 0.35f * Math.abs(d));
            if (from < discX + x) c.drawRect(at(from), y, at(discX + x), y + q, p);
        }
    }

    private int band(float a) { return a < 0.55f ? mix(ink[TOP], ink[MID], a / 0.55f) : mix(ink[MID], ink[LOW], (a - 0.55f) / 0.45f); }

    @Override void front(Canvas c) {
        float end = h * ground, q = dot(), low = small ? h : end;
        foot = low + q;
        fill(c, massif(w * 0.24f, hz + q, s * summit() * 0.62f, 1.2f, h), down(0, h, ink[LIT], ink[LIT]));
        // its lit sides and its snow
        c.save();
        c.clipPath(massif(w * 0.24f, hz + q, s * summit() * 0.62f, 1.2f, h));
        p.setColor(mix(ink[LIT], ink[LOW], 0.28f));
        for (float y = at(hz - s * 0.24f); y < hz; y += q) for (float x = (Math.round(y / q) % 2) * q; x < w; x += 2 * q) if (hash((int) (x / q / 7) + (int) (y / q / 5) * 31, 81) > 0.55f) c.drawRect(x, y, x + q, y + q, p);
        p.setColor(mix(ink[LIT], 0xFFFFFFFF, light ? 0.75f : 0.62f));
        float cap = hz - s * summit() * 0.62f;
        for (float x = 0; x < w; x += q) c.drawRect(x, 0, x + q, cap + q * (3 + (int) (hash((int) (x / q), 82) * 3)), p);
        c.restore();
        fill(c, skyline(3, hz + q, s * 0.06f, 5, 0.3f, h), down(0, h, ink[HILL], ink[HILL]));
        p.setColor(ink[TREE]);
        c.drawRect(0, at(hz), w, h + q, p);
        if (small) return;
        p.setColor(ink[GROUND]);
        c.drawRect(0, end, w, h + q, p);
        for (int j = 0; j < 4; j++) for (float x = j % 2 * q; x < w; x += 2 * q) if (j > 1 || (int) (x / q) % 4 == j) c.drawRect(x, end - (4 - j) * q, x + q, end - (3 - j) * q, p);
    }

    /** Line after line, as those machines did: grass, kerb, road, dashes, all running towards us. */
    @Override void land(Canvas c, float t) {
        float q = dot(), top = at(hz) + q, end = small ? h : at(h * ground) - 4 * q, run = t * 3.2f;
        boolean soft = p.isAntiAlias();
        p.setAntiAlias(false);
        int red = tone(light ? 0xFFF0567E : 0xFFFF4F8B), white = tone(0xFFFFF6E6), road = ink[WATER], grass = mix(ink[TREE], ink[HILL], 0.55f);
        float bend = (float) Math.sin(t * 0.22f) * w * 0.16f;
        for (float y = top; y < end; y += q) {
            float a = (y + q / 2 - hz) / Math.max(1, (small ? h : h * ground) - hz), z = 1 / Math.max(0.03f, a) * 1.1f + run, m = at(w * 0.52f + bend * (1 - a) * (1 - a)), x = half(a);
            boolean odd = frac(z * 0.5f) < 0.5f;
            p.setColor(odd ? grass : ink[TREE]);
            c.drawRect(0, y, w, y + q, p);
            p.setColor(odd ? red : white);
            c.drawRect(at(m - x * 1.12f), y, at(m + x * 1.12f), y + q, p);
            p.setColor(odd ? road : mix(road, 0xFFFFFFFF, light ? 0.12f : 0.05f));
            c.drawRect(at(m - x), y, at(m + x), y + q, p);
            if (frac(z * 0.5f + 0.1f) < 0.5f && a > 0.05f) { p.setColor(white); float d = Math.max(q / 2, at(x * 0.05f) / 2 + q / 2); c.drawRect(m - d, y, m + d, y + q, p); }
        }
        // palms on both sides
        for (int i = 0; i < 6; i++) {
            float a = 1 / Math.max(0.05f, 1.1f / 0.05f - 0) , f = frac(run * 0.055f + i / 6f), z = 0.045f / Math.max(0.045f, 1 - f * 0.965f);
            a = z;
            if (a > 0.95f || a < 0.05f) continue;
            float y = at(hz + a * ((small ? h : h * ground) - hz)), x = at(w * 0.52f + bend * (1 - a) * (1 - a) + (i % 2 == 0 ? -1 : 1) * half(a) * 1.42f), hi = at(s * (0.03f + 0.32f * a));
            if (y >= end) continue;
            palm(c, x, y, Math.max(2 * q, hi), i % 2 == 0 ? 1 : -1);
        }
        car(c, at(w * (small ? 0.52f : 0.52f) + (float) Math.sin(t * 0.7f) * w * 0.05f), small ? at(h - s * 0.05f) : at(end - q * 2), q);
        p.setAntiAlias(soft);
    }

    private void palm(Canvas c, float x, float y, float hi, int way) {
        float q = dot(), wide = Math.max(q, at(hi * 0.07f));
        p.setColor(mix(ink[HILL], 0xFF000000, light ? 0.30f : 0.35f));
        for (float j = 0; j < hi; j += q) c.drawRect(at(x + way * hi * 0.12f * (j / hi) * (j / hi)), y - j - q, at(x + way * hi * 0.12f * (j / hi) * (j / hi)) + wide, y - j, p);
        float tx = at(x + way * hi * 0.12f), ty = y - hi, r = hi * 0.34f;
        p.setColor(tone(light ? 0xFF3E9C74 : mix(0xFF1C6A5A, 0xFF35B07A, day)));
        for (int k = 0; k < 5; k++) for (float j = 0; j <= r; j += q) {
            float a = j / r, dx = (k - 2) * 0.5f * j * 1.1f, dy = (k == 2 ? -j * 0.5f : -r * 0.42f * (float) Math.sin(a * 2.6f) + a * a * r * 0.30f);
            c.drawRect(at(tx + dx), at(ty + dy), at(tx + dx) + Math.max(q, wide), at(ty + dy) + q, p);
        }
    }

    private static final String[] CAR = {
        ".....rrrrrrrrrr.....",
        "....rbbbbbbbbbbr....",
        "...rbbbbbbbbbbbbr...",
        "..rrrrrrrrrrrrrrrr..",
        ".rrrrrrrrrrrrrrrrrr.",
        ".ryyyrrrrwwrrrryyyr.",
        ".rrrrrrrrwwrrrrrrrr.",
        ".kddddddddddddddddk.",
        ".kkkk..........kkkk.",
        ".kkkk..........kkkk." };

    private void car(Canvas c, float x, float y, float q) {
        float k = q * (small ? 1 : 1), l = x - 10 * k, top = y - 10 * k;
        p.setColor(alpha(0xFF000000, 0.35f));
        c.drawRect(l, y - k, l + 20 * k, y + k, p);
        for (int j = 0; j < CAR.length; j++) for (int i = 0; i < 20; i++) {
            char o = CAR[j].charAt(i);
            if (o == '.') continue;
            p.setColor(tone(o == 'r' ? 0xFFF0325E : o == 'b' ? light ? 0xFF6FB4F0 : 0xFF3A6CC8 : o == 'y' ? 0xFFFFD23E : o == 'w' ? 0xFFFFF6E6 : o == 'd' ? 0xFF8A1A48 : 0xFF150C22));
            c.drawRect(l + i * k, top + j * k, l + (i + 1) * k, top + (j + 1) * k, p);
        }
    }

    @Override Bitmap cloud(int kind, int[] k) {
        int cw = Math.max(6, Math.round(s * WIDE[kind] * (cover >= 1 ? 1.5f : 1) / dot())), ch = Math.max(3, Math.round(cw * 0.42f));
        Bitmap b = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Path q = puff(kind, cw, ch);
        p.setColor(k[CLOUD] | 0xFF000000);
        c.drawPath(q, p);
        c.clipPath(q);
        p.setColor(mix(k[CLOUD], k[MID], 0.40f) | 0xFF000000);
        c.drawRect(0, ch * 0.66f, cw, ch, p);
        for (int x = kind % 2; x < cw; x += 2) c.drawRect(x, Math.round(ch * 0.66f) - 1, x + 1, Math.round(ch * 0.66f), p);
        return b;
    }

    @Override void rain(Canvas c, float t) {
        int n = Math.round((24 + 60 * fall(code)) * Math.min(2.2f, w / s));
        float q = dot(), g = h * ground;
        for (int i = 0; i < n; i++) {
            float z = hash(i, 11), a = hash(i, 12) + t * (1.0f + 0.6f * z), y = at(frac(a) * g), x = at(frac(hash(i, 13) + 0.05f * (float) Math.floor(a)) * w - y * 0.12f);
            p.setColor(alpha(tone(light ? 0xFF4A6CD8 : 0xFF9CD0FF), (0.45f + 0.5f * z) * past(y)));
            c.drawRect(x, y, x + Math.max(1, q * 0.7f), y + q * (z > 0.5f ? 3 : 2), p);
        }
    }

    @Override void snow(Canvas c, float t) {
        int n = Math.round((36 + 70 * fall(code)) * Math.min(2.2f, w / s));
        float q = dot();
        for (int i = 0; i < n; i++) {
            float z = hash(i, 18), y = at(frac(hash(i, 19) + t * (0.05f + 0.06f * z)) * h * ground), x = at(frac(hash(i, 20) + 0.012f * (float) Math.sin(t * 0.8f + i)) * w), k = z > 0.7f ? 2 * q : q;
            p.setColor(alpha(flake(), (0.55f + 0.45f * z) * past(y)));
            c.drawRect(x, y, x + k, y + k, p);
        }
    }

    @Override void mist(Canvas c, float t) {
        float q = dot();
        p.setColor(alpha(ink[CLOUD] | 0xFF000000, 0.75f));
        for (int j = 0; j < 8; j++) {
            float y = at(hz - s * 0.13f) + j * 3 * q, l = w * (0.35f + 0.35f * hash(j, 38)), x = at(w * (hash(j, 39) * 0.9f - 0.1f) + s * 0.08f * (float) Math.sin(t * 0.12f + j * 1.7f));
            for (float v = x; v < x + l; v += 2 * q) { c.drawRect(v, y, v + q, y + q, p); c.drawRect(v + q, y + q, v + 2 * q, y + 2 * q, p); }
        }
    }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float q = Math.max(2, Ui.u(5));
        for (float y = b.bottom; y > b.top; y -= q) { p.setColor(gone ? accent : alpha(ink[INK], 0.24f)); c.drawRect(b.left, Math.max(b.top, y - q * 0.8f), b.right, y, p); }
    }
}
