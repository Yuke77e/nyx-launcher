package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The row of grounds in the settings, each one shown in the colours it would have. */
final class GroundPicker {
    static View build(final MainActivity m) {
        final Theme t = Ui.theme;
        int tint = m.prefs.getInt(t.key("backdropTint"), t.tint());
        LinearLayout all = new LinearLayout(m);
        all.setOrientation(LinearLayout.VERTICAL);
        all.setPadding(0, Ui.u(14), 0, Ui.u(6));
        TextView title = Ui.text(m, Ui.regular, 21, Ui.TEXT);
        title.setText("Motif du fond");
        all.addView(title);
        final HorizontalScrollView sv = new HorizontalScrollView(m);
        sv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(m);
        row.setPadding(0, Ui.u(12), 0, Ui.u(12));
        for (int i = 0; i < Backdrop.KINDS.length; i++) {
            final int kind = i;
            boolean on = kind == Ui.scenery;
            final LinearLayout one = new LinearLayout(m);
            one.setOrientation(LinearLayout.VERTICAL);
            one.addView(new Picture(m, kind, tint, on), new LinearLayout.LayoutParams(Ui.u(176), Ui.u(99)));
            TextView n = Ui.text(m, Ui.medium, 17, on ? Ui.TEXT : Ui.TEXT_2);
            n.setText(Backdrop.KINDS[kind]);
            n.setGravity(Gravity.CENTER);
            n.setPadding(0, Ui.u(8), 0, 0);
            one.addView(n, new LinearLayout.LayoutParams(-1, -2));
            one.setContentDescription("Fond " + Backdrop.KINDS[kind]);
            one.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (kind == Ui.scenery) return;
                    m.prefs.edit().putInt(t.key("scenery"), kind).commit();
                    m.recreate();
                } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = Ui.u(14);
            row.addView(one, lp);
            if (on) sv.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override public void onLayoutChange(View v, int l, int top, int r, int b, int ol, int ot, int or, int ob) {
                    if (r - l != or - ol) sv.scrollTo(Math.max(0, (one.getLeft() + one.getRight() - (r - l)) / 2), 0);
                } });
        }
        sv.addView(row);
        all.addView(sv);
        View line = new View(m);
        line.setBackgroundColor(Ui.CARD_EDGE);
        all.addView(line, new LinearLayout.LayoutParams(-1, Math.max(1, Ui.u(1))));
        return all;
    }

    private static final class Picture extends View {
        private Bitmap b;
        private boolean asked;
        private final Runnable make;
        private final boolean on;
        private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();

        Picture(final MainActivity m, final int kind, final int tint, boolean on) {
            super(m);
            this.on = on;
            make = new Runnable() { @Override public void run() {
                if (!Backdrop.atOnce && !isAttachedToWindow()) return;
                int[] hues = Backdrop.hues(kind, tint, Ui.theme, Ui.ACCENT, Ui.isLight, m.lastWeather, m.coverTint());
                b = Backdrop.picture(m, Ui.u(176), Ui.u(99), kind, tint, Ui.theme, hues, Ui.BG, Ui.TEXT, Ui.isLight);
                invalidate();
            } };
            line.setStyle(Paint.Style.STROKE);
            Ui.roundClip(this, Ui.r(14));
        }

        @Override protected void onDraw(Canvas c) {
            box.set(0, 0, getWidth(), getHeight());
            if (!asked) { asked = true; Backdrop.soon(make); }
            if (b != null) c.drawBitmap(b, null, box, p); else c.drawColor(Ui.CARD);
            float w = on ? Math.max(3, Ui.u(3)) : Ui.line(1);
            line.setStrokeWidth(w);
            line.setColor(on ? Ui.ACCENT : Ui.PILL_EDGE);
            box.inset(w / 2, w / 2);
            c.drawRoundRect(box, Ui.r(14), Ui.r(14), line);
        }
    }

    private GroundPicker() {}
}
