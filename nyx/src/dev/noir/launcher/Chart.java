package dev.noir.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

import java.util.Locale;

/** Line chart with a soft area fill: either live (Car history, last N seconds) or a fixed series. */
final class Chart extends View {
    float[] series;          // live: one of Car.h*; fixed: values evenly spaced
    boolean live = true;
    long windowMs = 120_000;
    float min = 0, max = 1;  // y range (auto-extends upward)
    String fmt = "%.0f";
    int color = 0;           // 0 = text colour
    float alertFrom = Float.NaN;

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG),
            grid = new Paint(Paint.ANTI_ALIAS_FLAG), txt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path p = new Path(), a = new Path();

    Chart(Context c) {
        super(c);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeCap(Paint.Cap.ROUND);
        grid.setStyle(Paint.Style.STROKE);
        txt.setTypeface(Ui.medium);
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float padL = Ui.u(44), padB = Ui.u(22), padT = Ui.u(8);
        float gw = w - padL - Ui.u(6), gh = h - padB - padT;
        int col = color == 0 ? Ui.TEXT : color;

        // collect points
        int n;
        float[] xs, ys;
        if (live) {
            n = Car.hCount;
            xs = new float[n]; ys = new float[n];
            long now = System.currentTimeMillis();
            int k = 0;
            for (int i = 0; i < n; i++) {
                int idx = (Car.hHead - n + i + Car.HN) % Car.HN;
                long t = Car.hT[idx];
                if (now - t > windowMs) continue;
                xs[k] = 1f - (now - t) / (float) windowMs;
                ys[k] = series[idx];
                k++;
            }
            n = k;
        } else {
            n = series == null ? 0 : series.length;
            xs = new float[n]; ys = new float[n];
            for (int i = 0; i < n; i++) { xs[i] = n == 1 ? 1 : i / (float) (n - 1); ys[i] = series[i]; }
        }
        float hi = max;
        for (int i = 0; i < n; i++) if (!Float.isNaN(ys[i]) && ys[i] > hi) hi = ys[i];
        hi = niceCeil(hi);
        float lo = min;

        // grid + labels
        grid.setColor(Ui.CARD_EDGE);
        grid.setStrokeWidth(Math.max(1, Ui.u(1)));
        txt.setColor(Ui.TEXT_3);
        txt.setTextSize(Ui.u(12));
        txt.setTextAlign(Paint.Align.RIGHT);
        for (int g = 0; g <= 3; g++) {
            float v = lo + (hi - lo) * g / 3f, y = padT + gh - gh * g / 3f;
            c.drawLine(padL, y, padL + gw, y, grid);
            c.drawText(String.format(Locale.FRANCE, fmt, v), padL - Ui.u(8), y + Ui.u(4), txt);
        }
        txt.setTextAlign(Paint.Align.LEFT);
        if (live) {
            c.drawText("-" + (windowMs / 1000) + " s", padL, h - Ui.u(4), txt);
            txt.setTextAlign(Paint.Align.RIGHT);
            c.drawText("maintenant", padL + gw, h - Ui.u(4), txt);
        }
        if (!Float.isNaN(alertFrom) && alertFrom < hi) {
            float y = padT + gh - gh * (alertFrom - lo) / (hi - lo);
            grid.setColor(Ui.RED); grid.setAlpha(120);
            c.drawLine(padL, y, padL + gw, y, grid);
            grid.setAlpha(255);
        }
        if (n < 2) {
            txt.setTextAlign(Paint.Align.CENTER);
            txt.setColor(Ui.TEXT_2);
            txt.setTextSize(Ui.u(15));
            c.drawText(live ? "En attente des données OBD…" : "Pas de courbe pour ce trajet", padL + gw / 2, padT + gh / 2, txt);
            return;
        }

        // line, broken where data is missing
        p.reset(); a.reset();
        boolean pen = false;
        float firstX = 0, lastX = 0;
        for (int i = 0; i < n; i++) {
            if (Float.isNaN(ys[i])) {
                if (pen) { a.lineTo(lastX, padT + gh); a.lineTo(firstX, padT + gh); a.close(); }
                pen = false;
                continue;
            }
            float x = padL + gw * xs[i], y = padT + gh - gh * Math.max(0, Math.min(1, (ys[i] - lo) / (hi - lo)));
            if (!pen) { p.moveTo(x, y); a.moveTo(x, padT + gh); a.lineTo(x, y); firstX = x; pen = true; }
            else { p.lineTo(x, y); a.lineTo(x, y); }
            lastX = x;
        }
        if (pen) { a.lineTo(lastX, padT + gh); a.lineTo(firstX, padT + gh); a.close(); }
        fill.setShader(new LinearGradient(0, padT, 0, padT + gh, (col & 0x00FFFFFF) | 0x38000000, col & 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawPath(a, fill);
        line.setColor(col);
        line.setStrokeWidth(Math.max(2, Ui.u(2.4f)));
        c.drawPath(p, line);
        if (live) postInvalidateDelayed(500);
    }

    static float niceCeil(float v) {
        if (v <= 0) return 1;
        double e = Math.pow(10, Math.floor(Math.log10(v)));
        double[] steps = { 1, 1.5, 2, 2.5, 3, 4, 5, 6, 8, 10 };
        for (double s : steps) if (s * e >= v) return (float) (s * e);
        return (float) (10 * e);
    }

    /** min / max / last of the live window, NaN-safe. */
    static float[] stats(float[] s, long windowMs) {
        float mn = Float.NaN, mx = Float.NaN, last = Float.NaN;
        long now = System.currentTimeMillis();
        for (int i = 0; i < Car.hCount; i++) {
            int idx = (Car.hHead - Car.hCount + i + Car.HN) % Car.HN;
            if (now - Car.hT[idx] > windowMs || Float.isNaN(s[idx])) continue;
            float v = s[idx];
            if (Float.isNaN(mn) || v < mn) mn = v;
            if (Float.isNaN(mx) || v > mx) mx = v;
            last = v;
        }
        return new float[] { mn, mx, last };
    }
}
