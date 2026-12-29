package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.Shader;

/** Sellerie: a panel of lacquer, its hills powdered with gold, the moon laid in leaf. */
final class VistaLacquer extends Vista {
    private static final int[][] DARK = {
        { 0xFF040907, 0xFF0A1712, 0xFF163026, 0xFFF3D9A6, 0xFF123026, 0xFF0C2019, 0xFF07130F, 0xFF0A1C15 },
        { 0xFF12150E, 0xFF40331E, 0xFFB47A3E, 0xFFFFE0A4, 0xFF2A3E2C, 0xFF182A20, 0xFF0B1711, 0xFF1B2C20 },
        { 0xFF1F3A30, 0xFF4C6E5A, 0xFFC4BE92, 0xFFFFF0CC, 0xFF3A5E4B, 0xFF234234, 0xFF10231B, 0xFF33543F },
        { 0xFF151C19, 0xFF2C3A34, 0xFF5E6C62, 0xFFE6DBC8, 0xFF2F3F37, 0xFF202E28, 0xFF101815, 0xFF24322B } };
    private static final int[][] LIGHT = {
        { 0xFFBFB1A0, 0xFFD3C6B4, 0xFFEADFCF, 0xFFFFFFFF, 0xFFB5A591, 0xFFC8B9A5, 0xFFE4D9C8, 0xFFCDBFAB },
        { 0xFFD3AE94, 0xFFEBC5A0, 0xFFFBE4BE, 0xFFD98A3A, 0xFFC49A7C, 0xFFD5B294, 0xFFEBDCC4, 0xFFDDBE9C },
        { 0xFFE3D3BA, 0xFFEEE2CD, 0xFFFBF4E6, 0xFFD8A85C, 0xFFCDB797, 0xFFDDCBAE, 0xFFF0E5D2, 0xFFE2D2B8 },
        { 0xFFC4BCB2, 0xFFD5CEC5, 0xFFEAE5DD, 0xFFFFFFFF, 0xFFB3AAA0, 0xFFC6BDB2, 0xFFE2DBD0, 0xFFCFC7BC } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }
    private int gold() { return tone(light ? 0xFF9A7040 : 0xFFE8C48E); }

    @Override void back(Canvas c) {
        sky(c);
        stars(c, gold(), 0.9f);
        if (seen <= 0) return;
        glow(c, discX, discY, discR * 5, ink[DISC], 0.34f * seen);
        c.save();
        p.setColor(0xFFFFFFFF);
        int a = alpha(mix(ink[DISC], 0xFFFFFFFF, light ? 0.05f : 0.28f), Math.min(1, seen * 1.2f)), b = alpha(mix(ink[DISC], tone(0xFF8A5F2C), 0.45f), Math.min(1, seen * 1.2f));
        p.setShader(new LinearGradient(discX - discR, discY - discR, discX + discR, discY + discR, a, b, Shader.TileMode.CLAMP));
        c.drawCircle(discX, discY, discR * 1.02f, p);
        p.setShader(null);
        c.restore();
    }

    /** A hill of lacquer: gold dust at its crest, thinning out below, and a line drawn along it. */
    private void hill(Canvas c, Path q, int colour, int seed, float top, float deep, float dust) {
        p.setColor(colour);
        c.drawPath(q, p);
        c.save();
        c.clipPath(q);
        p.setColor(0xFFFFFFFF);
        p.setShader(down(top, top + deep, alpha(gold(), light ? 0.30f : 0.26f), alpha(gold(), 0)));
        c.drawRect(0, top, w, top + deep, p);
        p.setShader(null);
        java.util.Random r = new java.util.Random(seed * 97L);
        int n = Math.round(420 * dust * Math.min(3, w / s));
        for (int i = 0; i < n; i++) {
            float z = r.nextFloat(), y = top + deep * z * z * 1.5f;
            p.setColor(alpha(gold(), (light ? 0.55f : 0.62f) * (1 - z) * (0.3f + 0.7f * r.nextFloat())));
            c.drawCircle(r.nextFloat() * w, y, Math.max(0.5f, s * (0.0010f + 0.0018f * r.nextFloat())), p);
        }
        c.restore();
        trace(c, q, alpha(gold(), light ? 0.85f : 0.80f), Math.max(1, s * 0.0034f));
    }

    @Override void front(Canvas c) {
        float end = h * ground;
        hill(c, massif(w * 0.36f, hz + s * 0.02f, s * summit(), 1, h + s), ink[LIT], 1, hz - s * (summit() - 0.02f), s * 0.26f, 1);
        hill(c, skyline(5, hz + (end - hz) * 0.34f, s * 0.13f, 3.8f, 0, h + s), ink[HILL], 2, hz - s * 0.03f, s * 0.16f, 0.8f);
        // still water: threads of gold
        float sea = hz + (end - hz) * 0.40f;
        c.save();
        c.clipRect(0, 0, w, h);
        for (int i = 0; i < 5; i++) {
            float y = sea + (end - sea) * (0.16f + 0.17f * i);
            line.setStrokeWidth(Math.max(0.8f, s * 0.0020f));
            for (int j = 0; j < 4; j++) { float x = w * (hash(i * 5 + j, 61) * 1.1f - 0.1f), l = w * (0.08f + 0.16f * hash(i * 5 + j, 62)); line.setColor(alpha(gold(), 0.16f + 0.22f * hash(i * 5 + j, 63))); c.drawLine(x, y, x + l, y, line); }
        }
        c.restore();
        hill(c, skyline(9, end + s * 0.030f, s * 0.075f, 2.4f, 0, h + s), ink[TREE], 3, end - s * 0.05f, s * 0.08f, 0.5f);
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.005f, end + s * 0.05f, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.005f, w, h + 1, p);
        p.setShader(null);
    }

    /** The gold catches the light here and there. */
    @Override void land(Canvas c, float t) {
        for (int i = 0; i < 16; i++) {
            float a = (float) Math.sin(t * (0.5f + 0.5f * hash(i, 71)) + i * 2.3f);
            if (a < 0.55f) continue;
            p.setColor(alpha(tone(light ? 0xFFFFFFFF : 0xFFFFF0CC), (a - 0.55f) * 1.8f));
            c.drawCircle(w * hash(i, 72), hz + s * (0.17f * hash(i, 73) - 0.04f), Math.max(0.8f, s * 0.0030f), p);
        }
    }

    @Override Bitmap cloud(int kind, int[] k) {
        Bitmap b = sheet(kind);
        Path q = puff(kind, b.getWidth(), b.getHeight());
        Canvas c = new Canvas(b);
        p.setColor(alpha(mix(k[HILL], k[LOW], light ? 0.70f : 0.28f), 0.92f));
        c.drawPath(q, p);
        trace(c, q, alpha(gold(), light ? 0.70f : 0.60f), Math.max(1, s * 0.0030f * Math.max(0.5f, detail)));
        return b;
    }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float r = Math.min(b.width() * 0.2f, Ui.u(2));
        p.setColor(gone ? accent : alpha(ink[INK], 0.20f));
        c.drawRoundRect(b, r, r, p);
    }
}
