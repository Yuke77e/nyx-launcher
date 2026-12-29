package dev.noir.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Recorded values against seconds since the start; several runs on the same axes. */
final class Curve extends View {
    private static final class Line {
        float[] t, v; int color; String fmt;
    }
    private final List<Line> lines = new ArrayList<>();
    /** each line on its own scale (two different values on a small widget), without figures */
    boolean separate;
    String empty = "";
    /** values in order rather than against time: no seconds along the bottom */
    boolean plain;
    /** what the bottom of the scale stands for */
    float low;

    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG), grid = new Paint(), txt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path p = new Path();

    Curve(Context c) {
        super(c);
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeJoin(Paint.Join.ROUND);
        pen.setStrokeCap(Paint.Cap.ROUND);
        txt.setTypeface(Ui.medium);
    }

    void clear() { lines.clear(); invalidate(); }

    void add(float[] t, float[] v, int color, String fmt) {
        Line l = new Line();
        l.t = t; l.v = v; l.color = color; l.fmt = fmt;
        lines.add(l);
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        txt.setTextSize(Ui.u(12));
        txt.setColor(Ui.TEXT_3);
        float end = 0, hi = 0;
        boolean any = false;
        for (Line l : lines) {
            if (l.t.length > 0) end = Math.max(end, l.t[l.t.length - 1]);
            for (float f : l.v) if (!Float.isNaN(f)) { hi = Math.max(hi, f); any = true; }
        }
        if (!any) {
            txt.setTextAlign(Paint.Align.CENTER);
            txt.setTextSize(Ui.u(14));
            c.drawText(empty, w / 2, h / 2, txt);
            return;
        }
        float padL = separate ? Ui.u(2) : Ui.u(52), padB = separate ? Ui.u(2) : Ui.u(22), padT = Ui.u(8);
        float gw = w - padL - Ui.u(6), gh = h - padB - padT;
        hi = low + Chart.niceCeil(Math.max(hi - low, 0.1f));
        end = Math.max(end, 1);
        grid.setColor(Ui.CARD_EDGE);
        grid.setStrokeWidth(Math.max(1, Ui.u(1)));
        for (int g = 0; g <= 3; g++) {
            float y = padT + gh - gh * g / 3f;
            c.drawLine(padL, y, padL + gw, y, grid);
            if (!separate && !lines.isEmpty()) {
                txt.setTextAlign(Paint.Align.RIGHT);
                c.drawText(String.format(Locale.FRANCE, hi - low < 5 || low > 0 ? "%.1f" : "%.0f", low + (hi - low) * g / 3f), padL - Ui.u(8), y + Ui.u(4), txt);
            }
        }
        if (!separate && !plain) {
            txt.setTextAlign(Paint.Align.LEFT);
            c.drawText("0 s", padL, h - Ui.u(4), txt);
            txt.setTextAlign(Paint.Align.RIGHT);
            c.drawText(String.format(Locale.FRANCE, "%.0f s", end), padL + gw, h - Ui.u(4), txt);
        }
        for (int i = lines.size() - 1; i >= 0; i--) {      // the first one added lies on top
            Line l = lines.get(i);
            float top = hi;
            if (separate) {
                top = 0.1f;
                for (float f : l.v) if (!Float.isNaN(f)) top = Math.max(top, f);
            }
            p.reset();
            boolean pen0 = false;
            for (int k = 0; k < l.v.length && k < l.t.length; k++) {
                if (Float.isNaN(l.v[k])) continue;      // a value read every other cycle: join across
                float x = padL + gw * l.t[k] / end, y = padT + gh - (separate ? gh * Math.max(0, l.v[k]) / top : gh * Math.max(0, l.v[k] - low) / (top - low));
                if (pen0) p.lineTo(x, y); else p.moveTo(x, y);
                pen0 = true;
            }
            pen.setColor(l.color);
            pen.setStrokeWidth(Ui.u(2.4f));
            c.drawPath(p, pen);
        }
    }
}
