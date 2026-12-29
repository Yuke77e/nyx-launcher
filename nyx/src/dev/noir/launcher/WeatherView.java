package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.util.Calendar;
import java.util.Locale;

/**
 * The weather as a landscape. On the home screen: the place, the sky, the temperature and the hours of the day; a finger along
 * the hours shows them, a tap opens the same view on the whole screen, with the days to come.
 */
final class WeatherView extends View {
    /** what the theme draws round a picture; null: nothing, or no picture */
    private Pane rim;
    private final MainActivity m;
    private final boolean full;
    private final Landscape land = Vista.of(Ui.theme, Ui.isLight, Ui.ACCENT, Ui.weatherLook);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG), p = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final Path path = new Path();
    private final long born = SystemClock.uptimeMillis();
    private final Runnable close;
    private Weather w;
    /** what is asked for: a day and an hour, or now */
    private int day;
    private float pick = -1;
    /** what is drawn, on its way there */
    private float hour = -1;
    private long touchedAt;
    private boolean settled;

    WeatherView(MainActivity m, boolean full, Runnable close) {
        super(m);
        if (land instanceof Vista) ((Vista) land).page = full;
        this.m = m;
        this.full = full;
        this.close = close;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        if (!full) { Ui.roundClip(this, Ui.cardRadius()); rim = land.clear() ? null : Ui.frame(); if (land.clear() || rim != null && rim.hold(Ui.u(200), Ui.u(200)) > 0) setBackground(Ui.card()); setForeground(Ui.edge()); }
        setContentDescription("Météo");
    }

    // ------------------------------------------------------------------ what to show

    private float nowHour() {
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f;
    }

    private boolean table() { return w != null && w.now(System.currentTimeMillis()) >= 0; }
    private int today() { return (int) (w.now(System.currentTimeMillis()) / 24); }

    private float at(float[] v, float h) {
        float q = Math.max(0, Math.min(v.length - 1, day * 24 + h));
        int i = (int) q;
        return i + 1 < v.length ? v[i] + (v[i + 1] - v[i]) * (q - i) : v[i];
    }

    private int code(float h) { return pick < 0 || !table() ? w == null ? -1 : w.code : w.hourCode[Math.max(0, Math.min(w.hourCode.length - 1, day * 24 + Math.round(Math.min(23, h))))]; }

    private float[] sun() {
        if (table() && day < w.rise.length) return new float[] { w.rise[day], w.set[day] };
        long[] t = m.sunToday();
        if (t == null) return new float[] { 7, 19 };
        Calendar c = Calendar.getInstance();
        float[] r = new float[2];
        for (int i = 0; i < 2; i++) { c.setTimeInMillis(t[i]); r[i] = c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f; }
        return r;
    }

    // ------------------------------------------------------------------ frames

    private boolean attached;

    private final Runnable frame = new Runnable() {
        @Override public void run() {
            if (!attached) return;
            boolean seen = m.resumed && (full || m.atHome()) && isShown();
            boolean moving = seen && (Motion.ambient() || !settled || rolling());
            if (moving) invalidate();
            else if (seen && ++idle % 40 == 0) invalidate();       // the time goes by all the same
            postDelayed(this, moving ? 33 : 500);
        }
    };
    private int idle;

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); attached = true; removeCallbacks(frame); post(frame); }
    @Override protected void onDetachedFromWindow() { attached = false; removeCallbacks(frame); land.free(); hour = -1; super.onDetachedFromWindow(); }

    @Override public boolean isOpaque() { return full && getAlpha() >= 1; }

    void refresh() { invalidate(); }

    /** For previews: this hour (or -1: now) of this day, at once. */
    void show(int day, float h) { this.day = day; pick = h; hour = -1; touchedAt = Long.MAX_VALUE / 2; invalidate(); }

    // ------------------------------------------------------------------ touch

    private float k;                         // one design unit
    private float hoursL, hoursR, hoursT, hoursB, daysL, daysR;
    private boolean sliding, moved;
    private float downX, downY;

    @Override public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = x; downY = y; moved = false;
                sliding = hoursR > 0 && y > hoursT && y < hoursB && x > hoursL - 20 * k && x < hoursR + 20 * k;
                if (sliding && getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                if (sliding && full) slide(x);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (Math.abs(x - downX) > 10 * k || Math.abs(y - downY) > 10 * k) moved = true;
                if (sliding && moved) slide(x);
                return true;
            case MotionEvent.ACTION_UP:
                if (sliding && (moved || full)) { touchedAt = SystemClock.uptimeMillis(); return true; }
                if (moved) return true;
                playSoundEffect(android.view.SoundEffectConstants.CLICK);
                tap(x, y);
                return true;
        }
        return true;
    }

    private void slide(float x) {
        if (w == null || !table()) return;
        pick = Math.max(0, Math.min(23.99f, (x - hoursL) / (hoursR - hoursL) * 24));
        touchedAt = SystemClock.uptimeMillis();
        settled = false;
        removeCallbacks(frame);
        post(frame);
        invalidate();
    }

    private void tap(float x, float y) {
        if (!full) { m.weatherScreen.show(); return; }
        if (y < 110 * k && x < 110 * k) { if (close != null) close.run(); return; }
        if (table() && y > hoursT && x > daysL && x < daysR) {
            int first = today(), n = w.dayMax.length - first, i = (int) ((x - daysL) / (daysR - daysL) * n) + first;
            day = Math.max(first, Math.min(w.dayMax.length - 1, i));
            pick = day == first ? -1 : hour < 0 ? 12 : Math.max(10, Math.min(15, hour));
            settled = false;
            invalidate();
        }
    }

    // ------------------------------------------------------------------ drawing

    private int ink(float a) { return land.ink[Landscape.INK] & 0xFFFFFF | Math.round(255 * a) << 24; }

    private void type(android.graphics.Typeface f, float size, int colour, Paint.Align a) {
        text.setTypeface(f); text.setTextSize(size); text.setColor(colour); text.setTextAlign(a);
    }

    /** Drawn a little smaller, then cut with "…", to the room there is. */
    private void put(Canvas c, String s, float x, float y, float room) {
        float wide = text.measureText(s);
        if (wide > room) text.setTextSize(text.getTextSize() * Math.max(0.78f, room / wide * 0.995f));
        if (text.measureText(s) > room) {
            int n = s.length();
            while (n > 1 && text.measureText(s, 0, n) + text.measureText("…") > room) n--;
            s = s.substring(0, n).trim() + "…";
        }
        if (land.shade() != 0) text.setShadowLayer(5 * k, 0, 1 * k, land.shade());
        c.drawText(s, x, y, text);
        text.clearShadowLayer();
    }

    @Override protected void onDraw(Canvas c) {
        int W = getWidth(), H = getHeight();
        if (W == 0 || H == 0) return;
        w = m.lastWeather;
        float cw = W / Ui.scale, ch = H / Ui.scale;
        boolean bars = full || cw > 250 && ch > 260;
        k = full ? Ui.scale : bars ? Math.min(W / 306f, H / 333f) : Math.min(W / (cw > 220 ? 306f : 150f), H / (ch > 220 ? 250f : 150f));
        if (!full && k > Ui.scale * 1.7f) k = Ui.scale * 1.7f;
        if (!full && pick >= 0 && SystemClock.uptimeMillis() - touchedAt > 5000) pick = -1;
        if (table() && (pick < 0 || day < today())) day = today();
        else if (!table()) { day = 0; pick = -1; }

        float to = pick < 0 ? Math.round(nowHour() * 12) / 12f : Math.round(pick * 12) / 12f;
        if (hour < 0 || !Motion.on()) hour = to;
        else { hour += (to - hour) * 0.30f; if (Math.abs(to - hour) < 0.05f) hour = to; }
        int code = code(hour);
        float[] sun = sun();
        float ground = full ? 0.68f : bars ? 0.72f : 0.97f;
        boolean soft = Motion.on();
        boolean still = hour == to;
        settled = land.set(W, H, hour, sun[0], sun[1], code, ground, still ? 1 : full ? 0.4f : 0.6f, soft) && still;
        if (!full && !c.isHardwareAccelerated()) { path.reset(); path.addRoundRect(new RectF(0, 0, W, H), Ui.cardRadius(), Ui.cardRadius(), Path.Direction.CW); c.clipPath(path); }
        // a picture stops where the frame of the theme is, not at the border of the tile
        float in = full || rim == null ? 0 : rim.hold(W, H);
        c.save();
        if (in > 0) { path.reset(); path.addRoundRect(new RectF(in, in, W - in, H - in), rim.held(in), rim.held(in), Path.Direction.CW); c.clipPath(path); }
        land.draw(c, Motion.ambient() ? (SystemClock.uptimeMillis() - born) / 1000f + 20 : 20);
        c.restore();

        boolean isDay = hour >= sun[0] && hour < sun[1];
        String city = w == null || w.city == null || w.city.isEmpty() ? "Météo" : w.city;
        String sky = w == null ? "" : Weather.describe(code, isDay);
        float temp = w == null ? Float.NaN : pick < 0 || !table() ? (float) w.temp : at(w.hourTemp, hour);
        roll.to(Float.isNaN(temp) ? "--°" : Math.round(temp) + "°");
        if (full) drawFull(c, W, H, city, sky, code, sun); else if (bars) drawTile(c, W, H, city, sky, code, isDay); else drawSmall(c, W, H, city, sky);
    }

    /** The figure on a tile: in the letters of the texts, unless the theme has figures that make it; then as wide as they may be. */
    private static android.graphics.Typeface big() { return Ui.theme.showy ? Ui.light : Ui.medium; }
    private static float figure() { return Ui.theme.showy ? 0.90f * Math.min(1, Ui.theme.figure()) : 1; }

    /** The height of the figure, a little less when the name of the town would be cut beside it. */
    private float beside(String city, float room, float tall) {
        float size = tall * figure();
        type(Ui.medium, 19 * k * 0.78f, ink(1), Paint.Align.LEFT);
        float name = text.measureText(city);
        while (size > tall * 0.72f && roll.width(size, text, big()) + name > room) size -= 2 * k;
        return size;
    }

    private void drawTile(Canvas c, int W, int H, String city, String sky, int code, boolean isDay) {
        float pad = 22 * k, right = roll.draw(c, W - pad, 76 * k, beside(city, W - 56 * k, 78 * k), text, ink(1), big());
        type(Ui.medium, 19 * k, ink(1), Paint.Align.LEFT);
        put(c, city, pad, 37 * k, right - pad - 12 * k);
        type(Ui.regular, 15 * k, ink(0.86f), Paint.Align.LEFT);
        put(c, sky, pad, 59 * k, right - pad - 12 * k);
        if (w != null && pick < 0 && w.icy()) { type(Ui.medium, 14 * k, ink(1), Paint.Align.LEFT); put(c, "Verglas possible", pad, 80 * k, right - pad - 12 * k); }
        hours(c, pad, W - pad, H - 30 * k, 34 * k, 13 * k, code, isDay);
        hoursT = H * 0.74f; hoursB = H;
    }

    private void drawSmall(Canvas c, int W, int H, String city, String sky) {
        hoursR = 0;
        if (W / k > 220) {
            float pad = 22 * k, right = roll.draw(c, W - pad, H * 0.36f + 24 * k, 62 * k * figure(), text, ink(1), big());
            type(Ui.medium, 19 * k, ink(1), Paint.Align.LEFT);
            put(c, city, pad, H * 0.36f - 4 * k, right - pad - 12 * k);
            type(Ui.regular, 15 * k, ink(0.9f), Paint.Align.LEFT);
            put(c, sky, pad, H * 0.36f + 20 * k, right - pad - 12 * k);
        } else {
            float half = roll.width(56 * k * figure(), text, big()) / 2;
            roll.draw(c, W / 2f + half, 60 * k, 54 * k * figure(), text, ink(1), big());
            type(Ui.medium, 14 * k, ink(0.92f), Paint.Align.CENTER);
            put(c, sky, W / 2f, 84 * k, W - 16 * k);
        }
    }

    private void drawFull(Canvas c, int W, int H, String city, String sky, int code, float[] sun) {
        boolean isDay = hour >= sun[0] && hour < sun[1];
        float pad = 48 * k;
        // back
        line.setColor(ink(1));
        line.setStrokeWidth(3.2f * k);
        line.setStrokeJoin(Paint.Join.ROUND);
        path.reset();
        path.moveTo(58 * k, 44 * k); path.lineTo(46 * k, 56 * k); path.lineTo(58 * k, 68 * k);
        c.drawPath(path, line);
        float left = 92 * k, right = roll.draw(c, W - pad, 158 * k, 168 * k, text, ink(1), Ui.light);
        type(Ui.medium, 34 * k, ink(1), Paint.Align.LEFT);
        put(c, city, left, 68 * k, right - left - 30 * k);
        type(Ui.regular, 22 * k, ink(0.9f), Paint.Align.LEFT);
        put(c, sky, left, 102 * k, right - left - 30 * k);
        if (w != null) {
            // what goes with this hour
            float wind = pick < 0 || !table() ? (float) w.wind : at(w.hourWind, hour);
            String s = table() ? "Pluie " + Math.round(at(w.hourRain, hour)) + " %     Vent " + Math.round(wind) + " km/h     Soleil " + hm(sun[0]) + " – " + hm(sun[1]) : "Vent " + Math.round(wind) + " km/h";
            type(Ui.medium, 17 * k, ink(0.78f), Paint.Align.LEFT);
            put(c, s, left, 136 * k, right - left - 30 * k);
            if (w.icy() && day == (table() ? today() : 0)) { type(Ui.medium, 17 * k, ink(1), Paint.Align.LEFT); put(c, "Verglas possible", left, 166 * k, right - left - 30 * k); }
        }
        hoursT = H * 0.72f; hoursB = H;
        hours(c, pad, W * 0.565f, H - 58 * k, 74 * k, 16 * k, code, isDay);
        if (table()) days(c, W * 0.61f, W - 36 * k, H);
    }

    private static String hm(float h) { int t = Math.round(h * 60); return String.format(Locale.FRANCE, "%d:%02d", t / 60 % 24, t % 60); }

    /** The 24 hours of the day: one bar each, as high as it is warm; the sun, the moon or a drop stands on the hour shown. */
    private void hours(Canvas c, float l, float r, float base, float tall, float label, int code, boolean isDay) {
        hoursL = l; hoursR = r;
        float step = (r - l) / 24, bar = step * 0.56f, x = l + step * Math.min(23.99f, hour);
        float disc = Math.min(tall * 0.36f, 17 * k);
        if (table()) {
            float lo = 99, hi = -99;
            for (int i = 0; i < 24; i++) { float v = at(w.hourTemp, i); lo = Math.min(lo, v); hi = Math.max(hi, v); }
            for (int i = 0; i < 24; i++) {
                float cx = l + step * (i + 0.5f), near = Math.min(1, Math.max(0, (Math.abs(cx - x) - disc * 0.9f) / (step * 1.2f)));
                float t = tall * (0.20f + 0.80f * (at(w.hourTemp, i) - lo) / Math.max(4, hi - lo)) * (0.10f + 0.90f * near);
                box.set(cx - bar / 2, base - t, cx + bar / 2, base);
                land.bar(c, box, cx < x);
            }
            p.setAlpha(255);
            float cy = base - Math.max(disc * 1.3f, tall * 0.5f), gx = Math.max(l + disc, Math.min(r - disc, x));
            glyph(c, gx, cy, disc, code, isDay, ink(1));
            type(Ui.medium, label * 1.12f, ink(1), Paint.Align.CENTER);
            float hw = text.measureText("23 h") / 2;
            c.drawText((int) Math.min(23, hour) + " h", Math.max(l + hw, Math.min(r - hw, x)), base - tall - 9 * k, text);
        }
        type(Ui.regular, label, ink(0.66f), Paint.Align.LEFT);
        if (table()) for (int i = 0; i < 24; i += 6) c.drawText(i + " h", l + step * i, base + label * 1.45f, text);
    }

    private static final String[] DAYS = { "", "dim", "lun", "mar", "mer", "jeu", "ven", "sam" };

    private void days(Canvas c, float l, float r, int H) {
        daysL = l; daysR = r;
        int first = today(), n = w.dayMax.length - first;
        float step = (r - l) / n, top = H * 0.755f;
        for (int i = 0; i < n; i++) {
            float cx = l + step * (i + 0.5f);
            int d = first + i;
            if (d == day) { p.setColor(ink(0.13f)); box.set(cx - step * 0.46f, top - 6 * k, cx + step * 0.46f, H - 26 * k); float round = Math.min(18 * k * land.round(), step * 0.46f); c.drawRoundRect(box, round, round, p); }
            Calendar cal = Calendar.getInstance();
            cal.add(Calendar.DAY_OF_MONTH, i);
            type(Ui.medium, 16 * k, ink(d == day ? 1 : 0.75f), Paint.Align.CENTER);
            c.drawText(i == 0 ? "auj." : DAYS[cal.get(Calendar.DAY_OF_WEEK)], cx, top + 18 * k, text);
            glyph(c, cx, top + 50 * k, 14 * k, w.dayCode[d], true, ink(1));
            type(Ui.medium, 19 * k, ink(1), Paint.Align.CENTER);
            c.drawText(Math.round(w.dayMax[d]) + "°", cx + 2 * k, top + 95 * k, text);
            type(Ui.regular, 16 * k, ink(0.62f), Paint.Align.CENTER);
            c.drawText(Math.round(w.dayMin[d]) + "°", cx + 2 * k, top + 118 * k, text);
        }
    }

    /** Sun, moon, cloud, drop, flake or flash in a circle of radius r. */
    private void glyph(Canvas c, float x, float y, float r, int code, boolean isDay, int colour) {
        p.setColor(colour);
        line.setColor(colour);
        path.reset();
        path.setFillType(Path.FillType.WINDING);       // the moon's cut-out leaves another one
        if (Landscape.snowy(code)) {
            line.setStrokeWidth(r * 0.17f);
            for (int i = 0; i < 3; i++) {
                double a = Math.PI / 3 * i + Math.PI / 6;
                float dx = (float) Math.cos(a) * r, dy = (float) Math.sin(a) * r;
                c.drawLine(x - dx, y - dy, x + dx, y + dy, line);
                for (int s = -1; s <= 1; s += 2) for (int q = -1; q <= 1; q += 2) {
                    double b = a + q * 0.75;
                    c.drawLine(x + s * dx * 0.58f, y + s * dy * 0.58f, x + s * (dx * 0.58f + (float) Math.cos(b) * r * 0.34f), y + s * (dy * 0.58f + (float) Math.sin(b) * r * 0.34f), line);
                }
            }
        } else if (Landscape.stormy(code)) {
            path.moveTo(x + r * 0.25f, y - r); path.lineTo(x - r * 0.62f, y + r * 0.15f); path.lineTo(x - r * 0.05f, y + r * 0.15f);
            path.lineTo(x - r * 0.25f, y + r); path.lineTo(x + r * 0.62f, y - r * 0.18f); path.lineTo(x + r * 0.05f, y - r * 0.18f); path.close();
            c.drawPath(path, p);
        } else if (Landscape.wet(code)) {
            path.moveTo(x, y - r * 1.05f);
            path.cubicTo(x + r * 0.25f, y - r * 0.5f, x + r * 0.78f, y - r * 0.05f, x + r * 0.78f, y + r * 0.32f);
            path.arcTo(new RectF(x - r * 0.78f, y - r * 0.46f, x + r * 0.78f, y + r * 1.10f), 0, 180);
            path.cubicTo(x - r * 0.78f, y - r * 0.05f, x - r * 0.25f, y - r * 0.5f, x, y - r * 1.05f);
            c.drawPath(path, p);
        } else if (code == 2 || code == 3 || code == 45 || code == 48) {
            if (code == 2) { p.setAlpha(150); c.drawCircle(x + r * 0.38f, y - r * 0.40f, r * 0.48f, p); p.setAlpha(255); }
            path.addCircle(x - r * 0.48f, y + r * 0.22f, r * 0.42f, Path.Direction.CW);
            path.addCircle(x + r * 0.02f, y - r * 0.06f, r * 0.56f, Path.Direction.CW);
            path.addCircle(x + r * 0.58f, y + r * 0.26f, r * 0.38f, Path.Direction.CW);
            path.addRect(x - r * 0.48f, y + r * 0.2f, x + r * 0.58f, y + r * 0.64f, Path.Direction.CW);
            c.drawPath(path, p);
        } else if (isDay) c.drawCircle(x, y, r * 0.92f, p);
        else {
            Path bite = new Path();
            path.addCircle(x, y, r * 0.92f, Path.Direction.CW);
            bite.addCircle(x + r * 0.50f, y - r * 0.34f, r * 0.78f, Path.Direction.CW);
            path.op(bite, Path.Op.DIFFERENCE);
            c.drawPath(path, p);
        }
    }

    // ------------------------------------------------------------------ the figure

    private final Roll roll = new Roll();
    { roll.shade = land.shade() == 0 ? 0 : 0x38000000; }
    private boolean rolling() { return roll.moving(); }

    /** A number whose changed digits roll: the old one leaves upwards, the new one comes from below. */
    static final class Roll {
        int shade = 0x38000000;
        private String was = "", is = "";
        private long at;
        private boolean up;
        private static final int LASTS = 420;   // times the style's pace

        void to(String s) {
            if (s.equals(is)) return;
            was = Motion.on() ? is : "";
            up = s.length() > is.length() || s.length() == is.length() && s.compareTo(is) > 0;
            is = s;
            at = was.isEmpty() ? 0 : SystemClock.uptimeMillis();
        }

        boolean moving() { return at > 0 && SystemClock.uptimeMillis() - at < Motion.time(LASTS) + 60; }

        float width(float size, Paint t, android.graphics.Typeface f) { t.setTypeface(f); t.setTextSize(size); t.setLetterSpacing(-0.03f); float w = t.measureText(is); t.setLetterSpacing(0); return w; }

        /** the i-th character from the end, or nothing */
        private static String at(String s, int i) { return i > s.length() ? "" : s.substring(s.length() - i, s.length() - i + 1); }

        /** @return where it begins, drawn up to the right edge */
        float draw(Canvas c, float right, float base, float size, Paint t, int colour, android.graphics.Typeface f) {
            t.setTypeface(f); t.setTextSize(size); t.setTextAlign(Paint.Align.LEFT); t.setLetterSpacing(-0.03f);
            if (shade != 0) t.setShadowLayer(size * 0.10f, 0, size * 0.02f, shade);
            float q = at == 0 ? 1 : Math.min(1, (SystemClock.uptimeMillis() - at) / (float) Motion.time(LASTS));
            q = Motion.EASE.getInterpolation(q);
            float x = right, go = size * 0.55f * (up ? 1 : -1);
            // from the right; each column goes from the width of its old digit to that of the new one
            int n = q >= 1 ? is.length() : Math.max(is.length(), was.length());
            for (int i = 1; i <= n; i++) {
                String d = at(is, i), o = at(was, i);
                boolean still = q >= 1 || o.equals(d);
                float dw = t.measureText(d), w = still ? dw : dw * q + t.measureText(o) * (1 - q);
                x -= w;
                if (still) { t.setColor(colour); c.drawText(d, x, base, t); continue; }
                t.setColor(colour & 0xFFFFFF | Math.round((colour >>> 24) * q) << 24);
                c.drawText(d, x, base + go * (1 - q), t);
                t.setColor(colour & 0xFFFFFF | Math.round((colour >>> 24) * Math.max(0, 1 - q * 1.6f)) << 24);
                c.drawText(o, x, base - go * q, t);
            }
            t.clearShadowLayer();
            t.setLetterSpacing(0);
            return x;
        }
    }
}
