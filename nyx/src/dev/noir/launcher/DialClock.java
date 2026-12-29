package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import java.util.Calendar;

/** A clock with hands, in the figures and colours of the theme. */
final class DialClock extends View {
    private final MainActivity m;
    private final boolean window;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF box = new RectF();

    /** @param window the day of the month is written in a small window */
    DialClock(MainActivity m, boolean window) { super(m); this.m = m; this.window = window; setContentDescription("Horloge"); }

    private final Runnable tick = new Runnable() { @Override public void run() { invalidate(); wait_(); } };
    private void wait_() { removeCallbacks(tick); postDelayed(tick, m.resumed ? 1000 - System.currentTimeMillis() % 1000 : 4000); }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); wait_(); }
    @Override protected void onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow(); }

    /** A hand of this length and width, pointing at a turn between 0 and 1. */
    private void hand(Canvas c, float cx, float cy, double turn, float tail, float tip, float wide, float end, int colour) {
        c.save();
        c.rotate((float) (turn * 360), cx, cy);
        path.reset();
        path.moveTo(cx - wide * 0.55f, cy + tail); path.lineTo(cx - wide / 2, cy); path.lineTo(cx - end / 2, cy - tip); path.lineTo(cx + end / 2, cy - tip); path.lineTo(cx + wide / 2, cy); path.lineTo(cx + wide * 0.55f, cy + tail); path.close();
        p.setColor(colour);
        c.drawPath(path, p);
        c.restore();
    }

    @Override protected void onDraw(Canvas c) {
        float r = Math.min(getWidth(), getHeight()) / 2f - 1, cx = getWidth() / 2f, cy = getHeight() / 2f;
        if (r < Ui.u(12)) return;
        if (Ui.theme == Theme.MONTRE) { watch(c, cx, cy, r); return; }
        boolean own = Ui.theme == Theme.HERITAGE;
        p.setStyle(Paint.Style.FILL);
        float rim = own ? r * 0.055f : 0;
        if (own) {
            int hi = Ui.theme.tone.on(Ui.isLight ? 0xFFFFFFFF : 0xFFF1EEE6), lo = Ui.theme.tone.on(Ui.isLight ? 0xFF8D8778 : 0xFF5E594F);
            p.setShader(new LinearGradient(cx - r * 0.5f, cy - r, cx + r * 0.5f, cy + r, new int[] { hi, Landscape.mix(hi, lo, 0.7f), lo, Landscape.mix(hi, lo, 0.25f), hi }, new float[] { 0, 0.30f, 0.52f, 0.72f, 1 }, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r, p);
            p.setShader(new LinearGradient(0, cy - r, 0, cy + r, Ui.theme.tone.ground(Ui.isLight ? 0xFFE9DEC6 : 0xFF060504, Ui.isLight), Ui.theme.tone.ground(Ui.isLight ? 0xFFFFFBF0 : 0xFF221C18, Ui.isLight), Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r - rim, p);
            p.setShader(null);
        }
        float in = r - rim * 1.7f;
        // minutes and hours
        for (int i = 0; i < 60; i++) {
            boolean hour = i % 5 == 0;
            double a = Math.PI * i / 30;
            float s = (float) Math.sin(a), o = -(float) Math.cos(a), to = in - in * (hour ? 0.085f : 0.045f);
            if (!hour && r < Ui.u(48)) continue;
            p.setStrokeWidth(Math.max(1, r * (hour ? 0.022f : 0.010f)));
            p.setColor(hour ? Ui.TEXT : Ui.TEXT_3);
            c.drawLine(cx + s * in, cy + o * in, cx + s * to, cy + o * to, p);
        }
        p.setTypeface(Ui.light);
        p.setTextAlign(Paint.Align.CENTER);
        boolean all = r > Ui.u(80);
        p.setTextSize(r * (all ? 0.205f : 0.27f) * Math.min(1.1f, Ui.theme.figure()));
        p.setColor(Ui.TEXT);
        float at = in * (all ? 0.775f : 0.72f), drop = -(p.ascent() + p.descent()) / 2;
        android.graphics.Rect ink = new android.graphics.Rect();
        p.getTextBounds("0", 0, 1, ink);
        drop = -(ink.top + ink.bottom) / 2f;
        Calendar now = Calendar.getInstance();
        for (int i = 1; i <= 12; i++) {
            if (!all && i % 3 != 0 || window && i == 3) continue;
            double a = Math.PI * i / 6;
            c.drawText(String.valueOf(i), cx + at * (float) Math.sin(a), cy - at * (float) Math.cos(a) + drop, p);
        }
        if (window) {
            // the day of the month, on a disc behind the dial
            float ts = r * (all ? 0.20f : 0.26f);
            p.setTypeface(Ui.medium);
            p.setTextSize(ts);
            String day = String.valueOf(now.get(Calendar.DAY_OF_MONTH));
            float half = Math.max(p.measureText("30"), ts) / 2 + ts * 0.16f, x = cx + in * 0.90f - half;
            box.set(x - half, cy - ts * 0.62f, x + half, cy + ts * 0.62f);
            p.setColor(Ui.isLight ? Landscape.mix(Ui.CARD | 0xFF000000, 0xFFFFFFFF, 0.6f) : Landscape.mix(Ui.BG | 0xFF000000, Ui.TEXT, 0.10f));
            c.drawRoundRect(box, ts * 0.12f, ts * 0.12f, p);
            p.setColor(Ui.ACCENT);
            p.getTextBounds("0", 0, 1, ink);
            c.drawText(day, x, cy - (ink.top + ink.bottom) / 2f, p);
        }
        float s = now.get(Calendar.SECOND), min = now.get(Calendar.MINUTE) + s / 60, h = now.get(Calendar.HOUR) + min / 60, wide = Math.max(2, r * 0.052f);
        float off = r * 0.022f;
        for (int shade = 1; shade >= 0; shade--) {
            c.save();
            if (shade == 1) c.translate(off * 0.6f, off);
            int body = shade == 1 ? Ui.isLight ? 0x33000000 : 0x66000000 : Ui.TEXT, thin = shade == 1 ? body : Ui.ACCENT;
            hand(c, cx, cy, h / 12, r * 0.12f, in * 0.50f, wide * 1.25f, wide * 0.55f, body);
            hand(c, cx, cy, min / 60, r * 0.14f, in * 0.80f, wide, wide * 0.40f, body);
            hand(c, cx, cy, s / 60, r * 0.20f, in * 0.86f, Math.max(1.5f, wide * 0.36f), Math.max(1, wide * 0.24f), thin);
            c.restore();
        }
        p.setColor(Ui.ACCENT);
        c.drawCircle(cx, cy, r * 0.050f, p);
        p.setColor(Landscape.mix(Ui.ACCENT, 0xFF000000, 0.45f));
        c.drawCircle(cx, cy, r * 0.018f, p);
    }

    /** Montre: a turning bezel, lacquer brushed from the centre, applied marks, no figure but the day, a red tip on the seconds. */
    private void watch(Canvas c, float cx, float cy, float r) {
        boolean day = Ui.isLight, big = r > Ui.u(60);
        Theme t = Ui.theme;
        int steel = t.tone.on(day ? 0xFFB4BBC6 : 0xFFD3DEE9), dark = t.tone.on(day ? 0xFF6E7888 : 0xFF46566A), blue = Landscape.mix(t.washed(day ? 0xFF1E3A78 : 0xFF14406E, day), 0xFF000000, 0), lume = day ? 0xFFFFFFFF : t.tone.on(0xFFF2F7FB);
        p.setShader(new LinearGradient(cx - r * 0.6f, cy - r, cx + r * 0.6f, cy + r, new int[] { steel, dark, steel, dark, steel }, new float[] { 0, 0.3f, 0.5f, 0.75f, 1 }, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, p);
        p.setShader(null);
        // the bezel: blue by day, nearly black by night
        float b1 = r * 0.965f, b0 = r * 0.815f;
        p.setColor(day ? blue : Landscape.mix(blue, 0xFF000000, 0.72f));
        c.drawCircle(cx, cy, b1, p);
        for (int i = 0; i < 60; i++) {
            boolean five = i % 5 == 0;
            if (i == 0 || !five && !big) continue;
            double a = Math.PI * i / 30;
            float s = (float) Math.sin(a), o = -(float) Math.cos(a), m = (b0 + b1) / 2, l = (b1 - b0) * (five ? 0.30f : 0.13f);
            p.setStrokeWidth(Math.max(1, r * (five ? 0.018f : 0.008f)));
            p.setStrokeCap(Paint.Cap.BUTT);
            p.setColor(Landscape.alpha(lume, five ? 0.92f : 0.6f));
            c.drawLine(cx + s * (m - l), cy + o * (m - l), cx + s * (m + l), cy + o * (m + l), p);
        }
        float q = (b1 - b0) * 0.42f;
        path.reset();
        path.moveTo(cx - q, cy - b1 + q * 0.45f); path.lineTo(cx + q, cy - b1 + q * 0.45f); path.lineTo(cx, cy - b0 - q * 0.25f); path.close();
        p.setColor(lume);
        c.drawPath(path, p);
        // the dial
        p.setShader(new LinearGradient(cx, cy - b0, cx, cy + b0, steel, dark, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, b0, p);
        float d = b0 - Math.max(1.2f, r * 0.016f);
        int deep = day ? 0xFFF1F1EE : Landscape.mix(blue, 0xFF000000, 0.45f), high = day ? 0xFFFFFFFF : Landscape.mix(blue, 0xFFFFFFFF, 0.10f);
        p.setShader(new android.graphics.SweepGradient(cx, cy, new int[] { deep, high, deep, Landscape.mix(deep, high, 0.5f), deep, high, deep, Landscape.mix(deep, high, 0.5f), deep }, null));
        c.drawCircle(cx, cy, d, p);
        p.setShader(null);
        for (int i = 0; i < 60 && big; i++) {
            if (i % 5 == 0) continue;
            double a = Math.PI * i / 30;
            float s = (float) Math.sin(a), o = -(float) Math.cos(a);
            p.setStrokeWidth(Math.max(1, r * 0.008f));
            p.setColor(Landscape.alpha(day ? blue : lume, 0.55f));
            c.drawLine(cx + s * d * 0.96f, cy + o * d * 0.96f, cx + s * d * 0.915f, cy + o * d * 0.915f, p);
        }
        // marks cut in two facets, two of them at twelve
        int bright = day ? 0xFFAEB6C2 : 0xFFFFFFFF, shade = day ? 0xFF4C5668 : 0xFF93A3B4;
        for (int i = 0; i < 12; i++) {
            if (window && i == 3) continue;
            c.save();
            c.rotate(i * 30, cx, cy);
            float w = r * (i % 3 == 0 ? 0.030f : 0.023f), y0 = cy - d * 0.945f, y1 = cy - d * (i % 3 == 0 ? 0.735f : 0.785f);
            for (int j = i == 0 ? -1 : 0; j <= (i == 0 ? 1 : 0); j += 2) {
                float x = cx + j * w * 1.25f;
                p.setColor(t.tone.on(bright)); c.drawRect(x - w, y0, x, y1, p);
                p.setColor(t.tone.on(shade)); c.drawRect(x, y0, x + w, y1, p);
            }
            c.restore();
        }
        Calendar now = Calendar.getInstance();
        if (window) {
            float ts = r * (big ? 0.155f : 0.22f);
            p.setTypeface(Ui.medium);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(ts);
            float half = Math.max(p.measureText("30"), ts) / 2 + ts * 0.14f, x = cx + d * 0.93f - half;
            p.setColor(t.tone.on(shade));
            box.set(x - half - 1.5f, cy - ts * 0.62f - 1.5f, x + half + 1.5f, cy + ts * 0.62f + 1.5f);
            c.drawRect(box, p);
            p.setColor(day ? 0xFFFFFFFF : t.tone.on(0xFFF2F5F8));
            box.inset(1.5f, 1.5f);
            c.drawRect(box, p);
            p.setColor(0xFF10182A);
            android.graphics.Rect ink = new android.graphics.Rect();
            p.getTextBounds("0", 0, 1, ink);
            c.drawText(String.valueOf(now.get(Calendar.DAY_OF_MONTH)), x, cy - (ink.top + ink.bottom) / 2f, p);
        }
        float s = now.get(Calendar.SECOND), min = now.get(Calendar.MINUTE) + s / 60, h = now.get(Calendar.HOUR) + min / 60, wide = Math.max(2.4f, r * 0.062f), off = r * 0.020f;
        int body = day ? Landscape.mix(blue, 0xFF000000, 0.20f) : t.tone.on(0xFFF4F8FC), tip = t.tone.grey ? body : Ui.SECOND;
        for (int over = 1; over >= 0; over--) {
            c.save();
            if (over == 1) c.translate(off * 0.6f, off);
            int soft = day ? 0x33000000 : 0x73000000;
            hand(c, cx, cy, h / 12, r * 0.10f, d * 0.52f, wide * 1.10f, wide * 0.80f, over == 1 ? soft : body);
            hand(c, cx, cy, min / 60, r * 0.12f, d * 0.84f, wide * 0.90f, wide * 0.62f, over == 1 ? soft : body);
            if (over == 0 && big) {
                // the line of lume along the two of them
                hand(c, cx, cy, h / 12, -r * 0.12f, d * 0.49f, wide * 0.40f, wide * 0.32f, day ? 0xFFFFFFFF : Landscape.mix(blue, 0xFFFFFFFF, 0.25f));
                hand(c, cx, cy, min / 60, -r * 0.12f, d * 0.81f, wide * 0.32f, wide * 0.24f, day ? 0xFFFFFFFF : Landscape.mix(blue, 0xFFFFFFFF, 0.25f));
            }
            float f = Math.max(1.3f, r * 0.014f);
            hand(c, cx, cy, s / 60, r * 0.20f, d * 0.92f, f, f, over == 1 ? soft : body);
            double a = Math.PI * s / 30;
            p.setColor(over == 1 ? soft : body);
            c.drawCircle(cx - (float) Math.sin(a) * r * 0.19f, cy + (float) Math.cos(a) * r * 0.19f, r * 0.030f, p);
            if (over == 0) { c.save(); c.rotate(s * 6, cx, cy); p.setColor(tip); c.drawRect(cx - f / 2, cy - d * 0.92f, cx + f / 2, cy - d * 0.62f, p); c.restore(); }
            c.restore();
        }
        p.setColor(steel);
        c.drawCircle(cx, cy, r * 0.046f, p);
        p.setColor(dark);
        c.drawCircle(cx, cy, r * 0.018f, p);
    }
}
