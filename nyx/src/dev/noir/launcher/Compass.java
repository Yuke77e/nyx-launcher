package dev.noir.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Heading and altitude from the GPS, and the compass rose that shows the heading. */
final class Compass extends View {
    /** degrees from north, -1 until the car has moved */
    static float heading = -1;
    /** metres as the GPS gives them (above the ellipsoid), NaN unknown; see prefs altOffset */
    static double rawAlt = Double.NaN;
    static long altAt;

    static void fix(android.location.Location l) {
        // the direction of a standing car is noise: keep the last one
        if (l.hasBearing() && l.hasSpeed() && l.getSpeed() > 1f) heading = l.getBearing();
        if (l.hasAltitude()) {
            double a = l.getAltitude();
            rawAlt = Double.isNaN(rawAlt) || System.currentTimeMillis() - altAt > 30_000 ? a : rawAlt + (a - rawAlt) * 0.2;
            altAt = System.currentTimeMillis();
        }
    }

    static boolean altKnown() { return !Double.isNaN(rawAlt) && System.currentTimeMillis() - altAt < 30_000; }

    static final String DEFAULT_PARTS = "rose,dir,deg,alt";
    static final String[][] PARTS = { { "rose", "Rose des vents" }, { "dir", "Direction (N, NE…)" }, { "deg", "Degrés" }, { "alt", "Altitude" } };

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path tri = new Path();
    private final String parts;
    private final float altOffset;

    /** The whole widget: the rose and the figures chosen for it. */
    Compass(Context c, String chosen, float altOffset) {
        super(c);
        parts = "," + (chosen.isEmpty() ? DEFAULT_PARTS : chosen) + ",";
        this.altOffset = altOffset;
    }

    private boolean has(String k) { return parts.contains("," + k + ","); }

    @Override protected void onDraw(Canvas c) {
        float pad = Ui.u(16), w = getWidth() - 2 * pad, h = getHeight() - 2 * pad;
        if (w <= 0 || h <= 0) return;
        String dir = has("dir") ? heading < 0 ? "--" : Boot.point(heading) : null;
        String deg = has("deg") ? heading < 0 ? "--°" : Math.round(heading) % 360 + "°" : null;
        String alt = has("alt") ? (altKnown() ? String.valueOf(Math.round(rawAlt + altOffset)) : "--") + " m" : null;
        String big = dir != null ? dir : deg;
        String small = dir != null && deg != null ? deg : null;
        if (alt != null) small = small == null ? alt : small + "  ·  " + alt;
        if (big == null) { big = alt; small = null; }
        boolean text = big != null, rose = has("rose") || !text;
        boolean side = rose && text && w > h * 1.35f;   // wide tile: rose left, figures right
        float textH = text ? Math.min(h * (side || !rose ? .75f : .34f), Ui.u(130)) : 0;
        float bigSize = textH * (small != null ? .66f : .9f), smallSize = Math.max(Ui.u(15), textH * .22f);
        float box = side ? w * .55f : w;
        p.setTypeface(Ui.light);
        p.setTextSize(bigSize);
        if (text && p.measureText(big) > box) bigSize *= box / p.measureText(big);
        p.setTypeface(Ui.medium);
        p.setTextSize(smallSize);
        if (small != null && p.measureText(small) > box) smallSize *= box / p.measureText(small);
        float blockH = bigSize + (small != null ? smallSize * 1.6f : 0);
        float tx = pad + w / 2, top = pad + (h - blockH) / 2;
        if (rose) {
            float r = side ? Math.min(h, w * .42f) / 2 : Math.min(w, text ? h - blockH - Ui.u(10) : h) / 2;
            float cx = side ? pad + r : pad + w / 2;
            float cy = side || !text ? pad + h / 2 : pad + r;
            if (r > Ui.u(12)) drawRose(c, cx, cy, r);
            if (side) tx = pad + 2 * r + (w - 2 * r) / 2;
            else top = pad + h - blockH;
        }
        if (text) {
            p.setStyle(Paint.Style.FILL);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Ui.light);
            p.setTextSize(bigSize);
            p.setColor(Ui.TEXT);
            c.drawText(big, tx, top + bigSize * .82f, p);
            if (small != null) {
                p.setTypeface(Ui.medium);
                p.setTextSize(smallSize);
                p.setColor(Ui.TEXT_2);
                c.drawText(small, tx, top + bigSize + smallSize * 1.25f, p);
            }
        }
        postInvalidateDelayed(1000);
    }

    private void drawRose(Canvas c, float cx, float cy, float r) {
        float h = Math.max(0, heading);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1, Ui.u(1.5f)));
        p.setColor(Ui.PILL_EDGE);
        c.drawCircle(cx, cy, r, p);
        c.save();
        c.rotate(-h, cx, cy);
        p.setColor(Ui.TEXT_3);
        for (int i = 0; i < 24; i++) {
            if (i % 6 != 0) c.drawLine(cx, cy - r, cx, cy - r * (i % 3 == 0 ? .86f : .92f), p);
            c.rotate(15, cx, cy);
        }
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(Ui.semibold);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(r * .24f);
        String[] n = { "N", "E", "S", "O" };
        for (int i = 0; i < 4; i++) {
            c.save();
            c.rotate(i * 90, cx, cy);
            c.rotate(h - i * 90, cx, cy - r * .74f);   // the letters stay upright
            p.setColor(i == 0 ? Ui.ACCENT : Ui.TEXT_2);
            c.drawText(n[i], cx, cy - r * .74f + p.getTextSize() * .36f, p);
            c.restore();
        }
        c.restore();
        // the car: a fixed arrow pointing up
        p.setColor(heading < 0 ? Ui.TEXT_3 : Ui.TEXT);
        tri.rewind();
        tri.moveTo(cx, cy - r * .42f);
        tri.lineTo(cx + r * .24f, cy + r * .3f);
        tri.lineTo(cx, cy + r * .14f);
        tri.lineTo(cx - r * .24f, cy + r * .3f);
        tri.close();
        c.drawPath(tri, p);
    }
}
