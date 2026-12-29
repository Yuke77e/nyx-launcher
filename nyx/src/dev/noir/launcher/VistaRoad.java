package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.Shader;

/** Sillage: the road under this sky, its cars reduced to the light they leave behind. */
final class VistaRoad extends Vista {
    private static final int[][] DARK = {
        { 0xFF05060A, 0xFF0B0E18, 0xFF2A1E22, 0xFFFFF1DC, 0xFF171A24, 0xFF10121A, 0xFF08090D, 0xFF0C0D12 },
        { 0xFF14121F, 0xFF4A2433, 0xFFE0663A, 0xFFFFD9A0, 0xFF3A2130, 0xFF241722, 0xFF0D0A0F, 0xFF160F14 },
        { 0xFF1C2B42, 0xFF44607F, 0xFFB3BFC4, 0xFFFFF4DC, 0xFF3F5068, 0xFF2B394C, 0xFF12171E, 0xFF1B222B },
        { 0xFF14171C, 0xFF2B3038, 0xFF5E646C, 0xFFD8DBDE, 0xFF343A43, 0xFF242930, 0xFF0F1114, 0xFF17191D } };
    private static final int[][] LIGHT = {
        { 0xFF9AA2B4, 0xFFB6BCC9, 0xFFDDD2CC, 0xFFFFFFFF, 0xFF8890A2, 0xFFA2A8B6, 0xFFE4E2DF, 0xFFC4C5CA },
        { 0xFFB9A9BE, 0xFFEBB69F, 0xFFFFDDB4, 0xFFFF7A3C, 0xFFC49192, 0xFFD6ADA6, 0xFFEFE6DF, 0xFFDCC4B8 },
        { 0xFF9FC0DC, 0xFFC6D9E6, 0xFFF2F0EA, 0xFFFFC05A, 0xFF93A8BC, 0xFFB0BFCC, 0xFFECEAE6, 0xFFCFD3D6 },
        { 0xFFB4B9C0, 0xFFCBCED3, 0xFFE6E6E6, 0xFFFFFFFF, 0xFF9BA1AA, 0xFFB3B8BF, 0xFFE8E7E5, 0xFFCDCFD2 } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }

    @Override void back(Canvas c) {
        sky(c);
        stars(c, tone(0xFFFFFFFF), 0.8f);
        if (seen > 0) {
            glow(c, discX, discY, discR * 6, ink[DISC], 0.50f * seen);
            p.setColor(alpha(ink[DISC], Math.min(1, seen * 1.2f)));
            c.drawCircle(discX, discY, discR * 0.82f, p);
        }
    }

    private float road, foot;

    /** Where a light of this lane is at this distance (0 at the horizon, 1 at the foot of the picture). */
    private float along(float lane, float q) {
        float z = q * q, bend = (1 - q) * (1 - q) * w * 0.10f;
        return road + bend + lane * w * 0.62f * z;
    }

    private Path track(float lane, float from, float to) {
        Path q = new Path();
        for (int i = 0; i <= 26; i++) {
            float a = from + (to - from) * i / 26f, x = along(lane, a), y = hz + (foot - hz) * a;
            if (i == 0) q.moveTo(x, y); else q.lineTo(x, y);
        }
        return q;
    }

    private static final float[] LANES = { -1.35f, -1.02f, -0.88f, -0.52f, -0.40f, 0.26f, 0.38f, 0.66f, 0.80f, 1.12f };

    private int colour(int i) { return i < 5 ? tone(light ? 0xFFF0A030 : 0xFFFFE6BE) : tone(light ? 0xFFDC3628 : 0xFFFF3A30); }

    @Override void front(Canvas c) {
        float end = h * ground;
        road = w * 0.50f;
        foot = end + s * 0.04f;
        Path far = massif(w * 0.34f, hz + s * 0.01f, s * summit(), 1.05f, h + s), mid = skyline(5, hz + s * 0.012f, s * 0.085f, 5.0f, 0.4f, h + s);
        fill(c, far, down(hz - s * 0.28f, hz, ink[LIT], mix(ink[LIT], ink[LOW], 0.35f)));
        fill(c, mid, down(hz - s * 0.09f, hz, ink[HILL], mix(ink[HILL], ink[LOW], 0.16f)));
        p.setColor(0xFFFFFFFF);
        p.setShader(down(hz, foot, mix(ink[WATER], ink[LOW], 0.16f), ink[WATER]));
        c.drawRect(0, hz, w, h + 1, p);
        p.setShader(null);
        // the long exposure: each light a line, its glow on wet ground
        c.save();
        c.clipRect(0, hz - s * 0.005f, w, small ? h : end + s * 0.06f);
        float dim = 0.35f + 0.65f * (1 - day * (light ? 0.35f : 0.5f));
        for (int i = 0; i < LANES.length; i++) {
            Path q = track(LANES[i], 0.03f, 1.05f);
            int k = colour(i);
            for (int j = 0; j < 3; j++) {
                float a = (j == 0 ? 0.10f : j == 1 ? 0.24f : 0.95f) * dim, wide = s * (j == 0 ? 0.030f : j == 1 ? 0.012f : 0.0034f);
                line.setColor(0xFFFFFFFF);
                line.setShader(new LinearGradient(0, hz, 0, foot, alpha(k, a * 0.25f), alpha(j == 2 ? mix(k, 0xFFFFFFFF, light ? 0 : 0.25f) : k, a), Shader.TileMode.CLAMP));
                line.setStrokeWidth(Math.max(1, wide));
                c.drawPath(q, line);
            }
        }
        line.setShader(null);
        c.restore();
        glow(c, road + w * 0.09f, hz, s * 0.30f, tone(light ? 0xFFFFC27A : 0xFFFF8A4A), light ? 0.30f : 0.34f * dim);
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.03f, end + s * 0.06f, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.03f, w, h + 1, p);
        p.setShader(null);
    }

    /** Lights going by: towards us on one side, away on the other. */
    @Override void land(Canvas c, float t) {
        float end = h * ground;
        c.save();
        c.clipRect(0, hz, w, small ? h : end);
        for (int i = 0; i < LANES.length; i += 2) {
            float a = frac(t * (0.16f + 0.08f * hash(i, 31)) + hash(i, 32)), head = i < 5 ? a * 1.3f : 1.15f - a * 1.3f, tail = i < 5 ? head - 0.22f : head + 0.22f;
            float from = Math.max(0.02f, Math.min(head, tail)), to = Math.min(1.1f, Math.max(head, tail));
            if (to <= from) continue;
            line.setColor(alpha(mix(colour(i), 0xFFFFFFFF, light ? 0.1f : 0.55f), 0.85f * Math.min(1, to * 1.6f)));
            line.setStrokeWidth(Math.max(1, s * 0.0072f * to));
            c.drawPath(track(LANES[i], from, to), line);
        }
        c.restore();
    }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        p.setColor(gone ? accent : alpha(ink[INK], 0.20f));
        c.drawRect(b.left, b.top, b.right, b.bottom, p);
    }
}
