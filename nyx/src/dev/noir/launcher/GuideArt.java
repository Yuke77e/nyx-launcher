package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.util.ArrayList;
import java.util.List;

/** The guidance drawn in any box: arrow, distance, road, arrival. Used by the widget and the night screen. */
final class GuideArt {
    static final String DEFAULT_PARTS = "arrow,dist,road,lanes,eta";
    static final String[][] PARTS = { { "arrow", "Flèche" }, { "dist", "Distance" }, { "road", "Rue" }, { "lanes", "Voies" }, { "text", "Manœuvre en mots" },
            { "current", "Rue actuelle" }, { "eta", "Heure d'arrivée" }, { "left", "Distance et temps restants" } };

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rf = new RectF();

    /** A widget saved before the look options holds only the list of parts. */
    static String upgrade(String arg) { return arg.isEmpty() || arg.indexOf('=') >= 0 ? arg : "p=" + arg; }

    static String parts(String arg) { return NightSpec.get(upgrade(arg), "p", DEFAULT_PARTS); }

    private Typeface weight = Ui.light;
    private int align = 1;

    /**
     * @param arg    look of this box: p parts in order, pos arrow (0 auto, 1 left, 2 top, 3 right), as arrow size %,
     *               ts text size %, w thickness, a alignment
     * @param colour text, soft = secondary text, arrowColour = the arrow (ARGB)
     */
    void draw(Canvas c, float l, float t, float r, float b, Nav.State s, String arg, int colour, int soft, int arrowColour) {
        arg = upgrade(arg);
        float w = r - l, h = b - t;
        if (w <= 0 || h <= 0) return;
        align = 1;
        if (!s.active) {
            line(c, "Pas de guidage", Ui.medium, l, r, t + h / 2 - h * .1f, h * .2f, Ui.u(22), soft);
            return;
        }
        align = NightSpec.num(arg, "a", 1);
        int thick = NightSpec.num(arg, "w", 0);
        weight = thick == 2 ? Ui.semibold : thick == 1 ? Ui.regular : Ui.light;
        float textScale = NightSpec.num(arg, "ts", 100) / 100f, arrowScale = NightSpec.num(arg, "as", 100) / 100f;
        boolean arrow = false;
        List<String[]> lines = new ArrayList<>();   // kind, text; in the order chosen
        for (String k : parts(arg).split(",")) {
            if (k.equals("arrow")) { arrow = true; continue; }
            String x = k.equals("dist") ? s.distance : k.equals("road") ? s.road : k.equals("text") ? s.text : k.equals("current") ? s.current : "";
            if (k.equals("eta")) x = s.arrival > 0 ? new java.text.SimpleDateFormat("HH:mm", java.util.Locale.FRANCE).format(new java.util.Date(s.arrival)) : s.arrivalText;
            if (k.equals("left")) x = s.leftDistance + (s.leftDistance.isEmpty() || s.leftTime.isEmpty() ? "" : "  ·  ") + s.leftTime;
            if (k.equals("lanes") && !s.lanes.isEmpty()) x = " ";
            if (!x.isEmpty()) lines.add(new String[] { k, x });
        }
        float rows = 0;
        for (String[] x : lines) rows += rows(x[0]);
        int pos = NightSpec.num(arg, "pos", 0);
        if (pos == 0) pos = w > h * 1.5f ? 1 : 2;
        float tl = l, tr = r, tt = t, tb = b;
        if (arrow && !lines.isEmpty() && pos != 2) {
            float side = Math.min(h, w * .38f);
            float cx = pos == 1 ? l + side / 2 : r - side / 2;
            arrow(c, cx, t + h / 2, side * .46f * arrowScale, s.code, arrowColour, soft);
            if (pos == 1) tl = l + side + Ui.u(10); else tr = r - side - Ui.u(10);
        }
        float unit = rows > 0 ? Math.min(Ui.u(46), (tb - tt) * (arrow && pos == 2 ? .55f : .95f) / rows) * textScale : 0;
        if (rows > 0) unit = Math.min(unit, (tb - tt) / rows);
        float textH = unit * rows;
        float y = tt + (tb - tt - textH) / 2;
        if (arrow && (pos == 2 || lines.isEmpty())) {
            float ah = h - textH;
            arrow(c, (l + r) / 2, t + ah / 2, Math.min(w, ah) * .44f * arrowScale, s.code, arrowColour, soft);
            y = t + ah;
        }
        for (String[] x : lines) {
            float height = unit * rows(x[0]);
            if (x[0].equals("lanes")) { lanes(c, s.lanes, tl, tr, y, height, colour, soft); y += height; continue; }
            boolean big = x[0].equals("dist"), strong = x[0].equals("road");
            line(c, x[1], big ? weight : strong ? Ui.medium : Ui.regular, tl, tr, y, height,
                    big ? height : height * (strong ? .72f : .66f), big || strong ? colour : soft);
            y += height;
        }
    }

    private static float rows(String kind) { return kind.equals("dist") ? 1.9f : kind.equals("lanes") ? 1.5f : kind.equals("road") || kind.equals("text") ? 1 : .8f; }

    /** The lanes side by side: the ones to take bright, with the direction to take in them. */
    private void lanes(Canvas c, List<Nav.Lane> lanes, float l, float r, float top, float height, int colour, int soft) {
        float cell = Math.min(height * .85f, (r - l) / lanes.size());
        float total = cell * lanes.size();
        float x = align == 0 ? l : align == 2 ? r - total : (l + r - total) / 2;
        int dim = solid(soft >>> 24 < 255 ? soft : 0x80000000 | soft & 0xFFFFFF), bright = solid(colour);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        float rad = Math.min(cell, height) * .4f, cy = top + height / 2;
        p.setStrokeWidth(Math.max(2, rad * .22f));
        for (Nav.Lane lane : lanes) {
            float cx = x + cell / 2;
            p.setColor(dim);
            for (int a : lane.angles) if (Math.abs(a) <= 180 && !(lane.use && a == lane.go)) laneArrow(c, cx, cy, rad, a);
            if (lane.use) {
                p.setColor(bright);
                if (Math.abs(lane.go) <= 180) laneArrow(c, cx, cy, rad, lane.go);
                else for (int a : lane.angles) if (Math.abs(a) <= 180) laneArrow(c, cx, cy, rad, a);
            }
            x += cell;
        }
    }

    private void laneArrow(Canvas c, float cx, float cy, float rad, int angle) {
        double v = Math.toRadians(Math.max(-135, Math.min(135, angle)));
        float bend = cy + rad * .2f, len = rad * .9f;
        float tx = cx + (float) Math.sin(v) * len, ty = bend - (float) Math.cos(v) * len;
        path.rewind();
        path.moveTo(cx, cy + rad);
        path.lineTo(cx, bend);
        path.lineTo(tx, ty);
        c.drawPath(path, p);
        c.save();
        c.rotate((float) Math.toDegrees(v), tx, ty);
        path.rewind();
        path.moveTo(tx - rad * .28f, ty + rad * .26f);
        path.lineTo(tx, ty - rad * .04f);
        path.lineTo(tx + rad * .28f, ty + rad * .26f);
        c.drawPath(path, p);
        c.restore();
    }

    private void line(Canvas c, String s, android.graphics.Typeface tf, float l, float r, float top, float height, float size, int colour) {
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(tf);
        p.setTextSize(Math.min(size, height));
        p.setColor(colour);
        p.setTextAlign(align == 0 ? Paint.Align.LEFT : align == 2 ? Paint.Align.RIGHT : Paint.Align.CENTER);
        String out = s;
        // a long road name: smaller first, then cut
        float w = p.measureText(out);
        if (w > r - l) p.setTextSize(Math.max(p.getTextSize() * (digits(s) ? .3f : .7f), p.getTextSize() * (r - l) / w * .97f));
        if (p.measureText(out) > r - l) {
            while (out.length() > 1 && p.measureText(out + "…") > r - l) out = out.substring(0, out.length() - 1);
            out += "…";
        }
        c.drawText(out, align == 0 ? l : align == 2 ? r : (l + r) / 2, top + height / 2 + p.getTextSize() * .36f, p);
    }

    private static boolean digits(String s) { return !s.isEmpty() && Character.isDigit(s.charAt(0)); }

    /** A dimmed colour as an opaque one (the screen is black), so that crossing strokes do not show. */
    private static int solid(int argb) {
        int a = argb >>> 24;
        return 0xFF000000 | ((argb >> 16 & 255) * a / 255) << 16 | ((argb >> 8 & 255) * a / 255) << 8 | (argb & 255) * a / 255;
    }

    void arrow(Canvas c, float cx, float cy, float rad, int code, int colour, int soft) {
        if (rad < 6 || code < 0) return;
        if ((colour >>> 24) < 255 && (soft >>> 24) < 255) { colour = solid(colour); soft = solid(soft); }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        float sw = rad * .2f;
        p.setStrokeWidth(sw);
        int shape = NavLogic.shape(code);
        if (shape == NavLogic.ARRIVE) {
            p.setColor(colour);
            c.drawCircle(cx, cy, rad * .62f, p);
            p.setStyle(Paint.Style.FILL);
            c.drawCircle(cx, cy, rad * .24f, p);
            return;
        }
        if (shape == NavLogic.ROUNDABOUT) {
            float ring = rad * .46f;
            p.setStrokeWidth(sw * .6f);
            p.setColor(soft);
            c.drawCircle(cx, cy, ring, p);
            p.setStrokeWidth(sw);
            p.setColor(colour);
            c.drawLine(cx, cy + rad, cx, cy + ring, p);
            int exit = NavLogic.exit(code);
            if (exit > 0) {
                p.setStyle(Paint.Style.FILL);
                p.setTypeface(Ui.semibold);
                p.setTextSize(ring * 1.2f);
                p.setTextAlign(Paint.Align.CENTER);
                c.drawText(String.valueOf(exit), cx, cy + ring * .42f, p);
            }
            return;
        }
        int a = NavLogic.angle(code);
        p.setColor(colour);
        path.rewind();
        float tipX, tipY, dir;
        if (Math.abs(a) >= 180) {   // back again
            float k = rad * .42f;
            path.moveTo(cx + k, cy + rad * .8f);
            path.lineTo(cx + k, cy - rad * .2f);
            rf.set(cx - k, cy - rad * .2f - k, cx + k, cy - rad * .2f + k);
            path.arcTo(rf, 0, -180);
            path.lineTo(cx - k, cy + rad * .3f);
            tipX = cx - k; tipY = cy + rad * .45f; dir = 180;
        } else {
            float bendY = a == 0 ? cy : cy + rad * .1f;
            double v = Math.toRadians(a);
            float len = rad * .85f;
            cx -= (float) Math.sin(v) * len * .5f;   // the whole drawing centred, not the stem
            tipX = cx + (float) Math.sin(v) * len;
            tipY = bendY - (float) Math.cos(v) * len;
            path.moveTo(cx, cy + rad * .9f);
            path.lineTo(cx, bendY);
            path.lineTo(tipX, tipY);
            dir = a;
        }
        c.drawPath(path, p);
        c.save();
        c.rotate(dir, tipX, tipY);
        path.rewind();
        path.moveTo(tipX - rad * .34f, tipY + rad * .3f);
        path.lineTo(tipX, tipY - rad * .06f);
        path.lineTo(tipX + rad * .34f, tipY + rad * .3f);
        c.drawPath(path, p);
        c.restore();
    }
}
