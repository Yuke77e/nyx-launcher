package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import java.util.Random;

/** Papier: sheets cut with scissors, one before the other, each with its shadow. */
final class VistaPaper extends Vista {
    private static final int[][] DARK = {
        { 0xFF26262B, 0xFF33333A, 0xFF45444B, 0xFFF3E2BE, 0xFF56504F, 0xFF443C36, 0xFF322A23, 0xFF3B4148 },
        { 0xFF5E372B, 0xFF9C5A3E, 0xFFD5945F, 0xFFF9DDA8, 0xFF8E5944, 0xFF654232, 0xFF3F2C23, 0xFF9E654B },
        { 0xFF4E7074, 0xFF75928C, 0xFFC9BB94, 0xFFF3C869, 0xFF90906C, 0xFF656F50, 0xFF424636, 0xFF52787C },
        { 0xFF45413B, 0xFF605A51, 0xFF827A6D, 0xFFDCD1BC, 0xFF716A5F, 0xFF544E46, 0xFF3B3630, 0xFF5E5E5B } };
    private static final int[][] LIGHT = {
        { 0xFFB3B8C6, 0xFFC8CAD1, 0xFFDED8CF, 0xFFFFF9E9, 0xFFA6A8B3, 0xFFC0BCB8, 0xFFDCD4C6, 0xFFACB4C4 },
        { 0xFFF1BC97, 0xFFF7D3AC, 0xFFFCE9CB, 0xFFC54A2A, 0xFFDB9F80, 0xFFE5BE9C, 0xFFF0DDC2, 0xFFE9AE8F },
        { 0xFFC2DAD4, 0xFFDAE6D6, 0xFFF6EDD7, 0xFFE28431, 0xFFAEC3A4, 0xFFC8D3AC, 0xFFE5E1C5, 0xFF97C1BF },
        { 0xFFD2CDC1, 0xFFDFDACE, 0xFFEDE8DC, 0xFFFAF6EC, 0xFFC1B9AB, 0xFFD1CABD, 0xFFE2DBCE, 0xFFBABAB3 } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }
    @Override int foot() { return pal.cardFilled; }
    @Override int shade() { return 0; }
    @Override float round() { return 0.35f; }

    private final Paint grain = new Paint();
    private static BitmapShader day_, night_;
    /** two sheets of water, moved apart */
    private final Bitmap[] wave = new Bitmap[2];
    private float waveTop, waveTall;

    /** A sheet with its shadow on what is behind. */
    private void sheet(Canvas c, Path q, int colour, float deep) {
        p.setShader(null);
        p.setShadowLayer(s * 0.026f * deep, s * 0.004f * deep, -s * 0.003f * deep, light ? 0x523B2412 : 0x99000000);
        p.setColor(colour);
        c.drawPath(q, p);
        p.clearShadowLayer();
        c.drawPath(q, grain);
        // the cut edge catches the light
        c.save();
        c.clipPath(q);
        trace(c, q, alpha(tone(0xFFFFFFFF), light ? 0.55f : 0.16f), Math.max(1, s * 0.0040f));
        c.restore();
    }

    @Override void back(Canvas c) {
        if (day_ == null) { day_ = Wall.paper(true, 0x6B4A2A); night_ = Wall.paper(false, 0x6B4A2A); }
        grain.setShader(light ? day_ : night_);
        c.drawColor(ink[TOP]);
        c.drawRect(0, 0, w, h, grain);
        stars(c, tone(0xFFFFF3D8), 1);
        // the sky in three sheets, bright at the foot
        if (seen > 0) {
            // rings cut around the sun
            for (int i = 3; i >= 1; i--) {
                Path q = new Path();
                q.addCircle(discX, discY, discR * (1 + 0.62f * i), Path.Direction.CW);
                sheet(c, q, mix(ink[TOP], ink[DISC], (0.36f - 0.09f * i) * Math.min(1, seen * 1.2f)), 0.42f);
            }
        }
        Path q = skyline(41, hz - s * 0.02f, s * 0.12f, 3.3f, 0, h);
        if (seen > 0) {
            Path d = new Path();
            d.addCircle(discX, discY, discR, Path.Direction.CW);
            sheet(c, d, mix(ink[MID], ink[DISC], Math.min(1, seen * 1.3f)), 0.7f);
        }
        sheet(c, q, mix(ink[MID], ink[LOW], 0.4f), 0.7f);
    }

    @Override void front(Canvas c) {
        float end = h * ground;
        // a folded mountain: one side in the light, one in the shade
        sheet(c, shape.mountain, ink[LIT], 1);
        c.save();
        c.clipPath(shape.mountain);
        p.setColor(alpha(mix(ink[LIT], light ? tone(0xFF5A4636) : 0xFF000000, light ? 0.26f : 0.36f), 0.85f));
        for (Path f : shape.facets) c.drawPath(f, p);
        c.restore();
        sheet(c, skyline(44, hz + s * 0.02f, s * 0.13f, 5.4f, 0.05f, h), ink[HILL], 0.9f);
        // pines, cut in one go
        Path trees = new Path();
        Random r = new Random(5);
        for (float x = w - s * 0.44f; x < w + s * 0.05f; x += s * (0.040f + 0.02f * r.nextFloat())) fir(trees, x, hz + s * 0.02f, s * (0.09f + 0.12f * r.nextFloat() * (0.5f + 0.5f * (x - w + s * 0.44f) / (s * 0.44f))));
        for (float x = s * 0.02f; x < s * 0.17f; x += s * 0.045f) fir(trees, x, hz + s * 0.02f, s * (0.06f + 0.05f * r.nextFloat()));
        sheet(c, trees, mix(ink[HILL], light ? tone(0xFF4E5B3C) : ink[TREE], light ? 0.42f : 0.75f), 0.6f);
        // water, sheet after sheet
        Path q = new Path();
        q.addRect(-s, hz, w + s, h + s, Path.Direction.CW);
        sheet(c, q, mix(ink[WATER], ink[LOW], 0.38f), 0.6f);
        waveTop = hz + (end - hz) * 0.20f;
        waveTall = end - waveTop + s * 0.12f;
        for (int i = 0; i < 2; i++) {
            int bw = Math.round((w + s * 0.16f) * detail), bh = Math.max(1, Math.round(waveTall * detail));
            if (wave[i] == null || wave[i].getWidth() != bw || wave[i].getHeight() != bh) wave[i] = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888); else wave[i].eraseColor(0);
            Canvas v = new Canvas(wave[i]);
            v.scale(detail, detail);
            sheet(v, scallops(w + s * 0.16f, s * (0.055f + (end - waveTop) / s * 0.36f * i), s * (0.115f + 0.035f * i), waveTall + s), mix(ink[WATER], ink[TREE], 0.10f + 0.26f * i), 0.7f);
        }
        near = null;
        if (small) return;
        near = page(near);
        Canvas n = new Canvas(near);
        n.scale(detail, detail);
        sheet(n, skyline(47, end - s * 0.012f, s * 0.045f, 3.0f, 0, h + s), ink[TREE], 0.9f);
        q = new Path();
        q.addRect(-s, end + s * 0.002f, w + s, h + s, Path.Direction.CW);
        sheet(n, q, ink[GROUND], 0.9f);
    }
    /** what stands before the water */
    private Bitmap near;

    private static Path scallops(float wide, float y, float each, float bottom) {
        Path q = new Path();
        q.moveTo(-each, bottom);
        q.lineTo(-each, y);
        for (float x = -each; x < wide + each; x += each) q.quadTo(x + each / 2, y - each * 0.34f, x + each, y);
        q.lineTo(wide + each * 2, bottom);
        q.close();
        return q;
    }

    private static void fir(Path q, float x, float base, float tall) {
        float b = tall * 0.24f;
        Path one = new Path();
        one.moveTo(x, base - tall);
        one.lineTo(x + b * 0.58f, base - tall * 0.58f); one.lineTo(x + b * 0.34f, base - tall * 0.58f);
        one.lineTo(x + b * 0.80f, base - tall * 0.30f); one.lineTo(x + b * 0.50f, base - tall * 0.30f);
        one.lineTo(x + b, base); one.lineTo(x - b, base);
        one.lineTo(x - b * 0.50f, base - tall * 0.30f); one.lineTo(x - b * 0.80f, base - tall * 0.30f);
        one.lineTo(x - b * 0.34f, base - tall * 0.58f); one.lineTo(x - b * 0.58f, base - tall * 0.58f);
        one.close();
        q.op(one, Path.Op.UNION);
    }

    @Override void land(Canvas c, float t) {
        for (int i = 0; i < 2; i++) {
            if (wave[i] == null) return;
            float x = -s * 0.08f + s * 0.045f * (float) Math.sin(t * 0.42f + i * 2.2f), y = waveTop + s * 0.004f * (float) Math.sin(t * 0.7f + i);
            box.set(x, y, x + w + s * 0.16f, y + waveTall);
            c.save();
            c.clipRect(0, 0, w, h);
            c.drawBitmap(wave[i], null, box, pic);
            c.restore();
            if (i == 0) ship(c, t);
        }
        if (near != null) { box.set(0, 0, w, h); c.drawBitmap(near, null, box, pic); }
    }

    @Override void mist(Canvas c, float t) { bands(c, t, light ? tone(0xFFFFFDF7) : mix(ink[LOW], tone(0xFFF5EAD8), 0.25f), light ? 0.55f : 0.34f, 1); }

    /** A folded boat. */
    private void ship(Canvas c, float t) {
        float x = w * 0.42f + s * 0.008f * (float) Math.sin(t * 0.42f), y = waveTop + (h * ground - waveTop) * 0.36f + s * 0.004f * (float) Math.sin(t * 0.9f), l = s * 0.052f;
        int pale = light ? tone(0xFFFFFDF7) : mix(tone(0xFFF5EAD8), ink[WATER], 0.12f);
        c.save();
        c.rotate(2.4f * (float) Math.sin(t * 0.9f), x, y);
        wing.reset(); wing.moveTo(x, y - l * 1.15f); wing.lineTo(x + l * 0.62f, y - l * 0.30f); wing.lineTo(x - l * 0.62f, y - l * 0.30f); wing.close();
        p.setColor(mix(pale, 0xFF000000, light ? 0.10f : 0.22f));
        c.drawPath(wing, p);
        wing.reset(); wing.moveTo(x - l, y - l * 0.42f); wing.lineTo(x, y - l * 0.16f); wing.lineTo(x + l, y - l * 0.42f); wing.lineTo(x + l * 0.62f, y + l * 0.28f); wing.lineTo(x - l * 0.62f, y + l * 0.28f); wing.close();
        p.setColor(pale);
        c.drawPath(wing, p);
        c.restore();
    }

    @Override Bitmap cloud(int kind, int[] k) {
        Bitmap b = sheet(kind);
        float cw = b.getWidth(), ch = b.getHeight(), sh = ch * 0.09f;
        Path q = puff(kind, cw * 0.92f, ch * 0.84f);
        q.offset(cw * 0.04f, sh * 0.3f);
        Canvas c = new Canvas(b);
        p.setShader(null);
        p.setShadowLayer(sh, sh * 0.2f, sh * 0.6f, light ? 0x523B2412 : 0x99000000);
        p.setColor(light ? mix(k[LOW], tone(0xFFFFFDF7), 0.75f) : k[CLOUD]);
        c.drawPath(q, p);
        p.clearShadowLayer();
        c.drawPath(q, grain);
        return b;
    }

    @Override void rain(Canvas c, float t) {
        int n = Math.round((16 + 34 * fall(code)) * Math.min(2.2f, w / s));
        float g = h * ground;
        for (int i = 0; i < n; i++) {
            float z = hash(i, 11), a = hash(i, 12) + t * (0.7f + 0.4f * z), y = frac(a) * (g + s * 0.06f) - s * 0.03f, x = hash(i + (int) Math.floor(a) * 13, 13) * w, r = s * (0.0050f + 0.0045f * z);
            if (y + r * 2 > g) continue;
            wing.reset();
            wing.moveTo(x, y - r * 2.6f);
            wing.quadTo(x + r * 1.2f, y - r * 0.4f, x + r * 0.9f, y + r * 0.2f);
            wing.quadTo(x, y + r * 1.4f, x - r * 0.9f, y + r * 0.2f);
            wing.quadTo(x - r * 1.2f, y - r * 0.4f, x, y - r * 2.6f);
            p.setColor(alpha(light ? mix(tone(0xFF4C7F8C), ink[WATER], 0.25f + 0.4f * z) : mix(ink[WATER], tone(0xFFF5EAD8), 0.35f + 0.3f * z), past(y)));
            c.drawPath(wing, p);
        }
    }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float r = b.width() * 0.10f;
        p.setColor(gone ? accent : mix(ink[GROUND], ink[INK], 0.24f));
        c.drawRoundRect(b, r, r, p);
    }
}
