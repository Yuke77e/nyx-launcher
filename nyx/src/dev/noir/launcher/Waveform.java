package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

/**
 * Progress of the track as a wave of bars, always the same for one title; it breathes while the music plays. (Not the real
 * sound: it can't be read.) Other themes draw it as one wavy line, as the marks of a ruler, or as a line of ink.
 */
final class Waveform extends View {
    private float value;
    private int seed = 1, colour;
    private boolean playing;
    /** how high the wavy line is: it lies down when the music stops */
    private float lift = -1;
    private final MainActivity m;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();

    Waveform(MainActivity m) { super(m); this.m = m; colour = Ui.ACCENT; }

    void set(float v, String title, boolean playing) {
        value = Math.max(0, Math.min(1, v));
        seed = title == null ? 1 : title.hashCode();
        this.playing = playing;
        invalidate();
    }

    void tint(int c) { colour = c; invalidate(); }

    static float height(int seed, int i) {
        double a = Math.sin(i * 0.31 + seed % 97) * 0.5 + 0.5, b = Math.sin(i * 1.7 + seed % 31) * 0.5 + 0.5;
        float h = (float) Math.sin(i * 12.9898 + seed % 1000 * 0.618) * 43758.547f;
        h -= Math.floor(h);
        return (float) Math.min(1, 0.14 + 0.86 * (0.55 * a * b + 0.45 * h * (0.35 + 0.65 * a)));
    }

    private static final Path path = new Path();

    /** Played: a wavy line that runs on; to come: a straight one, with a dot at its end. */
    private static void wavy(Canvas c, Paint p, float l, float y, float w, float bar, float value, int colour, float from, float lift) {
        float thick = bar * 1.5f, long_ = bar * 13, high = bar * 1.9f * lift, a = l + thick / 2, b = l + w - thick / 2, at = a + (b - a) * value, apart = thick * 1.7f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(thick);
        p.setColor(Ui.TRACK);
        if (at + apart < b) c.drawLine(at + apart, y, b, y, p);
        p.setColor(colour);
        path.reset();
        float step = Math.max(1, long_ / 24), run = from * bar * 7;
        for (float x = a; ; x = Math.min(at, x + step)) {
            // flat at both ends, so that the line starts and stops on its axis
            float ends = Math.min(1, Math.min(x - a, at - x) / (long_ * 0.5f)), yy = y + high * ends * (float) Math.sin((x - l - run) / long_ * Math.PI * 2);
            if (x == a) path.moveTo(x, yy); else path.lineTo(x, yy);
            if (x >= at) break;
        }
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
        if (at + apart < b) c.drawCircle(b, y, thick * 0.36f, p);
    }

    /** Fine marks, a longer one every ten; the tallest is where the track is. */
    private static void ruler(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour) {
        float wide = Math.max(1, Math.round(bar * 0.5f)), step = bar * 1.9f;
        int n = Math.max(10, (int) (w / step) / 10 * 10), now = Math.round(value * n);
        step = (w - wide) / n;
        for (int i = 0; i <= n; i++) {
            float t = h * (i == now ? 0.92f : i % 10 == 0 ? 0.50f : i % 5 == 0 ? 0.36f : 0.24f), x = Math.round(l + i * step);
            p.setColor(i == now ? Ui.TEXT : i < now ? colour : Ui.TEXT_3);
            c.drawRect(i == now ? x - wide / 2 : x, top + h / 2 - t / 2, i == now ? x + wide * 1.5f : x + wide, top + h / 2 + t / 2, p);
        }
    }

    /** A stroke of ink drawn by hand over a pencil line. */
    static void ink(Canvas c, Paint p, float l, float y, float w, float bar, float value, int seed, int colour) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(Math.max(1, bar * 0.36f));
        p.setColor(Ui.TEXT_3);
        c.drawLine(l, y, l + w, y, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(colour);
        // thicker here, thinner there, as a pen presses
        float at = l + w * value;
        path.reset();
        path.moveTo(l, y);
        for (int way = 0; way < 2; way++) for (int i = 0; i <= 60; i++) {
            float k = way == 0 ? i / 60f : 1 - i / 60f, x = l + (at - l) * k, q = (x - l) / bar;
            float mid = bar * 0.14f * (float) Math.sin(q * 0.11f + seed % 7), half = bar * (0.42f + 0.13f * (float) Math.sin(q * 0.19f + seed % 5) + 0.06f * (float) Math.sin(q * 0.67f)) * Math.min(1, 0.35f + q * 0.10f);
            path.lineTo(x, y + mid + (way == 0 ? -half : half));
        }
        path.close();
        c.drawPath(path, p);
        c.drawCircle(at, y, bar * 1.25f, p);
    }

    /** Lamps of a rev counter, leaning forward: lit one after the other, the last ones in the second colour. */
    private static void lamps(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour) {
        float wide = bar * 3.2f, step = wide + bar * 1.3f, hi = Math.min(h, bar * 7), lean = hi * 0.34f, y = top + (h - hi) / 2;
        int n = Math.max(6, (int) ((w - lean + step - wide) / step));
        step = (w - lean - wide) / (n - 1);
        for (int i = 0; i < n; i++) {
            float x = l + i * step, on = Math.max(0, Math.min(1, value * n - i));
            path.reset();
            path.moveTo(x + lean, y); path.lineTo(x + lean + wide, y); path.lineTo(x + wide, y + hi); path.lineTo(x, y + hi); path.close();
            p.setColor(Landscape.mix(Ui.TRACK, i >= n * 0.86f ? Landscape.mix(colour, Ui.SECOND, 0.85f) : colour, on));
            c.drawPath(path, p);
        }
    }

    /** A string of small lamps, lit as far as the track went; from: they breathe. */
    static void garland(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour, float from) {
        float apart = bar * 7.2f, r = bar * 1.55f, y = top + h * 0.30f, sag = Math.min(h * 0.32f, bar * 3.2f);
        int spans = Math.max(1, Math.round(w / (apart * 6))), n = spans * 6;
        float a = l + r * 1.6f, long_ = w - r * 3.2f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1, bar * 0.36f));
        p.setColor(Ui.TEXT_3);
        path.reset();
        for (int i = 0; i <= n * 3; i++) { float k = i / (n * 3f), q = k * spans % 1, yy = y + sag * 4 * q * (1 - q); if (i == 0) path.moveTo(a, yy); else path.lineTo(a + long_ * k, yy); }
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i <= n; i++) {
            float k = i / (float) n, q = i % 6 / 6f, x = a + long_ * k, yy = y + sag * 4 * q * (1 - q) + r * 0.9f, on = Math.max(0, Math.min(1, value * (n + 1) - i));
            float breath = from > 0 ? 0.82f + 0.18f * (float) Math.sin(from * (1.1f + i % 4 * 0.35f) + i * 2.1f) : 1;
            if (on > 0) { p.setColor(Landscape.alpha(colour, 0.24f * on * breath)); c.drawCircle(x, yy, r * 2.1f, p); }
            p.setColor(Landscape.mix(Ui.TRACK | 0xFF000000, Landscape.mix(colour, 0xFFFFFFFF, Ui.isLight ? 0 : 0.22f * breath), on * breath));
            c.drawCircle(x, yy, r, p);
        }
    }

    /** The scale of an old wireless: fine marks, and a needle that runs along them. */
    static void needle(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour) {
        float hi = Math.min(h, bar * 9), y = top + (h - hi) / 2, t = Math.max(1, bar * 0.34f), at = l + bar * 0.6f + (w - bar * 1.2f) * value;
        int n = Math.max(10, Math.round(w / (bar * 3.1f) / 10) * 10);
        p.setColor(Ui.TEXT_3);
        c.drawRect(l, y + hi * 0.78f, l + w, y + hi * 0.78f + t, p);
        for (int i = 0; i <= n; i++) {
            float x = l + (w - t) * i / n, tall = hi * (i % 10 == 0 ? 0.52f : i % 5 == 0 ? 0.38f : 0.22f);
            p.setColor(i % 5 == 0 ? Ui.TEXT_2 : Ui.TEXT_3);
            c.drawRect(x, y + hi * 0.78f - tall, x + (i % 10 == 0 ? t * 1.5f : t), y + hi * 0.78f, p);
        }
        p.setColor(0x40000000);
        box2.set(at - bar * 0.40f + bar * 0.5f, y + bar * 0.4f, at + bar * 0.40f + bar * 0.5f, y + hi);
        c.drawRoundRect(box2, bar * 0.4f, bar * 0.4f, p);
        p.setColor(colour);
        box2.set(at - bar * 0.45f, y, at + bar * 0.45f, y + hi);
        c.drawRoundRect(box2, bar * 0.45f, bar * 0.45f, p);
    }
    private static final RectF box2 = new RectF();

    private static void arrow(Canvas c, Paint p, float x, float y, float size, int way) {
        path.reset();
        path.moveTo(x, y); path.lineTo(x - way * size, y - size * 0.32f); path.lineTo(x - way * size, y + size * 0.32f); path.close();
        c.drawPath(path, p);
    }

    /** A measure on a drawing: from the first mark to where the track is, arrows at both ends; a finer line to the last mark. */
    static void measure(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour) {
        float y = top + h / 2, hi = Math.min(h, bar * 7) / 2, t = Math.max(1, bar * 0.36f), at = l + t + (w - 2 * t) * value, a = Math.min(bar * 3.4f, Math.max(0, (at - l) * 0.45f));
        p.setColor(Ui.TEXT_3);
        c.drawRect(at, y - t / 2, l + w, y + t / 2, p);
        c.drawRect(l + w - t, y - hi, l + w, y + hi, p);
        for (int i = 1; i < 10; i++) { float x = l + w * i / 10; if (x > at) c.drawRect(x, y - hi * 0.30f, x + t, y + hi * 0.30f, p); }
        p.setColor(colour);
        c.drawRect(l, y - hi, l + t, y + hi, p);
        c.drawRect(at - t / 2, y - hi, at + t / 2, y + hi, p);
        if (a <= 0) return;
        c.drawRect(l + a * 0.8f, y - t * 0.7f, at - a * 0.8f, y + t * 0.7f, p);
        arrow(c, p, l + t, y, a, -1);
        arrow(c, p, at - t / 2, y, a, 1);
    }

    /** Upright bars that light up, the last ones in the second colour. */
    static void segments(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour) {
        float wide = bar * 1.7f, hi = Math.min(h, bar * 6.4f), y = top + (h - hi) / 2;
        int n = Math.max(8, Math.round((w + bar) / (bar * 2.7f)));
        float step = (w - wide) / (n - 1);
        for (int i = 0; i < n; i++) {
            float x = l + i * step, on = Math.max(0, Math.min(1, value * n - i));
            p.setColor(Landscape.mix(Ui.TRACK, i >= n * 0.85f ? Ui.SECOND : colour, on));
            c.drawRect(x, y, x + wide, y + hi, p);
        }
    }

    /** A lane seen from above, and a car on it: behind it a whole line, in front of it dashes. */
    static void lane(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour) {
        float hi = Math.min(h, bar * 7), y = top + h / 2, t = Math.max(1, bar * 0.55f), car = bar * 5.6f, at = l + car + (w - car) * value, half = bar * 1.35f, dash = bar * 4.4f;
        p.setColor(Ui.TRACK);
        box2.set(l, y - hi / 2, l + w, y + hi / 2);
        c.drawRoundRect(box2, bar * 1.2f, bar * 1.2f, p);
        p.setColor(Ui.TEXT_2);
        for (float x = l + w - bar * 2; x > at + bar * 2; x -= dash * 1.8f) c.drawRect(Math.max(at + bar * 2, x - dash), y - t / 2, x, y + t / 2, p);
        p.setColor(colour);
        c.drawRect(l + bar * 1.5f, y - t, Math.max(l + bar * 1.5f, at - car), y + t, p);
        p.setColor(Ui.TEXT);
        box2.set(at - car, y - half, at, y + half);
        c.drawRoundRect(box2, bar * 1.1f, bar * 1.1f, p);
        p.setColor(Landscape.mix(Ui.BG | 0xFF000000, Ui.TEXT, 0.25f));
        box2.set(at - car * 0.42f, y - half * 0.76f, at - car * 0.24f, y + half * 0.76f);
        c.drawRoundRect(box2, bar * 0.4f, bar * 0.4f, p);
        box2.set(at - car * 0.92f, y - half * 0.70f, at - car * 0.80f, y + half * 0.70f);
        c.drawRoundRect(box2, bar * 0.4f, bar * 0.4f, p);
    }

    /** A tube of neon, lit as far as the track went. */
    static void tube(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour) {
        float t = bar * 1.5f, y = top + h / 2, a = l + t, b = l + w - t, at = a + (b - a) * value;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(t);
        p.setColor(Ui.TRACK);
        c.drawLine(a, y, b, y, p);
        p.setShader(new android.graphics.LinearGradient(a, 0, Math.max(a + 1, at), 0, colour, Ui.SECOND, android.graphics.Shader.TileMode.CLAMP));
        for (int i = 0; i < 4; i++) {
            p.setStrokeWidth(i == 3 ? t : t + Math.min(h - t, bar * 5.4f) * (3 - i) / 3f);
            p.setAlpha(i == 3 ? 255 : Ui.isLight ? 22 : 34 + 14 * i);
            c.drawLine(a, y, at, y, p);
        }
        p.setShader(null);
        p.setAlpha(255);
        p.setColor(Ui.isLight ? 0x8CFFFFFF : 0xC8FFFFFF);
        p.setStrokeWidth(t * 0.34f);
        c.drawLine(a, y, at, y, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** A rally stage on its map: the bends are those of the title. */
    static void stage(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int seed, int colour) {
        float amp = Math.min(h * 0.42f, bar * 3.4f), y = top + h / 2, r = bar * 1.5f, a = l + r, b = l + w - bar * 3.4f, step = bar * 0.8f, at = a + (b - a) * value;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        float py = y;
        for (int way = 0; way < 2; way++) {
            path.reset();
            float from = way == 0 ? at : a, to = way == 0 ? b : at;
            for (float x = from; ; x = Math.min(to, x + step)) {
                py = y + amp * bend((x - a) / bar, seed) * Math.min(1, Math.min(x - a, b - x) / (bar * 6));
                if (x == from) path.moveTo(x, py); else path.lineTo(x, py);
                if (x >= to) break;
            }
            p.setStrokeWidth(way == 0 ? bar * 0.7f : bar * 1.15f);
            p.setColor(way == 0 ? Ui.TEXT_3 : colour);
            c.drawPath(path, p);
        }
        p.setStyle(Paint.Style.FILL);
        // the flag of the finish
        float q = bar * 0.95f;
        for (int i = 0; i < 9; i++) { p.setColor(i % 2 == 0 ? Ui.TEXT : Ui.TEXT_3); float x = b + q * (i % 3) + bar * 0.3f, yy = y - q * 1.5f + q * (i / 3); c.drawRect(x, yy, x + q, yy + q, p); }
        p.setColor(Ui.TEXT);
        c.drawCircle(at, py, r, p);
        p.setColor(colour);
        c.drawCircle(at, py, r * 0.56f, p);
    }
    private static float bend(float x, int seed) {
        float v = 0.62f * (float) Math.sin(x * 0.145f + seed % 7) + 0.40f * (float) Math.sin(x * 0.30f + seed % 5 + 1.3f * (float) Math.sin(x * 0.06f + seed % 3));
        return 1.35f * v / (1 + 0.5f * Math.abs(v));
    }

    /** The tape of a head-up display: a hairline with its marks, a caret over it. */
    static void tape(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour) {
        float hi = Math.min(h, bar * 7), y = top + h / 2 + hi * 0.10f, t = Math.max(1, bar * 0.40f), k = bar * 1.7f, at = l + k + (w - 2 * k) * value;
        p.setColor(Ui.TEXT_3);
        c.drawRect(at, y - t / 2, l + w, y + t / 2, p);
        for (int i = 0; i <= 20; i++) { float x = l + (w - t) * i / 20; p.setColor(x <= at ? colour : Ui.TEXT_3); c.drawRect(x, y, x + t, y + hi * (i % 5 == 0 ? 0.36f : 0.18f), p); }
        p.setColor(colour);
        c.drawRect(l, y - t, at, y + t, p);
        path.reset();
        path.moveTo(at, y - t * 2); path.lineTo(at - k, y - t * 2 - k * 1.25f); path.lineTo(at + k, y - t * 2 - k * 1.25f); path.close();
        c.drawPath(path, p);
    }

    /** A third colour for what has three: yellow, or grey when nothing else is coloured. */
    static int third() { return Ui.theme.tone.grey ? Ui.TEXT_2 : Ui.theme.tone.none && Ui.theme.mine == null ? Ui.isLight ? 0xFFC98A00 : 0xFFFFD02E : Landscape.mix(Ui.ACCENT, Ui.SECOND, 0.5f); }

    private static void slab(Canvas c, Paint p, float l, float r, float y, float hi, float lean) {
        if (r <= l) return;
        path.reset();
        path.moveTo(l + lean, y); path.lineTo(r + lean, y); path.lineTo(r, y + hi); path.lineTo(l, y + hi); path.close();
        c.drawPath(path, p);
    }

    /** A road at night: what is done is lit, a car throws its lamps ahead. */
    static void beams(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour) {
        float hi = Math.min(h, bar * 8), y = top + h / 2, t = Math.max(1, bar * 0.5f), car = bar * 5.2f, half = bar * 1.25f, at = l + car + (w - car - bar) * value, reach = Math.min(l + w - at, bar * 30);
        p.setColor(Ui.TRACK);
        c.drawRect(at, y - t / 2, l + w, y + t / 2, p);
        p.setColor(Ui.TEXT_3);
        for (int i = 0; i <= 8; i++) { float x = l + (w - t) * i / 8, q = hi * (i % 4 == 0 ? 0.42f : 0.24f); if (x > at + bar) c.drawRect(x, y - q, x + t, y + q, p); }
        if (reach > bar) {
            int lamp = Ui.theme.tone.grey ? Ui.TEXT : Ui.isLight ? 0xFFFFB03A : 0xFFFFF2DC;
            for (int i = -1; i <= 1; i += 2) {
                p.setShader(new android.graphics.LinearGradient(at, 0, at + reach, 0, Landscape.alpha(lamp, Ui.isLight ? 0.55f : 0.50f), Landscape.alpha(lamp, 0), android.graphics.Shader.TileMode.CLAMP));
                path.reset();
                path.moveTo(at - bar * 0.4f, y + i * half * 0.72f); path.lineTo(at + reach, y + i * half * 0.72f - hi * 0.42f); path.lineTo(at + reach, y + i * half * 0.72f + hi * 0.42f); path.close();
                c.drawPath(path, p);
            }
            p.setShader(null);
        }
        p.setColor(colour);
        c.drawRect(l, y - t * 1.3f, Math.max(l, at - car), y + t * 0.5f, p);
        p.setColor(Ui.SECOND);
        c.drawRect(l, y + t * 0.9f, Math.max(l, at - car), y + t * 1.6f, p);
        // seen from above: low, long, its wing at the back
        p.setColor(colour);
        path.reset();
        path.moveTo(at - car * 0.94f, y - half * 0.82f); path.lineTo(at - car * 0.30f, y - half); path.quadTo(at, y - half, at, y - half * 0.42f);
        path.lineTo(at, y + half * 0.42f); path.quadTo(at, y + half, at - car * 0.30f, y + half); path.lineTo(at - car * 0.94f, y + half * 0.82f); path.close();
        c.drawPath(path, p);
        p.setColor(Ui.SECOND);
        c.drawRect(at - car * 0.92f, y - half * 0.20f, at - bar * 0.3f, y + half * 0.20f, p);
        p.setColor(Landscape.mix(Ui.BG | 0xFF000000, 0xFF000000, 0.4f));
        box2.set(at - car * 0.66f, y - half * 0.58f, at - car * 0.36f, y + half * 0.58f);
        c.drawRoundRect(box2, bar * 0.6f, bar * 0.6f, p);
        c.drawRect(at - car, y - half * 0.96f, at - car * 0.90f, y + half * 0.96f, p);
    }

    /** Three sectors cut into short ones, each in the colour of its time. */
    static void sectors(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int seed, int colour) {
        float gap = Math.max(1, bar * 0.5f), large = bar * 2.6f, hi = Math.min(h, bar * 3.4f), y = top + (h - hi) / 2;
        int each = Math.max(3, Math.min(12, Math.round(w / 3 / (bar * 7)))), n = each * 3;
        float wide = (w - 2 * large) / n;
        for (int i = 0; i < n; i++) {
            float x = l + i * wide + i / each * large, on = Math.max(0, Math.min(1, value * n - i)), q = Landscape.hash(seed % 97 + i, 71);
            int col = q < 0.34f ? colour : q < 0.76f ? Ui.SECOND : third();
            p.setColor(Ui.TRACK);
            c.drawRect(x, y, x + wide - gap, y + hi, p);
            p.setColor(col);
            c.drawRect(x, y, x + (wide - gap) * on, y + hi, p);
        }
        // a mark at the end of each of the three
        p.setColor(Ui.TEXT_3);
        for (int i = 1; i < 3; i++) { float x = l + i * each * wide + (i - 1) * large + (large - gap) / 2; c.drawRect(x - gap / 2, y - hi * 0.45f, x + gap / 2, y + hi * 1.45f, p); }
        float at = l + w * value;
        p.setColor(Ui.TEXT);
        c.drawRect(at - bar * 0.35f, y - hi * 0.45f, at + bar * 0.35f, y + hi * 1.45f, p);
    }

    /** Three bands of colour that lean forward, one a little ahead of the other. */
    static void stripes(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour) {
        float hi = Math.min(h / 3.2f, bar * 1.5f), gap = Math.max(1, hi * 0.22f), y = top + (h - 3 * hi - 2 * gap) / 2, lean = hi * 0.6f, room = w - lean * 5, step = lean * 1.2f;
        int[] of = { colour, Ui.theme.tone.grey ? Ui.TEXT_2 : Ui.TEXT, Ui.SECOND };
        for (int i = 0; i < 3; i++) {
            float yy = y + i * (hi + gap), a = l + (2 - i) * step, at = a + room * value;
            p.setColor(Ui.TRACK);
            slab(c, p, a, a + room, yy, hi, lean);
            p.setColor(of[i]);
            slab(c, p, a, at, yy, hi, lean);
        }
    }

    private static final String[] CART = { "..XXXX...", ".XooXoX..", "XXXXXXXXX", "XXXXXXXXX", ".OO...OO." };

    /** Pixels only: a road of blocks, a small car, the flag at the end. */
    static void pixels(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour) {
        boolean soft = p.isAntiAlias();
        p.setAntiAlias(false);
        int q = Math.max(2, Math.round(Math.min(h / 9f, bar * 1.05f))), n = (int) (w / q), car = CART[0].length(), x0 = Math.round(l), y0 = Math.round(top + h / 2 + q * 2.5f), at = Math.round((n - car - 5) * value);
        for (int i = 0; i < n; i++) {
            boolean done = i < at + car / 2;
            p.setColor(done ? i % 8 < 4 ? colour : Ui.SECOND : i % 8 < 4 ? Ui.TRACK : Ui.TEXT_3);
            c.drawRect(x0 + i * q, y0, x0 + (i + 1) * q, y0 + q * (done ? 2 : 1), p);
        }
        for (int j = 0; j < CART.length; j++) for (int i = 0; i < car; i++) {
            char k = CART[j].charAt(i);
            if (k == '.') continue;
            p.setColor(k == 'X' ? j == 3 ? Landscape.mix(colour, 0xFF000000, 0.25f) : colour : k == 'o' ? Ui.isLight ? 0xFFFFFFFF : 0xFFBFE8FF : Ui.TEXT);
            c.drawRect(x0 + (at + i) * q, y0 - (5 - j) * q, x0 + (at + i + 1) * q, y0 - (4 - j) * q, p);
        }
        int fx = x0 + (n - 4) * q, fy = y0 - 6 * q;
        p.setColor(Ui.TEXT_2);
        c.drawRect(fx - q, fy, fx, y0, p);
        for (int j = 0; j < 3; j++) for (int i = 0; i < 4; i++) { p.setColor((i + j) % 2 == 0 ? Ui.TEXT : Ui.TEXT_3); c.drawRect(fx + i * q, fy + j * q, fx + (i + 1) * q, fy + (j + 1) * q, p); }
        p.setAntiAlias(soft);
    }

    /** A wedge that opens as the pressure comes up, its end in the red. */
    static void pressure(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour) {
        float hi = Math.min(h, bar * 8), y = top + (h + hi) / 2, step = bar * 1.9f, wide = bar * 1.15f;
        int n = Math.max(8, (int) ((w + step - wide) / step));
        step = (w - wide) / (n - 1);
        for (int i = 0; i < n; i++) {
            float k = i / (n - 1f), x = l + i * step, tall = hi * (0.16f + 0.76f * (float) Math.pow(k, 1.5)), on = Math.max(0, Math.min(1, value * n - i));
            boolean red = k > 0.84f;
            int hot = k < 0.84f ? Landscape.mix(Landscape.mix(Ui.TEXT, colour, 0.30f), Ui.SECOND, k / 0.84f) : colour;
            p.setColor(Landscape.mix(red ? Landscape.mix(Ui.TRACK, colour, 0.35f) : Ui.TRACK, hot, on));
            box2.set(x, y - tall - hi * 0.08f, x + wide, y - hi * 0.08f);
            c.drawRoundRect(box2, wide / 2, wide / 2, p);
        }
        float t = Math.max(1, bar * 0.34f), at = l + w * value;
        p.setColor(Ui.TEXT_3);
        c.drawRect(l, y - t, l + w * 0.84f, y, p);
        p.setColor(colour);
        c.drawRect(l + w * 0.84f, y - t, l + w, y, p);
        c.drawRect(at - bar * 0.4f, y - hi * (0.20f + 0.80f * (float) Math.pow(value, 1.5)) - bar, at + bar * 0.4f, y, p);
    }

    /** The columns of a level meter: they dance as far as the track went; from: 0 when they stand still. */
    static void equalizer(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int seed, int colour, float from) {
        float wide = bar * 2.5f, step = wide + bar * 0.9f, cell = Math.max(2, bar * 1.15f);
        int n = Math.max(8, (int) ((w + step - wide) / step)), rows = Math.max(3, Math.min(8, (int) (h / cell)));
        step = (w - wide) / (n - 1);
        float foot = top + (h + rows * cell) / 2;
        for (int i = 0; i < n; i++) {
            float k = 0.28f + 0.72f * height(seed, i), x = l + i * step, on = Math.max(0, Math.min(1, value * n - i));
            if (from > 0) k *= 0.74f + 0.34f * (float) Math.sin(from * (4.3f + i % 7 * 0.9f) + i * 2.1f);
            int lit = Math.max(1, Math.round(rows * Math.max(0, Math.min(1, k))));
            for (int j = 0; j < rows; j++) {
                p.setColor(j < lit ? Landscape.mix(Ui.TEXT_3, j >= rows - 2 ? Ui.SECOND : colour, on) : Landscape.alpha(Ui.TRACK, 0.55f));
                c.drawRect(x, foot - (j + 1) * cell, x + wide, foot - (j + 0.28f) * cell, p);
            }
        }
    }

    /** What an engine gives, from 0 to 1 along its revs. */
    static float power(float x) { x = Math.max(0, Math.min(1, x)); return (0.075f + 1.20f * x) * (1 - 0.55f * (float) Math.pow(x, 5)); }
    static float torque(float x) { x = Math.max(0, Math.min(1, x)); float r = Math.min(1, x / 0.30f); return 0.30f + 0.52f * r * r * (3 - 2 * r) - 0.40f * (float) Math.pow(Math.max(0, x - 0.45f) / 0.55f, 1.7); }

    /** The curve of an engine, filled as far as the track went. */
    static void curve(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour) {
        float hi = Math.min(h, bar * 10), y = top + (h + hi) / 2 - bar * 0.5f, t = Math.max(1, bar * 0.36f), at = w * value, room = hi - bar * 1.6f;
        int n = Math.max(12, Math.round(w / (bar * 3)));
        path.reset();
        path.moveTo(l, y);
        for (int i = 0; i <= n; i++) { float x = at * i / n; path.lineTo(l + x, y - room * power(x / w)); }
        path.lineTo(l + at, y);
        path.close();
        p.setShader(new android.graphics.LinearGradient(0, y - room, 0, y, Landscape.alpha(colour, 0.50f), Landscape.alpha(colour, 0.06f), android.graphics.Shader.TileMode.CLAMP));
        c.drawPath(path, p);
        p.setShader(null);
        p.setColor(Ui.TEXT_3);
        c.drawRect(l, y, l + w, y + t, p);
        for (int i = 1; i <= 10; i++) { float x = l + (w - t) * i / 10; c.drawRect(x, y - bar * 0.9f, x + t, y, p); }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStrokeJoin(Paint.Join.ROUND);
        for (int k = 0; k < 3; k++) {
            float from = k == 1 ? at : 0, to = k == 2 ? at : w;
            path.reset();
            for (int i = 0; i <= n; i++) { float x = from + (to - from) * i / n, yy = y - room * (k == 0 ? torque(x / w) : power(x / w)); if (i == 0) path.moveTo(l + x, yy); else path.lineTo(l + x, yy); }
            p.setStrokeWidth(k == 2 ? bar * 0.9f : bar * 0.42f);
            p.setColor(k == 0 ? Landscape.alpha(Ui.SECOND, 0.75f) : k == 1 ? Ui.TEXT_3 : colour);
            c.drawPath(path, p);
        }
        p.setStyle(Paint.Style.FILL);
        float yy = y - room * power(value);
        p.setColor(Ui.TEXT);
        c.drawCircle(l + at, yy, bar * 1.15f, p);
        p.setColor(colour);
        c.drawCircle(l + at, yy, bar * 0.62f, p);
    }

    /** A thread of light, brighter where it ends. */
    static void pulse(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour) {
        float y = top + h / 2, at = l + bar + (w - 2 * bar) * value, t = Math.max(1, bar * 0.40f);
        p.setColor(Ui.TRACK);
        c.drawRect(l, y - t / 2, l + w, y + t / 2, p);
        int end = Landscape.mix(colour, 0xFFFFFFFF, Ui.isLight ? 0 : 0.55f);
        float tail = Math.max(l, at - bar * 60);
        for (int i = 0; i < 3; i++) {
            float thick = i == 0 ? Math.min(h * 0.5f, bar * 4.4f) : i == 1 ? bar * 1.7f : bar * 0.62f;
            float a = i == 0 ? Ui.isLight ? 0.20f : 0.34f : i == 1 ? 0.45f : 1;
            p.setShader(new android.graphics.LinearGradient(i == 2 ? l : tail, 0, Math.max(l + 1, at), 0, Landscape.alpha(i == 2 ? Ui.SECOND : colour, i == 2 ? 0.85f : 0), Landscape.alpha(i == 2 ? end : colour, a), android.graphics.Shader.TileMode.CLAMP));
            path.reset();
            // it swells towards its end
            path.moveTo(i == 2 ? l : tail, y - t / 2); path.lineTo(at, y - thick / 2); path.lineTo(at, y + thick / 2); path.lineTo(i == 2 ? l : tail, y + t / 2); path.close();
            c.drawPath(path, p);
        }
        float glow = Math.min(h * 0.5f, bar * 5);
        p.setShader(new android.graphics.RadialGradient(at, y, glow, Landscape.alpha(colour, Ui.isLight ? 0.40f : 0.60f), Landscape.alpha(colour, 0), android.graphics.Shader.TileMode.CLAMP));
        c.drawCircle(at, y, glow, p);
        p.setShader(null);
        p.setColor(end);
        c.drawCircle(at, y, bar * 1.05f, p);
    }

    /** Thin blades of metal, all alike; they rise where the track is, as hair does under a finger. */
    static void blades(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour) {
        float wide = Math.max(1, bar * 0.62f), step = bar * 2.05f, hi = Math.min(h, bar * 9), y = top + h / 2, at = l + w * value, reach = bar * 8;
        int n = Math.max(12, (int) ((w + step - wide) / step));
        step = (w - wide) / (n - 1);
        for (int i = 0; i < n; i++) {
            float x = l + i * step, d = (x + wide / 2 - at) / reach, near = (float) Math.exp(-d * d), t = hi * (0.32f + 0.66f * near), on = Math.max(0, Math.min(1, (at - x) / step));
            int low = Landscape.mix(Landscape.mix(Ui.TEXT_3, Ui.CARD | 0xFF000000, 0.25f), colour, 0.72f * on);
            p.setColor(Landscape.mix(low, colour, near * Math.max(on, 0.25f)));
            box2.set(x, y - t / 2, x + wide, y + t / 2);
            c.drawRoundRect(box2, wide / 2, wide / 2, p);
        }
    }

    private static final int[] KEYS = { 0xFFE2382B, 0xFFF07A1E, 0xFFF2C431, 0xFFEDE6D6 }, KEYS_DAY = { 0xFFD9362A, 0xFFE8731C, 0xFFE0AE1E, 0xFF5B5346 };

    /** The four colours of the keys of Studio; with another accent, four shades of it; print: what is printed on the panel. */
    static int key(int i, int print) {
        Theme t = Ui.theme;
        int own = (Ui.isLight ? KEYS_DAY : KEYS)[i];
        if (t.tone.grey) return Landscape.mix(Ui.TEXT_3, Ui.TEXT, i / 3f);
        if (t.mine != null && t.tone.none) return i == 3 ? own : Landscape.mix(Landscape.mix(Ui.ACCENT, 0xFF000000, 0.22f), Landscape.mix(Ui.ACCENT, 0xFFFFFFFF, 0.38f), i / 2f);
        return t.tone.none ? own : t.tone.vivid(own);
    }

    /** Sixteen keys in four colours, each with its lamp: lit as far as the track went; from: the one being played blinks. */
    static void keys(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, float from) {
        int n = 16;
        float gap = Math.max(1.5f, Math.min(bar * 1.5f, w / n * 0.22f)), wide = (w - gap * (n - 1)) / n, hi = Math.min(h * 0.72f, bar * 5.2f), y = top + h / 2 - hi * 0.30f, r = Math.min(bar * 0.55f, wide * 0.18f), lamp = Math.min(bar * 0.62f, wide * 0.20f), now = value * n;
        for (int i = 0; i < n; i++) {
            float x = l + i * (wide + gap), on = Math.max(0, Math.min(1, now - i));
            boolean here = on > 0 && on < 1;
            float blink = here && from > 0 ? 0.55f + 0.45f * (float) Math.cos(from * 6.2832f) : 1;
            int full = key(i / 4, 0), off = Landscape.mix(Ui.CARD | 0xFF000000, full, Ui.isLight ? 0.34f : 0.26f);
            box2.set(x, y, x + wide, y + hi);
            p.setColor(Landscape.mix(off, 0xFF000000, Ui.isLight ? 0.14f : 0.35f));
            c.drawRoundRect(box2, r, r, p);
            box2.set(x, y, x + wide, y + hi * 0.86f);
            p.setColor(Landscape.mix(off, full, here ? Math.max(0.35f, on) : on));
            c.drawRoundRect(box2, r, r, p);
            // the played part of the key fills from the left
            p.setColor(on > 0 ? Landscape.mix(Ui.TRACK, Ui.theme.tone.grey ? Ui.TEXT : key(0, 0), blink) : Ui.TRACK);
            c.drawCircle(x + wide / 2, y - lamp * 2.1f, lamp, p);
        }
    }

    /** Applied marks, cut in two facets, dots for what lies between; a fine hand with a coloured tip runs over them. */
    static void batons(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour) {
        float hi = Math.min(h, bar * 8.4f), y = top + h / 2, wide = bar * 1.15f, in = wide / 2, room = w - wide, at = l + in + room * value;
        int n = Math.max(6, Math.min(12, Math.round(w / (bar * 11))));
        for (int i = 0; i <= n; i++) {
            float x = l + in + room * i / n, t = hi * (i % 3 == 0 ? 0.62f : 0.46f);
            boolean done = x <= at + 0.5f;
            int a = done ? colour : Ui.TEXT_3;
            p.setColor(Landscape.mix(a, 0xFFFFFFFF, done ? Ui.isLight ? 0.30f : 0.45f : Ui.isLight ? 0.25f : 0.12f));
            c.drawRect(x - wide / 2, y - t / 2, x, y + t / 2, p);
            p.setColor(Landscape.mix(a, 0xFF000000, done ? 0.12f : 0.20f));
            c.drawRect(x, y - t / 2, x + wide / 2, y + t / 2, p);
            if (i == n) break;
            for (int j = 1; j < 5; j++) { float q = x + room / n * j / 5; p.setColor(q <= at ? colour : Ui.TEXT_3); c.drawCircle(q, y, bar * 0.30f, p); }
        }
        float f = Math.max(1.2f, bar * 0.42f);
        p.setColor(0x33000000);
        c.drawRect(at - f / 2 + bar * 0.5f, y - hi / 2 + bar * 0.4f, at + f / 2 + bar * 0.5f, y + hi / 2, p);
        p.setColor(Ui.TEXT);
        c.drawRect(at - f / 2, y - hi / 2, at + f / 2, y + hi / 2, p);
        p.setColor(Ui.theme.tone.grey ? Ui.TEXT : Ui.SECOND);
        c.drawRect(at - f / 2, y - hi / 2, at + f / 2, y - hi * 0.24f, p);
        p.setColor(Ui.TEXT);
        c.drawCircle(at, y + hi / 2 - bar * 0.7f, bar * 0.85f, p);
    }

    /** A polished tube: the lamp of the studio glides along it with the track. */
    static void sheen(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour) {
        float hi = Math.min(h, bar * 2.6f), y = top + h / 2, r = hi / 2, at = l + w * value, reach = bar * 26;
        int low = Ui.TRACK | 0xFF000000, deep = Landscape.mix(low, 0xFF000000, Ui.isLight ? 0.10f : 0.35f);
        p.setColor(0xFF000000);
        p.setShader(new android.graphics.LinearGradient(0, y - r, 0, y + r, new int[] { Landscape.mix(low, 0xFFFFFFFF, Ui.isLight ? 0.55f : 0.22f), low, deep }, null, android.graphics.Shader.TileMode.CLAMP));
        box2.set(l, y - r, l + w, y + r);
        c.drawRoundRect(box2, r, r, p);
        if (at > l + 1) {
            p.setShader(new android.graphics.LinearGradient(at - reach, 0, at, 0, Landscape.mix(low, colour, 0.42f), colour, android.graphics.Shader.TileMode.CLAMP));
            box2.set(l, y - r, Math.max(at, l + hi), y + r);
            c.drawRoundRect(box2, r, r, p);
        }
        // the streak of the lamp, as a lens sees it
        for (int i = 0; i < 2; i++) {
            float a = i == 0 ? bar * 15 : bar * 5, b = i == 0 ? bar * 0.34f : bar * 0.8f;
            p.setShader(new android.graphics.LinearGradient(at - a, 0, at + a, 0, new int[] { colour & 0xFFFFFF, colour, colour & 0xFFFFFF }, null, android.graphics.Shader.TileMode.CLAMP));
            box2.set(Math.max(l, at - a), y - r - b, Math.min(l + w, at + a), y + r + b);
            p.setAlpha(i == 0 ? 90 : 150);
            c.drawRect(box2, p);
        }
        p.setShader(null);
        p.setAlpha(255);
        p.setColor(Ui.isLight ? colour : 0xFFFFFFFF);
        c.drawCircle(at, y, hi * 0.95f, p);
    }

    private static final android.graphics.Path six = new android.graphics.Path();
    private static void hexagon(Canvas c, Paint p, float x, float y, float r) {
        six.reset();
        for (int i = 0; i < 6; i++) { double a = Math.PI * (i / 3.0 + 1 / 6.0); float u = x + r * (float) Math.cos(a), v = y + r * (float) Math.sin(a); if (i == 0) six.moveTo(u, v); else six.lineTo(u, v); }
        six.close();
        c.drawPath(six, p);
    }

    /** Two rows of cells, one in the hollows of the other, that fill as the track goes. */
    static void cells(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour) {
        float r = Math.min(h / 3.4f, bar * 2.05f), step = r * 1.7320508f, y = top + h / 2;
        int n = Math.max(8, (int) ((w - step) / (step / 2)));
        step = 2 * (w - r * 1.7320508f) / n;
        float now = value * (n + 1);
        for (int i = 0; i <= n; i++) {
            float x = l + r * 0.866f + i * step / 2, q = y + (i % 2 == 0 ? -r * 0.75f : r * 0.75f), on = Math.max(0, Math.min(1, now - i)), near = Math.max(0, 1 - Math.abs(now - i - 0.5f) / 3);
            p.setColor(on > 0 ? Landscape.mix(Ui.TRACK | 0xFF000000, colour, 0.35f + 0.65f * on) : Ui.TRACK);
            hexagon(c, p, x, q, r * 0.90f);
            p.setColor(on >= 1 ? Landscape.mix(colour, near > 0 ? 0xFFFFFFFF : 0xFF000000, near > 0 ? 0.45f * near : 0.16f) : Landscape.mix(Ui.CARD | 0xFF000000, Ui.TRACK | 0xFF000000, 0.45f));
            hexagon(c, p, x, q, r * 0.56f);
        }
    }

    /** The way of a satellite over the horizon: done, a line; to come, points; and the station with its two panels. */
    static void orbit(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour) {
        float hi = Math.min(h, bar * 7.5f), foot = top + h / 2 + hi * 0.42f, rise = hi * 0.78f, r = Math.max(1, bar * 0.55f);
        int n = Math.max(24, Math.round(w / (bar * 1.9f)));
        for (int i = 0; i <= n; i++) {
            float a = i / (float) n, x = l + w * a, y = foot - rise * 4 * a * (1 - a);
            boolean done = a <= value;
            if (done) {
                float b = Math.min(value, (i + 1) / (float) n);
                p.setStrokeWidth(r * 1.6f);
                p.setColor(Landscape.mix(Landscape.mix(Ui.TRACK | 0xFF000000, colour, 0.40f), colour, Math.max(0, 1 - (value - a) / 0.55f)));
                c.drawLine(x, y, l + w * b, foot - rise * 4 * b * (1 - b), p);
            } else { p.setColor(Ui.TEXT_3); c.drawCircle(x, y, r * (i % 5 == 0 ? 0.95f : 0.6f), p); }
        }
        // the ground under it
        p.setColor(Ui.TRACK);
        c.drawRect(l, foot + bar * 0.5f, l + w, foot + bar * 0.5f + Math.max(1, bar * 0.3f), p);
        float x = l + w * value, y = foot - rise * 4 * value * (1 - value), q = bar * 1.25f;
        p.setColor(Landscape.alpha(colour, 0.25f));
        c.drawCircle(x, y, q * 2.1f, p);
        c.save();
        c.rotate((float) Math.toDegrees(Math.atan2(-rise * 4 * (1 - 2 * value), w)), x, y);
        p.setColor(colour);
        c.drawRect(x - q * 0.55f, y - q * 1.9f, x + q * 0.55f, y - q * 0.75f, p);
        c.drawRect(x - q * 0.55f, y + q * 0.75f, x + q * 0.55f, y + q * 1.9f, p);
        p.setColor(Ui.TEXT);
        c.drawCircle(x, y, q * 0.72f, p);
        c.restore();
    }

    /** A slot pressed in the shell, printed dots under what is played, a ribbed key that slides in it. */
    static void slot(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour) {
        float hi = Math.min(h * 0.55f, bar * 3.4f), y = top + h / 2, r = hi * 0.36f, key = hi * 1.9f, at = l + key / 2 + (w - key) * value;
        int low = Ui.TRACK | 0xFF000000;
        p.setColor(Landscape.mix(low, 0xFFFFFFFF, Ui.isLight ? 0.75f : 0.20f));
        box2.set(l, y - hi / 2 + Math.max(1, bar * 0.45f), l + w, y + hi / 2 + Math.max(1, bar * 0.45f));
        c.drawRoundRect(box2, r, r, p);
        p.setColor(Landscape.mix(low, 0xFF000000, Ui.isLight ? 0.10f : 0.45f));
        box2.set(l, y - hi / 2, l + w, y + hi / 2);
        c.drawRoundRect(box2, r, r, p);
        float d = hi / 3.1f;
        for (float x = l + r + d * 0.3f; x < at; x += d) for (int j = -1; j <= 1; j++) {
            p.setColor(Landscape.mix(low, colour, 0.35f + 0.65f * (x - l) / Math.max(1, at - l)));
            c.drawCircle(x + (j == 0 ? d / 2 : 0), y + j * d * 0.86f, d * (0.24f + 0.18f * (x - l) / w), p);
        }
        float kh = hi * 1.72f;
        p.setColor(0x4D000000);
        box2.set(at - key / 2, y - kh / 2 + bar * 0.7f, at + key / 2, y + kh / 2 + bar * 0.7f);
        c.drawRoundRect(box2, r, r, p);
        box2.set(at - key / 2, y - kh / 2, at + key / 2, y + kh / 2);
        p.setColor(0xFF000000);
        p.setShader(new android.graphics.LinearGradient(0, y - kh / 2, 0, y + kh / 2, new int[] { Landscape.mix(colour, 0xFFFFFFFF, 0.55f), colour, Landscape.mix(colour, 0xFF000000, 0.32f) }, new float[] { 0, 0.22f, 1 }, android.graphics.Shader.TileMode.CLAMP));
        c.drawRoundRect(box2, r, r, p);
        p.setShader(null);
        for (int i = -1; i <= 1; i++) { p.setColor(Landscape.mix(colour, 0xFF000000, 0.50f)); c.drawRect(at + i * key * 0.20f - bar * 0.22f, y - kh * 0.26f, at + i * key * 0.20f + bar * 0.22f, y + kh * 0.26f, p); }
    }

    /** The scale of a rev counter laid flat: its end hatched in red, a needle that leans as the speed comes. */
    static void revs(Canvas c, Paint p, float l, float top, float w, float h, float bar, float value, int colour) {
        float hi = Math.min(h, bar * 7.6f), y = top + h / 2 + hi * 0.30f, t = Math.max(1, bar * 0.40f), at = l + bar + (w - 2 * bar) * value, red = l + w * 0.86f, lean = hi * 0.30f;
        int n = Math.max(20, Math.round(w / (bar * 3.2f) / 5) * 5);
        for (int i = 0; i <= n; i++) {
            float x = l + (w - t) * i / n, q = hi * (i % 5 == 0 ? 0.40f : 0.20f);
            boolean late = x >= red;
            p.setColor(late ? Landscape.mix(Ui.TRACK | 0xFF000000, colour, x <= at ? 1 : 0.55f) : x <= at ? Ui.TEXT : Ui.TEXT_3);
            c.drawRect(x, y - q, x + (i % 5 == 0 ? t * 1.7f : t), y, p);
        }
        p.setColor(Ui.TRACK);
        c.drawRect(l, y + t, red, y + t + bar * 0.9f, p);
        p.setColor(Ui.TEXT);
        c.drawRect(l, y + t, Math.min(at, red), y + t + bar * 0.9f, p);
        for (float x = red; x < l + w - bar * 0.2f; x += bar * 1.5f) { p.setColor(x <= at ? colour : Landscape.mix(Ui.TRACK | 0xFF000000, colour, 0.55f)); slab(c, p, x, Math.min(l + w, x + bar * 0.85f), y + t, bar * 0.9f, bar * 0.45f); }
        p.setColor(0x40000000);
        slab(c, p, at - bar * 0.32f + bar * 0.4f, at + bar * 0.32f + bar * 0.4f, y - hi * 0.76f, hi, lean * 0.5f);
        p.setColor(colour);
        slab(c, p, at - bar * 0.36f, at + bar * 0.36f, y - hi * 0.80f, hi * 1.02f, lean * 0.5f);
        p.setColor(Ui.TEXT);
        c.drawCircle(at + lean * 0.06f, y + t + bar * 0.45f, bar * 1.05f, p);
        p.setColor(colour);
        c.drawCircle(at + lean * 0.06f, y + t + bar * 0.45f, bar * 0.52f, p);
    }

    /** The whole wave in this box; its bars are that wide; from is a time in seconds when it breathes, else 0; lift: 1 while it plays, 0 when it doesn't. */
    static void draw(Canvas c, Paint p, RectF box, float l, float top, float w, float h, float bar, float value, int seed, int colour, float from, float lift) {
        draw(c, p, box, Ui.theme.trace(), l, top, w, h, bar, value, seed, colour, from, lift);
    }

    static void draw(Canvas c, Paint p, RectF box, int trace, float l, float top, float w, float h, float bar, float value, int seed, int colour, float from, float lift) {
        switch (trace) {
            case Theme.WAVY: wavy(c, p, l, top + h / 2, w, bar, value, colour, from, lift); return;
            case Theme.RULER: ruler(c, p, l, top, w, h, bar, value, colour); return;
            case Theme.INK: ink(c, p, l, top + h / 2, w, bar, value, seed, colour); return;
            case Theme.LAMPS: lamps(c, p, l, top, w, h, bar, value, colour); return;
            case Theme.GARLAND: garland(c, p, l, top, w, h, bar, value, colour, from); return;
            case Theme.NEEDLE: needle(c, p, l, top, w, h, bar, value, colour); return;
            case Theme.MEASURE: measure(c, p, l, top, w, h, bar, value, colour); return;
            case Theme.SEGMENTS: segments(c, p, l, top, w, h, bar, value, colour); return;
            case Theme.LANE: lane(c, p, l, top, w, h, bar, value, colour); return;
            case Theme.TUBE: tube(c, p, l, top, w, h, bar, value, colour); return;
            case Theme.STAGE: stage(c, p, l, top, w, h, bar, value, seed, colour); return;
            case Theme.TAPE: tape(c, p, l, top, w, h, bar, value, colour); return;
            case Theme.BEAMS: beams(c, p, l, top, w, h, bar, value, colour); return;
            case Theme.SECTORS: sectors(c, p, l, top, w, h, bar, value, seed, colour); return;
            case Theme.STRIPES: stripes(c, p, l, top, w, h, bar, value, colour); return;
            case Theme.PIXELS: pixels(c, p, l, top, w, h, bar, value, colour); return;
            case Theme.PRESSURE: pressure(c, p, l, top, w, h, bar, value, colour); return;
            case Theme.EQUALIZER: equalizer(c, p, l, top, w, h, bar, value, seed, colour, from); return;
            case Theme.CURVE: curve(c, p, l, top, w, h, bar, value, colour); return;
            case Theme.PULSE: pulse(c, p, l, top, w, h, bar, value, colour); return;
            case Theme.BLADES: blades(c, p, l, top, w, h, bar, value, colour); return;
            case Theme.STEPS: keys(c, p, l, top, w, h, bar, value, from); return;
            case Theme.BATONS: batons(c, p, l, top, w, h, bar, value, colour); return;
            case Theme.SHEEN: sheen(c, p, l, top, w, h, bar, value, colour); return;
            case Theme.CELLS: cells(c, p, l, top, w, h, bar, value, colour); return;
            case Theme.ORBIT: orbit(c, p, l, top, w, h, bar, value, colour); return;
            case Theme.SLOT: slot(c, p, l, top, w, h, bar, value, colour); return;
            case Theme.REVS: revs(c, p, l, top, w, h, bar, value, colour); return;
        }
        boolean dots = trace == Theme.DOTS;
        float step = bar * (dots ? 1.7f : 1.9f);
        int n = Math.max(1, (int) ((w + step - bar) / step)), rows = Math.max(1, (int) ((h + step - bar) / step)) - 1 | 1;
        for (int i = 0; i < n; i++) {
            float k = height(seed, i), x = l + i * step;
            if (from > 0) k *= 0.82f + 0.24f * (float) Math.sin(from * (3.1f + i % 5 * 0.7f) + i * 1.3f);
            // the bar being played fills little by little
            p.setColor(Landscape.mix(Ui.TEXT_3, colour, Math.max(0, Math.min(1, value * n - i))));
            if (dots) {
                int lit = Math.round((rows - 1) / 2f * Math.min(1, k));
                for (int j = -lit; j <= lit; j++) c.drawCircle(x + bar / 2, top + h / 2 + j * step, bar / 2, p);
            } else {
                float t = Math.max(bar, h * Math.min(1, k));
                box.set(x, top + (h - t) / 2, x + bar, top + (h + t) / 2);
                c.drawRoundRect(box, bar / 2, bar / 2, p);
            }
        }
    }

    @Override protected void onDraw(Canvas c) {
        // the dots keep still: they would jump from one row to the next
        boolean wavy = Ui.theme.trace() == Theme.WAVY, move = playing && (wavy || Ui.theme.trace() == Theme.BARS || Ui.theme.trace() == Theme.GARLAND || Ui.theme.trace() == Theme.EQUALIZER || Ui.theme.trace() == Theme.STEPS) && Motion.ambient() && m.resumed && m.atHome();
        float to = playing ? 1 : 0;
        lift = lift < 0 || !Motion.on() ? to : lift + Math.max(-0.12f, Math.min(0.12f, to - lift));
        draw(c, p, box, 0, 0, getWidth(), getHeight(), Math.max(2, Ui.u(Ui.theme.trace() == Theme.DOTS ? 4 : 3)), value, seed, colour, move || wavy && lift > 0 && lift != to ? SystemClock.uptimeMillis() % 1000000 / 1000f : 0, lift);
        if (move || wavy && lift != to) postInvalidateDelayed(wavy ? 33 : 50);
    }
}
