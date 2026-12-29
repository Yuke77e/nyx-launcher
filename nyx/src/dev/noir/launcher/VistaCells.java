package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.Path;

/** Hexagone: the whole picture laid in cells, sky, mountain and lake; their upper edges take the light, those of the crest are gold. */
final class VistaCells extends Vista {
    private static final int[][] DARK = {
        { 0xFF0A0A0C, 0xFF121216, 0xFF22222A, 0xFFFFE28A, 0xFF34343A, 0xFF232328, 0xFF151518, 0xFFFFC21A },
        { 0xFF17100D, 0xFF4A2A18, 0xFFC96F22, 0xFFFFDE86, 0xFF5A4030, 0xFF38291F, 0xFF1C1613, 0xFFFFC21A },
        { 0xFF1D3142, 0xFF3F6078, 0xFF93A8AE, 0xFFFFD75A, 0xFF565E60, 0xFF393E40, 0xFF1F2222, 0xFFFFC21A },
        { 0xFF1A1B1E, 0xFF303237, 0xFF5A5D62, 0xFFE8D9A0, 0xFF44464A, 0xFF2E3033, 0xFF1A1B1D, 0xFFD9A92E } };
    private static final int[][] LIGHT = {
        { 0xFFB0B0B6, 0xFFC6C6CA, 0xFFE3E2DF, 0xFFFFFFFF, 0xFFAFADA6, 0xFFC4C2BB, 0xFFDAD8D1, 0xFFB98200 },
        { 0xFFD9BCA4, 0xFFF3CFA2, 0xFFFDEBC8, 0xFFF08A1E, 0xFFC4AE92, 0xFFD3C2A9, 0xFFE4D9C8, 0xFFC98A00 },
        { 0xFF9FC4DC, 0xFFC8DFE9, 0xFFF3F4EE, 0xFFF5AE1E, 0xFFB5B3A8, 0xFFC9C7BC, 0xFFDEDCD3, 0xFFC98A00 },
        { 0xFFB5B6B9, 0xFFCBCCCD, 0xFFE4E4E2, 0xFFF7EBC2, 0xFFB3B2AD, 0xFFC5C4BF, 0xFFD8D7D2, 0xFFA8842E } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }
    @Override float round() { return 0; }

    private float r() { return Math.max(4, s * (small ? 0.028f : 0.024f)); }
    private final Path six = new Path();

    /** One cell, its joint left open; k: how light its upper edges are. */
    private void cell(Canvas c, float x, float y, float r, int colour, float k) {
        float q = r * 0.92f, z = q * 0.8660254f;
        six.reset();
        six.moveTo(x, y - q); six.lineTo(x + z, y - q / 2); six.lineTo(x + z, y + q / 2); six.lineTo(x, y + q); six.lineTo(x - z, y + q / 2); six.lineTo(x - z, y - q / 2); six.close();
        p.setColor(colour);
        c.drawPath(six, p);
        line.setStrokeWidth(Math.max(0.8f, r * 0.11f));
        line.setColor(alpha(light ? 0xFFFFFFFF : mix(colour, 0xFFFFFFFF, 0.55f), k));
        six.reset();
        six.moveTo(x - z, y + q * 0.45f); six.lineTo(x - z, y - q / 2); six.lineTo(x, y - q); six.lineTo(x + z, y - q / 2);
        c.drawPath(six, line);
    }

    private int skyAt(float y) { float a = Math.max(0, Math.min(1, y / hz)); return a < 0.55f ? mix(ink[TOP], ink[MID], a / 0.55f) : mix(ink[MID], ink[LOW], (a - 0.55f) / 0.45f); }

    @Override void back(Canvas c) {
        sky(c);
        float r = r(), sx = r * 1.7320508f, sy = r * 1.5f;
        stars(c, 0xFFFFFFFF, 0.6f);
        if (seen > 0) glow(c, discX, discY, discR * 4.6f, ink[DISC], (light ? 0.50f : 0.36f) * seen);
        for (int j = 0; j * sy < hz + r * 2; j++) for (int i = 0; i * sx < w + sx; i++) {
            float x = (i + (j % 2) * 0.5f) * sx, y = j * sy, d = (float) Math.hypot(x - discX, y - discY);
            boolean on = seen > 0 && d < discR * 1.15f;
            float n = hash(i * 7 + j * 131, 71), near = seen > 0 ? (float) Math.exp(-d * d / (s * s * 0.030f)) * seen : 0;
            if (on) { cell(c, x, y, r, mix(skyAt(y), ink[DISC], Math.min(1, 0.35f + seen)), 0.8f); continue; }
            // most of the sky is left open where the words are, its cells show towards the ground
            float a = past(y) * (0.10f + 0.34f * n + 0.45f * near);
            cell(c, x, y, r, alpha(mix(skyAt(y), light ? 0xFFFFFFFF : ink[DISC], 0.16f + 0.20f * near), a), 0.45f * a);
        }
    }

    private float crest(int i, float x) { return i == 0 ? hz + s * 0.02f - s * 0.25f * massif((x - w * 0.60f) / s * 1.05f) : hz + s * 0.055f - s * (0.040f + 0.085f * ridge(x / s * 1.7f, 23, 0.7f)); }

    @Override void front(Canvas c) {
        float r = r(), sx = r * 1.7320508f, sy = r * 1.5f, end = small ? h : h * ground;
        for (int j = 0; j * sy < end + r * 2; j++) for (int i = 0; i * sx < w + sx; i++) {
            float x = (i + (j % 2) * 0.5f) * sx, y = j * sy, a = crest(0, x), b = crest(1, x);
            if (y < Math.min(a, b)) continue;
            int row = y >= b ? 1 : 0;
            float top = row == 0 ? a : b, deep = Math.min(1, (y - top) / (s * 0.22f)), n = hash(i * 13 + j * 57, 72);
            boolean edge = y - top < sy;
            // joints darker than the cells: what is behind doesn't show
            p.setColor(row == 0 ? mix(ink[HILL], 0xFF000000, light ? 0.10f : 0.45f) : mix(ink[TREE], 0xFF000000, light ? 0.14f : 0.45f));
            hexa(c, x, y, r * 1.04f);
            float d = (x - discX) / (s * 0.40f), sun = (float) Math.exp(-d * d) * Math.max(0.25f, seen);
            int col = row == 0 ? mix(ink[LIT], ink[HILL], deep) : mix(ink[HILL], ink[TREE], 0.25f + 0.75f * deep);
            col = mix(col, light ? 0xFFFFFFFF : 0xFF000000, (light ? 0.30f : 0.28f) * n);
            if (edge) col = mix(col, ink[WATER], (row == 0 ? 0.80f : 0.45f) * (0.35f + 0.65f * sun));
            cell(c, x, y, r, col, edge ? 0.85f : light ? 0.55f : 0.30f);
        }
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.05f, end, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.05f, w, h + 1, p);
        p.setShader(null);
        p.setColor(ink[GROUND]);
        c.drawRect(0, end, w, h + 1, p);
    }

    private void hexa(Canvas c, float x, float y, float q) {
        float z = q * 0.8660254f;
        six.reset();
        six.moveTo(x, y - q); six.lineTo(x + z, y - q / 2); six.lineTo(x + z, y + q / 2); six.lineTo(x, y + q); six.lineTo(x - z, y + q / 2); six.lineTo(x - z, y - q / 2); six.close();
        c.drawPath(six, p);
    }

    /** Cells of the near range light up one after the other, as those of the ground do with the engine. */
    @Override void land(Canvas c, float t) {
        float r = r(), sx = r * 1.7320508f, sy = r * 1.5f, end = (small ? h : h * ground - s * 0.03f) - r;
        for (int j = (int) (hz / sy); j * sy < end; j++) for (int i = 0; i * sx < w + sx; i++) {
            float x = (i + (j % 2) * 0.5f) * sx, y = j * sy;
            if (y < crest(1, x) + sy) continue;
            float v = (float) Math.sin(t * 0.6f - (x + y) / s * 4.2f + hash(i * 5 + j * 91, 73) * 2.2f);
            if (v < 0.72f) continue;
            p.setColor(alpha(ink[WATER], (v - 0.72f) * (light ? 1.5f : 1.1f)));
            hexa(c, x, y, r * 0.90f);
        }
    }
}
