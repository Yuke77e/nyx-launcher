package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Path;
import java.util.Random;

/** Nyx: hairlines on black (or white), and one red sun. */
final class VistaLines extends Vista {
    private static final int[][] DARK = {
        { 0xFF000000, 0xFF000000, 0xFF000000, 0xFFEDEDED, 0xFF7E7E7E, 0xFF4E4E4E, 0xFF1A1A1A, 0xFF5A5A5A },
        { 0xFF000000, 0xFF000000, 0xFF000000, 0xFFFFFFFF, 0xFFC9C9C9, 0xFF6E6E6E, 0xFF242424, 0xFF7C7C7C },
        { 0xFF000000, 0xFF000000, 0xFF000000, 0xFFFFFFFF, 0xFFE4E4E4, 0xFF828282, 0xFF2C2C2C, 0xFF8E8E8E },
        { 0xFF000000, 0xFF000000, 0xFF000000, 0xFFBDBDBD, 0xFF9C9C9C, 0xFF5E5E5E, 0xFF202020, 0xFF6A6A6A } };
    private static final int[][] LIGHT = {
        { 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF3A3A3A, 0xFF8A8A8A, 0xFFB2B2B2, 0xFFE9E9E9, 0xFFADADAD },
        { 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF3A3A3A, 0xFF4A4A4A, 0xFF9C9C9C, 0xFFE4E4E4, 0xFF979797 },
        { 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF3A3A3A, 0xFF2A2A2A, 0xFF8C8C8C, 0xFFE0E0E0, 0xFF878787 },
        { 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF6A6A6A, 0xFF707070, 0xFFA6A6A6, 0xFFE8E8E8, 0xFFA0A0A0 } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }
    @Override int foot() { return pal.card; }
    @Override int shade() { return 0; }

    private float hair() { return Math.max(1, s * 0.0034f); }

    @Override void back(Canvas c) {
        c.drawColor(ink[GROUND]);
        stars(c, ink[INK], 0.85f);
        if (seen <= 0) return;
        if (sun) {
            glow(c, discX, discY, discR * 4.6f, accent, 0.30f * seen);
            p.setColor(alpha(mix(ink[GROUND], accent, Math.min(1, seen * 1.3f)), 1));
            c.drawCircle(discX, discY, discR, p);
        } else {
            Path moon = new Path(), bite = new Path();
            moon.addCircle(discX, discY, discR, Path.Direction.CW);
            bite.addCircle(discX + discR * 0.52f, discY - discR * 0.30f, discR * 0.86f, Path.Direction.CW);
            moon.op(bite, Path.Op.DIFFERENCE);
            p.setColor(alpha(ink[DISC], Math.min(1, seen * 1.2f)));
            c.drawPath(moon, p);
        }
    }

    @Override void front(Canvas c) {
        int g = ink[GROUND];
        // the mountain, and the same line again and again down to the water
        p.setColor(g);
        c.drawPath(shape.mountain, p);
        Matrix m = new Matrix();
        Path q = new Path();
        int n = small ? 4 : 7;
        for (int i = n - 1; i >= 0; i--) {
            float f = 1 - i / (float) n;
            m.setScale(1, f, 0, hz);
            shape.mountain.transform(m, q);
            trace(c, q, alpha(ink[LIT], i == 0 ? 1 : 0.10f + 0.34f * f * f), i == 0 ? hair() * 1.5f : hair());
        }
        p.setColor(g);
        c.drawPath(shape.hills, p);
        trace(c, shape.hills, ink[HILL], hair());
        p.setColor(mix(g, ink[HILL], 0.45f));
        c.drawPath(shape.shoreTrees, p);
        // the lake: level lines, denser far away
        p.setColor(g);
        c.drawRect(0, hz, w, h, p);
        line.setColor(ink[HILL]);
        line.setStrokeWidth(hair());
        c.drawLine(0, hz, w, hz, line);
        Random r = new Random(3);
        float end = h * ground;
        for (int i = 1; i < 15; i++) {
            float z = i / 15f, y = hz + (end - hz) * z * z;
            for (float x = -s * 0.1f * r.nextFloat(); x < w; ) {
                float l = s * (0.05f + 0.24f * r.nextFloat()) * (0.5f + z);
                line.setColor(alpha(ink[WATER], (0.75f - 0.45f * z) * (0.5f + 0.5f * r.nextFloat())));
                c.drawLine(x, y, x + l, y, line);
                x += l + s * (0.03f + 0.22f * r.nextFloat());
            }
        }
        p.setColor(g);
        c.drawPath(shape.point, p);
        trace(c, shape.point, ink[HILL], hair());
        house(c);
        p.setColor(mix(g, ink[HILL], 0.30f));
        c.drawPath(shape.bigTrees, p);
        p.setColor(g);
        c.drawRect(0, end, w, h, p);
    }

    private void house(Canvas c) {
        float x = w - s * 0.375f, b = hz + s * 0.008f, l = s * 0.135f, wall = s * 0.042f, roof = s * 0.040f, gable = s * 0.052f;
        Path q = new Path();
        q.moveTo(x, b); q.lineTo(x, b - wall); q.lineTo(x + gable / 2, b - wall - roof); q.lineTo(x + l - gable * 0.3f, b - wall - roof); q.lineTo(x + l, b - wall); q.lineTo(x + l, b); q.close();
        p.setColor(ink[GROUND]);
        c.drawPath(q, p);
        q.moveTo(x + gable / 2, b - wall - roof); q.lineTo(x + gable, b - wall); q.lineTo(x + gable, b);
        q.moveTo(x + gable, b - wall); q.lineTo(x + l, b - wall);
        trace(c, q, ink[LIT], hair());
        float lamp = Math.max(1 - day, wet(code) || code == 3 ? 0.6f : 0);
        p.setColor(mix(ink[HILL], accent, lamp));
        for (int i = 0; i < 3; i++) { float wx = x + gable + (l - gable) * (0.16f + 0.30f * i); c.drawRect(wx, b - wall * 0.74f, wx + s * 0.012f, b - wall * 0.36f, p); }
    }

    @Override Bitmap cloud(int kind, int[] k) {
        Bitmap b = sheet(kind);
        Path q = puff(kind, b.getWidth(), b.getHeight());
        Canvas c = new Canvas(b);
        p.setColor(k[GROUND]);
        c.drawPath(q, p);
        trace(c, q, k[LIT], Math.max(1, hair() * Math.max(0.5f, detail)));
        p.setShader(null);
        return b;
    }

    @Override int flake() { return light ? ink[DISC] : 0xFFFFFFFF; }

    @Override void land(Canvas c, float t) {
        if (!wet(code) && !snowy(code) && code != 3) {
            int was = ink[DISC];
            if (sun) ink[DISC] = accent;
            glitter(c, t);
            ink[DISC] = was;
        }
        boat(c, t);
    }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float x = b.centerX(), t = Math.max(1, b.width() * 0.16f);
        p.setColor(gone ? accent : ink[HILL]);
        c.drawRect(x - t, b.top, x + t, b.bottom, p);
    }
}
