package dev.noir.launcher;

import android.graphics.Canvas;

/** Stand: the pit building seen across the lane, its garages lit, its screens, a car leaving. */
final class VistaPit extends Vista {
    private static final int[][] DARK = {
        { 0xFF07080B, 0xFF0F1218, 0xFF262C37, 0xFFF0F4FF, 0xFF1C212B, 0xFF14181F, 0xFF0B0D11, 0xFF1B1E24 },
        { 0xFF191430, 0xFF4B2C56, 0xFFE8704A, 0xFFFFD9A0, 0xFF3A2A44, 0xFF221C2C, 0xFF111015, 0xFF27252C },
        { 0xFF123C66, 0xFF3474A0, 0xFFB0CEDC, 0xFFFFF6DA, 0xFF45677E, 0xFF2C4750, 0xFF182227, 0xFF3A3F46 },
        { 0xFF1B2027, 0xFF363E48, 0xFF6C7580, 0xFFE0E4E8, 0xFF3D4550, 0xFF2A3038, 0xFF16191D, 0xFF2C3036 } };
    private static final int[][] LIGHT = {
        { 0xFF9AA4BA, 0xFFB8C0CF, 0xFFE0E3E9, 0xFFFFFFFF, 0xFF8C96AA, 0xFFA2ABB8, 0xFFCDD2D8, 0xFFB0B5BD },
        { 0xFFB2A9CC, 0xFFF0B7A4, 0xFFFFE1B8, 0xFFFF7A34, 0xFFBE96A2, 0xFFC4ACAA, 0xFFD8D0C8, 0xFFB9B1AF },
        { 0xFF7CBDE8, 0xFFB2D9EF, 0xFFF0F6F8, 0xFFFFC23E, 0xFF8AAEC4, 0xFF9DB9C0, 0xFFC6D3D6, 0xFFACB2B9 },
        { 0xFFB0B7C0, 0xFFC8CDD4, 0xFFE6E9EC, 0xFFFFFFFF, 0xFF98A2AD, 0xFFABB3BA, 0xFFCACFD3, 0xFFA6ABB2 } };
    private static final int[] TEAM = { 0xFFB45CFF, 0xFF35D07F, 0xFFFFD02E, 0xFFFF5A4A, 0xFF4FA3FF, 0xFFE8ECF2 };

    @Override int[][] keys() { return light ? LIGHT : DARK; }
    @Override float round() { return 0.2f; }

    @Override void back(Canvas c) {
        sky(c);
        stars(c, tone(0xFFFFFFFF), 0.7f);
        if (seen <= 0) return;
        glow(c, discX, discY, discR * 5, ink[DISC], (light ? 0.42f : 0.34f) * seen);
        p.setColor(alpha(ink[DISC], Math.min(1, seen * 1.2f)));
        c.drawCircle(discX, discY, discR * 0.82f, p);
    }

    private float base, bay, hall;

    @Override void front(Canvas c) {
        float end = h * ground, dusk = Math.max(1 - day, cover >= 1 ? 0.45f : 0), low = small ? h : end;
        base = hz + s * 0.050f; bay = s * 0.128f; hall = s * 0.070f;
        fill(c, skyline(21, hz + s * 0.01f, s * 0.13f, 2.2f, 0.1f, h + s), down(hz - s * 0.12f, hz, ink[LIT], mix(ink[LIT], ink[LOW], 0.40f)));
        float top = base - hall - s * 0.058f, x0 = w * 0.10f, off = (w * 0.90f - bay * (float) Math.ceil(w * 0.9f / bay));
        int wall = mix(ink[HILL], tone(0xFFFFFFFF), light ? 0.42f : 0.08f), dark = mix(ink[TREE], 0xFF000000, light ? 0.10f : 0.25f);
        // the upper floor: glass, a terrace, the tower
        p.setColor(mix(ink[HILL], ink[TREE], 0.4f));
        float tx = w * (small ? 0.80f : 0.76f), tw = s * 0.075f;
        c.drawRect(tx, top - s * 0.075f, tx + tw, base, p);
        p.setColor(mix(dark, tone(0xFFFFE2A8), 0.20f + 0.60f * dusk));
        c.drawRect(tx - s * 0.008f, top - s * 0.066f, tx + tw + s * 0.008f, top - s * 0.040f, p);
        p.setColor(wall);
        c.drawRect(x0, top, w, base, p);
        p.setColor(mix(dark, tone(0xFFBFD6F0), 0.15f + 0.35f * dusk));
        c.drawRect(x0, top + s * 0.012f, w, top + s * 0.036f, p);
        p.setColor(wall);
        for (float x = x0; x < w; x += bay / 4) c.drawRect(x, top + s * 0.012f, x + Math.max(1, s * 0.0022f), top + s * 0.036f, p);
        line.setColor(alpha(mix(wall, tone(0xFFFFFFFF), 0.4f), 0.9f));
        line.setStrokeWidth(Math.max(1, s * 0.0026f));
        c.drawLine(x0 - s * 0.012f, top - s * 0.012f, w, top - s * 0.012f, line);
        for (float x = x0; x < w; x += s * 0.026f) c.drawLine(x, top - s * 0.012f, x, top, line);
        // the garages, each with its colour and what is on its screens
        int i = 0;
        for (float x = x0 + s * 0.012f; x < w; x += bay, i++) {
            int team = tone(TEAM[i % TEAM.length]);
            float r = x + bay - s * 0.014f, y = base - hall;
            p.setColor(0xFFFFFFFF);
            p.setShader(down(y, base, mix(dark, tone(0xFFFFF4DE), 0.30f + 0.52f * dusk), mix(dark, tone(0xFFFFE9C4), 0.12f + 0.34f * dusk)));
            c.drawRect(x, y, r, base, p);
            p.setShader(null);
            p.setColor(team);
            c.drawRect(x, y - s * 0.011f, r, y - s * 0.002f, p);
            // two screens, and someone in front of them
            p.setColor(mix(dark, 0xFF000000, 0.4f));
            for (int j = 0; j < 2; j++) c.drawRect(x + bay * (0.12f + 0.36f * j), y + hall * 0.14f, x + bay * (0.40f + 0.36f * j), y + hall * 0.44f, p);
            line.setStrokeWidth(Math.max(1, s * 0.0024f));
            for (int j = 0; j < 2; j++) {
                line.setColor(tone(TEAM[(i + j * 2) % 3]));
                android.graphics.Path q = new android.graphics.Path();
                for (int k = 0; k <= 8; k++) { float px = x + bay * (0.14f + 0.36f * j + 0.03f * k), py = y + hall * (0.40f - 0.22f * hash(i * 9 + j * 4 + k, 61)); if (k == 0) q.moveTo(px, py); else q.lineTo(px, py); }
                c.drawPath(q, line);
            }
            p.setColor(mix(dark, 0xFF000000, 0.35f));
            float mx = x + bay * (0.22f + 0.5f * hash(i, 62)), mh = hall * 0.56f;
            c.drawCircle(mx, base - mh, mh * 0.16f, p);
            box.set(mx - mh * 0.19f, base - mh * 0.82f, mx + mh * 0.19f, base);
            c.drawRoundRect(box, mh * 0.12f, mh * 0.12f, p);
            glow(c, (x + r) / 2, base, bay * 0.7f, tone(0xFFFFE7BC), 0.20f * dusk * (light ? 0.6f : 1));
        }
        // the lane
        p.setColor(0xFFFFFFFF);
        p.setShader(down(base, low, mix(ink[WATER], ink[LOW], 0.16f), ink[WATER]));
        c.drawRect(0, base, w, h + 1, p);
        p.setShader(null);
        int white = tone(light ? 0xFFFFFFFF : mix(0xFF8E949C, 0xFFF4F6F8, 0.35f + 0.65f * day));
        float gap = low - base;
        p.setColor(alpha(white, 0.85f));
        c.drawRect(0, base + gap * 0.16f, w, base + gap * 0.16f + Math.max(1, s * 0.0036f), p);
        for (int k = 0; k < 9; k++) {
            // where each one stops
            float x = x0 + s * 0.012f + bay * k, a = base + gap * 0.03f, b = base + gap * 0.13f;
            c.drawRect(x + bay * 0.10f, b, x + bay * 0.72f, b + Math.max(1, s * 0.0022f), p);
            c.drawRect(x + bay * 0.10f, a, x + bay * 0.10f + Math.max(1, s * 0.0026f), b, p);
        }
        p.setColor(tone(0xFFFFD02E));
        c.drawRect(0, base + gap * 0.62f, w, base + gap * 0.62f + Math.max(1.5f, s * 0.0070f), p);
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.05f, end, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.05f, w, h + 1, p);
        p.setShader(null);
    }

    /** One stops, its light goes green, off it goes. */
    @Override void land(Canvas c, float t) {
        if (bay <= 0) return;
        float low = small ? h : h * ground, turn = (float) Math.floor(t / 9), q = frac(t / 9), k = s * 0.072f, y = base + (low - base) * 0.42f, stop = w * 0.52f, x;
        if (q < 0.30f) { float z = 1 - q / 0.30f; x = stop - z * z * (stop + k * 3); } else if (q < 0.62f) x = stop; else { float z = (q - 0.62f) / 0.38f; x = stop + z * z * (w - stop + k * 4); }
        int col = tone(TEAM[(int) (turn % 6 + 6) % 6]), dark = tone(0xFF0C0E12);
        boolean go = q >= 0.58f, stands = q >= 0.30f && q < 0.62f;
        // the board with its light
        float bx = stop + k * 2.1f, by = y - k * 0.72f, br = k * 0.13f;
        line.setColor(alpha(dark, 0.85f)); line.setStrokeWidth(Math.max(1, s * 0.004f));
        c.drawLine(bx, by, bx, y, line);
        int lamp = tone(go ? 0xFF35D07F : 0xFFFF3B30);
        p.setColor(alpha(lamp, stands || go ? 0.30f : 0.12f)); c.drawCircle(bx, by, br * 2.4f, p);
        p.setColor(alpha(lamp, stands || go ? 1 : 0.55f)); c.drawCircle(bx, by, br, p);
        // open wheels, long nose, wing
        p.setColor(alpha(0xFF000000, light ? 0.14f : 0.30f));
        box.set(x - k * 1.6f, y - k * 0.05f, x + k * 1.6f, y + k * 0.10f);
        c.drawOval(box, p);
        android.graphics.Path b = new android.graphics.Path();
        b.moveTo(x - k * 1.25f, y - k * 0.14f); b.lineTo(x - k * 1.20f, y - k * 0.36f); b.lineTo(x - k * 0.55f, y - k * 0.58f); b.lineTo(x - k * 0.18f, y - k * 0.60f); b.lineTo(x, y - k * 0.40f);
        b.lineTo(x + k * 0.36f, y - k * 0.40f); b.lineTo(x + k * 1.50f, y - k * 0.16f); b.lineTo(x + k * 1.50f, y - k * 0.08f); b.lineTo(x - k * 1.15f, y - k * 0.08f); b.close();
        p.setColor(col);
        c.drawPath(b, p);
        c.drawRect(x - k * 1.50f, y - k * 0.70f, x - k * 1.12f, y - k * 0.60f, p);
        c.drawRect(x - k * 1.36f, y - k * 0.70f, x - k * 1.28f, y - k * 0.20f, p);
        c.drawRect(x + k * 1.34f, y - k * 0.10f, x + k * 1.66f, y - k * 0.03f, p);
        p.setColor(dark);
        c.drawCircle(x + k * 0.06f, y - k * 0.52f, k * 0.12f, p);
        for (int i = -1; i <= 1; i += 2) { c.drawCircle(x + (i < 0 ? -k * 0.86f : k * 0.92f), y - k * 0.22f, k * 0.24f, p); }
        p.setColor(tone(0xFFFFD02E));
        for (int i = -1; i <= 1; i += 2) c.drawCircle(x + (i < 0 ? -k * 0.86f : k * 0.92f), y - k * 0.22f, k * 0.08f, p);
    }
}
