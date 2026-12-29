package dev.noir.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The themes in the settings, by kind: a small picture of the home screen in each one. */
final class ThemePicker {
    /** the kind being looked at; -1: the one of the theme in use */
    private static int kind = -1;

    /** The kinds of themes, and those of the one chosen. */
    static View build(final MainActivity m) {
        final LinearLayout all = new LinearLayout(m);
        all.setOrientation(LinearLayout.VERTICAL);
        kind = Ui.theme.kind();
        fill(m, all);
        return all;
    }

    private static void fill(final MainActivity m, final LinearLayout all) {
        all.removeAllViews();
        LinearLayout tabs = new LinearLayout(m);
        tabs.setPadding(0, Ui.u(14), 0, 0);
        for (int i = 0; i < Theme.KINDS.length; i++) {
            final int which = i;
            boolean on = i == kind, mine = i == Ui.theme.kind();
            TextView n = Ui.text(m, Ui.medium, 18, on ? Ui.TEXT : Ui.TEXT_2);
            n.setText(Theme.KINDS[i]);
            n.setGravity(Gravity.CENTER);
            n.setBackground(Ui.pill(on ? Ui.SELECTED : 0, mine ? Ui.ACCENT : Ui.PILL_EDGE));
            n.setContentDescription("Thèmes " + Theme.KINDS[i]);
            n.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { if (which != kind) { kind = which; fill(m, all); } } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.u(52), 1);
            if (i > 0) lp.leftMargin = Ui.u(10);
            tabs.addView(n, lp);
        }
        all.addView(tabs);
        all.addView(row(m, Theme.BY_KIND[kind]));
    }

    private static View row(final MainActivity m, Theme[] of) {
        final HorizontalScrollView sv = new HorizontalScrollView(m);
        sv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(m);
        row.setPadding(0, Ui.u(16), 0, Ui.u(20));
        for (final Theme t : of) {
            final LinearLayout one = new LinearLayout(m);
            one.setOrientation(LinearLayout.VERTICAL);
            boolean on = t == Ui.theme;
            one.addView(new Picture(m, t, on, t.tone, null), new LinearLayout.LayoutParams(Ui.u(256), Ui.u(150)));
            TextView n = Ui.text(m, Ui.medium, 19, on ? Ui.TEXT : Ui.TEXT_2);
            n.setText(t.name);
            n.setGravity(Gravity.CENTER);
            n.setPadding(0, Ui.u(10), 0, 0);
            one.addView(n, new LinearLayout.LayoutParams(-1, -2));
            one.setContentDescription("Thème " + t.name);
            one.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (t == Ui.theme) return;
                    m.prefs.edit().putString(Theme.PREF, t.id).commit();
                    m.recreate();
                } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = Ui.u(20);
            row.addView(one, lp);
            // the one in use is in sight
            if (on) sv.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override public void onLayoutChange(View v, int l, int top, int r, int b, int ol, int ot, int or, int ob) {
                    if (r - l == or - ol) return;
                    sv.scrollTo(Math.max(0, (one.getLeft() + one.getRight() - (r - l)) / 2), 0);
                } });
        }
        sv.addView(row);
        return sv;
    }

    /** The home screen in small, with that theme's colours, font, cards and the user's settings for it. */
    static final class Picture extends View {
        private final Theme t;
        private final Theme.Palette p;
        private final boolean on;
        private final int accent, style, corners;
        private final float gap;
        private final boolean lens;
        private android.graphics.Bitmap paper;
        private boolean asked;
        private Runnable make;
        private final Landscape land;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final Tone tone;
        private final String mine;

        /** @param tone the tint to show it with; accentKey: the accent, null: the one chosen */
        Picture(final MainActivity m, final Theme t, boolean on, final Tone tone, String accentKey) {
            super(m);
            this.t = t;
            this.tone = tone;
            Tone was = t.tone;
            t.tone = tone;
            String had = t.mine;
            mine = accentKey == null ? t.mine : t.accent.equals(accentKey) ? null : accentKey;
            t.mine = mine;
            this.on = on;
            p = t.palette(Ui.isLight);
            accent = t.accentColour(accentKey != null ? accentKey : t.accent(m.prefs), Ui.isLight);
            style = m.prefs.getInt(t.key("cardStyle"), t.cardStyle);
            corners = m.prefs.getInt(t.key("corners"), t.corners);
            gap = Ui.u(m.prefs.getInt(t.key("gap"), t.gap)) * 0.36f;
            final int kind = m.prefs.getInt(t.key("scenery"), t.scenery), tint = m.prefs.getInt(t.key("backdropTint"), t.tint());
            if (m.prefs.getInt(t.key("backdrop"), t.backdrop) != Backdrop.PLAIN) {
                make = new Runnable() { @Override public void run() {
                    if (!Backdrop.atOnce && !isAttachedToWindow()) return;
                    Tone was = t.tone;
                    String had = t.mine;
                    t.tone = tone;
                    t.mine = mine;
                    int[] hues = Backdrop.hues(kind, tint, t, accent, Ui.isLight, m.lastWeather, m.coverTint());
                    paper = Backdrop.picture(m, Ui.u(256), Ui.u(150), kind, tint, t, hues, p.bg, p.text, Ui.isLight);
                    t.tone = was;
                    t.mine = had;
                    invalidate();
                } };
            }
            lens = Backdrop.bends(kind);
            int look = Vista.look(m.prefs, t);
            land = look == Vista.PLAIN ? null : Vista.of(t, Ui.isLight, accent, look);
            line.setStyle(Paint.Style.STROKE);
            text.setTypeface(t.font(m, Theme.THIN));
            text.setTextAlign(Paint.Align.CENTER);
            Ui.roundClip(this, Ui.u(14));
            t.tone = was;
            t.mine = had;
        }

        private RectF card(Canvas c, float l, float top, float r, float b) {
            float radius = Ui.u(t.radii[corners]) * 0.36f;
            RectF box = new RectF(l, top, r, b);
            Drawable own = t.card(Ui.isLight, style, radius);
            if (own != null) {
                if (own instanceof Lens && paper != null && lens) ((Lens) own).over(paper, 0, 0, Ui.u(256), Ui.u(150));
                own.setBounds(Math.round(l), Math.round(top), Math.round(r), Math.round(b));
                own.draw(c);
                return box;
            }
            if (style != 2) {
                fill.setColor(style == 1 ? p.cardFilled : p.card);
                c.drawRoundRect(box, radius, radius, fill);
            }
            if (style == 0) {
                line.setStrokeWidth(Math.max(1, Ui.u(1)));
                line.setColor(p.pillEdge);      // a little stronger than the real edge, to be seen at this size
                c.drawRoundRect(box, radius, radius, line);
            }
            return box;
        }

        private void bar(Canvas c, float l, float y, float w, float h, int colour) {
            fill.setColor(colour);
            c.drawRoundRect(new RectF(l, y, l + w, y + h), h / 2, h / 2, fill);
        }

        @Override protected void onDraw(Canvas c) {
            if (make != null && !asked) { asked = true; Backdrop.soon(make); }
            Tone was = t.tone;
            String had = t.mine;
            t.tone = tone;
            t.mine = mine;
            // always drawn at the same size, then stretched
            float zoom = getWidth() / (float) Ui.u(256);
            c.scale(zoom, zoom);
            paint(c, getWidth() / zoom, getHeight() / zoom);
            t.tone = was;
            t.mine = had;
        }

        private void paint(Canvas c, float w, float h) {
            float pad = Ui.u(12), k = Ui.u(1);
            c.drawColor(p.bg);
            if (paper != null) c.drawBitmap(paper, null, new RectF(0, 0, w, h), new Paint(Paint.FILTER_BITMAP_FLAG));
            RectF dock = card(c, pad, pad, pad + 28 * k, h - pad);
            for (int i = 0; i < 4; i++) {
                fill.setColor(i == 0 ? accent : p.text2);
                c.drawCircle(dock.centerX(), dock.top + dock.height() * (i + 0.5f) / 4, 4 * k, fill);
            }
            float left = dock.right + gap, mid = left + (w - pad - left) * 0.56f, half = pad + (h - 2 * pad) * 0.56f;
            RectF clock = card(c, left, pad, mid - gap / 2, half - gap / 2);
            text.setTextSize(34 * k);
            text.setColor(p.text);
            c.drawText("15:55", clock.centerX(), clock.centerY() + 6 * k, text);
            bar(c, clock.centerX() - 18 * k, clock.bottom - 14 * k, 36 * k, 3 * k, accent);
            RectF side = card(c, mid + gap / 2, pad, w - pad, half - gap / 2);
            if (land != null) {
                float q = Ui.u(t.radii[corners]) * 0.36f;
                android.graphics.Path clip = new android.graphics.Path();
                clip.addRoundRect(side, q, q, android.graphics.Path.Direction.CW);
                c.save();
                c.clipPath(clip);
                c.translate(side.left, side.top);
                land.set(Math.round(side.width()), Math.round(side.height()), 19.0f, 7, 19.2f, 0, 0.84f, 1);
                land.draw(c, 0);
                c.restore();
            } else {
            line.setStrokeWidth(5 * k);
            float r = Math.min(side.width(), side.height()) * 0.30f;
            RectF arc = new RectF(side.centerX() - r, side.centerY() - r * 0.85f, side.centerX() + r, side.centerY() + r * 1.15f);
            line.setColor(p.track);
            c.drawArc(arc, 150, 240, false, line);
            line.setColor(accent);
            c.drawArc(arc, 150, 130, false, line);
            }
            RectF music = card(c, left, half + gap / 2, w - pad, h - pad);
            float art = music.height() - 16 * k;
            fill.setColor(p.artBg);
            c.drawRoundRect(new RectF(music.left + 8 * k, music.top + 8 * k, music.left + 8 * k + art, music.top + 8 * k + art), 4 * k, 4 * k, fill);
            float x = music.left + art + 18 * k, room = music.right - 14 * k - x;
            bar(c, x, music.top + music.height() * 0.24f, room * 0.55f, 4 * k, p.text);
            bar(c, x, music.top + music.height() * 0.45f, room * 0.35f, 3 * k, p.text2);
            bar(c, x, music.top + music.height() * 0.70f, room, 2 * k, p.track);
            bar(c, x, music.top + music.height() * 0.70f, room * 0.4f, 2 * k, p.text);
            if (on) {
                line.setStrokeWidth(3 * k * 2);
                line.setColor(Ui.ACCENT);
                float q = Ui.u(14);
                c.drawRoundRect(new RectF(0, 0, w, h), q, q, line);
            } else {
                line.setStrokeWidth(2 * k);
                line.setColor(Ui.PILL_EDGE);
                float q = Ui.u(14);
                c.drawRoundRect(new RectF(0, 0, w, h), q, q, line);
            }
        }
    }

    private ThemePicker() {}
}
