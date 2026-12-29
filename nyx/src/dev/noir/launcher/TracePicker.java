package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The ways to draw the progress of a track, each one shown as it is. */
final class TracePicker {
    private TracePicker() { }

    static View build(final MainActivity m, final int chosen) {
        LinearLayout all = new LinearLayout(m);
        all.setOrientation(LinearLayout.VERTICAL);
        all.setPadding(0, Ui.u(16), 0, 0);
        TextView title = Ui.text(m, Ui.regular, 21, Ui.TEXT);
        title.setText("Barre de lecture");
        all.addView(title);
        final HorizontalScrollView sv = new HorizontalScrollView(m);
        sv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(m);
        row.setPadding(0, Ui.u(12), 0, Ui.u(14));
        for (int i = 0; i < Theme.TRACES.length; i++) {
            final int which = i;
            boolean on = i == chosen;
            final LinearLayout one = new LinearLayout(m);
            one.setOrientation(LinearLayout.VERTICAL);
            Sample s = new Sample(m, Theme.TRACE_OF[i]);
            s.setBackground(Ui.pill(on ? Ui.SELECTED : 0, on ? Ui.ACCENT : Ui.PILL_EDGE));
            one.addView(s, new LinearLayout.LayoutParams(Ui.u(220), Ui.u(64)));
            TextView n = Ui.text(m, Ui.medium, 17, on ? Ui.TEXT : Ui.TEXT_2);
            n.setText(Theme.TRACES[i]);
            n.setGravity(Gravity.CENTER);
            n.setPadding(0, Ui.u(8), 0, 0);
            one.addView(n, new LinearLayout.LayoutParams(-1, -2));
            one.setContentDescription("Barre " + Theme.TRACES[i]);
            View.OnClickListener pick = new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (which == chosen) return;
                    m.prefs.edit().putInt(Ui.theme.key("trace"), which).commit();
                    m.recreate();
                } };
            one.setOnClickListener(pick);
            s.setClickable(false);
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

    private static final class Sample extends View {
        private final int trace;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        Sample(MainActivity m, int trace) { super(m); this.trace = trace; }
        @Override protected void onDraw(Canvas c) {
            float in = Ui.u(24), hi = Ui.u(36), bar = Math.max(2, Ui.u(trace == Theme.DOTS ? 4 : 3));
            Waveform.draw(c, p, box, trace, in, (getHeight() - hi) / 2, getWidth() - 2 * in, hi, bar, 0.58f, 11, Ui.ACCENT, 0, 1);
        }
    }
}
