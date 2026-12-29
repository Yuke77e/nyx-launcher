package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;

/** Carbone: a survey of the place. Levels of the ground in lines, the sun's course with its hours, signals running along. */
final class VistaPlot extends Vista {
    @Override int[][] keys() { return null; }
    @Override boolean clear() { return !page; }
    @Override int shade() { return 0; }
    @Override float round() { return 0; }

    private static final int ROWS = 17;
    /** the levels, for the signal that runs along one of them */
    private float[][] level;
    private float step;

    @Override int[] inks() {
        float d = daylight(hour, rise, set), bad = code == 3 || foggy() || wet(code) || snowy(code) ? 0.55f : 0;
        int ground = page ? pal.bg : pal.card, a = mix(accent, pal.text2, bad), b = mix(tone(pal.second), pal.text2, bad);
        int[] c = new int[14];
        c[TOP] = mix(ground, a, light ? 0.05f + 0.13f * d : 0.05f + 0.20f * d);
        c[MID] = mix(ground, a, 0.02f + 0.06f * d);
        c[LOW] = ground;
        c[DISC] = sunlit() ? accent : pal.text;
        c[LIT] = mix(ground, pal.text, 0.55f + 0.35f * d);
        c[HILL] = a; c[TREE] = b; c[WATER] = mix(ground, b, 0.8f);
        c[SHADE] = pal.text3; c[DEEP] = pal.track;
        c[GROUND] = ground;
        c[INK] = pal.text;
        c[CLOUD] = pal.text2; c[CLOUD2] = pal.text3;
        return c;
    }

    private boolean sunlit() { return hour > rise - 0.6f && hour < set + 0.6f; }
    private float hair() { return Math.max(1, s * 0.0028f); }

    @Override void back(Canvas c) {
        if (page) c.drawColor(ink[GROUND]);
        float end = h * ground;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(0, hz, alpha(ink[TOP], 1), alpha(ink[TOP], 0)));
        c.drawRect(0, 0, w, hz, p);
        p.setShader(null);
        line.setStrokeCap(Paint.Cap.BUTT);
        // squared paper
        float q = Ui.u(page ? 40 : 24);
        line.setStrokeWidth(1);
        line.setColor(alpha(ink[INK], light ? 0.07f : 0.06f));
        for (float x = q; x < w; x += q) c.drawLine(x, 0, x, end, line);
        for (float y = q; y < end; y += q) c.drawLine(0, y, w, y, line);
        line.setStrokeWidth(hair());
        if (day < 0.6f && cover < 0.95f) for (int i = 0; i < shape.stars.length; i += 9) {
            float x = shape.stars[i], y = shape.stars[i + 1], r = s * (0.003f + 0.005f * shape.stars[i + 2]);
            line.setColor(alpha(ink[INK], 0.75f * shape.stars[i + 2] * (1 - day / 0.6f) * past(y)));
            c.drawLine(x - r, y, x + r, y, line);
            c.drawLine(x, y - r, x, y + r, line);
        }
        // the course of the day, a mark for each hour
        Path arc = new Path();
        for (int i = 0; i <= 48; i++) { float a = i / 48f; if (i == 0) arc.moveTo(discX(a), discY(a)); else arc.lineTo(discX(a), discY(a)); }
        line.setPathEffect(new DashPathEffect(new float[] { s * 0.008f, s * 0.010f }, 0));
        trace(c, arc, alpha(ink[CLOUD], 0.75f), hair());
        line.setPathEffect(null);
        float long_ = sun ? set - rise : 24 - set + rise;
        for (int i = 1; i < long_; i++) {
            float a = i / long_, x = discX(a), y = discY(a);
            line.setColor(a < way ? ink[DISC] : ink[CLOUD2]);
            c.drawLine(x, y - s * 0.007f, x, y + s * 0.007f, line);
        }
        if (seen > 0) {
            int col = alpha(ink[DISC], Math.min(1, 0.35f + seen));
            float r = discR * 0.62f;
            // sights
            line.setColor(alpha(ink[DISC], 0.35f));
            c.drawLine(discX, discY + r * 1.6f, discX, hz, line);
            c.drawLine(discX - r * 3, discY, discX - r * 1.6f, discY, line);
            c.drawLine(discX + r * 1.6f, discY, discX + r * 3, discY, line);
            c.drawLine(discX, discY - r * 3, discX, discY - r * 1.6f, line);
            p.setColor(ink[GROUND]);
            c.drawCircle(discX, discY, r * 1.35f, p);
            Path ring = new Path();
            ring.addCircle(discX, discY, r * 1.35f, Path.Direction.CW);
            trace(c, ring, col, hair() * 1.6f);
            p.setColor(col);
            if (sun) c.drawCircle(discX, discY, r * 0.80f, p);
            else c.drawArc(new android.graphics.RectF(discX - r * 0.86f, discY - r * 0.86f, discX + r * 0.86f, discY + r * 0.86f), 90, 180, true, p);
        }
        line.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override void front(Canvas c) {
        float end = h * ground, top = hz - s * 0.02f;
        step = Math.max(2, s * 0.010f);
        int n = (int) (w / step) + 3, rows = small ? 9 : ROWS;
        level = new float[rows][n];
        float peak = w * 0.36f;
        Paint hole = new Paint();
        hole.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        line.setStrokeJoin(Paint.Join.ROUND);
        for (int j = 0; j < rows; j++) {
            float z = j / (rows - 1f), base = top + (end - top) * (0.02f + 0.94f * z), tall = s * ((small ? 0.29f : w > h * 1.4f ? 0.25f : 0.21f) * (1 - z) * (1 - z) + 0.012f);
            Path q = new Path(), under;
            for (int i = 0; i < n; i++) {
                float x = (i - 1) * step, a = massif((x - peak - s * 0.10f * z) / s), rough = ridge(x / s * 11, j + 60, 0.6f);
                float y = level[j][i] = base - tall * (a * (0.80f + 0.22f * rough) + 0.07f * rough);
                if (i == 0) q.moveTo(x, y); else q.lineTo(x, y);
            }
            under = new Path(q);
            under.lineTo(w + step * 2, h); under.lineTo(-step, h); under.close();
            c.drawPath(under, hole);
            if (j == 0) { open = new Path(q); open.lineTo(w + step * 2, -h); open.lineTo(-step, -h); open.close(); }
            if (page) { p.setColor(ink[GROUND]); c.drawPath(under, p); }
            // blue where it is high
            line.setShader(new LinearGradient(peak - s * 0.55f, 0, peak + s * 0.60f, 0, new int[] { alpha(ink[SHADE], 0.55f), ink[HILL], ink[TREE], alpha(ink[SHADE], 0.55f) }, new float[] { 0, 0.42f, 0.66f, 1 }, Shader.TileMode.CLAMP));
            line.setStrokeWidth(hair() * (j == 0 ? 1.7f : 1.1f));
            line.setColor(0xFFFFFFFF);
            line.setAlpha(Math.round(255 * (j == 0 ? 1 : 0.85f - 0.55f * z)));
            c.drawPath(q, line);
            line.setShader(null);
            line.setAlpha(255);
        }
        if (small) return;
        c.drawRect(0, end, w, h, hole);
        if (page) { p.setColor(ink[GROUND]); c.drawRect(0, end, w, h, p); }
        line.setColor(alpha(ink[INK], 0.18f));
        line.setStrokeWidth(1);
        c.drawLine(0, end, w, end, line);
    }

    /** A signal now and then along a level. */
    @Override void land(Canvas c, float t) {
        if (level == null) return;
        for (int s0 = 0; s0 < 2; s0++) {
            float a = t / 5.5f + s0 * 0.47f, q = frac(a) * 1.25f;
            int turn = (int) Math.floor(a), j = (int) (hash(turn * 3 + s0, 35) * level.length * 0.8f), n = level[j].length, head = (int) (q * n), tail = Math.max(4, n / 9);
            line.setStrokeWidth(hair() * 2.2f);
            for (int i = Math.max(1, head - tail); i < Math.min(n, head); i++) {
                line.setColor(alpha(s0 == 0 ? ink[HILL] : ink[TREE], 1 - (head - i) / (float) tail));
                c.drawLine((i - 2) * step, level[j][i - 1], (i - 1) * step, level[j][i], line);
            }
            if (head < n && head > 0) { p.setColor(ink[INK]); float r = s * 0.0055f, x = (head - 1) * step, y = level[j][head]; c.drawRect(x - r, y - r, x + r, y + r, p); }
        }
    }

    private Path open;

    /** Rows of dashes, the longest at the foot, behind the ground. */
    @Override void clouds(Canvas c, float t) {
        int n = code == 0 ? 0 : Math.round((1 + 6 * cover) * Math.max(1, w / s * 0.75f));
        if (n == 0 || open == null) return;
        c.save();
        c.clipPath(open);
        float th = Math.max(1, s * 0.0050f);
        for (int i = 0; i < n; i++) {
            float size = s * (0.22f + 0.20f * hash(i, 1)) * (cover >= 1 ? 1.35f : 1), gap = s * 0.0165f;
            int rows = 4 + (int) (3 * hash(i, 6));
            float x = frac(hash(i, 2) * 0.35f + i / (float) n + t * (0.0016f + 0.0016f * hash(i, 3))) * (w + size * 2) - size, y = hz * (small ? 0.62f + 0.14f * hash(i, 4) : cover >= 1 ? 0.42f + 0.24f * hash(i, 4) : 0.50f + 0.22f * hash(i, 4));
            for (int j = 0; j < rows; j++) {
                float a = (j + 1f) / rows, half = size * 0.5f * (j == rows - 1 ? 1 : (float) Math.sqrt(a) * (0.62f + 0.30f * hash(i * 5 + j, 36))), off = j == rows - 1 ? 0 : (hash(i * 5 + j, 37) - 0.5f) * size * 0.14f, top = Math.round(y + j * gap);
                p.setColor(alpha(j == rows - 1 ? ink[LIT] : ink[CLOUD], (0.30f + 0.45f * a) * past(top)));
                c.drawRect(x + size / 2 + off - half, top, x + size / 2 + off + half, top + th, p);
            }
        }
        c.restore();
    }

    @Override Bitmap cloud(int kind, int[] k) { return null; }

    @Override void mist(Canvas c, float t) {
        for (int j = 0; j < 9; j++) {
            float y = hz - s * 0.14f + s * 0.036f * j, l = s * (0.10f + 0.08f * hash(j, 38)), gap = l * 0.55f, x = -frac(t * 0.02f * (1 + hash(j, 39)) + hash(j, 40)) * (l + gap);
            p.setColor(alpha(ink[CLOUD], 0.55f));
            for (; x < w; x += l + gap) c.drawRect(x, y, x + l, y + Math.max(1, s * 0.0045f), p);
        }
    }

    @Override void rain(Canvas c, float t) {
        int n = Math.round((24 + 60 * fall(code)) * Math.min(2.2f, w / s));
        float g = h * ground, col = s * 0.0145f;
        line.setStrokeCap(Paint.Cap.BUTT);
        line.setStrokeWidth(hair() * 1.3f);
        for (int i = 0; i < n; i++) {
            float z = hash(i, 11), a = hash(i, 12) + t * (0.8f + 0.6f * z), y = frac(a) * g, x = (float) Math.floor(hash(i + (int) Math.floor(a) * 13, 13) * w / col) * col, l = s * (0.020f + 0.034f * z);
            line.setColor(alpha(i % 4 == 0 ? pal.text : accent, (0.40f + 0.55f * z) * past(y)));
            c.drawLine(x, y - l, x, y, line);
        }
        line.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override void snow(Canvas c, float t) {
        int n = Math.round((26 + 44 * fall(code)) * Math.min(2.2f, w / s));
        line.setStrokeWidth(hair() * 1.2f);
        for (int i = 0; i < n; i++) {
            float z = hash(i, 18), y = frac(hash(i, 19) + t * (0.05f + 0.05f * z)) * h * ground, x = hash(i, 20) * w, r = s * (0.004f + 0.006f * z);
            line.setColor(alpha(ink[INK], (0.45f + 0.5f * z) * past(y)));
            c.drawLine(x - r, y, x + r, y, line);
            c.drawLine(x, y - r, x, y + r, line);
        }
    }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        p.setColor(gone ? accent : alpha(ink[INK], 0.24f));
        c.drawRect(b.left, b.top, b.right, b.bottom, p);
    }
}
