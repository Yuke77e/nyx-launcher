package dev.noir.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;

/** The Nyx start-up: the road traces itself and the arrow drives along it, a map pin drops at the end and turns into an
 *  eclipsed moon, then the name arrives with a touch of tail lights. A touch skips it. */
final class Intro extends View {
    /** ms: everything has arrived, then the whole mark held, then fading out */
    static final int DRAW = 3420, HOLD = 680, FADE = 300;
    private static final int RED = 0xFFB3121F, WHITE = 0xFFF2F2F2, BLACK = 0xFF000000, ROAD = 70, BACK = 60, GAP = 20;
    // the mark in the icon's 1024 units
    private static final float LEFT = 292, RIGHT = 732, R = 66, TOP = 264, BOTTOM = 818, MOON = 92, SOFT = 5, ARROW = 1.05f,
            MOON_Y = TOP + MOON, MIDDLE_X = 534.5f, BASELINE = 1076, SPACING = 205, CAP = 110;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path(), shape = new Path();
    private final float[] xs = new float[600], ys = new float[600], at = new float[600];   // points of the road, distance from its start
    private int n;
    private float middle;                // where the arrow stops, as a distance
    private long t, last;                // time of the animation, and of the last frame drawn
    /** set by tests to look at one moment; -1: the clock runs */
    long fixed = -1;

    Intro(Context c) {
        super(c);
        float topY = TOP + ROAD / 2f + R, bottomY = BOTTOM - ROAD / 2f - R, ax = LEFT + R, bx = RIGHT - R;
        // the diagonal touches both bends
        double lean = Math.atan2(bottomY - topY, bx - ax) + Math.asin(2 * R / Math.hypot(bx - ax, bottomY - topY));
        float nx = (float) Math.sin(lean), ny = (float) -Math.cos(lean);
        float x1 = ax + R * nx, y1 = topY + R * ny, x2 = bx - R * nx, y2 = bottomY - R * ny;
        double a = Math.atan2(ny, nx);
        line(LEFT, BOTTOM - ROAD / 2f, LEFT, topY);
        turn(ax, topY, -Math.PI, a);
        middle = length() + (float) Math.hypot(x2 - x1, y2 - y1) / 2 - BACK;
        line(x1, y1, x2, y2);
        turn(bx, bottomY, a + Math.PI, 0);
        line(RIGHT, bottomY, RIGHT, MOON_Y);
        arrow.moveTo(0, -88);
        arrow.lineTo(68, 72);
        arrow.lineTo(0, 38);
        arrow.lineTo(-68, 72);
        arrow.close();
        try { text.setTypeface(Typeface.createFromAsset(c.getAssets(), "fonts/Fredoka-600.ttf")); }
        catch (RuntimeException e) { text.setTypeface(Typeface.DEFAULT_BOLD); }
        text.setTextSize(1000);
        Rect b = new Rect();
        text.getTextBounds("N", 0, 1, b);
        text.setTextSize(CAP * 1000f / b.height());
        text.setTextAlign(Paint.Align.CENTER);
    }

    private void add(float x, float y) {
        at[n] = n == 0 ? 0 : at[n - 1] + (float) Math.hypot(x - xs[n - 1], y - ys[n - 1]);
        xs[n] = x; ys[n] = y; n++;
    }

    private float length() { return n == 0 ? 0 : at[n - 1]; }

    private int index(float distance) {
        int i = 0;
        while (i < n - 1 && at[i] < distance) i++;
        return i;
    }

    private void line(float ax, float ay, float bx, float by) {
        int k = (int) (Math.hypot(bx - ax, by - ay) / 6) + 1;
        for (int i = 0; i <= k; i++) add(ax + (bx - ax) * i / k, ay + (by - ay) * i / k);
    }

    private void turn(float cx, float cy, double a0, double a1) {
        int k = (int) (Math.abs(a1 - a0) * R / 6) + 1;
        for (int i = 0; i <= k; i++) {
            double a = a0 + (a1 - a0) * i / k;
            add((float) (cx + R * Math.cos(a)), (float) (cy + R * Math.sin(a)));
        }
    }

    private static float part(long t, int from, int to) { return Math.max(0, Math.min(1, (t - from) / (float) (to - from))); }

    private static float ease(float x) { return x * x * x * (x * (6 * x - 15) + 10); }

    private static int mix(int from, int to, float k) {
        int c = BLACK;
        for (int s = 0; s <= 16; s += 8) c |= Math.round((from >> s & 255) + ((to >> s & 255) - (from >> s & 255)) * k) << s;
        return c;
    }

    @Override protected void onDraw(Canvas c) {
        // counted frame by frame: while the launcher is still loading, one frame can take seconds,
        // and a plain clock would jump from the first picture to the last
        long now = SystemClock.uptimeMillis();
        if (last > 0) t += Math.min(now - last, 50);
        last = now;
        long t = fixed >= 0 ? fixed : this.t;
        float alpha = 1 - ease(part(t, DRAW + HOLD, DRAW + HOLD + FADE));
        if (alpha <= 0) { if (fixed < 0) leave(); return; }
        setAlpha(alpha);
        c.drawColor(BLACK);
        float s = Math.min(getWidth(), getHeight()) * .9f / 900f;
        float middleY = 541 + (673 - 541) * ease(part(t, 2000, 2800));        // the mark makes room for the name
        c.translate(getWidth() / 2f - MIDDLE_X * s, getHeight() / 2f - middleY * s);
        c.scale(s, s);
        road(c, t);
        if (t > 1100) pinAndMoon(c, t);
        if (t > 2550) name(c, t);
        if (fixed < 0) postInvalidateOnAnimation();
    }

    private void road(Canvas c, long t) {
        float drive = ease(part(t, 0, 950)), ahead = ease(part(t, 750, 1300));
        float here = middle * drive, end = middle - 38 * ARROW - GAP - ROAD / 2f + 18;
        float done = end * here / middle;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(ROAD);
        for (int i = 1; i < n && at[i] <= done; i++) {
            float k = .5f + .5f * (float) Math.pow(at[i] / Math.max(1, done), 1.4);
            p.setColor(mix(BLACK, RED, k));
            c.drawLine(xs[i - 1], ys[i - 1], xs[i], ys[i], p);
        }
        // dashed centre line on the part already driven
        int dashes = Math.round((end + 26) / 60);
        float step = (end + 26) / dashes;
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(7);
        p.setColor(0xFF140003);
        for (int j = 0; j < dashes; j++) {
            float a = j * step, b = Math.min(done, j * step + step - 26);
            if (b - a <= 4) continue;
            int from = index(a), to = index(b);
            shape.rewind();
            shape.moveTo(xs[from], ys[from]);
            for (int i = from + 1; i <= to; i++) shape.lineTo(xs[i], ys[i]);
            c.drawPath(shape, p);
        }
        int nose = index(here);
        if (ahead > 0) {
            float from = middle + 88 * ARROW + GAP + ROAD / 2f + 10;
            int i = index(from), to = index(from + (length() - from) * ahead);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(ROAD);
            p.setColor(WHITE);
            for (i = i + 1; i <= to; i++) c.drawLine(xs[i - 1], ys[i - 1], xs[i], ys[i], p);
        }
        int a = Math.max(0, nose - 2), b = Math.min(n - 1, nose + 2);
        c.save();
        c.translate(xs[nose], ys[nose]);
        c.rotate((float) Math.toDegrees(Math.atan2(xs[b] - xs[a], ys[a] - ys[b])));
        c.scale(ARROW, ARROW);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(2 * GAP / ARROW);
        p.setColor(BLACK);
        c.drawPath(arrow, p);
        p.setStyle(Paint.Style.FILL_AND_STROKE);
        p.setStrokeWidth(12 / ARROW);
        p.setColor(RED);
        c.drawPath(arrow, p);
        c.restore();
    }

    /** A pin drops on the end of the road, its point draws back in, then a shadow leaves a crescent. */
    private void pinAndMoon(Canvas c, long t) {
        float f = part(t, 1100, 1350);
        float y = MOON_Y - 170 * (1 - f * f) - 24 * (float) Math.sin(Math.PI * part(t, 1350, 1600));
        float full = ease(part(t, 1650, 2100));
        float point = MOON * (1.72f - .72f * full);                  // from the centre of the head to the tip
        float shadow = 1.85f + (.42f - 1.85f) * ease(part(t, 2100, 2850));
        p.setStyle(Paint.Style.FILL);
        p.setColor(BLACK);
        c.drawRect(RIGHT - 44, 0, RIGHT + 44, MOON_Y + point + 12, p);
        if (full > 0) c.drawCircle(RIGHT, y, MOON + 20 * full, p);
        p.setColor(mix(BLACK, RED, ease(part(t, 1100, 1250))));
        if (shadow * MOON >= (MOON - SOFT) + (.78f * MOON + SOFT)) {
            if (point > MOON + .5f) {
                double b = Math.acos(MOON / point);
                float dx = MOON * (float) Math.sin(b), dy = MOON * (float) Math.cos(b);
                shape.rewind();
                shape.moveTo(RIGHT, y + point);
                shape.lineTo(RIGHT - dx, y + dy);
                shape.lineTo(RIGHT, y);
                shape.lineTo(RIGHT + dx, y + dy);
                shape.close();
                c.drawPath(shape, p);
            }
            c.drawCircle(RIGHT, y, MOON, p);
            float hole = .38f * MOON * (1 - full);
            if (hole > .5f) { p.setColor(BLACK); c.drawCircle(RIGHT, y, hole, p); }
        } else {
            crescent(y, shadow);
            c.drawPath(shape, p);
        }
    }

    /** A disc minus a smaller one pushed `off` radii up and to the right, with round horns; written into `shape`. */
    private void crescent(float y, float off) {
        double a = Math.toRadians(-40);
        float r1 = MOON - SOFT, bite = MOON * .78f, r2 = bite + SOFT, e = MOON * off;
        float u = (e * e + r1 * r1 - r2 * r2) / (2 * e);
        double g = Math.acos(Math.max(-1, Math.min(1, u / r1)));
        float bx = RIGHT + e * (float) Math.cos(a), by = y + e * (float) Math.sin(a);
        float x1 = RIGHT + r1 * (float) Math.cos(a + g), y1 = y + r1 * (float) Math.sin(a + g);
        float x2 = RIGHT + r1 * (float) Math.cos(a - g), y2 = y + r1 * (float) Math.sin(a - g);
        shape.rewind();
        arc(RIGHT, y, MOON, a + g, a + 2 * Math.PI - g, 120);
        arc(x2, y2, SOFT, a - g, a - g + turned(Math.atan2(by - y2, bx - x2) - (a - g)), 12);
        double i0 = Math.atan2(y2 - by, x2 - bx), i1 = Math.atan2(y1 - by, x1 - bx);
        arc(bx, by, bite, i0, i0 - turned(i0 - i1), 120);
        double b1 = Math.atan2(by - y1, bx - x1);
        arc(x1, y1, SOFT, b1, b1 + turned(a + g - b1), 12);
        shape.close();
    }

    private static double turned(double v) { v %= 2 * Math.PI; return v < 0 ? v + 2 * Math.PI : v; }

    private void arc(float cx, float cy, float r, double a0, double a1, int k) {
        for (int i = 0; i <= k; i++) {
            double a = a0 + (a1 - a0) * i / k;
            float x = cx + r * (float) Math.cos(a), y = cy + r * (float) Math.sin(a);
            if (shape.isEmpty()) shape.moveTo(x, y); else shape.lineTo(x, y);
        }
    }

    /** N Y X slide in a little, red with a faint trail, and cool to white. */
    private void name(Canvas c, long t) {
        for (int j = 0; j < 3; j++) {
            float f = part(t, 2550 + j * 130, 3150 + j * 130);
            if (f <= 0) continue;
            String ch = "NYX".substring(j, j + 1);
            float x = MIDDLE_X + (j - 1) * SPACING - 61 * (1 - f) * (1 - f) * (1 - f), show = ease(Math.min(1, f * 2));
            for (int k = 2; k >= 1; k--) {
                float trail = (1 - f) * (1 - f) * k * 28;
                if (trail <= 1.4f) continue;
                text.setColor(RED);
                text.setAlpha(Math.round(255 * (.26f - .09f * k) * show));
                c.drawText(ch, x - trail, BASELINE, text);
            }
            text.setColor(mix(RED, WHITE, ease(part((long) (f * 1000), 200, 900))));
            text.setAlpha(Math.round(255 * show));
            c.drawText(ch, x, BASELINE, text);
        }
    }

    private void leave() {
        post(new Runnable() { @Override public void run() {
            if (getParent() != null) ((ViewGroup) getParent()).removeView(Intro.this);
        } });
    }

    /** Once per start of the app, over everything. */
    static boolean shown;

    static void show(final MainActivity m) {
        if (shown || !m.prefs.getBoolean("intro", true)) return;
        shown = true;
        final Intro v = new Intro(m);
        v.setElevation(Ui.u(30));
        v.setOnClickListener(new OnClickListener() { @Override public void onClick(View x) { v.leave(); } });
        ((ViewGroup) m.findViewById(android.R.id.content)).addView(v, new android.widget.FrameLayout.LayoutParams(-1, -1));
    }
}
