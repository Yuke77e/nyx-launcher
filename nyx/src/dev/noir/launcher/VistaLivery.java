package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.Path;

/** DTM 90: a country made of leaning bands, and a silver saloon with its wing going by. */
final class VistaLivery extends Vista {
    private static final int[][] DARK = {
        { 0xFF101214, 0xFF1B1E22, 0xFF343A40, 0xFFF4F6F8, 0xFF2A2F34, 0xFF1F2327, 0xFF131517, 0xFF202326 },
        { 0xFF20181E, 0xFF58303A, 0xFFEE7444, 0xFFFFDDA4, 0xFF43303A, 0xFF2A2126, 0xFF151315, 0xFF2A2627 },
        { 0xFF17405E, 0xFF38789C, 0xFFB6D0DA, 0xFFFFF6DA, 0xFF4C6C7C, 0xFF35505A, 0xFF1B282D, 0xFF3C4146 },
        { 0xFF1E2327, 0xFF3A4147, 0xFF727A81, 0xFFE2E6E8, 0xFF434B52, 0xFF2E353A, 0xFF181C1E, 0xFF2F3337 } };
    private static final int[][] LIGHT = {
        { 0xFF9BA3AC, 0xFFB9BFC5, 0xFFDFE2E4, 0xFFFFFFFF, 0xFF8D959D, 0xFFA3AAB0, 0xFFC9CDD0, 0xFFA9AEB3 },
        { 0xFFB2A9BE, 0xFFF0B8A0, 0xFFFFE0B4, 0xFFFF7A34, 0xFFBC979C, 0xFFC2ABA6, 0xFFD5CDC6, 0xFFB5AEAB },
        { 0xFF7EBEE4, 0xFFB3DAED, 0xFFF0F6F7, 0xFFFFC23E, 0xFF8AAFC0, 0xFF9CBABE, 0xFFC2D0D1, 0xFFA7ADB2 },
        { 0xFFB0B6BC, 0xFFC8CCD1, 0xFFE5E8E9, 0xFFFFFFFF, 0xFF989FA6, 0xFFABB1B5, 0xFFC8CCCF, 0xFFA2A7AC } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }
    @Override float round() { return 0.4f; }

    /** A band that leans, from the horizon up. */
    private void band(Canvas c, float x, float wide, float tall, float foot, int colour) {
        float lean = 0.62f;
        Path q = new Path();
        q.moveTo(x, foot); q.lineTo(x + tall * lean, foot - tall); q.lineTo(x + tall * lean + wide, foot - tall); q.lineTo(x + wide, foot); q.close();
        p.setColor(colour);
        c.drawPath(q, p);
    }

    @Override void back(Canvas c) {
        sky(c);
        stars(c, tone(0xFFFFFFFF), 0.7f);
        if (seen <= 0) return;
        glow(c, discX, discY, discR * 5, ink[DISC], (light ? 0.42f : 0.32f) * seen);
        p.setColor(alpha(ink[DISC], Math.min(1, seen * 1.2f)));
        c.drawCircle(discX, discY, discR * 0.90f, p);
    }

    /** where the car drives */
    private float lane;

    @Override void front(Canvas c) {
        float end = h * ground, foot = hz + s * 0.030f, low = small ? h : end;
        lane = foot + (low - foot) * (small ? 0.52f : 0.46f);
        // summits cut on the slant, in greys
        for (int row = 0; row < 2; row++) {
            int n = Math.round(w / s * (row == 0 ? 3.4f : 5.2f)) + 2;
            for (int i = -1; i < n; i++) {
                float x = (i + 0.5f * hash(i + 9, 70 + row)) * w / (n - 1), tall = s * (row == 0 ? 0.11f + 0.12f * hash(i + 9, 72) : 0.045f + 0.055f * hash(i + 9, 73));
                Path q = new Path();
                q.moveTo(x - tall * 1.15f, foot); q.lineTo(x, foot - tall); q.lineTo(x + tall * 0.55f, foot); q.close();
                fill(c, q, down(foot - tall, foot, mix(row == 0 ? ink[LIT] : ink[HILL], tone(0xFFFFFFFF), light ? 0.10f : 0.06f), mix(row == 0 ? ink[LIT] : ink[HILL], ink[LOW], row == 0 ? 0.35f : 0.12f)));
                Path v = new Path();
                v.moveTo(x, foot - tall); v.lineTo(x + tall * 0.55f, foot); v.lineTo(x - tall * 0.10f, foot); v.close();
                p.setColor(alpha(0xFF000000, light ? 0.07f : 0.22f));
                c.drawPath(v, p);
            }
        }
        // the three colours come up from the road
        float bw = s * 0.034f, bx = w * (small ? 0.06f : 0.10f), tall = s * (small ? 0.24f : 0.22f), a = light ? 0.92f : 0.60f + 0.32f * day;
        int[] of = { tone(light ? 0xFF00A79D : 0xFF00B8AE), tone(light ? 0xFF24489C : 0xFF3A62C4), tone(light ? 0xFFE5322D : 0xFFF0443A) };
        for (int i = 0; i < 3; i++) band(c, bx + i * bw * 1.22f, bw, tall * (1 - 0.20f * i), foot, alpha(of[i], a));
        p.setColor(0xFFFFFFFF);
        p.setShader(down(foot, low, mix(ink[TREE], ink[LOW], 0.20f), ink[TREE]));
        c.drawRect(0, foot, w, h + 1, p);
        p.setShader(null);
        float t = s * 0.004f;
        p.setColor(ink[WATER]);
        c.drawRect(0, lane - s * 0.040f, w, lane + s * 0.040f, p);
        int white = tone(light ? 0xFFFFFFFF : mix(0xFF8E9498, 0xFFF4F6F6, 0.35f + 0.65f * day));
        p.setColor(alpha(white, 0.85f));
        c.drawRect(0, lane - s * 0.040f, w, lane - s * 0.040f + t, p);
        // the rail behind, painted
        for (int i = 0; i < 40; i++) {
            float x = i * s * 0.075f;
            if (x > w) break;
            p.setColor(i % 6 == 0 ? of[0] : i % 6 == 2 ? of[1] : i % 6 == 4 ? of[2] : mix(white, ink[HILL], 0.25f));
            c.drawRect(x, lane - s * 0.062f, x + s * 0.075f + 1, lane - s * 0.047f, p);
        }
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.05f, end, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.05f, w, h + 1, p);
        p.setShader(null);
    }

    @Override void land(Canvas c, float t) {
        float k = s * (small ? 0.105f : 0.098f), x = w * (small ? 0.54f : 0.56f) + s * 0.05f * (float) Math.sin(t * 0.45f), y = lane + s * 0.022f + s * 0.0010f * (float) Math.sin(t * 13);
        int white = tone(light ? 0xFFFFFFFF : mix(0xFF8E9498, 0xFFF4F6F6, 0.35f + 0.65f * day));
        p.setColor(alpha(white, 0.85f));
        float step = s * 0.16f, off = frac(t * 2.4f) * step;
        for (float q = -off; q < w; q += step) band(c, q, step * 0.46f, s * 0.007f, lane + s * 0.036f, alpha(white, 0.80f));
        // what the speed draws behind it
        for (int i = 0; i < 6; i++) {
            float z = frac(t * (1.1f + 0.4f * hash(i, 75)) + hash(i, 76)), l = k * (0.8f + 1.3f * hash(i, 77)), yy = y - k * (0.10f + 0.85f * hash(i, 78));
            p.setColor(alpha(white, 0.30f * (1 - z)));
            c.drawRect(x - k * 1.7f - z * k * 3 - l, yy, x - k * 1.7f - z * k * 3, yy + Math.max(1, s * 0.0022f), p);
        }
        car(c, x, y, k, t);
    }

    private void car(Canvas c, float x, float y, float k, float t) {
        int silver = tone(light ? 0xFFE9EDF0 : mix(0xFF9AA2A9, 0xFFDDE2E6, 0.3f + 0.7f * day)), shade = mix(silver, 0xFF000000, 0.26f), dark = tone(0xFF121518);
        p.setColor(alpha(0xFF000000, light ? 0.16f : 0.38f));
        box.set(x - k * 1.75f, y - k * 0.07f, x + k * 1.75f, y + k * 0.12f);
        c.drawOval(box, p);
        Path b = new Path();
        b.moveTo(x - k * 1.62f, y - k * 0.14f); b.lineTo(x - k * 1.64f, y - k * 0.50f); b.lineTo(x - k * 1.52f, y - k * 0.66f); b.lineTo(x - k * 1.02f, y - k * 0.69f);
        b.lineTo(x - k * 0.66f, y - k * 1.03f); b.quadTo(x - k * 0.20f, y - k * 1.10f, x + k * 0.24f, y - k * 1.02f); b.lineTo(x + k * 0.72f, y - k * 0.66f);
        b.lineTo(x + k * 1.46f, y - k * 0.56f); b.quadTo(x + k * 1.66f, y - k * 0.48f, x + k * 1.66f, y - k * 0.14f); b.close();
        fill(c, b, down(y - k * 1.05f, y - k * 0.10f, mix(silver, 0xFFFFFFFF, light ? 0.5f : 0.15f), shade));
        c.save();
        c.clipPath(b);
        int[] of = { tone(light ? 0xFF00A79D : 0xFF00B8AE), tone(light ? 0xFF24489C : 0xFF3A62C4), tone(light ? 0xFFE5322D : 0xFFF0443A) };
        for (int i = 0; i < 3; i++) band(c, x - k * (1.30f - 0.20f * i), k * 0.15f, k * 0.62f, y - k * 0.08f, of[i]);
        c.restore();
        p.setColor(dark);
        Path g = new Path();
        g.moveTo(x - k * 0.86f, y - k * 0.70f); g.lineTo(x - k * 0.58f, y - k * 0.96f); g.lineTo(x - k * 0.16f, y - k * 0.99f); g.lineTo(x - k * 0.16f, y - k * 0.70f); g.close();
        g.moveTo(x - k * 0.09f, y - k * 0.70f); g.lineTo(x - k * 0.09f, y - k * 0.99f); g.lineTo(x + k * 0.20f, y - k * 0.95f); g.lineTo(x + k * 0.54f, y - k * 0.68f); g.close();
        c.drawPath(g, p);
        // the wing, the sill, the lamps
        c.drawRect(x - k * 1.72f, y - k * 0.98f, x - k * 1.28f, y - k * 0.91f, p);
        c.drawRect(x - k * 1.52f, y - k * 0.94f, x - k * 1.46f, y - k * 0.64f, p);
        c.drawRect(x - k * 0.62f, y - k * 0.16f, x + k * 0.58f, y - k * 0.08f, p);
        c.drawRect(x + k * 1.34f, y - k * 0.12f, x + k * 1.76f, y - k * 0.07f, p);
        // its number
        p.setColor(tone(0xFFFFFFFF));
        c.drawCircle(x + k * 0.24f, y - k * 0.42f, k * 0.17f, p);
        p.setColor(dark);
        c.drawRect(x + k * 0.21f, y - k * 0.52f, x + k * 0.27f, y - k * 0.32f, p);
        for (int i = -1; i <= 1; i += 2) {
            float wx = x + (i < 0 ? -k * 0.98f : k * 0.98f), wy = y - k * 0.22f;
            p.setColor(dark); c.drawCircle(wx, wy, k * 0.27f, p);
            p.setColor(mix(silver, dark, 0.15f)); c.drawCircle(wx, wy, k * 0.17f, p);
            line.setColor(dark); line.setStrokeWidth(Math.max(1, k * 0.045f));
            for (int j = 0; j < 5; j++) { double a = t * 9 + j * Math.PI * 2 / 5; c.drawLine(wx, wy, wx + k * 0.17f * (float) Math.cos(a), wy + k * 0.17f * (float) Math.sin(a), line); }
        }
        float dusk = 1 - day;
        p.setColor(tone(0xFFFF3A28)); c.drawRect(x - k * 1.65f, y - k * 0.58f, x - k * 1.56f, y - k * 0.46f, p);
        p.setColor(tone(0xFFFFF2D0)); c.drawRect(x + k * 1.54f, y - k * 0.50f, x + k * 1.64f, y - k * 0.38f, p);
        if (dusk > 0.2f) {
            Path q = new Path();
            q.moveTo(x + k * 1.62f, y - k * 0.46f); q.lineTo(x + k * 5.4f, y - k * 0.72f); q.lineTo(x + k * 5.4f, y + k * 0.16f); q.close();
            p.setShader(new android.graphics.LinearGradient(x + k * 1.6f, 0, x + k * 5.4f, 0, alpha(tone(0xFFFFF2D0), 0.42f * dusk * (light ? 0.7f : 1)), alpha(tone(0xFFFFF2D0), 0), android.graphics.Shader.TileMode.CLAMP));
            p.setColor(0xFFFFFFFF);
            c.drawPath(q, p);
            p.setShader(null);
        }
    }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float lean = Math.min(b.width() * 0.45f, b.height() * 0.3f);
        Path q = new Path();
        q.moveTo(b.left + lean, b.top); q.lineTo(b.right + lean * 0.4f, b.top); q.lineTo(b.right - lean * 0.4f, b.bottom); q.lineTo(b.left - lean * 0.2f, b.bottom); q.close();
        p.setColor(gone ? accent : alpha(ink[INK], 0.22f));
        c.drawPath(q, p);
    }
}
