package dev.noir.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** French number plate (520 x 110 mm) drawn from the text kept in the settings; it never leaves the unit. */
final class Plate {
    static final String DEF_TEXT = "AB-123-CD", DEF_DEPT = "";

    static String text(Context c) { return prefs(c).getString("plate", DEF_TEXT); }
    static String dept(Context c) { return prefs(c).getString("plateDept", DEF_DEPT); }
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("noir", Context.MODE_PRIVATE); }

    /** "ab123cd" becomes "AB-123-CD"; anything else (old plates, foreign plates) is only put in capitals. */
    static String tidy(String s) {
        String t = s.trim().toUpperCase(java.util.Locale.FRANCE);
        String k = t.replaceAll("[^A-Z0-9]", "");
        if (k.matches("[A-Z]{2}[0-9]{3}[A-Z]{2}")) return k.substring(0, 2) + "-" + k.substring(2, 5) + "-" + k.substring(5);
        return t.length() > 11 ? t.substring(0, 11) : t;
    }

    static Bitmap draw(Context c) {
        Bitmap bmp = Bitmap.createBitmap(1024, 256, Bitmap.Config.ARGB_8888);
        Canvas g = new Canvas(bmp);
        g.scale(1024 / 520f, 256 / 110f);      // from here on, millimetres
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Path round = new Path();
        round.addRoundRect(new RectF(0, 0, 520, 110), 9, 9, Path.Direction.CW);
        g.clipPath(round);
        g.drawColor(0xFFF3F3EE);
        p.setColor(0xFF0A3A9C);
        g.drawRect(0, 0, 44, 110, p);
        g.drawRect(476, 0, 520, 110, p);
        // twelve stars, then the country letter
        p.setColor(0xFFFFD21A);
        for (int k = 0; k < 12; k++) {
            double a = Math.PI * 2 * k / 12;
            star(g, p, 22 + (float) Math.sin(a) * 13.5f, 30 - (float) Math.cos(a) * 13.5f, 3.3f);
        }
        p.setTypeface(Theme.load(c, Theme.INTER[Theme.SEMIBOLD]));      // whatever the theme
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(0xFFFFFFFF);
        p.setTextSize(42);
        g.drawText("F", 22, 94, p);
        String d = dept(c);
        if (d.length() > 0) {
            p.setTextSize(d.length() > 2 ? 23 : 32);
            g.drawText(d, 498, 94, p);
        }
        // registration: 80 mm tall capitals squeezed to the width left between the bands
        p.setColor(0xFF111113);
        p.setTextSize(106);
        String t = text(c);
        float w = p.measureText(t), k = Math.min(0.86f, 408 / Math.max(1f, w));
        g.save();
        g.translate(260, 93.5f);
        g.scale(k, 1);
        g.drawText(t, 0, 0, p);
        g.restore();
        return bmp;
    }

    private static void star(Canvas g, Paint p, float x, float y, float r) {
        Path s = new Path();
        for (int i = 0; i < 10; i++) {
            double a = Math.PI * i / 5;
            float q = i % 2 == 0 ? r : r * 0.40f;
            float px = x + (float) Math.sin(a) * q, py = y - (float) Math.cos(a) * q;
            if (i == 0) s.moveTo(px, py); else s.lineTo(px, py);
        }
        s.close();
        g.drawPath(s, p);
    }

    private Plate() { }
}
