package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.SweepGradient;

/** Métal: plates of brushed steel cut out and laid one over the other, a bronze sun turned on a lathe. */
final class VistaSteel extends Vista {
    private static final int[][] DARK = {
        { 0xFF13171B, 0xFF1D2328, 0xFF2E363D, 0xFFDCE3E8, 0xFF434D56, 0xFF2E363D, 0xFF1F252A, 0xFF252C32 },
        { 0xFF272320, 0xFF4B4036, 0xFF917557, 0xFFF2C98E, 0xFF665A50, 0xFF433D38, 0xFF282624, 0xFF5E4E3E },
        { 0xFF37424B, 0xFF5B6974, 0xFF95A3AE, 0xFFF7D08E, 0xFF808D98, 0xFF58646E, 0xFF363F46, 0xFF66737E },
        { 0xFF292E33, 0xFF41484F, 0xFF646D75, 0xFFC8D0D6, 0xFF566069, 0xFF404950, 0xFF2B3136, 0xFF464F57 } };
    private static final int[][] LIGHT = {
        { 0xFFA2ADB7, 0xFFB6C0C8, 0xFFCDD4DA, 0xFFFFFFFF, 0xFFA8B3BC, 0xFFBFC8CF, 0xFFD4DADF, 0xFFB4BFC8 },
        { 0xFFC8BFB6, 0xFFDDCDB9, 0xFFF2E3CC, 0xFFC9813A, 0xFFC6BAAD, 0xFFD6CDC3, 0xFFE3DED7, 0xFFDBCAB7 },
        { 0xFFB6C7D4, 0xFFCFDAE3, 0xFFEEF3F6, 0xFFDB9A3C, 0xFFB0BDC8, 0xFFC7D1D9, 0xFFDCE2E7, 0xFFC2CFDA },
        { 0xFFB6BEC5, 0xFFC8CFD4, 0xFFDEE3E6, 0xFFF6F8F9, 0xFFB1BAC1, 0xFFC5CCD2, 0xFFD7DDE1, 0xFFBEC7CE } };
    private static BitmapShader brushed;

    @Override int[][] keys() { return light ? LIGHT : DARK; }
    @Override float round() { return 0.8f; }

    private final Paint skin = new Paint();
    private Bitmap disc;

    VistaSteel() { if (brushed == null) brushed = Wall.brushed(9); skin.setShader(brushed); }

    private void brush(Canvas c, Path q) { if (q == null) c.drawRect(0, 0, w, h, skin); else c.drawPath(q, skin); }

    /** A plate: its shadow on the one behind, its brushed face, a polished edge. */
    private void plate(Canvas c, Path q, float top, float foot, int colour) {
        int white = tone(0xFFFFFFFF);
        p.setShadowLayer(s * 0.030f, 0, -s * 0.004f, light ? 0x59202A32 : 0xB3000000);
        fill(c, q, down(top, foot, mix(colour, white, light ? 0.30f : 0.16f), mix(colour, 0xFF000000, light ? 0.06f : 0.22f)));
        p.clearShadowLayer();
        brush(c, q);
        c.save();
        c.clipPath(q);
        line.setShader(new LinearGradient(0, 0, s * 0.9f, s * 0.25f, new int[] { alpha(white, 0.95f), alpha(white, 0.20f), alpha(white, 0.75f), alpha(white, 0.12f), alpha(white, 0.95f) }, new float[] { 0, 0.3f, 0.46f, 0.72f, 1 }, Shader.TileMode.REPEAT));
        line.setColor(0xFFFFFFFF);
        line.setStrokeWidth(s * 0.0076f);
        c.drawPath(q, line);
        line.setShader(null);
        c.restore();
    }

    @Override void back(Canvas c) {
        sky(c);
        // a broad gleam across the sky
        p.setColor(0xFFFFFFFF);
        int white = tone(0xFFFFFFFF);
        p.setShader(new LinearGradient(w * 0.1f, 0, w * 0.1f + s * 0.8f, s * 0.5f, new int[] { alpha(white, 0), alpha(white, light ? 0.30f : 0.10f), alpha(white, 0) }, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, hz, p);
        p.setShader(null);
        brush(c, null);
        stars(c, white, 0.9f);
        glow(c, discX, discY, discR * 5, ink[DISC], (light ? 0.45f : 0.34f) * seen);
        disc = seen > 0 ? disc() : null;
    }

    /** Turned on a lathe: rays of light from the middle, fine rings, a bevel. */
    private Bitmap disc() {
        int n = Math.max(16, Math.round(discR * 2.5f)), white = tone(0xFFFFFFFF);
        float m = n / 2f, r = m * 0.80f;
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        int col = ink[DISC], dark = mix(col, 0xFF000000, light ? 0.30f : 0.42f), pale = mix(col, white, 0.72f);
        p.setColor(0xFFFFFFFF);
        p.setShadowLayer(m * 0.16f, 0, m * 0.05f, light ? 0x66202A32 : 0x99000000);
        p.setShader(new LinearGradient(0, 0, n, n, pale, dark, Shader.TileMode.CLAMP));
        c.drawCircle(m, m, r, p);
        p.clearShadowLayer();
        p.setShader(new SweepGradient(m, m, new int[] { col, pale, col, dark, col, pale, col, dark, col }, null));
        c.drawCircle(m, m, r * 0.90f, p);
        p.setShader(null);
        line.setStrokeWidth(Math.max(0.6f, n * 0.004f));
        for (int i = 1; i < 9; i++) { line.setColor(i % 2 == 0 ? 0x30FFFFFF : 0x26000000); Path q = new Path(); q.addCircle(m, m, r * 0.90f * i / 9, Path.Direction.CW); c.drawPath(q, line); }
        return b;
    }

    @Override void air(Canvas c, float t) {
        if (disc == null) return;
        float r = discR * 1.25f;
        c.save();
        c.translate(discX, discY);
        c.rotate(12 * (float) Math.sin(t * 0.25f));
        box.set(-r, -r, r, r);
        pic.setAlpha(Math.round(255 * Math.min(1, seen * 1.25f)));
        c.drawBitmap(disc, null, box, pic);
        pic.setAlpha(255);
        c.restore();
    }

    @Override void front(Canvas c) {
        float end = h * ground;
        plate(c, shape.mountain, hz - s * 0.32f, hz, ink[LIT]);
        plate(c, skyline(17, hz + s * 0.03f, s * 0.13f, 5.2f, 0.55f, h), hz - s * 0.10f, hz, ink[HILL]);
        // the lake: polished, streaked with light
        p.setColor(0xFFFFFFFF);
        p.setShader(new LinearGradient(0, hz, 0, end, new int[] { mix(ink[WATER], ink[LOW], 0.75f), ink[WATER], mix(ink[WATER], ink[LOW], 0.35f), ink[DEEP] }, new float[] { 0, 0.30f, 0.52f, 1 }, Shader.TileMode.CLAMP));
        c.drawRect(0, hz, w, h, p);
        p.setShader(null);
        c.save();
        c.clipRect(0, hz, w, h);
        brush(c, null);
        brush(c, null);
        c.restore();
        p.setColor(alpha(tone(0xFFFFFFFF), light ? 0.85f : 0.40f));
        c.drawRect(0, hz, w, hz + Math.max(1, s * 0.003f), p);
        if (small) { plate(c, skyline(33, end + s * 0.02f, s * 0.07f, 3.4f, 0.9f, h + s), end - s * 0.04f, h, ink[TREE]); return; }
        // the plate the figures are engraved on
        Path q = new Path();
        q.moveTo(-s, h + s);
        q.lineTo(-s, end - s * 0.035f);
        q.lineTo(w * 0.40f, end - s * 0.035f);
        q.lineTo(w * 0.40f + s * 0.045f, end);
        q.lineTo(w + s, end);
        q.lineTo(w + s, h + s);
        q.close();
        plate(c, q, end - s * 0.04f, h, mix(ink[TREE], ink[GROUND], 0.55f));
    }

    @Override void land(Canvas c, float t) { if (!wet(code) && !snowy(code) && code != 3) glitter(c, t); }

    @Override Bitmap cloud(int kind, int[] k) {
        Bitmap b = sheet(kind);
        float cw = b.getWidth(), ch = b.getHeight(), sh = ch * 0.07f;
        Path q = puff(kind, cw * 0.94f, ch * 0.86f);
        q.offset(cw * 0.03f, sh * 0.6f);
        Canvas c = new Canvas(b);
        int white = tone(0xFFFFFFFF);
        p.setShadowLayer(sh, 0, sh * 0.6f, light ? 0x59202A32 : 0x99000000);
        fill(c, q, down(0, ch, mix(k[CLOUD], white, light ? 0.5f : 0.30f), k[CLOUD2]));
        p.clearShadowLayer();
        brush(c, q);
        c.save();
        c.clipPath(q);
        trace(c, q, alpha(white, light ? 0.90f : 0.42f), Math.max(1, ch * 0.028f));
        c.restore();
        return b;
    }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float r = b.width() * 0.22f;
        int col = gone ? accent : mix(ink[GROUND], ink[INK], light ? 0.26f : 0.30f);
        p.setColor(0xFFFFFFFF);
        p.setShader(new LinearGradient(b.left, 0, b.right, 0, new int[] { mix(col, 0xFFFFFFFF, 0.42f), col, mix(col, 0xFF000000, 0.34f) }, null, Shader.TileMode.CLAMP));
        c.drawRoundRect(b, r, r, p);
        p.setShader(null);
    }
}
