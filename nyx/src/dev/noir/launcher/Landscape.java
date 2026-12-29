package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The weather as a landscape: a mountain, a lake and a cabin whose light follows the hour and whose sky follows the weather.
 * What only changes with the hour is painted once into pictures; what moves (clouds, water, rain, snow) is drawn over them.
 */
class Landscape {
    // ------------------------------------------------------------------ light

    static final int TOP = 0, MID = 1, LOW = 2, DISC = 3, LIT = 4, SHADE = 5, HILL = 6, TREE = 7, WATER = 8, DEEP = 9, GROUND = 10, INK = 11, CLOUD = 12, CLOUD2 = 13;

    private static final int[] NIGHT = { 0xFF0B1330, 0xFF16264D, 0xFF2B4270, 0xFFF3E9CF, 0xFF33497A, 0xFF1B2B52, 0xFF16244A, 0xFF0D1731, 0xFF1C3059, 0xFF0C1631, 0xFF0A1124, 0xFFFBF3DF, 0xFF3A4E7C, 0xFF1F2F57 };
    private static final int[] DAWN = { 0xFF7A3F63, 0xFFC9606A, 0xFFF5B489, 0xFFFFF0D2, 0xFFB96A78, 0xFF7E4467, 0xFF6B3A5D, 0xFF3A2345, 0xFFDA8379, 0xFF6A3A5C, 0xFF261B36, 0xFFFFF4E2, 0xFFF9C9A8, 0xFFC77A80 };
    private static final int[] MORNING = { 0xFF3E8F8C, 0xFF86BCA0, 0xFFF6D9A6, 0xFFFFF5DA, 0xFF9CB79B, 0xFF4F8480, 0xFF3F7672, 0xFF1F4B4C, 0xFF82B7A2, 0xFF2D6464, 0xFF15363A, 0xFFFFF8E8, 0xFFFFF0D6, 0xFFBFD3BC };
    private static final int[] NOON = { 0xFF1F6FB2, 0xFF4FA0D3, 0xFFB9E0EA, 0xFFFFF8E2, 0xFFA9CBDA, 0xFF4B86AB, 0xFF3A7896, 0xFF1C4C63, 0xFF63AECF, 0xFF1F5F86, 0xFF10313F, 0xFFFFFBF0, 0xFFFFFFFF, 0xFFC4DDE8 };
    private static final int[] SUNSET = { 0xFF7D2433, 0xFFC94A35, 0xFFFBB05A, 0xFFFFE9AE, 0xFFC4583E, 0xFF7B2C35, 0xFF6A2632, 0xFF35161F, 0xFFE08243, 0xFF6E2730, 0xFF23131A, 0xFFFFF0D0, 0xFFFFC785, 0xFFC25A48 };
    private static final int[] DUSK = { 0xFF1B2148, 0xFF4B3A6B, 0xFFC97B7C, 0xFFF9E6C6, 0xFF5D4C7C, 0xFF312E59, 0xFF2A284F, 0xFF171734, 0xFF6B527E, 0xFF1D1F43, 0xFF111329, 0xFFFDF1DC, 0xFFA77B92, 0xFF4C4271 };
    private static final int[] RAIN = { 0xFF25363D, 0xFF4B646A, 0xFF90A9A6, 0xFFDCE6DD, 0xFF6C8587, 0xFF40575C, 0xFF3A5257, 0xFF1D2F35, 0xFF6E898A, 0xFF2B4046, 0xFF121E23, 0xFFF1F4E9, 0xFF6F868A, 0xFF384C53 };
    private static final int[] SNOW = { 0xFF5D7488, 0xFF96AABA, 0xFFDCE5EA, 0xFFFFFFFF, 0xFFEFF4F7, 0xFF9DB1C0, 0xFFB9C8D3, 0xFF465D6E, 0xFFA5B9C6, 0xFF5B7487, 0xFF24333F, 0xFFFFFFFF, 0xFFE6EDF1, 0xFFA9BAC6 };
    private static final int[] GREY = { 0xFF4A6375, 0xFF8199A6, 0xFFC8D3D5, 0xFFF2F2EA, 0xFF93A8B1, 0xFF587280, 0xFF4C6774, 0xFF24404C, 0xFF8AA2AD, 0xFF3A5563, 0xFF172932, 0xFFFAFBF6, 0xFFD5DDDF, 0xFF8DA1AB };

    static int mix(int a, int b, float k) {
        k = Math.max(0, Math.min(1, k));
        int r = 0;
        for (int s = 0; s < 32; s += 8) r |= Math.round((a >>> s & 255) + ((b >>> s & 255) - (a >>> s & 255)) * k) << s;
        return r;
    }

    static int[] mix(int[] a, int[] b, float k) {
        int[] r = new int[a.length];
        for (int i = 0; i < r.length; i++) r[i] = mix(a[i], b[i], k);
        return r;
    }

    static int alpha(int c, float a) { return c & 0xFFFFFF | Math.max(0, Math.min(255, Math.round((c >>> 24) * a))) << 24; }

    int tone(int c) {
        if (!over.none) return over.picture(c);
        if (wash == null) return c;
        int g = Math.round((c >> 16 & 255) * 0.30f + (c >> 8 & 255) * 0.59f + (c & 255) * 0.11f);
        return c & 0xFF000000 | mix(c, mix(wash[0], wash[1], g / 255f), washed) & 0xFFFFFF;
    }

    /** 0 night to 1 day. */
    static float daylight(float hour, float rise, float set) {
        float up = (hour - (rise - 0.8f)) / 1.4f, down = ((set + 0.8f) - hour) / 1.4f;
        return Math.max(0, Math.min(1, Math.min(up, down)));
    }

    /** Colours for this hour (0 to 24), these sunrise and sunset hours and this WMO weather code. */
    static int[] colours(float hour, float rise, float set, int code) {
        float noon = (rise + set) / 2;
        float[] at = { rise - 1.3f, rise, Math.min(rise + 2.2f, noon - 0.6f), noon, Math.max(set - 2f, noon + 0.6f), set - 0.2f, set + 0.7f, set + 1.7f };
        int[][] of = { NIGHT, DAWN, MORNING, NOON, NOON, SUNSET, DUSK, NIGHT };
        int[] c = NIGHT.clone();      // the caller tints what it gets
        for (int i = 0; i < at.length - 1; i++)
            if (hour >= at[i] && hour < at[i + 1]) c = mix(of[i], of[i + 1], (hour - at[i]) / (at[i + 1] - at[i]));
        float d = daylight(hour, rise, set);
        int[] w = null;
        float k = 0;
        if (snowy(code)) { w = SNOW; k = 0.85f; }
        else if (wet(code)) { w = RAIN; k = 0.88f; }
        else if (code == 3) { w = GREY; k = 0.8f; }
        else if (code == 45 || code == 48) { w = GREY; k = 0.85f; }
        else if (code == 2) { w = GREY; k = 0.18f; }
        // bad weather at night: the same colours, sunk into the night's
        if (w != null) c = mix(c, d >= 1 ? w : mix(mix(NIGHT, w, 0.30f), w, d), k);
        c[INK] = c[INK] | 0xFF000000;
        return c;
    }

    static boolean snowy(int c) { return c >= 71 && c <= 77 || c == 85 || c == 86; }
    static boolean wet(int c) { return c >= 51 && c <= 67 || c >= 80 && c <= 82 || c >= 95; }
    static boolean stormy(int c) { return c >= 95; }

    /** how hard it falls, 0 to 1 */
    static float fall(int c) {
        switch (c) {
            case 51: case 56: case 61: case 71: case 77: return 0.3f;
            case 53: case 55: case 66: case 80: case 85: return 0.5f;
            case 57: case 63: case 73: case 81: return 0.7f;
            case 65: case 67: case 75: case 82: case 86: case 95: case 96: case 99: return 1;
            default: return 0;
        }
    }

    /** how many clouds, 0 to 1 */
    static float cover(int c) { return c < 0 ? 0.2f : c == 0 ? 0 : c == 1 ? 0.25f : c == 2 ? 0.6f : 1; }

    // ------------------------------------------------------------------ the scene

    int w, h, code = -1;
    float hour = -1, rise = 7, set = 19, ground = 0.74f, detail = 1;
    int[] ink = NOON;
    /** painted with this ink on this paper; null: in its own colours */
    int[] wash;
    private float washed;
    Tone over = Tone.NONE;
    void paint(Theme t) { wash = t.wash; washed = t.washed; over = t.tone; }
    Bitmap back, front;
    final Bitmap[] clouds = new Bitmap[3];
    boolean small;
    float hz, s, discX, discY, discR;
    /** whether it is the sun up there, how far on its way, and how well it is seen */
    boolean sun;
    float way, seen;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG), pic = new Paint(Paint.FILTER_BITMAP_FLAG);
    Shape shape;

    /** Outlines, worked out once for a size. */
    static final class Shape {
        int w, h;
        float ground;
        Path mountain, hills, shoreTrees, bigTrees, point, land;
        final List<Path> facets = new ArrayList<>();
        float[] stars;
    }

    Landscape() { line.setStyle(Paint.Style.STROKE); line.setStrokeCap(Paint.Cap.ROUND); }

    /** @param ground where the lake ends and the dark foreground begins, as a share of the height
     *  @param detail 1: painted at full size; less: quicker, while the hour is being changed */
    void set(int w, int h, float hour, float rise, float set, int code, float ground, float detail) { set(w, h, hour, rise, set, code, ground, detail, false); }

    /** @param soft the colours glide to the new ones over a few calls
     *  @return false while they still move */
    boolean set(int w, int h, float hour, float rise, float set, int code, float ground, float detail, boolean soft) {
        if (w <= 0 || h <= 0) return true;
        if (settled && w == this.w && h == this.h && hour == this.hour && rise == this.rise && set == this.set && code == this.code && ground == this.ground && detail == this.detail && back != null) return true;
        this.w = w; this.h = h; this.hour = hour; this.rise = rise; this.set = set; this.code = code; this.ground = ground; this.detail = detail;
        int[] to = inks();
        settled = !soft || back == null || near(ink, to);
        ink = settled ? to : mix(ink, to, 0.28f);
        // little room: the land keeps to the foot, the words get the sky
        small = ground > 0.95f;
        s = Math.min(h, w * 1.05f) * (small ? 0.72f : 1);
        hz = h * (small ? 0.80f : 0.52f);
        if (shape == null || shape.w != w || shape.h != h || shape.ground != ground) shape = shape();
        paint();
        return settled;
    }

    /** The colours for this hour and this weather. */
    int[] inks() {
        int[] to = colours(hour, rise, set, code);
        if (wash != null || !over.none) for (int i = 0; i < to.length; i++) to[i] = tone(to[i]);
        return to;
    }

    /** Nothing opaque behind it: it wants a card's ground. */
    boolean clear() { return false; }
    /** shadow under the words */
    int shade() { return 0x59000000; }
    /** corners of what is laid on it, as a share of the usual ones */
    float round() { return 1; }

    /** One hour of the day, in its place. */
    void bar(Canvas c, RectF b, boolean gone) {
        p.setColor(gone ? alpha(mix(ink[LOW], ink[INK], 0.15f), 0.92f) : alpha(mix(ink[WATER], ink[MID], 0.4f), 0.82f));
        c.drawRoundRect(b, b.width() * 0.3f, b.width() * 0.3f, p);
    }

    private boolean settled = true;

    private static boolean near(int[] a, int[] b) {
        for (int i = 0; i < a.length; i++) for (int s = 0; s < 24; s += 8) if (Math.abs((a[i] >> s & 255) - (b[i] >> s & 255)) > 5) return false;
        return true;
    }

    void free() { back = front = null; clouds[0] = clouds[1] = clouds[2] = null; }

    Bitmap page(Bitmap old) {
        int bw = Math.max(1, Math.round(w * detail)), bh = Math.max(1, Math.round(h * detail));
        if (old != null && old.getWidth() == bw && old.getHeight() == bh) { old.eraseColor(0); return old; }
        return Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
    }

    // ---- outlines

    float summit() { return 0.30f; }

    private Shape shape() {
        Shape o = new Shape();
        o.w = w; o.h = h; o.ground = ground;
        Random r = new Random(7);
        // the mountain: one summit, broken shoulders
        float peak = w * 0.36f, tall = s * summit(), step = s * 0.013f;
        int n = (int) Math.ceil(w / step) + 2;
        float[] y = new float[n], bump = rough(r, n, 5);
        for (int i = 0; i < n; i++) {
            float d = (i * step - peak) / s;
            float main = (float) Math.pow(Math.max(0, 1 - Math.abs(d) / (d < 0 ? 0.30f : 0.36f)), 1.25);
            float left = 0.42f * Math.max(0, 1 - Math.abs(d + 0.36f) / 0.30f), right = 0.50f * Math.max(0, 1 - Math.abs(d - 0.42f) / 0.34f);
            float far = 0.20f + 0.16f * (float) Math.sin(i * step / s * 4.1f + 1.3f);
            float top = Math.max(Math.max(main, far), Math.max(left, right));
            y[i] = hz - tall * Math.max(0.05f, top + bump[i] * (0.10f + 0.10f * top));
        }
        o.mountain = new Path();
        o.mountain.moveTo(-1, hz + 1);
        for (int i = 0; i < n; i++) o.mountain.lineTo(i * step, y[i]);
        o.mountain.lineTo(w + step, hz + 1);
        o.mountain.close();
        // the sides turned away from the light: from each local summit down to the right
        for (int i = 2; i < n - 3; i++) {
            if (y[i] > y[i - 1] || y[i] > y[i - 2] || y[i] >= y[i + 1] || hz - y[i] < tall * 0.16f) continue;
            float drop = hz - y[i];
            int e = i + 1;
            float reach = drop * 0.9f;
            while (e < n - 1 && (e - i) * step < reach && y[e] < hz) e++;
            Path f = new Path();
            f.moveTo(i * step, y[i]);
            for (int k = i + 1; k <= e; k++) f.lineTo(k * step, y[k]);
            f.lineTo(e * step - drop * 0.22f, hz);
            float fx = i * step + drop * 0.20f;
            f.lineTo(fx, hz);
            for (int k = 1; k <= 5; k++) {
                float q = 1 - k / 6f;
                f.lineTo(i * step + drop * (0.20f * q + (k % 2 == 0 ? 0.075f : -0.05f) * (float) Math.sin(q * 3.1f)), y[i] + drop * q);
            }
            f.close();
            o.facets.add(f);
            i += 3;
        }
        // rounded hills, then a row of small pines on the far shore
        o.hills = new Path();
        o.hills.moveTo(-1, hz + 1);
        for (float x = 0; x <= w + step; x += step) {
            float a = x / s;
            o.hills.lineTo(x, hz - s * (0.040f + 0.022f * (float) Math.sin(a * 5.2f + 0.6f) + 0.012f * (float) Math.sin(a * 13f) + 0.035f * smooth((x / w - 0.62f) / 0.3f)));
        }
        o.hills.lineTo(w + step, hz + 1);
        o.hills.close();
        o.shoreTrees = new Path();
        for (float x = -s * 0.01f; x < w; ) {
            float k = (float) Math.abs(Math.sin(x / s * 9f)) * 0.6f + r.nextFloat() * 0.6f;
            pine(o.shoreTrees, r, x, hz + s * 0.004f, s * (0.020f + 0.030f * k), 4);
            x += s * (0.012f + 0.016f * r.nextFloat());
        }
        // the tall pines on the right, behind and beside the cabin
        o.bigTrees = new Path();
        float from = w - s * 0.235f;
        for (int i = 0; i < 14; i++) {
            float q = i / 13f, x = from + (w + s * 0.02f - from) * q + s * 0.012f * (r.nextFloat() - 0.5f);
            pine(o.bigTrees, r, x, hz + s * (0.014f + 0.026f * q), s * (0.075f + 0.14f * q + 0.05f * r.nextFloat()), 7);
        }
        o.point = new Path();       // the tongue of land they and the cabin stand on
        o.point.moveTo(w - s * 0.50f, hz + s * 0.002f);
        o.point.quadTo(w - s * 0.36f, hz - s * 0.010f, w - s * 0.20f, hz - s * 0.004f);
        o.point.lineTo(w + 1, hz - s * 0.02f);
        o.point.lineTo(w + 1, hz + s * 0.044f);
        o.point.quadTo(w - s * 0.16f, hz + s * 0.030f, w - s * 0.36f, hz + s * 0.014f);
        o.point.close();
        // the near bank with its grass
        float g = h * ground;
        o.land = new Path();
        o.land.moveTo(-1, h + 1);
        o.land.lineTo(-1, bank(0, g));
        for (float x = 0; x <= w; x += step) o.land.lineTo(x, bank(x, g));
        o.land.lineTo(w + 1, bank(w, g));
        o.land.lineTo(w + 1, h + 1);
        o.land.close();
        for (float x = 0; x < w; x += s * 0.0065f) {
            float b = bank(x, g) + s * 0.004f, t = s * (0.012f + 0.026f * r.nextFloat() * (1.1f - 0.6f * x / w)), lean = s * 0.012f * (r.nextFloat() - 0.5f);
            o.land.moveTo(x - s * 0.0024f, b);
            o.land.quadTo(x, b - t * 0.6f, x + lean, b - t);
            o.land.quadTo(x + s * 0.002f, b - t * 0.5f, x + s * 0.0024f, b);
            o.land.close();
        }
        int count = Math.min(190, Math.round(w / s * 80));
        o.stars = new float[count * 3];
        for (int i = 0; i < count; i++) { o.stars[i * 3] = r.nextFloat() * w; o.stars[i * 3 + 1] = (float) Math.pow(r.nextFloat(), 1.3) * hz * 0.92f; o.stars[i * 3 + 2] = 0.25f + 0.75f * r.nextFloat() * r.nextFloat(); }
        return o;
    }

    private float bank(float x, float g) { return g + s * (0.018f * (float) Math.sin(x / s * 3.3f + 0.4f) + 0.010f * (float) Math.sin(x / s * 8.7f)) - s * 0.035f * smooth(1 - x / (0.30f * s)) ; }

    static float smooth(float k) { k = Math.max(0, Math.min(1, k)); return k * k * (3 - 2 * k); }

    /** Broken line between -1 and 1, the same at every start. */
    private static float[] rough(Random r, int n, int octaves) {
        float[] v = new float[n];
        float amp = 0.55f, len = 22;
        for (int o = 0; o < octaves; o++, amp *= 0.55f, len = Math.max(1, len / 2)) {
            float a = r.nextFloat() * 2 - 1, b = r.nextFloat() * 2 - 1;
            for (int i = 0; i < n; i++) {
                float q = i % (int) len / len;
                if (i > 0 && i % (int) len == 0) { a = b; b = r.nextFloat() * 2 - 1; }
                v[i] += amp * (a + (b - a) * q);
            }
        }
        return v;
    }

    private static void pine(Path o, Random r, float x, float base, float tall, int tiers) {
        float wide = tall * 0.20f;
        o.moveTo(x, base - tall);
        for (int i = 1; i <= tiers; i++) {
            float q = i / (float) tiers, y = base - tall * (1 - q * 0.94f), b = wide * (0.18f + 0.82f * q) * (0.85f + 0.3f * r.nextFloat());
            o.lineTo(x + b, y);
            if (i < tiers) o.lineTo(x + b * 0.42f, y - tall * 0.035f);
        }
        o.lineTo(x + tall * 0.018f, base - tall * 0.05f); o.lineTo(x + tall * 0.018f, base);
        o.lineTo(x - tall * 0.018f, base); o.lineTo(x - tall * 0.018f, base - tall * 0.05f);
        for (int i = tiers; i >= 1; i--) {
            float q = i / (float) tiers, y = base - tall * (1 - q * 0.94f), b = wide * (0.18f + 0.82f * q) * (0.85f + 0.3f * r.nextFloat());
            if (i < tiers) o.lineTo(x - b * 0.42f, y - tall * 0.035f);
            o.lineTo(x - b, y);
        }
        o.close();
    }

    // ---- pictures

    static LinearGradient down(float y0, float y1, int a, int b) { return new LinearGradient(0, y0, 0, y1, a, b, Shader.TileMode.CLAMP); }

    void fill(Canvas c, Path q, Shader sh) { p.setShader(sh); p.setColor(0xFFFFFFFF); c.drawPath(q, p); p.setShader(null); }

    /** Where the sun or the moon stands. */
    void place() {
        sun = hour > rise - 0.6f && hour < set + 0.6f;
        // sun and moon go from left to right
        float q = way = sun ? (hour - rise) / Math.max(1, set - rise) : ((hour < rise ? hour + 24 : hour) - set) / Math.max(1, 24 - set + rise);
        discX = discX(q);
        discY = discY(q);
        discR = s * (sun ? 0.062f : 0.046f);
        seen = code == 45 || code == 48 ? 0.35f : wet(code) || snowy(code) ? 0 : code == 3 ? 0.22f : 1;
    }

    float discX(float q) {
        boolean wide = w > h * 1.4f;      // words on the left, the temperature on the right: between them; else under them, right of the summit
        return w * (small ? (wide ? 0.49f : 0.68f) + 0.15f * q : wide ? 0.44f + 0.28f * q : 0.50f + 0.36f * q);
    }

    float discY(float q) {
        boolean wide = w > h * 1.4f;
        return hz - s * 0.030f - (float) Math.sin(Math.PI * Math.max(-0.04f, Math.min(1.04f, q))) * h * (small ? 0.12f : wide ? 0.32f : 0.17f);
    }

    void paint() { nature(); }

    final void nature() {
        int[] k = ink;
        float day = daylight(hour, rise, set), cover = cover(code);
        place();
        back = page(back);
        Canvas c = new Canvas(back);
        c.scale(detail, detail);
        p.setShader(new LinearGradient(0, 0, 0, hz, new int[] { k[TOP], k[MID], k[LOW] }, new float[] { 0, 0.52f, 1 }, Shader.TileMode.CLAMP));
        p.setColor(0xFFFFFFFF);
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        if (day < 0.6f && cover < 0.95f) {
            for (int i = 0; i < shape.stars.length; i += 3) {
                p.setColor(alpha(tone(0xFFFFF6E0), shape.stars[i + 2] * (1 - day / 0.6f) * (1 - cover * 0.6f)));
                c.drawCircle(shape.stars[i], shape.stars[i + 1], s * (0.0014f + 0.0024f * shape.stars[i + 2]), p);
            }
        }
        if (seen > 0) {
            float glow = discR * (sun ? 6.5f : 5f);
            p.setShader(new RadialGradient(discX, discY, glow, new int[] { alpha(k[DISC], 0.62f * seen * (sun ? 1 : 0.6f)), alpha(k[DISC], 0.20f * seen * (sun ? 1 : 0.6f)), alpha(k[DISC], 0) }, new float[] { 0.1f, 0.38f, 1 }, Shader.TileMode.CLAMP));
            p.setColor(0xFFFFFFFF);
            c.drawCircle(discX, discY, glow, p);
            p.setShader(null);
            p.setColor(alpha(k[DISC], Math.min(1, seen * 1.2f)));
            c.drawCircle(discX, discY, discR, p);
            if (!sun) {
                p.setColor(alpha(mix(k[DISC], k[MID], 0.45f), 0.40f * seen));
                c.drawCircle(discX - discR * 0.30f, discY - discR * 0.22f, discR * 0.30f, p);
                c.drawCircle(discX + discR * 0.34f, discY + discR * 0.10f, discR * 0.22f, p);
                c.drawCircle(discX - discR * 0.10f, discY + discR * 0.48f, discR * 0.17f, p);
            }
        }

        // the far side of the lake, kept apart to be mirrored in it
        Bitmap shore = Bitmap.createBitmap(Math.max(1, Math.round(w * detail)), Math.max(1, Math.round((hz + s * 0.05f) * detail)), Bitmap.Config.ARGB_8888);
        c = new Canvas(shore);
        c.scale(detail, detail);
        fill(c, shape.mountain, down(hz - s * 0.32f, hz, k[LIT], mix(k[LIT], k[LOW], 0.45f)));
        c.save();
        c.clipPath(shape.mountain);
        for (Path f : shape.facets) fill(c, f, down(hz - s * 0.30f, hz, k[SHADE], alpha(mix(k[SHADE], k[LOW], 0.35f), 0)));
        // mist at its foot
        p.setShader(down(hz - s * 0.13f, hz, alpha(k[LOW], 0), alpha(k[LOW], 0.55f)));
        p.setColor(0xFFFFFFFF);
        c.drawRect(0, hz - s * 0.13f, w, hz, p);
        p.setShader(null);
        c.restore();
        fill(c, shape.hills, down(hz - s * 0.10f, hz, k[HILL], mix(k[HILL], k[TREE], 0.45f)));
        fill(c, shape.shoreTrees, down(hz - s * 0.05f, hz, mix(k[HILL], k[TREE], 0.55f), k[TREE]));
        fill(c, shape.point, down(hz - s * 0.01f, hz + s * 0.04f, mix(k[HILL], k[TREE], 0.7f), k[TREE]));
        cabin(c, k, day);
        fill(c, shape.bigTrees, down(hz - s * 0.24f, hz + s * 0.04f, mix(k[TREE], k[HILL], 0.22f), k[TREE]));

        front = page(front);
        c = new Canvas(front);
        c.scale(detail, detail);
        p.setShader(new LinearGradient(0, hz, 0, h * ground, new int[] { mix(k[WATER], k[LOW], 0.35f), k[WATER], k[DEEP] }, new float[] { 0, 0.35f, 1 }, Shader.TileMode.CLAMP));
        p.setColor(0xFFFFFFFF);
        c.drawRect(0, hz, w, h, p);
        p.setShader(null);
        c.save();
        c.clipRect(0, hz, w, h);
        c.translate(0, hz * 2 + s * 0.003f);
        c.scale(1 / detail, -1 / detail);
        pic.setAlpha(wet(code) ? 70 : 118);
        c.drawBitmap(shore, 0, 0, pic);
        pic.setAlpha(255);
        c.restore();
        // light lying on the water
        Random r = new Random(11);
        int streaks = Math.round(46 * w / s);
        for (int i = 0; i < streaks; i++) {
            float z = r.nextFloat(), y = hz + (h * ground - hz) * (0.05f + 0.93f * z), x = r.nextFloat() * w, l = s * (0.03f + 0.11f * r.nextFloat()) * (0.5f + z);
            p.setColor(alpha(i % 3 == 0 ? k[DEEP] : mix(k[LOW], k[WATER], 0.3f), 0.10f + 0.16f * r.nextFloat()));
            float t = s * (0.0012f + 0.0030f * z);
            c.drawOval(new RectF(x - l, y - t, x + l, y + t), p);
        }
        // the shore stands over the water line
        pic.setAlpha(255);
        c.save();
        c.scale(1 / detail, 1 / detail);
        c.drawBitmap(shore, 0, 0, pic);
        c.restore();
        fill(c, shape.land, down(h * ground - s * 0.05f, h, mix(k[GROUND], k[TREE], 0.35f), k[GROUND]));

        for (int i = 0; i < 3; i++) clouds[i] = cloud(i, k);
    }

    void cabin(Canvas c, int[] k, float day) {
        float x = w - s * 0.375f, b = hz + s * 0.008f, l = s * 0.135f, wall = s * 0.042f, roof = s * 0.040f, gable = s * 0.052f;
        int face = mix(k[INK], k[LIT], 0.22f + 0.60f * (1 - day)), side = mix(face, k[SHADE], 0.42f), top = mix(k[SHADE], k[TREE], 0.55f);
        if (wet(code)) { face = mix(face, k[SHADE], 0.35f); side = mix(side, k[SHADE], 0.3f); }
        Path q = new Path();
        p.setColor(side);
        c.drawRect(x + gable, b - wall, x + l, b, p);
        q.moveTo(x, b); q.lineTo(x, b - wall); q.lineTo(x + gable / 2, b - wall - roof); q.lineTo(x + gable, b - wall); q.lineTo(x + gable, b); q.close();
        p.setColor(face);
        c.drawPath(q, p);
        q.reset();
        q.moveTo(x + gable / 2, b - wall - roof * 1.10f); q.lineTo(x + l - gable * 0.34f, b - wall - roof * 1.10f);
        q.lineTo(x + l + s * 0.006f, b - wall + s * 0.003f); q.lineTo(x + gable + s * 0.003f, b - wall + s * 0.003f); q.close();
        p.setColor(snowy(code) ? 0xFFF4F8FA : top);
        c.drawPath(q, p);
        line.setColor(snowy(code) ? 0xFFF4F8FA : top);
        line.setStrokeWidth(s * 0.006f);
        c.drawLine(x - s * 0.004f, b - wall + s * 0.003f, x + gable / 2, b - wall - roof, line);
        p.setColor(top);
        c.drawRect(x + l * 0.62f, b - wall - roof * 1.55f, x + l * 0.70f, b - wall - roof, p);
        // the lamps are lit when the day goes
        float lamp = Math.max(1 - day, wet(code) || code == 3 ? 0.6f : 0);
        int pane = mix(mix(k[SHADE], k[TREE], 0.4f), tone(0xFFFFD98A), lamp);
        if (lamp > 0.3f) {
            float gx = x + gable + (l - gable) / 2, gy = b - wall * 0.5f;
            p.setShader(new RadialGradient(gx, gy, l * 0.9f, alpha(tone(0xFFFFC060), 0.30f * lamp), alpha(tone(0xFFFFC060), 0), Shader.TileMode.CLAMP));
            c.drawCircle(gx, gy, l * 0.9f, p);
            p.setShader(null);
        }
        p.setColor(pane);
        float ww = s * 0.013f, wh = s * 0.017f, wy = b - wall * 0.78f;
        c.drawRect(x + gable / 2 - ww / 2, wy, x + gable / 2 + ww / 2, wy + wh, p);
        for (int i = 0; i < 3; i++) { float wx = x + gable + (l - gable) * (0.18f + 0.30f * i); c.drawRect(wx, wy, wx + ww, wy + wh, p); }
    }

    /** A soft flat-bottomed cloud. */
    Bitmap cloud(int kind, int[] k) {
        int cw = Math.max(2, Math.round(s * new float[] { 0.34f, 0.25f, 0.46f }[kind] * Math.max(0.5f, detail))), ch = Math.max(2, Math.round(cw * 0.36f));
        Bitmap b = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Random r = new Random(kind * 31 + 5);
        Path q = new Path();
        float base = ch * 0.86f;
        q.addRoundRect(new RectF(cw * 0.03f, base - ch * 0.20f, cw * 0.97f, base), ch * 0.10f, ch * 0.10f, Path.Direction.CW);
        int n = 5 + kind;
        for (int i = 0; i < n; i++) {
            float a = (i + 0.5f) / n, rad = ch * (0.16f + 0.24f * (float) Math.sin(Math.PI * a) * (0.75f + 0.5f * r.nextFloat()));
            q.addCircle(cw * (0.12f + 0.76f * a), base - rad * 0.95f, rad, Path.Direction.CW);
        }
        Paint o = new Paint(Paint.ANTI_ALIAS_FLAG);
        o.setShader(down(ch * 0.15f, base, k[CLOUD], alpha(k[CLOUD2], 0.75f)));
        c.drawPath(q, o);
        // fades at the bottom
        o.setShader(down(ch * 0.55f, base, 0xFF000000, 0x30000000));
        o.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        c.drawRect(0, 0, cw, ch, o);
        return b;
    }

    // ------------------------------------------------------------------ each frame

    final RectF box = new RectF();

    static float frac(float v) { return v - (float) Math.floor(v); }
    static float hash(int i, int k) { return frac((float) Math.sin(i * 12.9898 + k * 78.233) * 43758.547f); }

    /** @param t seconds, for what moves; 0 gives a still picture */
    void draw(Canvas c, float t) {
        if (back == null) return;
        box.set(0, 0, w, h);
        pic.setAlpha(255);
        c.drawBitmap(back, null, box, pic);
        clouds(c, t);
        boolean calm = !wet(code) && !snowy(code);
        if (calm && daylight(hour, rise, set) > 0.75f && code <= 2) birds(c, t);
        if (stormy(code)) bolt(c, t);
        box.set(0, 0, w, h);
        c.drawBitmap(front, null, box, pic);
        if (calm && code != 3) glitter(c, t);
        boat(c, t);
        if (code == 45 || code == 48) mist(c, t);
        if (wet(code)) rain(c, t);
        reeds(c, t);
        if (snowy(code)) snow(c, t);
    }

    void clouds(Canvas c, float t) {
        float cover = cover(code);
        int n = Math.round((1 + 7 * cover) * Math.max(1, w / s * 0.75f));
        if (code == 0) n = 0;
        for (int i = 0; i < n; i++) {
            Bitmap b = clouds[i % 3];
            float size = s * (0.26f + 0.24f * hash(i, 1)) * (cover >= 1 ? 1.5f : 1), hi = size * b.getHeight() / b.getWidth();
            float x = frac(hash(i, 2) * 0.35f + i / (float) n + t * (0.0016f + 0.0016f * hash(i, 3))) * (w + size * 2) - size;
            float y = hz * (cover >= 1 ? -0.10f + 0.72f * hash(i, 4) : 0.34f + 0.40f * hash(i, 4));
            pic.setAlpha(Math.round(255 * (cover >= 1 ? 0.62f : 0.55f + 0.35f * hash(i, 5))));
            box.set(x, y, x + size, y + hi);
            c.drawBitmap(b, null, box, pic);
        }
        pic.setAlpha(255);
    }

    /** The sun's or the moon's path on the lake. */
    void glitter(Canvas c, float t) {
        float top = hz + s * 0.012f, end = h * ground - s * 0.015f, a = code == 45 || code == 48 ? 0.35f : code == 2 ? 0.75f : 1;
        int n = 24;
        for (int i = 0; i < n; i++) {
            float q = i / (n - 1f), y = top + (end - top) * q, breath = 0.5f + 0.5f * (float) Math.sin(t * (1.1f + 0.5f * hash(i, 1)) + i * 1.9f);
            float l = s * (0.022f + 0.050f * q) * (0.55f + 0.55f * breath), x = discX + s * 0.012f * (float) Math.sin(i * 2.3f + t * 0.6f) * (0.4f + q), th = s * (0.0014f + 0.0022f * q);
            p.setColor(alpha(ink[DISC], a * (0.40f + 0.45f * breath)));
            box.set(x - l, y - th, x + l, y + th);
            c.drawRoundRect(box, th, th, p);
            if (i % 3 == 1) { box.set(x + l * 1.25f, y + th, x + l * 1.7f, y + th * 2); c.drawRoundRect(box, th, th, p); }
        }
    }

    void boat(Canvas c, float t) {
        float x = w * 0.42f + s * 0.004f * (float) Math.sin(t * 0.5f), y = hz + (h * ground - hz) * 0.40f + s * 0.0022f * (float) Math.sin(t * 1.3f), l = s * 0.042f, d = s * 0.011f;
        Path q = boat;
        q.reset();
        q.moveTo(x - l, y - d * 0.5f); q.quadTo(x, y + d * 0.1f, x + l, y - d * 0.6f); q.lineTo(x + l * 0.72f, y + d * 0.8f); q.lineTo(x - l * 0.75f, y + d * 0.8f); q.close();
        p.setColor(mix(ink[TREE], ink[GROUND], 0.4f));
        c.drawPath(q, p);
        line.setColor(alpha(ink[INK], 0.55f));
        line.setStrokeWidth(Math.max(1, s * 0.003f));
        c.drawLine(x - l * 0.92f, y - d * 0.45f, x + l * 0.92f, y - d * 0.5f, line);
        p.setColor(alpha(ink[DEEP], 0.35f));
        box.set(x - l * 0.8f, y + d * 0.8f, x + l * 0.8f, y + d * 1.6f);
        c.drawOval(box, p);
    }

    final Path boat = new Path(), wing = new Path();

    void birds(Canvas c, float t) {
        line.setColor(alpha(ink[SHADE], 0.85f));
        line.setStrokeWidth(Math.max(1, s * 0.0036f));
        for (int i = 0; i < 4; i++) {
            float x = frac(0.42f + i * 0.045f + t * 0.006f) * w * 1.1f - w * 0.05f, y = hz * (0.47f + 0.05f * hash(i, 7)) + s * 0.006f * (float) Math.sin(t * 0.7f + i), l = s * (0.013f + 0.005f * hash(i, 8));
            float up = l * (0.45f + 0.35f * (float) Math.sin(t * 5 + i * 1.7f));
            wing.reset();
            wing.moveTo(x - l, y - up); wing.quadTo(x - l * 0.4f, y - up * 0.9f, x, y); wing.quadTo(x + l * 0.4f, y - up * 0.9f, x + l, y - up);
            c.drawPath(wing, line);
        }
    }

    /** Cat-tails in the corner, moved by the wind. */
    void reeds(Canvas c, float t) {
        float g = h * ground;
        int n = 11;
        line.setColor(mix(ink[GROUND], ink[TREE], 0.25f));
        p.setColor(mix(ink[GROUND], ink[TREE], 0.25f));
        for (int i = 0; i < n; i++) {
            float x = s * (0.012f + 0.023f * i), b = bank(x, g) + s * 0.01f, tall = s * (0.075f + 0.10f * hash(i, 9)) * (1.1f - 0.05f * i);
            float gust = (wet(code) ? 2.2f : 1) * s * 0.006f * (float) Math.sin(t * (wet(code) ? 2.2f : 1.0f) + i * 0.7f) + s * 0.012f * (hash(i, 10) - 0.3f);
            line.setStrokeWidth(Math.max(1, s * 0.0040f));
            wing.reset();
            wing.moveTo(x, b); wing.quadTo(x, b - tall * 0.55f, x + gust, b - tall);
            c.drawPath(wing, line);
            if (i % 2 == 0) {
                box.set(x + gust - s * 0.0055f, b - tall - s * 0.004f, x + gust + s * 0.0055f, b - tall + s * 0.030f);
                c.drawRoundRect(box, s * 0.0055f, s * 0.0055f, p);
                c.drawLine(x + gust, b - tall - s * 0.016f, x + gust, b - tall, line);
            }
        }
    }

    void rain(Canvas c, float t) {
        float k = fall(code), g = h * ground;
        int n = Math.round((26 + 70 * k) * Math.min(2.2f, w / s));
        for (int i = 0; i < n; i++) {
            float z = hash(i, 11), speed = 1.0f + 0.7f * z, y = frac(hash(i, 12) + t * speed) * (g + s * 0.12f) - s * 0.06f, l = s * (0.022f + 0.030f * z);
            float x = frac(hash(i, 13) + 0.05f * (float) Math.floor(t * speed + hash(i, 12))) * (w + s * 0.1f) - y * 0.16f + s * 0.02f;
            line.setColor(alpha(ink[INK], 0.20f + 0.40f * z));
            line.setStrokeWidth(Math.max(1, s * (0.0018f + 0.0018f * z)));
            c.drawLine(x, y, x - l * 0.22f, y + l, line);
        }
        int rings = Math.round((6 + 12 * k) * Math.min(2.2f, w / s));
        for (int i = 0; i < rings; i++) {
            float a = t * (0.9f + 0.4f * hash(i, 14)) + hash(i, 15), age = frac(a);
            int turn = (int) Math.floor(a);
            float z = hash(i + turn * 7, 16), x = hash(i + turn * 13, 17) * w, y = hz + (g - hz) * (0.12f + 0.80f * z), rad = s * (0.010f + 0.030f * age) * (0.5f + z);
            line.setColor(alpha(ink[INK], 0.45f * (1 - age)));
            line.setStrokeWidth(Math.max(1, s * 0.0022f));
            box.set(x - rad, y - rad * 0.34f, x + rad, y + rad * 0.34f);
            c.drawOval(box, line);
        }
    }

    void snow(Canvas c, float t) {
        int n = Math.round((40 + 80 * fall(code)) * Math.min(2.2f, w / s));
        float g = h * ground;
        for (int i = 0; i < n; i++) {
            float z = hash(i, 18), y = frac(hash(i, 19) + t * (0.05f + 0.07f * z)) * (g + s * 0.04f) - s * 0.02f;
            float x = frac(hash(i, 20) + 0.012f * (float) Math.sin(t * 0.8f + i)) * w;
            p.setColor(alpha(0xFFFFFFFF, 0.45f + 0.5f * z));
            c.drawCircle(x, y, s * (0.0030f + 0.0050f * z), p);
        }
    }

    void mist(Canvas c, float t) {
        for (int i = 0; i < 4; i++) {
            float y = hz + s * (-0.16f + 0.075f * i), x = s * 0.10f * (float) Math.sin(t * 0.09f + i * 1.7f), l = w * 0.75f, th = s * 0.075f, cx = w * (0.35f + 0.10f * i) + x;
            c.save();
            c.translate(cx, y);
            c.scale(l / th, 1);
            p.setShader(new RadialGradient(0, 0, th, alpha(ink[LOW], 0.75f), alpha(ink[LOW], 0), Shader.TileMode.CLAMP));
            p.setColor(0xFFFFFFFF);
            c.drawCircle(0, 0, th, p);
            p.setShader(null);
            c.restore();
        }
    }

    /** Every few seconds, a flash. */
    void bolt(Canvas c, float t) {
        float every = 6.5f, at = t % every;
        int turn = (int) (t / every);
        if (t > 0 && at > 0.45f) return;
        float a = t == 0 ? 1 : at < 0.08f ? 1 : at < 0.14f ? 0.25f : at < 0.24f ? 0.9f : 1 - (at - 0.24f) / 0.21f;
        p.setColor(alpha(0xFFEAF4FF, 0.22f * a));
        c.drawRect(0, 0, w, hz, p);
        float x = w * (0.18f + 0.40f * hash(turn, 21)), y = 0;
        wing.reset();
        wing.moveTo(x, y);
        for (int i = 1; i <= 7; i++) {
            x += s * 0.07f * (hash(turn * 9 + i, 22) - 0.45f); y = hz * 0.92f * i / 7;
            wing.lineTo(x, y);
            if (i == 4) { wing.lineTo(x + s * 0.06f, y + s * 0.05f); wing.lineTo(x + s * 0.075f, y + s * 0.10f); wing.moveTo(x, y); }
        }
        line.setColor(alpha(0xFFDDEBFF, 0.35f * a));
        line.setStrokeWidth(s * 0.018f);
        c.drawPath(wing, line);
        line.setColor(alpha(0xFFFFFFFF, a));
        line.setStrokeWidth(s * 0.0050f);
        c.drawPath(wing, line);
    }
}
