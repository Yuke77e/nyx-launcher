package dev.noir.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * The volume bar, drawn as the theme is. The unit's own popup is above everything and cannot be switched off: a copy that
 * draws nothing is mounted over it (assets/popups/nyx.sh, run once as root). It still opens with the knob, right over this bar,
 * and takes the touches: that is why this one has its size, its place and its time.
 */
final class OverVolume {
    private OverVolume() { }

    static final int TOP = 32;
    /** set by noir-theme.sh once the unit's bar is the one that draws nothing */
    static final String CLEAR = "debug.nyx.volume";
    /** the unit's bar, in dp: size, distance from the top (pixels), ends of its line */
    private static final float WIDE = 636, HIGH = 80, FROM = 110, TO = 506, ICON = 50, FIGURE = 572;
    private static final int DOWN = 10, STAYS = 3000;
    static final int THEME = 0, SIMPLE = 1;

    static SharedPreferences prefs;
    private static Context app;
    private static Bar bar;
    private static final Runnable drop = new Runnable() { @Override public void run() { close(); } };

    static boolean ready() { return "1".equals(Backcar.get(CLEAR)); }

    // ---- hearing of it

    /** last level of the music (-1: not known yet), and last one heard of something else (calls, radio) */
    private static int music = -1, other = -1;
    private static boolean muted;

    private static final BroadcastReceiver heard = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if ("com.qf.action.MUTE_EQ".equals(i.getAction())) { mute(i.getBooleanExtra("extra_mute_status", false)); return; }
            if ("com.qf.action.BACKCAR_START".equals(i.getAction())) { close(); return; }
            level(i.getIntExtra("EXTRA_VOLUME_VALUE", -1));
        }
    };

    static synchronized void start(Context c) {
        if (app != null) return;
        app = c.getApplicationContext();
        prefs = app.getSharedPreferences("noir", Context.MODE_PRIVATE);
        IntentFilter f = new IntentFilter("com.qf.action.VOLUME_CHANGED");
        f.addAction("com.qf.action.MUTE_EQ");
        f.addAction("com.qf.action.BACKCAR_START");
        try { app.registerReceiver(heard, f); } catch (RuntimeException ignored) { }
    }

    private static int now() { try { return Integer.parseInt(Backcar.get(StartVolume.NOW).trim()); } catch (RuntimeException e) { return -1; } }

    /** The unit says a level: the music's, or that of what plays instead. It says so too when only the source changes, which shows nothing. */
    static void level(int v) {
        if (v < 0 || v > TOP) return;
        if (v == now()) { look(v); return; }
        boolean turned = other >= 0 && v != other && (Math.abs(v - other) <= 2 || bar != null);
        other = v;
        if (turned) { muted = false; show(v); }
    }

    /** The level of the music, looked at many times a second (Backcar): any change is someone's. */
    static void look() {
        final int v = now();
        if (v < 0 || v == music) return;
        Over.ui.post(new Runnable() { @Override public void run() { look(v); } });
    }

    private static void look(int v) {
        if (v == music) return;
        boolean first = music < 0;
        music = v;
        other = v;
        if (first) return;
        muted = false;
        show(v);
    }

    private static void mute(boolean on) {
        if (on == muted) return;
        muted = on;
        show(on ? 0 : Math.max(0, other));
    }

    // ---- showing it

    private static void show(int v) {
        if (app == null || prefs == null || !ready() || !Over.allowed(app)) return;
        // the unit keeps its own hidden behind the reversing camera
        if ("true".equals(Backcar.get(Backcar.PROP)) && !"false".equals(Backcar.get("persist.sys.backcar_mute"))) return;
        open(app, v, STAYS);
    }

    static void open(Context c, int v, int time) {
        Ui.init(c);
        if (bar == null) {
            Bar b = new Bar(c.getApplicationContext(), look(prefs), v);
            // no LAYOUT_IN_SCREEN: placed under the status bar when there is one, as the unit's is
            if (!Over.put(b, Over.at(b.w, b.h, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 0, WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE))) return;
            bar = b;
            b.arrive();
        } else bar.set(v);
        Over.ui.removeCallbacks(drop);
        Over.ui.postDelayed(drop, time);
    }

    static boolean visible() { return bar != null; }

    static void close() {
        Over.ui.removeCallbacks(drop);
        final Bar b = bar;
        bar = null;
        if (b == null) return;
        if (!Motion.on()) { Over.take(b); return; }
        b.animate().alpha(0).translationY(-b.h * 0.12f).setDuration(200).setInterpolator(Motion.EASE).withEndAction(new Runnable() { @Override public void run() { Over.take(b); } }).start();
    }

    static int look(SharedPreferences p) { return p == null ? THEME : p.getInt("volumeLook", THEME); }

    // ---- the bar

    static final class Bar extends View {
        final int w, h;
        private final float k, l, r, y, left;
        private final int look, colour, side, over;
        private final Theme t = Ui.theme;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), q = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF box = new RectF();
        private final Over.Ground ground;
        float at, to, speed;
        private long last;
        private final long born = SystemClock.uptimeMillis();
        private Pane knob;

        Bar(Context c, int look, int v) {
            super(c);
            this.look = look;
            k = c.getResources().getDisplayMetrics().density;
            side = Over.reach();
            over = Math.max(0, side - DOWN);                   // the shadow may go above the top of the screen
            w = Math.round(WIDE * k) + 2 * side;
            h = Math.round(HIGH * k) + 2 * side - over;
            left = side;
            l = left + FROM * k;
            r = left + TO * k;
            y = side - over + HIGH * k / 2;
            at = to = v;
            colour = t.tone.none || !t.tone.grey ? Ui.ACCENT : Ui.TEXT;
            float round = Math.min(HIGH * k / 2, Ui.u(t.pillRadius()));
            ground = new Over.Ground(round);
            ground.setBounds(0, -over, w, h);
            if (t.metal && look == THEME) {
                knob = new Metal(Ui.isLight ? 0xFFFFFFFF : 0xFF5A636B, Ui.isLight ? 0xFFB9C1C8 : 0xFF1D2125, true, Ui.isLight, 24 * k).toned(t.tone, Ui.isLight);
                int s = Math.round(24 * k);
                knob.setBounds(-s, -s, s, s);
            }
        }

        void set(int v) { to = v; last = SystemClock.uptimeMillis(); invalidate(); }

        void arrive() {
            if (!Motion.on()) return;
            setAlpha(0);
            setTranslationY(-h * 0.30f);
            animate().alpha(1).translationY(0).setDuration(Motion.time(260)).setInterpolator(Motion.move()).start();
        }

        private float x(float v) { return l + (r - l) * v / TOP; }
        private static int faded(int c, float a) { return c & 0xFFFFFF | Math.max(0, Math.min(255, Math.round((c >>> 24) * a))) << 24; }

        /** Follows the knob: quickly, and with some spring where the theme has it. */
        private boolean move(long now) {
            if (at == to && speed == 0) return false;
            float dt = Math.min(0.05f, last == 0 ? 0.016f : (now - last) / 1000f);
            last = now;
            boolean springs = Motion.style == Motion.SPRINGY || Motion.style == Motion.PLAYFUL;
            float force = 900, damp = springs ? 34 : 60;
            for (int i = 0; i < 4; i++) { speed += ((to - at) * force - speed * damp) * dt / 4; at += speed * dt / 4; }
            if (Math.abs(to - at) < 0.01f && Math.abs(speed) < 0.1f) { at = to; speed = 0; }
            return true;
        }

        @Override protected void onDraw(Canvas c) {
            long now = SystemClock.uptimeMillis();
            if (!Motion.on()) { at = to; speed = 0; }
            boolean moves = move(now);
            draw(c, (now - born) / 1000f);
            if (moves || Motion.ambient() && look == THEME && (t.lens || t == Theme.AURORE || t == Theme.SILLAGE || t == Theme.COCON || t == Theme.FLUO)) postInvalidateOnAnimation();
        }

        private void draw(Canvas c, float time) {
            ground.draw(c);
            float v = Math.max(0, Math.min(TOP, at)), x = x(v);
            p.setStyle(Paint.Style.FILL);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setShader(null);
            String id = look == SIMPLE ? "nyx" : t.id;
            switch (id) {
                case "aurore": silk(c, v, x, time); break;
                case "verre": glass(c, v, x, time); break;
                case "trame": dots(c, v); break;
                case "galet": pebble(c, v, x); break;
                case "carbone": ruler(c, v, x); break;
                case "metal": steel(c, v, x); break;
                case "papier": paper(c, v, x); break;
                case "mercure": mercury(c, v, x, time); break;
                case "sillage": trails(c, v, x, time); break;
                case "lagon": glass(c, v, x, time); break;
                case "zinc": plain(c, x); break;
                case "apex": lamps(c, v); break;
                case "sellerie": brass(c, x); break;
                case "cocon": garland(c, v, time); break;
                case "ciel": glass(c, v, x, time); break;
                case "heritage": dial(c, x); break;
                case "atelier": speaker(c, left + ICON * k, y, 15 * k, Ui.TEXT, true, at); Waveform.measure(c, p, l, y - 20 * k, r - l, 40 * k, 5 * k, v / TOP, colour); break;
                case "digital": columns(c, v); break;
                case "autoroute": speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, false, at); Waveform.lane(c, p, l, y - 18 * k, r - l, 36 * k, 5.6f * k, v / TOP, colour); break;
                case "tokyo": neon(c, x); break;
                case "rallye": speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, false, at); Waveform.stage(c, p, l, y - 24 * k, r - l, 48 * k, 5 * k, v / TOP, 4, colour); break;
                case "projection": speaker(c, left + ICON * k, y, 15 * k, Ui.TEXT, true, at); Waveform.tape(c, p, l, y - 20 * k, r - l, 40 * k, 5.4f * k, v / TOP, colour); break;
                case "endurance": speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, false, at); Waveform.beams(c, p, l, y - 22 * k, r - l, 44 * k, 5.2f * k, v / TOP, colour); break;
                case "stand": speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, true, at); Waveform.sectors(c, p, l, y - 20 * k, r - l, 40 * k, 6f * k, v / TOP, 5, colour); break;
                case "dtm": speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, false, at); Waveform.stripes(c, p, l, y - 20 * k, r - l, 40 * k, 7f * k, v / TOP, colour); break;
                case "arcade": speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, false, at); Waveform.pixels(c, p, l, y - 26 * k, r - l, 52 * k, 5.4f * k, v / TOP, colour); break;
                case "turbo": speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, false, at); Waveform.pressure(c, p, l, y - 24 * k, r - l, 48 * k, 5.6f * k, v / TOP, colour); break;
                case "fluo": speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, true, at); Waveform.equalizer(c, p, l, y - 24 * k, r - l, 48 * k, 5f * k, v / TOP, 9, colour, at > 0.5f && Motion.ambient() ? time + 1 : 0); break;
                case "banc": speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, true, at); Waveform.curve(c, p, l, y - 27 * k, r - l, 54 * k, 5f * k, v / TOP, colour); break;
                case "electrique": speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, true, at); Waveform.pulse(c, p, l, y - 24 * k, r - l, 48 * k, 5f * k, v / TOP, colour); break;
                case "showroom": speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, true, at); Waveform.sheen(c, p, l, y - 24 * k, r - l, 48 * k, 6.0f * k, v / TOP, colour); break;
                case "hexagone": speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, false, at); Waveform.cells(c, p, l, y - 24 * k, r - l, 48 * k, 6.4f * k, v / TOP, colour); break;
                case "orbite": speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, true, at); Waveform.orbit(c, p, l, y - 24 * k, r - l, 48 * k, 5.4f * k, v / TOP, colour); break;
                case "console": speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, false, at); Waveform.slot(c, p, l, y - 24 * k, r - l, 48 * k, 6.2f * k, v / TOP, colour); break;
                case "hifi": speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, false, at); Waveform.blades(c, p, l, y - 24 * k, r - l, 48 * k, 5.2f * k, v / TOP, colour); break;
                case "studio": speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, false, at); Waveform.keys(c, p, l, y - 24 * k, r - l, 48 * k, 6.4f * k, v / TOP, 0); break;
                case "montre": speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, true, at); Waveform.batons(c, p, l, y - 24 * k, r - l, 48 * k, 5.4f * k, v / TOP, colour); break;
                case "cockpit": speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, false, at); Waveform.revs(c, p, l, y - 24 * k, r - l, 48 * k, 5.8f * k, v / TOP, colour); break;
                default: line(c, x);
            }
            figure(c, v);
        }

        /** The level in figures. */
        private void figure(Canvas c, float v) {
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setTypeface(t.dots ? Ui.thin : t == Theme.GALET || t.lens ? Ui.medium : Ui.light);
            p.setTextSize((t.dots ? 40 : 34) * k * (t.figures == null ? 1 : t.figure()));
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(Math.round(v) == 0 ? Ui.TEXT_2 : Ui.TEXT);
            if (t.dots) { p.setStrokeWidth(k); p.setStyle(Paint.Style.FILL_AND_STROKE); }
            c.drawText(String.valueOf(Math.round(v)), left + FIGURE * k, y - (p.ascent() + p.descent()) / 2, p);
            p.setStyle(Paint.Style.FILL);
        }

        /** The loudspeaker: as many waves as it is loud, crossed out at zero. */
        private void speaker(Canvas c, float cx, float cy, float s, int colour, boolean lines, float v) {
            boolean sharp = t.roundness() == 0;
            p.setShader(null);
            p.setColor(colour);
            p.setStrokeWidth((lines ? 2 : 2.8f) * k * Math.max(0.8f, Math.min(1.5f, t.stroke)));
            p.setStrokeCap(sharp ? Paint.Cap.BUTT : Paint.Cap.ROUND);
            p.setStrokeJoin(sharp ? Paint.Join.MITER : Paint.Join.ROUND);
            p.setStyle(lines ? Paint.Style.STROKE : Paint.Style.FILL_AND_STROKE);
            float bx = cx - s * 0.95f;
            path.reset();
            path.moveTo(bx, cy - s * 0.32f);
            path.lineTo(bx + s * 0.42f, cy - s * 0.32f);
            path.lineTo(bx + s * 0.95f, cy - s * 0.80f);
            path.lineTo(bx + s * 0.95f, cy + s * 0.80f);
            path.lineTo(bx + s * 0.42f, cy + s * 0.32f);
            path.lineTo(bx, cy + s * 0.32f);
            path.close();
            c.drawPath(path, p);
            p.setStyle(Paint.Style.STROKE);
            float ox = cx + s * 0.12f;
            if (v < 0.5f) {
                float d = s * 0.30f, mx = cx + s * 0.68f;
                p.setColor(this.colour);
                c.drawLine(mx - d, cy - d, mx + d, cy + d, p);
                c.drawLine(mx + d, cy - d, mx - d, cy + d, p);
            } else for (int i = 0; i < 3; i++) {
                float a = Math.max(0.16f, Math.min(1, v / TOP * 3 - i + (i == 0 ? 0.6f : 0.3f))), rr = s * (0.38f + 0.34f * i);
                p.setColor(faded(colour, a));
                box.set(ox - rr, cy - rr, ox + rr, cy + rr);
                c.drawArc(box, -42, 84, false, p);
            }
            p.setStyle(Paint.Style.FILL);
        }

        /** Nyx: a fine line, what is played in the accent, a white mark. */
        private void line(Canvas c, float x) {
            speaker(c, left + ICON * k, y, 17 * k, Ui.TEXT, true, at);
            float f = Math.max(0.7f, Math.min(1.8f, t.stroke));
            p.setColor(Ui.TEXT_3);
            c.drawRect(l, y - 0.8f * k * f, r, y + 0.8f * k * f, p);
            p.setColor(colour);
            c.drawRect(l, y - 1.6f * k * f, x, y + 1.6f * k * f, p);
            p.setColor(Ui.TEXT);
            box.set(x - 1.6f * k, y - 15 * k, x + 1.6f * k, y + 15 * k);
            c.drawRoundRect(box, 1.6f * k, 1.6f * k, p);
        }

        /** Aurore: a ribbon of light swelling with the sound behind a line that glows. */
        private void silk(Canvas c, float v, float x, float time) {
            int second = t.tone.grey ? Ui.TEXT_2 : Ui.SECOND;
            c.save();
            path.reset();
            float round = Math.min(HIGH * k / 2, Ui.u(t.pillRadius()));
            box.set(left, y - HIGH * k / 2, left + WIDE * k, y + HIGH * k / 2);
            path.addRoundRect(box, round, round, Path.Direction.CW);
            c.clipPath(path);
            float high = (3 + 24 * v / TOP) * k;
            for (int j = 0; j < 3; j++) {
                path.reset();
                for (int i = 0; i <= 48; i++) {
                    float f = i / 48f, xx = l - 30 * k + (x + 40 * k - l) * f, ends = (float) Math.sin(Math.PI * f);
                    float yy = y + high * ends * (float) Math.sin(f * (5 + j * 1.7f) + time * (1.1f + j * 0.45f) + j * 2.1f);
                    if (i == 0) path.moveTo(xx, yy); else path.lineTo(xx, yy);
                }
                for (int i = 48; i >= 0; i--) {
                    float f = i / 48f, xx = l - 30 * k + (x + 40 * k - l) * f, ends = (float) Math.sin(Math.PI * f);
                    path.lineTo(xx, y + high * ends * 0.72f * (float) Math.sin(f * (4.2f + j * 1.7f) + time * (0.9f + j * 0.4f) + j * 2.1f + 1.4f));
                }
                path.close();
                q.setShader(new LinearGradient(l, 0, Math.max(l + 1, x), 0, faded(colour, 0.05f), faded(j == 1 ? second : colour, Ui.isLight ? 0.30f : 0.38f), Shader.TileMode.CLAMP));
                c.drawPath(path, q);
            }
            q.setShader(new RadialGradient(x, y, 46 * k, faded(second, Ui.isLight ? 0.45f : 0.62f), faded(second, 0), Shader.TileMode.CLAMP));
            c.drawCircle(x, y, 46 * k, q);
            c.restore();
            speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, false, at);
            p.setColor(Ui.isLight ? 0x24101020 : 0x2EFFFFFF);
            box.set(l, y - 3.5f * k, r, y + 3.5f * k);
            c.drawRoundRect(box, 4 * k, 4 * k, p);
            q.setShader(new LinearGradient(l, 0, Math.max(l + 1, x), 0, colour, second, Shader.TileMode.CLAMP));
            box.set(l, y - 3.5f * k, Math.max(l + 7 * k, x), y + 3.5f * k);
            c.drawRoundRect(box, 4 * k, 4 * k, q);
            q.setShader(null);
            p.setColor(0xFFFFFFFF);
            c.drawCircle(x, y, 11 * k, p);
            if (Ui.isLight) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(k); p.setColor(0x2E101020); c.drawCircle(x, y, 11 * k, p); p.setStyle(Paint.Style.FILL); }
        }

        /** Verre: a tube of glass filling up. */
        private void glass(Canvas c, float v, float x, float time) {
            speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, false, at);
            boolean light = Ui.isLight;
            float hh = 21 * k, a = l - 12 * k, b = r + 12 * k, rr = Math.min(hh, Ui.u(t.pillRadius()));
            box.set(a, y - hh, b, y + hh);
            q.setShader(new LinearGradient(0, y - hh, 0, y + hh, light ? 0x2E0A1A26 : 0x59000000, light ? 0x0F0A1A26 : 0x1FFFFFFF, Shader.TileMode.CLAMP));
            c.drawRoundRect(box, rr, rr, q);
            c.save();
            path.reset();
            path.addRoundRect(box, rr, rr, Path.Direction.CW);
            c.clipPath(path);
            float end = a + (b - a) * v / TOP, sway = Motion.on() ? Math.max(-9 * k, Math.min(9 * k, speed * 0.35f * k)) + (Motion.ambient() ? 1.6f * k * (float) Math.sin(time * 2.4f) : 0) : 0;
            if (v > 0.05f) {
                path.reset();
                path.moveTo(a, y - hh);
                path.lineTo(end + sway, y - hh);
                path.cubicTo(end + 5 * k + sway * 0.4f, y - hh * 0.4f, end + 5 * k - sway * 0.4f, y + hh * 0.4f, end - sway, y + hh);
                path.lineTo(a, y + hh);
                path.close();
                q.setShader(new LinearGradient(a, y - hh, a + (b - a) * 0.12f, y + hh, Landscape.mix(colour, 0xFFFFFFFF, light ? 0.18f : 0.34f), Landscape.mix(colour, light ? 0xFFFFFFFF : 0xFF000000, light ? 0.02f : 0.12f), Shader.TileMode.CLAMP));
                c.drawPath(path, q);
                // deeper towards its end, and the light it lets through
                q.setShader(new LinearGradient(a, 0, Math.max(a + 1, end), 0, faded(t.tone.grey ? Ui.TEXT_2 : t == Theme.LAGON ? Landscape.mix(colour, light ? 0xFFFFFFFF : 0xFF0A5A78, 0.6f) : Ui.SECOND, light ? 0.55f : 0.70f), faded(colour, 0), Shader.TileMode.CLAMP));
                c.drawPath(path, q);
            }
            q.setShader(new LinearGradient(0, y - hh, 0, y, light ? 0x99FFFFFF : 0x70FFFFFF, 0x0AFFFFFF, Shader.TileMode.CLAMP));
            box.set(a + 5 * k, y - hh + 3 * k, b - 5 * k, y - 2 * k);
            c.drawRoundRect(box, Math.min(rr, hh * 0.45f), Math.min(rr, hh * 0.45f), q);
            c.restore();
            box.set(a, y - hh, b, y + hh);
            q.setShader(new LinearGradient(0, y - hh, 0, y + hh, light ? 0x330A1A26 : 0x26FFFFFF, light ? 0xFFFFFFFF : 0xB3FFFFFF, Shader.TileMode.CLAMP));
            q.setStyle(Paint.Style.STROKE);
            q.setStrokeWidth(1.4f * k);
            c.drawRoundRect(box, rr, rr, q);
            q.setStyle(Paint.Style.FILL);
            q.setShader(null);
        }

        private static final int[] FILM = { 0xFF7E90FF, 0xFFC98CFF, 0xFFFF9EB8, 0xFFFFCF9A, 0xFF97EBD6 };

        /** Mercure: a thread of quicksilver in its groove, a drop at its end that stretches as it runs. */
        private void mercury(Canvas c, float v, float x, float time) {
            speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, false, at);
            boolean light = Ui.isLight;
            float a = l - 8 * k, b = r + 8 * k, hh = 5 * k;
            p.setColor(light ? 0x2612121C : 0x24FFFFFF);
            box.set(a, y - hh, b, y + hh);
            c.drawRoundRect(box, hh, hh, p);
            float pull = Motion.on() ? Math.max(-1, Math.min(1, speed * 0.035f)) : 0, w0 = (17 + 9 * Math.abs(pull)) * k, h0 = (17 - 4 * Math.abs(pull)) * k;
            // thread, neck and drop in one outline
            path.reset();
            float neck = Math.min(34 * k, Math.max(1, x - a));
            path.moveTo(a + hh, y - hh);
            path.lineTo(x - neck, y - hh);
            path.cubicTo(x - neck * 0.55f, y - hh, x - w0 * 0.95f, y - h0, x, y - h0);
            path.cubicTo(x + w0 * 0.56f, y - h0, x + w0, y - h0 * 0.56f, x + w0, y);
            path.cubicTo(x + w0, y + h0 * 0.56f, x + w0 * 0.56f, y + h0, x, y + h0);
            path.cubicTo(x - w0 * 0.95f, y + h0, x - neck * 0.55f, y + hh, x - neck, y + hh);
            path.lineTo(a + hh, y + hh);
            box.set(a, y - hh, a + 2 * hh, y + hh);
            path.arcTo(box, 90, 180);
            path.close();
            int dark = light ? 0xFF3F4154 : 0xFF17171D, grey = light ? 0xFFA4A7BA : 0xFF8E90A4;
            q.setShader(new LinearGradient(0, y - h0, 0, y + h0, new int[] { 0xFFFFFFFF, grey, dark, grey, 0xFFF4F4FA }, new float[] { 0.02f, 0.34f, 0.56f, 0.80f, 1 }, Shader.TileMode.CLAMP));
            c.drawPath(path, q);
            int[] film = new int[FILM.length];
            for (int i = 0; i < film.length; i++) film[i] = faded(t.tone.none ? FILM[i] : t.tone.grey ? 0x00FFFFFF : colour, light ? 0.42f : 0.40f);
            float slide = Motion.ambient() ? (float) Math.sin(time * 0.8f) * 60 * k : 0;
            q.setShader(new LinearGradient(a + slide, y - h0, Math.max(a + 40 * k, x) + slide, y + h0, film, null, Shader.TileMode.CLAMP));
            c.drawPath(path, q);
            q.setShader(new RadialGradient(x - w0 * 0.28f, y - h0 * 0.42f, w0 * 0.55f, 0xF2FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            c.drawCircle(x, y, Math.min(w0, h0), q);
            q.setShader(null);
        }

        /** Sillage: the lights of a car running to the level, their trails behind them. */
        private void trails(Canvas c, float v, float x, float time) {
            speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, false, at);
            p.setColor(Ui.TRACK);
            for (int j = -1; j <= 1; j += 2) c.drawRect(l, y + j * 8 * k - 0.8f * k, r, y + j * 8 * k + 0.8f * k, p);
            int second = t.tone.grey ? Ui.TEXT_2 : Ui.SECOND;
            q.setStyle(Paint.Style.STROKE);
            q.setStrokeCap(Paint.Cap.ROUND);
            if (v > 0.05f) for (int i = 0; i < 6; i++) {
                float lane = i < 2 ? (i == 0 ? -8 : 8) : (i - 3.5f) * 4.4f, from = l + (i < 2 ? 0 : (x - l) * (0.10f + 0.13f * (i % 3))), spread = i < 2 ? 0 : (i - 3.5f) * 5.5f;
                float wave = Motion.ambient() ? (float) Math.sin(time * 1.6f + i * 1.9f) * 1.6f * k : 0;
                path.reset();
                path.moveTo(from, y + (lane + spread) * k + wave);
                path.cubicTo(from + (x - from) * 0.45f, y + (lane + spread) * k - wave, from + (x - from) * 0.6f, y + lane * k, x, y + (i < 2 ? lane : lane > 0 ? 8 : -8) * k);
                int col = i < 2 ? colour : i % 2 == 0 ? second : colour;
                for (int j = 0; j < 2; j++) {
                    q.setShader(new LinearGradient(from, 0, Math.max(from + 1, x), 0, faded(col, 0), faded(j == 0 ? col : Landscape.mix(col, 0xFFFFFFFF, Ui.isLight ? 0 : 0.35f), j == 0 ? 0.26f : i < 2 ? 1 : 0.6f), Shader.TileMode.CLAMP));
                    q.setStrokeWidth((j == 0 ? 9 : i < 2 ? 3 : 1.4f) * k);
                    c.drawPath(path, q);
                }
            }
            q.setStyle(Paint.Style.FILL);
            for (int j = -1; j <= 1; j += 2) {
                q.setShader(new RadialGradient(x, y + j * 8 * k, 26 * k, faded(colour, Ui.isLight ? 0.40f : 0.70f), faded(colour, 0), Shader.TileMode.CLAMP));
                c.drawCircle(x, y + j * 8 * k, 26 * k, q);
                p.setColor(Ui.isLight ? colour : Landscape.mix(colour, 0xFFFFFFFF, 0.72f));
                box.set(x - 5 * k, y + j * 8 * k - 3.6f * k, x + 5 * k, y + j * 8 * k + 3.6f * k);
                c.drawRoundRect(box, 3.6f * k, 3.6f * k, p);
            }
            q.setShader(null);
        }

        /** Apex: the lamps of a rev counter, the last ones red. */
        private void lamps(Canvas c, float v) {
            speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, false, at);
            int n = TOP;
            float step = (r - l + 6 * k) / n, wide = step * 0.66f, lean = 6 * k;
            for (int i = 0; i < n; i++) {
                float on = Math.max(0, Math.min(1, v - i)), hh = (11 + 9f * i / n) * k, xx = l - 3 * k + i * step;
                int col = t.tone.grey ? Ui.TEXT : i >= n * 0.84f ? t.tone.none && t.mine == null ? 0xFFFF3B24 : Ui.SECOND : colour;
                path.reset();
                path.moveTo(xx + lean, y - hh); path.lineTo(xx + lean + wide, y - hh); path.lineTo(xx - lean + wide, y + hh); path.lineTo(xx - lean, y + hh); path.close();
                if (on > 0 && !Ui.isLight) { q.setShader(null); q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(5 * k); q.setColor(faded(col, 0.16f * on)); c.drawPath(path, q); q.setStyle(Paint.Style.FILL); }
                p.setColor(Landscape.mix(Ui.TRACK, col, on));
                c.drawPath(path, p);
            }
        }

        /** Sellerie: a thread of brass, and a turned knob on it. */
        private void brass(Canvas c, float x) {
            speaker(c, left + ICON * k, y, 15 * k, Ui.TEXT, true, at);
            p.setColor(Ui.TRACK);
            c.drawRect(l, y - 1 * k, r, y + 1 * k, p);
            for (int i = 0; i <= 8; i++) { float xx = l + (r - l) * i / 8f; p.setColor(xx <= x ? colour : Ui.TEXT_3); c.drawRect(xx - 0.6f * k, y + 11 * k, xx + 0.6f * k, y + (i % 4 == 0 ? 18 : 15) * k, p); }
            q.setShader(new LinearGradient(l, 0, Math.max(l + 1, x), 0, faded(colour, 0.55f), colour, Shader.TileMode.CLAMP));
            c.drawRect(l, y - 1.8f * k, x, y + 1.8f * k, q);
            float rr = 17 * k;
            p.setColor(0x59000000);
            c.drawCircle(x, y + 2.5f * k, rr + 1.5f * k, p);
            int hi = Landscape.mix(colour, 0xFFFFFFFF, 0.62f), lo = Landscape.mix(colour, 0xFF1A0E04, 0.55f);
            q.setShader(new LinearGradient(x - rr, y - rr, x + rr, y + rr, new int[] { hi, colour, lo, colour }, new float[] { 0, 0.40f, 0.72f, 1 }, Shader.TileMode.CLAMP));
            c.drawCircle(x, y, rr, q);
            // the grip around it, and its face turned on a lathe
            p.setColor(faded(lo, 0.75f));
            p.setStrokeWidth(1.1f * k);
            for (int i = 0; i < 44; i++) { double a = i * Math.PI / 22 + to * 0.10; float s = (float) Math.sin(a), o = (float) Math.cos(a); c.drawLine(x + o * rr * 0.84f, y + s * rr * 0.84f, x + o * rr * 0.98f, y + s * rr * 0.98f, p); }
            q.setShader(new SweepGradient(x, y, new int[] { colour, hi, colour, lo, colour, hi, colour, lo, colour }, null));
            c.drawCircle(x, y, rr * 0.72f, q);
            q.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setColor(faded(lo, 0.6f));
            c.drawCircle(x, y, rr * 0.72f, p);
            p.setStyle(Paint.Style.FILL);
        }

        /** Héritage: the scale of a wireless, its figures and its red needle, behind a line of light on the glass. */
        private void dial(Canvas c, float x) {
            speaker(c, left + ICON * k, y, 15 * k, Ui.TEXT, true, at);
            p.setStyle(Paint.Style.FILL);
            p.setTypeface(Ui.medium);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(13 * k);
            float foot = y + 4 * k;
            p.setColor(Ui.TEXT_3);
            c.drawRect(l, foot, r, foot + 1.2f * k, p);
            for (int i = 0; i <= TOP; i++) {
                float xx = x(i), hi = (i % 8 == 0 ? 17 : i % 4 == 0 ? 12 : 7) * k;
                p.setColor(i % 4 == 0 ? Ui.TEXT_2 : Ui.TEXT_3);
                c.drawRect(xx - (i % 8 == 0 ? 0.9f : 0.6f) * k, foot - hi, xx + (i % 8 == 0 ? 0.9f : 0.6f) * k, foot, p);
                if (i % 8 == 0) c.drawText(String.valueOf(i), xx, foot + 18 * k, p);
            }
            p.setColor(0x59000000);
            box.set(x - 1.3f * k + 2.5f * k, y - 24 * k, x + 1.3f * k + 2.5f * k, y + 25 * k);
            c.drawRoundRect(box, k, k, p);
            p.setColor(colour);
            box.set(x - 1.6f * k, y - 26 * k, x + 1.6f * k, y + 25 * k);
            c.drawRoundRect(box, 1.6f * k, 1.6f * k, p);
        }

        /** Digital 80: columns, taller and taller, the last ones in amber. */
        private void columns(Canvas c, float v) {
            speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, false, at);
            float step = (r - l) / TOP, wide = step * 0.62f, cell = 5.4f * k;
            for (int i = 0; i < TOP; i++) {
                float on = Math.max(0, Math.min(1, v - i));
                int cells = 2 + Math.round(6f * i / (TOP - 1)), col = i >= TOP * 0.80f && !t.tone.grey ? Ui.SECOND : colour;
                for (int j = 0; j < 8; j++) {
                    if (j >= cells) continue;
                    p.setColor(Landscape.mix(Ui.TRACK, col, on));
                    float yy = y + 21 * k - (j + 1) * cell;
                    c.drawRect(l + i * step, yy, l + i * step + wide, yy + cell * 0.72f, p);
                }
            }
        }

        /** Tokyo: a tube of neon, the gas brighter where it ends. */
        private void neon(Canvas c, float x) {
            speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, true, at);
            Waveform.tube(c, p, l, y - 20 * k, r - l, 40 * k, 5.2f * k, at / TOP, colour);
            int end = t.tone.grey ? Ui.TEXT_2 : Ui.SECOND;
            q.setShader(new RadialGradient(x, y, 26 * k, faded(end, Ui.isLight ? 0.35f : 0.55f), faded(end, 0), Shader.TileMode.CLAMP));
            c.drawCircle(x, y, 26 * k, q);
            q.setShader(null);
            p.setColor(end);
            c.drawCircle(x, y, 10 * k, p);
            p.setColor(0xFFFFFFFF);
            c.drawCircle(x, y, 5.4f * k, p);
        }

        /** Cocon: a string of lamps, lit one after the other. */
        private void garland(Canvas c, float v, float time) {
            speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, false, at);
            int n = TOP / 2;
            float step = (r - l) / (n - 1), rr = 8.2f * k;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.6f * k);
            p.setColor(Ui.TEXT_3);
            path.reset();
            for (int i = 0; i <= 90; i++) { float a = i / 90f, z = a * 3 % 1, yy = y - 16 * k + 11 * k * 4 * z * (1 - z); if (i == 0) path.moveTo(l, yy); else path.lineTo(l + (r - l) * a, yy); }
            c.drawPath(path, p);
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < n; i++) {
                float a = i / (n - 1f), z = a * 3 % 1, xx = l + i * step, yy = y - 16 * k + 11 * k * 4 * z * (1 - z), on = Math.max(0, Math.min(1, v / 2 - i)), breath = Motion.ambient() ? 0.88f + 0.12f * (float) Math.sin(time * 1.6f + i * 1.9f) : 1;
                p.setColor(Ui.TEXT_3);
                c.drawRect(xx - 3 * k, yy - 1 * k, xx + 3 * k, yy + 5 * k, p);
                yy += 5 * k + rr;
                if (on > 0) {
                    q.setShader(new RadialGradient(xx, yy, rr * 2.6f, faded(colour, 0.55f * on * breath), faded(colour, 0), Shader.TileMode.CLAMP));
                    c.drawCircle(xx, yy, rr * 2.6f, q);
                }
                p.setColor(Landscape.mix(Ui.TRACK, i % 3 == 1 && !t.tone.grey ? Ui.SECOND : colour, on * breath));
                c.drawCircle(xx, yy, rr, p);
                p.setColor(faded(0xFFFFFFFF, 0.20f + 0.45f * on));
                c.drawCircle(xx - rr * 0.32f, yy - rr * 0.34f, rr * 0.28f, p);
            }
            q.setShader(null);
        }

        /** Zinc: a slider and nothing else. */
        private void plain(Canvas c, float x) {
            speaker(c, left + ICON * k, y, 15 * k, Ui.TEXT, true, at);
            float hh = 4.5f * k;
            p.setColor(Ui.TRACK);
            box.set(l, y - hh, r, y + hh);
            c.drawRoundRect(box, hh, hh, p);
            p.setColor(colour);
            box.set(l, y - hh, Math.max(l + 2 * hh, x), y + hh);
            c.drawRoundRect(box, hh, hh, p);
            p.setColor(Ui.BG);
            c.drawCircle(x, y, 13 * k, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.2f * k);
            p.setColor(colour);
            c.drawCircle(x, y, 13 * k, p);
            p.setStyle(Paint.Style.FILL);
        }

        private static final String[] HORN = { "    #    ", "   ##  # ", "#####   #", "##### # #", "#####   #", "   ##  # ", "    #    " };
        private static final String[] MUTE = { "    #    ", "   ##    ", "#####   #", "##### # #", "#####  # ", "##### # #", "   ##    " };

        /** Trame: one column of dots for each step, taller and taller. */
        private void dots(Canvas c, float v) {
            float d = (r - l) / (TOP - 1), rr = 3.9f * k;
            for (int i = 0; i < TOP; i++) {
                int rows = 1 + Math.round(i * 4f / (TOP - 1));
                float lit = Math.max(0, Math.min(1, v - i));
                for (int j = 0; j < 5; j++) {
                    boolean of = j < rows;
                    float on = of ? Math.max(0, Math.min(1, lit * rows - j)) : 0;
                    p.setColor(Landscape.mix(of ? Ui.TEXT_3 : Ui.TRACK, colour, on));
                    c.drawCircle(l + i * d, y + 2 * d - j * d, rr * (of ? 0.66f + 0.34f * on : 0.42f), p);
                }
            }
            float e = 4.7f * k;
            for (int j = 0; j < 7; j++) for (int i = 0; i < 9; i++) {
                boolean silent = v < 0.5f;
                if ((silent ? i < 5 ? HORN : MUTE : HORN)[j].charAt(i) == ' ' && !(silent && i >= 6 && j >= 2 && j <= 4 && (i + j) % 2 == 0)) continue;
                if (silent && i >= 6 && !(j >= 2 && j <= 4 && (i + j) % 2 == 0)) continue;
                float loud = i < 5 ? 1 : i == 6 ? 1 : v / TOP * 1.6f;
                p.setColor(silent && i >= 6 ? colour : Landscape.mix(Ui.TEXT_3, Ui.TEXT, Math.min(1, loud)));
                c.drawCircle(left + ICON * k + (i - 4) * e, y + (j - 3) * e, e * 0.42f, p);
            }
        }

        /** Galet: a thick bar cut by its handle, and a flower that turns with it. */
        private void pebble(Canvas c, float v, float x) {
            float cx = left + ICON * k, turn = v / TOP * 4.2f, hh = 20 * k, gap = 9 * k, a = l - 12 * k, b = r + 12 * k, small = 6 * k, big = Math.min(hh, Ui.u(t.pillRadius()));
            path.reset();
            for (int i = 0; i <= 90; i++) {
                double g = i / 90.0 * Math.PI * 2;
                float rr = (25 + 2.2f * (float) Math.cos(g * 9)) * k, px = cx + rr * (float) Math.cos(g + turn), py = y + rr * (float) Math.sin(g + turn);
                if (i == 0) path.moveTo(px, py); else path.lineTo(px, py);
            }
            path.close();
            p.setColor(Ui.CARD_TINT);
            c.drawPath(path, p);
            speaker(c, cx, y, 12.5f * k, Ui.TEXT, false, at);
            float squeeze = Motion.on() ? Math.min(3 * k, Math.abs(speed) * 0.06f * k) : 0;
            if (x - gap > a + big) { p.setColor(colour); slab(c, a, x - gap, hh, big, small); }
            else if (x - gap > a) { p.setColor(colour); slab(c, a, x - gap, hh, Math.min(big, (x - gap - a) / 2), Math.min(small, (x - gap - a) / 2)); }
            p.setColor(Ui.CARD_TINT);
            if (b - x - gap > 0) slab(c, b, x + gap, hh, Math.min(big, (b - x - gap) / 2), Math.min(small, (b - x - gap) / 2));
            p.setColor(colour);
            if (b - x > 40 * k) c.drawCircle(b - 14 * k, y, 3 * k, p);
            box.set(x - 3 * k + squeeze / 2, y - 28 * k, x + 3 * k - squeeze / 2, y + 28 * k);
            c.drawRoundRect(box, 3 * k, 3 * k, p);
        }

        /** A bar round at its far end (from), hardly at the other. */
        private void slab(Canvas c, float from, float to, float hh, float far, float near) {
            boolean right = to > from;
            float[] rr = right ? new float[] { far, far, near, near, near, near, far, far } : new float[] { near, near, far, far, far, far, near, near };
            path.reset();
            box.set(Math.min(from, to), y - hh, Math.max(from, to), y + hh);
            path.addRoundRect(box, rr, Path.Direction.CW);
            c.drawPath(path, p);
        }

        /** Carbone: the marks of an instrument. */
        private void ruler(Canvas c, float v, float x) {
            speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, true, at);
            float wide = Math.max(1, Math.round(2 * k)), base = Math.round(y + 14 * k);
            for (int i = 0; i <= TOP; i++) {
                float high = (i % 8 == 0 ? 26 : i % 4 == 0 ? 18 : 11) * k, xx = Math.round(x(i));
                p.setColor(i <= v + 0.02f ? colour : Ui.TEXT_3);
                c.drawRect(xx - wide / 2, base - high, xx + wide / 2, base, p);
            }
            p.setColor(Ui.TEXT_3);
            c.drawRect(l - wide / 2, base + 3 * k, r + wide / 2, base + 4.5f * k, p);
            p.setColor(colour);
            c.drawRect(l - wide / 2, base + 2 * k, x, base + 5.5f * k, p);
            p.setColor(Ui.TEXT);
            c.drawRect(x - wide / 2, y - 24 * k, x + wide / 2, base + 5.5f * k, p);
            c.drawRect(x - 5 * k, y - 28 * k, x + 5 * k, y - 18 * k, p);
        }

        /** Métal: a groove milled in the plate, and a turned knob sliding along it. */
        private void steel(Canvas c, float v, float x) {
            speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, false, at);
            boolean light = Ui.isLight;
            float hh = 6 * k, a = l - 10 * k, b = r + 10 * k;
            box.set(a, y - hh, b, y + hh);
            q.setShader(new LinearGradient(0, y - hh, 0, y + hh, light ? 0x73101418 : 0xE6000000, light ? 0x2E101418 : 0x8C0A0C0E, Shader.TileMode.CLAMP));
            c.drawRoundRect(box, hh, hh, q);
            q.setShader(null);
            q.setStyle(Paint.Style.STROKE);
            q.setStrokeWidth(k);
            q.setColor(light ? 0xB3FFFFFF : 0x38FFFFFF);
            box.offset(0, k);
            box.inset(k * 0.5f, 0);
            c.drawArc(box.left, box.top, box.left + 2 * hh, box.bottom, 90, 90, false, q);
            c.drawLine(a + hh, box.bottom, b - hh, box.bottom, q);
            c.drawArc(box.right - 2 * hh, box.top, box.right, box.bottom, 0, 90, false, q);
            q.setStyle(Paint.Style.FILL);
            q.setColor(0xFF000000);
            box.set(a + 2 * k, y - hh + 2 * k, Math.max(a + 2 * k + 8 * k, x), y + hh - 2 * k);
            q.setShader(new LinearGradient(0, box.top, 0, box.bottom, Landscape.mix(colour, 0xFFFFFFFF, light ? 0.30f : 0.45f), Landscape.mix(colour, 0xFF000000, 0.22f), Shader.TileMode.CLAMP));
            c.drawRoundRect(box, 4 * k, 4 * k, q);
            // the marks along it
            p.setColor(Ui.TEXT_3);
            for (int i = 0; i <= 8; i++) c.drawRect(x(i * 4) - 0.6f * k, y + 17 * k, x(i * 4) + 0.6f * k, y + (i % 4 == 0 ? 26 : 22) * k, p);
            q.setShader(new RadialGradient(x, y + 4 * k, 31 * k, light ? 0x59101418 : 0xB3000000, 0, Shader.TileMode.CLAMP));
            c.drawCircle(x, y + 4 * k, 31 * k, q);
            q.setShader(null);
            c.save();
            c.translate(x, y);
            knob.draw(c);
            c.rotate(-135 + 270 * v / TOP);
            p.setColor(colour);
            box.set(-1.7f * k, -19 * k, 1.7f * k, -8 * k);
            c.drawRoundRect(box, 1.7f * k, 1.7f * k, p);
            c.restore();
        }

        /** Papier: a stroke of ink over a pencil line, a round of paper to hold. */
        private void paper(Canvas c, float v, float x) {
            speaker(c, left + ICON * k, y, 16 * k, Ui.TEXT, false, at);
            if (v > 0.05f) Waveform.ink(c, p, l, y, r - l, 8.5f * k, v / TOP, 11, colour);
            else { p.setColor(Ui.TEXT_3); c.drawRect(l, y - k, r, y + k, p); }
            p.setStyle(Paint.Style.FILL);
            q.setShader(new RadialGradient(x + k, y + 4 * k, 26 * k, new int[] { Ui.isLight ? 0x804A2E16 : 0xCC000000, Ui.isLight ? 0x804A2E16 : 0xCC000000, 0 }, new float[] { 0, 0.55f, 1 }, Shader.TileMode.CLAMP));
            c.drawCircle(x + k, y + 4 * k, 26 * k, q);
            q.setShader(null);
            p.setColor(Ui.isLight ? t.tone.ground(0xFFFFFEFA, true) : t.tone.on(0xFFF1E4CF));
            c.drawCircle(x, y, 18 * k, p);
            p.setColor(colour == Ui.TEXT && !Ui.isLight ? 0xFF2A2A2A : Ui.isLight ? colour : Landscape.mix(colour, 0xFF000000, 0.25f));
            c.drawCircle(x, y, 5.5f * k, p);
        }
    }

    // ---- setting it up

    static File folder(Context c) { return c.getExternalFilesDir(null); }

    /** Puts what the script needs where a shell can read it. */
    static void unpack(final Context c) {
        new Thread("popups") { @Override public void run() {
            File d = folder(c);
            if (d == null) return;
            for (String n : new String[] { "nyx.sh", "noir-theme.sh", "volume.apk" }) {
                File f = new File(d, n), g = new File(d, n + ".part");
                try (InputStream in = c.getAssets().open("popups/" + n)) {
                    if (f.exists() && f.length() == in.available()) continue;
                    try (FileOutputStream out = new FileOutputStream(g)) { byte[] b = new byte[16384]; int q; while ((q = in.read(b)) > 0) out.write(b, 0, q); }
                    g.renameTo(f);
                } catch (Exception ignored) { g.delete(); }
            }
        } }.start();
    }

    /** To be typed by hand on the unit: the shell finds the rest. */
    static final String COMMAND = "sh /sdcard/Android/data/dev.n*/f*/nyx.sh";
    /** the command is shown */
    private static boolean asked;

    static void settings(final MainActivity m) {
        final SharedPreferences p = m.prefs;
        m.section("Volume et portes");
        boolean may = Over.allowed(m);
        if (!may) m.choiceRow("Autorisation « Superposition »", new String[] { "Autoriser" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.startup.askOverlay(); } });
        if (ready()) m.choiceRow("Barre de volume", new String[] { "Du thème", "Simple" }, look(p), new MainActivity.Choice() {
            @Override public void choose(int w) { p.edit().putInt("volumeLook", w).commit(); close(); open(m, seen(), STAYS); m.fillSettings(); } });
        else m.choiceRow(asked ? "À taper une fois en root :\n" + COMMAND : "Barre de volume du thème", new String[] { "Installer" }, asked ? 0 : -1, new MainActivity.Choice() {
            @Override public void choose(int w) { asked = !asked; m.fillSettings(); } });
        final int doors = OverDoors.look(p);
        m.choiceRow("Fenêtre des portes", OverDoors.LOOKS, doors, new MainActivity.Choice() {
            @Override public void choose(int w) { p.edit().putInt("doorsLook", w).commit(); OverDoors.close(); m.updateDoorPopup(); m.fillSettings(); } });
        if (doors == OverDoors.THEME) {
            m.choiceRow("Place de la fenêtre", OverDoors.PLACES, p.getInt("doorsAt", 1), new MainActivity.Choice() {
                @Override public void choose(int w) { p.edit().putInt("doorsAt", w).commit(); OverDoors.sample(m); m.fillSettings(); } });
            m.choiceRow("La fermer après", OverDoors.TIMES, p.getInt("doorsTime", 1), new MainActivity.Choice() {
                @Override public void choose(int w) { p.edit().putInt("doorsTime", w).commit(); m.fillSettings(); } });
            if (p.getInt("doorsTime", 1) != 2) m.choiceRow("Puis, tant que c'est ouvert", OverDoors.THEN, p.getInt("doorsThen", 0), new MainActivity.Choice() {
                @Override public void choose(int w) { p.edit().putInt("doorsThen", w).commit(); m.fillSettings(); } });
        }
        if (may) m.choiceRow("Voir", new String[] { "Volume", "Portes", "Alerte" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) {
                if (w == 0) sample(m); else if (w == 1) OverDoors.sample(m);
                else Over.show(m, "Moteur très chaud", "Exemple : liquide de refroidissement à 108 °C", true, 6000);
            } });
    }

    private static int seen() { return music >= 0 ? music : 14; }

    /** Up and down again, without touching the sound. */
    private static void sample(final Context c) {
        final int from = seen(), up = Math.min(TOP, from + 7);
        close();
        open(c, from, STAYS);
        for (int i = 1; i <= 14; i++) {
            final int v = i <= 7 ? Math.min(up, from + i) : Math.max(from, up - (i - 7));
            Over.ui.postDelayed(new Runnable() { @Override public void run() { if (bar != null) open(c, v, STAYS); } }, 500 + i * 140);
        }
    }
}
