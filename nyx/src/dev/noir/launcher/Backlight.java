package dev.noir.launcher;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * How bright the screen is, at the top of the settings. Nyx may always dim its own screen; once Android lets it change the
 * system's settings, the level is the unit's own and holds in the other apps too.
 */
final class Backlight {
    private static final String LEVEL = "backlight";
    private static final int LEAST = 4;

    /** The level asked for Nyx alone, 0 to 1; -1: the unit's own. */
    static float own(MainActivity m) { int v = m.prefs.getInt(LEVEL, -1); return v < 0 || everywhere(m) ? -1 : v / 100f; }

    static boolean everywhere(Context c) {
        try { return (Boolean) Settings.System.class.getMethod("canWrite", Context.class).invoke(null, c); } catch (Exception e) { return false; }
    }

    /** % shown: what was asked for, else what the unit says */
    static int level(MainActivity m) {
        int v = m.prefs.getInt(LEVEL, -1);
        if (v >= 0 && !everywhere(m)) return v;
        int u = Settings.System.getInt(m.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, -1);
        return u < 0 ? v < 0 ? 100 : v : Math.max(LEAST, Math.min(100, Math.round(u * 100 / 255f)));
    }

    static void set(MainActivity m, int percent) {
        percent = Math.max(LEAST, Math.min(100, percent));
        m.prefs.edit().putInt(LEVEL, percent).apply();
        if (everywhere(m)) try {
            Settings.System.putInt(m.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            Settings.System.putInt(m.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, Math.round(percent * 2.55f));
        } catch (RuntimeException ignored) { }
        m.sensorTick();
    }

    private static boolean asked;

    /** Nyx is back on screen, maybe from the page where Android was told to let it: the level then becomes the unit's. */
    static void back(MainActivity m) {
        if (!asked) return;
        asked = false;
        if (!everywhere(m)) return;
        int v = m.prefs.getInt(LEVEL, -1);
        if (v >= 0) set(m, v);
        if (m.settings.getVisibility() == View.VISIBLE) m.fillSettings();
    }

    static View row(final MainActivity m) {
        LinearLayout row = new LinearLayout(m);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.u(24), Ui.u(6), Ui.u(24), Ui.u(6));
        row.setBackground(Ui.card());
        TextView name = Ui.text(m, Ui.medium, 21, Ui.TEXT);
        name.setText("Luminosité");
        row.addView(name, new LinearLayout.LayoutParams(-2, -2));
        final TextView figure = Ui.text(m, Ui.medium, 19, Ui.TEXT_2);
        figure.setGravity(Gravity.END);
        final Bar[] bar = new Bar[1];
        final TextView unit = button(m, "Celle du poste");
        unit.setVisibility(own(m) < 0 ? View.GONE : View.VISIBLE);
        unit.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            m.prefs.edit().remove(LEVEL).apply();
            m.sensorTick();
            bar[0].show(level(m)); figure.setText(level(m) + " %"); unit.setVisibility(View.GONE); } });
        bar[0] = new Bar(m, new Bar.Slid() { @Override public void to(int percent) {
            figure.setText(percent + " %");
            set(m, percent);
            if (own(m) >= 0) unit.setVisibility(View.VISIBLE); } });
        bar[0].show(level(m));
        figure.setText(level(m) + " %");
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, Ui.u(64), 1f);
        bl.leftMargin = Ui.u(28); bl.rightMargin = Ui.u(8);
        row.addView(bar[0], bl);
        row.addView(figure, new LinearLayout.LayoutParams(Ui.u(76), -2));
        if (!everywhere(m)) {
            TextView all = button(m, "Aussi hors de Nyx");
            all.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { ask(m); } });
            row.addView(unit, side());
            row.addView(all, side());
        }
        return row;
    }

    private static LinearLayout.LayoutParams side() { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2); l.leftMargin = Ui.u(20); return l; }

    private static TextView button(Context c, String s) {
        TextView t = Ui.text(c, Ui.medium, 18, Ui.TEXT_2);
        t.setText(s);
        t.setBackground(Ui.pill(0, Ui.PILL_EDGE));
        t.setPadding(Ui.u(22), Ui.u(11), Ui.u(22), Ui.u(11));
        return t;
    }

    private static void ask(MainActivity m) {
        asked = true;
        try { m.startActivity(new Intent("android.settings.action.MANAGE_WRITE_SETTINGS", Uri.parse("package:" + m.getPackageName()))); }
        catch (Exception e) { m.toast("Ce poste n'a pas cet écran d'autorisation"); }
    }

    /** A bar to slide a finger along, from anywhere on it. */
    static final class Bar extends View {
        interface Slid { void to(int percent); }
        private final Slid then;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private int percent;
        private float downX;
        private int from;
        /** it goes no lower; and what to do when the finger leaves it */
        int least = LEAST;
        Runnable left;

        Bar(Context c, Slid then) { super(c); this.then = then; setContentDescription("Luminosité"); }

        void show(int percent) { this.percent = percent; invalidate(); }

        private float knob() { return Ui.u(13); }

        @Override protected void onDraw(Canvas c) {
            float h = Ui.u(8), k = knob(), y = getHeight() / 2f, l = k, w = getWidth() - 2 * k, x = l + w * percent / 100f, round = Math.min(h / 2, h / 2 * Math.max(0, Ui.theme.roundness()) + 0.01f);
            p.setColor(Ui.TRACK);
            r.set(l, y - h / 2, l + w, y + h / 2);
            c.drawRoundRect(r, round, round, p);
            p.setColor(Ui.ACCENT);
            r.set(l, y - h / 2, x, y + h / 2);
            c.drawRoundRect(r, round, round, p);
            // square or round, as the theme's buttons are
            float kr = Ui.theme.buttons() == 0 ? Ui.u(2) : k;
            p.setColor(Ui.TEXT);
            r.set(x - k, y - k, x + k, y + k);
            c.drawRoundRect(r, kr, kr, p);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            float w = Math.max(1, getWidth() - 2 * knob());
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                    downX = e.getX();
                    // from the knob it is dragged; elsewhere it comes to the finger
                    float at = knob() + w * percent / 100f;
                    if (Math.abs(at - downX) > Ui.u(36)) move(Math.round((downX - knob()) / w * 100));
                    from = percent;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    move(from + Math.round((e.getX() - downX) / w * 100));
                    return true;
                case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:
                    if (left != null) left.run();
            }
            return true;
        }

        private void move(int to) {
            to = Math.max(least, Math.min(100, to));
            if (to == percent) return;
            show(to);
            then.to(to);
        }
    }

    private Backlight() { }
}
