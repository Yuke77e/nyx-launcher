package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Path;

/** Zinc: flat sheets of grey one before the other, a hairline on each; the sun is a plain disc, the moon a ring. */
final class VistaLayers extends Vista {
    private static final int[][] DARK = {
        { 0xFF09090B, 0xFF0C0C0F, 0xFF131316, 0xFFFAFAFA, 0xFF27272A, 0xFF1C1C1F, 0xFF111113, 0xFF18181B },
        { 0xFF0D0C0E, 0xFF1C1819, 0xFF33291F, 0xFFFBBF6A, 0xFF3A3533, 0xFF282524, 0xFF161414, 0xFF211E1D },
        { 0xFF18181B, 0xFF222226, 0xFF303036, 0xFFFDE8B0, 0xFF4A4A52, 0xFF333339, 0xFF1D1D20, 0xFF29292E },
        { 0xFF111113, 0xFF19191C, 0xFF26262A, 0xFFD4D4D8, 0xFF35353A, 0xFF26262A, 0xFF161618, 0xFF1F1F22 } };
    private static final int[][] LIGHT = {
        { 0xFFD4D4D8, 0xFFDEDEE2, 0xFFE8E8EB, 0xFFFFFFFF, 0xFFB4B4BB, 0xFFC8C8CE, 0xFFE0E0E4, 0xFFD2D2D7 },
        { 0xFFE6E2E0, 0xFFF1E9E2, 0xFFFAEFDF, 0xFFF59E3A, 0xFFC9BFB8, 0xFFDAD2CC, 0xFFEDE8E4, 0xFFE2DBD6 },
        { 0xFFF4F4F5, 0xFFF8F8F9, 0xFFFDFDFD, 0xFFFBBF24, 0xFFC4C4CB, 0xFFD6D6DB, 0xFFECECEF, 0xFFE0E0E4 },
        { 0xFFE0E0E3, 0xFFE8E8EA, 0xFFF0F0F2, 0xFFFFFFFF, 0xFFB9B9C0, 0xFFCCCCD1, 0xFFE6E6E9, 0xFFD8D8DC } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }

    private float hair() { return Math.max(1, s * 0.0030f); }

    @Override void back(Canvas c) {
        sky(c);
        stars(c, tone(0xFFFFFFFF), 0.55f);
        if (seen <= 0) return;
        int k = alpha(ink[DISC], Math.min(1, seen * 1.2f));
        float r = discR * 0.86f;
        Path ring = new Path();
        ring.addCircle(discX, discY, r * 1.7f, Path.Direction.CW);
        trace(c, ring, alpha(ink[INK], 0.10f * seen), hair());
        ring.reset();
        ring.addCircle(discX, discY, r, Path.Direction.CW);
        if (sun) { p.setColor(k); c.drawPath(ring, p); }
        else { p.setColor(alpha(ink[MID], seen)); c.drawPath(ring, p); trace(c, ring, k, hair() * 1.8f); }
        if (sun && light && cover < 1) trace(c, ring, alpha(ink[INK], 0.10f), hair());
    }

    private void sheet(Canvas c, Path q, int colour, float edge) {
        p.setColor(colour);
        c.drawPath(q, p);
        trace(c, q, alpha(ink[INK], edge), hair());
    }

    @Override void front(Canvas c) {
        float end = h * ground;
        sheet(c, massif(w * 0.36f, hz + s * 0.015f, s * summit(), 1, h + s), ink[LIT], light ? 0.16f : 0.20f);
        sheet(c, skyline(5, hz + (end - hz) * 0.30f, s * 0.12f, 4.2f, 0.12f, h + s), mix(ink[LIT], ink[HILL], 0.7f), light ? 0.13f : 0.16f);
        sheet(c, skyline(12, hz + (end - hz) * 0.66f, s * 0.10f, 3.4f, 0.05f, h + s), mix(ink[HILL], ink[TREE], 0.45f), light ? 0.11f : 0.13f);
        sheet(c, skyline(9, end + s * 0.010f, s * 0.060f, 2.6f, 0, h + s), ink[TREE], light ? 0.10f : 0.12f);
        if (small) return;
        p.setColor(ink[GROUND]);
        c.drawRect(0, end, w, h + 1, p);
        p.setColor(alpha(ink[INK], light ? 0.12f : 0.14f));
        c.drawRect(0, end, w, end + Math.max(1, s * 0.0024f), p);
    }

    /** A flat pill or two, with the same hairline. */
    @Override Bitmap cloud(int kind, int[] k) {
        Bitmap b = sheet(kind);
        Path q = puff(kind, b.getWidth(), b.getHeight());
        Canvas c = new Canvas(b);
        p.setColor(alpha(mix(k[LIT], k[LOW], light ? 0.75f : 0.35f), 0.94f));
        c.drawPath(q, p);
        trace(c, q, alpha(k[INK], light ? 0.16f : 0.20f), Math.max(1, s * 0.0032f * Math.max(0.5f, detail)));
        return b;
    }

    @Override void mist(Canvas c, float t) { bands(c, t, mix(ink[LIT], ink[LOW], 0.4f), 0.75f, 1); }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float r = Math.min(b.width() / 2, Ui.u(3));
        p.setColor(gone ? accent : alpha(ink[INK], 0.16f));
        c.drawRoundRect(b, r, r, p);
    }
}
