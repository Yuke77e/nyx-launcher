package dev.noir.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;

import java.util.List;

/** The live picture with the drawings over it. */
final class DashPane extends FrameLayout implements TextureView.SurfaceTextureListener {
    private final boolean cover;
    final Over over;
    /** something of it is on the screen */
    volatile boolean seen = true;
    private final Runnable watch = new Runnable() { @Override public void run() {
        boolean now = !MainActivity.unseen(DashPane.this);
        if (now != seen) { seen = now; if (now) Dash.again(); }
        postDelayed(this, 100);
    } };
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); post(watch); }
    @Override protected void onDetachedFromWindow() { removeCallbacks(watch); super.onDetachedFromWindow(); }

    DashPane(Context c, boolean cover) {
        super(c);
        this.cover = cover;
        setBackgroundColor(0xFF000000);
        TextureView t = new TextureView(c);
        t.setSurfaceTextureListener(this);
        addView(t, new LayoutParams(-1, -1));
        over = new Over(c, cover);
        addView(over, new LayoutParams(-1, -1));
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) { Dash.open(this, s, cover); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) { Dash.open(this, s, cover); }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { Dash.close(this); return true; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture s) { }

    static class Over extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final boolean cover;
        /** calibration lines to drag */
        boolean calibrate;

        Over(Context c, boolean cover) { super(c); this.cover = cover; }

        private float x0, y0, w, h;
        private int shown;
        private long drawnAt;

        /** Drawn again when something there has changed, not all the time: what is behind and around has to be put together again with it. */
        private final Runnable look = new Runnable() { @Override public void run() {
            if (!isShown() || now() != shown || android.os.SystemClock.uptimeMillis() - drawnAt > 1000 || calibrate) invalidate();
            else postDelayed(this, Dash.here ? 66 : 500);
        } };

        private static int now() {
            boolean said = android.os.SystemClock.elapsedRealtime() - DashClip.noteAt < 1800;
            int s = (Dash.live() ? 1 : 0) | (Dash.frozen() ? 2 : 0) | (Dash.rear ? 4 : 0) | (Dash.lensFailed ? 8 : 0) | (Dash.reversing ? 16 : 0) | (Dash.warning() ? 32 : 0) | (said ? 64 : 0) | (DashClip.recording() ? 128 : 0);
            return ((s * 31 + Dash.alert) * 31 + Dash.recording) * 31 + (Dash.rear && Dash.reversing ? Radar.print(android.os.SystemClock.elapsedRealtime()) * 31 : 0) + (Dash.live() && Dash.lensSays.isEmpty() ? Dash.rear ? 0 : Dash.looks : Dash.status().hashCode());
        }

        float px(float x) { return x0 + x * w; }
        float py(float y) { return y0 + y * h; }
        float fx(float x) { return (x - x0) / w; }
        float fy(float y) { return (y - y0) / h; }

        private void place() {
            float[] k = DashGl.fit(getWidth(), getHeight(), 1, Dash.aspect, cover);
            w = getWidth() * k[0]; h = getHeight() * k[1];
            x0 = (getWidth() - w) / 2; y0 = (getHeight() - h) / 2;
        }

        @Override protected void onDraw(Canvas c) {
            drawnAt = android.os.SystemClock.uptimeMillis();
            shown = now();
            removeCallbacks(look);
            if (isShown()) postDelayed(look, Dash.here ? 66 : 500);
            place();
            float u = Math.min(getWidth() / 1280f, getHeight() / 720f) * 1.0f, big = Math.max(u, .45f * Ui.scale);
            if (!Dash.live() && Dash.frozen()) {
                // the last picture for a moment, plainly not live, and no marks on it
                c.drawColor(0x99000000);
                text(c, Dash.status(), getWidth() / 2f, getHeight() / 2f, 30 * big, 0xFFF2F2F2);
                return;
            }
            if (!Dash.live() || !Dash.lensSays.isEmpty()) {
                c.drawColor(0xFF000000);
                text(c, Dash.status(), getWidth() / 2f, getHeight() / 2f, 30 * big, 0xFFBBBBBB);
                return;
            }
            if (Dash.rear && Dash.lensFailed) { c.drawColor(0xFF000000); text(c, Dash.status(), getWidth() / 2f, getHeight() / 2f, 30 * big, 0xFFF2F2F2); return; }
            if (Dash.rear) {
                if (Dash.reversing || calibrate) guides(c, big);
                if (Dash.reversing && !calibrate && Dash.flag("dashRadar", true)) sensors(c, big);
                if (!calibrate) text(c, "ARRIÈRE", getWidth() / 2f, 44 * big, 22 * big, 0xFFF2F2F2);
            } else {
                road(c, big);
                if (Dash.warning()) banner(c, big);
            }
            boolean said = android.os.SystemClock.elapsedRealtime() - DashClip.noteAt < 1800;
            if (!calibrate && (said || DashClip.recording())) {
                if (DashClip.recording()) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(0xFFFF2D2D);
                    c.drawCircle(getWidth() - 34 * big, 34 * big, 11 * big, p);
                }
                if (said) text(c, DashClip.note, getWidth() - 160 * big, 42 * big, 22 * big, 0xFFF2F2F2);
            }
            if (Dash.recording == 0) text(c, "Enregistrement arrêté", getWidth() / 2f, getHeight() - 24 * big, 22 * big, 0xFFFF4D4D);
            if (calibrate && !Dash.rear) lines(c, big);
        }

        private void text(Canvas c, String s, float x, float y, float size, int colour) {
            p.setTypeface(Ui.semibold);
            p.setTextSize(size);
            p.setTextAlign(Paint.Align.CENTER);
            p.setStyle(Paint.Style.FILL);
            p.setColor(colour);
            p.setShadowLayer(size * .25f, 0, 0, 0xFF000000);
            c.drawText(s, x, y, p);
            p.clearShadowLayer();
        }

        private void road(Canvas c, float u) {
            DashAdas a = Dash.seen;
            if (a == null) return;
            DashAdas.Setup s = Dash.setup();
            s.horizon = a.horizon(s);                  // where the paint really is
            if (Dash.flag("dashLines", true)) {
                float v = a.lane.vanish == 0 ? s.vanish : a.lane.vanish;
                line(c, a.lane.left, a.lane.curve, v, s, u, Dash.warning() && Dash.alert == DashAdas.LANE_LEFT);
                line(c, a.lane.right, a.lane.curve, v, s, u, Dash.warning() && Dash.alert == DashAdas.LANE_RIGHT);
            }
            int mode = Dash.prefs.getInt("dashBoxes", 1);
            List<DashBox> l = a.boxes;
            DashBox lead = a.lead;
            for (DashBox b : l) {
                boolean strong = b == lead || b.danger;
                if (mode == 0 || mode == 1 && !strong && b.vehicle()) continue;
                corners(c, b, u, b.danger ? 0xFFFF2D2D : strong ? 0xFFF2F2F2 : 0x99F2F2F2);
                if (b.dist > 0 && b.dist < 150 && strong) text(c, Math.round(b.dist) + " m", px((b.x0 + b.x1) / 2), py(b.y0) - 10 * u, 24 * u, b.danger ? 0xFFFF4D4D : 0xFFF2F2F2);
            }
        }

        private void line(Canvas c, float m, float curve, float v, DashAdas.Setup s, float u, boolean hot) {
            if (Float.isNaN(m)) return;
            float down = (1 - s.horizon) * Dash.aspect;                    // in picture widths
            float xb = s.vanish + m * down / s.height;
            float top = .16f, bot = Math.max(top, (s.bonnet - s.horizon) / (1 - s.horizon));
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth((hot ? 12 : 6) * u);
            p.setColor(hot ? 0xFFFF2D2D : 0xAAF2F2F2);
            float f = DashAdas.focal(s), px = 0, py = 0;
            path.reset();
            for (int i = 0; i <= 12; i++) {
                float t = bot + (top - bot) * i / 12, z = s.height * f / (down * t);        // metres ahead on this row
                px = px(v + (xb - v) * t + curve * f * z / 2);
                py = py(s.horizon + (1 - s.horizon) * t);
                if (i == 0) path.moveTo(px, py); else path.lineTo(px, py);
            }
            c.drawPath(path, p);
        }

        private void corners(Canvas c, DashBox b, float u, int colour) {
            float l = px(b.x0), t = py(b.y0), r = px(b.x1), d = py(b.y1), k = Math.min(r - l, d - t) * .25f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(4 * u);
            p.setColor(colour);
            path.reset();
            path.moveTo(l, t + k); path.lineTo(l, t); path.lineTo(l + k, t);
            path.moveTo(r - k, t); path.lineTo(r, t); path.lineTo(r, t + k);
            path.moveTo(r, d - k); path.lineTo(r, d); path.lineTo(r - k, d);
            path.moveTo(l + k, d); path.lineTo(l, d); path.lineTo(l, d - k);
            c.drawPath(path, p);
        }

        void banner(Canvas c, float u) {
            boolean hard = Dash.alert == DashAdas.CRASH || Dash.alert == DashAdas.PERSON;
            String s = Dash.words(Dash.alert);
            float size = (hard ? 76 : 48) * u;
            p.setTypeface(Ui.semibold);
            p.setTextSize(size);
            float half = p.measureText(s) / 2 + size * .6f, y = 24 * u;
            p.setStyle(Paint.Style.FILL);
            p.setColor(hard ? 0xFFD0121F : 0xE6101010);
            c.drawRoundRect(new RectF(getWidth() / 2f - half, y, getWidth() / 2f + half, y + size * 1.5f), size * .4f, size * .4f, p);
            text(c, s, getWidth() / 2f, y + size * 1.1f, size, 0xFFFFFFFF);
        }

        private static final int[] ZONES = {0xFFFF2D2D, 0xFFFFB020, 0xFF3DDC84};

        /** Lines of the car's width and distances on flat ground, as set by the driver: nothing here is measured live. */
        private void guides(Canvas c, float u) {
            DashMarks g = new DashMarks(Dash.prefs);
            boolean marks = Dash.flag("dashMarks", true), mirrored = Dash.flag("dashMirror", true);
            float turn = calibrate || !Dash.flag("dashBend", true) ? 0 : Esp.steer(), strength = Dash.prefs.getInt("dashBendBy", 100) / 100f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.BUTT);
            if (Dash.flag("dashGuides", true)) {
                p.setStrokeWidth(7 * u);
                // without marks the colours only share the lines out
                float[] cut = marks ? new float[]{g.bottom, clip(g, g.y[0]), clip(g, g.y[1]), g.top}
                        : new float[]{g.bottom, g.bottom + (g.top - g.bottom) * .28f, g.bottom + (g.top - g.bottom) * .58f, g.top};
                for (int i = 0; i < 3; i++) {
                    if (cut[i] <= cut[i + 1]) continue;
                    p.setColor(ZONES[i]);
                    for (int s = -1; s < 2; s += 2) {
                        path.reset();
                        int n = turn == 0 ? 1 : 10;
                        for (int k = 0; k <= n; k++) {
                            float at = cut[i] + (cut[i + 1] - cut[i]) * k / n, x = px(g.mid + s * g.half(at) + g.bend(at, turn, mirrored, strength));
                            if (Float.isNaN(x)) break;
                            if (k == 0) path.moveTo(x, py(at)); else path.lineTo(x, py(at));
                        }
                        c.drawPath(path, p);
                        float e = px(g.mid + s * g.half(cut[i + 1]) + g.bend(cut[i + 1], turn, mirrored, strength));
                        if (!marks && !Float.isNaN(e)) c.drawLine(e, py(cut[i + 1]), e - s * 60 * u, py(cut[i + 1]), p);
                    }
                }
            }
            if (marks) for (int i = 0; i < 3; i++) {
                float a = g.half(g.y[i]), y = py(g.y[i]), off = g.bend(g.y[i], turn, mirrored, strength), l = calibrate ? x0 : px(g.mid - a + off), r = calibrate ? x0 + w : px(g.mid + a + off);
                if (Float.isNaN(off)) continue;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(9 * u);
                p.setColor(0x80000000);
                c.drawLine(l, y, r, y, p);
                p.setStrokeWidth(5 * u);
                p.setColor(ZONES[i]);
                c.drawLine(l, y, r, y, p);
                String s = DashMarks.metres(g.d[i]);
                if (calibrate) text(c, s, px(DashMarks.GRIP) - 80 * u, y - 12 * u, 30 * u, 0xFFFFFFFF);
                else text(c, s, r + 52 * u, y + 10 * u, 30 * u, 0xFFFFFFFF);
            }
            if (calibrate) for (int k = 0; k < 6; k++) for (int s = 0; s < 2; s++) {
                if (k < 3 ? !marks : !Dash.flag("dashGuides", true)) continue;
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFF000000);
                c.drawCircle(px(g.gripX(k, s == 1)), py(g.gripY(k)), 19 * u, p);
                p.setColor(k < 3 ? ZONES[k] : 0xFFF2F2F2);
                c.drawCircle(px(g.gripX(k, s == 1)), py(g.gripY(k)), 15 * u, p);
            }
        }

        /** The four rear parking sensors, measured: one block each under the lines, on the side where it is in the picture. */
        private void sensors(Canvas c, float u) {
            long now = android.os.SystemClock.elapsedRealtime();
            if (!Radar.fresh(now)) return;
            boolean mirror = Dash.flag("dashMirror", true);
            int near = Radar.closest(1, now);
            float wide = 168 * u, gap = 8 * u, tall = 50 * u, y = getHeight() - (Dash.recording == 0 ? 112 : 70) * u, x = getWidth() / 2f - 2 * wide - 1.5f * gap;
            for (int i = 0; i < 4; i++) {
                int k = mirror ? 4 + i : 7 - i, d = Radar.cm(k, now);
                RectF r = new RectF(x + i * (wide + gap), y, x + i * (wide + gap) + wide, y + tall);
                p.setStyle(Paint.Style.FILL);
                p.setColor(d < 0 ? 0x8C101010 : ZONES[Radar.level(d)]);
                c.drawRoundRect(r, 12 * u, 12 * u, p);
                if (d < 0) { p.setColor(0x80F2F2F2); c.drawRect(r.centerX() - 12 * u, r.centerY() - 1.5f * u, r.centerX() + 12 * u, r.centerY() + 1.5f * u, p); continue; }
                p.setTypeface(Ui.semibold);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTextSize((k == near ? 38 : 30) * u);
                p.setColor(Radar.level(d) == 0 ? 0xFFFFFFFF : 0xFF101010);
                c.drawText(Radar.metres(d), r.centerX(), r.centerY() + (k == near ? 13 : 10) * u, p);
            }
        }

        private static float clip(DashMarks g, float y) { return Math.max(g.top, Math.min(g.bottom, y)); }

        /** our car laid on the road ahead: its two sides, and marks at 5, 10 and 20 m from the bumper */
        private void shape(Canvas c, float u) {
            DashAdas.Setup s = Dash.setup();
            float f = DashAdas.focal(s), from = Math.max(.3f, s.height * f / Math.max(.01f, (s.bonnet - s.horizon) * Dash.aspect) - s.nose);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(6 * u);
            p.setColor(0xFF3DDC84);
            for (int side = -1; side <= 1; side += 2) {
                float m = side * s.width / 2 - s.offset, near = s.height * f / (from + s.nose), far = s.height * f / (30 + s.nose);
                c.drawLine(px(s.vanish + m * near / s.height), py(s.horizon + near / Dash.aspect), px(s.vanish + m * far / s.height), py(s.horizon + far / Dash.aspect), p);
            }
            for (int d : new int[]{5, 10, 20}) {
                if (d <= from) continue;
                float down = s.height * f / (d + s.nose), y = py(s.horizon + down / Dash.aspect);
                float l = px(s.vanish + (-s.width / 2 - s.offset) * down / s.height), r = px(s.vanish + (s.width / 2 - s.offset) * down / s.height);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(3 * u);
                p.setColor(0xFF3DDC84);
                c.drawLine(l, y, r, y, p);
                text(c, d + " m", r + 44 * u, y + 7 * u, 22 * u, 0xFF3DDC84);
            }
        }

        private void lines(Canvas c, float u) {
            shape(c, u);
            float hz = Dash.prefs.getFloat("dashHorizon", .5f), v = Dash.prefs.getFloat("dashVanish", .5f), b = Dash.prefs.getFloat("dashBonnet", .70f);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3 * u);
            p.setColor(0xFFFFB020);
            c.drawLine(0, py(hz), getWidth(), py(hz), p);
            c.drawLine(px(v), py(hz) - 90 * u, px(v), py(hz) + 90 * u, p);
            p.setColor(0xFF4C8DDB);
            c.drawLine(0, py(b), getWidth(), py(b), p);
            text(c, "Horizon", 90 * u, py(hz) - 12 * u, 22 * u, 0xFFFFB020);
            text(c, "Capot", 90 * u, py(b) - 12 * u, 22 * u, 0xFF4C8DDB);
        }
    }
}
