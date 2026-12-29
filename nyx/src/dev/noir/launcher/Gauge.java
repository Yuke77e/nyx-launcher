package dev.noir.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Round cluster gauge: RPM on a 240° arc with ticks and a red zone, speed in the centre. */
final class Gauge extends View {
    static final float MAX_RPM = 5000f, RED_FROM = 4200f;
    private static final float START = 150f, SWEEP = 240f;

    static final int AMBER = 0xFFE0A030;
    /** rpm a cold engine should stay under, 0 = no such zone */
    static float cold;
    private static int tone(float rpm, int normal) { return rpm >= RED_FROM ? Ui.RED : cold > 0 && rpm >= cold ? AMBER : normal; }

    private float rpmTarget = -1, rpmShown = 0;
    private String speed = "--", unit = "km/h", sub = "";
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG),
            red = new Paint(Paint.ANTI_ALIAS_FLAG), tick = new Paint(Paint.ANTI_ALIAS_FLAG),
            num = new Paint(Paint.ANTI_ALIAS_FLAG), big = new Paint(Paint.ANTI_ALIAS_FLAG),
            small = new Paint(Paint.ANTI_ALIAS_FLAG), glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final android.graphics.Path needle = new android.graphics.Path();
    private long lastFrame;

    Gauge(Context c) {
        super(c);
        for (Paint p : new Paint[] { track, fill, red, tick, glow }) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
        }
        num.setTypeface(Ui.medium);
        num.setTextAlign(Paint.Align.CENTER);
        big.setTypeface(Ui.thin);
        big.setTextAlign(Paint.Align.CENTER);
        small.setTypeface(Ui.medium);
        small.setTextAlign(Paint.Align.CENTER);
        small.setLetterSpacing(0.12f);
    }

    /** rpm < 0 = unknown. */
    void set(String speed, String unit, int rpm, String sub) {
        this.speed = speed; this.unit = unit; this.sub = sub;
        rpmTarget = rpm;
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float d = Math.min(w, h * 1.12f);
        float cx = w / 2f, cy = h / 2f + d * 0.05f;
        float stroke = d * 0.045f, r = d / 2f - stroke * 1.6f;
        oval.set(cx - r, cy - r, cx + r, cy + r);

        track.setColor(Ui.TRACK);
        track.setStrokeWidth(stroke);
        c.drawArc(oval, START, SWEEP, false, track);

        // red zone, thin, just inside the track
        float ri = r - stroke * 1.25f;
        RectF in = new RectF(cx - ri, cy - ri, cx + ri, cy + ri);
        red.setColor(Ui.RED);
        red.setStrokeWidth(stroke * 0.28f);
        red.setStrokeCap(Paint.Cap.BUTT);
        float a0 = START + SWEEP * RED_FROM / MAX_RPM;
        c.drawArc(in, a0, START + SWEEP - a0, false, red);
        if (cold > 0 && cold < RED_FROM) {
            float a1 = START + SWEEP * cold / MAX_RPM;
            red.setColor(AMBER);
            c.drawArc(in, a1, a0 - a1, false, red);
        }

        // ticks every 500 rpm, numbers every 1000
        tick.setStrokeCap(Paint.Cap.ROUND);
        num.setTextSize(d * 0.055f);
        num.setColor(Ui.TEXT_2);
        for (int k = 0; k <= (int) (MAX_RPM / 500); k++) {
            double a = Math.toRadians(START + SWEEP * k * 500f / MAX_RPM);
            boolean major = k % 2 == 0;
            float r1 = ri - stroke * 0.5f, r2 = r1 - (major ? stroke * 0.9f : stroke * 0.45f);
            tick.setStrokeWidth(major ? stroke * 0.16f : stroke * 0.1f);
            tick.setColor(tone(k * 500, major ? Ui.TEXT_2 : Ui.TEXT_3));
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            c.drawLine(cx + ca * r1, cy + sa * r1, cx + ca * r2, cy + sa * r2, tick);
            if (major) {
                float rn = r2 - stroke * 0.95f;
                c.drawText(String.valueOf(k / 2), cx + ca * rn, cy + sa * rn + num.getTextSize() * 0.36f, num);
            }
        }

        // needle arc, eased toward the target
        float target = rpmTarget < 0 ? 0 : Math.min(MAX_RPM, rpmTarget);
        long now = android.os.SystemClock.uptimeMillis();
        float dt = lastFrame == 0 ? 16 : Math.min(64, now - lastFrame);
        lastFrame = now;
        rpmShown += (target - rpmShown) * Math.min(1f, dt / 110f);
        if (Math.abs(target - rpmShown) < 4) rpmShown = target;
        float sw = SWEEP * rpmShown / MAX_RPM;
        if (Ui.theme.dials()) {
            // a needle that turns behind the figures of the speed
            double a = Math.toRadians(START + sw);
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a), tip = r + stroke * 0.35f, tail = r * 0.60f, half = stroke * 0.24f;
            needle.reset();
            needle.moveTo(cx + ca * tip, cy + sa * tip);
            needle.lineTo(cx + ca * tail - sa * half, cy + sa * tail + ca * half);
            needle.lineTo(cx + ca * tail + sa * half, cy + sa * tail - ca * half);
            needle.close();
            fill.setStyle(Paint.Style.FILL);
            fill.setShader(null);
            fill.setColor(0x59000000);
            c.save();
            c.translate(0, stroke * 0.22f);
            c.drawPath(needle, fill);
            c.restore();
            fill.setColor(cold > 0 ? tone(rpmShown, Ui.ACCENT) : Ui.ACCENT);
            c.drawPath(needle, fill);
            fill.setStyle(Paint.Style.STROKE);
        } else if (sw > 0.5f) {
            int col = tone(rpmShown, Ui.BRIGHT);
            glow.setStrokeWidth(stroke * 2.2f);
            glow.setColor((col & 0x00FFFFFF) | (Ui.isLight ? 0x10000000 : 0x22000000));
            c.drawArc(oval, START, sw, false, glow);
            fill.setStrokeWidth(stroke);
            fill.setColor(col);
            fill.setShader(!Ui.theme.glass && !Ui.theme.metal || col != Ui.BRIGHT ? null : new android.graphics.LinearGradient(cx - r, cy, cx + r, cy, Ui.ACCENT, Ui.SECOND, android.graphics.Shader.TileMode.CLAMP));
            c.drawArc(oval, START, sw, false, fill);
            // tip dot
            double a = Math.toRadians(START + sw);
            tick.setColor(Ui.BG);
            tick.setStrokeWidth(stroke * 0.35f);
            c.drawPoint(cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r, tick);
        }

        // centre: speed
        big.setColor(Ui.TEXT);
        big.setTextSize(d * 0.27f);
        // between the numbers of the scale
        float room = 2 * (ri - stroke * 2.35f - num.getTextSize() * 0.95f), wide = big.measureText(speed);
        if (wide > room) big.setTextSize(big.getTextSize() * room / wide);
        c.drawText(speed, cx, cy + d * 0.05f, big);
        small.setColor(Ui.TEXT_2);
        small.setTextSize(d * 0.052f);
        c.drawText(unit.toUpperCase(java.util.Locale.FRANCE), cx, cy + d * 0.13f, small);
        if (!sub.isEmpty()) {
            small.setColor(tone(rpmShown, Ui.TEXT));
            small.setTextSize(d * 0.06f);
            c.drawText(sub, cx, cy + r * 0.86f, small);
        }

        if (rpmShown != target) postInvalidateOnAnimation();
        else lastFrame = 0;
    }
}
