package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.Path;

/** Cockpit: the profile of a mountain pass in upright bars, the sun a round instrument; the bar under it is red. */
final class VistaPass extends Vista {
    private static final int[][] DARK = {
        { 0xFF08090B, 0xFF0F1115, 0xFF1D2128, 0xFFF4F6FA, 0xFF4C525C, 0xFF7E858F, 0xFFC4C9D1, 0xFFFF2A38 },
        { 0xFF130D10, 0xFF46222A, 0xFFC4583F, 0xFFFFE2B4, 0xFF5A4548, 0xFF8E7674, 0xFFD6C2BA, 0xFFFF3A34 },
        { 0xFF1B2C3A, 0xFF476274, 0xFFA3B4BC, 0xFFFFF6DE, 0xFF5D6D78, 0xFF98A5AD, 0xFFE4E9EC, 0xFFFF2A38 },
        { 0xFF16191D, 0xFF2D3238, 0xFF575E66, 0xFFE4E7EB, 0xFF454B53, 0xFF717880, 0xFFAEB4BB, 0xFFE05560 } };
    private static final int[][] LIGHT = {
        { 0xFFA8AEB8, 0xFFC2C7CE, 0xFFE2E5E9, 0xFFFFFFFF, 0xFFA9B0B9, 0xFF757D88, 0xFF3A4048, 0xFFD5001C },
        { 0xFFC2AAB0, 0xFFEDBBA8, 0xFFFCE5CC, 0xFFF27A38, 0xFFC0A8A6, 0xFF8C7678, 0xFF4A3C40, 0xFFD5001C },
        { 0xFF9EC2DC, 0xFFC7DCE7, 0xFFF4F5F3, 0xFFF6AE3C, 0xFFACBBC6, 0xFF74828E, 0xFF38424C, 0xFFD5001C },
        { 0xFFAEB3BA, 0xFFC6CACF, 0xFFE3E5E8, 0xFFFFFFFF, 0xFFAEB3BA, 0xFF7E848C, 0xFF454B53, 0xFFB43A46 } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }

    @Override void back(Canvas c) {
        sky(c);
        stars(c, 0xFFFFFFFF, 0.6f);
        if (seen <= 0) return;
        float a = Math.min(1, seen * 1.2f), r = discR * 0.78f;
        glow(c, discX, discY, discR * 4.6f, ink[DISC], (light ? 0.42f : 0.32f) * seen);
        p.setColor(alpha(ink[DISC], a));
        c.drawCircle(discX, discY, r, p);
        // the marks of an instrument around it, the way the day has gone in red
        float gone = Math.max(0, Math.min(1, way));
        for (int i = 0; i <= 24; i++) {
            double g = Math.toRadians(-130 + 260.0 * i / 24);
            boolean big = i % 4 == 0, on = i / 24f <= gone;
            float x = (float) Math.sin(g), y = -(float) Math.cos(g);
            line.setColor(alpha(on ? ink[WATER] : ink[INK], (on ? 1 : 0.42f) * a));
            line.setStrokeWidth(Math.max(1, s * (big ? 0.0046f : 0.0026f)));
            c.drawLine(discX + x * r * (big ? 1.30f : 1.40f), discY + y * r * (big ? 1.30f : 1.40f), discX + x * r * 1.56f, discY + y * r * 1.56f, line);
        }
    }

    /** Height of the road at x, for the far range or the near one. */
    private float road(int row, float x) {
        float a = x / s, m = row == 0 ? 0.20f * ridge(a * 1.9f + 0.6f, 27, 0.45f) + 0.02f : 0.175f * massif((x - w * 0.60f) / s * 1.15f) + 0.045f * ridge(a * 3.1f, 14, 0.3f);
        return hz + s * (row == 0 ? 0.015f : 0.100f) - s * m;
    }

    private void bars(Canvas c, int row, int colour, float step, float wide, float foot, float t) {
        int n = (int) Math.ceil(w / step) + 1, here = (int) (discX / step);
        for (int i = 0; i < n; i++) {
            float x = i * step + (step - wide) / 2, y = road(row, x + wide / 2);
            boolean red = row == 1 && i == here;
            // the light comes from where the sun stands
            float d = (x - discX) / (s * 0.45f), near = (float) Math.exp(-d * d) * seen;
            int col = red ? ink[WATER] : mix(colour, light ? 0xFF000000 : 0xFFFFFFFF, (row == 1 ? 0.24f : 0.12f) * near);
            p.setColor(0xFFFFFFFF);
            p.setShader(down(y, foot, col, alpha(col, red ? 0.30f : row == 0 ? 0.10f : 0.16f)));
            box.set(x, y, x + wide, foot + wide);
            c.drawRoundRect(box, wide / 2, wide / 2, p);
        }
        p.setShader(null);
    }

    @Override void front(Canvas c) {
        float end = small ? h : h * ground - s * 0.012f, q = s * 0.0150f;
        // the far range, seen through the near one
        fill(c, range(0, true), down(hz - s * 0.18f, hz + s * 0.10f, alpha(mix(ink[LIT], ink[LOW], 0.35f), light ? 0.55f : 0.60f), alpha(ink[LIT], 0)));
        bars(c, 0, ink[LIT], q, Math.max(1, q * 0.34f), hz + s * 0.10f, 0);
        // the ground the near one stands on
        fill(c, range(1, true), down(hz - s * 0.10f, end, alpha(mix(ink[LOW], light ? 0xFFFFFFFF : ink[TOP], light ? 0.5f : 0.8f), 0.94f), light ? mix(ink[LOW], 0xFFFFFFFF, 0.6f) : ink[TOP]));
        bars(c, 1, ink[TREE], q, Math.max(1.4f, q * 0.46f), end, 0);
        trace(c, range(1, false), alpha(ink[TREE], light ? 0.55f : 0.70f), Math.max(1, s * 0.0030f));
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.05f, end, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.05f, w, h + 1, p);
        p.setShader(null);
    }

    private Path range(int row, boolean closed) {
        Path o = new Path();
        float step = Math.max(2, s * 0.010f);
        for (float x = -step; x <= w + step * 2; x += step) { float y = road(row, x) - (closed ? 0 : s * 0.010f); if (x == -step) o.moveTo(x, y); else o.lineTo(x, y); }
        if (closed) { o.lineTo(w + step * 2, h + s); o.lineTo(-step, h + s); o.close(); }
        return o;
    }

    /** The lamps of a car over the pass, and its rear lights once it is past the top. */
    @Override void land(Canvas c, float t) {
        if (snowy(code)) return;
        for (int k = 0; k < 2; k++) {
            float q = frac(t * 0.030f + 0.5f * k), x = w * (-0.06f + 1.12f * (k == 0 ? q : 1 - q)), y = road(1, x) - s * 0.010f, a = Math.min(1, Math.min(q, 1 - q) * 10);
            int col = k == 0 ? light ? 0xFFFFB03A : 0xFFFFF2DC : ink[WATER];
            p.setColor(alpha(col, 0.25f * a)); c.drawCircle(x, y, s * 0.017f, p);
            p.setColor(alpha(col, a)); c.drawCircle(x, y, s * 0.0056f, p);
        }
    }
}
