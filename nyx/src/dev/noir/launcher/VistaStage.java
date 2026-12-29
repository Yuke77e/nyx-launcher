package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;

/** Rallye: hairpins of gravel up a dry mountain, a car climbing them and the dust it leaves. */
final class VistaStage extends Vista {
    private static final int[][] DARK = {
        { 0xFF0B0D18, 0xFF1B1E2C, 0xFF48404A, 0xFFFFF0D0, 0xFF2A2830, 0xFF201C1E, 0xFF14100E, 0xFF6E5A48 },
        { 0xFF26162A, 0xFF7D3334, 0xFFF58A3C, 0xFFFFDC96, 0xFF6A3A36, 0xFF46291F, 0xFF1F140E, 0xFFC08250 },
        { 0xFF184566, 0xFF447A90, 0xFFEBCB98, 0xFFFFF2CC, 0xFF9A8878, 0xFF8A6238, 0xFF3C2C1A, 0xFFDDB87E },
        { 0xFF2A2D31, 0xFF4F5152, 0xFF96907F, 0xFFE6E0D2, 0xFF5E5A54, 0xFF4B4034, 0xFF241E18, 0xFF93836C } };
    private static final int[][] LIGHT = {
        { 0xFFA3A2AE, 0xFFC1BAB6, 0xFFE6DAC4, 0xFFFFFDF4, 0xFFA79E98, 0xFFAF9A80, 0xFFCDBB9E, 0xFFF1E6D0 },
        { 0xFFD8A793, 0xFFF4BE8C, 0xFFFFE0AC, 0xFFF26A22, 0xFFCB9A7E, 0xFFC18F5E, 0xFFD8BB8C, 0xFFF9EACA },
        { 0xFF86BFD2, 0xFFBEDAD4, 0xFFF9EBCA, 0xFFF29A2E, 0xFFBBA48C, 0xFFCB9C64, 0xFFE0C492, 0xFFFBF0D6 },
        { 0xFFB4B1AA, 0xFFCAC6BA, 0xFFE6E0CE, 0xFFFFFFFF, 0xFFA9A298, 0xFFB3A184, 0xFFCFC0A4, 0xFFEFE6D2 } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }
    @Override float round() { return 0.6f; }

    @Override void back(Canvas c) {
        sky(c);
        stars(c, tone(0xFFFFF0D0), 0.8f);
        if (seen <= 0) return;
        glow(c, discX, discY, discR * 5.5f, ink[DISC], (light ? 0.50f : 0.30f) * seen);
        p.setColor(alpha(ink[DISC], Math.min(1, seen * 1.2f)));
        c.drawCircle(discX, discY, discR, p);
    }

    /** the stage, from the foot to the pass, and how it is measured */
    private Path road;
    private PathMeasure way;
    private float low, high;

    /** How wide the road is at this height. */
    private float wide(float y) { return s * (0.006f + 0.026f * Math.max(0, Math.min(1, (y - high) / Math.max(1, low - high)))); }

    /** The outline of the mountain. */
    private float crest(float x, float peak, float tall) {
        float y = (float) Math.pow(Math.max(0, 1 - Math.abs(x - peak) / s / 0.95f), 1.25) + 0.05f * (ridge(x / s * 9, 14, 0.8f) - 0.5f);
        return hz + s * 0.045f - tall * Math.max(0, y);
    }

    @Override void front(Canvas c) {
        float end = h * ground, peak = w * 0.62f, tall = s * summit() * 1.02f, base = small ? h : end;
        fill(c, massif(w * 0.18f, hz + s * 0.01f, s * summit() * 0.70f, 1.2f, h + s), down(hz - s * 0.24f, hz, ink[LIT], mix(ink[LIT], ink[LOW], 0.45f)));
        // the mountain of the stage
        Path m = new Path();
        m.moveTo(-1, h + s); m.lineTo(-1, hz + s * 0.03f);
        for (int i = 0; i <= 60; i++) {
            float x = w * i / 60f;
            m.lineTo(x, crest(x, peak, tall));
        }
        m.lineTo(w + 1, h + s); m.close();
        fill(c, m, down(hz - tall, base, mix(ink[HILL], ink[LOW], 0.16f), mix(ink[HILL], ink[TREE], 0.45f)));
        c.save();
        c.clipPath(m);
        // layers of rock
        line.setStrokeWidth(Math.max(1, s * 0.0022f));
        for (int i = 0; i < 26; i++) { float y = hz - tall + (base - hz + tall) * i / 26f, x = w * hash(i, 31); line.setColor(alpha(i % 2 == 0 ? ink[TREE] : ink[LOW], 0.20f)); c.drawLine(x - s * 0.22f, y + s * 0.02f, x + s * 0.25f, y - s * 0.012f, line); }
        c.restore();
        // the hairpins
        low = base + s * 0.02f; high = hz - tall * 0.80f;
        road = new Path();
        int turns = 7;
        float px = w * 0.02f, py = low;
        road.moveTo(px, py);
        for (int i = 1; i <= turns; i++) {
            float a = i / (float) turns, y = low + (high - low) * (1 - (float) Math.pow(1 - a, 1.35)), reach = s * (0.40f - 0.34f * a) * (small ? 0.9f : 1), x = i == turns ? peak : peak + (i % 2 == 0 ? -1 : 1) * reach + s * 0.03f * (hash(i, 33) - 0.5f);
            float bend = (i % 2 == 0 ? 1 : -1) * s * 0.055f * (1 - a);
            road.cubicTo(px + (i == 1 ? s * 0.15f : -bend * 1.4f), py - (py - y) * (i == 1 ? 0.1f : 0.35f), x - (x - px) * 0.45f, y + (py - y) * 0.45f, x, y);
            px = x; py = y;
        }
        // never over the crest
        way = new PathMeasure(road, false);
        Path held = new Path();
        float[] q0 = new float[2];
        for (int i = 0; i <= 300; i++) {
            way.getPosTan(way.getLength() * i / 300f, q0, null);
            float yy = Math.max(q0[1], crest(q0[0], peak, tall) + wide(q0[1]) * 0.55f + s * 0.004f);
            if (i == 0) held.moveTo(q0[0], yy); else held.lineTo(q0[0], yy);
        }
        road = held;
        way = new PathMeasure(road, false);
        float long_ = way.getLength();
        float[] at = new float[2];
        line.setStrokeCap(Paint.Cap.ROUND);
        for (int pass = 0; pass < 2; pass++) for (int i = 0; i < 260; i++) {
            way.getPosTan(long_ * i / 260f, at, null);
            float x0 = at[0], y0 = at[1];
            way.getPosTan(long_ * (i + 1.3f) / 260f, at, null);
            line.setColor(pass == 0 ? mix(ink[HILL], ink[TREE], 0.75f) : mix(ink[WATER], ink[LOW], 0.10f * i / 260f));
            line.setStrokeWidth(pass == 0 ? wide(y0) * 1.0f + s * 0.004f : wide(y0));
            float down = pass == 0 ? s * 0.0045f : 0;
            c.drawLine(x0, y0 + down, at[0], at[1] + down, line);
        }
        // pines and stones beside it
        for (int i = 0; i < Math.round(30 * w / s); i++) {
            float x = w * hash(i, 34), y = hz + s * 0.02f + (base - hz) * hash(i, 35) - tall * 0.55f * (1 - Math.min(1, Math.abs(x - peak) / (s * 0.6f))) * (0.3f + 0.7f * hash(i, 36)), hi = s * (0.020f + 0.030f * hash(i, 37)) * (0.7f + 0.6f * Math.max(0, (y - hz) / Math.max(1, base - hz)));
            Path q = new Path();
            for (int k = 0; k < 3; k++) { float top = y - hi * (1 - 0.25f * k), f = y - hi * (0.50f - 0.20f * k), r = hi * (0.13f + 0.05f * k); q.moveTo(x, top); q.lineTo(x + r, f); q.lineTo(x - r, f); q.close(); }
            p.setColor(mix(ink[TREE], tone(light ? 0xFF7E7A4A : 0xFF20281A), light ? 0.62f : 0.35f));
            c.drawPath(q, p);
        }
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.03f, end + s * 0.04f, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.03f, w, h + 1, p);
        p.setShader(null);
    }

    @Override void land(Canvas c, float t) {
        if (way == null) return;
        float a = frac(t * 0.036f + 0.18f), long_ = way.getLength(), d = long_ * a;
        float[] at = new float[2], to = new float[2];
        // the dust stays where it was raised, spreads and thins out
        boolean dry = !wet(code) && !snowy(code);
        for (int i = 22; i >= 1; i--) {
            float q = d - i * s * 0.013f;
            if (q < 0) continue;
            way.getPosTan(q, at, null);
            float k = i / 22f, r = wide(at[1]) * (0.35f + 1.5f * k);
            p.setColor(alpha(dry ? mix(ink[WATER], tone(0xFFFFFFFF), light ? 0.4f : 0.12f) : tone(0xFFFFFFFF), (dry ? light ? 0.55f : 0.26f : 0.12f) * (1 - k) * Math.min(1, a * 12)));
            c.drawCircle(at[0] + s * 0.004f * (float) Math.sin(i * 1.7f + t), at[1] - r * (0.4f + 0.5f * k), r, p);
        }
        way.getPosTan(d, at, to);
        float k = wide(at[1]) * 0.62f, fade = Math.min(1, a * 12) * Math.min(1, (1 - a) * 12);
        if (fade <= 0) return;
        int way = to[0] >= 0 ? 1 : -1;
        // four lamps in front of it when the light goes
        if (day < 0.75f) {
            Path beam = new Path();
            beam.moveTo(at[0] + way * k, at[1] - k * 0.5f); beam.lineTo(at[0] + way * k * 9, at[1] - k * 2.6f); beam.lineTo(at[0] + way * k * 9, at[1] + k * 1.2f); beam.close();
            p.setColor(0xFFFFFFFF);
            p.setShader(new android.graphics.LinearGradient(at[0] + way * k, 0, at[0] + way * k * 9, 0, alpha(tone(0xFFFFEDB8), 0.55f * fade * (1 - day)), 0x00FFEDB8, android.graphics.Shader.TileMode.CLAMP));
            c.drawPath(beam, p);
            p.setShader(null);
        }
        p.setColor(alpha(accent, fade));
        box.set(at[0] - k * 1.15f, at[1] - k * 0.80f, at[0] + k * 1.15f, at[1] - k * 0.10f);
        c.drawRoundRect(box, k * 0.22f, k * 0.22f, p);
        box.set(at[0] - k * 0.80f, at[1] - k * 1.30f, at[0] + k * 0.55f, at[1] - k * 0.6f);
        c.drawRoundRect(box, k * 0.24f, k * 0.24f, p);
        p.setColor(alpha(tone(0xFF17110C), fade));
        for (int i = -1; i <= 1; i += 2) c.drawCircle(at[0] + i * k * 0.68f, at[1] - k * 0.12f, k * 0.27f, p);
        p.setColor(alpha(tone(0xFFFFF6DC), fade));
        c.drawCircle(at[0] + way * k * 1.08f, at[1] - k * 0.52f, k * 0.20f, p);
    }

    @Override void mist(Canvas c, float t) { bands(c, t, ink[LOW], 0.6f, 1); }

    /** Cut as with a stencil: a gap across each bar. */
    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        p.setColor(gone ? accent : alpha(ink[INK], 0.24f));
        float mid = b.bottom - Math.min(b.height() * 0.5f, b.width() * 0.9f), g = Math.max(1, b.width() * 0.10f);
        c.drawRect(b.left, b.top, b.right, mid - g, p);
        c.drawRect(b.left, mid + g, b.right, b.bottom, p);
    }
}
