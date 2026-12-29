package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/** Orbite: the edge of the Earth from a station, its thin blue air, the sun coming over it, the clouds lying on the ground, the towns at night. */
final class VistaLimb extends Vista {
    private static final int[][] DARK = {
        { 0xFF01030A, 0xFF030818, 0xFF0A1C3E, 0xFFF4FAFF, 0xFF123464, 0xFF081A36, 0xFF030A18, 0xFF3C86E8 },
        { 0xFF050614, 0xFF1C1838, 0xFF8A4A4E, 0xFFFFE6BE, 0xFF3A4A78, 0xFF1B2850, 0xFF0A1024, 0xFFFF9A5E },
        { 0xFF061226, 0xFF0F2C56, 0xFF2E6CB4, 0xFFFFF8E4, 0xFF2B6CB0, 0xFF174A86, 0xFF0B2A54, 0xFF8CCBFF },
        { 0xFF0C1119, 0xFF1D2733, 0xFF445364, 0xFFE4ECF4, 0xFF3C4C5E, 0xFF263240, 0xFF141C26, 0xFF8AA2BC } };
    private static final int[][] LIGHT = {
        { 0xFFB7C6DC, 0xFFCAD6E8, 0xFFE2EAF4, 0xFFFFFFFF, 0xFF9DB6D6, 0xFFB4C7E0, 0xFFD2DDEC, 0xFFFFFFFF },
        { 0xFFC3BEDB, 0xFFE8CFD2, 0xFFFFE8D4, 0xFFF59A4A, 0xFFB3BCDC, 0xFFC7CBE4, 0xFFDEE0EF, 0xFFFFF1E2 },
        { 0xFFB2D4F2, 0xFFCFE4F6, 0xFFEEF6FC, 0xFFF7B441, 0xFF86B9E6, 0xFFA5CBEC, 0xFFCDE2F4, 0xFFFFFFFF },
        { 0xFFB4C0CC, 0xFFCAD3DC, 0xFFE4E9EE, 0xFFFFFFFF, 0xFFA5B3C1, 0xFFBAC5D0, 0xFFD5DCE3, 0xFFFFFFFF } };

    @Override int[][] keys() { return light ? LIGHT : DARK; }

    /** the middle of the Earth and its radius */
    private float ex() { return w * 0.56f; }
    private float er() { return Math.max(w, s) * 1.35f; }
    private float ey() { return hz - s * 0.055f + er(); }

    @Override void back(Canvas c) {
        sky(c);
        // up there the stars are never far
        for (int i = 0; i < shape.stars.length; i += 3) {
            p.setColor(alpha(light ? 0xFFFFFFFF : 0xFFEAF4FF, (light ? 0.5f : 0.35f + 0.55f * (1 - day)) * shape.stars[i + 2] * past(shape.stars[i + 1])));
            c.drawCircle(shape.stars[i], shape.stars[i + 1], s * (0.0014f + 0.0020f * shape.stars[i + 2]), p);
        }
        // the air: a glow that hugs the edge, stronger under the sun
        float r = er(), up = s * 0.115f;
        p.setColor(0xFF000000);
        p.setShader(new RadialGradient(ex(), ey(), r + up, new int[] { 0, alpha(ink[WATER], light ? 0.95f : 0.70f), alpha(ink[WATER], light ? 0.40f : 0.22f), ink[WATER] & 0xFFFFFF }, new float[] { r / (r + up) * 0.995f, r / (r + up), (r + up * 0.28f) / (r + up), 1 }, Shader.TileMode.CLAMP));
        c.drawCircle(ex(), ey(), r + up, p);
        p.setShader(null);
        if (seen <= 0) return;
        float a = Math.min(1, seen * 1.2f), q = discR * 0.74f;
        glow(c, discX, discY, discR * 6.2f, ink[DISC], (light ? 0.55f : 0.50f) * seen);
        p.setColor(alpha(ink[DISC], a));
        c.drawCircle(discX, discY, q, p);
        if (!sun) return;
        // no air there: the rays of the lens are sharp
        for (int i = 0; i < 4; i++) {
            double g = Math.PI * (i / 4.0) + 0.35;
            float l = discR * (i % 2 == 0 ? 4.4f : 2.7f), x = (float) Math.cos(g) * l, y = (float) Math.sin(g) * l;
            line.setColor(0xFF000000);
            line.setShader(new LinearGradient(discX - x, discY - y, discX + x, discY + y, new int[] { ink[DISC] & 0xFFFFFF, alpha(ink[DISC], 0.75f * a), ink[DISC] & 0xFFFFFF }, null, Shader.TileMode.CLAMP));
            line.setStrokeWidth(Math.max(1, s * 0.0030f));
            c.drawLine(discX - x, discY - y, discX + x, discY + y, line);
            line.setShader(null);
        }
    }

    /** A point on the ground: a, 0 to 1 from left to right; z, 0 at the edge, 1 at the foot of the picture. */
    private float gx(float a, float z) { return ex() + (a - 0.56f) * w * (0.92f + 0.55f * z); }
    private float gy(float x, float z) { float r = er(), d = x - ex(), y = ey() - (float) Math.sqrt(Math.max(0, r * r - d * d)); return y + ((small ? h : h * ground) - y) * (float) Math.pow(z, 1.55); }

    @Override void front(Canvas c) {
        float end = small ? h : h * ground, r = er();
        c.save();
        Path globe = new Path();
        globe.addCircle(ex(), ey(), r, Path.Direction.CW);
        fill(c, globe, down(hz - s * 0.055f, end, ink[LIT], ink[TREE]));
        c.clipPath(globe);
        // land in patches, squeezed towards the edge
        java.util.Random k = new java.util.Random(19);
        int soil = light ? mix(ink[LIT], tone(0xFFE9DFC6), 0.62f) : mix(ink[HILL], tone(0xFF8C8058), 0.10f + 0.42f * day);
        for (int i = 0; i < 46; i++) {
            float z = 0.06f + 0.94f * (i / 46f), a = 0.22f + 0.52f * k.nextFloat() + 0.16f * (float) Math.sin(i * 0.33f), x = gx(a, z), y = gy(x, z), rx = s * (0.05f + 0.10f * k.nextFloat()) * (0.45f + z), ry = rx * (0.10f + 0.34f * z);
            p.setColor(alpha(mix(soil, light ? 0xFFFFFFFF : 0xFF000000, 0.22f * k.nextFloat()), light ? 0.60f : 0.72f));
            box.set(x - rx, y - ry, x + rx, y + ry);
            c.drawOval(box, p);
        }
        // more air towards the edge
        p.setColor(0xFFFFFFFF);
        p.setShader(new RadialGradient(ex(), ey(), r, new int[] { 0, 0, alpha(ink[WATER], light ? 0.55f : 0.30f), alpha(mix(ink[WATER], 0xFFFFFFFF, 0.35f), light ? 0.95f : 0.80f) }, new float[] { 0, 1 - s * 0.16f / r, 1 - s * 0.030f / r, 1 }, Shader.TileMode.CLAMP));
        c.drawCircle(ex(), ey(), r, p);
        p.setShader(null);
        // the light of the sun on the sea
        if (seen > 0) { float y = gy(discX, 0.30f); p.setShader(new RadialGradient(discX, y, s * 0.24f, alpha(ink[DISC], (light ? 0.50f : 0.32f) * seen), ink[DISC] & 0xFFFFFF, Shader.TileMode.CLAMP)); c.save(); c.scale(1, 0.42f, discX, y); c.drawCircle(discX, y, s * 0.24f, p); c.restore(); p.setShader(null); }
        c.restore();
        line.setStyle(Paint.Style.STROKE);
        line.setColor(alpha(mix(ink[WATER], 0xFFFFFFFF, light ? 0.6f : 0.45f), 0.95f));
        line.setStrokeWidth(Math.max(1, s * 0.0036f));
        c.drawCircle(ex(), ey(), r, line);
        if (small) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(down(end - s * 0.05f, end, alpha(ink[GROUND], 0), ink[GROUND]));
        c.drawRect(0, end - s * 0.05f, w, h + 1, p);
        p.setShader(null);
        p.setColor(ink[GROUND]);
        c.drawRect(0, end, w, h + 1, p);
    }

    @Override void clouds(Canvas c, float t) { }

    /** Clouds seen from above, the towns once it is dark, the station that passes. */
    @Override void land(Canvas c, float t) {
        float end = small ? h : h * ground - s * 0.03f, dark = Math.max(0, 1 - day / 0.45f) * (1 - 0.55f * cover);
        if (dark > 0) for (int i = 0; i < 150; i++) {
            float z = 0.03f + 0.97f * hash(i, 81), knot = hash(i % 13, 82), a = 0.16f + 0.62f * knot + 0.10f * (hash(i, 83) - 0.5f), x = gx(a, z), y = gy(x, z), q = s * (0.0016f + 0.0030f * hash(i, 84)) * (0.6f + 0.7f * z);
            if (y > end) continue;
            float tw = 0.75f + 0.25f * (float) Math.sin(t * (0.8f + hash(i, 85)) + i);
            p.setColor(alpha(light ? 0xFFFFC46A : tone(0xFFFFC27A), dark * tw * 0.22f)); c.drawCircle(x, y, q * 3.2f, p);
            p.setColor(alpha(light ? 0xFFFFE0A8 : tone(0xFFFFE6BC), dark * tw * 0.95f)); c.drawCircle(x, y, q, p);
        }
        int n = code == 0 ? 0 : Math.round(5 + 34 * cover), col = light ? 0xFFFFFFFF : mix(ink[LOW], 0xFFFFFFFF, 0.22f + 0.63f * day);
        for (int i = 0; i < n; i++) {
            float z = 0.04f + 0.90f * hash(i, 86), a = frac(hash(i, 87) + t * 0.0030f) * 1.3f - 0.15f, x = gx(a, z);
            for (int j = 0; j < 4; j++) {
                float u = x + s * (0.030f * j - 0.045f) * (0.5f + z) * 1.5f, y = gy(u, z) + s * 0.008f * (hash(i * 4 + j, 88) - 0.5f) * (0.4f + z), rx = s * (0.022f + 0.040f * hash(i * 4 + j, 89)) * (0.5f + z), ry = rx * (0.10f + 0.28f * z);
                if (y + ry > end) continue;
                p.setColor(alpha(col, light ? 0.42f : 0.30f));
                box.set(u - rx, y - ry, u + rx, y + ry);
                c.drawOval(box, p);
            }
        }
        // the station: a point and its way behind it
        float q = frac(t * 0.022f), x = w * (-0.1f + 1.2f * q), y = gy(x, 0) - s * (0.050f + 0.030f * (float) Math.sin(q * 3.14f));
        line.setColor(0xFF000000);
        line.setShader(new LinearGradient(x - s * 0.16f, 0, x, 0, ink[INK] & 0xFFFFFF, alpha(ink[INK], 0.65f), Shader.TileMode.CLAMP));
        line.setStrokeWidth(Math.max(1, s * 0.0024f));
        float back = x - s * 0.16f;
        c.drawLine(back, gy(back, 0) - s * (0.050f + 0.030f * (float) Math.sin(Math.max(0, (back / w + 0.1f) / 1.2f) * 3.14f)), x, y, line);
        line.setShader(null);
        p.setColor(light ? ink[INK] : 0xFFFFFFFF);
        c.drawCircle(x, y, s * 0.0050f, p);
    }
}
