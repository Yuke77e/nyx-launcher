package dev.noir.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** The CarPlay player widget: the chosen elements, in the chosen order, stacked; the cover goes left when wide. */
final class LiviPlayer extends View {
    static final String DEFAULT_PARTS = "cover,title,artist,bar,buttons";
    static final String[][] PARTS = { { "cover", "Pochette" }, { "title", "Titre" }, { "artist", "Artiste" }, { "app", "Appli" },
            { "bar", "Position" }, { "buttons", "Précédent, lecture, suivant" }, { "volume", "Volume de LIVI" }, { "eq", "Égaliseur" } };

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path path = new Path();
    private final String arg;
    private final MainActivity m;
    private final List<RectF> zones = new ArrayList<>();
    private final List<String> ids = new ArrayList<>();
    private String down;

    LiviPlayer(MainActivity m, String arg) {
        super(m);
        this.m = m;
        this.arg = arg;
    }

    static String parts(String arg) { return NightSpec.get(arg, "p", DEFAULT_PARTS); }

    private static float rows(String part) {
        return part.equals("title") ? 1.2f : part.equals("artist") || part.equals("app") || part.equals("eq") ? 1f
                : part.equals("bar") ? 1.1f : 2f;
    }

    @Override protected void onDraw(Canvas c) {
        zones.clear();
        ids.clear();
        LiviMedia.State s = LiviMedia.state;
        float pad = Math.min(Ui.u(18), Math.min(getWidth(), getHeight()) * .08f);
        float l = pad, t = pad, r = getWidth() - pad, b = getHeight() - pad;
        int colour = NightSpec.num(arg, "c", -1);
        int ink = colour == -2 ? Ui.ACCENT : colour < 0 || colour >= NightItem.COLOURS.length ? Ui.TEXT : NightItem.COLOURS[colour];
        float scale = NightSpec.num(arg, "ts", 100) / 100f;
        List<String> list = new ArrayList<>();
        boolean art = false;
        for (String k : parts(arg).split(",")) {
            if (k.equals("cover")) art = true;
            else if (!k.isEmpty()) list.add(k);
        }
        if (!m.livi.mediaOn()) {
            text(c, "Coupé dans Réglages > LIVI", Ui.regular, Ui.u(18), Ui.TEXT_2, l, r, (t + b) / 2);
            return;
        }
        Bitmap cover = LiviMedia.cover;
        if (art && cover != null) {
            boolean wide = r - l > (b - t) * 1.6f;
            float textRows = 0;
            for (String k : list) textRows += rows(k);
            float side = list.isEmpty() ? Math.min(r - l, b - t) : wide ? Math.min(b - t, (r - l) * .42f)
                    : Math.min(r - l, (b - t) - textRows * Ui.u(30));
            if (side > Ui.u(40)) {
                float x = list.isEmpty() || !wide ? (l + r - side) / 2 : l;
                float y = list.isEmpty() || wide ? (t + b - side) / 2 : t;
                RectF to = new RectF(x, y, x + side, y + side);
                c.save();
                path.rewind();
                path.addRoundRect(to, Ui.u(12), Ui.u(12), Path.Direction.CW);
                c.clipPath(path);
                c.drawBitmap(cover, null, to, p);
                c.restore();
                if (wide) l += side + Ui.u(14); else t += side + Ui.u(6);
            }
        }
        float total = 0;
        for (String k : list) total += rows(k);
        if (total > 0) {
            float unit = Math.min(Ui.u(34) * scale, (b - t) / total);
            float y = t + (b - t - unit * total) / 2;
            for (String k : list) {
                float h = unit * rows(k), cy = y + h / 2;
                if (k.equals("title")) text(c, s.title.isEmpty() ? "--" : s.title, Ui.medium, unit * .8f, ink, l, r, cy);
                else if (k.equals("artist")) text(c, s.artist, Ui.regular, unit * .68f, Ui.TEXT_2, l, r, cy);
                else if (k.equals("app")) text(c, s.app, Ui.regular, unit * .6f, Ui.TEXT_2, l, r, cy);
                else if (k.equals("eq")) {
                    text(c, s.eq.isEmpty() ? "Égaliseur coupé" : s.eq, Ui.regular, unit * .68f, ink, l, r, cy);
                    zone("eq", l, y, r, y + h);
                } else if (k.equals("bar")) bar(c, s, l, r, y, h, unit, ink);
                else if (k.equals("buttons")) {
                    float w = (r - l) / 3, rad = Math.min(h * .3f, w * .25f);
                    String[] id = { "prev", "play", "next" };
                    for (int i = 0; i < 3; i++) {
                        float cx = l + w * (i + .5f);
                        boolean disc = i == 1 && Ui.theme.play() != Theme.RING;
                        if (disc) {
                            float d = Math.min(h * .48f, rad * 1.75f), q = Ui.theme.play() == Theme.SQUARE ? 0 : Ui.theme.play() == Theme.SLANT ? d * .24f : Ui.theme.play() == Theme.MORPH && s.playing ? d * .42f : d;
                            p.setStyle(Paint.Style.FILL);
                            p.setColor(ink);
                            c.drawRoundRect(new RectF(cx - d, cy - d, cx + d, cy + d), q, q, p);
                        }
                        glyph(c, i == 0 ? 0 : i == 2 ? 2 : s.playing ? 1 : 3, cx, cy, disc ? rad * .72f : rad, disc ? Ui.BG : ink);
                        zone(id[i], l + w * i, y, l + w * (i + 1), y + h);
                    }
                } else if (k.equals("volume")) {
                    float w = Math.min((r - l) / 3, h * 1.5f);
                    text(c, "−", Ui.regular, unit * 1.3f, ink, l, l + w, cy);
                    text(c, "+", Ui.regular, unit * 1.3f, ink, r - w, r, cy);
                    text(c, s.volume < 0 ? "--" : s.volume + " %", Ui.light, unit, ink, l + w, r - w, cy);
                    zone("quieter", l, y, l + w, y + h);
                    zone("louder", r - w, y, r, y + h);
                }
                y += h;
            }
        }
        postInvalidateDelayed(1000);
    }

    private void zone(String id, float l, float t, float r, float b) {
        zones.add(new RectF(l, t, r, b));
        ids.add(id);
    }

    private void text(Canvas c, String s, android.graphics.Typeface tf, float size, int colour, float l, float r, float cy) {
        if (s.isEmpty() || r <= l) return;
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(tf);
        p.setTextSize(size);
        p.setColor(colour);
        p.setTextAlign(Paint.Align.CENTER);
        if (p.measureText(s) > r - l) {
            while (s.length() > 1 && p.measureText(s + "…") > r - l) s = s.substring(0, s.length() - 1);
            s += "…";
        }
        c.drawText(s, (l + r) / 2, cy + size * .36f, p);
    }

    private static String clock(long ms) { long s = ms / 1000; return s / 60 + (s % 60 < 10 ? ":0" : ":") + s % 60; }

    private void bar(Canvas c, LiviMedia.State s, float l, float r, float y, float h, float unit, int ink) {
        long at = s.at(android.os.SystemClock.elapsedRealtime());
        p.setStyle(Paint.Style.FILL);
        p.setColor(Ui.PILL_EDGE);
        if (Ui.theme.trace() != Theme.LINE) {
            float q = at < 0 || s.duration <= 0 ? 0 : at / (float) s.duration;
            int colour = LiviMedia.cover == null || !Ui.theme.takesCover() ? 0 : tint();
            Waveform.draw(c, p, new RectF(), l, y + h * .06f, r - l, h * .52f, Math.max(2, unit * (Ui.theme.trace() == Theme.DOTS ? .13f : .10f)), q, s.title.hashCode(), colour == 0 ? Ui.ACCENT : colour, 0, s.playing ? 1 : 0);
            if (at < 0 || s.duration <= 0) return;
            times(c, at, s.duration, l, r, y + h * .95f, unit);
            return;
        }
        float line = Math.max(2, unit * .12f), by = y + h * .35f;
        c.drawRoundRect(new RectF(l, by, r, by + line), line, line, p);
        if (at < 0 || s.duration <= 0) return;
        p.setColor(ink);
        c.drawRoundRect(new RectF(l, by, l + (r - l) * at / s.duration, by + line), line, line, p);
        times(c, at, s.duration, l, r, y + h * .9f, unit);
    }

    private void times(Canvas c, long at, long duration, float l, float r, float y, float unit) {
        p.setTypeface(Ui.regular);
        p.setTextSize(unit * .45f);
        p.setColor(Ui.TEXT_2);
        p.setTextAlign(Paint.Align.LEFT);
        c.drawText(clock(at), l, y, p);
        p.setTextAlign(Paint.Align.RIGHT);
        c.drawText(clock(duration), r, y, p);
    }

    private Bitmap tintOf;
    private int tint;
    private int tint() {
        if (tintOf != LiviMedia.cover) { tintOf = LiviMedia.cover; tint = MainActivity.vivid(tintOf); }
        return tint;
    }

    /** 0 previous, 1 pause, 2 next, 3 play */
    private void glyph(Canvas c, int kind, float cx, float cy, float rad, int colour) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(colour);
        if (kind == 1) {
            c.drawRect(cx - rad * .6f, cy - rad, cx - rad * .15f, cy + rad, p);
            c.drawRect(cx + rad * .15f, cy - rad, cx + rad * .6f, cy + rad, p);
            return;
        }
        float d = kind == 0 ? -1 : 1;
        path.rewind();
        path.moveTo(cx - d * rad * .7f, cy - rad);
        path.lineTo(cx + d * rad * .7f, cy);
        path.lineTo(cx - d * rad * .7f, cy + rad);
        path.close();
        c.drawPath(path, p);
        if (kind != 3) c.drawRect(cx + d * rad * .75f - rad * .12f, cy - rad, cx + d * rad * .75f + rad * .12f, cy + rad, p);
    }

    private String hit(float x, float y) {
        for (int i = 0; i < zones.size(); i++) if (zones.get(i).contains(x, y)) return ids.get(i);
        return null;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) {
            down = hit(e.getX(), e.getY());
            m.night.touched();
            // a control takes the touch even where the widget itself does nothing (night screen)
            if (down != null) { super.onTouchEvent(e); return true; }
        }
        if (e.getAction() == MotionEvent.ACTION_UP && down != null && down.equals(hit(e.getX(), e.getY()))) {
            m.livi.player(down);
            super.onTouchEvent(e);
            setPressed(false);
            return true;
        }
        // elsewhere on the widget: the usual click and long press
        return super.onTouchEvent(e);
    }
}
