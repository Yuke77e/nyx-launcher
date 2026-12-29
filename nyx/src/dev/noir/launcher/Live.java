package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The engine's values over the last two minutes: up to four curves, and lowest, average, highest of each. */
final class Live {
    private static final int N = 120;
    static final String[] NAME = { "Régime", "Vitesse", "Charge", "Pédale", "Turbo", "Rampe", "Débit d'air", "Eau", "Air admis", "Batterie" };
    static final String[] UNIT = { "tr/min", "km/h", "%", "%", "bar", "bar", "g/s", "°C", "°C", "V" };
    /** what the curve's height stands for */
    private static final float[][] RANGE = { { 0, 5000 }, { 0, 200 }, { 0, 100 }, { 0, 100 }, { 0, 1.6f }, { 0, 1600 }, { 0, 200 }, { -20, 120 }, { -20, 100 }, { 10, 16 } };
    private final MainActivity m;
    private final float[][] v = new float[NAME.length][N];
    private int n, head;
    private final float[] low = new float[NAME.length], high = new float[NAME.length], sum = new float[NAME.length], now = new float[NAME.length];
    private final int[] count = new int[NAME.length];
    private final List<Integer> on = new ArrayList<>();
    private final TextView[][] cells = new TextView[NAME.length][];
    private final View[] marks = new View[NAME.length];
    private View graph;

    Live(MainActivity m) { this.m = m; clear(); }

    void clear() {
        n = head = 0;
        for (int i = 0; i < NAME.length; i++) { low[i] = high[i] = now[i] = Float.NaN; sum[i] = 0; count[i] = 0; }
    }

    private static float of(boolean known, float x) { return known ? x : Float.NaN; }

    void sample(long at) {
        now[0] = of(Demo.rpm() >= 0, Demo.rpm()); now[1] = of(Demo.speed() >= 0, Demo.speed()); now[2] = of(Demo.load() >= 0, Demo.load()); now[3] = of(Demo.pedal() >= 0, Demo.pedal());
        now[4] = Demo.boostBar(); now[5] = of(Demo.railBar() >= 0, Demo.railBar()); now[6] = of(Demo.maf() >= 0, Demo.maf()); now[7] = of(Demo.coolant() > -100, Demo.coolant());
        now[8] = of(Demo.intake() > -100, Demo.intake()); now[9] = of(Demo.volts() > 0, Demo.volts());
        for (int i = 0; i < NAME.length; i++) {
            v[i][head] = now[i];
            if (Float.isNaN(now[i])) continue;
            low[i] = Float.isNaN(low[i]) ? now[i] : Math.min(low[i], now[i]);
            high[i] = Float.isNaN(high[i]) ? now[i] : Math.max(high[i], now[i]);
            sum[i] += now[i];
            count[i]++;
        }
        head = (head + 1) % N;
        n = Math.min(N, n + 1);
    }

    private int colour(int k) { return new int[] { Ui.ACCENT, Ui.TEXT, 0xFFE0A030, 0xFF5B9BD5 }[k % 4]; }

    private void picks() {
        on.clear();
        for (String s : m.prefs.getString("diagLive", "0,2,4,5").split(",")) try { int i = Integer.parseInt(s); if (i >= 0 && i < NAME.length && on.size() < 4) on.add(i); } catch (NumberFormatException ignored) {}
    }

    View chart() {
        picks();
        graph = new View(m) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                float l = Ui.u(24), r = getWidth() - Ui.u(24), t = Ui.u(24), b = getHeight() - Ui.u(40);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1);
                p.setColor(Ui.CARD_EDGE);
                for (int i = 0; i <= 4; i++) c.drawLine(l, t + (b - t) * i / 4, r, t + (b - t) * i / 4, p);
                p.setStyle(Paint.Style.FILL);
                p.setTypeface(Ui.medium);
                p.setTextSize(Ui.u(15));
                p.setColor(Ui.TEXT_2);
                String[] when = { "2 min", "1 min", "maintenant" };
                for (int i = 0; i < 3; i++) { p.setTextAlign(i == 0 ? Paint.Align.LEFT : i == 1 ? Paint.Align.CENTER : Paint.Align.RIGHT); c.drawText(when[i], l + (r - l) * i / 2, getHeight() - Ui.u(14), p); }
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeJoin(Paint.Join.ROUND);
                p.setStrokeWidth(Ui.u(2.5f));
                for (int k = 0; k < on.size(); k++) {
                    int s = on.get(k);
                    Path q = new Path();
                    boolean down = false;
                    for (int i = 0; i < n; i++) {
                        float x = v[s][(head - n + i + N) % N];
                        if (Float.isNaN(x)) { down = false; continue; }
                        float px = r - (r - l) * (n - 1 - i) / (N - 1), py = b - (b - t) * Math.max(0, Math.min(1, (x - RANGE[s][0]) / (RANGE[s][1] - RANGE[s][0])));
                        if (down) q.lineTo(px, py); else q.moveTo(px, py);
                        down = true;
                    }
                    p.setColor(colour(k));
                    c.drawPath(q, p);
                }
            }
        };
        return graph;
    }

    LinearLayout table() {
        LinearLayout t = new LinearLayout(m);
        t.setOrientation(LinearLayout.VERTICAL);
        row(t, -1);
        for (int i = 0; i < NAME.length; i++) row(t, i);
        return t;
    }

    private void row(LinearLayout to, final int i) {
        LinearLayout r = new LinearLayout(m);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(Ui.u(16), Ui.u(i < 0 ? 4 : 12), Ui.u(16), Ui.u(i < 0 ? 4 : 12));
        View d = new View(m);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Ui.u(16), Ui.u(16));
        dl.rightMargin = Ui.u(16);
        r.addView(d, dl);
        TextView a = Ui.text(m, Ui.medium, i < 0 ? 15 : 19, i < 0 ? Ui.TEXT_2 : Ui.TEXT);
        a.setText(i < 0 ? "" : NAME[i]);
        r.addView(a, new LinearLayout.LayoutParams(0, -2, 1.5f));
        TextView[] c = new TextView[4];
        String[] h = { "Maintenant", "Mini", "Moyenne", "Maxi" };
        for (int k = 0; k < 4; k++) {
            c[k] = Ui.text(m, k == 0 && i >= 0 ? Ui.semibold : Ui.regular, i < 0 ? 15 : 19, i < 0 || k > 0 ? Ui.TEXT_2 : Ui.TEXT);
            c[k].setGravity(Gravity.END);
            if (i < 0) c[k].setText(h[k]);
            r.addView(c[k], new LinearLayout.LayoutParams(0, -2, k == 0 ? 1.4f : 1f));
        }
        if (i >= 0) {
            cells[i] = c; marks[i] = d;
            r.setBackground(Ui.pressable(new android.graphics.drawable.ColorDrawable(0), Ui.u(14)));
            r.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { pick(i); } });
        }
        to.addView(r);
    }

    /** a fifth curve pushes out the oldest */
    void pick(int i) {
        if (!on.remove((Integer) i)) { if (on.size() == 4) on.remove(0); on.add(i); }
        StringBuilder s = new StringBuilder();
        for (int k : on) s.append(s.length() > 0 ? "," : "").append(k);
        m.prefs.edit().putString("diagLive", s.toString()).apply();
        refresh();
    }

    private static String say(int i, float x) { return Float.isNaN(x) ? "--" : String.format(Locale.FRANCE, i == 4 || i == 9 ? "%.1f" : "%.0f", x); }

    void refresh() {
        if (graph == null) return;
        graph.invalidate();
        for (int i = 0; i < NAME.length; i++) {
            if (cells[i] == null) return;
            cells[i][0].setText(say(i, now[i]) + (Float.isNaN(now[i]) ? "" : " " + UNIT[i]));
            cells[i][1].setText(say(i, low[i]));
            cells[i][2].setText(say(i, count[i] == 0 ? Float.NaN : sum[i] / count[i]));
            cells[i][3].setText(say(i, high[i]));
            int k = on.indexOf(i);
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            g.setColor(k < 0 ? 0 : colour(k));
            g.setStroke(Math.max(1, Ui.u(2)), k < 0 ? Ui.TEXT_3 : colour(k));
            marks[i].setBackground(g);
        }
    }
}
