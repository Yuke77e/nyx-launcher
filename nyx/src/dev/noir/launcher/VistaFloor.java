package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.Shader;

/** Showroom: hills like bodies under a sheet, a thread of light on their edge, all of it again in the polished floor; the sun is a lamp of the studio. */
final class VistaFloor extends Vista {
    private static final int[][] DARK = {
        { 0xFF08090B, 0xFF0D1015, 0xFF1C232C, 0xFFF0F5FF, 0xFF1D232B, 0xFF14181E, 0xFF0C0F13, 0xFFC9DCF4 },
        { 0xFF12100F, 0xFF352A28, 0xFF9C6E58, 0xFFFFE4C4, 0xFF3A2F2E, 0xFF231D1E, 0xFF121012, 0xFFFFD2AC },
        { 0xFF2A3540, 0xFF566776, 0xFFA9B9C6, 0xFFFFFAEE, 0xFF56636F, 0xFF35404A, 0xFF1B2128, 0xFFEAF3FF },
        { 0xFF1A1D21, 0xFF33383F, 0xFF5F6770, 0xFFE2E7EE, 0xFF3D444C, 0xFF282D33, 0xFF16191D, 0xFFB8C4D2 } };
    private static final int[][] LIGHT = {
        { 0xFFB4BAC3, 0xFFCBD0D7, 0xFFE8EBEF, 0xFFFFFFFF, 0xFFC4CAD3, 0xFFD6DAE0, 0xFFEAECEF, 0xFFFFFFFF },
        { 0xFFCDB9B4, 0xFFEBCDBB, 0xFFFCEBDA, 0xFFF39A55, 0xFFD9C4BB, 0xFFE4D5CD, 0xFFF1E9E4, 0xFFFFFFFF },
        { 0xFFB3CADC, 0xFFD2E0EA, 0xFFF4F7F9, 0xFFF7B64C, 0xFFC3D0DA, 0xFFD8E0E7, 0xFFECF0F3, 0xFFFFFFFF },
        { 0xFFB5BAC1, 0xFFCCD0D5, 0xFFE8EAED, 0xFFFFFFFF, 0xFFC0C5CC, 0xFFD3D7DB, 0xFFE8EAED, 0xFFFFFFFF } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }

    @Override void back(Canvas c) {
        sky(c);
        stars(c, 0xFFFFFFFF, 0.55f);
        lamp(c);
    }

    private void lamp(Canvas c) {
        if (seen <= 0) return;
        float a = Math.min(1, seen * 1.2f), r = discR * 0.92f;
        glow(c, discX, discY, discR * 5.5f, ink[DISC], (light ? 0.55f : 0.40f) * seen);
        p.setColor(alpha(ink[DISC], a));
        c.drawCircle(discX, discY, r, p);
        // the rim of the reflector around it
        line.setColor(alpha(light ? ink[INK] : ink[DISC], 0.35f * a));
        line.setStrokeWidth(Math.max(1, s * 0.0026f));
        c.drawCircle(discX, discY, r * 1.34f, line);
    }

    /** Height of the back or the front one: long curves, no edge but the one the light draws. */
    private float body(int i, float x) {
        float a = x / s, v = i == 0 ? 0.250f * massif((x - w * 0.62f) / s * 0.80f) : 0.055f + 0.080f * (float) Math.sin(a * 2.1f + 0.4f) + 0.035f * (float) Math.sin(a * 4.3f + 2.0f);
        return hz + s * 0.012f - s * Math.max(0.006f, v);
    }

    private Path shape(int i, boolean closed) {
        Path o = new Path();
        float step = Math.max(2, s * 0.008f);
        for (float x = -step; x <= w + step * 2; x += step) if (x == -step) o.moveTo(x, body(i, x)); else o.lineTo(x, body(i, x));
        if (closed) { o.lineTo(w + step * 2, hz + s * 0.012f); o.lineTo(-step, hz + s * 0.012f); o.close(); }
        return o;
    }

    private void bodies(Canvas c) {
        for (int i = 0; i < 2; i++) {
            Path q = shape(i, true);
            fill(c, q, down(hz - s * (i == 0 ? 0.26f : 0.16f), hz, mix(i == 0 ? ink[LIT] : ink[HILL], light ? 0xFFFFFFFF : 0xFF000000, light ? 0.25f : 0.10f), i == 0 ? ink[HILL] : ink[TREE]));
            // the edge: bright where the lamp stands, lost far from it
            float x = Math.max(w * 0.10f, Math.min(w * 0.90f, seen > 0 ? discX : w * 0.62f)), reach = s * (i == 0 ? 0.55f : 0.42f);
            line.setColor(0xFF000000);
            line.setShader(new LinearGradient(x - reach, 0, x + reach, 0, new int[] { ink[WATER] & 0xFFFFFF, alpha(ink[WATER], light ? 1 : 0.35f + 0.60f * Math.max(0.35f, seen)), ink[WATER] & 0xFFFFFF }, null, Shader.TileMode.CLAMP));
            line.setStrokeWidth(Math.max(1, s * 0.0044f));
            c.drawPath(shape(i, false), line);
            line.setShader(null);
        }
    }

    @Override void front(Canvas c) {
        float end = small ? h : h * ground, y = hz + s * 0.012f;
        bodies(c);
        // the floor, and the same in it, upside down
        p.setColor(0xFFFFFFFF);
        p.setShader(down(y, end, mix(ink[LOW], ink[TREE], light ? 0.40f : 0.62f), ink[TREE]));
        c.drawRect(0, y, w, h + 1, p);
        p.setShader(null);
        c.save();
        c.clipRect(0, y, w, h);
        c.translate(0, 2 * y);
        c.scale(1, -1);
        lamp(c);
        bodies(c);
        c.restore();
        p.setColor(0xFFFFFFFF);
        p.setShader(down(y, y + s * 0.24f, alpha(ink[TREE], light ? 0.42f : 0.40f), alpha(ink[TREE], 0.94f)));
        c.drawRect(0, y, w, h + 1, p);
        p.setShader(null);
        line.setColor(alpha(ink[WATER], light ? 0.9f : 0.30f));
        line.setStrokeWidth(Math.max(1, s * 0.0020f));
        c.drawLine(0, y, w, y, line);
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.05f, end, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.05f, w, h + 1, p);
        p.setShader(null);
    }

    /** The lamp travels along the edge of the near one, as on the paint of the car. */
    @Override void land(Canvas c, float t) {
        float x = w * (-0.25f + 1.5f * frac(t * 0.045f)), wide = s * 0.11f, last = body(1, x - wide);
        line.setStrokeWidth(Math.max(1.2f, s * 0.0062f));
        for (int i = -7; i < 8; i++) {
            float a = x + wide * i / 8f, y = body(1, a), k = 1 - Math.abs(i) / 8f;
            if (i > -7) { line.setColor(alpha(ink[WATER], k * k * 0.95f)); c.drawLine(a - wide / 8f, last, a, y, line); }
            last = y;
        }
    }
}
