package dev.noir.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

/** Exterior lights shown by Noir: ESP32 (CAN B, or the test bench) > vendor CAN box > headlight wire.
 * Reverse also comes from the head unit itself (its rear camera signal). */
final class Lamps {
    static final int PARK = 1, LOW = 2, HIGH = 4, FOG_F = 8, FOG_R = 16, LEFT = 32, RIGHT = 64, REVERSE = 128, BRAKE = 256;
    /** What is lit right now (indicators: lever state, the views do the blinking). */
    static volatile int state;

    static boolean has(int f) { return (state & f) != 0; }

    /** @param wire the head unit's own headlight wire; true when the lights changed */
    static boolean refresh(boolean wire) {
        int s = 0;
        if (Esp.lampsFresh()) {
            s = Esp.lamps();
            if ((wire && !Bench.active) || (s & (LOW | HIGH)) != 0) s |= PARK;   // wire on without dipped beam = side lights
        } else {
            long now = System.currentTimeMillis();
            boolean box = now - Car.lastBody < 3000;
            if (wire || (box && Car.lowBeam)) s |= PARK | LOW;
            if (box) {
                if (Car.sideLights) s |= PARK;
                if (Car.highBeam) s |= PARK | HIGH;
                if (Car.fogFront) s |= FOG_F;
                if (Car.fogRear) s |= FOG_R;
                if (Car.turnL || Car.hazard) s |= LEFT;
                if (Car.turnR || Car.hazard) s |= RIGHT;
            }
        }
        if ((Car.backcar || Car.camera) && !Bench.active) s |= REVERSE;
        boolean ch = s != state;
        state = s;
        return ch;
    }

    static String summary() {
        String t = has(HIGH) ? "Plein phare" : has(LOW) ? "Feux allumés" : has(PARK) ? "Veilleuses" : "Feux éteints";
        if (has(FOG_F) || has(FOG_R)) t += " · antibrouillard";
        if (has(LEFT) && has(RIGHT)) t += " · warnings";
        else if (has(LEFT)) t += " · cligno G";
        else if (has(RIGHT)) t += " · cligno D";
        if (has(REVERSE)) t += " · marche arrière";
        return t;
    }

    /** Dashboard tell-tales, only the lit ones, right aligned or centred. */
    static final class Telltales extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF r = new RectF();
        private int shown = -1;
        boolean centred;
        static final int GREEN = 0xFF35C46A, BLUE = 0xFF3D8BFF, AMBER = 0xFFFFA726;
        static final int[] ORDER = { LEFT, PARK, LOW, HIGH, FOG_F, FOG_R, RIGHT };

        Telltales(Context c) { super(c); }

        void update() { if (shown != state) { shown = state; invalidate(); } }

        @Override protected void onDraw(Canvas c) {
            int s = state;
            float h = getHeight(), step = h * 1.35f;
            int n = 0;
            for (int f : ORDER) if (visible(s, f) || centred && (f & (LEFT | RIGHT)) != 0) n++;      // centred: the arrows keep their place, nothing jumps
            float x = (getWidth() - n * step + (step - h)) * (centred ? 0.5f : 1f);
            boolean on = (SystemClock.uptimeMillis() / 380) % 2 == 0;
            for (int f : ORDER) {
                boolean arrow = f == LEFT || f == RIGHT, lit = visible(s, f);
                if (!lit && !(centred && arrow)) continue;
                if (lit && (!arrow || on)) icon(c, f, x, h);
                x += step;
            }
            if ((s & (LEFT | RIGHT)) != 0) postInvalidateDelayed(100);
        }

        private static boolean visible(int s, int f) {
            if ((s & f) == 0) return false;
            return f != PARK || (s & (LOW | HIGH)) == 0;
        }

        private void icon(Canvas c, int f, float x, float h) {
            p.setColor(f == HIGH ? BLUE : f == FOG_R ? AMBER : GREEN);
            p.setStrokeWidth(h * 0.085f);
            p.setStrokeCap(Paint.Cap.ROUND);
            path.reset();
            if (f == LEFT || f == RIGHT) {
                float d = f == LEFT ? 1 : -1, m = x + h / 2;
                path.moveTo(m - d * h * 0.46f, h * 0.5f);
                path.lineTo(m, h * 0.12f); path.lineTo(m, h * 0.33f);
                path.lineTo(m + d * h * 0.44f, h * 0.33f); path.lineTo(m + d * h * 0.44f, h * 0.67f);
                path.lineTo(m, h * 0.67f); path.lineTo(m, h * 0.88f);
                path.close();
                p.setStyle(Paint.Style.FILL);
                c.drawPath(path, p);
                return;
            }
            p.setStyle(Paint.Style.STROKE);
            if (f == PARK) {
                for (int k = -1; k <= 1; k += 2) {
                    float m = x + h / 2;
                    r.set(m + k * h * 0.17f - h * 0.10f, h * 0.36f, m + k * h * 0.17f + h * 0.10f, h * 0.64f);
                    c.drawArc(r, k < 0 ? 90 : 270, 180, true, p);
                    for (int i = -1; i <= 1; i++)
                        c.drawLine(m + k * h * 0.36f, h * (0.5f + i * 0.14f), m + k * h * 0.48f, h * (0.5f + i * 0.22f), p);
                }
                return;
            }
            // lamp "D" and its rays (rear fog is mirrored, like on the dashboard)
            boolean mir = f == FOG_R;
            c.save();
            if (mir) c.scale(-1, 1, x + h / 2, 0);
            path.moveTo(x + h * 0.56f, h * 0.20f);
            path.quadTo(x + h * 1.12f, h * 0.5f, x + h * 0.56f, h * 0.80f);
            path.quadTo(x + h * 0.46f, h * 0.5f, x + h * 0.56f, h * 0.20f);
            c.drawPath(path, p);
            float drop = f == HIGH ? 0 : h * 0.10f;
            int rays = f == LOW || f == HIGH ? 4 : 3;
            for (int i = 0; i < rays; i++) {
                float y = h * (rays == 4 ? 0.23f + i * 0.18f : 0.28f + i * 0.22f);
                if (mir) drop = 0;
                c.drawLine(x + h * 0.38f, y, x + h * 0.02f, y + drop, p);
            }
            if (f == FOG_F || f == FOG_R) {
                path.reset();
                path.moveTo(x + h * 0.20f, h * 0.12f);
                path.quadTo(x + h * 0.32f, h * 0.31f, x + h * 0.20f, h * 0.5f);
                path.quadTo(x + h * 0.08f, h * 0.69f, x + h * 0.20f, h * 0.88f);
                c.drawPath(path, p);
            }
            c.restore();
        }
    }
}
