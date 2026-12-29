package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.Path;

/** Autoroute: three lanes to the horizon, a gantry with its signs, the lamps of the others. */
final class VistaMotorway extends VistaWay {
    private static final int[][] DARK = {
        { 0xFF070C18, 0xFF0F1A30, 0xFF2A3A56, 0xFFFFF4DA, 0xFF16223A, 0xFF101A28, 0xFF0B1118, 0xFF1E2126 },
        { 0xFF1B1836, 0xFF5B3252, 0xFFF08A4C, 0xFFFFDC9C, 0xFF42304C, 0xFF29222F, 0xFF151418, 0xFF2B282B },
        { 0xFF0E4C92, 0xFF2E7CBE, 0xFFB4D8EA, 0xFFFFF6D4, 0xFF4B7FA4, 0xFF3C6B4C, 0xFF20402A, 0xFF45494E },
        { 0xFF232C36, 0xFF43505C, 0xFF7E8A94, 0xFFE4E8EA, 0xFF4B5964, 0xFF36453F, 0xFF1D2622, 0xFF383C40 } };
    private static final int[][] LIGHT = {
        { 0xFF8E9FBC, 0xFFB2BED2, 0xFFDEE4EA, 0xFFFFFFFF, 0xFF8595AE, 0xFF94A3A2, 0xFFBCC6BE, 0xFF9DA2A9 },
        { 0xFFB0B0D2, 0xFFF1BEA2, 0xFFFFE3B4, 0xFFFF7A30, 0xFFB69AA8, 0xFFBBA998, 0xFFD0CAB4, 0xFFABA6A6 },
        { 0xFF6CB6EC, 0xFFABD8F2, 0xFFEFF7F8, 0xFFFFC43C, 0xFF82AECA, 0xFF8CBB8C, 0xFFB2D0A2, 0xFF9BA0A6 },
        { 0xFFAAB3BC, 0xFFC5CCD2, 0xFFE4E8EA, 0xFFFFFFFF, 0xFF939FA9, 0xFFA3B0AA, 0xFFC3CBC4, 0xFF999EA4 } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }
    @Override float round() { return 0.7f; }

    @Override float middle(float a) { float b = 1 - a; return w * (0.56f + 0.10f * b * b - 0.02f * a); }
    @Override float half(float a) { return Math.max(w, s) * (0.004f + 0.46f * a * a * (0.65f + 0.35f * a)); }

    @Override void back(Canvas c) {
        sky(c);
        stars(c, tone(0xFFFFFFFF), 0.7f);
        if (seen <= 0) return;
        glow(c, discX, discY, discR * 5, ink[DISC], (light ? 0.42f : 0.36f) * seen);
        p.setColor(alpha(ink[DISC], Math.min(1, seen * 1.2f)));
        c.drawCircle(discX, discY, discR * 0.92f, p);
    }

    /** Dashes between the lanes, this far on their way. */
    private void dashes(Canvas c, float run, int colour) {
        for (int k = 0; k < 2; k++) {
            float at = k == 0 ? -0.333f : 0.333f;
            for (int i = 0; i < 9; i++) {
                // evenly apart on the ground: close together far away
                float z = i + 1 - run, a = 1.15f / (0.35f + z * 0.62f), b = 1.15f / (0.35f + (z + 0.42f) * 0.62f);
                if (a < 0.03f) continue;
                a = Math.min(1.3f, a);
                strip(c, at - 0.013f, at + 0.013f, Math.min(a, b), a, alpha(colour, Math.min(1, a * 7)));
            }
        }
    }

    private void sign(Canvas c, float l, float top, float r, float bottom, int ways) {
        float q = (bottom - top) * 0.10f, dusk = 1 - day;
        p.setColor(mix(tone(0xFF124CAB), 0xFF000000, light ? 0 : 0.10f + 0.10f * dusk));
        box.set(l, top, r, bottom);
        c.drawRoundRect(box, q, q, p);
        line.setColor(tone(0xFFF4F6F8));
        line.setStrokeWidth(Math.max(1, q * 0.55f));
        box.inset(q * 0.7f, q * 0.7f);
        c.drawRoundRect(box, q * 0.7f, q * 0.7f, line);
        // arrows to the lanes, and lines where the names are
        p.setColor(tone(0xFFF4F6F8));
        float hi = bottom - top;
        for (int i = 0; i < 2; i++) { float y = top + hi * (0.24f + 0.17f * i); c.drawRect(l + hi * 0.24f, y, l + hi * 0.24f + (r - l - hi * 0.48f) * (i == 0 ? 0.92f : 0.60f), y + hi * 0.085f, p); }
        for (int i = 0; i < ways; i++) {
            float x = l + (r - l) * (i + 0.5f) / ways, y = bottom - hi * 0.15f, z = hi * 0.13f;
            c.drawRect(x - z * 0.24f, y - z * 2.0f, x + z * 0.24f, y - z * 0.7f, p);
            Path v = new Path();
            v.moveTo(x - z, y - z); v.lineTo(x + z, y - z); v.lineTo(x, y + z * 0.15f); v.close();
            c.drawPath(v, p);
        }
    }

    @Override void front(Canvas c) {
        float end = h * ground, dusk = 1 - day;
        foot = end + s * 0.05f;
        fill(c, massif(w * 0.24f, hz + s * 0.01f, s * summit() * 0.86f, 1.2f, h + s), down(hz - s * 0.26f, hz, ink[LIT], mix(ink[LIT], ink[LOW], 0.45f)));
        fill(c, skyline(7, hz + s * 0.015f, s * 0.085f, 4.2f, 0, h + s), down(hz - s * 0.08f, hz, ink[HILL], mix(ink[HILL], ink[LOW], 0.20f)));
        p.setColor(0xFFFFFFFF);
        p.setShader(down(hz, foot, mix(ink[TREE], ink[LOW], 0.24f), ink[TREE]));
        c.drawRect(0, hz, w, h + 1, p);
        p.setShader(null);
        strip(c, -1.24f, 1.14f, 0, 1.15f, mix(ink[WATER], ink[TREE], 0.25f));
        strip(c, -1.05f, 1.05f, 0, 1.15f, ink[WATER]);
        int white = tone(light ? 0xFFFFFFFF : mix(0xFF9A9EA2, 0xFFF6F6F2, 0.35f + 0.65f * day));
        strip(c, 0.972f, 1, 0.02f, 1.15f, white);
        strip(c, -1, -0.972f, 0.02f, 1.15f, tone(light ? 0xFFFFFFFF : mix(0xFF9A9EA2, 0xFFF6F6F2, 0.35f + 0.65f * day)));
        // the rail on the left
        Path rail = new Path();
        for (int i = 0; i <= 18; i++) { float a = 0.03f + 1.1f * i / 18f, x = middle(a) - half(a) * 1.20f, y = down(a) - half(a) * 0.17f; if (i == 0) rail.moveTo(x, y); else rail.lineTo(x, y); }
        for (int i = 18; i >= 0; i--) { float a = 0.03f + 1.1f * i / 18f; rail.lineTo(middle(a) - half(a) * 1.20f, down(a) - half(a) * 0.10f); }
        rail.close();
        p.setColor(mix(ink[WATER], tone(0xFFFFFFFF), light ? 0.55f : 0.22f + 0.25f * day));
        c.drawPath(rail, p);
        for (int i = 1; i < 12; i++) { float a = 0.06f + 1.05f * i * i / 144f, x = middle(a) - half(a) * 1.20f, q = half(a) * 0.016f; c.drawRect(x - q, down(a) - half(a) * 0.12f, x + q, down(a), p); }
        // the gantry over the lanes
        float a = small ? 0.36f : 0.34f, y = down(a), l = middle(a) - half(a) * 1.55f, r = middle(a) + half(a) * 1.55f, g = Math.max(s * 0.13f, half(a) * 1.9f), post = Math.max(1.5f, s * 0.0075f);
        int steel = mix(ink[HILL], tone(light ? 0xFF6E767E : 0xFF9AA4AE), light ? 0.8f : 0.45f);
        p.setColor(steel);
        c.drawRect(l - post / 2, y - g, l + post / 2, y, p);
        c.drawRect(r - post / 2, y - g, r + post / 2, y, p);
        c.drawRect(l, y - g, r, y - g + post * 0.9f, p);
        c.drawRect(l, y - g + s * 0.022f, r, y - g + s * 0.022f + post * 0.6f, p);
        float wide = r - l, hi = Math.min(g * 0.60f, wide * 0.30f), top = y - g - hi * 0.18f;
        if (!light) glow(c, (l + r) / 2, top + hi, wide * 0.8f, tone(0xFFBFD4FF), 0.16f * dusk);
        sign(c, l + wide * 0.07f, top, l + wide * 0.48f, top + hi, 2);
        sign(c, l + wide * 0.54f, top, l + wide * 0.93f, top + hi, 1);
        // lamps along the right side
        for (int i = 4; i >= 0; i--) {
            float q = 0.10f + 0.15f * i, x = middle(q) + half(q) * 1.28f, yy = down(q), tall = s * (0.10f + 0.42f * q * q);
            if (Math.abs(q - a) < 0.09f) continue;
            line.setColor(steel);
            line.setStrokeWidth(Math.max(1, s * (0.002f + 0.006f * q)));
            c.drawLine(x, yy, x, yy - tall, line);
            c.drawLine(x, yy - tall, x - tall * 0.24f, yy - tall * 1.03f, line);
            if (dusk > 0.2f) { glow(c, x - tall * 0.24f, yy - tall, s * (0.05f + 0.10f * q), tone(0xFFFFDC9A), 0.60f * dusk * (light ? 0.5f : 1)); }
            p.setColor(mix(steel, tone(0xFFFFF0CE), dusk));
            c.drawCircle(x - tall * 0.24f, yy - tall, Math.max(1, s * (0.003f + 0.006f * q)), p);
        }
        sink(c, end);
    }

    /** One of the others: seen from behind, or its two lamps coming the other way. */
    private void other(Canvas c, float a, float lane, boolean coming, int body, float fade) {
        float x = middle(a) + lane * half(a), y = down(a), k = half(a) * 0.125f;
        if (k < 0.8f || fade <= 0) return;
        p.setColor(alpha(mix(ink[WATER], 0xFF000000, 0.45f), 0.6f * fade));
        box.set(x - k * 1.08f, y - k * 0.14f, x + k * 1.08f, y + k * 0.10f);
        c.drawRoundRect(box, k * 0.1f, k * 0.1f, p);
        p.setColor(alpha(body, fade));
        box.set(x - k * 0.78f, y - k * 1.46f, x + k * 0.78f, y - k * 0.5f);
        c.drawRoundRect(box, k * 0.28f, k * 0.28f, p);
        box.set(x - k, y - k * 0.94f, x + k, y - k * 0.06f);
        c.drawRoundRect(box, k * 0.22f, k * 0.22f, p);
        p.setColor(alpha(tone(0xFF15181C), 0.85f * fade));
        box.set(x - k * 0.64f, y - k * 1.32f, x + k * 0.64f, y - k * 0.90f);
        c.drawRoundRect(box, k * 0.14f, k * 0.14f, p);
        for (int i = -1; i <= 1; i += 2) {
            int col = tone(coming ? 0xFFFFF4D8 : 0xFFFF3A2A);
            p.setColor(alpha(col, 0.26f * fade * (1 - 0.6f * day)));
            c.drawCircle(x + i * k * 0.74f, y - k * 0.62f, k * 0.55f, p);
            p.setColor(alpha(col, fade));
            box.set(x + i * k * 0.76f - k * 0.18f, y - k * 0.72f, x + i * k * 0.76f + k * 0.18f, y - k * 0.52f);
            c.drawRoundRect(box, k * 0.08f, k * 0.08f, p);
        }
    }

    @Override void land(Canvas c, float t) {
        dashes(c, frac(t * 0.85f), tone(light ? 0xFFFFFFFF : mix(0xFFA8ACB0, 0xFFF6F6F2, 0.35f + 0.65f * day)));
        for (int i = 0; i < 2; i++) {
            float q = frac(t * (0.045f + 0.02f * i) + 0.45f * i + 0.2f), a = 0.09f + 0.62f * (1 - q) * (1 - q), fade = Math.min(1, q * 9) * Math.min(1, (1 - q) * 9);
            other(c, a, i == 0 ? 0.03f : 0.66f, false, tone(i == 0 ? light ? 0xFFF4F5F6 : 0xFF8D949B : light ? 0xFF24476E : 0xFF1D3554), fade);
        }
        sink(c, h * ground);
    }
}
