package dev.noir.launcher;

/**
 * A tint laid over a whole theme: black and white, or shades of one colour. Everything keeps its lightness, so what could
 * be read still can; warnings, covers and the car keep their colours.
 */
final class Tone {
    static final String OWN = "own", BW = "bw", FREE = "free";
    static final String[] KEYS = { OWN, BW, "sand", "rose", "violet", "blue", "green" };
    static final String[] NAMES = { "D'origine", "Noir et blanc", "Sable", "Rose", "Violet", "Bleu", "Vert", "Libre" };
    private static final float[][] SET = { { 34, 0.55f }, { 345, 0.55f }, { 268, 0.55f }, { 214, 0.60f }, { 140, 0.50f } };
    static final Tone NONE = new Tone(OWN);

    final String key;
    final boolean none, grey, free;
    /** degrees; 0 to 1; how much lighter (to 1) or darker (to -1) the grounds are */
    final float hue, force, lift;
    /** the colour itself, at half lightness */
    private final int mid;

    Tone(String key) {
        this.key = key;
        float h = 0, f = 0, l = 0;
        free = key.startsWith(FREE);
        if (free) { float[] v = numbers(key); h = v[0]; f = v[1]; l = v[2]; }
        else for (int i = 2; i < KEYS.length; i++) if (KEYS[i].equals(key)) { h = SET[i - 2][0]; f = SET[i - 2][1]; }
        none = !free && f == 0 && !BW.equals(key);
        grey = !none && f < 0.02f;
        hue = h; force = f; lift = l;
        int c = android.graphics.Color.HSVToColor(new float[] { h, 1, 1 });
        float y = light(c);
        mid = y < 0.5f ? Landscape.mix(c, 0xFFFFFFFF, (0.5f - y) / (1 - y)) : Landscape.mix(0xFF000000, c, 0.5f / y);
    }

    /** "free:214:0.6:0" */
    static float[] numbers(String key) {
        float[] v = new float[3];
        String[] p = key.split(":");
        for (int i = 0; i < 3; i++) try { v[i] = Float.parseFloat(p[i + 1]); } catch (RuntimeException e) { v[i] = 0; }
        return v;
    }

    static String free(float a, float b, float c) { return String.format(java.util.Locale.US, FREE + ":%.0f:%.2f:%.2f", a, b, c); }

    static float light(int c) { return ((c >> 16 & 255) * 0.30f + (c >> 8 & 255) * 0.59f + (c & 255) * 0.11f) / 255; }

    /** The same lightness in this colour, as far as asked. */
    private int turned(int c, float much) {
        float y = light(c);
        if (free && !grey && much > 0) {
            // from black to the colour itself, then to white: the middle tones have it whole, where lightening it by its own lightness makes a pink
            int full = accent(free(hue, force, 0.5f)), to = y < 0.62f ? Landscape.mix(0xFF000000, full, y / 0.62f) : Landscape.mix(full, 0xFFFFFFFF, (float) Math.pow((y - 0.62f) / 0.38f, 1.2));
            int plain = 0xFF000000 | Math.round(y * 255) * 0x010101;
            return c & 0xFF000000 | Landscape.mix(plain, to, Math.min(1, much)) & 0xFFFFFF;
        }
        int g = Math.round(y * 255), r = 0xFF000000 | g << 16 | g << 8 | g;
        if (much > 0) r = Landscape.mix(r, y < 0.5f ? Landscape.mix(0xFF000000, mid, y * 2) : Landscape.mix(mid, 0xFFFFFFFF, y * 2 - 1), Math.min(1, much));
        return c & 0xFF000000 | r & 0xFFFFFF;
    }

    /** For texts, lines and small things. */
    int on(int c) { return none ? c : turned(c, force * (free ? 0.3f : 0.6f)); }
    /** For what stands out: accents, lights. A colour chosen on the rails is taken as it is: keeping the lightness of a yellow would turn a red into pink. */
    int vivid(int c) {
        if (none) return c;
        if (!free || grey || !coloured(c)) return turned(c, force * 1.7f);
        float[] q = parts(c);
        return c & 0xFF000000 | accent(free(hue, force * (0.35f + 0.65f * q[1]), q[2] > 0.5f ? 0.5f + (q[2] - 0.5f) * 0.45f : q[2])) & 0xFFFFFF;
    }

    /** For a mark on a card: a colour stays one, a grey line stays quiet. */
    int mark(int c) { return free && coloured(c) ? vivid(c) : on(c); }

    /** The colour of the rails as the accent, light or dark enough to be read on this ground. */
    private int own(int ground, boolean lightOne) {
        int c = accent(free(hue, force, 0.5f)), to = lightOne ? 0xFF000000 : 0xFFFFFFFF, r = c;
        for (int i = 1; i <= 20 && contrast(r, ground) < 4; i++) r = Landscape.mix(c, to, i * 0.04f);
        return r;
    }

    static boolean coloured(int c) { return chroma(c) > 40; }
    private static int chroma(int c) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        return Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
    }

    /** How far apart two colours are to the eye, from 1 to 21. */
    static float contrast(int a, int b) { double x = shine(a) + 0.05, y = shine(b) + 0.05; return (float) (x > y ? x / y : y / x); }
    private static double shine(int c) { return 0.2126 * even(c >> 16 & 255) + 0.7152 * even(c >> 8 & 255) + 0.0722 * even(c & 255); }
    private static double even(int v) { double q = v / 255.0; return q <= 0.04045 ? q / 12.92 : Math.pow((q + 0.055) / 1.055, 2.4); }

    /** This colour, first brighter or deeper, then paler, until it stands out from the ground. */
    static int readable(int c, int ground) {
        if (contrast(c, ground) >= 3) return c;
        boolean up = shine(ground) < 0.18;
        float[] h = new float[3];
        android.graphics.Color.colorToHSV(c, h);
        int r = c;
        for (int i = 0; i < 20 && contrast(r, ground) < 3 && (up ? h[2] < 1 : h[2] > 0.3f); i++) {
            h[2] = Math.max(0, Math.min(1, h[2] + (up ? 0.05f : -0.05f)));
            r = android.graphics.Color.HSVToColor(h);
        }
        int full = r;
        for (int i = 1; i <= 16 && contrast(r, ground) < 3; i++) r = Landscape.mix(full, up ? 0xFFFFFFFF : 0xFF000000, i * 0.05f);
        return r;
    }

    /** A second colour that goes with this one, of the same hue: a pale one would no longer look like it. */
    static int beside(int c, boolean lightOne) {
        if (!coloured(c)) return Landscape.mix(c, lightOne ? 0xFFFFFFFF : 0xFF000000, 0.42f);
        float[] h = new float[3];
        android.graphics.Color.colorToHSV(c, h);
        h[2] = lightOne ? h[2] > 0.55f ? h[2] * 0.62f : Math.min(1, h[2] * 1.7f) : h[2] < 0.80f ? Math.min(1, h[2] * 1.45f) : h[2] * 0.66f;
        return android.graphics.Color.HSVToColor(h);
    }
    /** For a picture: some of its own colours show through. */
    int picture(int c) { return none ? c : grey ? turned(c, 0) : Landscape.mix(c, turned(c, 0.15f + force * 0.75f), 0.88f); }

    /** For grounds. */
    int ground(int c, boolean lightOne) {
        if (none) return c;
        // a sheet that was itself of a colour takes this one whole
        int r = turned(c, free && !grey ? force * (0.6f + 0.4f * Math.min(1, chroma(c) / 90f)) : force * 0.6f) | 0xFF000000;
        if (lift > 0) r = Landscape.mix(r, 0xFFFFFFFF, lift * (lightOne ? 0.9f : 0.16f));
        else if (lift < 0) r = Landscape.mix(r, 0xFF000000, -lift * (lightOne ? 0.16f : 0.95f));
        return c & 0xFF000000 | r & 0xFFFFFF;
    }

    private float[] on(float[] rgb) {
        if (rgb == null) return null;
        return parted(on(whole(rgb)));
    }

    static int whole(float[] rgb) { return rgb == null ? 0 : 0xFF000000 | b(rgb[0]) << 16 | b(rgb[1]) << 8 | b(rgb[2]); }
    static float[] parted(int c) { return new float[] { (c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f }; }

    private static int b(float v) { return Math.max(0, Math.min(255, Math.round(v * 255))); }

    Theme.Palette over(Theme.Palette p, boolean l) {
        if (none) return p;
        Theme.Palette q = new Theme.Palette();
        q.bg = ground(p.bg, l); q.card = ground(p.card, l); q.cardFilled = ground(p.cardFilled, l); q.cardTint = ground(p.cardTint, l); q.cardEdge = ground(p.cardEdge, l);
        q.artBg = ground(p.artBg, l); q.pillEdge = ground(p.pillEdge, l); q.menuBg = ground(p.menuBg, l); q.menuEdge = ground(p.menuEdge, l); q.track = ground(p.track, l); q.selected = ground(p.selected, l);
        q.text = on(p.text); q.text2 = on(p.text2); q.text3 = on(p.text3); q.album = on(p.album); q.bright = on(p.bright);
        q.ripple = on(p.ripple); q.scrim = on(p.scrim); q.editVeil = on(p.editVeil);
        // in black and white what stands out is the ink itself
        q.accent = grey ? q.text : free ? own(q.card | 0xFF000000, l) : vivid(p.accent); q.second = grey ? q.text2 : free ? beside(q.accent, l) : vivid(p.second);
        q.disc = on(p.disc); q.ring = free && !grey && coloured(whole(p.ring)) ? parted(q.accent) : on(p.ring);
        return q;
    }

    // ------------------------------------------------------------------ an accent of one's own

    /** "free:hue:force:lightness" as a colour. */
    static int accent(String key) {
        float[] v = numbers(key);
        float l = Math.max(0, Math.min(1, v[2])), c = (1 - Math.abs(2 * l - 1)) * Math.max(0, Math.min(1, v[1])), top = l + c / 2;
        return android.graphics.Color.HSVToColor(new float[] { v[0] % 360, top <= 0 ? 0 : Math.min(1, c / top), Math.min(1, top) });
    }

    /** Hue, force and lightness of a colour. */
    static float[] parts(int c) {
        float[] h = new float[3];
        android.graphics.Color.colorToHSV(c, h);
        float l = h[2] * (1 - h[1] / 2), m = Math.min(l, 1 - l);
        return new float[] { h[0], m <= 0 ? 0 : (h[2] - l) / m, l };
    }
}
