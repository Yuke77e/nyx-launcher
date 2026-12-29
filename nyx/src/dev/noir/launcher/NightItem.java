package dev.noir.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import java.util.Locale;

/** One element of the night screen, drawn as large as its cells allow. */
final class NightItem extends View {
    static final int[] COLOURS = { 0xFFF2F2F2, 0xFFC3202B, 0xFFE09A3C, 0xFF6FBF73, 0xFF5B9BE0, 0xFFA98BE0 };
    static final String[] COLOUR_NAMES = { "Blanc", "Rouge", "Ambre", "Vert", "Bleu", "Violet" };
    static final float[] LEVELS = { 0.35f, 0.6f, 0.9f };

    /** on a home screen: the theme's text colour, redrawn by itself; 0 on the night screen */
    int ink;
    private final MainActivity m;
    final TileGrid.Tile tile;
    /** in the editor: an outline shows the cells the element takes */
    private final boolean outline;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Path path = new Path();
    private final GuideArt guide = new GuideArt();

    NightItem(MainActivity m, TileGrid.Tile tile, boolean outline) {
        super(m);
        this.m = m;
        this.tile = tile;
        this.outline = outline;
    }

    /** Full scale of the dial and the bar; 0 = this value has none. */
    static float[] scale(String k) {
        switch (k) {
            case "speed": return new float[] { 0, 240 };
            case "rpm": return new float[] { 0, 5000 };
            case "water": return new float[] { 40, 120 };
            case "boost": return new float[] { 0, 1.6f };
            case "batt": return new float[] { 10, 15 };
            case "load": case "tank": return new float[] { 0, 100 };
            case "intake": return new float[] { -20, 60 };
            default: return null;
        }
    }

    static boolean isMetric(String type) {
        for (String[] x : MainActivity.METRICS) if (x[0].equals(type)) return true;
        return false;
    }

    private Typeface face() {
        int w = NightSpec.num(tile.arg, "w", 0);
        return w == 2 ? Ui.semibold : w == 1 ? Ui.regular : Ui.thin;
    }

    private int colour() {
        int c = NightSpec.num(tile.arg, "c", -1);
        if (c < 0) c = m.prefs.getInt("nightColour", 0);
        if (c == 0 && ink != 0) return ink;
        return COLOURS[Math.max(0, Math.min(COLOURS.length - 1, c))];
    }

    private float level() {
        int l = NightSpec.num(tile.arg, "l", -1);
        if (l < 0) l = m.prefs.getInt("nightLevel", 1);
        return LEVELS[Math.max(0, Math.min(LEVELS.length - 1, l))];
    }

    private void ink(float strength) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(colour());
        p.setAlpha(Math.round(255 * level() * strength));
    }

    /** A line of text no wider and no taller than its box; align 0 left, 1 centre, 2 right. @return its size */
    private float line(Canvas c, String s, Typeface tf, float left, float right, float top, float height, float max, float strength, int align) {
        float size = Math.min(height, max);
        p.setTypeface(tf);
        p.setTextSize(size);
        float w = p.measureText(s);
        if (w > right - left && w > 0) { size *= (right - left) / w; p.setTextSize(size); }
        ink(strength);
        p.setTextAlign(align == 0 ? Paint.Align.LEFT : align == 2 ? Paint.Align.RIGHT : Paint.Align.CENTER);
        float x = align == 0 ? left : align == 2 ? right : (left + right) / 2;
        String out = p.getMaskFilter() == null ? Fit.out(s, p.getTypeface()) : null;
        if (out != null) { int on = p.getColor(); p.setColor(Fit.faint(on)); c.drawText(out, x, top + height / 2 + size * .36f, p); p.setColor(on); }
        c.drawText(s, x, top + height / 2 + size * .36f, p);
        return size;
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (ink != 0) postInvalidateDelayed(500);
        if (outline) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1, Ui.u(1.5f)));
            p.setColor(0x40FFFFFF);
            rf.set(1, 1, w - 1, h - 1);
            c.drawRoundRect(rf, Ui.u(22), Ui.u(22), p);
        }
        float pad = Math.min(Ui.u(14), Math.min(w, h) * .08f);
        float l = pad, r = w - pad, t = pad, b = h - pad;
        float part = NightSpec.num(tile.arg, "s", 100) / 100f;   // share of the cells it fills
        float dx = (r - l) * (1 - part) / 2, dy = (b - t) * (1 - part) / 2;
        l += dx; r -= dx; t += dy; b -= dy;
        int align = NightSpec.num(tile.arg, "a", 1);
        String type = tile.type;
        if (type.equals("player") || type.equals("shortcuts")) {   // the editor's stand-in
            Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
            label.setTypeface(Ui.medium);
            label.setTextSize(Ui.u(22));
            label.setColor(0xFFBBBBBB);
            label.setTextAlign(Paint.Align.CENTER);
            c.drawText(type.equals("player") ? "Musique CarPlay" : "Raccourcis CarPlay", (l + r) / 2, (t + b) / 2 + Ui.u(8), label);
            return;
        }
        if (type.equals("clock")) {
            String f = NightSpec.num(tile.arg, "sec", 0) == 1 ? "HH:mm:ss" : "HH:mm";
            line(c, new java.text.SimpleDateFormat(f, Locale.FRANCE).format(new java.util.Date()), face(), l, r, t, b - t, (b - t) * 1.1f, 1, align);
        } else if (type.equals("date")) {
            line(c, new java.text.SimpleDateFormat("EEEE d MMMM", Locale.FRANCE).format(new java.util.Date()), face(), l, r, t, b - t, (b - t) * .6f, .8f, align);
        } else if (type.equals("text")) {
            line(c, NightSpec.get(tile.arg, "x", "Texte"), face(), l, r, t, b - t, (b - t) * .8f, 1, align);
        } else if (type.equals("music")) {
            String title = m.mediaTitle == null || m.controller == null ? "Aucune lecture" : m.mediaTitle.getText().toString();
            String artist = m.mediaArtist == null || m.controller == null ? "" : m.mediaArtist.getText().toString();
            line(c, title, face(), l, r, t, (b - t) * .6f, (b - t) * .42f, 1, align);
            line(c, artist, Ui.regular, l, r, t + (b - t) * .58f, (b - t) * .36f, (b - t) * .26f, .65f, align);
        } else if (type.equals("weather")) {
            Weather q = m.lastWeather;
            line(c, q == null ? "--°" : Math.round(q.temp) + "°", face(), l, r, t, (b - t) * (q == null ? 1 : .72f), (b - t) * .8f, 1, align);
            if (q != null) line(c, Math.round(q.min) + "° / " + Math.round(q.max) + "°", Ui.regular, l, r, t + (b - t) * .74f, (b - t) * .24f, (b - t) * .2f, .65f, align);
        } else if (type.equals("compass")) compass(c, l, r, t, b);
        else if (type.equals("guide")) {
            ink(1);
            int main = p.getColor();
            ink(.65f);
            int soft = p.getColor();
            int ac = NightSpec.num(tile.arg, "ac", -9);
            int arrowInk = ac >= 0 && ac < COLOURS.length ? (COLOURS[ac] & 0xFFFFFF) | (main & 0xFF000000) : main;
            guide.draw(c, l, t, r, b, Nav.state, tile.arg, main, soft, arrowInk);
        }
        else value(c, l, r, t, b, align);
    }

    private void value(Canvas c, float l, float r, float t, float b, int align) {
        String[] v = m.metric(tile.type);
        float h = b - t;
        String u = v[1];   // nothing under a figure that has no unit
        boolean title = NightSpec.num(tile.arg, "t", 0) == 1, unit = !u.isEmpty() && NightSpec.num(tile.arg, "u", 1) == 1;
        int style = scale(tile.type) == null ? 0 : NightSpec.num(tile.arg, "g", 0);
        float share = 0;
        float[] sc = scale(tile.type);
        if (sc != null) {
            try { share = Math.max(0, Math.min(1, (Float.parseFloat(v[0].replace(',', '.')) - sc[0]) / (sc[1] - sc[0]))); }
            catch (NumberFormatException ignored) {}
        }
        if (title) {
            float th = Math.min(Ui.u(30), Math.max(Ui.u(14), h * .15f));
            line(c, v[2].toUpperCase(Locale.FRANCE), Ui.medium, l, r, t, th, th * .8f, .6f, align);
            t += th; h -= th;
        }
        if (style == 1) {
            float rad = Math.min((r - l) / 2, h / 1.75f);
            float cx = (l + r) / 2, cy = t + (h - rad * 1.7f) / 2 + rad;
            float sw = Math.max(Ui.u(3), rad * .07f);
            rf.set(cx - rad + sw, cy - rad + sw, cx + rad - sw, cy + rad - sw);
            ink(.22f);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(sw);
            p.setStrokeCap(Paint.Cap.ROUND);
            c.drawArc(rf, 150, 240, false, p);
            p.setAlpha(Math.round(255 * level()));
            if (Ui.theme.dials()) {
                double a = Math.toRadians(150 + 240 * share);
                float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
                c.drawLine(cx + ca * rad * .70f, cy + sa * rad * .70f, cx + ca * rad * .99f, cy + sa * rad * .99f, p);
            } else if (share > 0) c.drawArc(rf, 150, 240 * share, false, p);
            p.setStrokeCap(Paint.Cap.BUTT);
            line(c, v[0], face(), cx - rad * .68f, cx + rad * .68f, cy - rad * .45f, rad * .85f, rad * .85f, 1, 1);
            if (unit) line(c, u, Ui.medium, cx - rad * .6f, cx + rad * .6f, cy + rad * .45f, rad * .24f, Math.min(Ui.u(22), rad * .18f), .6f, 1);
            return;
        }
        float bar = style == 2 ? Math.max(Ui.u(4), h * .06f) : 0;
        float uh = unit ? Math.min(Ui.u(34), Math.max(Ui.u(16), h * .17f)) : 0;
        line(c, v[0], face(), l, r, t, h - uh - bar * 2, (h - uh - bar * 2) * 1.15f, 1, align);
        if (unit) line(c, u, Ui.medium, l, r, t + h - uh - bar * 2, uh, uh * .7f, .6f, align);
        if (style == 2) {
            rf.set(l, t + h - bar, r, t + h);
            ink(.22f);
            c.drawRoundRect(rf, bar, bar, p);
            rf.right = l + (r - l) * share;
            ink(1);
            if (share > 0) c.drawRoundRect(rf, bar, bar, p);
        }
    }

    private void compass(Canvas c, float l, float r, float t, float b) {
        float rad = Math.min(r - l, b - t) / 2 - Ui.u(2), cx = (l + r) / 2, cy = (t + b) / 2;
        if (rad <= Ui.u(8)) return;
        float head = Math.max(0, Compass.heading);
        ink(.3f);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1, Ui.u(2)));
        c.drawCircle(cx, cy, rad, p);
        c.save();
        c.rotate(-head, cx, cy);
        p.setAlpha(Math.round(255 * level()));
        p.setStrokeWidth(Math.max(2, rad * .06f));
        c.drawLine(cx, cy - rad, cx, cy - rad * .76f, p);   // north
        c.restore();
        ink(Compass.heading < 0 ? .35f : 1);
        path.rewind();
        path.moveTo(cx, cy - rad * .56f);
        path.lineTo(cx + rad * .16f, cy - rad * .24f);
        path.lineTo(cx - rad * .16f, cy - rad * .24f);
        path.close();
        c.drawPath(path, p);
        line(c, Compass.heading < 0 ? "--" : Boot.point(Compass.heading), face(), cx - rad * .6f, cx + rad * .6f, cy - rad * .16f, rad * .6f, rad * .6f, 1, 1);
    }
}
