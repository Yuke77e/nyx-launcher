package dev.noir.launcher;

import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A row of typefaces in the settings, each one shown in itself: for the figures and titles, or for the texts. */
final class FontPicker {
    static View build(final MainActivity m, final boolean figures) {
        final Theme t = Ui.theme;
        final String key = t.key(figures ? "figures" : "texts");
        Face now = figures ? t.figures : t.texts;
        LinearLayout all = new LinearLayout(m);
        all.setOrientation(LinearLayout.VERTICAL);
        all.setPadding(0, Ui.u(14), 0, Ui.u(6));
        TextView title = Ui.text(m, Ui.regular, 21, Ui.TEXT);
        title.setText(figures ? "Police des chiffres et des titres" : "Police des textes");
        all.addView(title);
        final HorizontalScrollView sv = new HorizontalScrollView(m);
        sv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(m);
        row.setPadding(0, Ui.u(12), 0, Ui.u(12));
        for (int i = -1; i < Face.ALL.length; i++) {
            final Face f = i < 0 ? null : Face.ALL[i];
            if (f != null && !figures && !f.reads) continue;
            boolean on = f == now;
            final LinearLayout one = new LinearLayout(m);
            one.setOrientation(LinearLayout.VERTICAL);
            one.setGravity(Gravity.CENTER);
            one.setPadding(Ui.u(18), 0, Ui.u(18), 0);
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setCornerRadius(Ui.r(18));
            g.setColor(on ? Ui.SELECTED : 0);
            g.setStroke(on ? Math.max(2, Ui.u(2.5f)) : Ui.line(1), on ? Ui.ACCENT : Ui.PILL_EDGE);
            one.setBackground(Ui.pressable(g, Ui.r(18)));
            String[] files = f == null ? t.fonts : f.files;
            String name = f == null ? "Du thème" : f.name;
            if (figures) {
                TextView big = Ui.text(m, Ui.regular, 40 * (f == null ? t.figure : f.figure), Ui.TEXT);
                big.setTypeface(Theme.load(m, files[Theme.THIN]));
                big.setText("15:55");
                one.addView(big, below(0));
            }
            TextView n = Ui.text(m, Ui.regular, figures ? 15 : 21, figures ? on ? Ui.TEXT : Ui.TEXT_2 : Ui.TEXT);
            n.setTypeface(Theme.load(m, files[Theme.MEDIUM]));
            n.setText(name);
            one.addView(n, below(figures ? 8 : 0));
            one.setContentDescription((figures ? "Chiffres " : "Textes ") + name);
            one.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (f == null) m.prefs.edit().remove(key).commit(); else m.prefs.edit().putString(key, f.key).commit();
                    m.recreate();
                } });
            one.setMinimumWidth(Ui.u(figures ? 150 : 130));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, Ui.u(figures ? 104 : 64));
            lp.rightMargin = Ui.u(12);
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

    private static LinearLayout.LayoutParams below(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = Ui.u(top);
        return lp;
    }

    private FontPicker() {}
}
