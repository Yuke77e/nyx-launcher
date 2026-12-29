package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Random;

/**
 * What moves slowly behind the home screens. The graphics chip draws it (Living), with the panes of glass that lie over it
 * when they are at rest. Without the chip: the ribbon, the colours running into each other, the dots and the metal are
 * worked out on a very small picture stretched to the screen, next to nothing to compute; the shapes, the grid and the
 * leaves are drawn (Wall); the others are a still picture.
 */
final class Backdrop extends FrameLayout {
    static final int MOVING = 0, STILL = 1, PLAIN = 2;
    static final String[] NAMES = { "Animé", "Fixe", "Uni" };
    static final int RIBBON = 0, MESH = 1, DOTS = 2, SHAPES = 3, GRID = 4, METAL = 5, LEAVES = 6, CHROME = 7, TRAILS = 8, WATER = 9, RELIEF = 10, AURORA = 11, FIBRE = 12, QUILT = 13, LAMPS = 14, HEAVEN = 15,
            WOOD = 16, PLAN = 17, SEGMENT = 18, LANES = 19, NEON = 20, DUST = 21, HEADUP = 22,
            NIGHT = 23, TELEMETRY = 24, LIVERY = 25, PIXELS = 26, BOOST = 27, SPECTRUM = 28, DYNO = 29, FLOW = 30,
            ALU = 31, STEPS = 32, DIAL = 33, TACHO = 34,
            SHOW = 35, CELLS = 36, ORBIT = 37, PLATES = 38;
    static final String[] KINDS = { "Ruban", "Dégradé", "Points", "Formes", "Grille", "Acier", "Feuilles", "Mercure", "Sillages", "Eau", "Relief", "Boréale", "Carbone", "Cuir", "Lampes", "Ciel",
            "Ronce", "Plan", "Phosphore", "Marquage", "Néons", "Poussière", "Projection",
            "Nuit", "Télémétrie", "Livrée", "Pixels", "Pression", "Égaliseur", "Courbes", "Flux",
            "Façade", "Séquenceur", "Cadran", "Compteurs",
            "Studio", "Alvéoles", "Terre", "Console" };
    /** colours: the theme's, shades of the accent, those of the sky at this hour, or shades of the cover of what plays */
    static final int OWN = 0, ACCENT = 1, SKY = 2, COVER = 3;
    static final String[] COLOURS = { "Du thème", "Accent", "Ciel", "Pochette" };

    /** the glass can bend it: a copy of it is at hand */
    static boolean bends(int kind) { return soft(kind) || Living.on(); }
    /** known as a small picture */
    private static boolean soft(int kind) { return kind == RIBBON || kind == MESH || kind == METAL || kind >= CHROME; }
    private static boolean drawn(int kind) { return kind == SHAPES || kind == GRID || kind == LEAVES; }

    private static final int W = 128, H = 72;
    private static final float BEGIN = 14;
    private final MainActivity m;
    private final int mode, kind, tint;
    private int[] px, hues, before;
    /** colour of the cover the hues were made from, and how far they are from the ones before to them */
    private int cover;
    private float blend = 1;
    private int w, h;
    private Bitmap pic;
    private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG), over = new Paint();
    private final RectF box = new RectF();
    private boolean attached;
    private float t = BEGIN;
    private long last, huesAt;
    /** the latest one made: the only one the panes look at */
    private static Backdrop front;

    Backdrop(MainActivity m, int mode, int kind, int tint) {
        super(m);
        this.m = m;
        this.mode = mode;
        this.kind = kind;
        this.tint = tint;
        front = this;
        size(W, H);
        if (kind == DOTS) p.setFilterBitmap(false);
        if (kind == MESH) over.setShader(grain());
        if (kind == METAL) over.setShader(Wall.brushed(Ui.isLight ? 7 : 5));
        if (kind == LEAVES) over.setShader(Wall.paper(Ui.isLight, Ui.theme.tone.on(0xFF4A3420) & 0xFFFFFF));
        setWillNotDraw(false);
        paint();
        if (Living.on()) { Living.ground(kind); live = new Living(m, seen); addView(live, new LayoutParams(-1, -1)); }
    }

    private void size(int w, int h) { this.w = w; this.h = h; px = new int[w * h]; pic = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); }

    private final Runnable frame = new Runnable() {
        @Override public void run() {
            if (!attached) return;
            if (live != null && live.open()) { postDelayed(this, onChip()); return; }
            boolean run = running();
            long now = SystemClock.uptimeMillis();
            if (run) {
                if (last > 0) t += Math.min(200, now - last) / 1000f;
                if (kind < CHROME) { paint(); invalidate(); }
            } else if (m.resumed && ((tint == SKY || kind == HEAVEN) && now - huesAt > 60_000 || tint == COVER && (blend < 1 || cover != m.coverTint()))) { paint(); invalidate(); }
            last = run ? now : 0;
            postDelayed(this, live != null ? 120 : blend < 1 ? 50 : !run ? 600 : kind == GRID ? 40 : kind == RIBBON || drawn(kind) ? 66 : 83);
        }
    };

    private boolean running() { return mode == MOVING && Motion.ambient() && m.resumed && m.atHome(); }

    // ------------------------------------------------------------------ drawn by the graphics chip

    private Living live;
    /** the chip's picture hides the one drawn here */
    private boolean covered;
    /** and has done appearing: from now on it draws the panes too */
    private boolean whole;
    /** something changed since the last picture */
    private boolean dirty = true;
    /** 0 at rest, 1 on a motorway; follows the car slowly */
    private float speed;
    private int beat;

    /** A pane of glass, and how long it has been still. */
    private static final class Slot {
        Lens lens;
        final float[] v = new float[Passes.PANE], was = new float[Passes.PANE];
        int still, asked;
    }
    private final List<Slot> slots = new ArrayList<>();
    private final float[] spot = new float[2];

    /** How fast its time runs at this speed of the car. */
    private float pace(float v) {
        switch (kind) {
            case TRAILS: return 0.35f + 2.2f * v;
            case LANES: return 0.15f + 2.4f * v;
            case DUST: case HEADUP: return 0.5f + 3.2f * v;
            case SEGMENT: return 0.8f + 2.2f * v;
            case NIGHT: case PIXELS: return 0.25f + 2.4f * v;
            case BOOST: return 0.6f + 6f * Math.max(0, push);
            case SPECTRUM: case ALU: case STEPS: case DIAL: return 1;      // music and seconds go at their own pace
            case TACHO: case CELLS: case ORBIT: case PLATES: return 1;
            case SHOW: return 0.8f + 2.2f * v;
            case FLOW: return 0.6f + 1.6f * v + 1.6f * Math.max(0, push);
            default: return 1 + 0.8f * v;
        }
    }

    /** what this ground answers to besides the speed (Passes.State.push), and how fast the car went a moment ago */
    private float push, wentAt = -1, gain;
    private long wentWhen;

    static boolean answers(int kind) { return kind == BOOST || kind == FLOW || revs(kind) || sounds(kind); }
    /** those the revs of the engine move */
    static boolean revs(int kind) { return kind == TACHO || kind == CELLS; }
    /** those that move with the music */
    static boolean sounds(int kind) { return kind == SPECTRUM || kind == ALU || kind == STEPS || kind == PLATES; }

    /** Where that is going: the turbo from 0 to 1.6 bar, whether music plays, the revs from 0 to 5000, how hard the car speeds up or slows down. */
    private float aim(long now) {
        if (sounds(kind)) return m.playing() ? 1 : 0;
        if (revs(kind)) return Car.rpm < 0 || System.currentTimeMillis() - Car.lastRpm > 5000 ? 0 : Math.max(0, Math.min(1, Car.rpm / 5000f));
        if (kind == BOOST) {
            float bar = Obd.boostBar();
            return Float.isNaN(bar) || System.currentTimeMillis() - Obd.lastObd > 10_000 ? 0 : Math.max(0, Math.min(1, bar / 1.6f));
        }
        if (System.currentTimeMillis() - Car.speedAt() > 5000) { wentAt = -1; return gain = 0; }
        if (wentAt < 0) { wentAt = Car.speed; wentWhen = now; }
        else if (now - wentWhen >= 900) {
            // 1: ten kilometres an hour more each second
            gain = Math.max(-1, Math.min(1, (Car.speed - wentAt) / ((now - wentWhen) / 1000f) / 10f));
            wentAt = Car.speed;
            wentWhen = now;
        }
        return gain;
    }

    /** One step. @return how long to wait for the next one */
    private int onChip() {
        boolean run = running();
        long now = SystemClock.uptimeMillis();
        float dt = last > 0 ? Math.min(200, now - last) / 1000f : 0;
        last = run ? now : 0;
        if (run) {
            boolean follow = m.prefs.getBoolean("groundSpeed", true);
            float to = follow ? Math.max(0, Math.min(1, Car.speed / 130f)) : 0.25f;
            speed += (to - speed) * Math.min(1, dt * 0.8f);
            float aim = !answers(kind) || !sounds(kind) && !follow ? 0 : aim(now);
            // the pressure and the pedal come up quickly and go down slowly
            push += (aim - push) * Math.min(1, dt * (aim > push ? 5 : 2.2f));
            t += dt * pace(speed);
        } else if (t > 1800) t = BEGIN;      // the chip counts with few digits
        if (colours(now)) dirty = true;
        if (kind == HEAVEN && heaven(now)) dirty = true;
        if (blend < 1) dirty = true;
        if (kind == ORBIT && now - sunAt > 60_000) { sunAt = now; dirty = true; }
        if (kind == METAL && Ui.theme.metal && this == front && run && ++beat % 3 == 0) Metal.light(t * 0.012f % 1);
        if (panes()) dirty = true;
        if (run || dirty) {
            boolean copy = this == front && Ui.theme.lens && (now - copyAt > COPY_EVERY || now - copyAt > 500 && loose());
            int n = live.ask(state(), copy);
            if (n > 0 && copy) copyAt = now;
            if (n > 0) {
                dirty = false;
                if (whole) for (Slot s : slots) if (s.still >= STILL_FOR && s.asked == 0) s.asked = n;
            }
        }
        int wait = run || dirty ? Living.every() : m.resumed ? 120 : 600;
        // while a finger turns the 3D car the chip works for it first
        return run && now - Car3DView.turned < 300 ? Math.max(wait, 66) : wait;
    }

    /** when the last small copy of the picture was asked for: it makes the chip stop and wait, so only as often as something shows it */
    private long copyAt;
    private static final int COPY_EVERY = 6000;
    /** a pane is drawn here, not by the chip: it needs a fresh copy of what is behind */
    private boolean loose() { for (Slot s : slots) if (!s.lens.onChip()) return true; return false; }

    private static final int STILL_FOR = 2;

    /** the weather shown now, gliding to the one there is */
    private final float[] sky = new float[12], skyTo = new float[12];
    private boolean skied;
    /** the weather they were made from, and the colours */
    private Weather skyOf, huesOf;
    private long skyAt;

    /** @return the sky is changing */
    private boolean heaven(long now) {
        if (!skied || m.lastWeather != skyOf || now - skyAt > 20_000) {
            skyOf = m.lastWeather;
            skyAt = now;
            Heaven.fill(skyTo, m.lastWeather, m.prefs.getBoolean("skyGlass", true));
            if (skied && now > 0) m.checkSky();
        }
        // the sun doesn't slide into the moon's place
        boolean jump = !skied || skyTo[7] != sky[7], more = false;
        skied = true;
        for (int i = 0; i < sky.length; i++) {
            if (jump || Math.abs(skyTo[i] - sky[i]) < 0.002f) sky[i] = skyTo[i]; else { sky[i] += (skyTo[i] - sky[i]) * 0.04f; more = true; }
        }
        // driving, the air comes at the car
        if (!jump) sky[5] = Math.max(sky[5], Math.min(1, speed * 0.9f));
        return more || jump;
    }

    private long sunAt;

    /** Where the user is, where the sun stands over the Earth at this moment, how cloudy it is: for the ground seen from a station. */
    static void sun(float[] to, double lat, double lon, long now, Weather w) {
        double day = now / 86_400_000.0, n = (day + 10.0) % 365.2422, b = 2 * Math.PI * (day - 0.5 - 81) / 365.2422, hour = day % 1 * 24;
        // the equation of time, in minutes, and the declination: right to a degree or so
        double even = 9.87 * Math.sin(2 * b) - 7.53 * Math.cos(b) - 1.5 * Math.sin(b);
        // the map stops there: elsewhere it stays over France
        boolean known = lat > 30 && lat < 68 && lon > -30 && lon < 45;
        to[0] = known ? (float) lat : 46.6f;
        to[1] = known ? (float) lon : 2.4f;
        to[2] = (float) (-23.44 * Math.cos(2 * Math.PI * n / 365.2422));
        to[3] = (float) (((12 - hour) * 15 - even / 4 + 540) % 360 - 180);
        to[4] = w == null ? 0.35f : 0.12f + 0.62f * Landscape.cover(w.code);
    }

    private Passes.State state() {
        Passes.State s = new Passes.State();
        s.kind = kind; s.w = getWidth(); s.h = getHeight(); s.unit = Ui.scale; s.time = t; s.speed = speed; s.push = push; s.light = Ui.isLight;
        Passes.State.colour(Ui.BG, s.bg, 0);
        s.hues(shown());
        s.blur = blur / 100f; s.keep = keep / 100f;
        if (kind == HEAVEN) { if (!skied) heaven(0); System.arraycopy(sky, 0, s.sky, 0, sky.length); }
        if (kind == ORBIT) { double[] at = m.home(); sun(s.sky, at[0], at[1], System.currentTimeMillis(), m.lastWeather); }
        if (whole) for (Slot q : slots) if (q.still >= STILL_FOR && s.panes < s.pane.length / Passes.PANE) System.arraycopy(q.v, 0, s.pane, s.panes++ * Passes.PANE, Passes.PANE);
        long now = SystemClock.uptimeMillis();
        for (int i = 0; i < Passes.TOUCHES; i++) {
            float age = (now - touchAt[i]) / 1000f;
            if (touchAt[i] == 0 || age > 2.5f) continue;
            s.touch[i * 4] = touches[i * 2]; s.touch[i * 4 + 1] = touches[i * 2 + 1]; s.touch[i * 4 + 2] = age; s.touch[i * 4 + 3] = 1;
        }
        return s;
    }

    /** Looks for the panes over this ground. @return the chip has to draw others than before */
    private boolean panes() {
        if (!Ui.theme.lens) return false;
        boolean other = false;
        List<Lens> all = Lens.panes();
        for (int i = slots.size() - 1; i >= 0; i--) if (!all.contains(slots.get(i).lens)) { if (slots.get(i).still >= STILL_FOR) other = true; slots.remove(i); }
        for (Lens l : all) {
            Slot s = null;
            for (Slot q : slots) if (q.lens == l) s = q;
            boolean here = place(l);
            if (!here) {
                if (s != null) { if (s.still >= STILL_FOR) other = true; slots.remove(s); l.onChip(false); }
                continue;
            }
            if (s == null) { s = new Slot(); s.lens = l; slots.add(s); }
            System.arraycopy(s.v, 0, s.was, 0, s.v.length);
            l.tell(s.v, 0, spot[0], spot[1]);
            boolean same = java.util.Arrays.equals(s.v, s.was);
            if (same) { if (++s.still == STILL_FOR) other = true; }
            else { if (s.still >= STILL_FOR) other = true; s.still = 0; s.asked = 0; l.onChip(false); }
        }
        return other;
    }

    /** Where the view of this pane is on the screen, in spot. @return false: hidden, turned, swelling, half gone, or not over this ground */
    private boolean place(Lens l) {
        View v = l.plain() ? Lens.host(l) : null;
        if (v == null || !v.isShown()) return false;
        float x = 0, y = 0;
        for (View q = v; ; ) {
            if (q.getScaleX() != 1 || q.getScaleY() != 1 || q.getRotation() != 0 || q.getRotationX() != 0 || q.getRotationY() != 0 || q.getAlpha() != 1) return false;
            x += q.getX(); y += q.getY();
            ViewParent p = q.getParent();
            if (!(p instanceof ViewGroup)) return false;
            ViewGroup g = (ViewGroup) p;
            if (g == getParent()) { x -= getX(); y -= getY(); break; }
            // on a page: the ground doesn't show there, and what the chip draws doesn't either
            if (covers(g.getBackground())) return false;
            x -= g.getScrollX(); y -= g.getScrollY();
            q = g;
        }
        if (x + v.getWidth() <= 0 || y + v.getHeight() <= 0 || x >= getWidth() || y >= getHeight()) return false;
        spot[0] = x; spot[1] = y;
        return true;
    }

    private static boolean covers(android.graphics.drawable.Drawable d) {
        return d instanceof Lens.Page || d instanceof android.graphics.drawable.ColorDrawable && ((android.graphics.drawable.ColorDrawable) d).getAlpha() == 255;
    }

    /** Before each drawing of the screen: a pane that moved is no longer the chip's. */
    private final ViewTreeObserver.OnPreDrawListener watch = new ViewTreeObserver.OnPreDrawListener() {
        private final float[] v = new float[Passes.PANE];
        @Override public boolean onPreDraw() {
            for (Slot s : slots) {
                if (!s.lens.onChip()) continue;
                boolean same = place(s.lens);
                if (same) { s.lens.tell(v, 0, spot[0], spot[1]); same = java.util.Arrays.equals(v, s.v); }
                if (!same) { s.lens.onChip(false); s.still = 0; s.asked = 0; dirty = true; }
            }
            return true;
        }
    };

    private final Living.Seen seen = new Living.Seen() {
        @Override public void seen(int number, Bitmap small) {
            if (number == 0) { dirty = true; removeCallbacks(frame); post(frame); return; }
            if (small != null && front == Backdrop.this && Ui.theme.lens) Lens.behind(small);
            if (!covered) {
                covered = true;
                live.animate().alpha(1).setDuration(Motion.on() ? 350 : 0).withEndAction(new Runnable() { @Override public void run() { whole = dirty = true; invalidate(); } });
            }
            if (whole) for (Slot s : slots) if (s.asked > 0 && number >= s.asked) s.lens.onChip(true);
        }
    };

    /** what the user made of the ground of this theme: how blurred it is and how much of it shows, in % */
    static int blur, keep = 100;

    static void wear(android.content.SharedPreferences p, Theme t) { blur = blur(p, t); keep = keep(p, t); }
    static int blur(android.content.SharedPreferences p, Theme t) { return Math.max(0, Math.min(100, p.getInt(t.key("groundBlur"), 0))); }
    static int keep(android.content.SharedPreferences p, Theme t) { return Math.max(0, Math.min(100, p.getInt(t.key("groundKeep"), 100))); }

    /** One of the two changed under the finger. */
    static void veiled() {
        Backdrop b = front;
        if (b == null) return;
        b.dirty = true;
        if (b.live == null) b.paint();
        b.invalidate();
    }

    /** The same without the chip: a small copy, its points spread around, twice; then the ground colour laid over it. */
    static Bitmap veil(Bitmap b, int blur, int keep, int bg) {
        if (blur <= 0 && keep >= 100) return b;
        int w = blur > 0 ? Math.min(b.getWidth(), 192) : b.getWidth(), h = Math.max(1, Math.round(b.getHeight() * w / (float) b.getWidth())), r = Math.round(w * 0.022f * blur / 100f);
        Bitmap s = w == b.getWidth() ? b : Bitmap.createScaledBitmap(b, w, h, true);
        int[] px = new int[w * h], to = new int[w * h];
        s.getPixels(px, 0, w, 0, 0, w, h);
        for (int i = 0; i < 4 && r > 0; i++) { spread(px, to, w, h, r); int[] q = px; px = to; to = q; int z = w; w = h; h = z; }
        for (int i = 0; i < px.length && keep < 100; i++) px[i] = Landscape.mix(bg, px[i], keep / 100f) | 0xFF000000;
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
    }

    /** Each row averaged over r points on each side, written as a column. */
    private static void spread(int[] from, int[] to, int w, int h, int r) {
        for (int y = 0; y < h; y++) {
            int a = 0, b = 0, c = 0, n = 2 * r + 1;
            for (int x = -r; x <= r; x++) { int q = from[y * w + Math.max(0, Math.min(w - 1, x))]; a += q >> 16 & 255; b += q >> 8 & 255; c += q & 255; }
            for (int x = 0; x < w; x++) {
                to[x * h + y] = 0xFF000000 | a / n << 16 | b / n << 8 | c / n;
                int in = from[y * w + Math.min(w - 1, x + r + 1)], out = from[y * w + Math.max(0, x - r)];
                a += (in >> 16 & 255) - (out >> 16 & 255); b += (in >> 8 & 255) - (out >> 8 & 255); c += (in & 255) - (out & 255);
            }
        }
    }

    /** Without the chip only the still pictures can be blurred. */
    static boolean blurs() { return Living.on() || Ui.scenery >= CHROME; }

    /** Tests: what the chip would be asked for now, the panes given over to it. */
    static Passes.State asked() {
        Backdrop b = front;
        if (b == null) return null;
        b.colours(SystemClock.uptimeMillis());
        if (b.kind == HEAVEN) b.heaven(SystemClock.uptimeMillis());
        b.whole = true;
        for (int i = 0; i <= STILL_FOR; i++) b.panes();
        for (Slot q : b.slots) if (q.still >= STILL_FOR) q.lens.onChip(true);
        return b.state();
    }

    /** The chip gave up. */
    static void fallBack() {
        Backdrop b = front;
        if (b == null || b.live == null) return;
        b.removeView(b.live);
        b.live = null;
        b.covered = b.whole = false;
        for (Slot s : b.slots) s.lens.onChip(false);
        b.slots.clear();
        b.paint();
        b.invalidate();
    }

    /** the last touches: where, from 0 to 1, and when */
    private final float[] touches = new float[Passes.TOUCHES * 2];
    private final long[] touchAt = new long[Passes.TOUCHES];
    private int touched;

    /** The screen was touched here: rings run over the ground. */
    static void touch(float x, float y) {
        Backdrop b = front;
        if (b == null || b.live == null || b.getWidth() == 0 || !b.m.prefs.getBoolean("groundTouch", false) || !b.running()) return;
        b.getLocationInWindow(b.at);
        int i = b.touched = (b.touched + 1) % Passes.TOUCHES;
        b.touches[i * 2] = (x - b.at[0]) / b.getWidth();
        b.touches[i * 2 + 1] = (y - b.at[1]) / b.getHeight();
        b.touchAt[i] = SystemClock.uptimeMillis();
    }
    private final int[] at = new int[2];

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        front = this;
        getViewTreeObserver().addOnPreDrawListener(watch);
        removeCallbacks(frame);
        post(frame);
    }
    @Override protected void onDetachedFromWindow() {
        attached = false;
        removeCallbacks(frame);
        getViewTreeObserver().removeOnPreDrawListener(watch);
        for (Slot s : slots) s.lens.onChip(false);
        slots.clear();
        if (front == this) front = null;
        super.onDetachedFromWindow();
    }

    @Override protected void onSizeChanged(int nw, int nh, int ow, int oh) {
        super.onSizeChanged(nw, nh, ow, oh);
        if (kind != DOTS || nw == 0 || nh == 0) return;
        // one point of the picture for each dot
        int d = pitch();
        size((nw + d - 1) / d, (nh + d - 1) / d);
        over.setShader(mask(d, Ui.BG));
        paint();
    }

    /** Brings the colours up to date. @return they changed */
    private boolean colours(long now) {
        int c = tint == COVER ? m.coverTint() : 0;
        if (hues == null || (tint == SKY || kind == HEAVEN) && now - huesAt > (kind == HEAVEN ? 20_000 : 60_000) || kind == HEAVEN && huesOf != m.lastWeather || c != cover) {
            before = shown();
            huesOf = m.lastWeather;
            hues = hues(kind, tint, Ui.theme, Ui.ACCENT, Ui.isLight, m.lastWeather, c);
            // from one cover to the next the colours glide
            blend = (tint == COVER || kind == HEAVEN) && before != null && Motion.on() && (kind != HEAVEN || whole) ? 0 : 1;
            huesAt = now;
            cover = c;
            return true;
        }
        if (blend < 1) blend = Math.min(1, blend + (kind == HEAVEN ? 0.02f : 0.05f));
        return false;
    }

    private void paint() {
        colours(SystemClock.uptimeMillis());
        if (kind == METAL && Ui.theme.metal && this == front) Metal.light(t * 0.012f % 1);
        if (drawn(kind)) {
            // the glass wants a copy: the chip's will come, this one for the first moments
            if (this == front && Ui.theme.lens && Living.on()) Lens.behind(veil(picture(W * 2, H * 2, kind, shown(), Ui.BG, Ui.TEXT, Ui.isLight), 0, keep, Ui.BG));
            return;
        }
        if (kind >= CHROME) {
            pic = veil(still(m, kind, tint, shown(), Ui.BG, Ui.theme, Ui.isLight, false), blur, keep, Ui.BG);
            if (this == front && Ui.theme.lens) Lens.behind(Bitmap.createScaledBitmap(pic, W, H, true));
            return;
        }
        paint(px, w, h, kind, shown(), Ui.BG, Ui.isLight, t);
        pic.setPixels(px, 0, w, 0, 0, w, h);
        // the panes keep the picture they were given: each time a new one
        if (this == front && bends(kind) && Ui.theme.lens) Lens.behind(veil(Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888), 0, keep, Ui.BG));
    }

    /** The colours at this moment. */
    private int[] shown() {
        if (hues == null || blend >= 1 || before == null) return hues;
        int[] h = new int[hues.length];
        for (int i = 0; i < h.length; i++) h[i] = Landscape.mix(before[i * before.length / h.length], hues[i], blend);
        return h;
    }

    @Override protected void onDraw(Canvas c) {
        if (whole || Living.pretend) return;
        if (drawn(kind)) Wall.draw(c, getWidth(), getHeight(), kind, shown(), Ui.BG, Ui.TEXT, Ui.isLight, t);
        else drawSmall(c);
        if (over.getShader() != null) c.drawRect(0, 0, getWidth(), getHeight(), over);
        if (kind < CHROME && keep < 100) c.drawColor(Landscape.alpha(Ui.BG | 0xFF000000, 1 - keep / 100f));
    }

    private void drawSmall(Canvas c) {
        if (kind == DOTS) { int d = pitch(); box.set(0, 0, w * d, h * d); } else box.set(0, 0, getWidth(), getHeight());
        c.drawBitmap(pic, null, box, p);
    }

    // ------------------------------------------------------------------ colours

    private static final int[] RAINBOW = { 0xFFE0A04A, 0xFFD6467E, 0xFF7A4DF0, 0xFF2F7DF2, 0xFF22BFC4, 0xFF35B57A, 0xFF7A4DF0, 0xFFD6467E, 0xFFE0A04A };

    /** The colours to run through, for this kind of picture. */
    static int[] hues(int kind, int tint, Theme t, int accent, boolean light, Weather w, int cover) {
        if (tint == COVER && cover != 0) { tint = ACCENT; accent = cover; }
        Theme.Palette own = t.palette(light);
        if (kind >= CHROME) return fresh(kind, tint, t, own, accent, light, w);
        if (tint == ACCENT) {
            int far = light ? 0xFFFFFFFF : 0xFF303040;
            if (kind == METAL || kind == LEAVES) return matter(kind, accent, 1, t, light);
            if (kind == DOTS || kind == GRID) return new int[] { accent };
            int[] h = new int[6];
            for (int i = 0; i < 6; i++) h[i] = kind == MESH ? sunk(Landscape.mix(accent, far, 0.5f + 0.5f * (float) Math.sin(i * 2.2f)), t, light) : Landscape.mix(accent, far, 0.45f * (0.5f + 0.5f * (float) Math.sin(i * 2.2f)));
            return h;
        }
        if (tint == SKY) {
            int[] h = sky(w);
            if (kind == METAL || kind == LEAVES) return matter(kind, kind == METAL ? h[1] : h[5], 1, t, light);
            for (int i = 0; i < h.length; i++) if (kind == DOTS || kind == GRID) h[i] = Landscape.mix(h[i], light ? 0xFF000000 : 0xFFFFFFFF, 0.35f); else if (kind == MESH) h[i] = sunk(h[i], t, light);
            return h;
        }
        if (kind == DOTS) return new int[] { own.text };
        if (t.mine == null) accent = own.accent;
        if (kind == GRID) return new int[] { accent, own.second };
        if (kind == METAL || kind == LEAVES) return matter(kind, 0, 0, t, light);
        if (kind == SHAPES && t.mesh == null) return new int[] { accent, own.second, own.text3 };
        int[] h = kind == RIBBON ? RAINBOW : t.mesh != null ? light ? t.meshLight : t.mesh : new int[] { 0xFF12384F, 0xFF1E6E82, 0xFF5B3A6E, 0xFFC96B4A, 0xFF16264D, 0xFFE8B27A };
        if (t.tone.none) return h;
        int[] q = new int[h.length];
        for (int i = 0; i < q.length; i++) q[i] = t.tone.vivid(h[i]);
        return q;
    }

    /** The sky now: top, middle, low, water, hill, near the sun. */
    private static int[] sky(Weather w) {
        Calendar c = Calendar.getInstance();
        float hour = c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f, rise = 7.5f, set = 19.5f;
        if (w != null && w.rise != null && w.set != null && w.rise.length > 0 && w.set.length > 0) { rise = w.rise[0]; set = w.set[0]; }
        int[] s = Landscape.colours(hour, rise, set, w == null ? 0 : w.code);
        return new int[] { s[Landscape.TOP], s[Landscape.MID], s[Landscape.LOW], s[Landscape.WATER], s[Landscape.HILL], Landscape.mix(s[Landscape.LOW], s[Landscape.DISC], 0.4f) };
    }

    /** colours of the grounds from CHROME on, dark then light, when the theme isn't made for them */
    private static final int[][] NATURAL = {
            { 0xFF6E7BFF, 0xFFB06BE8, 0xFFFF8FB0, 0xFFFFC98A, 0xFF8FE8D0, 0xFF5AA8FF }, { 0xFFAEB8FF, 0xFFE0B4FF, 0xFFFFC4D6, 0xFFFFE2B8, 0xFFBDF5E6, 0xFFA9D4FF },
            { 0xFFFF2B2B, 0xFFFFE3B8, 0xFFFF9A3C }, { 0xFFD8332E, 0xFFF0A33A, 0xFF6F86A8 },
            { 0xFF07384A, 0xFF0E6E80, 0xFFA8FFF0 }, { 0xFF2FA9BE, 0xFF8FE0E4, 0xFFFFFFFF },
            null, null,
            { 0xFF39F0A0, 0xFF7A5CFF, 0xFF1A3A6E }, { 0xFF7FE3BE, 0xFFB9A8F5, 0xFFBFD4F2 },
            { 0xFFFFD400, 0xFFF4F4F2 }, { 0xFFFFC800, 0xFF17181A },
            { 0xFF1F4538, 0xFFE8C48E }, { 0xFFD3DBCB, 0xFFA87C46 },
            { 0xFFFFB45E, 0xFFE0603A, 0xFFD88FA0 }, { 0xFFFFCF96, 0xFFF2A07E, 0xFFF5C6C0 },
            null, null,
            { 0xFF8A5428, 0xFF2E170B }, { 0xFFC99459, 0xFF7C4A22 },
            { 0xFFDCEBFF, 0xFF14467F }, { 0xFF1C4E8C, 0xFFFFFFFF },
            { 0xFF3DF5C4, 0xFFFF9A2E }, { 0xFF1E2A20, 0xFF1E2A20 },
            { 0xFFF2F3EF, 0xFFFFE9C4 }, { 0xFFFFFFFF, 0xFFFFFFFF },
            { 0xFFFF3D9A, 0xFF2FE0FF, 0xFF8A5CFF }, { 0xFFFF6FB5, 0xFF5CC9F2, 0xFFA98BFF },
            { 0xFFC98A4E, 0xFF8A5A34, 0xFFFFE3AE }, { 0xFFD9AC74, 0xFFA9743F, 0xFFFFFFFF },
            { 0xFF7DF9D8, 0xFFFFC45E }, { 0xFF0D6E66, 0xFFB45A00 },
            { 0xFF8CCBEA, 0xFFFF7A1A, 0xFFFFF2DC }, { 0xFF7FB4D6, 0xFFF07A2A, 0xFFFFFFFF },
            { 0xFFB45CFF, 0xFF35D07F, 0xFFFFD02E, 0xFFE8ECF2 }, { 0xFF8A35E0, 0xFF12924F, 0xFFC98A00, 0xFF20242C },
            { 0xFF00A79D, 0xFF1D3F8F, 0xFFE5322D, 0xFFF4F5F6 }, { 0xFF00A79D, 0xFF24489C, 0xFFE5322D, 0xFF24272B },
            { 0xFFFFD23E, 0xFFFF4F8B, 0xFF5B3FD6, 0xFF8C86B8 }, { 0xFFFFB52E, 0xFFFF7FA8, 0xFF8FA6F2, 0xFF6A6690 },
            { 0xFFFF3B22, 0xFFFF8A2A, 0xFFF2EFEA }, { 0xFFD8301A, 0xFFF08A3A, 0xFF1A1A1C },
            { 0xFF3CFFD0, 0xFF7A3DFF }, { 0xFF5B21E6, 0xFF00A383 },
            { 0xFFFF4B3E, 0xFF4FA3FF, 0xFFDDE3EA }, { 0xFFCF2A1E, 0xFF1F62C4, 0xFF2A3038 },
            { 0xFF5CC8FF, 0xFF4CF0A0, 0xFF2A5CFF }, { 0xFF1E7FE0, 0xFF10A060, 0xFF8FB8FF },
            { 0xFFC9CBCE, 0xFFC8AC74, 0xFF7A5232 }, { 0xFFB9B9B5, 0xFFB39A6B, 0xFFC79A64 },
            { 0xFFE2382B, 0xFFF07A1E, 0xFFF2C431, 0xFFEDE6D6, 0xFFFF3B2A }, { 0xFFD9362A, 0xFFE8731C, 0xFFECBB2A, 0xFFFBF7EE, 0xFFE0301F },
            { 0xFF14406E, 0xFFE6EDF2, 0xFFD8203A }, { 0xFF1E3A78, 0xFFFFFFFF, 0xFFC8102E },
            { 0xFFE8101F, 0xFFF5F6FA, 0xFFD5D8DE }, { 0xFFD5001C, 0xFF1A1B1F, 0xFFC4C8CE },
            { 0xFFF4F8FF, 0xFF9DB8D8, 0xFFC4CCD6 }, { 0xFFFFFFFF, 0xFF8FA3BC, 0xFFD6DBE2 },
            { 0xFFFFC21A, 0xFFFFF0B8, 0xFFC9CDD4 }, { 0xFFD79A00, 0xFFFFE9A8, 0xFF8E939C },
            { 0xFF7FE0FF, 0xFF4C9BFF, 0xFFFFB95C }, { 0xFF0B5CAD, 0xFF8EC2F2, 0xFFE08A1E },
            { 0xFF2D3760, 0xFF12173A, 0xFFFFB52E, 0xFF0C1024 }, { 0xFFAEBFE6, 0xFF3D4F97, 0xFFF2A21C, 0xFF23283A } };

    /** The grounds drawn with the colours of the instruments; wood, leather, sand and the sky keep theirs. */
    static boolean follows(int kind) {
        return kind >= CHROME && kind != CHROME && kind != QUILT && kind != LAMPS && kind != HEAVEN && kind != WOOD && kind != DUST && kind != SHOW && kind != ORBIT;
    }

    private static int[] fresh(int kind, int tint, Theme t, Theme.Palette own, int accent, boolean light, Weather w) {
        if (kind == HEAVEN) {
            int[] q = Heaven.hues(w, light);
            for (int i = 0; i < q.length; i++) q[i] = tint == ACCENT ? Landscape.mix(q[i], Landscape.mix(accent, light ? 0xFFFFFFFF : 0xFF000000, light ? 0.45f : 0.55f), i == 3 ? 0.2f : 0.45f) : t.tone.vivid(q[i]);
            return q;
        }
        // the stripe is of the accent the user chose
        if (kind == FIBRE && tint == OWN && accent != own.accent) return new int[] { accent, own.text };
        if (tint == OWN) {
            if (kind == RELIEF) return new int[] { own.text, t.mine == null ? own.accent : accent };
            int[] h = t.scenery == kind && t.mesh != null ? light ? t.meshLight : t.mesh : NATURAL[(kind - CHROME) * 2 + (light ? 1 : 0)], q = new int[h.length];
            for (int i = 0; i < q.length; i++) { int to = (follows(kind) || kind == ORBIT && i == 0) && t.tone.none ? t.follow(h[i], light) : h[i]; q[i] = to != h[i] ? to : t.tone.vivid(h[i]); }
            return q;
        }
        int[] s = tint == SKY ? sky(w) : null;
        int a = s == null ? accent : s[0], b = s == null ? Landscape.mix(accent, light ? 0xFFFFFFFF : own.text, 0.55f) : s[2], c = s == null ? Landscape.mix(accent, own.bg, 0.45f) : s[5];
        if (kind == RELIEF) return new int[] { s == null ? accent : Landscape.mix(b, own.text, 0.4f), a };
        if (kind == WATER) return light ? new int[] { Landscape.mix(a, 0xFFFFFFFF, 0.25f), Landscape.mix(a, 0xFFFFFFFF, 0.62f), 0xFFFFFFFF }
                : new int[] { Landscape.mix(a, 0xFF000000, 0.72f), Landscape.mix(a, 0xFF000000, 0.45f), Landscape.mix(a, 0xFFFFFFFF, 0.60f) };
        if (kind == CHROME) return new int[] { a, b, c, a, c, b };
        if (kind == FIBRE) return new int[] { a, own.text };
        if (kind == QUILT) return light ? new int[] { Landscape.mix(a, 0xFFFFFFFF, 0.74f), Landscape.mix(a, 0xFF000000, 0.15f) } : new int[] { Landscape.mix(a, 0xFF000000, 0.62f), Landscape.mix(a, 0xFFFFFFFF, 0.35f) };
        // two shades of one matter
        if (kind == WOOD) return light ? new int[] { Landscape.mix(a, 0xFFFFFFFF, 0.42f), Landscape.mix(a, 0xFF000000, 0.30f) } : new int[] { Landscape.mix(a, 0xFF000000, 0.40f), Landscape.mix(a, 0xFF000000, 0.80f) };
        // lines of one colour, on a sheet of the other
        if (kind == PLAN) return light ? new int[] { Landscape.mix(a, 0xFF000000, 0.35f), 0xFFFFFFFF } : new int[] { Landscape.mix(a, 0xFFFFFFFF, 0.72f), Landscape.mix(a, 0xFF000000, 0.55f) };
        if (kind == LANES) return new int[] { own.text, b };
        if (kind == SEGMENT || kind == HEADUP) return light ? new int[] { Landscape.mix(a, 0xFF000000, 0.45f), Landscape.mix(b, 0xFF000000, 0.60f) } : new int[] { a, b };
        if (kind == NIGHT) return new int[] { b, a, light ? 0xFFFFFFFF : 0xFFFFF2DC };
        if (kind == TELEMETRY) return light ? new int[] { Landscape.mix(a, 0xFF000000, 0.2f), Landscape.mix(b, 0xFF000000, 0.35f), Landscape.mix(c, 0xFF000000, 0.2f), own.text } : new int[] { a, b, Landscape.mix(c, 0xFFFFFFFF, 0.25f), own.text };
        if (kind == LIVERY) return new int[] { a, c, b, own.text };
        if (kind == PIXELS) return new int[] { b, a, c, Landscape.mix(c, own.text, 0.4f) };
        if (kind == BOOST) return new int[] { a, b, own.text };
        if (kind == SPECTRUM) return light ? new int[] { Landscape.mix(a, 0xFF000000, 0.35f), Landscape.mix(b, 0xFF000000, 0.60f) } : new int[] { a, b };
        if (kind == DYNO) return new int[] { a, s == null ? own.text2 : b, own.text };
        if (kind == FLOW) return new int[] { a, b, a };
        // the metal and the oak keep their matter, what is lit takes the colour
        if (kind == ALU) return new int[] { NATURAL[(ALU - CHROME) * 2 + (light ? 1 : 0)][0], a, Landscape.mix(NATURAL[(ALU - CHROME) * 2 + (light ? 1 : 0)][2], a, 0.35f) };
        if (kind == STEPS) return new int[] { Landscape.mix(a, 0xFF000000, 0.25f), a, b, own.text, a };
        if (kind == DIAL) return light ? new int[] { Landscape.mix(a, 0xFF000000, 0.35f), 0xFFFFFFFF, own.second } : new int[] { Landscape.mix(a, 0xFF000000, 0.55f), own.text, own.second };
        // the car keeps its paint, the Earth its ground
        if (kind == SHOW) return new int[] { Landscape.mix(a, 0xFFFFFFFF, 0.45f), a, NATURAL[(SHOW - CHROME) * 2 + (light ? 1 : 0)][2] };
        if (kind == CELLS) return new int[] { a, Landscape.mix(a, 0xFFFFFFFF, 0.65f), NATURAL[(CELLS - CHROME) * 2 + (light ? 1 : 0)][2] };
        if (kind == ORBIT) return new int[] { a, s == null ? NATURAL[(ORBIT - CHROME) * 2 + (light ? 1 : 0)][1] : b, NATURAL[(ORBIT - CHROME) * 2 + (light ? 1 : 0)][2] };
        if (kind == PLATES) { int[] h = NATURAL[(PLATES - CHROME) * 2 + (light ? 1 : 0)]; return new int[] { h[0], h[1], a, h[3] }; }
        if (kind == TACHO) return new int[] { a, own.text, NATURAL[(TACHO - CHROME) * 2 + (light ? 1 : 0)][2] };
        return new int[] { a, b, c };
    }

    /** The picture of the assets for this ground, in these colours: when the chip doesn't draw. */
    private static Bitmap still(android.content.Context c, int kind, int tint, int[] hues, int bg, Theme t, boolean light, boolean small) {
        // the small ones of the settings are shown again and again as themes are tried
        String key = kind == HEAVEN ? null : (small ? "s" : "") + kind + ":" + light + ":" + (tint != OWN ? java.util.Arrays.hashCode(hues) + ":" + bg : t.tone.none && t.mine == null ? "" : t.id + t.tone.key + t.mine);
        Bitmap b = key == null || !small ? null : SMALL.get(key);
        if (b == null) { b = drawnStill(c, kind, tint, hues, bg, t, light, small); if (key != null && small) SMALL.put(key, b); }
        return b;
    }
    private static final android.util.LruCache<String, Bitmap> SMALL = new android.util.LruCache<>(80);

    private static Bitmap drawnStill(android.content.Context c, int kind, int tint, int[] hues, int bg, Theme t, boolean light, boolean small) {
        if (kind == HEAVEN) return Heaven.still(hues);
        Bitmap b = null;
        try {
            java.io.InputStream in = c.getAssets().open("shaders/" + Passes.SCENES[kind] + (light ? "-light" : "-dark") + ".jpg");
            try {
                android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                o.inMutable = true;
                if (small) o.inSampleSize = 2;
                b = android.graphics.BitmapFactory.decodeStream(in, null, o);
            } finally { in.close(); }
        } catch (java.io.IOException ignored) { }
        if (b == null) { b = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888); b.eraseColor(bg); return b; }
        boolean follow = tint == OWN && t.mine != null && (follows(kind) && t.tone.none || kind == FIBRE);
        if (tint == OWN && t.tone.none && !follow) return b;
        int n = b.getWidth(), m = b.getHeight();
        int[] px = new int[n * m];
        b.getPixels(px, 0, n, 0, 0, n, m);
        int[] known = tint == OWN ? new int[32768] : null;
        for (int i = 0; i < px.length; i++) {
            int q = px[i];
            if (tint == OWN) {
                // worked out once for each group of near colours, and laid on as a difference: no steps between them
                int at = (q >> 19 & 31) << 10 | (q >> 11 & 31) << 5 | q >> 3 & 31, near = 0xFF000000 | (q & 0xF8F8F8) + 0x040404, to = known[at];
                if (to == 0) known[at] = to = (follow ? t.washed(near, light) : t.tone.ground(near, light)) | 0xFF000000;
                px[i] = 0xFF000000 | byteOf((q >> 16 & 255) + (to >> 16 & 255) - (near >> 16 & 255)) << 16 | byteOf((q >> 8 & 255) + (to >> 8 & 255) - (near >> 8 & 255)) << 8 | byteOf((q & 255) + (to & 255) - (near & 255));
                continue;
            }
            float y = ((q >> 16 & 255) * 0.30f + (q >> 8 & 255) * 0.59f + (q & 255) * 0.11f) / 255;
            px[i] = light ? Landscape.mix(hues[0], bg, Math.min(1, y * 1.05f)) : Landscape.mix(bg, y > 0.7f ? 0xFFFFFFFF : hues[1 % hues.length], Math.min(1, y * 1.2f));
        }
        b.setPixels(px, 0, n, 0, 0, n, m);
        return b;
    }

    private static int byteOf(int v) { return v < 0 ? 0 : v > 255 ? 255 : v; }

    /** The metal, or the light of the window and the shade of the leaves, with a breath of this colour. */
    private static int[] matter(int kind, int c, float much, Theme t, boolean light) {
        if (kind == METAL) return new int[] { Landscape.mix(t.tone.on(light ? 0xFFB4BEC7 : 0xFF97A3AD), c, 0.42f * much) };
        return new int[] { Landscape.mix(t.tone.on(light ? 0xFFFFF9EC : 0xFFFFC48A), c, (light ? 0.30f : 0.60f) * much), t.tone.on(0xFF3B2A1C) };
    }

    /** A colour that fills the screen: dark or pale enough to read over it. */
    private static int sunk(int c, Theme t, boolean light) {
        float y = ((c >> 16 & 255) * 0.30f + (c >> 8 & 255) * 0.59f + (c & 255) * 0.11f) / 255;
        return light ? Landscape.mix(c, 0xFFFFFFFF, Math.max(0.30f, 0.85f - y)) : Landscape.mix(c, t.palette(false).bg, Math.max(0, Math.min(0.7f, 1 - 0.36f / Math.max(0.01f, y))));
    }

    private static int along(int[] h, float q) {
        if (h.length == 1) return h[0];
        q = (q - (float) Math.floor(q)) * (h.length - 1);
        int i = (int) q;
        return Landscape.mix(h[i], h[i + 1], q - i);
    }

    // ------------------------------------------------------------------ the pictures worked out here

    private static void paint(int[] px, int w, int h, int kind, int[] hues, int bg, boolean light, float t) {
        if (kind == MESH) mesh(px, w, h, hues, bg, light, t); else if (kind == DOTS) dots(px, w, h, hues, bg, light, t);
        else if (kind == METAL) metal(px, w, h, hues, bg, light, t); else ribbon(px, w, h, hues, bg, light, t);
    }

    /** Folds of polished steel sliding over each other: broad dull bands, each with a narrow bright one. */
    private static void metal(int[] px, int w, int h, int[] hues, int bg, boolean light, float t) {
        int[] ramp = new int[256];
        for (int i = 0; i < 256; i++) {
            float a = i / 255f;
            ramp[i] = light ? a < 0.6f ? Landscape.mix(Landscape.mix(hues[0], bg, 0.25f), bg, a / 0.6f) : Landscape.mix(bg, 0xFFFFFFFF, (a - 0.6f) / 0.4f)
                    : a < 0.6f ? Landscape.mix(bg, Landscape.mix(bg, hues[0], 0.42f), a / 0.6f) : Landscape.mix(Landscape.mix(bg, hues[0], 0.42f), Landscape.mix(hues[0], 0xFFFFFFFF, 0.25f), (a - 0.6f) / 0.4f);
        }
        for (int j = 0; j < h; j++) {
            float v = j / (float) h;
            for (int i = 0; i < w; i++) {
                float u = 1.78f * i / w;
                float q = u * 0.80f + v * 0.62f + 0.20f * (float) Math.sin(v * 3.3f + t * 0.10f + 1.4f * (float) Math.sin(u * 2.1f - t * 0.06f)) + 0.09f * (float) Math.sin(u * 5.7f - v * 2.6f + t * 0.08f);
                float wide = 0.5f + 0.5f * (float) Math.sin(q * 7.2f), edge = 0.5f + 0.5f * (float) Math.sin(q * 7.2f + 0.95f);
                edge *= edge; edge *= edge; edge *= edge; edge *= edge;
                float a = 0.60f * wide * wide * (0.65f + 0.35f * (float) Math.sin(q * 2.9f + 0.6f)) + 0.55f * edge * (0.55f + 0.45f * (float) Math.sin(u * 2.6f - v * 3.4f + t * 0.05f));
                px[j * w + i] = ramp[clip(Math.round(a * 255))];
            }
        }
    }

    private static void ribbon(int[] px, int w, int h, int[] hues, int bg, boolean light, float t) {
        float br = bg >> 16 & 255, bgG = bg >> 8 & 255, bb = bg & 255, most = light ? 0.34f : 0.62f;
        // a list that doesn't end as it began: there and back
        if (hues[0] != hues[hues.length - 1]) { int n = hues.length; int[] two = new int[n * 2 - 1]; for (int i = 0; i < two.length; i++) two[i] = hues[i < n ? i : 2 * n - 2 - i]; hues = two; }
        for (int x = 0; x < w; x++) {
            float u = x / (float) w;
            // two slow swells make the line; its foot spreads on one side, then on the other
            float mid = 0.50f + 0.24f * (float) Math.sin(u * 5.1f + t * 0.16f) + 0.08f * (float) Math.sin(u * 9.7f - t * 0.11f + 1);
            float side = (float) Math.sin(u * 4.2f - t * 0.13f + 0.5f), ends = 0.35f + 0.65f * (float) Math.sin(Math.PI * Math.min(1, Math.max(0, 0.05f + u * 0.9f)));
            int c = along(hues, u * 0.62f + t * 0.008f);
            float r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
            for (int y = 0; y < h; y++) {
                float d = y / (float) h - mid, core = d / 0.030f, veil = d / (d * side > 0 ? 0.10f + 0.26f * Math.abs(side) : 0.09f);
                float a = ends * most * Math.min(1, 0.75f / (1 + core * core) + 0.62f / (1 + veil * veil * veil * veil + veil * veil));
                px[y * w + x] = 0xFF000000 | Math.round(br + (r - br) * a) << 16 | Math.round(bgG + (g - bgG) * a) << 8 | Math.round(bb + (b - bb) * a);
            }
        }
    }

    /** Pools of colour drifting around, their borders bent as by a slow stream, with a few folds of light. */
    private static void mesh(int[] px, int w, int h, int[] hues, int bg, boolean light, float t) {
        int n = hues.length;
        float[] x = new float[n], y = new float[n], r = new float[n], g = new float[n], b = new float[n];
        for (int i = 0; i < n; i++) {
            x[i] = 1.78f * (0.5f + 0.52f * (float) Math.sin(i * 2.4f + 0.6f + t * (0.050f + 0.011f * i)));
            y[i] = 0.5f + 0.50f * (float) Math.cos(i * 1.9f + 1.1f - t * (0.043f + 0.009f * (n - i)));
            r[i] = hues[i] >> 16 & 255; g[i] = hues[i] >> 8 & 255; b[i] = hues[i] & 255;
        }
        float br = bg >> 16 & 255, bgG = bg >> 8 & 255, bb = bg & 255;
        for (int j = 0; j < h; j++) {
            float v0 = j / (float) h;
            for (int i = 0; i < w; i++) {
                float u0 = 1.78f * i / w;
                float u = u0 + 0.16f * (float) Math.sin(v0 * 5.3f + t * 0.11f + u0 * 1.7f), v = v0 + 0.13f * (float) Math.sin(u0 * 4.1f - t * 0.09f + v0 * 2.3f);
                float all = 0, cr = 0, cg = 0, cb = 0;
                for (int k = 0; k < n; k++) {
                    float dx = u - x[k], dy = v - y[k], d = dx * dx + dy * dy + 0.012f, q = 1 / (d * d);
                    all += q; cr += r[k] * q; cg += g[k] * q; cb += b[k] * q;
                }
                float fold = (float) Math.sin(u * 5.2f + v * 7.4f + 1.4f * (float) Math.sin(u * 2.3f - v * 3.1f + t * 0.07f) + t * 0.05f);
                fold = 1 + (light ? 0.05f : 0.20f) * fold * Math.abs(fold);
                float a = light ? 0.90f : 0.86f;
                int R = Math.round(br + (cr / all * fold - br) * a), G = Math.round(bgG + (cg / all * fold - bgG) * a), B = Math.round(bb + (cb / all * fold - bb) * a);
                px[j * w + i] = 0xFF000000 | clip(R) << 16 | clip(G) << 8 | clip(B);
            }
        }
    }

    private static int clip(int v) { return v < 0 ? 0 : v > 255 ? 255 : v; }

    /** How bright each dot is: two slow swells crossing. */
    private static void dots(int[] px, int w, int h, int[] hues, int bg, boolean light, float t) {
        float k = 45f / h;
        for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) {
            float x = i * k, y = j * k;
            float a = (float) Math.sin(x * 0.105f + 1.9f * (float) Math.sin(y * 0.085f + t * 0.10f) - t * 0.22f), b = (float) Math.sin(y * 0.16f - x * 0.05f + t * 0.17f);
            float q = Math.max(0, 0.5f + 0.38f * a + 0.22f * b);
            px[j * w + i] = Landscape.mix(bg, along(hues, 0.98f * j / h), (light ? 0.10f : 0.09f) + (light ? 0.42f : 0.62f) * q * q);
        }
    }

    // ------------------------------------------------------------------ over the picture

    private static int pitch() { return Math.max(6, Ui.u(14)); }

    /** The ground colour with one round hole. */
    private static BitmapShader mask(int d, int bg) {
        Bitmap b = Bitmap.createBitmap(d, d, Bitmap.Config.ARGB_8888);
        b.eraseColor(bg);
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        q.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR));
        new Canvas(b).drawCircle(d / 2f, d / 2f, d * 0.135f, q);
        return new BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
    }

    /** A breath of grain: without it slow gradients show steps. */
    private static BitmapShader grain() {
        int n = 96;
        int[] q = new int[n * n];
        Random r = new Random(5);
        for (int i = 0; i < q.length; i++) { float g = (r.nextFloat() + r.nextFloat() - 1) * 7; q[i] = Math.round(Math.abs(g)) << 24 | (g > 0 ? 0xFFFFFF : 0); }
        return new BitmapShader(Bitmap.createBitmap(q, n, n, Bitmap.Config.ARGB_8888), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
    }

    /** The small pictures of the settings are made one after the other once the page is there, and only those that are seen. Tests: at once. */
    static boolean atOnce;
    private static final java.util.ArrayDeque<Runnable> wanted = new java.util.ArrayDeque<>();
    private static final android.os.Handler later = new android.os.Handler(android.os.Looper.getMainLooper());
    private static final Runnable next = new Runnable() { @Override public void run() {
        Runnable r = wanted.poll();
        if (r != null) r.run();
        // the screen and the finger have their turn between two
        if (!wanted.isEmpty()) later.postDelayed(this, 12);
    } };
    static void soon(Runnable r) {
        if (atOnce) { r.run(); return; }
        wanted.add(r);
        later.removeCallbacks(next);
        later.postDelayed(next, 12);
    }

    /** A still one for the settings. Never asked of the chip: thirty shaders to prepare at once held the whole unit for seconds. */
    static Bitmap picture(android.content.Context c, int w, int h, int kind, int tint, Theme t, int[] hues, int bg, int ink, boolean light) {
        android.content.SharedPreferences p = c.getSharedPreferences("noir", android.content.Context.MODE_PRIVATE);
        int blur = blur(p, t), keep = keep(p, t);
        return veil(kind >= CHROME ? still(c, kind, tint, hues, bg, t, light, true) : picture(w, h, kind, hues, bg, ink, light), blur, keep, bg);
    }
    private static Bitmap picture(int w, int h, int kind, int[] hues, int bg, int ink, boolean light) {
        if (soft(kind)) {
            int[] px = new int[W * H];
            paint(px, W, H, kind, hues, bg, light, BEGIN);
            return Bitmap.createBitmap(px, W, H, Bitmap.Config.ARGB_8888);
        }
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        if (drawn(kind)) { Wall.draw(c, w, h, kind, hues, bg, ink, light, BEGIN); return b; }
        int d = Math.max(4, h / 22), pw = (w + d - 1) / d, ph = (h + d - 1) / d;
        int[] px = new int[pw * ph];
        paint(px, pw, ph, kind, hues, bg, light, BEGIN);
        b.eraseColor(bg);
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int i = 0; i < px.length; i++) { q.setColor(px[i]); c.drawCircle((i % pw + 0.5f) * d, (i / pw + 0.5f) * d, d * 0.17f, q); }
        return b;
    }
}
