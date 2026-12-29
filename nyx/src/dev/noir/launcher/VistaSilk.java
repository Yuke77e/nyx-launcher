package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Path;

/** Aurore: soft hills under a veil of light that never stops moving. */
final class VistaSilk extends Vista {
    private static final int[][] DARK = {
        { 0xFF0C0D16, 0xFF16182C, 0xFF2A2D56, 0xFFF1F0FF, 0xFF2D3060, 0xFF20234A, 0xFF17182C, 0xFF20234A },
        { 0xFF1D1932, 0xFF553562, 0xFFC07E90, 0xFFFFE6CE, 0xFF6B466F, 0xFF422F5C, 0xFF241E38, 0xFF6B4668 },
        { 0xFF1C2A58, 0xFF3A5698, 0xFF90AADF, 0xFFFFF7E4, 0xFF5E7CBE, 0xFF3B5594, 0xFF212E54, 0xFF4C6BAE },
        { 0xFF1B1D27, 0xFF343845, 0xFF5D6373, 0xFFDCE0EA, 0xFF4B505F, 0xFF353947, 0xFF20222B, 0xFF3C414F } };
    private static final int[][] LIGHT = {
        { 0xFFA3A8D8, 0xFFBDBDE6, 0xFFDDD5F2, 0xFFFFFFFF, 0xFFB2B3DF, 0xFFCAC9EA, 0xFFE2E1F3, 0xFFC2C1E6 },
        { 0xFFC3B6E6, 0xFFF1C5D0, 0xFFFFE0C8, 0xFFFF9466, 0xFFE0BAD5, 0xFFEDD0DF, 0xFFF6E8EF, 0xFFF1CED6 },
        { 0xFFA6CAF7, 0xFFC9DEFB, 0xFFF0F4FD, 0xFFFFC65C, 0xFFB5CDF3, 0xFFCFDEF8, 0xFFE8EEFC, 0xFFC6DAF9 },
        { 0xFFC1C6D3, 0xFFD5D9E2, 0xFFEBEDF2, 0xFFFFFFFF, 0xFFC5CAD6, 0xFFD6DAE3, 0xFFE8EAF0, 0xFFD1D5DE } };
    /** colours of the veil at night, at sunset, by day, in bad weather */
    private static final int[][] VEIL = { { 0xFF46E6B4, 0xFF7A6BFF }, { 0xFFFF7FA8, 0xFF8E6BFF }, { 0xFFAFC6FF, 0xFFE9D8FF }, { 0xFF8E9AB8, 0xFF6F7690 } };
    private static final int[][] VEIL_LIGHT = { { 0xFF8FF0D8, 0xFFB7A6FF }, { 0xFFFFB199, 0xFFC9A6FF }, { 0xFFFFFFFF, 0xFFFFE1F1 }, { 0xFFFFFFFF, 0xFFDDE2EE } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }

    private final Bitmap[] veil = new Bitmap[2];

    /** One fold of the veil: bright along its lower edge, fading upwards in long threads. */
    private static Bitmap fold(int seed, int low, int high) {
        int bw = 160, bh = 64;
        int[] q = new int[bw * bh];
        for (int x = 0; x < bw; x++) {
            float a = x / (float) bw, edge = 0.70f + 0.17f * (float) Math.sin(a * 6.4f + seed * 2.1f) + 0.06f * (float) Math.sin(a * 14.7f + seed);
            float thread = 0.72f + 0.28f * (float) Math.sin(a * 61 + 3 * (float) Math.sin(a * 23 + seed)), ends = (float) Math.pow(Math.sin(Math.PI * a), 0.6);
            for (int y = 0; y < bh; y++) {
                float v = y / (float) bh, up = edge - v, i = up < 0 ? (float) Math.exp(-up * up * 700) : (float) Math.exp(-up * 4.6f) * smooth(v * 4);
                q[y * bw + x] = alpha(mix(low, high, Math.max(0, up) * 1.7f) | 0xFF000000, i * thread * ends);
            }
        }
        return Bitmap.createBitmap(q, bw, bh, Bitmap.Config.ARGB_8888);
    }

    @Override void back(Canvas c) {
        sky(c);
        stars(c, tone(0xFFFFFFFF), 1);
        glow(c, discX, discY, discR * (sun ? 7 : 5), ink[DISC], (sun ? 0.48f : 0.42f) * seen);
        p.setColor(alpha(ink[DISC], Math.min(1, seen * 1.2f)));
        if (seen > 0) c.drawCircle(discX, discY, discR * 0.86f, p);
        int[][] v = light ? VEIL_LIGHT : VEIL;
        float e = 1 - Math.min(1, Math.min(Math.abs(hour - rise), Math.abs(hour - set)) / 1.6f), bad = code == 3 || foggy() || wet(code) || snowy(code) ? 0.75f : 0;
        int[] k = mix(mix(mix(v[0], v[2], day), v[1], e), v[3], bad);
        for (int i = 0; i < 2; i++) veil[i] = fold(i * 3 + 1, tone(k[i]), tone(k[1 - i]));
    }

    @Override void air(Canvas c, float t) {
        float a = (light ? 0.75f : 0.62f) * (0.55f + 0.45f * (1 - day)) * (cover >= 1 ? 0.5f : 1);
        for (int i = 0; i < 2; i++) {
            float x = w * (0.08f * (float) Math.sin(t * 0.07f + i * 2.4f) - 0.18f + 0.06f * i), top = hz * (i == 0 ? -0.05f : 0.10f), tall = hz * (0.84f + 0.10f * (float) Math.sin(t * 0.11f + i));
            pic.setAlpha(Math.round(255 * a * (0.72f + 0.28f * (float) Math.sin(t * 0.23f + i * 1.9f))));
            box.set(x, top, x + w * 1.34f, top + tall);
            c.drawBitmap(veil[i], null, box, pic);
        }
        pic.setAlpha(255);
    }

    @Override void front(Canvas c) {
        float end = h * ground;
        Path far = skyline(2, hz + s * 0.01f, s * 0.26f, 4.4f, 0.10f, h), mid = skyline(5, hz + s * 0.01f, s * 0.135f, 5.6f, 0, h);
        fill(c, far, down(hz - s * 0.26f, hz, ink[LIT], mix(ink[LIT], ink[LOW], 0.55f)));
        fill(c, mid, down(hz - s * 0.13f, hz, ink[HILL], mix(ink[HILL], ink[LOW], 0.30f)));
        // the lake is a mirror
        p.setColor(0xFFFFFFFF);
        p.setShader(down(hz, end, mix(ink[WATER], ink[LOW], 0.42f), ink[WATER]));
        c.drawRect(0, hz, w, h, p);
        p.setShader(null);
        c.save();
        c.clipRect(0, hz, w, h);
        c.scale(1, -0.62f, 0, hz);
        fill(c, far, down(hz - s * 0.26f, hz, alpha(ink[LIT], 0.05f), alpha(ink[LIT], 0.60f)));
        fill(c, mid, down(hz - s * 0.13f, hz, alpha(ink[HILL], 0.10f), alpha(ink[HILL], 0.75f)));
        c.restore();
        p.setColor(alpha(ink[LOW], 0.6f));
        c.drawRect(0, hz - Math.max(1, s * 0.0016f), w, hz + Math.max(1, s * 0.0016f), p);
        // a near slope, then the card's own ground coming up like mist
        fill(c, skyline(9, end + s * 0.012f, s * 0.055f, 3.1f, 0, h), down(end - s * 0.05f, end + s * 0.05f, ink[TREE], mix(ink[TREE], ink[GROUND], 0.8f)));
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.02f, end + s * 0.07f, alpha(ink[GROUND], 0), ink[GROUND]));
        if (!small) c.drawRect(0, end - s * 0.02f, w, h, p);
        p.setShader(null);
    }

    @Override int flake() { return 0xFFFFFFFF; }

    @Override void land(Canvas c, float t) { if (!wet(code) && !snowy(code) && code != 3) glitter(c, t); }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float r = b.width() / 2;
        p.setColor(gone ? accent : alpha(ink[INK], 0.20f));
        c.drawRoundRect(b, r, r, p);
    }
}
