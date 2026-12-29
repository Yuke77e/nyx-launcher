package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/** Verre: panes of glass one before the other, a ball of light behind them, drops running down. */
final class VistaGlass extends Vista {
    private static final int[][] DARK = {
        { 0xFF0B1B2B, 0xFF14344C, 0xFF24566A, 0xFFEFF6FF, 0xFF4E86A0, 0xFF3A6A86, 0xFF1D3B50, 0xFF2A5268 },
        { 0xFF30244E, 0xFF934E58, 0xFFE09A68, 0xFFFFE6C2, 0xFFD98F78, 0xFF9A5E72, 0xFF43345A, 0xFFB06C62 },
        { 0xFF1A5876, 0xFF3A8CA8, 0xFFAFDAD8, 0xFFFFF8E2, 0xFF8FCBD4, 0xFF4F9DB2, 0xFF1F5468, 0xFF62AEBB },
        { 0xFF222F39, 0xFF43545E, 0xFF7C8F98, 0xFFDFE8EC, 0xFF80949E, 0xFF5A6D77, 0xFF2C3A44, 0xFF5D707A } };
    private static final int[][] LIGHT = {
        { 0xFF94B4CC, 0xFFB0C6DC, 0xFFD6D3EC, 0xFFFFFFFF, 0xFF86A6C6, 0xFF9FB9D3, 0xFFDCE7F0, 0xFFA3BFD6 },
        { 0xFFBFB0E0, 0xFFF4BBA2, 0xFFFCE1BD, 0xFFFF8B4A, 0xFFDE9C94, 0xFFE8B29E, 0xFFF9E6D9, 0xFFEBB3A2 },
        { 0xFF8ACBE1, 0xFFB4DFE7, 0xFFF1F8F2, 0xFFFFBE4C, 0xFF77BCCD, 0xFF93CCD6, 0xFFE4F3F5, 0xFF97CFDB },
        { 0xFFB0C1CA, 0xFFC8D4DA, 0xFFE6ECEF, 0xFFFFFFFF, 0xFF9DB0BA, 0xFFB3C2CA, 0xFFE4EAED, 0xFFB3C3CB } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }
    @Override boolean clear() { return !page; }
    @Override int foot() { return pal.card; }

    private Bitmap drop;

    @Override void back(Canvas c) {
        // on the home screen the colours only tint the pane: the picture behind goes on being seen
        float a = page ? 1 : light ? 0.55f : 0.58f;
        p.setColor(0xFFFFFFFF);
        p.setShader(new LinearGradient(0, 0, h * (page ? 0.05f : 0.20f), h, new int[] { alpha(ink[TOP], a), alpha(ink[MID], a), alpha(ink[LOW], a * 0.9f), alpha(ink[TREE], a) }, new float[] { 0, 0.30f, 0.56f, 1 }, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        glow(c, w * 0.10f, hz * 0.9f, s * 0.7f, ink[LIT], 0.35f * a);
        glow(c, w * 0.95f, hz * 0.5f, s * 0.6f, ink[HILL], 0.40f * a);
        stars(c, tone(0xFFFFFFFF), 0.8f);
        if (seen <= 0) return;
        glow(c, discX, discY, discR * 6.5f, ink[DISC], 0.60f * seen);
        // a ball lit from above
        p.setShader(new RadialGradient(discX - discR * 0.3f, discY - discR * 0.4f, discR * 1.7f, alpha(mix(ink[DISC], tone(0xFFFFFFFF), 0.75f), Math.min(1, seen * 1.2f)), alpha(mix(ink[DISC], ink[MID], sun ? 0.12f : 0.40f), Math.min(1, seen * 1.2f)), Shader.TileMode.CLAMP));
        c.drawCircle(discX, discY, discR, p);
        p.setShader(null);
        if (drop == null) drop = drop();
    }

    /** One pane, cut along a skyline: thicker towards its foot, a bright rim. */
    private void pane(Canvas c, Path q, float top, float foot, int colour, float a) {
        int white = tone(0xFFFFFFFF);
        fill(c, q, down(top, foot, alpha(mix(colour, white, light ? 0.20f : 0.30f), a), alpha(mix(colour, white, light ? 0.45f : 0), a * 0.42f)));
        line.setShader(new LinearGradient(0, top, w, foot, new int[] { alpha(white, light ? 1 : 0.95f), alpha(white, light ? 0.65f : 0.30f), alpha(white, light ? 0.95f : 0.80f), alpha(white, 0.30f) }, new float[] { 0, 0.35f, 0.62f, 1 }, Shader.TileMode.CLAMP));
        line.setStrokeWidth(Math.max(1.2f, s * 0.0046f));
        line.setColor(0xFFFFFFFF);
        c.drawPath(q, line);
        c.save();
        c.clipPath(q);
        c.translate(0, s * 0.009f);
        line.setShader(null);
        trace(c, q, alpha(white, light ? 0.45f : 0.14f), s * 0.010f);
        c.restore();
    }

    @Override void front(Canvas c) {
        float end = h * ground;
        pane(c, massif(w * 0.36f, hz + s * 0.01f, s * (summit() + 0.01f), 1, h + s), hz - s * 0.30f, end, ink[LIT], light ? 0.80f : 0.50f);
        pane(c, massif(w * 0.36f + s * 0.27f, hz + s * 0.06f, s * 0.18f, 0.80f, h + s), hz - s * 0.12f, end, ink[HILL], light ? 0.80f : 0.55f);
        pane(c, skyline(13, hz + (end - hz) * 0.66f, s * 0.12f, 2.9f, 0, h + s), hz, end + s * 0.1f, ink[WATER], light ? 0.80f : 0.58f);
        if (small) return;
        // the pane the figures are on
        Path q = new Path();
        float r = Math.min(s * 0.07f, h - end);
        q.addRoundRect(new android.graphics.RectF(-s * 0.02f, end - s * 0.025f, w + s * 0.02f, h + r * 2), r, r, Path.Direction.CW);
        p.setColor(alpha(ink[GROUND], light ? 0.55f : 0.42f));
        c.drawPath(q, p);
        pane(c, q, end, h, ink[TREE], light ? 0.60f : 0.50f);
    }

    /** A drop of water: dark above, a gleam at its foot and one on its shoulder. */
    private Bitmap drop() {
        int n = 64;
        float m = n / 2f;
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        p.setColor(0xFFFFFFFF);
        p.setShader(down(2, n - 2, light ? 0x4D1A3A4C : 0x66000A12, light ? 0xD9FFFFFF : 0x8CFFFFFF));
        c.drawCircle(m, m, m - 2, p);
        p.setShader(new RadialGradient(m, m * 0.82f, m * 0.86f, light ? 0x66FFFFFF : 0x40A8D4E4, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawCircle(m, m, m - 3, p);
        p.setShader(null);
        p.setColor(0xF2FFFFFF);
        c.drawOval(new android.graphics.RectF(m * 0.50f, m * 0.38f, m * 0.92f, m * 0.66f), p);
        return b;
    }

    @Override Bitmap cloud(int kind, int[] k) {
        Bitmap b = sheet(kind);
        Path q = puff(kind, b.getWidth(), b.getHeight());
        Canvas c = new Canvas(b);
        int white = tone(0xFFFFFFFF);
        float ch = b.getHeight();
        fill(c, q, down(ch * 0.1f, ch, alpha(mix(k[CLOUD], white, 0.4f), light ? 0.85f : 0.42f), alpha(k[CLOUD], light ? 0.40f : 0.10f)));
        trace(c, q, alpha(white, light ? 0.95f : 0.55f), Math.max(1, s * 0.0036f * Math.max(0.5f, detail)));
        return b;
    }

    @Override void rain(Canvas c, float t) {
        if (drop == null) drop = drop();
        float k = fall(code);
        // fine rain behind the pane
        int n = Math.round((16 + 34 * k) * Math.min(2.2f, w / s));
        line.setStrokeWidth(Math.max(1, s * 0.0020f));
        for (int i = 0; i < n; i++) {
            float z = hash(i, 11), y = frac(hash(i, 12) + t * (1.0f + 0.7f * z)) * (h * ground + s * 0.1f) - s * 0.05f, x = hash(i, 13) * (w + s * 0.1f) - y * 0.10f, l = s * (0.03f + 0.03f * z);
            if (y + l > h * ground) continue;
            line.setColor(alpha(ink[INK], (0.10f + 0.16f * z) * past(y)));
            c.drawLine(x, y, x - l * 0.14f, y + l, line);
        }
        // and drops on it: most hold, some let go
        n = Math.round((22 + 38 * k) * Math.min(2.2f, w / s));
        for (int i = 0; i < n; i++) {
            float z = hash(i, 14), r = s * (0.006f + 0.014f * z * z), x = hash(i, 15) * w, y = hash(i, 16) * h * ground;
            if (i % 5 == 0) {
                float a = t * (0.05f + 0.06f * hash(i, 17)) + hash(i, 18), q = frac(a);
                int turn = (int) Math.floor(a);
                x = hash(i + turn * 17, 19) * w;
                y = (hash(i + turn * 11, 20) * 0.5f + 0.75f * (q < 0.35f ? q * 0.12f : 0.042f + smooth((q - 0.35f) / 0.65f))) * h * ground;
                r = s * 0.015f;
                line.setColor(alpha(tone(0xFFFFFFFF), 0.16f * (1 - q)));
                line.setStrokeWidth(r * 0.9f);
                if (q > 0.35f) c.drawLine(x, y - s * 0.16f * smooth((q - 0.35f) * 3), x, y - r, line);
                line.setStrokeWidth(Math.max(1, s * 0.0020f));
            }
            if (y + r > h * ground - s * 0.03f && !small) continue;
            pic.setAlpha(Math.round(255 * (0.60f + 0.40f * z) * (0.35f + 0.65f * past(y))));
            box.set(x - r, y - r * 1.12f, x + r, y + r * 1.12f);
            c.drawBitmap(drop, null, box, pic);
        }
        pic.setAlpha(255);
    }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float r = b.width() / 2;
        int white = tone(0xFFFFFFFF);
        p.setColor(gone ? alpha(accent, 0.92f) : alpha(light ? ink[INK] : white, light ? 0.16f : 0.26f));
        c.drawRoundRect(b, r, r, p);
    }
}
