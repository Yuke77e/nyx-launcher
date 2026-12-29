package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/**
 * The weather's landscape as a theme would draw it: its matter, its colours, its ground under the words. What it tells stays
 * the same: the hour by the light and the place of the sun, the sky by its clouds, its rain, its snow.
 */
abstract class Vista extends Landscape {
    /** what the settings offer: the theme's own, small texts and an icon, the one in natural colours */
    static final int OWN = 0, PLAIN = 1, NATURAL = 2;
    static final String[] LOOKS = { "Du thème", "Simple", "Naturel" };

    static int look(android.content.SharedPreferences p, Theme t) { return Math.max(0, Math.min(LOOKS.length - 1, p.getInt(t.key("weatherLook"), t.landscape ? OWN : PLAIN))); }

    static Landscape of(Theme t, boolean light, int accent, int look) {
        Landscape l = look == NATURAL ? new Landscape()
                : t == Theme.NYX ? new VistaLines() : t == Theme.AURORE ? new VistaSilk() : t == Theme.VERRE ? new VistaGlass() : t == Theme.TRAME ? new VistaDots()
                : t == Theme.GALET ? new VistaPebbles() : t == Theme.CARBONE ? new VistaPlot() : t == Theme.METAL ? new VistaSteel() : t == Theme.PAPIER ? new VistaPaper()
                : t == Theme.MERCURE ? new VistaChrome() : t == Theme.SILLAGE ? new VistaRoad() : t == Theme.LAGON ? new VistaReef() : t == Theme.ZINC ? new VistaLayers()
                : t == Theme.APEX ? new VistaTrack() : t == Theme.SELLERIE ? new VistaLacquer() : t == Theme.COCON ? new VistaCabin() : t == Theme.CIEL ? new VistaSky()
                : t == Theme.HERITAGE ? new VistaPoster() : t == Theme.ATELIER ? new VistaDraft() : t == Theme.DIGITAL ? new VistaBars() : t == Theme.AUTOROUTE ? new VistaMotorway()
                : t == Theme.TOKYO ? new VistaCity() : t == Theme.RALLYE ? new VistaStage() : t == Theme.PROJECTION ? new VistaWire()
                : t == Theme.ENDURANCE ? new VistaCircuit() : t == Theme.STAND ? new VistaPit() : t == Theme.DTM ? new VistaLivery() : t == Theme.ARCADE ? new VistaPixel()
                : t == Theme.TURBO ? new VistaBoost() : t == Theme.FLUO ? new VistaFluo() : t == Theme.BANC ? new VistaDyno() : t == Theme.ELECTRIQUE ? new VistaPure()
                : t == Theme.HIFI ? new VistaAlu() : t == Theme.STUDIO ? new VistaSynth() : t == Theme.MONTRE ? new VistaMoon() : t == Theme.COCKPIT ? new VistaPass()
                : t == Theme.SHOWROOM ? new VistaFloor() : t == Theme.HEXAGONE ? new VistaCells() : t == Theme.ORBITE ? new VistaLimb() : t == Theme.CONSOLE ? new VistaPlates() : new Landscape();
        if (l instanceof Vista) { ((Vista) l).light = light; ((Vista) l).accent = accent; ((Vista) l).pal = t.palette(light); }
        l.paint(t);
        return l;
    }

    boolean light;
    int accent;
    Theme.Palette pal;
    /** the whole page: what is behind the picture has to be painted too */
    boolean page;
    float day, cover;

    private Theme of;
    @Override void paint(Theme t) { over = t.tone; of = t; }
    /** A colour of the instrument it is drawn as: it follows the accent the user chose. */
    int lit(int c) { int to = of == null ? c : of.follow(c, light); return to != c ? to : over.free ? over.vivid(c) : tone(c); }

    /** Night, sunrise and sunset, day, bad weather; each: top, middle and foot of the sky, disc, far, middle and near ground, water. */
    abstract int[][] keys();

    /** The ground the words of the foot stand on. */
    int foot() { return pal.cardFilled; }

    private static float bump(float v) { return (float) Math.exp(-v * v / 1.1f); }

    @Override int[] inks() {
        int[][] of = keys();
        float d = daylight(hour, rise, set), e = Math.max(bump(hour - rise), bump(hour - set));
        int[] k = mix(mix(of[0], of[2], d), of[1], e * 0.95f);
        float bad = snowy(code) ? 0.70f : wet(code) ? 0.88f : code == 3 ? 0.80f : code == 45 || code == 48 ? 0.85f : code == 2 ? 0.18f : 0;
        if (bad > 0) k = mix(k, mix(of[0], of[3], 0.30f + 0.70f * d), bad);
        if (snowy(code)) for (int i = 4; i < 7; i++) k[i] = mix(k[i], light ? 0xFFFFFFFF : 0xFFDCE6EE, light ? 0.62f : 0.34f);
        for (int i = 0; i < k.length; i++) k[i] = tone(k[i]);
        int[] c = new int[14];
        c[TOP] = k[0]; c[MID] = k[1]; c[LOW] = k[2]; c[DISC] = k[3]; c[LIT] = k[4]; c[HILL] = k[5]; c[TREE] = k[6]; c[WATER] = k[7];
        c[SHADE] = mix(k[5], light ? 0xFFFFFFFF : 0xFF000000, 0.25f);
        c[DEEP] = mix(k[7], k[6], 0.6f);
        c[GROUND] = foot() | 0xFF000000;
        c[INK] = pal.text;
        c[CLOUD] = light ? mix(k[2], 0xFFFFFFFF, 0.72f) : mix(k[1], tone(0xFFFFFFFF), 0.30f);
        c[CLOUD2] = mix(c[CLOUD], k[1], 0.5f);
        return c;
    }

    @Override int shade() { return light ? 0 : 0x4D000000; }

    @Override void bar(Canvas c, android.graphics.RectF b, boolean gone) {
        float r = b.width() * 0.3f * round();
        p.setColor(gone ? accent : alpha(ink[INK], 0.26f));
        c.drawRoundRect(b, r, r, p);
    }

    /** On a tile the words come lower than on the page: the summit stays under them. */
    @Override float summit() { return small || w > h * 1.4f ? 0.30f : 0.235f; }

    boolean foggy() { return code == 45 || code == 48; }

    // ------------------------------------------------------------------ pictures

    /** Paints what only changes with the hour: behind the clouds, and before them. */
    abstract void back(Canvas c);
    abstract void front(Canvas c);

    @Override void paint() {
        day = daylight(hour, rise, set);
        cover = cover(code);
        place();
        back = page(back);
        Canvas c = new Canvas(back);
        c.scale(detail, detail);
        back(c);
        front = page(front);
        c = new Canvas(front);
        c.scale(detail, detail);
        front(c);
        for (int i = 0; i < 3; i++) clouds[i] = cloud(i, ink);
    }

    void sky(Canvas c) {
        p.setColor(0xFFFFFFFF);
        p.setShader(new LinearGradient(0, 0, 0, hz, new int[] { ink[TOP], ink[MID], ink[LOW] }, new float[] { 0, 0.55f, 1 }, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
    }

    void stars(Canvas c, int colour, float strength) {
        if (day >= 0.6f || cover >= 0.95f) return;
        for (int i = 0; i < shape.stars.length; i += 3) {
            p.setColor(alpha(colour, strength * shape.stars[i + 2] * (1 - day / 0.6f) * (1 - cover * 0.6f) * past(shape.stars[i + 1])));
            c.drawCircle(shape.stars[i], shape.stars[i + 1], s * (0.0014f + 0.0022f * shape.stars[i + 2]), p);
        }
    }

    void glow(Canvas c, float x, float y, float r, int colour, float a) {
        if (a <= 0) return;
        p.setColor(0xFFFFFFFF);
        p.setShader(new RadialGradient(x, y, r, new int[] { alpha(colour, a), alpha(colour, a * 0.32f), alpha(colour, 0) }, new float[] { 0.08f, 0.40f, 1 }, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, p);
        p.setShader(null);
    }

    /** Height of a skyline at a, 0 to 1; sharp: 0 waves, 1 broken lines. */
    static float ridge(float a, int seed, float sharp) {
        float v = 0, amp = 0.55f, f = 1;
        for (int i = 0; i < 4; i++) {
            float z = a * f + 10 * hash(seed, i + 40), sine = (float) Math.sin(z), broken = 1 - 4 * Math.abs(frac(z / 6.2832f + 0.25f) - 0.5f);
            v += amp * (sine + (broken - sine) * sharp);
            amp *= 0.5f;
            f *= 2.13f;
        }
        return Math.max(0, Math.min(1, 0.5f + 0.52f * v));
    }

    /** A skyline standing on base, up to tall above it, closed at the bottom. */
    Path skyline(int seed, float base, float tall, float freq, float sharp, float bottom) {
        Path o = new Path();
        float step = Math.max(2, s * 0.010f);
        o.moveTo(-step, bottom);
        for (float x = -step; x <= w + step * 2; x += step) o.lineTo(x, base - tall * ridge(x / s * freq, seed, sharp));
        o.lineTo(w + step * 2, bottom);
        o.close();
        return o;
    }

    private static float tent(float d, float r) { return (float) Math.pow(Math.max(0, 1 - (Math.sqrt(d * d + 0.0009f) - 0.03f) / r), 1.15); }

    /** A great summit and its neighbours, their tops rounded; d: how far from the great one. */
    static float massif(float d) {
        double v = 0;
        float[] a = { tent(d, 0.37f), 0.64f * tent(d - 0.50f, 0.36f), 0.52f * tent(d + 0.44f, 0.32f), 0.58f * tent(d - 1.02f, 0.40f), 0.60f * tent(d + 0.98f, 0.40f) };
        for (float q : a) v += Math.pow(q, 5);
        return (float) Math.pow(v, 0.2);
    }

    Path massif(float peak, float base, float tall, float wide, float bottom) {
        Path o = new Path();
        float step = Math.max(2, s * 0.008f);
        o.moveTo(-step, bottom);
        for (float x = -step; x <= w + step * 2; x += step) o.lineTo(x, base - tall * massif((x - peak) / s / wide));
        o.lineTo(w + step * 2, bottom);
        o.close();
        return o;
    }

    // ------------------------------------------------------------------ each frame

    /** What moves in the sky is fainter where the words are. */
    float past(float y) { return small ? 0.15f + 0.85f * smooth((y / hz - 0.55f) / 0.25f) : 0.22f + 0.78f * smooth((y / hz - 0.34f) / 0.24f); }

    /** Behind the clouds, and over the ground. */
    void air(Canvas c, float t) { }
    void land(Canvas c, float t) { }

    @Override void draw(Canvas c, float t) {
        if (back == null) return;
        pic.setAlpha(255);
        lay(c, back);
        air(c, t);
        clouds(c, t);
        if (stormy(code)) bolt(c, t);
        lay(c, front);
        land(c, t);
        if (foggy()) mist(c, t);
        if (wet(code)) rain(c, t);
        if (snowy(code)) snow(c, t);
    }

    /** Below the words when there is room; a grey sky fills the rest behind them, fainter. */
    @Override void clouds(Canvas c, float t) {
        int n = code == 0 ? 0 : Math.round((1 + 6 * cover) * Math.max(1, w / s * 0.75f));
        for (int i = 0; i < n; i++) {
            Bitmap b = clouds[i % 3];
            boolean high = !small && cover >= 1 && i % 3 == 2;
            float size = s * (0.26f + 0.22f * hash(i, 1)) * (cover >= 1 ? 1.45f : 1), hi = size * b.getHeight() / b.getWidth();
            float x = frac(hash(i, 2) * 0.35f + i / (float) n + t * (0.0016f + 0.0016f * hash(i, 3))) * (w + size * 2) - size;
            if (small) size *= 0.75f;
            float y = small ? hz * (0.60f + 0.16f * hash(i, 4)) : high ? hz * (0.06f - 0.12f * hash(i, 4)) : hz * (cover >= 1 ? 0.40f + 0.24f * hash(i, 4) : 0.46f + 0.26f * hash(i, 4));
            pic.setAlpha(Math.round(255 * (high ? 0.40f : cover >= 1 ? 0.80f : 0.65f + 0.35f * hash(i, 5))));
            box.set(x, y, x + size, y + hi);
            c.drawBitmap(b, null, box, pic);
        }
        pic.setAlpha(255);
    }

    @Override void rain(Canvas c, float t) {
        float k = fall(code), g = h * ground;
        int n = Math.round((26 + 70 * k) * Math.min(2.2f, w / s));
        for (int i = 0; i < n; i++) {
            float z = hash(i, 11), a = hash(i, 12) + t * (1.0f + 0.7f * z), y = frac(a) * (g + s * 0.12f) - s * 0.06f, l = s * (0.022f + 0.030f * z);
            float x = frac(hash(i, 13) + 0.05f * (float) Math.floor(a)) * (w + s * 0.1f) - y * 0.16f + s * 0.02f;
            if (y + l > g) continue;
            line.setColor(alpha(ink[INK], (0.20f + 0.40f * z) * past(y)));
            line.setStrokeWidth(Math.max(1, s * (0.0018f + 0.0018f * z)));
            c.drawLine(x, y, x - l * 0.22f, y + l, line);
        }
        int rings = Math.round((6 + 12 * k) * Math.min(2.2f, w / s));
        for (int i = 0; i < rings; i++) {
            float a = t * (0.9f + 0.4f * hash(i, 14)) + hash(i, 15), age = frac(a);
            int turn = (int) Math.floor(a);
            float z = hash(i + turn * 7, 16), x = hash(i + turn * 13, 17) * w, y = hz + (g - hz) * (0.12f + 0.80f * z), rad = s * (0.010f + 0.030f * age) * (0.5f + z);
            line.setColor(alpha(ink[INK], 0.40f * (1 - age)));
            line.setStrokeWidth(Math.max(1, s * 0.0022f));
            box.set(x - rad, y - rad * 0.34f, x + rad, y + rad * 0.34f);
            c.drawOval(box, line);
        }
    }

    int flake() { return light ? 0xFFFFFFFF : tone(0xFFFFFFFF); }

    @Override void snow(Canvas c, float t) {
        int n = Math.round((40 + 80 * fall(code)) * Math.min(2.2f, w / s)), col = flake();
        float g = h * ground;
        for (int i = 0; i < n; i++) {
            float z = hash(i, 18), y = frac(hash(i, 19) + t * (0.05f + 0.07f * z)) * (g + s * 0.04f) - s * 0.02f, x = frac(hash(i, 20) + 0.012f * (float) Math.sin(t * 0.8f + i)) * w;
            p.setColor(alpha(col, (0.45f + 0.5f * z) * past(y)));
            c.drawCircle(x, y, s * (0.0030f + 0.0050f * z), p);
        }
    }

    /** Flat bands of fog, their ends round or square. */
    void bands(Canvas c, float t, int colour, float a, float round) {
        for (int j = 0; j < 7; j++) {
            float th = s * (0.018f + 0.010f * hash(j, 41)), y = hz + s * (-0.17f + 0.046f * j), l = w * (0.42f + 0.34f * hash(j, 38)), x = w * (hash(j, 39) * 0.9f - 0.15f) + s * 0.09f * (float) Math.sin(t * 0.10f + j * 1.7f);
            p.setColor(alpha(colour, a * (0.65f + 0.35f * hash(j, 40))));
            box.set(x, y - th, x + l, y + th);
            c.drawRoundRect(box, th * round, th * round, p);
        }
    }

    private void lay(Canvas c, Bitmap b) { box.set(0, 0, w, h); c.drawBitmap(b, null, box, pic); }

    /** A cloud's outline in a box this wide, its foot flat. */
    static Path puff(int kind, float cw, float ch) {
        java.util.Random r = new java.util.Random(kind * 31 + 5);
        Path q = new Path(), one = new Path();
        float base = ch * 0.90f;
        q.addRoundRect(new android.graphics.RectF(cw * 0.04f, base - ch * 0.26f, cw * 0.96f, base), ch * 0.13f, ch * 0.13f, Path.Direction.CW);
        int n = 4 + kind;
        for (int i = 0; i < n; i++) {
            float a = (i + 0.5f) / n, rad = ch * (0.17f + 0.25f * (float) Math.sin(Math.PI * a) * (0.75f + 0.5f * r.nextFloat()));
            one.reset();
            one.addCircle(cw * (0.14f + 0.72f * a), base - rad * 0.98f, rad, Path.Direction.CW);
            q.op(one, Path.Op.UNION);
        }
        return q;
    }

    static final float[] WIDE = { 0.34f, 0.25f, 0.46f };
    Bitmap sheet(int kind) {
        int cw = Math.max(4, Math.round(s * WIDE[kind] * Math.max(0.5f, detail) * (cover >= 1 ? 1.5f : 1)));
        return Bitmap.createBitmap(cw, Math.max(4, Math.round(cw * 0.42f)), Bitmap.Config.ARGB_8888);
    }

    /** A path stroked with this colour. */
    void trace(Canvas c, Path q, int colour, float wide) {
        line.setColor(colour);
        line.setStrokeWidth(wide);
        c.drawPath(q, line);
    }
}
