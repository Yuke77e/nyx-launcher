package dev.noir.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/** The window that shows what is open, drawn as the theme is, in place of the unit's. */
final class OverDoors {
    private OverDoors() { }

    static final int THEME = 0, UNIT = 1, NONE = 2;
    static final String[] LOOKS = { "Du thème", "Du poste", "Non" }, PLACES = { "À gauche", "Au centre", "À droite" }, TIMES = { "5 s", "10 s", "Tant que c'est ouvert" }, THEN = { "Un rappel", "Rien" };
    private static final int[] STAYS = { 5000, 10_000, 0 };
    static final String[] NAMES = { "Porte avant gauche", "Porte avant droite", "Porte arrière gauche", "Porte arrière droite", "Coffre", "Capot" };

    private static SharedPreferences prefs;
    private static Context app;
    private static Board board;
    private static final boolean[] was = new boolean[6];
    /** Nyx shows the doors itself for now */
    static boolean elsewhere;
    private static final Runnable drop = new Runnable() { @Override public void run() { shrink(); } };
    /** the line that stays while something is open, once the window has gone */
    private static View line;
    private static String lineSays;

    static void start(Context c) {
        if (app != null) return;
        app = c.getApplicationContext();
        prefs = app.getSharedPreferences("noir", Context.MODE_PRIVATE);
    }

    static int look(SharedPreferences p) { return Math.max(0, Math.min(2, p.getInt("doorsLook", THEME))); }

    /** The unit's own window must keep quiet. */
    static boolean replaces(Context c, SharedPreferences p) { return look(p) == NONE || look(p) == THEME && Over.allowed(c); }

    /** The car says which are open; main thread. */
    static void heard(boolean[] open) {
        boolean more = false, any = false, less = false;
        for (int i = 0; i < 6; i++) { more |= open[i] && !was[i]; less |= !open[i] && was[i]; any |= open[i]; was[i] = open[i]; }
        if (app == null || !more && !less) return;
        if (board != null) {
            board.set(open);
            Over.ui.removeCallbacks(drop);
            // all shut: time to see it
            if (!any) Over.ui.postDelayed(drop, 1100); else stay();
            return;
        }
        if (!more) { if (line != null) remind(); return; }
        if (elsewhere || look(prefs) != THEME || !Over.allowed(app)) return;
        if (!show(app, open)) remind();
    }

    /** Nyx came to the front, or left it: its own 3D car shows what is open, elsewhere the line does. */
    static void moved() {
        if (elsewhere) close(); else if (board == null) remind();
    }

    private static boolean open() { for (boolean b : was) if (b) return true; return false; }

    /** From the window to the line. */
    private static void shrink() {
        close();
        remind();
    }

    /** Puts the line, or changes what it says, or takes it away when all is shut. */
    private static void remind() {
        if (app == null || !open() || elsewhere || look(prefs) != THEME || prefs.getInt("doorsThen", 0) != 0 || !Over.allowed(app)) { unline(); return; }
        String w = words(was);
        if (line != null && w.equals(lineSays)) return;
        unline();
        Ui.init(app);
        View v = Over.reminder(app, w);
        v.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View q) { unline(); } });
        int side = prefs.getInt("doorsAt", 1), g = side == 0 ? Gravity.LEFT : side == 2 ? Gravity.RIGHT : Gravity.CENTER_HORIZONTAL;
        if (!Over.put(v, Over.at(-2, -2, g | Gravity.TOP, 0, 0, WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN))) return;
        line = v;
        lineSays = w;
    }

    private static void unline() {
        Over.take(line);
        line = null;
        lineSays = null;
    }

    private static void stay() {
        int t = STAYS[Math.max(0, Math.min(2, prefs.getInt("doorsTime", 1)))];
        Over.ui.removeCallbacks(drop);
        if (t > 0) Over.ui.postDelayed(drop, t);
    }

    static boolean show(Context c, boolean[] open) {
        Ui.init(c);
        close();
        Board b = new Board(c.getApplicationContext(), open);
        b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { shrink(); } });
        int side = prefs.getInt("doorsAt", 1), g = side == 0 ? Gravity.LEFT : side == 2 ? Gravity.RIGHT : Gravity.CENTER_HORIZONTAL;
        if (!Over.put(b, Over.at(b.w, b.h, g | Gravity.CENTER_VERTICAL, side == 1 ? 0 : Ui.u(4), 0, WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN))) return false;
        board = b;
        b.arrive(side - 1);
        stay();
        return true;
    }

    static boolean visible() { return board != null; }

    private static int hot() { return Ui.theme.tone.grey ? Ui.TEXT : Ui.ACCENT; }

    /** Paints the car beforehand, so that the window opens at once. */
    static void warm() {
        if (app == null || look(prefs) != THEME) return;
        final Theme t = Ui.theme;
        final boolean light = Ui.isLight;
        final int hot = hot();
        Thread w = new Thread("doors") { @Override public void run() { Board.car(app, t, light, hot); } };
        w.setPriority(Thread.MIN_PRIORITY);
        w.start();
    }

    /** One door, then the tailgate, then all shut. */
    static void sample(Context c) {
        boolean[] o = new boolean[6];
        o[0] = true;
        if (!show(c, o)) return;
        final Board b = board;
        for (int i = 1; i <= 2; i++) {
            final int k = i;
            Over.ui.postDelayed(new Runnable() { @Override public void run() {
                if (board != b) return;
                b.set(new boolean[] { k == 1, false, false, false, k == 1, false });
                if (k == 2) { Over.ui.removeCallbacks(drop); Over.ui.postDelayed(drop, 1100); }
            } }, i * 1900);
        }
    }

    static void close() {
        Over.ui.removeCallbacks(drop);
        unline();
        final Board b = board;
        board = null;
        if (b == null) return;
        if (!Motion.on()) { Over.take(b); return; }
        b.animate().alpha(0).scaleX(0.96f).scaleY(0.96f).setDuration(200).setInterpolator(Motion.EASE).withEndAction(new Runnable() { @Override public void run() { Over.take(b); } }).start();
    }

    /** What is written under the car. */
    static String words(boolean[] open) {
        int n = 0, doors = 0;
        String s = "";
        for (int i = 0; i < 6; i++) if (open[i]) { n++; if (i < 4) doors++; s = NAMES[i]; }
        if (n == 0) return "Tout est fermé";
        if (n == 1) return s;
        if (doors == n) return n + " portes ouvertes";
        if (doors == 0) return "Coffre et capot";
        if (n == 2) { for (int i = 0; i < 4; i++) if (open[i]) s = NAMES[i]; return s + (open[4] ? ", coffre" : ", capot"); }
        return n + " ouvertures";
    }

    // ---- the window

    static final class Board extends View {
        final int w, h;
        private final Theme t = Ui.theme;
        private final boolean light = Ui.isLight;
        private final Over.Ground ground;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), q = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF card = new RectF();
        final float[] at = new float[6], speed = new float[6], xy = new float[2];
        private final boolean[] to = new boolean[6];
        private final CarTop car;
        private final float cx, cy, size;
        private final int hot;
        private long last;
        private String words;

        Board(Context c, boolean[] open) {
            super(c);
            int m = Over.reach();
            w = Ui.u(400) + 2 * m;
            h = Ui.u(550) + 2 * m;
            card.set(m, m, w - m, h - m);
            ground = new Over.Ground(Math.min(Ui.cardRadius(), Ui.u(56)));
            ground.setBounds(0, 0, w, h);
            size = Ui.u(452) / (float) CarTop.H;
            cx = w / 2f;
            cy = card.top + Ui.u(18) + Ui.u(452) / 2f;
            hot = hot();
            car = car(c, t, light, hot);
            set(open);
            if (!Motion.on()) for (int i = 0; i < 6; i++) at[i] = to[i] ? 1 : 0;
        }

        private static CarTop kept;
        private static String keptAs;

        /** The car as this theme paints it; kept, since it takes a moment. */
        static synchronized CarTop car(Context c, Theme t, boolean light, int hot) {
            String as = t.id + light + hot + t.tone.key;
            if (kept == null || !as.equals(keptAs)) { kept = paint(c, t, light, hot); keptAs = as; }
            return kept;
        }

        private static CarTop paint(Context c, Theme t, boolean light, int hot) {
            switch (t.id) {
                case "aurore": case "metal": return new CarTop(c, CarTop.REAL, 0xFFB8BEC8, 0xFF101216, hot);
                case "verre": return new CarTop(c, CarTop.GLASS, light ? 0xFF2B4354 : 0xFFEAF4FA, 0xFF000000, hot);
                case "trame": return new CarTop(c, CarTop.DOTS, 0, 0, 0);
                case "galet": return new CarTop(c, CarTop.TONES, light ? 0xFFC9D8B4 : 0xFF59664B, light ? 0xFF5B6A4A : 0xFF1C2217, hot);
                case "carbone": return new CarTop(c, CarTop.LINES, light ? 0xFF525252 : 0xFFC6C6C6, light ? 0xFFF1F1F1 : 0xFF181818, hot);
                case "papier": return new CarTop(c, CarTop.PAPER, light ? t.tone.ground(0xFFFFFDF8, true) : t.tone.on(0xFFD9C8AE), light ? t.tone.on(0xFF9C8468) : t.tone.on(0xFF4A3B2D), hot);
                default: return new CarTop(c, CarTop.LINES, light ? 0xFF3A3A3A : 0xFFE4E4E4, light ? 0xFFFFFFFF : 0xFF050505, hot);
            }
        }

        void set(boolean[] open) {
            System.arraycopy(open, 0, to, 0, 6);
            words = OverDoors.words(to);
            last = 0;
            invalidate();
        }

        void arrive(int side) {
            if (!Motion.on()) return;
            setAlpha(0);
            setScaleX(0.94f);
            setScaleY(0.94f);
            setTranslationX(side * Ui.u(60));
            animate().alpha(1).scaleX(1).scaleY(1).translationX(0).setDuration(Motion.time(300)).setInterpolator(Motion.move()).start();
        }

        /** Each swings to where it goes, with some weight. */
        private boolean move() {
            long now = SystemClock.uptimeMillis();
            float dt = last == 0 ? 0.016f : Math.min(0.05f, (now - last) / 1000f);
            last = now;
            boolean moves = false, springs = Motion.style >= Motion.SPRINGY;
            for (int i = 0; i < 6; i++) {
                float end = to[i] ? 1 : 0;
                if (at[i] == end) continue;
                if (!Motion.on()) { at[i] = end; continue; }
                for (int k = 0; k < 4; k++) { speed[i] += ((end - at[i]) * 90 - speed[i] * (springs ? 11.5f : 18)) * dt / 4; at[i] += speed[i] * dt / 4; }
                if (Math.abs(end - at[i]) < 0.004f && Math.abs(speed[i]) < 0.02f || end == 0 && at[i] < 0) { at[i] = end; speed[i] = 0; } else moves = true;
            }
            return moves;
        }

        @Override protected void onDraw(Canvas c) {
            boolean moves = move();
            ground.draw(c);
            if (t == Theme.CARBONE) plan(c);
            if (t.dots) dots(c);
            else {
                if (t != Theme.PAPIER && t != Theme.GALET && t != Theme.CARBONE && t != Theme.ZINC) glow(c);
                car.draw(c, cx, cy, size, at);
            }
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setTypeface(Ui.medium);
            p.setTextSize(Ui.u(23 * t.size * t.body()));
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(Ui.TEXT);
            while (p.measureText(words) > card.width() - Ui.u(40)) p.setTextSize(p.getTextSize() * 0.95f);
            c.drawText(words, cx, card.bottom - Ui.u(35), p);
            if (moves) postInvalidateOnAnimation();
        }

        /** The light of the cabin falling where it is open. */
        private void glow(Canvas c) {
            for (int i = 0; i < 6; i++) {
                if (at[i] <= 0.02f) continue;
                CarTop.spot(i, at[i], cx, cy, size, xy);
                float r = Ui.u(i < 4 ? 98 : 112), a = Math.min(1, at[i]) * (light ? 0.26f : t == Theme.NYX ? 0.42f : 0.50f);
                int col = t == Theme.AURORE && i % 2 == 1 ? Ui.SECOND : hot;
                q.setShader(new RadialGradient(xy[0], xy[1], r, col & 0xFFFFFF | Math.round(a * 255) << 24, col & 0xFFFFFF, Shader.TileMode.CLAMP));
                c.save();
                c.clipRect(card);
                c.drawCircle(xy[0], xy[1], r, q);
                c.restore();
            }
            q.setShader(null);
        }

        /** Carbone: the sheet the car is drawn on, with its sizes along two sides. */
        private void plan(Canvas c) {
            float step = Ui.u(20), wide = Math.max(1, Ui.u(1)), half = CarTop.H * size * 0.466f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(Ui.TEXT & 0xFFFFFF | (light ? 0x12000000 : 0x10000000));
            for (float x = cx % step + (float) Math.ceil((card.left - cx % step) / step) * step; x < card.right; x += step) c.drawRect(x, card.top, x + wide, card.bottom, p);
            for (float y = cy % step + (float) Math.ceil((card.top - cy % step) / step) * step; y < card.bottom; y += step) c.drawRect(card.left, y, card.right, y + wide, p);
            p.setColor(Ui.TEXT_3);
            float x = card.left + Ui.u(20), top = cy - half, bottom = cy + half;
            c.drawRect(x, top, x + wide, bottom, p);
            for (int i = 0; i <= 20; i++) { float y = top + (bottom - top) * i / 20; c.drawRect(x, y, x + Ui.u(i % 10 == 0 ? 12 : i % 5 == 0 ? 8 : 5), y + wide, p); }
        }

        // ---- Trame: the same picture, read again as dots of all sizes

        private Bitmap small;
        private Canvas on;
        private int[] px;
        private static final int FINE = 3;

        private void dots(Canvas c) {
            float step = Ui.u(5.4f);
            int cols = (int) (card.width() / step) - 1, rows = (int) (Ui.u(476) / step);
            if (small == null) {
                small = Bitmap.createBitmap(cols * FINE, rows * FINE, Bitmap.Config.ARGB_8888);
                on = new Canvas(small);
                px = new int[cols * FINE * rows * FINE];
            }
            float left = cx - cols * step / 2, top = cy - rows * step / 2, k = FINE / step;
            on.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
            car.draw(on, (cx - left) * k, (cy - top) * k, size * k, at);
            small.getPixels(px, 0, cols * FINE, 0, 0, cols * FINE, rows * FINE);
            p.setStyle(Paint.Style.FILL);
            p.setShader(null);
            for (int j = 0; j < rows; j++) for (int i = 0; i < cols; i++) {
                float y = 0, of = 0, a = 0;
                for (int v = 0; v < FINE; v++) for (int u = 0; u < FINE; u++) {
                    int g = px[(j * FINE + v) * cols * FINE + i * FINE + u];
                    float b = (g >>> 24) / 255f;
                    a += b;
                    y += b * (g >> 8 & 255) / 255f;
                    of += b * (g >> 16 & 255) / 255f;
                }
                if (a < 0.6f) continue;
                y /= FINE * FINE;
                of /= a;
                float r = step * 0.48f * (float) Math.sqrt(Math.max(0.05f, Math.min(1, y * (1 + 0.25f * of))));
                p.setColor(Landscape.mix(light ? 0xFF7E7E79 : 0xFF8C8C88, hot, of));
                c.drawCircle(left + (i + 0.5f) * step, top + (j + 0.5f) * step, r, p);
            }
        }
    }
}
