package dev.noir.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;

import java.io.InputStream;

/**
 * The car seen from above, in layers taken from the 3D model (tools/car3d/layers.py, which prints the numbers below): its body, then the doors, the bonnet
 * and the tailgate, shut and open. Each theme paints them its own way.
 */
final class CarTop {
    /** size of the whole picture, pixels for a metre, and where its corner is (metres from the middle of the car) */
    static final int W = 290, H = 639;
    private static final float PPM = 132, X0 = 1.10f, Z0 = 2.42f;
    private static final int[] BODY = { 30, 22 };
    /** corner of each part in the picture, in the order of Car.open: front left and right, rear left and right, tailgate, bonnet */
    private static final int[][] SHUT = { { 9, 205 }, { 222, 205 }, { 29, 343 }, { 222, 343 }, { 58, 556 }, { 52, 42 } },
            OPEN = { { 9, 205 }, { 222, 205 }, { 29, 343 }, { 222, 343 }, { 58, 557 }, { 52, 73 } };
    private static final int[] FILE = { 1, 2, 3, 4, 6, 5 };
    /** hinges of the doors, and how far they open */
    private static final float[][] HINGE = { { -0.87f, -0.859f, 62 }, { 0.87f, -0.859f, -62 }, { -0.839f, 0.192f, 66 }, { 0.839f, 0.192f, -66 } };
    /** where the tailgate and the bonnet turn, and how much of their open length they cover when shut */
    private static final float[] FOLD = { 557, 191 }, FLAT = { 50 / 82f, 144 / 119f };

    /** as it is; in lines; as glass; in flat tones; in cut paper; as marks for a picture made of dots */
    static final int REAL = 0, LINES = 1, GLASS = 2, TONES = 3, PAPER = 4, DOTS = 5;

    private final int style;
    private final Bitmap body;
    private final Bitmap[] shut = new Bitmap[6], open = new Bitmap[6], under = new Bitmap[13];
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), dark = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Matrix m = new Matrix();

    /** @param base colour of the car (its lines, its paint...), glass that of its windows, hot that of what is open */
    CarTop(Context c, int style, int base, int glass, int hot) {
        this.style = style;
        body = layer(c, "body", base, glass, 0);
        for (int i = 0; i < 6; i++) {
            shut[i] = layer(c, "shut" + FILE[i], base, glass, 0);
            open[i] = layer(c, "open" + FILE[i], hot, Landscape.mix(hot, glass, 0.55f), 1);
        }
        if (style != PAPER) return;
        dark.setColorFilter(new PorterDuffColorFilter(Ui.isLight ? 0xFF4A2E16 : 0xFF000000, PorterDuff.Mode.SRC_IN));
        dark.setAlpha(Ui.isLight ? 0x66 : 0xA8);
        under[12] = shadow(body);
        for (int i = 0; i < 6; i++) { under[i] = shadow(shut[i]); under[6 + i] = shadow(open[i]); }
    }

    private static Bitmap read(Context c, String name) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inPremultiplied = false;
        o.inScaled = false;
        try (InputStream in = c.getAssets().open("car/doors/" + name + ".png")) { return BitmapFactory.decodeStream(in, null, o); }
        catch (Exception e) { return null; }
    }

    private static float light(int q) { return ((q >> 16 & 255) * 0.30f + (q >> 8 & 255) * 0.59f + (q & 255) * 0.11f) / 255; }
    private static int faded(int c, float a) { return c & 0xFFFFFF | Math.max(0, Math.min(255, Math.round(a * 255))) << 24; }

    private Bitmap layer(Context c, String name, int base, int glass, int hot) {
        boolean real = style == REAL || style == GLASS || style == DOTS;
        Bitmap b = read(c, name + "m"), r = real ? read(c, name + "r") : null;
        if (b == null || real && r == null) return null;
        int w = b.getWidth(), h = b.getHeight();
        int[] q = new int[w * h], pic = new int[w * h];
        b.getPixels(q, 0, w, 0, 0, w, h);
        if (real) r.getPixels(pic, 0, w, 0, 0, w, h);
        Tone tone = Ui.theme.tone;
        for (int i = 0; i < q.length; i++) {
            float a = (q[i] >>> 24) / 255f, line = (q[i] >> 16 & 255) / 255f, kind = (q[i] >> 8 & 255) / 255f, y = real ? light(pic[i]) : 0;
            if (a == 0) { q[i] = 0; continue; }
            int k;
            switch (style) {
                case LINES:
                    // hardly a tone on what is painted, nothing on the windows
                    k = Landscape.mix(glass, base, (hot == 1 ? 0.30f : 0.09f) * Math.max(0, kind - 0.2f) + (hot == 1 ? 0.12f : 0));
                    k = faded(Landscape.mix(k, base, line), a);
                    break;
                case GLASS: {
                    float body = 0.10f + (hot == 1 ? 0.42f : 0.50f) * (hot == 1 ? 0.45f + 0.55f * y : y * y);
                    k = faded(Landscape.mix(base, 0xFFFFFFFF, hot == 1 ? 0.35f * y : 0), a * Math.min(1, body + (hot == 1 ? 0.45f : 0.34f) * line + (hot == 1 && Ui.isLight ? 0.18f : 0)));
                    break;
                }
                case TONES: case PAPER: {
                    // paint, windows, lamps and trims
                    float g = kind > 0.88f ? 0 : kind < 0.2f ? 1 : kind < 0.45f ? 0.86f : kind < 0.6f ? 0.42f : 0.22f;
                    k = faded(Landscape.mix(Landscape.mix(base, glass, g), glass, style == TONES || g > 0 ? 0 : 0.30f * line), a);
                    break;
                }
                case DOTS:
                    // how bright, and whether it is of what is open: read again by OverDoors
                    y = hot == 1 ? 0.45f + 0.55f * Math.max(y, line) : Math.max(y * 0.88f, line * 0.55f);
                    k = faded((hot == 1 ? 255 : 0) << 16 | Math.round(y * 255) << 8, a);
                    break;
                default:
                    if (hot == 1) { y = 0.34f + 0.60f * Math.max(y, 0.55f * line); k = y < 0.5f ? Landscape.mix(0xFF000000, base, 0.3f + y * 1.4f) : Landscape.mix(base, 0xFFFFFFFF, (y - 0.5f) * 1.1f); }
                    else k = Landscape.mix(pic[i] | 0xFF000000, tone.picture(pic[i] | 0xFF000000), tone.grey ? 1 : 0.35f);      // still silver: what is open stands out
                    k = faded(k, Math.max(a * (hot == 1 ? 1 : 0), (pic[i] >>> 24) / 255f));
            }
            q[i] = k;
        }
        return Bitmap.createBitmap(q, w, h, Bitmap.Config.ARGB_8888);
    }

    private static final int SOFT = 8;

    private static Bitmap shadow(Bitmap b) {
        if (b == null) return null;
        Bitmap a = b.extractAlpha(), s = Bitmap.createBitmap(b.getWidth() + SOFT * 4, b.getHeight() + SOFT * 4, Bitmap.Config.ARGB_8888);
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        q.setMaskFilter(new BlurMaskFilter(SOFT, BlurMaskFilter.Blur.NORMAL));
        new Canvas(s).drawBitmap(a, SOFT * 2, SOFT * 2, q);
        return s;
    }

    private void put(Canvas c, int which, Bitmap b, int[] at, float alpha, float lift) {
        if (b == null || alpha <= 0) return;
        if (under[which] != null) {
            int was = dark.getAlpha();
            dark.setAlpha(Math.round(was * alpha));
            c.drawBitmap(under[which], at[0] - SOFT * 2 + lift * 0.4f, at[1] - SOFT * 2 + lift, dark);
            dark.setAlpha(was);
        }
        p.setAlpha(Math.round(255 * alpha));
        c.drawBitmap(b, at[0], at[1], p);
    }

    /** @param part how far each of Car.open is open, 0 to 1
     *  @param size pixels on the canvas for one of the picture, around the middle of the car at cx, cy */
    void draw(Canvas c, float cx, float cy, float size, float[] part) {
        c.save();
        c.translate(cx - W / 2f * size, cy - H / 2f * size);
        c.scale(size, size);
        put(c, 12, body, BODY, 1, 5);
        for (int i = 0; i < 6; i++) {
            float t = Math.max(0, Math.min(1.15f, part[i])), seen = Math.min(1, t * 6);
            if (seen < 1) put(c, i, shut[i], SHUT[i], 1 - seen, 1.5f);
            if (seen == 0) continue;
            c.save();
            if (i < 4) c.rotate(HINGE[i][2] * t, (HINGE[i][0] + X0) * PPM, (HINGE[i][1] + Z0) * PPM);
            else c.scale(1, FLAT[i - 4] + (1 - FLAT[i - 4]) * t, 0, FOLD[i - 4]);
            put(c, 6 + i, open[i], OPEN[i], seen, 6);
            c.restore();
        }
        c.restore();
    }

    /** The middle of what opens, on the same canvas: where its light comes from. */
    static void spot(int i, float t, float cx, float cy, float size, float[] xy) {
        double a = i < 4 ? Math.toRadians(90 + HINGE[i][2] * t) : 0;
        float x = i < 4 ? (HINGE[i][0] + X0) * PPM + 72 * (float) Math.cos(a) : W / 2f, y = i < 4 ? (HINGE[i][1] + Z0) * PPM + 72 * (float) Math.sin(a) : i == 4 ? 580 : 125;
        xy[0] = cx + (x - W / 2f) * size;
        xy[1] = cy + (y - H / 2f) * size;
    }
}
