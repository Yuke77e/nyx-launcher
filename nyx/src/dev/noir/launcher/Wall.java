package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.Random;

/** The pictures behind the home screens that are drawn at full size (Backdrop does those worked out dot by dot). */
final class Wall {
    /** u: one unit of a 720 px high screen; t: the time, in seconds. */
    static void draw(Canvas c, float w, float h, int kind, int[] hues, int bg, int ink, boolean light, float t) {
        float u = h / 720;
        if (kind == Backdrop.SHAPES) shapes(c, w, h, hues, bg, light, t);
        else if (kind == Backdrop.GRID) grid(c, w, h, u, hues, bg, ink, light, t);
        else leaves(c, w, h, hues, bg, light, t);
    }

    private static final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), line = new Paint();
    private static final RectF box = new RectF();

    // ------------------------------------------------------------------ soft shapes turning slowly

    /** An outline with so many lobes, one unit in radius: a flower, a cookie, a rounded square. */
    static Path lobes(int n, float depth) {
        Path p = new Path();
        for (int i = 0; i <= 240; i++) {
            double a = Math.PI * 2 * i / 240, r = 1 - depth + depth * Math.cos(n * a);
            if (i == 0) p.moveTo((float) (Math.cos(a) * r), (float) (Math.sin(a) * r)); else p.lineTo((float) (Math.cos(a) * r), (float) (Math.sin(a) * r));
        }
        p.close();
        return p;
    }

    private static Path pill() { Path p = new Path(); p.addRoundRect(new RectF(-1, -0.44f, 1, 0.44f), 0.44f, 0.44f, Path.Direction.CW); return p; }

    private static final Path[] SHAPE = { lobes(12, 0.055f), lobes(4, 0.17f), pill() };
    /** where, in shares of the width and height; how big, in heights; how fast it turns, in degrees a second */
    private static final float[][] AT = { { 0.83f, 0.40f, 0.50f, 2.2f }, { 0.17f, 0.80f, 0.46f, -2.6f }, { 0.47f, 0.10f, 0.40f, 1.6f } };

    private static void shapes(Canvas c, float w, float h, int[] hues, int bg, boolean light, float t) {
        c.drawColor(bg);
        for (int i = 0; i < SHAPE.length; i++) {
            float[] a = AT[i];
            float x = a[0] * w + h * 0.030f * (float) Math.sin(t * 0.11f + i * 1.7f), y = a[1] * h + h * 0.030f * (float) Math.cos(t * 0.09f + i * 2.3f);
            fill.setShader(null);
            fill.setColor(hues[i % hues.length] & 0xFFFFFF | (light ? 0x66000000 : 0x3D000000));
            c.save();
            c.translate(x, y);
            c.rotate(i * 23 + a[3] * t);
            c.scale(a[2] * h, a[2] * h);
            c.drawPath(SHAPE[i], fill);
            c.restore();
        }
    }

    // ------------------------------------------------------------------ squared paper, with signals running along its lines

    private static final int PULSES = 7;

    private static void grid(Canvas c, float w, float h, float u, int[] hues, int bg, int ink, boolean light, float t) {
        c.drawColor(bg);
        float step = 48 * u, thin = Math.max(1, Math.round(u));
        int cols = (int) (w / step) + 1, rows = (int) (h / step) + 1;
        fill.setShader(null);
        line.setShader(null);
        line.setColor(ink & 0xFFFFFF | (light ? 0x14000000 : 0x12000000));
        for (int i = 0; i <= cols; i++) c.drawRect(i * step, 0, i * step + thin, h, line);
        for (int j = 0; j <= rows; j++) c.drawRect(0, j * step, w, j * step + thin, line);
        // a small cross where every other line meets
        line.setColor(ink & 0xFFFFFF | (light ? 0x4D000000 : 0x42000000));
        float arm = 4 * u;
        for (int i = 0; i <= cols; i += 2) for (int j = 0; j <= rows; j += 2) {
            c.drawRect(i * step - arm, j * step, i * step + arm + thin, j * step + thin, line);
            c.drawRect(i * step, j * step - arm, i * step + thin, j * step + arm + thin, line);
        }
        for (int i = 0; i < PULSES; i++) {
            boolean across = i % 2 == 0;
            float length = across ? w : h, tail = step * 3.4f, speed = (52 + i * 37 % 60) * u, trip = length + tail * 2.5f, run = t * speed + i * 0.37f * trip;
            int turn = (int) Math.floor(run / trip), lines = across ? rows : cols;
            // another line each time, the other way round every second time
            float head = run - turn * trip, at = ((i * 5 + turn * 7 + 2) % Math.max(1, lines)) * step + thin / 2;
            boolean back = (turn + i) % 2 != 0;
            float from = back ? length - head + tail : head - tail, to = back ? length - head : head;
            int hue = hues[i % hues.length];
            line.setShader(across ? new LinearGradient(from, 0, to, 0, hue & 0xFFFFFF, hue, Shader.TileMode.CLAMP) : new LinearGradient(0, from, 0, to, hue & 0xFFFFFF, hue, Shader.TileMode.CLAMP));
            float half = Math.max(1, 1.1f * u), a = Math.min(from, to), b = Math.max(from, to);
            if (across) c.drawRect(a, at - half, b, at + half, line); else c.drawRect(at - half, a, at + half, b, line);
            line.setShader(null);
            line.setColor(hue);
            float dot = 2.6f * u;
            if (across) c.drawRect(to - dot, at - dot, to + dot, at + dot, line); else c.drawRect(at - dot, to - dot, at + dot, to + dot, line);
        }
    }

    // ------------------------------------------------------------------ paper by a window, with the shadow of leaves on it

    private static Bitmap near, far, pane;

    /** Softens a picture of one channel, in place. */
    private static void blur(float[] v, int n, int r) {
        float[] q = new float[n * n];
        for (int pass = 0; pass < 3; pass++) for (int way = 0; way < 2; way++) {
            for (int j = 0; j < n; j++) {
                float sum = 0;
                for (int i = -r; i < n; i++) {
                    if (i + r < n) sum += v[way == 0 ? j * n + i + r : (i + r) * n + j];
                    if (i - r - 1 >= 0) sum -= v[way == 0 ? j * n + i - r - 1 : (i - r - 1) * n + j];
                    if (i >= 0) q[way == 0 ? j * n + i : i * n + j] = sum / (2 * r + 1);
                }
            }
            System.arraycopy(q, 0, v, 0, v.length);
        }
    }

    private static Bitmap soft(Bitmap b, int r) {
        int n = b.getWidth();
        int[] px = new int[n * n];
        b.getPixels(px, 0, n, 0, 0, n, n);
        float[] v = new float[n * n];
        for (int i = 0; i < v.length; i++) v[i] = px[i] >>> 24;
        blur(v, n, r);
        for (int i = 0; i < v.length; i++) px[i] = Math.min(255, Math.round(v[i])) << 24 | 0xFFFFFF;
        b.setPixels(px, 0, n, 0, 0, n, n);
        return b;
    }

    /** One branch, its foot at the middle of the left side. */
    private static Bitmap branch(int seed, int leaves, float size, int r) {
        int n = 256;
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFFFFFFF);
        Random q = new Random(seed);
        float x = -4, y = n * 0.5f, a = -0.10f;
        Path leaf = new Path();
        for (int i = 0; i < leaves; i++) {
            float k = i / (float) leaves, len = n * 0.80f / leaves, nx = x + len * (float) Math.cos(a), ny = y + len * (float) Math.sin(a);
            p.setStrokeWidth(4.5f * (1 - k) + 1);
            c.drawLine(x, y, nx, ny, p);
            x = nx; y = ny;
            a += 0.055f + (q.nextFloat() - 0.5f) * 0.16f;
            for (int s = -1; s <= 1; s += 2) {
                float l = n * size * (0.75f + 0.5f * q.nextFloat()) * (1 - 0.35f * k), wide = l * (0.30f + 0.08f * q.nextFloat());
                leaf.reset();
                leaf.moveTo(0, 0);
                leaf.cubicTo(l * 0.25f, -wide, l * 0.72f, -wide * 0.8f, l, 0);
                leaf.cubicTo(l * 0.72f, wide * 0.8f, l * 0.25f, wide, 0, 0);
                c.save();
                c.translate(x, y);
                c.rotate((float) Math.toDegrees(a) + s * (38 + 24 * q.nextFloat()));
                c.drawPath(leaf, p);
                c.restore();
            }
        }
        return soft(b, r);
    }

    /** The light of a window with six panes. */
    private static Bitmap window() {
        int n = 128;
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFFFFFFFF);
        for (int i = 0; i < 3; i++) for (int j = 0; j < 2; j++) c.drawRect(12 + i * 36, 12 + j * 54, 12 + i * 36 + 32, 12 + j * 54 + 50, p);
        return soft(b, 2);
    }

    /** foot of each branch (shares of the width and height), length in heights, direction, how much it sways, which picture */
    private static final float[][] BRANCH = { { 1.02f, -0.02f, 1.10f, 150, 2.4f, 0 }, { 0.60f, -0.06f, 0.80f, 96, 3.0f, 1 }, { 1.03f, 0.62f, 0.86f, 196, 2.0f, 1 }, { 0.22f, 1.06f, 0.78f, -62, 2.6f, 0 } };
    private static final Matrix m = new Matrix();

    private static void leaves(Canvas c, float w, float h, int[] hues, int bg, boolean light, float t) {
        if (near == null) { near = branch(3, 8, 0.23f, 2); far = branch(11, 11, 0.17f, 5); pane = window(); }
        c.drawColor(bg);
        fill.setShader(null);
        int sun = hues[0];
        // the window, slanted across the wall
        fill.setColorFilter(new android.graphics.PorterDuffColorFilter(sun, android.graphics.PorterDuff.Mode.SRC_IN));
        fill.setAlpha(light ? 0xD9 : 0x57);
        m.setPolyToPoly(new float[] { 0, 0, 128, 0, 128, 128, 0, 128 }, 0, new float[] { w * 0.30f, -h * 0.16f, w * 1.10f, -h * 0.40f, w * 0.96f, h * 1.14f, w * 0.12f, h * 1.22f }, 0, 4);
        c.drawBitmap(pane, m, fill);
        fill.setColorFilter(new android.graphics.PorterDuffColorFilter(light ? Landscape.mix(bg, hues[1], 0.72f) : Landscape.mix(bg, 0xFF000000, 0.35f), android.graphics.PorterDuff.Mode.SRC_IN));
        for (int i = 0; i < BRANCH.length; i++) {
            float[] b = BRANCH[i];
            float gust = 0.6f + 0.4f * (float) Math.sin(t * 0.17f + i), sway = b[4] * gust * ((float) Math.sin(t * 0.62f + i * 1.9f) + 0.35f * (float) Math.sin(t * 1.47f + i * 0.7f)), k = b[2] * h / 256;
            fill.setAlpha(Math.round((light ? 0x46 : 0xB8) * (b[5] == 0 ? 1 : 0.72f)));
            m.setTranslate(0, -128);
            m.postScale(k, k * (1 + 0.012f * sway));
            m.postRotate(b[3] + sway);
            m.postTranslate(b[0] * w, b[1] * h);
            c.drawBitmap(b[5] == 0 ? near : far, m, fill);
        }
        fill.setColorFilter(null);
        fill.setAlpha(255);
    }

    // ------------------------------------------------------------------ matter

    /** The grain of paper: a fine noise and a few fibres. */
    static BitmapShader paper(boolean light, int fibre) {
        int n = 256;
        int[] q = new int[n * n];
        Random r = new Random(9);
        for (int i = 0; i < q.length; i++) { float g = (r.nextFloat() + r.nextFloat() - 1) * (light ? 15 : 9); q[i] = Math.round(Math.abs(g)) << 24 | (g > 0 ? 0xFFFFFF : light ? fibre : 0); }
        Bitmap b = Bitmap.createBitmap(q, n, n, Bitmap.Config.ARGB_8888).copy(Bitmap.Config.ARGB_8888, true);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        Path f = new Path();
        for (int i = 0; i < 46; i++) {
            float x = r.nextInt(n), y = r.nextInt(n), a = r.nextFloat() * 6.28f, l = 5 + r.nextInt(12);
            p.setColor((i % 2 == 0 ? 0xFFFFFF : light ? fibre : 0) | (light ? 0x1C000000 : 0x12000000));
            f.reset();
            f.moveTo(x, y);
            f.quadTo(x + l * 0.5f * (float) Math.cos(a + 0.6f), y + l * 0.5f * (float) Math.sin(a + 0.6f), x + l * (float) Math.cos(a), y + l * (float) Math.sin(a));
            c.drawPath(f, p);
        }
        return new BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
    }

    /** Brushed metal: scratches along one direction, each fading at both ends. */
    static BitmapShader brushed(int most) {
        int n = 256;
        float[] v = new float[n * n];
        Random r = new Random(4);
        for (int k = 0; k < 5200; k++) {
            int y = r.nextInt(n), x = r.nextInt(n), l = 24 + r.nextInt(130);
            float a = (r.nextFloat() - 0.5f) * 0.75f;
            for (int i = 0; i < l; i++) v[y * n + (x + i) % n] += a * (float) Math.sin(Math.PI * i / l);
        }
        int[] q = new int[n * n];
        for (int i = 0; i < q.length; i++) q[i] = Math.min(most * 3, Math.round(Math.abs(v[i]) * most)) << 24 | (v[i] > 0 ? 0xFFFFFF : 0);
        return new BitmapShader(Bitmap.createBitmap(q, n, n, Bitmap.Config.ARGB_8888), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
    }

    private Wall() {}
}
