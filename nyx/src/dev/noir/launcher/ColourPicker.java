package dev.noir.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A colour of one's own for a theme, its tint or its accent: three rails, and the home screen in small as it will be. */
final class ColourPicker {
    interface Done { void done(String key); }

    /** @param tint the colour of the whole theme; otherwise its accent
     *  @param from where the rails start: hue (0 to 360), force (0 to 1), lightness (-1 to 1 for the tint, 0 to 1 for the accent) */
    static void open(final MainActivity m, final Theme t, final boolean tint, float[] from, final Done done) {
        final FrameLayout root = (FrameLayout) m.findViewById(android.R.id.content), layer = m.menuLayer(root);
        LinearLayout card = m.menuCard();
        card.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.u(28);
        card.setPadding(p, p, p, Ui.u(24));
        final float[] v = from.clone();

        LinearLayout mid = new LinearLayout(m);
        mid.setGravity(Gravity.CENTER_VERTICAL);
        final FrameLayout view = new FrameLayout(m);
        mid.addView(view, new LinearLayout.LayoutParams(Ui.u(410), Ui.u(240)));
        LinearLayout rails = new LinearLayout(m);
        rails.setOrientation(LinearLayout.VERTICAL);
        final Rail[] all = new Rail[3];
        String[] names = { "Teinte", "Intensité", "Clarté" };
        for (int i = 0; i < 3; i++) {
            TextView l = Ui.text(m, Ui.medium, 17, Ui.TEXT_2);
            l.setText(names[i]);
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, -2);
            ll.topMargin = i == 0 ? 0 : Ui.u(10);
            rails.addView(l, ll);
            all[i] = new Rail(m, i, tint, v, new Runnable() { @Override public void run() {
                for (Rail r : all) r.invalidate();
                show(m, t, tint, v, view);
            } });
            all[i].setContentDescription(names[i]);
            rails.addView(all[i], new LinearLayout.LayoutParams(-1, Ui.u(52)));
        }
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(0, -2, 1f);
        rl.leftMargin = Ui.u(32);
        mid.addView(rails, rl);
        card.addView(mid);

        LinearLayout foot = new LinearLayout(m);
        foot.setGravity(Gravity.END);
        String[] ends = { "Annuler", "Appliquer" };
        for (int i = 0; i < 2; i++) {
            final boolean yes = i == 1;
            TextView b = Ui.text(m, Ui.medium, 19, yes ? Ui.ON_ACCENT : Ui.TEXT);
            b.setText(ends[i]);
            b.setBackground(yes ? Ui.pill(Ui.ACCENT, 0) : Ui.pill(0, Ui.PILL_EDGE));
            b.setPadding(Ui.u(28), Ui.u(14), Ui.u(28), Ui.u(14));
            b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View w) {
                root.removeView(layer);
                m.menuLayer = null;
                if (yes) done.done(Tone.free(v[0], v[1], v[2]));
            } });
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
            bl.leftMargin = Ui.u(14);
            foot.addView(b, bl);
        }
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-1, -2);
        fl.topMargin = Ui.u(24);
        card.addView(foot, fl);

        show(m, t, tint, v, view);
        layer.addView(card, new FrameLayout.LayoutParams(Ui.u(960), -2, Gravity.CENTER));
        root.addView(layer, new FrameLayout.LayoutParams(-1, -1));
        Motion.pop(card);
    }

    private static void show(MainActivity m, Theme t, boolean tint, float[] v, FrameLayout in) {
        String key = Tone.free(v[0], v[1], v[2]);
        View old = in.getChildAt(0);
        in.addView(new ThemePicker.Picture(m, t, false, tint ? new Tone(key) : t.tone, tint ? null : key), new FrameLayout.LayoutParams(-1, -1));
        if (old != null) in.removeView(old);
    }

    /** One rail of colours with a knob on it. */
    static final class Rail extends View {
        private final int which;
        private final boolean tint;
        private final float[] v;
        private final Runnable moved;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();

        Rail(Context c, int which, boolean tint, float[] v, Runnable moved) {
            super(c);
            this.which = which;
            this.tint = tint;
            this.v = v;
            this.moved = moved;
            ring.setStyle(Paint.Style.STROKE);
        }

        private float low() { return which == 2 ? tint ? -1 : 0.20f : 0; }
        private float high() { return which == 0 ? 360 : which == 2 && !tint ? 0.90f : 1; }

        private int colour(float at) {
            float h = which == 0 ? at : v[0], s = which == 1 ? at : which == 0 ? Math.max(0.55f, v[1]) : v[1], l = which == 2 ? tint ? 0.5f + at * 0.38f : at : tint || which == 0 ? 0.55f : v[2];
            return Tone.accent(Tone.free(h, s, l));
        }

        @Override protected void onDraw(Canvas c) {
            float r = Ui.u(17), l = r, w = getWidth() - 2 * r, y = getHeight() / 2f, half = Ui.u(9);
            int[] all = new int[which == 0 ? 13 : 7];
            for (int i = 0; i < all.length; i++) all[i] = colour(low() + (high() - low()) * i / (all.length - 1));
            p.setShader(new LinearGradient(l, 0, l + w, 0, all, null, Shader.TileMode.CLAMP));
            box.set(l - half, y - half, l + w + half, y + half);
            c.drawRoundRect(box, half, half, p);
            p.setShader(null);
            float x = l + w * (v[which] - low()) / (high() - low());
            p.setColor(colour(v[which]));
            c.drawCircle(x, y, r * 0.82f, p);
            ring.setStrokeWidth(Ui.u(4));
            ring.setColor(Color.WHITE);
            c.drawCircle(x, y, r * 0.82f, ring);
            ring.setStrokeWidth(Math.max(1, Ui.u(1)));
            ring.setColor(0x59000000);
            c.drawCircle(x, y, r * 0.82f + Ui.u(2.5f), ring);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN && getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            if (e.getActionMasked() == MotionEvent.ACTION_CANCEL) return true;
            float r = Ui.u(17), q = Math.max(0, Math.min(1, (e.getX() - r) / Math.max(1, getWidth() - 2 * r))), to = low() + (high() - low()) * q;
            // the middle of the lightness of a tint is easy to find again
            if (which == 2 && tint && Math.abs(to) < 0.06f) to = 0;
            if (which == 0) to = Math.min(359, to);
            if (to != v[which]) { v[which] = to; moved.run(); }
            return true;
        }
    }

    private ColourPicker() {}
}
