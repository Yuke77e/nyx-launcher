package dev.noir.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Windows laid over whatever is on screen, CarPlay included, dressed as the theme is: warnings, short messages, and what they share with the volume and the doors. */
final class Over {
    private Over() { }

    static final Handler ui = new Handler(Looper.getMainLooper());
    private static View shown;
    private static final Runnable drop = new Runnable() { @Override public void run() { hide(); } };

    static boolean allowed(Context c) {
        if (Build.VERSION.SDK_INT < 23) return true;
        try { return (Boolean) Class.forName("android.provider.Settings").getMethod("canDrawOverlays", Context.class).invoke(null, c.getApplicationContext()); }
        catch (Exception e) { return false; }
    }

    // ---- windows

    static WindowManager.LayoutParams at(int w, int h, int gravity, int x, int y, int flags) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h, Build.VERSION.SDK_INT >= 26 ? 2038 : WindowManager.LayoutParams.TYPE_PHONE,
                flags | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT);
        p.gravity = gravity;
        p.x = x;
        p.y = y;
        return p;
    }

    static boolean put(View v, WindowManager.LayoutParams p) {
        try { ((WindowManager) v.getContext().getSystemService(Context.WINDOW_SERVICE)).addView(v, p); return true; }
        catch (RuntimeException e) { return false; }
    }

    static void take(View v) {
        if (v != null) try { ((WindowManager) v.getContext().getSystemService(Context.WINDOW_SERVICE)).removeViewImmediate(v); } catch (RuntimeException ignored) { }
    }

    // ---- what they stand on

    /** The card of the theme when it is not known what is behind: hardly anything shows through. */
    static Pane card(float radius) {
        Theme t = Ui.theme;
        boolean l = Ui.isLight;
        Pane p;
        if (t.metal) p = new Metal(l ? 0xFFF6F8F9 : 0xFF2B3036, l ? 0xFFD9DFE3 : 0xFF14171A, true, l, radius);
        else if (t == Theme.MERCURE) p = l ? new Pane(0xF5FBFBFD, 0xEEE4E6EE, 0xFFFFFFFF, 0x669C96D8, radius) : new Pane(0xF01B1B22, 0xF508080B, 0xC8E3E0FF, 0x66FFB3C4, radius);
        else if (t == Theme.LAGON) p = l ? new Pane(0xF5F8FEFE, 0xEED9F1F2, 0xFFFFFFFF, 0x66FFFFFF, radius) : new Pane(0xEE11404E, 0xF405202A, 0xB8E4FFFB, 0x33E4FFFB, radius);
        else if (t == Theme.APEX) p = (l ? new Pane(0xFFFFFFFF, 0xFFEFF0F2, 0xFFFFFFFF, 0x3314161A, radius) : new Pane(0xFA1A1C21, 0xFC0A0B0D, 0x4DFFFFFF, 0x24FFFFFF, radius)).trim(Pane.TAB, l ? 0xFFFFC800 : 0xFFFFD400);
        else if (t == Theme.SELLERIE) p = (l ? new Pane(0xFFFFFCF6, 0xFFF5ECDD, 0xFFC9A26C, 0xFF9A7040, radius) : new Pane(0xFC12251E, 0xFC060D0A, 0xE6E8C48E, 0x80A57B47, radius)).trim(Pane.INNER, l ? 0x3D9A7040 : 0x2EE8C48E);
        else if (t == Theme.COCON) p = (l ? new Pane(0xFFFFFCF6, 0xFFFAEFE1, 0, 0, radius) : new Pane(0xFC432F29, 0xFC2C201C, 0, 0, radius)).trim(Pane.STITCH, l ? 0x66B0683E : 0x4DFFCB92);
        else if (t == Theme.HERITAGE) p = (l ? new Pane(0xFFFCF6E8, 0xFFEDE2C9, 0, 0, radius) : new Pane(0xFC211C19, 0xFC0B0908, 0, 0, radius)).trim(Pane.CHROME, l ? 0xFFFFFFFF : 0xFFF1EEE6, l ? 0xFF8D8778 : 0xFF6A655C);
        else if (t == Theme.ATELIER) p = (l ? new Pane(0xFFFBFCFE, 0xFFFBFCFE, 0, 0, radius) : new Pane(0xFF10396A, 0xFF10396A, 0, 0, radius)).trim(Pane.CROSS, l ? 0xB31C4E8C : 0xBFDCEBFF);
        else if (t == Theme.DIGITAL) p = (l ? new Pane(0xFFD7DFCC, 0xFFC3CDB7, 0, 0, radius) : new Pane(0xFC0C1815, 0xFC040A08, 0, 0, radius)).trim(Pane.SHOCK, l ? 0xB31E2A20 : 0xB33DF5C4, l ? 0xFF2A302B : 0xFF1B2422);
        else if (t == Theme.AUTOROUTE) p = l ? new Pane(0xFFFFFFFF, 0xFFF7F8F8, 0, 0, radius).trim(Pane.SIGN, 0xFF1B1D1F) : new Pane(0xFF124CAB, 0xFF0D3F93, 0, 0, radius).trim(Pane.SIGN, 0xFFFFFFFF);
        else if (t == Theme.TOKYO) p = l ? new Pane(0xFFFFFCFF, 0xFFF3EDFB, 0, 0, radius).trim(Pane.NEON, 0xFFE0468F, 0xFF2F9CCB) : new Pane(0xFA1B1336, 0xFC0B0819, 0, 0, radius).trim(Pane.NEON, 0xFFFF4FA3, 0xFF35DDFF);
        else if (t == Theme.RALLYE) p = (l ? new Pane(0xFFFDF8EE, 0xFFF1E6D2, 0x4D6B4A24, 0x4D6B4A24, radius) : new Pane(0xFC2B2018, 0xFC140E0A, 0x4DFFE3AE, 0x26FFE3AE, radius)).trim(Pane.RIVETS, l ? 0xFFFFFFFF : 0xFFC9BBA6, l ? 0xFF9A8A70 : 0xFF584C3E);
        else if (t == Theme.PROJECTION) p = (l ? new Pane(0xFAFFFFFF, 0xFAFFFFFF, 0, 0, radius) : new Pane(0xF2030807, 0xF2030807, 0, 0, radius)).trim(Pane.BRACKETS, l ? 0xD90D6E66 : 0xCC7DF9D8);
        else if (t == Theme.ENDURANCE) p = (l ? new Pane(0xFFFAFCFE, 0xFFEDF3F8, 0x4D1D6A96, 0x4D1D6A96, radius) : new Pane(0xFC141E2C, 0xFC080C13, 0x598CCBEA, 0x268CCBEA, radius)).trim(Pane.RACE, l ? 0xFF7FB4D6 : 0xFF8CCBEA, 0xFFFF7A1A);
        else if (t == Theme.STAND) p = (l ? new Pane(0xFFFFFFFF, 0xFFFAFBFC, 0x3814171C, 0x3814171C, radius) : new Pane(0xFC14171D, 0xFC0B0D11, 0x3DE8ECF2, 0x3DE8ECF2, radius)).trim(Pane.SECTORS, l ? 0xFF8A35E0 : 0xFFB45CFF, l ? 0xFF12924F : 0xFF35D07F);
        else if (t == Theme.DTM) p = (l ? new Pane(0xFFFBFCFC, 0xFFE2E6E9, 0xFFFFFFFF, 0x4D15181B, radius) : new Pane(0xFC343A40, 0xFC191C1F, 0x66FFFFFF, 0x1FFFFFFF, radius)).trim(Pane.BANDS, l ? 0xFF00A79D : 0xFF00C2B8, l ? 0xFFD42A22 : 0xFFF0443A);
        else if (t == Theme.ARCADE) p = (l ? new Pane(0xFFFFFAFF, 0xFFF6EEFB, 0, 0, radius) : new Pane(0xFF1E1346, 0xFF150C34, 0, 0, radius)).trim(Pane.PIXEL, l ? 0xFF6A4FC0 : 0xFF6E52D8, l ? 0xFFFF7FA8 : 0xFFFF4F8B);
        else if (t == Theme.TURBO) p = (l ? new Pane(0xFFFFFFFF, 0xFFF1EFEC, 0x331A1918, 0x331A1918, radius) : new Pane(0xFC1A1A1C, 0xFC090909, 0x38F6F3EE, 0x1AF6F3EE, radius)).trim(Pane.GAUGE, l ? 0xFF8A857E : 0xFF8F8A84, l ? 0xFFD8301A : 0xFFFF3B22);
        else if (t == Theme.FLUO) p = (l ? new Pane(0xFFFFFFFF, 0xFFEFECFB, 0, 0, radius) : new Pane(0xFC1B1436, 0xFC0A0716, 0, 0, radius)).trim(Pane.BLOCK, l ? 0xFF00C9A0 : 0xFF3CFFD0, l ? 0xFF4300D6 : 0xFF5200FF);
        else if (t == Theme.BANC) p = (l ? new Pane(0xFFFFFEFB, 0xFFFBF9F4, 0, 0, radius) : new Pane(0xFC191D22, 0xFC101317, 0, 0, radius)).trim(Pane.GRAPH, l ? 0x802A3038 : 0x8CDDE3EA, l ? 0xFFCF2A1E : 0xFFFF4B3E);
        else if (t == Theme.ELECTRIQUE) p = (l ? new Pane(0xFAFFFFFF, 0xF5F6F9FD, 0xFFFFFFFF, 0x1F0E1722, radius) : new Pane(0xF5121924, 0xFA080B11, 0x29FFFFFF, 0x12FFFFFF, radius)).trim(Pane.GLOWLINE, l ? 0xFF1E7FE0 : 0xFF5CC8FF, l ? 0xFF10A060 : 0xFF4CF0A0);
        else if (t == Theme.SHOWROOM) p = (l ? new Pane(0xFFFFFFFF, 0xFFF2F3F5, 0, 0, radius) : new Pane(0xFC15181D, 0xFC090A0C, 0, 0, radius)).trim(Pane.GLEAM, l ? 0xFF14171C : 0xFFF4F8FF, l ? 0x3314171C : 0x4DC4CCD6);
        else if (t == Theme.HEXAGONE) p = (l ? new Pane(0xFFFCFCFA, 0xFFEFEFEC, 0, 0, radius) : new Pane(0xFC19191B, 0xFC0A0A0B, 0, 0, radius)).trim(Pane.CUT, l ? 0xFFB98200 : 0xFFFFC21A, l ? 0x6617160F : 0x4DFFFFFF);
        else if (t == Theme.ORBITE) p = (l ? new Pane(0xFFFFFFFF, 0xFFF0F5FB, 0x3D0B5CAD, 0x3D0B5CAD, radius) : new Pane(0xFC0D1728, 0xFC050912, 0x409FD8FF, 0x1F9FD8FF, radius)).trim(Pane.TRACK, l ? 0xFF0B5CAD : 0xFF7FE0FF, l ? 0xFF0B5CAD : 0xFFFFFFFF);
        else if (t == Theme.CONSOLE) p = (l ? new Pane(0xFFEFF4FF, 0xFFD3DEF6, 0, 0, radius) : new Pane(0xFC2A345F, 0xFC161C38, 0, 0, radius)).trim(Pane.PLATE, l ? 0xFFFFFFFF : 0xFF8393CC, l ? 0xFF3D4F97 : 0xFF090C1C);
        else if (t == Theme.HIFI) p = (l ? new Pane(0xFFFCFBF9, 0xFFEDEBE6, 0, 0, radius) : new Pane(0xFC2A2A29, 0xFC141413, 0, 0, radius)).trim(Pane.BEVEL, l ? 0xFFFFFFFF : 0xFFB9B6AF, l ? 0xFF9B978E : 0xFF45433F);
        else if (t == Theme.STUDIO) p = (l ? new Pane(0xFFF8F4EB, 0xFFEBE5D9, 0x47302A20, 0x47302A20, radius) : new Pane(0xFC24211E, 0xFC161513, 0x40F4EDDD, 0x1FF4EDDD, radius)).trim(Pane.SILK, l ? 0x8C302A20 : 0x80F4EDDD);
        else if (t == Theme.MONTRE) p = (l ? new Pane(0xFFFFFFFF, 0xFFF3F4F3, 0, 0, radius) : new Pane(0xFA102746, 0xFC060E1B, 0, 0, radius)).trim(Pane.BEZEL, l ? 0xFF1E3A78 : 0xFFB9CBDD, l ? 0xFF1E3A78 : 0xFFF2F7FB);
        else if (t == Theme.COCKPIT) p = (l ? new Pane(0xFFFFFFFF, 0xFFF2F3F5, 0x3315171B, 0x3315171B, radius) : new Pane(0xFC181A1F, 0xFC08090B, 0x33F7F8FB, 0x17F7F8FB, radius)).trim(Pane.ARC, l ? 0xFF8F959E : 0xFFE3E6EB, l ? 0xFFD5001C : 0xFFFF2A38);
        else if (t.lens) p = l ? new Pane(0xF2FAFCFD, 0xEBE3ECF1, 0xFFFFFFFF, 0x66FFFFFF, radius) : new Pane(0xEB22313E, 0xF20E161E, 0xB8FFFFFF, 0x33FFFFFF, radius);
        else if (t.glass) p = l ? new Pane(0xFAFFFFFF, 0xF5F1F1F6, 0xFFFFFFFF, 0x24101020, radius) : new Pane(0xF531313C, 0xFA141419, 0x5CFFFFFF, 0x1AFFFFFF, radius);
        else if (t.dots) p = l ? new Pane(0xFFF8F8F6, 0xFFF8F8F6, 0x33000000, 0x33000000, radius) : new Pane(0xFF0A0A0A, 0xFF0A0A0A, 0x47FFFFFF, 0x47FFFFFF, radius);
        else if (t == Theme.GALET) p = l ? new Pane(0xFFF4F7EA, 0xFFF4F7EA, 0, 0, radius) : new Pane(0xFF262C22, 0xFF262C22, 0, 0, radius);
        else if (t == Theme.CARBONE) p = (l ? new Pane(0xFFFAFAFA, 0xFFFAFAFA, 0xFFC6C6C6, 0xFFC6C6C6, radius) : new Pane(0xFF1C1C1C, 0xFF1C1C1C, 0xFF484848, 0xFF484848, radius)).corners(l ? 0xFF6F6F6F : 0xFF9A9A9A);
        else if (t == Theme.PAPIER) p = l ? new Pane(0xFFFFFCF4, 0xFFFAF3E4, 0xFFFFFFFF, 0x407A5A38, radius) : new Pane(0xFF342B22, 0xFF281F19, 0x40FFE2BC, 0x14FFE2BC, radius);
        else if (t == Theme.SILLAGE) p = l ? new Pane(0xFFFCFBF9, 0xFFF0EDE9, 0xFFFFFFFF, 0x33201010, radius) : new Pane(0xF7191B21, 0xFA090A0D, 0x42FFFFFF, 0x73FF4A3C, radius);
        else if (t == Theme.ZINC) p = l ? new Pane(0xFFFFFFFF, 0xFFFFFFFF, 0xFFDEDEE2, 0xFFDEDEE2, radius) : new Pane(0xFF0C0C0E, 0xFF0C0C0E, 0xFF303034, 0xFF303034, radius);
        else p = l ? new Pane(0xFFFFFFFF, 0xFFFFFFFF, 0xFFD8D8D6, 0xFFD8D8D6, radius) : new Pane(0xFF000000, 0xFF000000, 0xFF333333, 0xFF333333, radius);
        return p.toned(t, l).lines(t.stroke);
    }

    /** how far the shadow of a card goes around it */
    static int reach() { return Ui.u(30); }

    /** A card and its shadow, which has reach() on each side for itself. */
    static final class Ground extends Drawable {
        private final Pane card;
        private final float radius;
        private Bitmap shade;
        private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG), grain = new Paint();
        private final RectF r = new RectF();
        private int edge, wide;

        Ground(float radius) {
            this.radius = radius;
            card = card(radius);
            if (Ui.theme == Theme.PAPIER) grain.setShader(Wall.paper(Ui.isLight, 0x7A5A38));
        }

        /** With a line of this colour around it. */
        Ground edge(int colour, int width) { edge = colour; wide = width; return this; }

        @Override protected void onBoundsChange(android.graphics.Rect b) {
            int m = reach(), w = b.width(), h = b.height();
            if (w <= 2 * m || h <= 2 * m) return;
            card.setBounds(b.left + m, b.top + m, b.right - m, b.bottom - m);
            // drawn small: it is all blur
            int k = 4;
            shade = Bitmap.createBitmap(w / k + 1, h / k + 1, Bitmap.Config.ARGB_8888);
            Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
            q.setColor(Ui.theme == Theme.PAPIER && Ui.isLight ? 0x804A2E16 : Ui.isLight ? 0x5C101418 : 0xB0000000);
            q.setMaskFilter(new BlurMaskFilter(Math.max(1, m * 0.42f / k), BlurMaskFilter.Blur.NORMAL));
            float in = m * 0.92f / k, down = m * 0.22f / k;
            new Canvas(shade).drawRoundRect(new RectF(in, in + down, (float) w / k - in, (float) h / k - in + down), radius / k, radius / k, q);
        }

        @Override public void draw(Canvas c) {
            if (shade != null) { r.set(getBounds()); c.drawBitmap(shade, null, r, p); }
            card.draw(c);
            r.set(card.getBounds());
            if (grain.getShader() != null) c.drawRoundRect(r, radius, radius, grain);
            if (edge != 0) {
                Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
                q.setStyle(Paint.Style.STROKE);
                q.setStrokeWidth(wide);
                q.setColor(edge);
                r.inset(wide / 2f, wide / 2f);
                c.drawRoundRect(r, radius, radius, q);
            }
        }

        @Override public void setAlpha(int a) { card.setAlpha(a); p.setAlpha(a); }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // ---- warnings and messages

    /** what must be seen, on this theme's ground */
    static int alarm() { return Ui.isLight ? 0xFFC3202C : 0xFFFF4A55; }

    /** A triangle with a mark in it. */
    private static final class Sign extends View {
        private final int colour;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path t = new Path();
        Sign(Context c, int colour) { super(c); this.colour = colour; }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), thick = w * 0.075f, r = Ui.theme.roundness() == 0 ? 0 : w * 0.10f;
            p.setColor(colour);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(thick);
            p.setPathEffect(r == 0 ? null : new android.graphics.CornerPathEffect(r));
            t.reset();
            t.moveTo(w * 0.5f, h * 0.10f);
            t.lineTo(w * 0.94f, h * 0.88f);
            t.lineTo(w * 0.06f, h * 0.88f);
            t.close();
            c.drawPath(t, p);
            p.setPathEffect(null);
            p.setStrokeCap(r == 0 ? Paint.Cap.BUTT : Paint.Cap.ROUND);
            c.drawLine(w * 0.5f, h * 0.40f, w * 0.5f, h * 0.61f, p);
            p.setStyle(Paint.Style.FILL);
            c.drawCircle(w * 0.5f, h * 0.74f, thick * 0.62f, p);
        }
    }

    /** A warning as this theme writes it, with room for its shadow around. */
    static LinearLayout notice(Context c, String title, String detail, boolean serious) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        Ground g = new Ground(Math.min(Ui.cardRadius(), Ui.u(40)));
        if (serious) g.edge(alarm(), Math.max(2, Ui.u(2.5f)));
        row.setBackground(g);
        int m = reach();
        row.setPadding(m + Ui.u(34), m + Ui.u(22), m + Ui.u(44), m + Ui.u(22));
        if (serious) {
            LinearLayout.LayoutParams s = new LinearLayout.LayoutParams(Ui.u(58), Ui.u(58));
            s.rightMargin = Ui.u(26);
            row.addView(new Sign(c, alarm()), s);
        }
        LinearLayout words = new LinearLayout(c);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(c, Ui.semibold, 28, Ui.TEXT);
        t.setText(title);
        words.addView(t, new LinearLayout.LayoutParams(-2, -2));
        TextView d = Ui.text(c, Ui.regular, 20, Ui.TEXT_2);
        d.setText(detail);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = Ui.u(8);
        words.addView(d, lp);
        row.addView(words);
        return row;
    }

    /** One line that stays: what is still so. */
    static LinearLayout reminder(Context c, String words) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(new Ground(Math.min(Ui.u(Ui.theme.pillRadius()), Ui.u(30))));
        int m = reach();
        row.setPadding(m + Ui.u(22), m + Ui.u(13), m + Ui.u(28), m + Ui.u(13));
        LinearLayout.LayoutParams s = new LinearLayout.LayoutParams(Ui.u(32), Ui.u(32));
        s.rightMargin = Ui.u(16);
        row.addView(new Sign(c, alarm()), s);
        TextView t = Ui.snug(c, Ui.medium, 21, Ui.TEXT);
        t.setText(words);
        t.setSingleLine(true);
        row.addView(t);
        return row;
    }

    /** main thread; false when the unit does not let it through. A touch removes it. */
    static boolean show(Context context, String title, String detail) { return show(context, title, detail, true, 30_000); }

    static boolean show(Context context, String title, String detail, boolean serious, long time) {
        if (!allowed(context)) return false;
        Context c = context.getApplicationContext();
        Ui.init(c);
        hide();
        View v = notice(c, title, detail, serious);
        v.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View q) { hide(); } });
        if (!put(v, at(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 0, 0, WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN))) return false;
        shown = v;
        ui.postDelayed(drop, time);
        return true;
    }

    static void hide() {
        ui.removeCallbacks(drop);
        take(shown);
        shown = null;
    }

    private static View said;
    private static final Runnable hush = new Runnable() {
        @Override public void run() {
            final View v = said;
            said = null;
            if (v == null) return;
            v.animate().alpha(0).setDuration(Motion.on() ? 180 : 0).withEndAction(new Runnable() { @Override public void run() {
                if (v.getParent() instanceof android.view.ViewGroup) ((android.view.ViewGroup) v.getParent()).removeView(v); } }).start();
        } };

    /** A few words at the foot of Nyx's own screen. */
    static void say(MainActivity m, String words) {
        android.widget.FrameLayout window = (android.widget.FrameLayout) m.findViewById(android.R.id.content);
        if (said != null && said.getParent() == window) window.removeView(said);
        ui.removeCallbacks(hush);
        TextView t = Ui.snug(m, Ui.medium, 20, Ui.TEXT);
        t.setText(words);
        t.setMaxLines(2);
        t.setGravity(Gravity.CENTER);
        int e = reach();
        t.setMaxWidth(Ui.u(760) + 2 * e);
        t.setBackground(new Ground(Math.min(Ui.u(Ui.theme.pillRadius()), Ui.u(30))));
        t.setPadding(e + Ui.u(32), e + Ui.u(17), e + Ui.u(32), e + Ui.u(17));
        android.widget.FrameLayout.LayoutParams p = new android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        p.bottomMargin = Ui.u(10);
        window.addView(t, p);
        said = t;
        Motion.pop(t);
        ui.postDelayed(hush, 1800 + 45L * words.length());
    }
}
