package dev.noir.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;

import java.util.HashMap;
import java.util.Map;

/**
 * One look of the whole interface: its colours (dark and light), its fonts, its shapes and what the user's own settings
 * start from. To add one: build it like NYX and list it in ALL; a method can be overridden for what fields can't say.
 * The accent, the cards, the corners and the gap chosen by the user are kept apart for each theme (key()).
 */
class Theme {
    /** The colours of one variant. */
    static final class Palette implements Cloneable {
        int bg, card, cardFilled, cardTint, cardEdge, text, text2, text3, album, artBg, pillEdge, menuBg, menuEdge, track,
                ripple, selected, scrim, editVeil;
        /** needle and figure of the rev counter */
        int bright;
        /** the theme's own accent, when it isn't Nyx's red */
        int accent = Ui.RED;
        /** what the accent runs into in gradients */
        int second = 0xFFD6467E;
        /** ground under the 3D car, and its ring */
        float[] disc, ring;
        Palette copy() { try { return (Palette) clone(); } catch (CloneNotSupportedException e) { throw new AssertionError(e); } }
    }

    static final int THIN = 0, LIGHT = 1, REGULAR = 2, MEDIUM = 3, SEMIBOLD = 4;

    final String id, name;
    final Palette dark = new Palette(), light = new Palette();
    static final String[] INTER = { "InterDisplay-ExtraLight.otf", "InterDisplay-Light.otf", "Inter-Regular.otf", "Inter-Medium.otf", "Inter-SemiBold.otf" };
    /** files of assets/fonts/, from the thinnest to the boldest */
    String[] fonts = INTER;
    /** what the settings start from; accent "own" is the theme's own colour */
    String accent = "own";
    int cardStyle, corners = 1, gap = 18;
    /** corners of the cards for "Droits", "Ronds", "Très ronds" */
    int[] radii = { 8, 26, 44 };
    /** corners of buttons (100: fully round) and how round everything else is (1: as in Nyx) */
    float pillRadius = 100, roundness = 1;
    /** size of the big figures and titles (font LIGHT): less than 1 when the font is wider than Nyx's */
    float figure = 1;
    /** small titles of the cards */
    boolean labelCaps = true;
    float labelSpacing = 0.16f;

    /** panes with light on them, gradient tiles in the dock, waves in the players */
    boolean glass;
    /** panes that bend the picture behind them (Lens) */
    boolean lens;
    /** how much the glass blurs what is behind (one of BLURS), and how much of a film of oil its rim has */
    int blur = 2;
    float film;
    static final String[] BLURS = { "Net", "Léger", "Normal", "Fort" }, BENDS = { "Sans", "Légère", "Normale", "Forte" };
    static final float[] BLUR_OF = { 0, 0.35f, 0.7f, 1 }, BEND_OF = { 0, 0.6f, 1, 1.6f };
    /** brushed metal (Metal) */
    boolean metal;
    /** waves in the players; made of dots; choices on a rail with a marker that moves; no colours but the covers' */
    boolean wave, dots, rail, mono;
    /** progress of a track: bars (or dots), one wavy line, the marks of a ruler, a line of ink */
    static final int BARS = 0, WAVY = 1, RULER = 2, INK = 3, LINE = 4, DOTS = 5, LAMPS = 6, GARLAND = 7,
            NEEDLE = 8, MEASURE = 9, SEGMENTS = 10, LANE = 11, TUBE = 12, STAGE = 13, TAPE = 14,
            BEAMS = 15, SECTORS = 16, STRIPES = 17, PIXELS = 18, PRESSURE = 19, EQUALIZER = 20, CURVE = 21, PULSE = 22,
            BLADES = 23, STEPS = 24, BATONS = 25, REVS = 26,
            SHEEN = 27, CELLS = 28, ORBIT = 29, SLOT = 30;
    int trace = BARS;
    /** the play button: in a ring, on a disc, on a disc that squares up while playing, on a square, on a metal button */
    static final int RING = 0, DISC = 1, MORPH = 2, SQUARE = 3, KNOB = 4, SLANT = 5;
    int play = RING;
    /** the metal of the button (dark: top, foot; light: top, foot) and what is engraved on it; null: steel */
    int[] knob;
    /** how much of the cover's colour the player takes; 0: it keeps the theme's */
    float glow = 1;
    /** icons at the foot of the dock: alone, on panes lit from below, on plain tiles, on metal buttons */
    static final int BARE = 0, GLOWING = 1, FLAT = 2, PLATED = 3;
    int icons = BARE;
    /** the weather's landscape painted with an ink on a paper: these two colours, and how much of the real ones is lost */
    int[] wash;
    float washed = 1;
    /** colours of the MESH and SHAPES pictures */
    int[] mesh, meshLight;
    /** Motion level and style, picture behind the home screens and its colours (Backdrop), weather as a landscape: where the settings start from */
    int motion = Motion.NONE, style = Motion.SUBTLE, backdrop = Backdrop.PLAIN, scenery = Backdrop.RIBBON, tint = Backdrop.OWN;
    boolean landscape, relief;
    /** the clock and the rev counter have needles */
    boolean dials;
    /** the bars that are out can be made out behind the big figures */
    boolean ghost;
    /** its big figures are half of the look: the weather on the tiles is written with them too */
    boolean showy;

    Theme(String id, String name) { this.id = id; this.name = name; }

    /** the tint the user laid over it */
    Tone tone = Tone.NONE;
    /** the accent the user chose in place of the theme's; null: the theme's */
    String mine;
    /** the race number on the panels of Endurance; empty: none */
    String number = NUMBER;
    static final String NUMBER = "22";
    private Tone tonedWith;
    private String mineWith;
    private Palette tonedDark, tonedLight;

    /** The colours, as the user tinted them. */
    Palette palette(boolean lightOne) {
        if (tone.none && mine == null) return lightOne ? light : dark;
        if (tonedWith != tone || !java.util.Objects.equals(mine, mineWith)) {
            tonedWith = tone;
            mineWith = mine;
            tonedDark = accented(tone.over(dark, false), false);
            tonedLight = accented(tone.over(light, true), true);
        }
        return lightOne ? tonedLight : tonedDark;
    }

    /** The second colour and the ring go with the accent the user chose. Its own accent stays in there: it is still offered. */
    private Palette accented(Palette p, boolean lightOne) {
        if (mine == null) return p;
        Palette q = p.copy();
        int a = plainly(mine, p);
        if (Tone.coloured((lightOne ? light : dark).second)) q.second = Tone.beside(a, lightOne);
        Palette raw = lightOne ? light : dark;
        int ring = Tone.whole(raw.ring), to = raw.ring == null ? 0 : follow(ring, lightOne);
        if (to != ring) q.ring = Tone.parted(to);
        // edges, lines, quiet words: what has only a touch of that colour goes with it too, so that the whole is of one colour
        if (tone.none) {
            q.cardEdge = sheet(p.cardEdge, lightOne); q.pillEdge = sheet(p.pillEdge, lightOne); q.menuEdge = sheet(p.menuEdge, lightOne); q.track = sheet(p.track, lightOne);
            q.text = sheet(p.text, lightOne); q.text2 = sheet(p.text2, lightOne); q.text3 = sheet(p.text3, lightOne); q.album = sheet(p.album, lightOne); q.bright = sheet(p.bright, lightOne);
            if (wholeOne()) {
                q.bg = sheet(p.bg, lightOne); q.card = sheet(p.card, lightOne); q.cardFilled = sheet(p.cardFilled, lightOne); q.menuBg = sheet(p.menuBg, lightOne);
                q.selected = sheet(p.selected, lightOne); q.ripple = sheet(p.ripple, lightOne); q.cardTint = sheet(p.cardTint, lightOne); q.artBg = sheet(p.artBg, lightOne);
                if (p.disc != null) q.disc = Tone.parted(sheet(Tone.whole(p.disc), lightOne));
            }
        }
        return q;
    }

    /** A colour written in the theme, once the user chose another accent: what was of the accent, or of the colour that goes with
     *  it, takes the new one; the others stay as they are. */
    int follow(int c, boolean lightOne) {
        if (mine == null || !Tone.coloured(c)) return c;
        Palette here = lightOne ? light : dark, there = lightOne ? dark : light;
        int[] kin = { here.accent, here.second, there.accent, there.second };
        float h = Tone.parts(c)[0], best = 24;
        int of = -1;
        for (int i = 0; i < 4; i++) {
            if (!Tone.coloured(kin[i])) continue;
            float d = Math.abs(h - Tone.parts(kin[i])[0]);
            d = Math.min(d, 360 - d) + (i > 1 ? 6 : 0);
            if (d < best) { best = d; of = i; }
        }
        if (of < 0) return c;
        int to = "white".equals(mine) ? tone.on(here.text) : picked(mine, worn(here, lightOne));
        if (of % 2 == 1) to = Tone.beside(to, lightOne);
        // a deeper shade of it stays a deeper shade
        float was = Tone.light(kin[of]), y = Tone.light(c);
        if (y < was - 0.10f) to = Landscape.mix(0xFF000000, to, y / was);
        return c & 0xFF000000 | to & 0xFFFFFF;
    }

    /** These colours with the cards as the accent makes them: what is written on them must be read there. */
    private Palette worn(Palette p, boolean lightOne) {
        if (!wholeOne() || !tone.none) return p;
        Palette q = p.copy();
        q.card = sheet(p.card, lightOne);
        q.bg = sheet(p.bg, lightOne);
        return q;
    }

    /** follow() for a point of a picture: what is only near one of these colours is only partly changed. */
    int washed(int c, boolean lightOne) { return washed(c, lightOne, true); }

    /** The same for a sheet or an edge: all of it changes, or nothing; half way between two hues there is only mud. */
    int sheet(int c, boolean lightOne) { return washed(c, lightOne, false); }

    /** The cards take the accent where the ground takes it too. */
    boolean wholeOne() { return scenery < Backdrop.CHROME || Backdrop.follows(scenery); }

    private int washed(int c, boolean lightOne, boolean softly) {
        if (c >>> 24 == 0) return c;
        int plain = tone.ground(c, lightOne), r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255, vivid = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
        if (mine == null || vivid < 6) return plain;
        Palette here = lightOne ? light : dark, there = lightOne ? dark : light;
        int[] kin = { here.accent, here.second, there.accent, there.second };
        float h = Tone.parts(c)[0], best = 52;
        int of = -1;
        for (int i = 0; i < 4; i++) {
            if (!Tone.coloured(kin[i])) continue;
            float d = Math.abs(h - Tone.parts(kin[i])[0]);
            d = Math.min(d, 360 - d) + (i > 1 ? 6 : 0);
            if (d < best) { best = d; of = i; }
        }
        if (of < 0) return plain;
        int to = "white".equals(mine) ? tone.on(here.text) : plainly(mine, here);
        if (of % 2 == 1) to = Tone.beside(to, lightOne);
        // of the new hue, as light as it was
        float y = Tone.light(c), own = Math.max(0.02f, Tone.light(to));
        int same = y < own ? Landscape.mix(0xFF000000, to, y / own) : Landscape.mix(to, 0xFFFFFFFF, (y - own) / (1.001f - own));
        same = Landscape.mix(0xFF000000 | Math.round(y * 255) * 0x010101, same, Math.min(1, vivid / (float) Math.max(40, Math.max(r, Math.max(g, b)))));
        return Landscape.mix(plain, same, softly ? Math.max(0, Math.min(1, (52 - best) / 24)) : best < 46 ? 1 : 0) & 0xFFFFFF | c & 0xFF000000;
    }

    /** The colour of the cover of what plays may take the place of the accent: not when the user chose the colours. */
    boolean takesCover() { return tone.none && mine == null && glow != 0; }

    /** The card behind a widget; null: the usual one. */
    Pane card(boolean lightOne, int style, float radius) {
        Pane p = plate(lightOne, style, radius);
        return p == null ? null : p.worn(this, (lightOne ? light : dark).bg).toned(this, lightOne);
    }

    /** The same before it is tinted. */
    Pane plate(boolean lightOne, int style, float radius) { return null; }

    /** Once tinted, the picture behind is of that colour; in black and white nothing takes the colour of a cover. */
    float glow() { return tone.grey ? 0 : glow; }
    int tint() { return tone.none ? tint : Backdrop.OWN; }

    // ---- what the user made of it

    /** fonts of the figures and titles, and of the texts; null: the theme's own */
    Face figures, texts;
    /** size of the texts, thickness of the lines, how much of a card's ground is left (1: as in the theme; 2: none shows through) */
    float size = 1, stroke = 1, veil = 1;
    /** -1: as in the theme */
    private int myCaps = -1, myButtons = -1, myTrace = -1, myPlay = -1, myIcons = -1, myDials = -1;

    static final String[] SIZES = { "Petits", "Normaux", "Grands" }, STROKES = { "Fins", "Normaux", "Épais" }, VEILS = { "Opaques", "D'origine", "Légères", "Très légères" },
            BUTTONS = { "Droits", "Arrondis", "Ronds" }, TRACES = { "Ligne", "Barres", "Points", "Vague", "Règle", "Encre", "Voyants", "Guirlande",
                    "Aiguille", "Cote", "Segments", "Route", "Néon", "Spéciale", "Curseur",
                    "Phares", "Secteurs", "Bandes", "Pixels", "Pression", "Égaliseur", "Courbe", "Filet", "Lamelles", "Touches", "Index", "Régime", "Reflet", "Alvéoles", "Orbite", "Glissière" }, PLAYS = { "Cercle", "Disque", "Galet", "Carré", "Métal", "Biais" },
            ICONS = { "Nues", "Lumineuses", "Pastilles", "Métal" };
    static final int[] TRACE_OF = { LINE, BARS, DOTS, WAVY, RULER, INK, LAMPS, GARLAND, NEEDLE, MEASURE, SEGMENTS, LANE, TUBE, STAGE, TAPE, BEAMS, SECTORS, STRIPES, PIXELS, PRESSURE, EQUALIZER, CURVE, PULSE, BLADES, STEPS, BATONS, REVS, SHEEN, CELLS, ORBIT, SLOT };
    private static final float[] SIZE_OF = { 0.92f, 1, 1.09f }, STROKE_OF = { 0.6f, 1, 2.2f }, VEIL_OF = { 2, 1, 0.62f, 0.3f }, BUTTON_OF = { 0, 12, 100 }, ROUND_OF = { 0, 0.6f, 1.1f };

    /** Takes the user's settings for this theme. */
    void wear(SharedPreferences p) {
        tone = new Tone(p.getString(key("tone"), Tone.OWN));
        mine = p.getString(key("accent"), accent);
        if (accent.equals(mine)) mine = null;
        figures = Face.named(p.getString(key("figures"), ""));
        texts = Face.named(p.getString(key("texts"), ""));
        size = SIZE_OF[within(p.getInt(key("size"), 1), 3)];
        stroke = STROKE_OF[within(p.getInt(key("stroke"), 1), 3)];
        veil = VEIL_OF[within(p.getInt(key("veil"), 1), 4)];
        number = p.getString(key("number"), NUMBER);
        myCaps = p.getInt(key("caps"), -1);
        myButtons = p.getInt(key("buttons"), -1);
        myTrace = p.getInt(key("trace"), -1);
        myPlay = p.getInt(key("play"), -1);
        myIcons = p.getInt(key("icons"), -1);
        myDials = p.getInt(key("dials"), -1);
    }

    private static int within(int v, int n) { return Math.max(0, Math.min(n - 1, v)); }

    boolean labelCaps() { return myCaps < 0 ? labelCaps : myCaps == 1; }
    /** capitals want air between them, small letters don't */
    float labelSpacing() { return labelCaps() == labelCaps ? labelSpacing : labelCaps() ? 0.12f : 0.01f; }
    float pillRadius() { return myButtons < 0 ? pillRadius : BUTTON_OF[within(myButtons, 3)]; }
    float roundness() { return myButtons < 0 ? roundness : ROUND_OF[within(myButtons, 3)]; }
    /** which of BUTTONS it is */
    int buttons() { return myButtons >= 0 ? within(myButtons, 3) : pillRadius < 2 ? 0 : pillRadius < 40 ? 1 : 2; }
    int trace() { return myTrace >= 0 ? TRACE_OF[within(myTrace, TRACE_OF.length)] : !wave ? LINE : dots ? DOTS : trace; }
    int play() { return myPlay < 0 ? play : within(myPlay, PLAYS.length); }
    int icons() { return myIcons < 0 ? icons : within(myIcons, ICONS.length); }
    boolean dials() { return myDials < 0 ? dials : myDials == 1; }
    float figure() { return figures == null ? figure : figures.figure; }
    /** its texts are as heavy as its figures, and drawn at the same scale */
    float body() { return fonts[LIGHT].equals(fonts[MEDIUM]) ? figure : 1; }

    /** A card's ground, more or less see-through. */
    int veiled(int c, int under) {
        int a = c >>> 24;
        if (veil == 1 || a == 0) return c;
        if (veil > 1) return Landscape.mix(under, c | 0xFF000000, a / 255f) | 0xFF000000;
        return c & 0xFFFFFF | Math.round(a * veil) << 24;
    }

    private static final Map<String, Typeface> loaded = new HashMap<>();

    Typeface font(Context c, int weight) {
        Face f = weight == REGULAR || weight == MEDIUM ? texts : figures;
        return load(c, (f == null ? fonts : f.files)[weight]);
    }

    /** One of the files of assets/fonts/. */
    static Typeface load(Context c, String file) {
        Typeface t = loaded.get(file);
        if (t == null) {
            try { t = Typeface.createFromAsset(c.getAssets(), "fonts/" + file); }
            catch (RuntimeException e) { t = Typeface.DEFAULT; }
            loaded.put(file, t);
        }
        return t;
    }

    // ------------------------------------------------------------------ the themes

    static final Theme NYX = nyx();
    static final Theme AURORE = aurore();
    static final Theme VERRE = verre();
    static final Theme TRAME = trame();
    static final Theme GALET = galet();
    static final Theme CARBONE = carbone();
    static final Theme METAL = metal();
    static final Theme PAPIER = papier();
    static final Theme MERCURE = mercure();
    static final Theme SILLAGE = sillage();
    static final Theme LAGON = lagon();
    static final Theme ZINC = zinc();
    static final Theme APEX = apex();
    static final Theme SELLERIE = sellerie();
    static final Theme COCON = cocon();
    static final Theme CIEL = ciel();
    static final Theme HERITAGE = heritage();
    static final Theme ATELIER = atelier();
    static final Theme DIGITAL = digital();
    static final Theme AUTOROUTE = autoroute();
    static final Theme TOKYO = tokyo();
    static final Theme RALLYE = rallye();
    static final Theme PROJECTION = projection();
    static final Theme ENDURANCE = endurance();
    static final Theme STAND = stand();
    static final Theme DTM = dtm();
    static final Theme ARCADE = arcade();
    static final Theme TURBO = turbo();
    static final Theme FLUO = fluo();
    static final Theme BANC = banc();
    static final Theme ELECTRIQUE = electrique();
    static final Theme HIFI = hifi();
    static final Theme STUDIO = studio();
    static final Theme MONTRE = montre();
    static final Theme COCKPIT = cockpit();
    static final Theme SHOWROOM = showroom();
    static final Theme HEXAGONE = hexagone();
    static final Theme ORBITE = orbite();
    static final Theme CONSOLE = console();
    static Theme[] ALL = { NYX, AURORE, VERRE, TRAME, GALET, CARBONE, METAL, PAPIER, MERCURE, SILLAGE, LAGON, ZINC, APEX, SELLERIE, COCON, CIEL,
            HERITAGE, ATELIER, DIGITAL, AUTOROUTE, TOKYO, RALLYE, PROJECTION,
            ENDURANCE, STAND, DTM, ARCADE, TURBO, FLUO, BANC, ELECTRIQUE,
            HIFI, STUDIO, MONTRE, COCKPIT,
            SHOWROOM, HEXAGONE, ORBITE, CONSOLE };

    /** The themes by kind, as the settings show them. */
    static final String[] KINDS = { "Épurés", "Matières", "Ambiances", "Route", "Sport", "Rétro" };
    static final Theme[][] BY_KIND = {
            { NYX, TRAME, GALET, CARBONE, ZINC, HIFI }, { VERRE, METAL, PAPIER, MERCURE, SELLERIE, MONTRE, SHOWROOM }, { AURORE, LAGON, COCON, CIEL, ORBITE },
            { SILLAGE, AUTOROUTE, TOKYO, ATELIER, PROJECTION, ELECTRIQUE }, { APEX, RALLYE, ENDURANCE, STAND, DTM, TURBO, BANC, COCKPIT, HEXAGONE }, { HERITAGE, DIGITAL, FLUO, ARCADE, STUDIO, CONSOLE } };

    /** which of KINDS it is of */
    int kind() {
        for (int i = 0; i < BY_KIND.length; i++) for (Theme t : BY_KIND[i]) if (t == this) return i;
        return 0;
    }

    /** Pure black (AMOLED style), or warm paper white for daytime. */
    private static Theme nyx() {
        Theme t = new Theme("nyx", "Nyx");
        t.accent = "red";
        Palette d = t.dark;
        d.bg = 0xFF000000; d.card = 0xFF000000; d.cardFilled = 0xFF111111; d.cardTint = 0xFF1C1C1F; d.cardEdge = 0xFF1E1E1E;
        d.text = 0xFFF2F2F2; d.text2 = 0xFF8C8C8C; d.text3 = 0xFF4A4A4A; d.album = 0xFF666666; d.artBg = 0xFF121212;
        d.pillEdge = 0xFF2A2A2A; d.menuBg = 0xFF101010; d.menuEdge = 0xFF262626; d.track = 0xFF1E1E1E; d.ripple = 0x22FFFFFF;
        d.selected = 0xFF161618; d.scrim = 0x99000000; d.editVeil = 0x88000000; d.bright = 0xFFFFFFFF;
        d.disc = new float[] { 0.10f, 0.10f, 0.11f }; d.ring = new float[] { 0.30f, 0.30f, 0.32f };
        Palette l = t.light;
        l.bg = 0xFFF1F1EF; l.card = 0xFFFFFFFF; l.cardFilled = 0xFFFFFFFF; l.cardTint = 0xFFE6E6EA; l.cardEdge = 0xFFE0E0DE;
        l.text = 0xFF141414; l.text2 = 0xFF6E6E6E; l.text3 = 0xFFB4B4B4; l.album = 0xFF9A9A9A; l.artBg = 0xFFECECEA;
        l.pillEdge = 0xFFD2D2D0; l.menuBg = 0xFFFFFFFF; l.menuEdge = 0xFFD8D8D6; l.track = 0xFFE2E2E0; l.ripple = 0x1A000000;
        l.selected = 0xFFE6E6E4; l.scrim = 0x55000000; l.editVeil = 0x66FFFFFF; l.bright = 0xFF141414;
        l.disc = new float[] { 0.86f, 0.86f, 0.87f }; l.ring = new float[] { 0.70f, 0.70f, 0.72f };
        return t;
    }

    /**
     * Graphite glass over a ribbon of light. Spacing in steps of 8, cards told apart by light more than by lines,
     * white for what is selected; the colours are left to the ribbon, the covers and the sky.
     */
    private static Theme aurore() {
        Theme t = new Theme("aurore", "Aurore") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                boolean edge = style == 0;
                return l ? new Pane(0xE0FFFFFF, 0xC4F8F8FB, edge ? 0xFFFFFFFF : 0, edge ? 0x1F101020 : 0, radius)
                        : new Pane(0xC02E2E38, 0xD0141419, edge ? 0x3DFFFFFF : 0, edge ? 0x12FFFFFF : 0, radius);
            }
        };
        t.glass = t.landscape = t.wave = t.rail = true;
        t.play = DISC;
        t.icons = GLOWING;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.gap = 16;
        t.radii = new int[] { 12, 28, 40 };
        t.labelCaps = false;
        t.figure = 0.86f;
        t.labelSpacing = 0.01f;
        t.fonts = new String[] { "InterDisplay-Light.otf", "Inter-Medium.otf", "Inter-Regular.otf", "Inter-Medium.otf", "Inter-SemiBold.otf" };
        Palette d = t.dark;
        d.bg = 0xFF0B0B0E; d.card = 0xFF1A1A1F; d.cardFilled = 0xFF1C1C21; d.cardTint = 0xFF25252C; d.cardEdge = 0xFF2B2B33;
        d.text = 0xFFF6F6F8; d.text2 = 0xFFA3A3AD; d.text3 = 0xFF565661; d.album = 0xFF7F7F8A; d.artBg = 0xFF24242B;
        d.pillEdge = 0xFF3A3A44; d.menuBg = 0xFF1E1E24; d.menuEdge = 0xFF3A3A44; d.track = 0xFF2F2F38; d.ripple = 0x26FFFFFF;
        d.selected = 0xFF2A2A32; d.scrim = 0xA6060608; d.editVeil = 0x88000000; d.bright = 0xFFFFFFFF; d.accent = 0xFF8EA2FF;
        d.disc = new float[] { 0.13f, 0.13f, 0.15f }; d.ring = new float[] { 0.36f, 0.38f, 0.48f };
        Palette l = t.light;
        l.bg = 0xFFEFEFF4; l.card = 0xFFFCFCFE; l.cardFilled = 0xFFFFFFFF; l.cardTint = 0xFFE4E4EC; l.cardEdge = 0xFFDEDEE6;
        l.text = 0xFF16161B; l.text2 = 0xFF666672; l.text3 = 0xFFB3B3BE; l.album = 0xFF8E8E9A; l.artBg = 0xFFE8E8EF;
        l.pillEdge = 0xFFCFCFDA; l.menuBg = 0xFFFFFFFF; l.menuEdge = 0xFFDADAE3; l.track = 0xFFE0E0E8; l.ripple = 0x1A000000;
        l.selected = 0xFFE4E4EC; l.scrim = 0x59101018; l.editVeil = 0x66FFFFFF; l.bright = 0xFF16161B; l.accent = 0xFF4B5FE0;
        l.disc = new float[] { 0.88f, 0.88f, 0.90f }; l.ring = new float[] { 0.70f, 0.71f, 0.80f };
        return t;
    }

    /**
     * Clear glass over colours running into each other: the rims bend what is behind them, things swell and lean under the
     * finger and come back on a spring. Few large panes, light text, colour only behind the glass.
     */
    private static Theme verre() {
        Theme t = new Theme("verre", "Verre") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                if (style == 1) return l ? new Lens(0xE6FFFFFF, 0xD8F6F7FA, 0, 0, radius) : new Lens(0xB8161D26, 0xCC10151C, 0, 0, radius);
                return l ? new Lens(0x9CFFFFFF, 0x7AFFFFFF, 0xFFFFFFFF, 1, radius) : new Lens(0x5C1C2733, 0x780E151D, 0xC8FFFFFF, 1, radius);
            }
        };
        t.glass = t.lens = t.landscape = t.wave = t.rail = t.relief = true;
        t.play = DISC;
        t.icons = GLOWING;
        t.motion = Motion.FULL;
        t.style = Motion.SPRINGY;
        t.backdrop = Backdrop.MOVING;
        t.scenery = Backdrop.MESH;
        t.mesh = new int[] { 0xFF0F3A52, 0xFF1C6A7E, 0xFF46345F, 0xFFB0604A, 0xFF101E3C, 0xFFCB9A70 };
        t.meshLight = new int[] { 0xFFA9D3E2, 0xFF86C2CB, 0xFFC9B8E4, 0xFFF3B79A, 0xFFB4C6EA, 0xFFF8DDB8 };
        t.gap = 16;
        t.radii = new int[] { 16, 32, 48 };
        t.labelCaps = false;
        t.labelSpacing = 0.01f;
        t.figure = 0.86f;
        t.fonts = new String[] { "Inter-Medium.otf", "Inter-Medium.otf", "Inter-Regular.otf", "Inter-Medium.otf", "Inter-SemiBold.otf" };
        Palette d = t.dark;
        d.bg = 0xFF0A1118; d.card = 0xFF17212B; d.cardFilled = 0xFF18222C; d.cardTint = 0xFF22303C; d.cardEdge = 0x26FFFFFF;
        d.text = 0xFFF8FAFB; d.text2 = 0xFFC3CDD5; d.text3 = 0xFF76848F; d.album = 0xFF9DAAB4; d.artBg = 0x24FFFFFF;
        d.pillEdge = 0xFF46545F; d.menuBg = 0xF21B252F; d.menuEdge = 0x40FFFFFF; d.track = 0x33FFFFFF; d.ripple = 0x2EFFFFFF;
        d.selected = 0xFF273542; d.scrim = 0x8C04080C; d.editVeil = 0x7A04080C; d.bright = 0xFFFFFFFF; d.accent = 0xFFFFC79E; d.second = 0xFF7FD0DC;
        d.disc = new float[] { 0.12f, 0.16f, 0.19f }; d.ring = new float[] { 0.42f, 0.52f, 0.58f };
        Palette l = t.light;
        l.bg = 0xFFE9EFF3; l.card = 0xFFF7FAFC; l.cardFilled = 0xFFFFFFFF; l.cardTint = 0xFFDDE7ED; l.cardEdge = 0x1F0A1A26;
        l.text = 0xFF0E1A22; l.text2 = 0xFF465863; l.text3 = 0xFF8799A4; l.album = 0xFF627580; l.artBg = 0x4DFFFFFF;
        l.pillEdge = 0xFFB9C7D0; l.menuBg = 0xF5F9FBFC; l.menuEdge = 0xFFFFFFFF; l.track = 0x260A1A26; l.ripple = 0x1A000000;
        l.selected = 0xFFD8E4EB; l.scrim = 0x4D0A1A26; l.editVeil = 0x66FFFFFF; l.bright = 0xFF0E1A22; l.accent = 0xFFA6482A; l.second = 0xFF1C7C90;
        l.disc = new float[] { 0.86f, 0.90f, 0.92f }; l.ring = new float[] { 0.66f, 0.74f, 0.79f };
        return t;
    }

    /** Black, white and dots: the only colours left are those of the covers, the car and the warnings. */
    private static Theme trame() {
        Theme t = new Theme("trame", "Trame") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                int f = style == 1 ? l ? 0xFFFFFFFF : 0xFF151515 : l ? 0xD9F6F6F4 : 0xD60A0A0A, e = style == 1 ? 0 : l ? 0x24000000 : 0x2BFFFFFF;
                return new Pane(f, f, e, e, radius);
            }
        };
        t.landscape = t.wave = t.dots = t.rail = t.mono = t.ghost = true;
        t.glow = 0;
        t.wash = new int[] { 0xFF000000, 0xFFFFFFFF };
        t.motion = Motion.FULL;
        t.style = Motion.SNAPPY;
        t.backdrop = Backdrop.MOVING;
        t.scenery = Backdrop.DOTS;
        t.gap = 12;
        t.radii = new int[] { 2, 16, 32 };
        t.roundness = 0.7f;
        t.labelSpacing = 0.03f;
        t.figure = 0.94f;
        t.fonts = new String[] { "Doto-Round.ttf", "Geist-Light.ttf", "Geist-Regular.ttf", "Geist-Medium.ttf", "Geist-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF050505; d.card = 0xFF0C0C0C; d.cardFilled = 0xFF151515; d.cardTint = 0xFF1F1F1F; d.cardEdge = 0xFF242424;
        d.text = 0xFFF5F5F3; d.text2 = 0xFF9B9B98; d.text3 = 0xFF4E4E4C; d.album = 0xFF73736F; d.artBg = 0xFF181818;
        d.pillEdge = 0xFF343434; d.menuBg = 0xFF121212; d.menuEdge = 0xFF343434; d.track = 0xFF262626; d.ripple = 0x26FFFFFF;
        d.selected = 0xFF1D1D1D; d.scrim = 0xA6000000; d.editVeil = 0x88000000; d.bright = 0xFFF5F5F3; d.accent = d.text; d.second = 0xFF6E6E6A;
        d.disc = new float[] { 0.10f, 0.10f, 0.10f }; d.ring = new float[] { 0.45f, 0.45f, 0.44f };
        Palette l = t.light;
        l.bg = 0xFFEDEDEA; l.card = 0xFFF8F8F6; l.cardFilled = 0xFFFFFFFF; l.cardTint = 0xFFE2E2DE; l.cardEdge = 0xFFD8D8D4;
        l.text = 0xFF111110; l.text2 = 0xFF62625F; l.text3 = 0xFFACACA7; l.album = 0xFF8A8A85; l.artBg = 0xFFE4E4E0;
        l.pillEdge = 0xFFC6C6C1; l.menuBg = 0xFFFBFBF9; l.menuEdge = 0xFFCFCFCA; l.track = 0xFFD9D9D5; l.ripple = 0x1A000000;
        l.selected = 0xFFDFDFDB; l.scrim = 0x59000000; l.editVeil = 0x66FFFFFF; l.bright = 0xFF111110; l.accent = l.text; l.second = 0xFF9A9A95;
        l.disc = new float[] { 0.87f, 0.87f, 0.86f }; l.ring = new float[] { 0.62f, 0.62f, 0.61f };
        return t;
    }

    /**
     * Pebbles: flat tones, everything round, soft shapes turning behind, coloured by the cover of what plays.
     * After Material 3: surfaces told apart by tone, wavy progress, a play button that changes shape.
     */
    private static Theme galet() {
        Theme t = new Theme("galet", "Galet") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                int f = l ? 0xC7FAFBF4 : 0xB4293025, e = style == 1 ? 0 : l ? 0x331A1D16 : 0x38E3E8DA;
                return new Pane(f, f, e, e, radius);
            }
        };
        t.landscape = t.wave = t.rail = t.relief = true;
        t.trace = WAVY;
        t.play = MORPH;
        t.glow = 0.7f;
        t.icons = FLAT;
        t.motion = Motion.FULL;
        t.style = Motion.SPRINGY;
        t.backdrop = Backdrop.MOVING;
        t.scenery = Backdrop.SHAPES;
        t.tint = Backdrop.COVER;
        t.mesh = new int[] { 0xFF7C9A58, 0xFFB98A52, 0xFF4E8A86, 0xFF7E769F, 0xFFA8705E };
        t.meshLight = new int[] { 0xFFB5D08F, 0xFFF0C794, 0xFFA5D3CC, 0xFFCDC3EA, 0xFFF0B9A6 };
        t.cardStyle = 1;
        t.gap = 16;
        t.radii = new int[] { 20, 40, 60 };
        t.roundness = 1.4f;
        t.labelCaps = false;
        t.labelSpacing = 0.01f;
        t.figure = 0.92f;
        t.fonts = new String[] { "GoogleSansFlex-Round-Light.ttf", "GoogleSansFlex-Round-Light.ttf", "GoogleSansFlex-Round-Regular.ttf", "GoogleSansFlex-Round-Medium.ttf", "GoogleSansFlex-Round-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF11140F; d.card = 0xFF22281E; d.cardFilled = 0xFF2A3025; d.cardTint = 0xFF3A4331; d.cardEdge = 0xFF333A2C;
        d.text = 0xFFE6EBDD; d.text2 = 0xFFB9C2AC; d.text3 = 0xFF66705A; d.album = 0xFF949D87; d.artBg = 0xFF2D3427;
        d.pillEdge = 0xFF4A5340; d.menuBg = 0xFF262B22; d.menuEdge = 0xFF343B2D; d.track = 0x38E6EBDD; d.ripple = 0x26E3E8DA;
        d.selected = 0xFF343B2C; d.scrim = 0x990A0C08; d.editVeil = 0x80101410; d.bright = 0xFFE6EBDD; d.accent = 0xFFB9D49A; d.second = 0xFFE9C392;
        d.disc = new float[] { 0.13f, 0.15f, 0.11f }; d.ring = new float[] { 0.48f, 0.54f, 0.40f };
        Palette l = t.light;
        l.bg = 0xFFEEF1E4; l.card = 0xFFF8FAF1; l.cardFilled = 0xFFFFFFFF; l.cardTint = 0xFFD3E0C0; l.cardEdge = 0xFFD9DECD;
        l.text = 0xFF1A1D16; l.text2 = 0xFF4C5344; l.text3 = 0xFFA0A792; l.album = 0xFF6E765E; l.artBg = 0xFFDFE5D2;
        l.pillEdge = 0xFFBEC6AF; l.menuBg = 0xFFFAFBF4; l.menuEdge = 0xFFDDE2D0; l.track = 0x331A1D16; l.ripple = 0x1A1A1D16;
        l.selected = 0xFFDCE5CB; l.scrim = 0x4D1A1D16; l.editVeil = 0x66FFFFFF; l.bright = 0xFF1A1D16; l.accent = 0xFF4C662B; l.second = 0xFF8A5A22;
        l.disc = new float[] { 0.88f, 0.90f, 0.84f }; l.ring = new float[] { 0.66f, 0.72f, 0.58f };
        return t;
    }

    /**
     * An instrument drawn on squared paper: right angles, one blue, signals running along the lines.
     * After IBM's Carbon: its greys and blue, its spacing in steps of 8, its typeface.
     */
    private static Theme carbone() {
        Theme t = new Theme("carbone", "Carbone") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                int f = style == 1 ? l ? 0xFFF4F4F4 : 0xFF262626 : l ? 0xC4F7F7F7 : 0xB01C1C1C, e = style == 1 ? 0 : l ? 0xFFD8D8D8 : 0xFF363636;
                Pane p = new Pane(f, f, e, e, radius);
                return style == 1 ? p : p.corners(l ? 0xFF6F6F6F : 0xFF8D8D8D);
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.trace = RULER;
        t.play = SQUARE;
        t.glow = 0;
        t.motion = Motion.FULL;
        t.style = Motion.SUBTLE;
        t.backdrop = Backdrop.MOVING;
        t.scenery = Backdrop.GRID;
        t.wash = new int[] { 0xFF00102F, 0xFFE6EFFF };
        t.washed = 0.86f;
        t.gap = 8;
        t.corners = 0;
        t.radii = new int[] { 0, 8, 24 };
        t.pillRadius = 0;
        t.roundness = 0;
        t.labelCaps = false;
        t.labelSpacing = 0.02f;
        t.figure = 0.92f;
        t.fonts = new String[] { "NyxSans-Light.ttf", "NyxSans-Light.ttf", "NyxSans-Regular.ttf", "NyxSans-Medium.ttf", "NyxSans-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF121212; d.card = 0xFF1C1C1C; d.cardFilled = 0xFF262626; d.cardTint = 0xFF333333; d.cardEdge = 0xFF393939;
        d.text = 0xFFF4F4F4; d.text2 = 0xFFC6C6C6; d.text3 = 0xFF6F6F6F; d.album = 0xFF8D8D8D; d.artBg = 0xFF2A2A2A;
        d.pillEdge = 0xFF525252; d.menuBg = 0xFF262626; d.menuEdge = 0xFF525252; d.track = 0xFF393939; d.ripple = 0x26FFFFFF;
        d.selected = 0xFF353535; d.scrim = 0xA6000000; d.editVeil = 0x88000000; d.bright = 0xFFF4F4F4; d.accent = 0xFF4589FF; d.second = 0xFF3DDBD9;
        d.disc = new float[] { 0.12f, 0.12f, 0.12f }; d.ring = new float[] { 0.27f, 0.54f, 1f };
        Palette l = t.light;
        l.bg = 0xFFFFFFFF; l.card = 0xFFF6F6F6; l.cardFilled = 0xFFF4F4F4; l.cardTint = 0xFFE0E0E0; l.cardEdge = 0xFFE0E0E0;
        l.text = 0xFF161616; l.text2 = 0xFF525252; l.text3 = 0xFFA8A8A8; l.album = 0xFF6F6F6F; l.artBg = 0xFFE4E4E4;
        l.pillEdge = 0xFFC6C6C6; l.menuBg = 0xFFFFFFFF; l.menuEdge = 0xFFC6C6C6; l.track = 0xFFDCDCDC; l.ripple = 0x1A000000;
        l.selected = 0xFFE0E0E0; l.scrim = 0x59000000; l.editVeil = 0x66FFFFFF; l.bright = 0xFF161616; l.accent = 0xFF0F62FE; l.second = 0xFF007D79;
        l.disc = new float[] { 0.93f, 0.93f, 0.93f }; l.ring = new float[] { 0.06f, 0.38f, 1f };
        return t;
    }

    /** Plates of brushed steel with a polished rim, over folds of steel; a touch of bronze. */
    private static Theme metal() {
        Theme t = new Theme("metal", "Métal") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                return l ? new Metal(0xF2F6F8F9, 0xF0DDE2E6, style == 0, true, radius) : new Metal(0xF0272C31, 0xF2131619, style == 0, false, radius);
            }
        };
        t.metal = t.landscape = t.wave = t.rail = true;
        t.play = KNOB;
        t.glow = 0;
        t.icons = PLATED;
        t.motion = Motion.FULL;
        t.style = Motion.CALM;
        t.backdrop = Backdrop.MOVING;
        t.scenery = Backdrop.METAL;
        t.wash = new int[] { 0xFF07090B, 0xFFF3F1EC };
        t.washed = 0.80f;
        t.gap = 14;
        t.radii = new int[] { 6, 20, 36 };
        t.roundness = 0.8f;
        t.labelSpacing = 0.12f;
        t.fonts = new String[] { "Barlow-Light.ttf", "Barlow-Light.ttf", "Barlow-Regular.ttf", "Barlow-Medium.ttf", "Barlow-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF0C0E10; d.card = 0xFF1C2024; d.cardFilled = 0xFF1F2428; d.cardTint = 0xFF343B42; d.cardEdge = 0xFF353C43;
        d.text = 0xFFF1F4F6; d.text2 = 0xFFB0B9C1; d.text3 = 0xFF616A73; d.album = 0xFF87919A; d.artBg = 0xFF2A3036;
        d.pillEdge = 0xFF4B545C; d.menuBg = 0xFF20252A; d.menuEdge = 0xFF59626B; d.track = 0xFF363D44; d.ripple = 0x26FFFFFF;
        d.selected = 0xFF2F363C; d.scrim = 0xA6050607; d.editVeil = 0x88050607; d.bright = 0xFFF1F4F6; d.accent = 0xFFDDBB8D; d.second = 0xFFF3F5F7;
        d.disc = new float[] { 0.13f, 0.15f, 0.16f }; d.ring = new float[] { 0.66f, 0.71f, 0.75f };
        Palette l = t.light;
        l.bg = 0xFFCDD4DA; l.card = 0xFFEAEDF0; l.cardFilled = 0xFFF4F6F7; l.cardTint = 0xFFD5DBE0; l.cardEdge = 0xFFC3CAD0;
        l.text = 0xFF14181B; l.text2 = 0xFF4A535B; l.text3 = 0xFF98A2AB; l.album = 0xFF68727B; l.artBg = 0xFFD5DBE0;
        l.pillEdge = 0xFFA9B2BA; l.menuBg = 0xFFF1F3F5; l.menuEdge = 0xFFA9B2BA; l.track = 0xFFC2C9CF; l.ripple = 0x1F000000;
        l.selected = 0xFFD3DADF; l.scrim = 0x59101418; l.editVeil = 0x66FFFFFF; l.bright = 0xFF14181B; l.accent = 0xFF85592A; l.second = 0xFF2B3238;
        l.disc = new float[] { 0.84f, 0.86f, 0.88f }; l.ring = new float[] { 0.52f, 0.57f, 0.61f };
        return t;
    }

    /** Sheets of paper by a window, the shadow of leaves passing over them; ink, a book's typeface, a brick red. */
    private static Theme papier() {
        Theme t = new Theme("papier", "Papier") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                if (style == 1) return l ? new Pane(0xFFFFFBF3, 0xFFFBF5E9, 0, 0, radius) : new Pane(0xFF2B241D, 0xFF261F19, 0, 0, radius);
                return l ? new Pane(0xB8FFFCF5, 0xA8FCF6EA, 0xE6FFFFFF, 0x4D7A5A38, radius) : new Pane(0x8C2E261E, 0x9C231C17, 0x40FFE2BC, 0x14FFE2BC, radius);
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.trace = INK;
        t.glow = 0.34f;
        t.motion = Motion.FULL;
        t.style = Motion.CALM;
        t.backdrop = Backdrop.MOVING;
        t.scenery = Backdrop.LEAVES;
        t.wash = new int[] { 0xFF2A1C12, 0xFFFBF1DF };
        t.washed = 0.72f;
        t.gap = 16;
        t.radii = new int[] { 2, 12, 28 };
        t.pillRadius = 10;
        t.roundness = 0.5f;
        t.labelCaps = false;
        t.labelSpacing = 0.01f;
        t.figure = 0.97f;
        t.fonts = new String[] { "Newsreader-Display-Light.ttf", "Newsreader-Display-Light.ttf", "InstrumentSans-Regular.ttf", "InstrumentSans-Medium.ttf", "Newsreader-Display-Medium.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF16110D; d.card = 0xFF251F19; d.cardFilled = 0xFF2B241D; d.cardTint = 0xFF3D3329; d.cardEdge = 0xFF3A3027;
        d.text = 0xFFF5EAD8; d.text2 = 0xFFC6B59D; d.text3 = 0xFF75675A; d.album = 0xFF9C8C78; d.artBg = 0xFF332A22;
        d.pillEdge = 0xFF574939; d.menuBg = 0xFF2A231C; d.menuEdge = 0xFF4A3E32; d.track = 0xFF43382D; d.ripple = 0x26FFE2BC;
        d.selected = 0xFF3A3027; d.scrim = 0x990D0906; d.editVeil = 0x80110C08; d.bright = 0xFFF5EAD8; d.accent = 0xFFE59468; d.second = 0xFFE6C77F;
        d.disc = new float[] { 0.16f, 0.13f, 0.10f }; d.ring = new float[] { 0.62f, 0.50f, 0.36f };
        Palette l = t.light;
        l.bg = 0xFFE9DFCE; l.card = 0xFFFBF6EB; l.cardFilled = 0xFFFFFBF3; l.cardTint = 0xFFEBDFCA; l.cardEdge = 0xFFDFD2BC;
        l.text = 0xFF241A12; l.text2 = 0xFF66543F; l.text3 = 0xFFAE9D86; l.album = 0xFF857158; l.artBg = 0xFFECE1CE;
        l.pillEdge = 0xFFC9B89D; l.menuBg = 0xFFFDF9F0; l.menuEdge = 0xFFD8C9B0; l.track = 0xFFDCCDB5; l.ripple = 0x1F3B2412;
        l.selected = 0xFFEBDFC9; l.scrim = 0x4D241A12; l.editVeil = 0x66FFFBF3; l.bright = 0xFF241A12; l.accent = 0xFFA53F1E; l.second = 0xFF8A6A1F;
        l.disc = new float[] { 0.91f, 0.87f, 0.80f }; l.ring = new float[] { 0.70f, 0.58f, 0.42f };
        return t;
    }

    /** Black liquid metal under dark glass; colour comes only from the film of oil on it. */
    private static Theme mercure() {
        Theme t = new Theme("mercure", "Mercure") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                if (style == 1) return l ? new Lens(0xE6FFFFFF, 0xDCF5F5F9, 0, 0, radius) : new Lens(0xC4141419, 0xD60B0B0F, 0, 0, radius);
                return l ? new Lens(0x8CFFFFFF, 0x66F6F6FB, 0xFFFFFFFF, 1, radius) : new Lens(0x73131319, 0x99070709, 0xE0FFFFFF, 1, radius);
            }
        };
        t.glass = t.lens = t.landscape = t.wave = t.rail = t.relief = true;
        t.film = 0.8f;
        t.play = DISC;
        t.icons = GLOWING;
        t.glow = 0.7f;
        t.motion = Motion.FULL;
        t.style = Motion.CALM;
        t.backdrop = Backdrop.MOVING;
        t.scenery = Backdrop.CHROME;
        t.gap = 14;
        t.radii = new int[] { 10, 30, 48 };
        t.labelCaps = false;
        t.labelSpacing = 0.01f;
        t.figure = 0.90f;
        t.fonts = new String[] { "SpaceGrotesk-Light.ttf", "SpaceGrotesk-Regular.ttf", "SpaceGrotesk-Regular.ttf", "SpaceGrotesk-Medium.ttf", "SpaceGrotesk-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF050507; d.card = 0xFF121217; d.cardFilled = 0xFF15151A; d.cardTint = 0xFF24242C; d.cardEdge = 0x26FFFFFF;
        d.text = 0xFFF7F7FB; d.text2 = 0xFFBDBDC9; d.text3 = 0xFF6C6C7A; d.album = 0xFF9595A3; d.artBg = 0x1FFFFFFF;
        d.pillEdge = 0xFF3E3E4A; d.menuBg = 0xF516161C; d.menuEdge = 0x3DFFFFFF; d.track = 0x2EFFFFFF; d.ripple = 0x2EFFFFFF;
        d.selected = 0xFF26262F; d.scrim = 0x99020203; d.editVeil = 0x80020203; d.bright = 0xFFFFFFFF; d.accent = 0xFFC7CCFF; d.second = 0xFFFFB3C4;
        d.disc = new float[] { 0.09f, 0.09f, 0.11f }; d.ring = new float[] { 0.56f, 0.57f, 0.70f };
        Palette l = t.light;
        l.bg = 0xFFE6E8EE; l.card = 0xFFF6F7FA; l.cardFilled = 0xFFFFFFFF; l.cardTint = 0xFFDFE1EA; l.cardEdge = 0x1F12121C;
        l.text = 0xFF13131A; l.text2 = 0xFF50505F; l.text3 = 0xFF9696A6; l.album = 0xFF6D6D7D; l.artBg = 0x66FFFFFF;
        l.pillEdge = 0xFFC2C4D2; l.menuBg = 0xF7FAFAFC; l.menuEdge = 0xFFFFFFFF; l.track = 0x2412121C; l.ripple = 0x1A000000;
        l.selected = 0xFFDCDEE8; l.scrim = 0x5212121C; l.editVeil = 0x66FFFFFF; l.bright = 0xFF13131A; l.accent = 0xFF5B54C8; l.second = 0xFFB5487C;
        l.disc = new float[] { 0.87f, 0.87f, 0.90f }; l.ring = new float[] { 0.62f, 0.62f, 0.72f };
        return t;
    }

    /** The road at night, the shutter left open: red one way, white the other; narrow figures as on a dashboard. */
    private static Theme sillage() {
        Theme t = new Theme("sillage", "Sillage") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                boolean edge = style == 0;
                return l ? new Pane(0xD6FBFAF8, 0xC7F3F1EE, edge ? 0xFFFFFFFF : 0, edge ? 0x24201010 : 0, radius)
                        : new Pane(0xB8111318, 0xC708090C, edge ? 0x38FFFFFF : 0, edge ? 0x3DFF4A3C : 0, radius);
            }
        };
        t.landscape = t.wave = t.rail = t.relief = true;
        t.trace = LINE;
        t.play = DISC;
        t.glow = 0.5f;
        t.motion = Motion.FULL;
        t.style = Motion.SNAPPY;
        t.backdrop = Backdrop.MOVING;
        t.scenery = Backdrop.TRAILS;
        t.gap = 12;
        t.radii = new int[] { 4, 18, 34 };
        t.roundness = 0.8f;
        t.labelSpacing = 0.08f;
        t.figure = 1.14f;
        t.fonts = new String[] { "NyxNarrow-Light.ttf", "NyxNarrow-Light.ttf", "Barlow-Regular.ttf", "Barlow-Medium.ttf", "NyxNarrow-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF07080B; d.card = 0xFF111318; d.cardFilled = 0xFF15171C; d.cardTint = 0xFF24262D; d.cardEdge = 0xFF26282F;
        d.text = 0xFFF8F5F1; d.text2 = 0xFFB4AFA9; d.text3 = 0xFF625F5C; d.album = 0xFF8D8985; d.artBg = 0xFF1D1F25;
        d.pillEdge = 0xFF3C3E46; d.menuBg = 0xFF16181D; d.menuEdge = 0xFF3C3E46; d.track = 0xFF2B2D34; d.ripple = 0x26FFFFFF;
        d.selected = 0xFF26282F; d.scrim = 0xA6030405; d.editVeil = 0x88030405; d.bright = 0xFFF8F5F1; d.accent = 0xFFFF5242; d.second = 0xFFFFB45E;
        d.disc = new float[] { 0.10f, 0.10f, 0.12f }; d.ring = new float[] { 0.80f, 0.24f, 0.19f };
        Palette l = t.light;
        l.bg = 0xFFEBE9E6; l.card = 0xFFF9F8F6; l.cardFilled = 0xFFFFFFFF; l.cardTint = 0xFFE3E0DB; l.cardEdge = 0xFFDAD6D1;
        l.text = 0xFF17130F; l.text2 = 0xFF5D5650; l.text3 = 0xFFA8A19A; l.album = 0xFF7B746D; l.artBg = 0xFFE5E2DD;
        l.pillEdge = 0xFFC9C4BD; l.menuBg = 0xFFFCFBF9; l.menuEdge = 0xFFD3CEC7; l.track = 0xFFD9D5CF; l.ripple = 0x1A000000;
        l.selected = 0xFFE2DED8; l.scrim = 0x5917130F; l.editVeil = 0x66FFFFFF; l.bright = 0xFF17130F; l.accent = 0xFFCB2A1E; l.second = 0xFFB06A10;
        l.disc = new float[] { 0.89f, 0.88f, 0.86f }; l.ring = new float[] { 0.80f, 0.20f, 0.15f };
        return t;
    }

    /** Drops of water over a lagoon: thick clear glass, the net of light on the bottom moving behind it. */
    private static Theme lagon() {
        Theme t = new Theme("lagon", "Lagon") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                if (style == 1) return l ? new Lens(0xE8FFFFFF, 0xDCF1FAFA, 0, 0, radius) : new Lens(0xBD0B2B36, 0xCC061C25, 0, 0, radius);
                return l ? new Lens(0xA8FFFFFF, 0x8CF4FCFC, 0xFFFFFFFF, 1.2f, radius) : new Lens(0x70082834, 0x8F041A23, 0xD0E4FFFB, 1.2f, radius);
            }
        };
        t.glass = t.lens = t.landscape = t.wave = t.rail = t.relief = true;
        t.trace = WAVY;
        t.play = DISC;
        t.icons = GLOWING;
        t.motion = Motion.FULL;
        t.style = Motion.SPRINGY;
        t.backdrop = Backdrop.MOVING;
        t.scenery = Backdrop.WATER;
        t.blur = 1;
        t.gap = 16;
        t.radii = new int[] { 20, 40, 60 };
        t.roundness = 1.3f;
        t.labelCaps = false;
        t.labelSpacing = 0.01f;
        t.figure = 0.92f;
        t.fonts = new String[] { "GoogleSansFlex-Round-Light.ttf", "GoogleSansFlex-Round-Regular.ttf", "GoogleSansFlex-Round-Regular.ttf", "GoogleSansFlex-Round-Medium.ttf", "GoogleSansFlex-Round-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF04141C; d.card = 0xFF0C2731; d.cardFilled = 0xFF0E2B36; d.cardTint = 0xFF163C48; d.cardEdge = 0x26E4FFFB;
        d.text = 0xFFF3FDFC; d.text2 = 0xFFB4D2D5; d.text3 = 0xFF668A91; d.album = 0xFF8FB2B7; d.artBg = 0x24E4FFFB;
        d.pillEdge = 0xFF32606B; d.menuBg = 0xF50D2933; d.menuEdge = 0x40E4FFFB; d.track = 0x33E4FFFB; d.ripple = 0x2EE4FFFB;
        d.selected = 0xFF174250; d.scrim = 0x8C010A0F; d.editVeil = 0x7A010A0F; d.bright = 0xFFF3FDFC; d.accent = 0xFF6FF0DC; d.second = 0xFFFFC98F;
        d.disc = new float[] { 0.05f, 0.17f, 0.20f }; d.ring = new float[] { 0.36f, 0.78f, 0.74f };
        Palette l = t.light;
        l.bg = 0xFFDDF3F4; l.card = 0xFFF4FCFC; l.cardFilled = 0xFFFFFFFF; l.cardTint = 0xFFCDEBEC; l.cardEdge = 0x1F06313A;
        l.text = 0xFF062329; l.text2 = 0xFF2F5A61; l.text3 = 0xFF76A0A6; l.album = 0xFF4C777D; l.artBg = 0x66FFFFFF;
        l.pillEdge = 0xFFA4CDD1; l.menuBg = 0xF7F7FDFD; l.menuEdge = 0xFFFFFFFF; l.track = 0x2606313A; l.ripple = 0x1A00252B;
        l.selected = 0xFFCBE9EB; l.scrim = 0x4D06313A; l.editVeil = 0x66FFFFFF; l.bright = 0xFF062329; l.accent = 0xFF006D77; l.second = 0xFFB2521F;
        l.disc = new float[] { 0.82f, 0.92f, 0.93f }; l.ring = new float[] { 0.30f, 0.64f, 0.67f };
        return t;
    }

    /** Greys with nothing to add: thin lines, small corners, a map's contours far behind. After shadcn/ui. */
    private static Theme zinc() {
        Theme t = new Theme("zinc", "Zinc") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                int f = style == 1 ? l ? 0xFFFFFFFF : 0xFF18181B : l ? 0xE6FFFFFF : 0xE00C0C0E, e = style == 1 ? 0 : l ? 0xFFE0E0E4 : 0xFF2A2A2E;
                return new Pane(f, f, e, e, radius);
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.trace = LINE;
        t.play = SQUARE;
        t.glow = 0;
        t.motion = Motion.FULL;
        t.style = Motion.SUBTLE;
        t.backdrop = Backdrop.MOVING;
        t.scenery = Backdrop.RELIEF;
        t.gap = 12;
        t.radii = new int[] { 4, 14, 24 };
        t.pillRadius = 10;
        t.roundness = 0.45f;
        t.labelCaps = false;
        t.labelSpacing = 0.005f;
        t.figure = 0.92f;
        t.fonts = new String[] { "Geist-Light.ttf", "Geist-Regular.ttf", "Geist-Regular.ttf", "Geist-Medium.ttf", "Geist-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF09090B; d.card = 0xFF0F0F11; d.cardFilled = 0xFF18181B; d.cardTint = 0xFF27272A; d.cardEdge = 0xFF27272A;
        d.text = 0xFFFAFAFA; d.text2 = 0xFFA1A1AA; d.text3 = 0xFF58585F; d.album = 0xFF7A7A83; d.artBg = 0xFF1C1C1F;
        d.pillEdge = 0xFF37373C; d.menuBg = 0xFF121214; d.menuEdge = 0xFF2E2E32; d.track = 0xFF2A2A2E; d.ripple = 0x1FFFFFFF;
        d.selected = 0xFF27272A; d.scrim = 0xA6000000; d.editVeil = 0x88000000; d.bright = 0xFFFAFAFA; d.accent = 0xFFFAFAFA; d.second = 0xFF8B8B94;
        d.disc = new float[] { 0.10f, 0.10f, 0.11f }; d.ring = new float[] { 0.40f, 0.40f, 0.42f };
        Palette l = t.light;
        l.bg = 0xFFFAFAFA; l.card = 0xFFFFFFFF; l.cardFilled = 0xFFFFFFFF; l.cardTint = 0xFFEDEDF0; l.cardEdge = 0xFFE4E4E7;
        l.text = 0xFF09090B; l.text2 = 0xFF63636C; l.text3 = 0xFFA6A6AF; l.album = 0xFF85858F; l.artBg = 0xFFF0F0F2;
        l.pillEdge = 0xFFD9D9DE; l.menuBg = 0xFFFFFFFF; l.menuEdge = 0xFFE0E0E4; l.track = 0xFFE2E2E6; l.ripple = 0x14000000;
        l.selected = 0xFFEAEAED; l.scrim = 0x59000000; l.editVeil = 0x66FFFFFF; l.bright = 0xFF09090B; l.accent = 0xFF18181B; l.second = 0xFF8B8B94;
        l.disc = new float[] { 0.93f, 0.93f, 0.94f }; l.ring = new float[] { 0.66f, 0.66f, 0.69f };
        return t;
    }

    /** Woven carbon and a stripe of paint: leaning figures, lamps of a rev counter, tabs of colour on the panels. */
    private static Theme apex() {
        Theme t = new Theme("apex", "Apex") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                boolean edge = style == 0;
                Pane p = l ? new Pane(0xEBFFFFFF, 0xDEF4F5F7, edge ? 0xFFFFFFFF : 0, edge ? 0x3314161A : 0, radius)
                        : new Pane(0xDB16181C, 0xE60A0B0D, edge ? 0x40FFFFFF : 0, edge ? 0x1FFFFFFF : 0, radius);
                return edge ? p.trim(Pane.TAB, l ? 0xFFFFC800 : 0xFFFFD400) : p;
            }
        };
        t.landscape = t.wave = t.rail = t.relief = true;
        t.trace = LAMPS;
        t.play = SLANT;
        t.icons = FLAT;
        t.glow = 0.4f;
        t.motion = Motion.FULL;
        t.style = Motion.SNAPPY;
        t.backdrop = Backdrop.MOVING;
        t.scenery = Backdrop.FIBRE;
        t.gap = 12;
        t.radii = new int[] { 3, 14, 30 };
        t.pillRadius = 8;
        t.roundness = 0.4f;
        t.labelSpacing = 0.07f;
        t.figure = 1.16f;
        t.fonts = new String[] { "BarlowRace-Medium.ttf", "BarlowRace-Medium.ttf", "Barlow-Regular.ttf", "Barlow-Medium.ttf", "BarlowRace-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF08090A; d.card = 0xFF131518; d.cardFilled = 0xFF181A1E; d.cardTint = 0xFF292C32; d.cardEdge = 0xFF2A2D33;
        d.text = 0xFFF7F7F5; d.text2 = 0xFFB3B5B8; d.text3 = 0xFF63666B; d.album = 0xFF8C8F94; d.artBg = 0xFF202328;
        d.pillEdge = 0xFF42464D; d.menuBg = 0xFF181A1E; d.menuEdge = 0xFF42464D; d.track = 0xFF2F3238; d.ripple = 0x26FFFFFF;
        d.selected = 0xFF2B2E34; d.scrim = 0xA6040405; d.editVeil = 0x88040405; d.bright = 0xFFF7F7F5; d.accent = 0xFFFFD400; d.second = 0xFFFF4A2E;
        d.disc = new float[] { 0.10f, 0.10f, 0.11f }; d.ring = new float[] { 1f, 0.83f, 0f };
        Palette l = t.light;
        l.bg = 0xFFEDEEF0; l.card = 0xFFFBFBFC; l.cardFilled = 0xFFFFFFFF; l.cardTint = 0xFFE2E4E8; l.cardEdge = 0xFFD9DCE0;
        l.text = 0xFF121316; l.text2 = 0xFF55585E; l.text3 = 0xFFA2A6AD; l.album = 0xFF74787F; l.artBg = 0xFFE4E6E9;
        l.pillEdge = 0xFFC4C8CE; l.menuBg = 0xFFFDFDFD; l.menuEdge = 0xFFCDD1D6; l.track = 0xFFD5D8DD; l.ripple = 0x1A000000;
        l.selected = 0xFFE1E3E7; l.scrim = 0x59121316; l.editVeil = 0x66FFFFFF; l.bright = 0xFF121316; l.accent = 0xFFC2330F; l.second = 0xFF121316;
        l.disc = new float[] { 0.89f, 0.90f, 0.91f }; l.ring = new float[] { 1f, 0.78f, 0f };
        return t;
    }

    /** The cabin of a grand tourer: quilted leather, panels of black lacquer with a thread of brass, engraved capitals. */
    private static Theme sellerie() {
        Theme t = new Theme("sellerie", "Sellerie") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                boolean edge = style == 0;
                Pane p = l ? new Pane(0xF5FFFCF6, 0xEBF7F0E4, edge ? 0xFFC9A26C : 0, edge ? 0xFF9A7040 : 0, radius)
                        : new Pane(0xF010231C, 0xF5060D0A, edge ? 0xD9E8C48E : 0, edge ? 0x73A57B47 : 0, radius);
                return edge ? p.trim(Pane.INNER, l ? 0x3D9A7040 : 0x29E8C48E) : p;
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.trace = LINE;
        t.play = KNOB;
        t.knob = new int[] { 0xFFF0D6A8, 0xFF86602F, 0xFFF3DDB4, 0xFFA87C46, 0xFF1A120A };
        t.glow = 0.22f;
        t.motion = Motion.FULL;
        t.style = Motion.CALM;
        t.backdrop = Backdrop.MOVING;
        t.scenery = Backdrop.QUILT;
        t.wash = new int[] { 0xFF08130E, 0xFFFFF3DC };
        t.washed = 0.80f;
        t.gap = 16;
        t.radii = new int[] { 3, 20, 36 };
        t.roundness = 0.8f;
        t.labelSpacing = 0.14f;
        t.figure = 0.92f;
        t.fonts = new String[] { "NyxRoman-Regular.ttf", "NyxRoman-Regular.ttf", "Jost-Regular.ttf", "Jost-Medium.ttf", "NyxRoman-Regular.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF070D0A; d.card = 0xFF0D1A15; d.cardFilled = 0xFF12211B; d.cardTint = 0xFF21362D; d.cardEdge = 0xFF2A3D30;
        d.text = 0xFFF8EFDF; d.text2 = 0xFFC2B199; d.text3 = 0xFF74654F; d.album = 0xFF9C8A70; d.artBg = 0xFF1A2C24;
        d.pillEdge = 0xFF54593C; d.menuBg = 0xFF11201A; d.menuEdge = 0xFF666643; d.track = 0xFF2A3E34; d.ripple = 0x26F3D9AC;
        d.selected = 0xFF22382E; d.scrim = 0xA6050302; d.editVeil = 0x88050302; d.bright = 0xFFF8EFDF; d.accent = 0xFFE8C48E; d.second = 0xFFB4793C;
        d.disc = new float[] { 0.06f, 0.13f, 0.10f }; d.ring = new float[] { 0.80f, 0.64f, 0.42f };
        Palette l = t.light;
        l.bg = 0xFFE3E6DB; l.card = 0xFFFBF6EC; l.cardFilled = 0xFFFFFCF6; l.cardTint = 0xFFEADFCD; l.cardEdge = 0xFFDCCDB5;
        l.text = 0xFF21170E; l.text2 = 0xFF665440; l.text3 = 0xFFAD9B83; l.album = 0xFF82705A; l.artBg = 0xFFEBE0CE;
        l.pillEdge = 0xFFC8B491; l.menuBg = 0xFFFDF9F1; l.menuEdge = 0xFFC9AE84; l.track = 0xFFDBCDB6; l.ripple = 0x1F3B2412;
        l.selected = 0xFFE9DDCA; l.scrim = 0x5921170E; l.editVeil = 0x66FFFCF6; l.bright = 0xFF21170E; l.accent = 0xFF85592A; l.second = 0xFF1F5A45;
        l.disc = new float[] { 0.90f, 0.86f, 0.79f }; l.ring = new float[] { 0.66f, 0.49f, 0.28f };
        return t;
    }

    /** Indoors on a winter evening: strings of lamps out of focus, felt patches sewn by hand, soft round letters. */
    private static Theme cocon() {
        Theme t = new Theme("cocon", "Cocon") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                Pane p = l ? new Pane(0xCCFFFBF4, 0xBDFBF1E4, 0, 0, radius) : new Pane(0xB83A2A25, 0xC72A1E1B, 0, 0, radius);
                return style == 0 ? p.trim(Pane.STITCH, l ? 0x59B0683E : 0x42FFCB92) : p;
            }
        };
        t.landscape = t.wave = t.rail = t.relief = true;
        t.trace = GARLAND;
        t.play = DISC;
        t.icons = FLAT;
        t.glow = 0.5f;
        t.motion = Motion.FULL;
        t.style = Motion.CALM;
        t.backdrop = Backdrop.MOVING;
        t.scenery = Backdrop.LAMPS;
        t.gap = 16;
        t.radii = new int[] { 16, 36, 54 };
        t.roundness = 1.3f;
        t.labelCaps = false;
        t.labelSpacing = 0.01f;
        t.figure = 0.92f;
        t.fonts = new String[] { "Nunito-Regular.ttf", "Nunito-Medium.ttf", "Nunito-Regular.ttf", "Nunito-Medium.ttf", "Nunito-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF17100E; d.card = 0xFF31231F; d.cardFilled = 0xFF382823; d.cardTint = 0xFF503A31; d.cardEdge = 0xFF46332C;
        d.text = 0xFFFFF2E2; d.text2 = 0xFFD8BFAC; d.text3 = 0xFF86705F; d.album = 0xFFAE9482; d.artBg = 0xFF432F29;
        d.pillEdge = 0xFF6B5043; d.menuBg = 0xFF33241F; d.menuEdge = 0xFF5A4238; d.track = 0xFF59423A; d.ripple = 0x26FFD9B0;
        d.selected = 0xFF4C362E; d.scrim = 0x990C0706; d.editVeil = 0x800C0706; d.bright = 0xFFFFF2E2; d.accent = 0xFFFFBE73; d.second = 0xFFF08A6A;
        d.disc = new float[] { 0.17f, 0.12f, 0.11f }; d.ring = new float[] { 0.86f, 0.62f, 0.38f };
        Palette l = t.light;
        l.bg = 0xFFF6EADD; l.card = 0xFFFEF8F0; l.cardFilled = 0xFFFFFCF7; l.cardTint = 0xFFF5DFC9; l.cardEdge = 0xFFEDDAC6;
        l.text = 0xFF35211A; l.text2 = 0xFF78594A; l.text3 = 0xFFBCA08E; l.album = 0xFF947565; l.artBg = 0xFFF6E3D0;
        l.pillEdge = 0xFFDFC2AA; l.menuBg = 0xFFFFFAF3; l.menuEdge = 0xFFE6CDB6; l.track = 0xFFEBD5C0; l.ripple = 0x1F5A2A12;
        l.selected = 0xFFF4E0CB; l.scrim = 0x4D35211A; l.editVeil = 0x66FFFBF4; l.bright = 0xFF35211A; l.accent = 0xFFA6481F; l.second = 0xFFB8433F;
        l.disc = new float[] { 0.95f, 0.90f, 0.84f }; l.ring = new float[] { 0.80f, 0.55f, 0.34f };
        return t;
    }

    /** A window on the sky there is outside: its light, its clouds, its rain running down the glass; the accent follows. */
    private static Theme ciel() {
        Theme t = new Theme("ciel", "Ciel") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                if (style == 1) return l ? new Lens(0xE6FFFFFF, 0xDCF4F7FA, 0, 0, radius) : new Lens(0xC2111A26, 0xD00B121B, 0, 0, radius);
                return l ? new Lens(0x9EFFFFFF, 0x85F7FAFC, 0xFFFFFFFF, 1, radius) : new Lens(0x7A101A28, 0x960A121D, 0xC8FFFFFF, 1, radius);
            }
        };
        t.glass = t.lens = t.landscape = t.wave = t.rail = t.relief = true;
        t.trace = BARS;
        t.play = DISC;
        t.icons = GLOWING;
        t.glow = 0.5f;
        t.motion = Motion.FULL;
        t.style = Motion.CALM;
        t.backdrop = Backdrop.MOVING;
        t.scenery = Backdrop.HEAVEN;
        t.blur = 1;
        t.gap = 14;
        t.radii = new int[] { 12, 30, 48 };
        t.labelCaps = false;
        t.labelSpacing = 0.01f;
        t.figure = 0.94f;
        t.fonts = new String[] { "Figtree-Light.ttf", "Figtree-Regular.ttf", "Figtree-Regular.ttf", "Figtree-Medium.ttf", "Figtree-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF0A1019; d.card = 0xFF141D29; d.cardFilled = 0xFF17212E; d.cardTint = 0xFF243142; d.cardEdge = 0x26FFFFFF;
        d.text = 0xFFF9FBFD; d.text2 = 0xFFCAD4DF; d.text3 = 0xFF8492A2; d.album = 0xFFA6B3C1; d.artBg = 0x24FFFFFF;
        d.pillEdge = 0xFF485768; d.menuBg = 0xF5182230; d.menuEdge = 0x40FFFFFF; d.track = 0x38FFFFFF; d.ripple = 0x2EFFFFFF;
        d.selected = 0xFF273547; d.scrim = 0x8C040810; d.editVeil = 0x7A040810; d.bright = 0xFFFFFFFF; d.accent = 0xFFFFD56B; d.second = 0xFF8FD0FF;
        d.disc = new float[] { 0.10f, 0.14f, 0.19f }; d.ring = new float[] { 0.48f, 0.57f, 0.68f };
        Palette l = t.light;
        l.bg = 0xFFE7EFF6; l.card = 0xFFF7FAFC; l.cardFilled = 0xFFFFFFFF; l.cardTint = 0xFFDCE7F0; l.cardEdge = 0x1F0E1C2A;
        l.text = 0xFF0D1722; l.text2 = 0xFF3F5061; l.text3 = 0xFF7F91A2; l.album = 0xFF5A6D7F; l.artBg = 0x66FFFFFF;
        l.pillEdge = 0xFFB5C4D2; l.menuBg = 0xF7FAFCFD; l.menuEdge = 0xFFFFFFFF; l.track = 0x2B0E1C2A; l.ripple = 0x1A000000;
        l.selected = 0xFFD7E3ED; l.scrim = 0x4D0D1722; l.editVeil = 0x66FFFFFF; l.bright = 0xFF0D1722; l.accent = 0xFF0B63A8; l.second = 0xFF9A6200;
        l.disc = new float[] { 0.86f, 0.90f, 0.94f }; l.ring = new float[] { 0.56f, 0.67f, 0.77f };
        return t;
    }

    /** The dashboard of an old saloon: burr walnut, round instruments rimmed with chrome, cream figures, a red needle. */
    private static Theme heritage() {
        Theme t = new Theme("heritage", "Héritage") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                boolean edge = style == 0;
                Pane p = l ? new Pane(0xFAFBF5E6, 0xF7EDE2C9, 0, 0, radius) : new Pane(0xF51D1916, 0xFA0B0908, 0, 0, radius);
                return edge ? p.trim(Pane.CHROME, l ? 0xFFFFFFFF : 0xFFF1EEE6, l ? 0xFF8D8778 : 0xFF6A655C) : p;
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = NEEDLE;
        t.play = KNOB;
        t.knob = new int[] { 0xFFF6F3EC, 0xFF77716A, 0xFFFFFFFF, 0xFF9C968A, 0xFF17120E };
        t.icons = PLATED;
        t.dials = true;
        t.glow = 0;
        t.style = Motion.CALM;
        t.scenery = Backdrop.WOOD;
        t.wash = new int[] { 0xFF1A0F08, 0xFFFFF0D2 };
        t.washed = 0.45f;
        t.gap = 16;
        t.radii = new int[] { 6, 26, 44 };
        t.labelSpacing = 0.12f;
        t.figure = 1.04f;
        t.fonts = new String[] { "NyxDeco-Light.ttf", "NyxDeco-Regular.ttf", "Cabin-Regular.ttf", "Cabin-Medium.ttf", "NyxDeco-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF120A06; d.card = 0xFF15110E; d.cardFilled = 0xFF1C1814; d.cardTint = 0xFF302B25; d.cardEdge = 0xFF322D27;
        d.text = 0xFFF6EAD0; d.text2 = 0xFFC3B495; d.text3 = 0xFF776B57; d.album = 0xFFA5977C; d.artBg = 0xFF29251F;
        d.pillEdge = 0xFF4B453D; d.menuBg = 0xFF1E1A16; d.menuEdge = 0xFF4B453D; d.track = 0xFF39342D; d.ripple = 0x26F6EAD0;
        d.selected = 0xFF322D27; d.scrim = 0xA6090503; d.editVeil = 0x880B0604; d.bright = 0xFFF6EAD0; d.accent = 0xFFFF6A3D; d.second = 0xFFE9C58A;
        d.disc = new float[] { 0.13f, 0.11f, 0.09f }; d.ring = new float[] { 0.85f, 0.82f, 0.77f };
        Palette l = t.light;
        l.bg = 0xFFE9DCC6; l.card = 0xFFF6EEDB; l.cardFilled = 0xFFF9F4E8; l.cardTint = 0xFFDDD5C3; l.cardEdge = 0xFFDBD2C1;
        l.text = 0xFF241A10; l.text2 = 0xFF645441; l.text3 = 0xFFAB9B82; l.album = 0xFF80705B; l.artBg = 0xFFE3DBC9;
        l.pillEdge = 0xFFC4BBAA; l.menuBg = 0xFFFAF6ED; l.menuEdge = 0xFFC4BBAA; l.track = 0xFFD4CCBB; l.ripple = 0x1A241A10;
        l.selected = 0xFFDBD2C1; l.scrim = 0x59241A10; l.editVeil = 0x66FFFFFF; l.bright = 0xFF241A10; l.accent = 0xFFAE2E14; l.second = 0xFF6B4A22;
        l.disc = new float[] { 0.90f, 0.87f, 0.80f }; l.ring = new float[] { 0.61f, 0.59f, 0.54f };
        return t;
    }

    /** The car on the drawing board: white lines on blue, or blue ones on white, measures in the margins, a coloured pencil. */
    private static Theme atelier() {
        Theme t = new Theme("atelier", "Atelier") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                if (style == 1) return l ? new Pane(0xF7FFFFFF, 0xF7FFFFFF, 0, 0, radius) : new Pane(0xF0123F72, 0xF0123F72, 0, 0, radius);
                return (l ? new Pane(0xD6FBFCFE, 0xD6FBFCFE, 0, 0, radius) : new Pane(0xCC0D3463, 0xCC0D3463, 0, 0, radius)).trim(Pane.CROSS, l ? 0xB31C4E8C : 0xA6DCEBFF);
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.trace = MEASURE;
        t.play = RING;
        t.glow = 0;
        t.style = Motion.SUBTLE;
        t.scenery = Backdrop.PLAN;
        t.wash = new int[] { 0xFF0A2A52, 0xFFEFF6FF };
        t.washed = 0.86f;
        t.gap = 10;
        t.corners = 0;
        t.radii = new int[] { 0, 10, 26 };
        t.pillRadius = 0;
        t.roundness = 0;
        t.labelCaps = true;
        t.labelSpacing = 0.06f;
        t.figure = 1.08f;
        t.fonts = new String[] { "NyxTech-Regular.ttf", "NyxTech-Regular.ttf", "NyxTech-Regular.ttf", "NyxTech-Regular.ttf", "NyxTech-Regular.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF0C3059; d.card = 0xFF10396A; d.cardFilled = 0xFF173F6E; d.cardTint = 0xFF2B507C; d.cardEdge = 0xFF2C5688;
        d.text = 0xFFF2F7FF; d.text2 = 0xFFBBD2EE; d.text3 = 0xFF6F92BC; d.album = 0xFF9DB8DA; d.artBg = 0xFF244A77;
        d.pillEdge = 0xFF46678E; d.menuBg = 0xFF194170; d.menuEdge = 0xFF46678E; d.track = 0xFF345782; d.ripple = 0x26F2F7FF;
        d.selected = 0xFF2D527D; d.scrim = 0xA606182C; d.editVeil = 0x88071D35; d.bright = 0xFFF2F7FF; d.accent = 0xFFFFC857; d.second = 0xFF8FD3FF;
        d.disc = new float[] { 0.11f, 0.26f, 0.44f }; d.ring = new float[] { 0.86f, 0.92f, 1.00f };
        Palette l = t.light;
        l.bg = 0xFFEEF2F6; l.card = 0xFFFAFCFE; l.cardFilled = 0xFFFCFDFE; l.cardTint = 0xFFDEE3E9; l.cardEdge = 0xFFDBE1E7;
        l.text = 0xFF0F2B4C; l.text2 = 0xFF466180; l.text3 = 0xFF93A8C0; l.album = 0xFF657D9A; l.artBg = 0xFFE5E9EE;
        l.pillEdge = 0xFFC2CAD3; l.menuBg = 0xFFFCFEFE; l.menuEdge = 0xFFC2CAD3; l.track = 0xFFD4DBE2; l.ripple = 0x1A0F2B4C;
        l.selected = 0xFFDBE1E7; l.scrim = 0x590F2B4C; l.editVeil = 0x66FFFFFF; l.bright = 0xFF0F2B4C; l.accent = 0xFFB8321A; l.second = 0xFF1C4E8C;
        l.disc = new float[] { 0.91f, 0.92f, 0.94f }; l.ring = new float[] { 0.11f, 0.31f, 0.55f };
        return t;
    }

    /** The electronic dashboards of the eighties: figures of seven bars, green and amber on black, or black on a grey crystal. */
    private static Theme digital() {
        Theme t = new Theme("digital", "Digital 80") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                Pane p = l ? new Pane(0xF5D7DFCC, 0xF5C6D0BA, 0, 0, radius) : new Pane(0xF00A1613, 0xF5040A08, 0, 0, radius);
                return style == 0 ? p.trim(Pane.SHOCK, l ? 0xB31E2A20 : 0x993DF5C4, l ? 0xFF2A302B : 0xFF1B2422) : p;
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = SEGMENTS;
        t.play = SQUARE;
        t.ghost = true;
        t.glow = 0;
        t.style = Motion.SNAPPY;
        t.scenery = Backdrop.SEGMENT;
        t.wash = new int[] { 0xFF02120E, 0xFFD8FFF2 };
        t.washed = 0.6f;
        t.gap = 10;
        t.radii = new int[] { 0, 10, 24 };
        t.corners = 1;
        t.pillRadius = 4;
        t.roundness = 0.3f;
        t.labelSpacing = 0.08f;
        t.figure = 0.98f;
        t.fonts = new String[] { "NyxSegment-Light.ttf", "NyxSegment-Light.ttf", "Chakra-Regular.ttf", "Chakra-Medium.ttf", "NyxSegment-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF030706; d.card = 0xFF070F0D; d.cardFilled = 0xFF0D1614; d.cardTint = 0xFF202C29; d.cardEdge = 0xFF222E2B;
        d.text = 0xFFD9FFF3; d.text2 = 0xFF8CC9B8; d.text3 = 0xFF447064; d.album = 0xFF6FA596; d.artBg = 0xFF1A2522;
        d.pillEdge = 0xFF394944; d.menuBg = 0xFF0F1916; d.menuEdge = 0xFF394944; d.track = 0xFF12241F; d.ripple = 0x26D9FFF3;
        d.selected = 0xFF222E2B; d.scrim = 0xA6020403; d.editVeil = 0x88020404; d.bright = 0xFFD9FFF3; d.accent = 0xFF3DF5C4; d.second = 0xFFFFB23E;
        d.disc = new float[] { 0.07f, 0.11f, 0.09f }; d.ring = new float[] { 0.24f, 0.96f, 0.77f };
        Palette l = t.light;
        l.bg = 0xFFBFC9B4; l.card = 0xFFCDD6C2; l.cardFilled = 0xFFDEE4D7; l.cardTint = 0xFFB7C0AD; l.cardEdge = 0xFFB5BEAC;
        l.text = 0xFF131C15; l.text2 = 0xFF3E4D40; l.text3 = 0xFF8D9C8B; l.album = 0xFF5E6D5E; l.artBg = 0xFFBCC5B2;
        l.pillEdge = 0xFFA0A998; l.menuBg = 0xFFE6EAE0; l.menuEdge = 0xFFA0A998; l.track = 0xFFB4C0AA; l.ripple = 0x1A131C15;
        l.selected = 0xFFB5BEAC; l.scrim = 0x59131C15; l.editVeil = 0x66FFFFFF; l.bright = 0xFF131C15; l.accent = 0xFF7A2C08; l.second = 0xFF1E2A20;
        l.disc = new float[] { 0.75f, 0.78f, 0.71f }; l.ring = new float[] { 0.24f, 0.30f, 0.25f };
        return t;
    }

    /** Road signs over the lanes: white on blue by night, black on white by day, and the yellow of road works. */
    private static Theme autoroute() {
        Theme t = new Theme("autoroute", "Autoroute") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                if (style == 1) return l ? new Pane(0xFFFFFFFF, 0xFFFFFFFF, 0, 0, radius) : new Pane(0xFF1149A6, 0xFF1149A6, 0, 0, radius);
                return l ? new Pane(0xFAFFFFFF, 0xFAF7F8F8, 0, 0, radius).trim(Pane.SIGN, 0xFF1B1D1F) : new Pane(0xF7124CAB, 0xF70D3F93, 0, 0, radius).trim(Pane.SIGN, 0xF2FFFFFF);
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = LANE;
        t.play = DISC;
        t.icons = FLAT;
        t.glow = 0;
        t.style = Motion.SUBTLE;
        t.scenery = Backdrop.LANES;
        t.gap = 12;
        t.radii = new int[] { 4, 20, 36 };
        t.pillRadius = 12;
        t.roundness = 0.7f;
        t.labelCaps = false;
        t.labelSpacing = 0.01f;
        t.figure = 0.88f;
        t.fonts = new String[] { "Overpass-Medium.ttf", "Overpass-SemiBold.ttf", "Overpass-Regular.ttf", "Overpass-Medium.ttf", "Overpass-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF17191C; d.card = 0xFF1046A0; d.cardFilled = 0xFF174CA3; d.cardTint = 0xFF2D5CAB; d.cardEdge = 0xFF3A6BC0;
        d.text = 0xFFFFFFFF; d.text2 = 0xFFCFDDF6; d.text3 = 0xFF86A4DA; d.album = 0xFFB2C6EB; d.artBg = 0xFF2657A9;
        d.pillEdge = 0xFF4972B7; d.menuBg = 0xFF1A4DA4; d.menuEdge = 0xFF4972B7; d.track = 0xFF2E61B8; d.ripple = 0x26FFFFFF;
        d.selected = 0xFF2F5EAC; d.scrim = 0xA60C0C0E; d.editVeil = 0x880E0F11; d.bright = 0xFFFFFFFF; d.accent = 0xFFFFCB2E; d.second = 0xFF7FE0A0;
        d.disc = new float[] { 0.11f, 0.31f, 0.65f }; d.ring = new float[] { 1.00f, 1.00f, 1.00f };
        Palette l = t.light;
        l.bg = 0xFFA9ADB2; l.card = 0xFFFCFCFC; l.cardFilled = 0xFFFDFDFD; l.cardTint = 0xFFE0E0E1; l.cardEdge = 0xFFDEDEDE;
        l.text = 0xFF141618; l.text2 = 0xFF4B5157; l.text3 = 0xFF9EA4AA; l.album = 0xFF6C7278; l.artBg = 0xFFE7E7E7;
        l.pillEdge = 0xFFC4C5C5; l.menuBg = 0xFFFEFEFE; l.menuEdge = 0xFFC4C5C5; l.track = 0xFFD7D7D8; l.ripple = 0x1A141618;
        l.selected = 0xFFDEDEDE; l.scrim = 0x59141618; l.editVeil = 0x66FFFFFF; l.bright = 0xFF141618; l.accent = 0xFF0B4DA8; l.second = 0xFF0A7A3E;
        l.disc = new float[] { 0.91f, 0.92f, 0.92f }; l.ring = new float[] { 0.08f, 0.09f, 0.09f };
        return t;
    }

    /** A street of neon signs after the rain: tubes of pink and blue on smoked glass; at dawn, the same in lilac. */
    private static Theme tokyo() {
        Theme t = new Theme("tokyo", "Tokyo") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                if (style == 1) return l ? new Pane(0xF0FFFFFF, 0xE8F4EFFB, 0, 0, radius) : new Pane(0xE61A1430, 0xEB0D0A1C, 0, 0, radius);
                return l ? new Pane(0xE0FFFCFF, 0xD1F3EDFB, 0, 0, radius).trim(Pane.NEON, 0xFFE0468F, 0xFF2F9CCB) : new Pane(0xCC171030, 0xD90B0819, 0, 0, radius).trim(Pane.NEON, 0xFFFF4FA3, 0xFF35DDFF);
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = TUBE;
        t.play = RING;
        t.icons = GLOWING;
        t.glow = 0.45f;
        t.style = Motion.SPRINGY;
        t.scenery = Backdrop.NEON;
        t.gap = 14;
        t.radii = new int[] { 8, 26, 44 };
        t.roundness = 1.1f;
        t.labelCaps = false;
        t.labelSpacing = 0.02f;
        t.figure = 0.98f;
        t.fonts = new String[] { "TiltNeon-Regular.ttf", "TiltNeon-Regular.ttf", "Outfit-Regular.ttf", "Outfit-Medium.ttf", "TiltNeon-Regular.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF07060F; d.card = 0xFF130E26; d.cardFilled = 0xFF1A152D; d.cardTint = 0xFF2F2940; d.cardEdge = 0xFF312C42;
        d.text = 0xFFFBF3FF; d.text2 = 0xFFC4B8DE; d.text3 = 0xFF75698F; d.album = 0xFFA498BE; d.artBg = 0xFF28233A;
        d.pillEdge = 0xFF4B455A; d.menuBg = 0xFF1C172F; d.menuEdge = 0xFF4B455A; d.track = 0xFF383349; d.ripple = 0x26FBF3FF;
        d.selected = 0xFF312C42; d.scrim = 0xA6040308; d.editVeil = 0x88040409; d.bright = 0xFFFBF3FF; d.accent = 0xFFFF6FB2; d.second = 0xFF35DDFF;
        d.disc = new float[] { 0.12f, 0.10f, 0.19f }; d.ring = new float[] { 0.21f, 0.87f, 1.00f };
        Palette l = t.light;
        l.bg = 0xFFEDE8F4; l.card = 0xFFFBF8FE; l.cardFilled = 0xFFFCFAFE; l.cardTint = 0xFFE1DDE6; l.cardEdge = 0xFFDFDAE4;
        l.text = 0xFF231537; l.text2 = 0xFF5F5078; l.text3 = 0xFFA99CBE; l.album = 0xFF7D6E94; l.artBg = 0xFFE8E4EC;
        l.pillEdge = 0xFFC7C2CE; l.menuBg = 0xFFFDFCFE; l.menuEdge = 0xFFC7C2CE; l.track = 0xFFD8D4DE; l.ripple = 0x1A231537;
        l.selected = 0xFFDFDAE4; l.scrim = 0x59231537; l.editVeil = 0x66FFFFFF; l.bright = 0xFF231537; l.accent = 0xFFB01A6C; l.second = 0xFF0A6C94;
        l.disc = new float[] { 0.92f, 0.90f, 0.93f }; l.ring = new float[] { 0.56f, 0.36f, 0.79f };
        return t;
    }

    /** A special stage at dusk: dust in the lamps, riveted panels, stencilled figures, the orange of the notebook. */
    private static Theme rallye() {
        Theme t = new Theme("rallye", "Rallye") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                int e = style == 1 ? 0 : l ? 0x4D6B4A24 : 0x38FFE3AE;
                Pane p = l ? new Pane(0xF2FCF6EA, 0xF0F1E6D2, e, e, radius) : new Pane(0xE6241B14, 0xEB140E0A, e, style == 1 ? 0 : 0x1AFFE3AE, radius);
                return style == 0 ? p.trim(Pane.RIVETS, l ? 0xFFFFFFFF : 0xFFC9BBA6, l ? 0xFF9A8A70 : 0xFF584C3E) : p;
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = STAGE;
        t.play = SLANT;
        t.glow = 0.2f;
        t.style = Motion.SNAPPY;
        t.scenery = Backdrop.DUST;
        t.wash = new int[] { 0xFF1C1209, 0xFFFFEFD2 };
        t.washed = 0.4f;
        t.gap = 12;
        t.radii = new int[] { 4, 14, 30 };
        t.pillRadius = 8;
        t.roundness = 0.4f;
        t.labelSpacing = 0.08f;
        t.figure = 0.84f;
        t.fonts = new String[] { "SairaStencil-Regular.ttf", "SairaStencil-Regular.ttf", "Saira-Regular.ttf", "Saira-Medium.ttf", "Saira-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF0E0A07; d.card = 0xFF1C150F; d.cardFilled = 0xFF231C15; d.cardTint = 0xFF373028; d.cardEdge = 0xFF3A322A;
        d.text = 0xFFFFF3DF; d.text2 = 0xFFCDB99B; d.text3 = 0xFF7D6C56; d.album = 0xFFAD9A7F; d.artBg = 0xFF302922;
        d.pillEdge = 0xFF524A41; d.menuBg = 0xFF251E17; d.menuEdge = 0xFF524A41; d.track = 0xFF403930; d.ripple = 0x26FFF3DF;
        d.selected = 0xFF3A322A; d.scrim = 0xA6070504; d.editVeil = 0x88080604; d.bright = 0xFFFFF3DF; d.accent = 0xFFFF8A2B; d.second = 0xFFFFD27A;
        d.disc = new float[] { 0.15f, 0.13f, 0.10f }; d.ring = new float[] { 1.00f, 0.54f, 0.17f };
        Palette l = t.light;
        l.bg = 0xFFEFE4D3; l.card = 0xFFF8F1E3; l.cardFilled = 0xFFFAF6ED; l.cardTint = 0xFFDFD7C9; l.cardEdge = 0xFFDDD5C7;
        l.text = 0xFF26190D; l.text2 = 0xFF67543D; l.text3 = 0xFFAF9D84; l.album = 0xFF847159; l.artBg = 0xFFE5DED0;
        l.pillEdge = 0xFFC6BDB0; l.menuBg = 0xFFFCF8F1; l.menuEdge = 0xFFC6BDB0; l.track = 0xFFD6CEC1; l.ripple = 0x1A26190D;
        l.selected = 0xFFDDD5C7; l.scrim = 0x5926190D; l.editVeil = 0x66FFFFFF; l.bright = 0xFF26190D; l.accent = 0xFFB24000; l.second = 0xFF7A5212;
        l.disc = new float[] { 0.91f, 0.88f, 0.82f }; l.ring = new float[] { 0.70f, 0.25f, 0.00f };
        return t;
    }

    /** What a windscreen shows in front of the road: no panes, fine lines of light, nothing that is not needed. */
    private static Theme projection() {
        Theme t = new Theme("projection", "Projection") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                if (style == 1) return l ? new Pane(0xEBFFFFFF, 0xEBFFFFFF, 0, 0, radius) : new Pane(0xE60A1211, 0xE60A1211, 0, 0, radius);
                return (l ? new Pane(0xB8FFFFFF, 0x99FFFFFF, 0, 0, radius) : new Pane(0x99000000, 0x73000000, 0, 0, radius)).trim(Pane.BRACKETS, l ? 0xB30D6E66 : 0xA67DF9D8);
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = TAPE;
        t.play = RING;
        t.glow = 0;
        t.style = Motion.SUBTLE;
        t.scenery = Backdrop.HEADUP;
        t.wash = new int[] { 0xFF000A08, 0xFFE4FFF8 };
        t.washed = 0.8f;
        t.gap = 18;
        t.radii = new int[] { 2, 16, 32 };
        t.pillRadius = 14;
        t.roundness = 0.6f;
        t.labelSpacing = 0.12f;
        t.figure = 0.84f;
        t.fonts = new String[] { "B612-Regular.ttf", "B612-Regular.ttf", "B612-Regular.ttf", "B612-Regular.ttf", "B612-Bold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF000000; d.card = 0xFF060B0A; d.cardFilled = 0xFF0D1211; d.cardTint = 0xFF212827; d.cardEdge = 0xFF242B29;
        d.text = 0xFFE9FFF9; d.text2 = 0xFF93C6BC; d.text3 = 0xFF466961; d.album = 0xFF74A198; d.artBg = 0xFF1A2120;
        d.pillEdge = 0xFF3C4643; d.menuBg = 0xFF0F1514; d.menuEdge = 0xFF3C4643; d.track = 0xFF17302B; d.ripple = 0x26E9FFF9;
        d.selected = 0xFF242B29; d.scrim = 0xA6000000; d.editVeil = 0x88000000; d.bright = 0xFFE9FFF9; d.accent = 0xFF7DF9D8; d.second = 0xFFFFC45E;
        d.disc = new float[] { 0.07f, 0.09f, 0.09f }; d.ring = new float[] { 0.49f, 0.98f, 0.85f };
        Palette l = t.light;
        l.bg = 0xFFF7F8F8; l.card = 0xFFFDFEFE; l.cardFilled = 0xFFFEFEFE; l.cardTint = 0xFFE0E4E3; l.cardEdge = 0xFFDEE2E1;
        l.text = 0xFF0B2421; l.text2 = 0xFF3F625D; l.text3 = 0xFF93AEAA; l.album = 0xFF61807C; l.artBg = 0xFFE7EAEA;
        l.pillEdge = 0xFFC3CAC9; l.menuBg = 0xFFFEFEFE; l.menuEdge = 0xFFC3CAC9; l.track = 0xFFD6DBDB; l.ripple = 0x1A0B2421;
        l.selected = 0xFFDEE2E1; l.scrim = 0x590B2421; l.editVeil = 0x66FFFFFF; l.bright = 0xFF0B2421; l.accent = 0xFF0D6E66; l.second = 0xFF9E4E00;
        l.disc = new float[] { 0.92f, 0.93f, 0.93f }; l.ring = new float[] { 0.05f, 0.43f, 0.40f };
        return t;
    }

    /** A race through the night: lamps in the dark, powder blue and orange, the number of the car on its panels. */
    private static Theme endurance() {
        Theme t = new Theme("endurance", "Endurance") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                int e = style == 1 ? 0 : l ? 0x4D1D6A96 : 0x408CCBEA;
                Pane p = l ? new Pane(0xF0FAFCFE, 0xEBEDF3F8, e, e, radius) : new Pane(0xDB111A27, 0xEB080C13, e, style == 1 ? 0 : 0x1F8CCBEA, radius);
                return style == 0 ? p.trim(Pane.RACE, l ? 0xFF7FB4D6 : 0xFF8CCBEA, 0xFFFF7A1A).number(number) : p;
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = BEAMS;
        t.play = SLANT;
        t.glow = 0.2f;
        t.style = Motion.SNAPPY;
        t.scenery = Backdrop.NIGHT;
        t.gap = 12;
        t.radii = new int[] { 4, 18, 34 };
        t.pillRadius = 10;
        t.roundness = 0.5f;
        t.labelSpacing = 0.08f;
        t.figure = 1.12f;
        t.fonts = new String[] { "SairaRace-Regular.ttf", "SairaRace-Regular.ttf", "Saira-Regular.ttf", "Saira-Medium.ttf", "SairaRace-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF070A10; d.card = 0xFF0D141E; d.cardFilled = 0xFF151C26; d.cardTint = 0xFF282F39; d.cardEdge = 0xFF2B323C;
        d.text = 0xFFEEF5FB; d.text2 = 0xFFA9BACB; d.text3 = 0xFF5D6E80; d.album = 0xFF91A2B3; d.artBg = 0xFF212832;
        d.pillEdge = 0xFF444B54; d.menuBg = 0xFF171E28; d.menuEdge = 0xFF444B54; d.track = 0xFF313841; d.ripple = 0x26EEF5FB;
        d.selected = 0xFF2B323C; d.scrim = 0xA6040609; d.editVeil = 0x8804060A; d.bright = 0xFFEEF5FB; d.accent = 0xFF8CCBEA; d.second = 0xFFFF8A33;
        d.disc = new float[] { 0.09f, 0.12f, 0.16f }; d.ring = new float[] { 0.55f, 0.80f, 0.92f };
        Palette l = t.light;
        l.bg = 0xFFE6ECF1; l.card = 0xFFF6F9FC; l.cardFilled = 0xFFF9FBFD; l.cardTint = 0xFFDBDFE3; l.cardEdge = 0xFFD9DDE1;
        l.text = 0xFF0E1A26; l.text2 = 0xFF465A6D; l.text3 = 0xFF97A8B8; l.album = 0xFF607385; l.artBg = 0xFFE1E5E9;
        l.pillEdge = 0xFFBFC5CA; l.menuBg = 0xFFFBFDFE; l.menuEdge = 0xFFBFC5CA; l.track = 0xFFD1D5DA; l.ripple = 0x1A0E1A26;
        l.selected = 0xFFD9DDE1; l.scrim = 0x590E1A26; l.editVeil = 0x66FFFFFF; l.bright = 0xFF0E1A26; l.accent = 0xFF16608C; l.second = 0xFFB84A00;
        l.disc = new float[] { 0.92f, 0.93f, 0.95f }; l.ring = new float[] { 0.11f, 0.42f, 0.59f };
        return t;
    }

    /** The pit wall: traces running across the screens, sectors in purple, green and yellow, figures that keep their place. */
    private static Theme stand() {
        Theme t = new Theme("stand", "Stand") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                int e = style == 1 ? 0 : l ? 0x2E14171C : 0x2EE8ECF2;
                Pane p = l ? new Pane(0xF2FFFFFF, 0xF2FAFBFC, e, e, radius) : new Pane(0xE012151B, 0xEB0B0D11, e, e, radius);
                return style == 0 ? p.trim(Pane.SECTORS, l ? 0xFF8A35E0 : 0xFFB45CFF, l ? 0xFF12924F : 0xFF35D07F) : p;
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = SECTORS;
        t.play = SQUARE;
        t.glow = 0;
        t.style = Motion.SNAPPY;
        t.scenery = Backdrop.TELEMETRY;
        t.gap = 8;
        t.radii = new int[] { 0, 8, 20 };
        t.pillRadius = 6;
        t.roundness = 0.3f;
        t.labelSpacing = 0.06f;
        t.figure = 0.84f;
        t.fonts = new String[] { "ArchivoRace-Medium.ttf", "ArchivoRace-Medium.ttf", "Geist-Regular.ttf", "Geist-Medium.ttf", "ArchivoRace-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF08090C; d.card = 0xFF0F1116; d.cardFilled = 0xFF17191E; d.cardTint = 0xFF2A2C31; d.cardEdge = 0xFF2E3035;
        d.text = 0xFFF4F6FA; d.text2 = 0xFFA7AEBB; d.text3 = 0xFF5C6472; d.album = 0xFF8F96A4; d.artBg = 0xFF24262B;
        d.pillEdge = 0xFF47494E; d.menuBg = 0xFF191B20; d.menuEdge = 0xFF47494E; d.track = 0xFF34363A; d.ripple = 0x26F4F6FA;
        d.selected = 0xFF2E3035; d.scrim = 0xA6040507; d.editVeil = 0x88050507; d.bright = 0xFFF4F6FA; d.accent = 0xFFC27DFF; d.second = 0xFF35D07F;
        d.disc = new float[] { 0.10f, 0.11f, 0.13f }; d.ring = new float[] { 0.71f, 0.36f, 1.00f };
        Palette l = t.light;
        l.bg = 0xFFF1F3F5; l.card = 0xFFFCFDFD; l.cardFilled = 0xFFFDFEFE; l.cardTint = 0xFFE1E3E3; l.cardEdge = 0xFFDFE0E1;
        l.text = 0xFF14171C; l.text2 = 0xFF505864; l.text3 = 0xFFA0A7B2; l.album = 0xFF6A717D; l.artBg = 0xFFE7E8E9;
        l.pillEdge = 0xFFC5C7C8; l.menuBg = 0xFFFEFEFE; l.menuEdge = 0xFFC5C7C8; l.track = 0xFFD7D8D9; l.ripple = 0x1A14171C;
        l.selected = 0xFFDFE0E1; l.scrim = 0x5914171C; l.editVeil = 0x66FFFFFF; l.bright = 0xFF14171C; l.accent = 0xFF7A2BD6; l.second = 0xFF0B7541;
        l.disc = new float[] { 0.94f, 0.95f, 0.95f }; l.ring = new float[] { 0.48f, 0.17f, 0.84f };
        return t;
    }

    /** The silver touring cars of the nineties: graphite and silver, bands of colour, big figures that lean forward. */
    private static Theme dtm() {
        Theme t = new Theme("dtm", "DTM 90") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                int e = style == 1 ? 0 : l ? 0xE6FFFFFF : 0x4DFFFFFF;
                Pane p = l ? new Pane(0xF5FBFCFC, 0xF0E2E6E9, e, style == 1 ? 0 : 0x4015181B, radius) : new Pane(0xEB30343A, 0xF0191C1F, e, style == 1 ? 0 : 0x14FFFFFF, radius);
                return style == 0 ? p.trim(Pane.BANDS, l ? 0xFF00A79D : 0xFF00C2B8, l ? 0xFFD42A22 : 0xFFF0443A) : p;
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = STRIPES;
        t.play = SLANT;
        t.glow = 0;
        t.style = Motion.SNAPPY;
        t.scenery = Backdrop.LIVERY;
        t.gap = 12;
        t.radii = new int[] { 4, 16, 32 };
        t.pillRadius = 8;
        t.roundness = 0.5f;
        t.labelSpacing = 0.06f;
        t.figure = 0.95f;
        t.fonts = new String[] { "KanitRace-Medium.ttf", "KanitRace-Medium.ttf", "Barlow-Regular.ttf", "Barlow-Medium.ttf", "KanitRace-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF17191C; d.card = 0xFF24282C; d.cardFilled = 0xFF2B2F33; d.cardTint = 0xFF3D4144; d.cardEdge = 0xFF404448;
        d.text = 0xFFF7F8F8; d.text2 = 0xFFBCC1C6; d.text3 = 0xFF737A81; d.album = 0xFFA5AAB0; d.artBg = 0xFF373B3E;
        d.pillEdge = 0xFF585B5E; d.menuBg = 0xFF2D3135; d.menuEdge = 0xFF585B5E; d.track = 0xFF46494D; d.ripple = 0x26F7F8F8;
        d.selected = 0xFF404448; d.scrim = 0xA60D0E0F; d.editVeil = 0x880E0F11; d.bright = 0xFFF7F8F8; d.accent = 0xFF2AD3C8; d.second = 0xFFFF6A5E;
        d.disc = new float[] { 0.18f, 0.20f, 0.21f }; d.ring = new float[] { 0.79f, 0.81f, 0.83f };
        Palette l = t.light;
        l.bg = 0xFFD6D9DC; l.card = 0xFFF1F3F4; l.cardFilled = 0xFFF6F7F8; l.cardTint = 0xFFD8DADB; l.cardEdge = 0xFFD6D8D9;
        l.text = 0xFF15181B; l.text2 = 0xFF495056; l.text3 = 0xFF989FA5; l.album = 0xFF62696F; l.artBg = 0xFFDDDFE0;
        l.pillEdge = 0xFFBDC0C1; l.menuBg = 0xFFF9FAFB; l.menuEdge = 0xFFBDC0C1; l.track = 0xFFCED0D1; l.ripple = 0x1A15181B;
        l.selected = 0xFFD6D8D9; l.scrim = 0x5915181B; l.editVeil = 0x66FFFFFF; l.bright = 0xFF15181B; l.accent = 0xFF006D66; l.second = 0xFFB41F18;
        l.disc = new float[] { 0.90f, 0.91f, 0.91f }; l.ring = new float[] { 0.35f, 0.38f, 0.41f };
        return t;
    }

    /** A racing game of the nineties: big pixels, a road running under a setting sun, few colours and no curves. */
    private static Theme arcade() {
        Theme t = new Theme("arcade", "Arcade") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                int e = style == 1 ? 0 : l ? 0xFF6A4FC0 : 0xFF6E52D8;
                Pane p = l ? new Pane(0xF7FFFAFF, 0xF7F6EEFB, 0, 0, radius) : new Pane(0xE61E1346, 0xEB150C34, 0, 0, radius);
                return p.trim(Pane.PIXEL, e, l ? 0xFFFF7FA8 : 0xFFFF4F8B);
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = PIXELS;
        t.play = SQUARE;
        t.glow = 0;
        t.style = Motion.SNAPPY;
        t.scenery = Backdrop.PIXELS;
        t.gap = 12;
        t.radii = new int[] { 0, 12, 24 };
        t.pillRadius = 0;
        t.roundness = 0;
        t.labelSpacing = 0.04f;
        t.figure = 0.86f;
        t.fonts = new String[] { "NyxPixel-Regular.ttf", "NyxPixel-Regular.ttf", "SpaceGrotesk-Regular.ttf", "SpaceGrotesk-Medium.ttf", "NyxPixel-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF120B2E; d.card = 0xFF1A113C; d.cardFilled = 0xFF221942; d.cardTint = 0xFF352C50; d.cardEdge = 0xFF393053;
        d.text = 0xFFFFF6E6; d.text2 = 0xFFC9BCE8; d.text3 = 0xFF7768A6; d.album = 0xFFAFA1D3; d.artBg = 0xFF2F264B;
        d.pillEdge = 0xFF524966; d.menuBg = 0xFF241B44; d.menuEdge = 0xFF524966; d.track = 0xFF3F3657; d.ripple = 0x26FFF6E6;
        d.selected = 0xFF393053; d.scrim = 0xA60A0619; d.editVeil = 0x880B071C; d.bright = 0xFFFFF6E6; d.accent = 0xFFFFD23E; d.second = 0xFFFF6FA0;
        d.disc = new float[] { 0.15f, 0.11f, 0.27f }; d.ring = new float[] { 1.00f, 0.31f, 0.55f };
        Palette l = t.light;
        l.bg = 0xFFF4ECF8; l.card = 0xFFFBF5FD; l.cardFilled = 0xFFFCF8FE; l.cardTint = 0xFFE2DBE8; l.cardEdge = 0xFFE0D9E7;
        l.text = 0xFF22144A; l.text2 = 0xFF584A82; l.text3 = 0xFFA598C6; l.album = 0xFF716398; l.artBg = 0xFFE7E1ED;
        l.pillEdge = 0xFFC8C0D3; l.menuBg = 0xFFFDFBFE; l.menuEdge = 0xFFC8C0D3; l.track = 0xFFD8D1E0; l.ripple = 0x1A22144A;
        l.selected = 0xFFE0D9E7; l.scrim = 0x5922144A; l.editVeil = 0x66FFFFFF; l.bright = 0xFF22144A; l.accent = 0xFFA81D60; l.second = 0xFF5236C8;
        l.disc = new float[] { 0.94f, 0.92f, 0.96f }; l.ring = new float[] { 0.36f, 0.25f, 0.84f };
        return t;
    }

    /** Round gauges on black, a red needle; the picture behind glows as the pressure comes up. */
    private static Theme turbo() {
        Theme t = new Theme("turbo", "Turbo") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                int e = style == 1 ? 0 : l ? 0x291A1918 : 0x29F6F3EE;
                Pane p = l ? new Pane(0xF2FFFFFF, 0xEBF1EFEC, e, e, radius) : new Pane(0xDB171719, 0xEB090909, e, style == 1 ? 0 : 0x12F6F3EE, radius);
                return style == 0 ? p.trim(Pane.GAUGE, l ? 0xFF8A857E : 0xFF8F8A84, l ? 0xFFD8301A : 0xFFFF3B22) : p;
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = PRESSURE;
        t.play = DISC;
        t.dials = true;
        t.glow = 0.15f;
        t.style = Motion.SPRINGY;
        t.scenery = Backdrop.BOOST;
        t.gap = 14;
        t.radii = new int[] { 6, 24, 44 };
        t.labelSpacing = 0.10f;
        t.figure = 0.88f;
        t.fonts = new String[] { "ArchivoWide-Light.ttf", "ArchivoWide-Light.ttf", "Barlow-Regular.ttf", "Barlow-Medium.ttf", "ArchivoWide-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF0A0A0B; d.card = 0xFF121213; d.cardFilled = 0xFF1A1A1B; d.cardTint = 0xFF2D2D2D; d.cardEdge = 0xFF313031;
        d.text = 0xFFF6F3EE; d.text2 = 0xFFB5B0A9; d.text3 = 0xFF67635E; d.album = 0xFF9C9791; d.artBg = 0xFF272627;
        d.pillEdge = 0xFF4A4949; d.menuBg = 0xFF1C1C1D; d.menuEdge = 0xFF4A4949; d.track = 0xFF363636; d.ripple = 0x26F6F3EE;
        d.selected = 0xFF313031; d.scrim = 0xA6060606; d.editVeil = 0x88060607; d.bright = 0xFFF6F3EE; d.accent = 0xFFFF5A40; d.second = 0xFFFFA03A;
        d.disc = new float[] { 0.11f, 0.11f, 0.12f }; d.ring = new float[] { 1.00f, 0.23f, 0.13f };
        Palette l = t.light;
        l.bg = 0xFFE9E8E6; l.card = 0xFFF8F7F5; l.cardFilled = 0xFFFAFAF8; l.cardTint = 0xFFDEDDDC; l.cardEdge = 0xFFDCDBD9;
        l.text = 0xFF1A1918; l.text2 = 0xFF55514C; l.text3 = 0xFFA5A09A; l.album = 0xFF6F6A65; l.artBg = 0xFFE4E3E1;
        l.pillEdge = 0xFFC4C3C1; l.menuBg = 0xFFFCFCFB; l.menuEdge = 0xFFC4C3C1; l.track = 0xFFD4D3D2; l.ripple = 0x1A1A1918;
        l.selected = 0xFFDCDBD9; l.scrim = 0x591A1918; l.editVeil = 0x66FFFFFF; l.bright = 0xFF1A1918; l.accent = 0xFFBA2610; l.second = 0xFF8F5000;
        l.disc = new float[] { 0.93f, 0.93f, 0.92f }; l.ring = new float[] { 0.85f, 0.19f, 0.10f };
        return t;
    }

    /** The display of a car stereo of the nineties: blue-green light behind smoked glass, figures made of dots, a meter that dances. */
    private static Theme fluo() {
        Theme t = new Theme("fluo", "Fluo") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                Pane p = l ? new Pane(0xF2FFFFFF, 0xF2EFECFB, 0, 0, radius) : new Pane(0xE0181230, 0xEB0A0716, 0, 0, radius);
                return style == 1 ? p : p.trim(Pane.BLOCK, l ? 0xFF00C9A0 : 0xFF3CFFD0, l ? 0xFF4300D6 : 0xFF5200FF);
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = EQUALIZER;
        t.play = RING;
        t.icons = GLOWING;
        t.glow = 0;
        t.style = Motion.SNAPPY;
        t.scenery = Backdrop.SPECTRUM;
        t.gap = 10;
        t.radii = new int[] { 3, 18, 34 };
        t.pillRadius = 10;
        t.roundness = 0.5f;
        t.labelSpacing = 0.08f;
        t.figure = 0.92f;
        t.fonts = new String[] { "NyxMatrix-Light.ttf", "NyxMatrix-Light.ttf", "Oxanium-Regular.ttf", "Oxanium-Medium.ttf", "NyxMatrix-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF0B0813; d.card = 0xFF131020; d.cardFilled = 0xFF1B1828; d.cardTint = 0xFF2E2D3A; d.cardEdge = 0xFF31303E;
        d.text = 0xFFF1FFFB; d.text2 = 0xFFB9C6CC; d.text3 = 0xFF727A90; d.album = 0xFFA2AEB9; d.artBg = 0xFF272634;
        d.pillEdge = 0xFF494B56; d.menuBg = 0xFF1D1B2A; d.menuEdge = 0xFF494B56; d.track = 0xFF393945; d.ripple = 0x26F1FFFB;
        d.selected = 0xFF31303E; d.scrim = 0xA606040A; d.editVeil = 0x8807050B; d.bright = 0xFFF1FFFB; d.accent = 0xFF3CFFD0; d.second = 0xFFB59AFF;
        d.disc = new float[] { 0.10f, 0.09f, 0.15f }; d.ring = new float[] { 0.32f, 0.00f, 1.00f };
        Palette l = t.light;
        l.bg = 0xFFE9E6F5; l.card = 0xFFFBFAFF; l.cardFilled = 0xFFFDFCFF; l.cardTint = 0xFFDFDDE7; l.cardEdge = 0xFFDCDAE3;
        l.text = 0xFF140A33; l.text2 = 0xFF4A4270; l.text3 = 0xFF9D96B8; l.album = 0xFF655D87; l.artBg = 0xFFE6E4ED;
        l.pillEdge = 0xFFC2BFCD; l.menuBg = 0xFFFDFDFF; l.menuEdge = 0xFFC2BFCD; l.track = 0xFFD4D1DC; l.ripple = 0x1A140A33;
        l.selected = 0xFFDCDAE3; l.scrim = 0x59140A33; l.editVeil = 0x66FFFFFF; l.bright = 0xFF140A33; l.accent = 0xFF4300D6; l.second = 0xFF00705A;
        l.disc = new float[] { 0.96f, 0.95f, 0.98f }; l.ring = new float[] { 0.24f, 1.00f, 0.82f };
        return t;
    }

    /** The sheet that comes out of a rolling road: power in red, torque in blue, axes with their marks. */
    private static Theme banc() {
        Theme t = new Theme("banc", "Banc d’essai") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                Pane p = l ? new Pane(0xF0FFFEFB, 0xF0FBF9F4, 0, 0, radius) : new Pane(0xDB171B20, 0xE6101317, 0, 0, radius);
                return style == 0 ? p.trim(Pane.GRAPH, l ? 0x802A3038 : 0x8CDDE3EA, l ? 0xFFCF2A1E : 0xFFFF4B3E) : p;
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = CURVE;
        t.play = RING;
        t.glow = 0;
        t.style = Motion.SUBTLE;
        t.scenery = Backdrop.DYNO;
        t.gap = 12;
        t.corners = 0;
        t.radii = new int[] { 2, 12, 28 };
        t.pillRadius = 6;
        t.roundness = 0.3f;
        t.labelCaps = false;
        t.labelSpacing = 0.02f;
        t.figure = 1.00f;
        t.fonts = new String[] { "Titillium-Light.ttf", "Titillium-Light.ttf", "Titillium-Regular.ttf", "Titillium-Medium.ttf", "Titillium-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF0E1114; d.card = 0xFF15191D; d.cardFilled = 0xFF1D2125; d.cardTint = 0xFF303337; d.cardEdge = 0xFF33373A;
        d.text = 0xFFF2F4F6; d.text2 = 0xFFABB4BD; d.text3 = 0xFF616B75; d.album = 0xFF939DA6; d.artBg = 0xFF292D31;
        d.pillEdge = 0xFF4B4F52; d.menuBg = 0xFF1F2327; d.menuEdge = 0xFF4B4F52; d.track = 0xFF383C40; d.ripple = 0x26F2F4F6;
        d.selected = 0xFF33373A; d.scrim = 0xA608090B; d.editVeil = 0x88080A0C; d.bright = 0xFFF2F4F6; d.accent = 0xFFFF6A5E; d.second = 0xFF6BB2FF;
        d.disc = new float[] { 0.13f, 0.14f, 0.16f }; d.ring = new float[] { 0.79f, 0.82f, 0.85f };
        Palette l = t.light;
        l.bg = 0xFFF4F2ED; l.card = 0xFFFDFCF9; l.cardFilled = 0xFFFEFDFB; l.cardTint = 0xFFE3E3E1; l.cardEdge = 0xFFE1E0DE;
        l.text = 0xFF1B1F24; l.text2 = 0xFF525961; l.text3 = 0xFFA2A7AC; l.album = 0xFF6C7279; l.artBg = 0xFFE9E8E6;
        l.pillEdge = 0xFFC8C8C7; l.menuBg = 0xFFFEFEFD; l.menuEdge = 0xFFC8C8C7; l.track = 0xFFD9D9D7; l.ripple = 0x1A1B1F24;
        l.selected = 0xFFE1E0DE; l.scrim = 0x591B1F24; l.editVeil = 0x66FFFFFF; l.bright = 0xFF1B1F24; l.accent = 0xFFBC2418; l.second = 0xFF1B57B0;
        l.disc = new float[] { 0.95f, 0.95f, 0.93f }; l.ring = new float[] { 0.23f, 0.26f, 0.30f };
        return t;
    }

    /** The dashboard of a concept car: next to nothing, and threads of light that follow the foot. */
    private static Theme electrique() {
        Theme t = new Theme("electrique", "Électrique") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                int e = style == 1 ? 0 : l ? 0xCCFFFFFF : 0x1FFFFFFF;
                Pane p = l ? new Pane(0xC7FFFFFF, 0xB3F6F9FD, e, style == 1 ? 0 : 0x140E1722, radius) : new Pane(0xA60F151E, 0xB3080B11, e, style == 1 ? 0 : 0x0AFFFFFF, radius);
                return style == 0 ? p.trim(Pane.GLOWLINE, l ? 0xFF1E7FE0 : 0xFF5CC8FF, l ? 0xFF10A060 : 0xFF4CF0A0) : p;
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = PULSE;
        t.play = RING;
        t.glow = 0.35f;
        t.style = Motion.CALM;
        t.scenery = Backdrop.FLOW;
        t.gap = 16;
        t.radii = new int[] { 12, 32, 52 };
        t.labelCaps = false;
        t.labelSpacing = 0.01f;
        t.figure = 0.86f;
        t.fonts = new String[] { "Sora-Light.ttf", "Sora-Light.ttf", "Figtree-Regular.ttf", "Figtree-Medium.ttf", "Sora-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF04060A; d.card = 0xFF0B0F16; d.cardFilled = 0xFF13171E; d.cardTint = 0xFF272B32; d.cardEdge = 0xFF2A2E35;
        d.text = 0xFFF4F8FC; d.text2 = 0xFFA3B0BF; d.text3 = 0xFF5A6674; d.album = 0xFF8C98A7; d.artBg = 0xFF20242B;
        d.pillEdge = 0xFF44484E; d.menuBg = 0xFF151920; d.menuEdge = 0xFF44484E; d.track = 0xFF30343B; d.ripple = 0x26F4F8FC;
        d.selected = 0xFF2A2E35; d.scrim = 0xA6020306; d.editVeil = 0x88020406; d.bright = 0xFFF4F8FC; d.accent = 0xFF6BCDFF; d.second = 0xFF4CF0A0;
        d.disc = new float[] { 0.09f, 0.11f, 0.13f }; d.ring = new float[] { 0.36f, 0.78f, 1.00f };
        Palette l = t.light;
        l.bg = 0xFFEDF1F6; l.card = 0xFFF9FBFD; l.cardFilled = 0xFFFBFCFE; l.cardTint = 0xFFDEE1E4; l.cardEdge = 0xFFDCDEE2;
        l.text = 0xFF0E1722; l.text2 = 0xFF4F5E6D; l.text3 = 0xFFA1AEBB; l.album = 0xFF697886; l.artBg = 0xFFE4E6E9;
        l.pillEdge = 0xFFC2C5CA; l.menuBg = 0xFFFDFDFE; l.menuEdge = 0xFFC2C5CA; l.track = 0xFFD3D7DA; l.ripple = 0x1A0E1722;
        l.selected = 0xFFDCDEE2; l.scrim = 0x590E1722; l.editVeil = 0x66FFFFFF; l.bright = 0xFF0E1722; l.accent = 0xFF0A5FB4; l.second = 0xFF0A7346;
        l.disc = new float[] { 0.93f, 0.94f, 0.95f }; l.ring = new float[] { 0.12f, 0.50f, 0.88f };
        return t;
    }

    /** The front of a good amplifier: brushed aluminium, a turned knob, a strip of oak, gold where something is on. */
    private static Theme hifi() {
        Theme t = new Theme("hifi", "Hi-fi") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                Pane p = l ? new Pane(0xE6FCFBF9, 0xDEEDEBE6, 0, 0, radius) : new Pane(0xCC262625, 0xD9131312, 0, 0, radius);
                return style == 0 ? p.trim(Pane.BEVEL, l ? 0xFFFFFFFF : 0xFFB9B6AF, l ? 0xFF9B978E : 0xFF45433F) : p;
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = BLADES;
        t.play = KNOB;
        t.knob = new int[] { 0xFFEFEDE8, 0xFF7B7870, 0xFFFFFFFF, 0xFFA9A59C, 0xFF1A1917 };
        t.icons = PLATED;
        t.glow = 0;
        t.style = Motion.CALM;
        t.scenery = Backdrop.ALU;
        t.gap = 14;
        t.radii = new int[] { 4, 18, 34 };
        t.roundness = 0.8f;
        t.labelCaps = false;
        t.labelSpacing = 0.02f;
        t.figure = 0.86f;
        t.fonts = new String[] { "Lexend-Light.ttf", "Lexend-Light.ttf", "Lexend-Regular.ttf", "Lexend-Medium.ttf", "Lexend-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF161615; d.card = 0xFF1C1C1B; d.cardFilled = 0xFF242322; d.cardTint = 0xFF363634; d.cardEdge = 0xFF393937;
        d.text = 0xFFF4F1EA; d.text2 = 0xFFB9B4AA; d.text3 = 0xFF6E6A62; d.album = 0xFFA19C93; d.artBg = 0xFF2F2F2E;
        d.pillEdge = 0xFF51504E; d.menuBg = 0xFF262624; d.menuEdge = 0xFF51504E; d.track = 0xFF41403E; d.ripple = 0x26F4F1EA;
        d.selected = 0xFF393937; d.scrim = 0xA60C0C0C; d.editVeil = 0x880D0D0D; d.bright = 0xFFF4F1EA; d.accent = 0xFFDDBE86; d.second = 0xFFC98A56;
        d.disc = new float[] { 0.14f, 0.14f, 0.13f }; d.ring = new float[] { 0.73f, 0.71f, 0.69f };
        Palette l = t.light;
        l.bg = 0xFFE4E2DD; l.card = 0xFFF6F4F0; l.cardFilled = 0xFFFAF8F6; l.cardTint = 0xFFDCDAD6; l.cardEdge = 0xFFD9D7D3;
        l.text = 0xFF1D1B18; l.text2 = 0xFF57534B; l.text3 = 0xFFA49F95; l.album = 0xFF706B63; l.artBg = 0xFFE2E0DD;
        l.pillEdge = 0xFFC1BFBB; l.menuBg = 0xFFFBFBF9; l.menuEdge = 0xFFC1BFBB; l.track = 0xFFD1CFCB; l.ripple = 0x1A1D1B18;
        l.selected = 0xFFD9D7D3; l.scrim = 0x591D1B18; l.editVeil = 0x66FFFFFF; l.bright = 0xFF1D1B18; l.accent = 0xFF7A5A22; l.second = 0xFF8A4F2A;
        l.disc = new float[] { 0.94f, 0.93f, 0.92f }; l.ring = new float[] { 0.66f, 0.65f, 0.61f };
        return t;
    }

    /** A drum machine on a desk: a dark panel printed in white and orange, walnut at its ends, sixteen keys in four colours. */
    private static Theme studio() {
        Theme t = new Theme("studio", "Studio") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                int e = style == 1 ? 0 : l ? 0x33302A20 : 0x2EF4EDDD;
                Pane p = l ? new Pane(0xE6F8F4EB, 0xDEEBE5D9, e, e, radius) : new Pane(0xCF211F1C, 0xD9161513, e, style == 1 ? 0 : 0x14F4EDDD, radius);
                return style == 0 ? p.trim(Pane.SILK, l ? 0x8C302A20 : 0x80F4EDDD) : p;
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = STEPS;
        t.play = SQUARE;
        t.icons = FLAT;
        t.glow = 0;
        t.style = Motion.SNAPPY;
        t.scenery = Backdrop.STEPS;
        t.gap = 10;
        t.radii = new int[] { 2, 10, 24 };
        t.pillRadius = 6;
        t.roundness = 0.35f;
        t.labelSpacing = 0.10f;
        t.figure = 1.22f;
        t.fonts = new String[] { "BarlowCond-Light.ttf", "BarlowCond-Light.ttf", "BarlowCond-Regular.ttf", "BarlowCond-Medium.ttf", "BarlowCond-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF141311; d.card = 0xFF1B1A17; d.cardFilled = 0xFF23211E; d.cardTint = 0xFF35342F; d.cardEdge = 0xFF393732;
        d.text = 0xFFF6EFE0; d.text2 = 0xFFBCB3A2; d.text3 = 0xFF726A5D; d.album = 0xFFA49C8C; d.artBg = 0xFF2F2D29;
        d.pillEdge = 0xFF514E48; d.menuBg = 0xFF252420; d.menuEdge = 0xFF514E48; d.track = 0xFF403E39; d.ripple = 0x26F6EFE0;
        d.selected = 0xFF393732; d.scrim = 0xA60B0A09; d.editVeil = 0x880C0B0A; d.bright = 0xFFF6EFE0; d.accent = 0xFFFF8A3A; d.second = 0xFFF2C431;
        d.disc = new float[] { 0.13f, 0.13f, 0.12f }; d.ring = new float[] { 0.94f, 0.48f, 0.12f };
        Palette l = t.light;
        l.bg = 0xFFD8D2C6; l.card = 0xFFF1ECE1; l.cardFilled = 0xFFF7F4ED; l.cardTint = 0xFFD8D3C8; l.cardEdge = 0xFFD5D0C5;
        l.text = 0xFF1F1A13; l.text2 = 0xFF574E41; l.text3 = 0xFFA2998A; l.album = 0xFF6F6658; l.artBg = 0xFFDED9CE;
        l.pillEdge = 0xFFBEB9AF; l.menuBg = 0xFFF9F7F3; l.menuEdge = 0xFFBEB9AF; l.track = 0xFFCDC8BE; l.ripple = 0x1A1F1A13;
        l.selected = 0xFFD5D0C5; l.scrim = 0x591F1A13; l.editVeil = 0x66FFFFFF; l.bright = 0xFF1F1A13; l.accent = 0xFFA8400A; l.second = 0xFF7E5C00;
        l.disc = new float[] { 0.92f, 0.90f, 0.86f }; l.ring = new float[] { 0.91f, 0.45f, 0.11f };
        return t;
    }

    /** The dial of a diver's watch: blue lacquer under a sapphire, applied marks, a railway track for the minutes, a red tip on the seconds. */
    private static Theme montre() {
        Theme t = new Theme("montre", "Montre") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                Pane p = l ? new Pane(0xE8FFFFFF, 0xE3F3F4F3, 0, 0, radius) : new Pane(0xCF0E2340, 0xDB060E1B, 0, 0, radius);
                return style == 0 ? p.trim(Pane.BEZEL, l ? 0xFF1E3A78 : 0xFFB9CBDD, l ? 0xFF1E3A78 : 0xFFF2F7FB) : p;
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = BATONS;
        t.play = RING;
        t.dials = true;
        t.glow = 0;
        t.style = Motion.CALM;
        t.scenery = Backdrop.DIAL;
        t.gap = 14;
        t.radii = new int[] { 6, 24, 46 };
        t.labelCaps = false;
        t.labelSpacing = 0.02f;
        t.figure = 0.98f;
        t.fonts = new String[] { "Urbanist-Light.ttf", "Urbanist-Light.ttf", "Urbanist-Regular.ttf", "Urbanist-Medium.ttf", "Urbanist-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF050C17; d.card = 0xFF0A1728; d.cardFilled = 0xFF121F2F; d.cardTint = 0xFF263241; d.cardEdge = 0xFF293544;
        d.text = 0xFFF1F6FB; d.text2 = 0xFFA9BBCD; d.text3 = 0xFF5B6F86; d.album = 0xFF90A3B6; d.artBg = 0xFF1F2B3B;
        d.pillEdge = 0xFF434E5C; d.menuBg = 0xFF142131; d.menuEdge = 0xFF434E5C; d.track = 0xFF313D4C; d.ripple = 0x26F1F6FB;
        d.selected = 0xFF293544; d.scrim = 0xA603070D; d.editVeil = 0x8803070E; d.bright = 0xFFF1F6FB; d.accent = 0xFF93C6F6; d.second = 0xFFFF6A78;
        d.disc = new float[] { 0.07f, 0.12f, 0.18f }; d.ring = new float[] { 0.73f, 0.80f, 0.87f };
        Palette l = t.light;
        l.bg = 0xFFEDEEEC; l.card = 0xFFFAFAF9; l.cardFilled = 0xFFFCFCFB; l.cardTint = 0xFFDEDFE1; l.cardEdge = 0xFFDADCDD;
        l.text = 0xFF101A2D; l.text2 = 0xFF4B576B; l.text3 = 0xFF9AA4B4; l.album = 0xFF647082; l.artBg = 0xFFE5E6E7;
        l.pillEdge = 0xFFC1C3C7; l.menuBg = 0xFFFDFDFD; l.menuEdge = 0xFFC1C3C7; l.track = 0xFFD2D4D6; l.ripple = 0x1A101A2D;
        l.selected = 0xFFDADCDD; l.scrim = 0x59101A2D; l.editVeil = 0x66FFFFFF; l.bright = 0xFF101A2D; l.accent = 0xFF1E3A78; l.second = 0xFFBC0F2A;
        l.disc = new float[] { 0.95f, 0.95f, 0.95f }; l.ring = new float[] { 0.12f, 0.23f, 0.47f };
        return t;
    }

    /** The user's own car in a dark studio, an arch of light gliding along its paint; no colour, wide capitals, a thread of light on each pane. */
    private static Theme showroom() {
        Theme t = new Theme("showroom", "Showroom") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                Pane p = l ? new Pane(0xCCFFFFFF, 0xC4F4F5F7, 0, 0, radius) : new Pane(0x9E101216, 0xB808090B, 0, 0, radius);
                return style == 0 ? p.trim(Pane.GLEAM, l ? 0xFF14171C : 0xFFF4F8FF, l ? 0x3314171C : 0x38C4CCD6) : p;
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = SHEEN;
        t.play = RING;
        t.glow = 0;
        t.style = Motion.CALM;
        t.scenery = Backdrop.SHOW;
        t.gap = 14;
        t.radii = new int[] { 2, 16, 34 };
        t.labelSpacing = 0.22f;
        t.figure = 0.86f;
        t.fonts = new String[] { "Montserrat-Light.ttf", "Montserrat-Light.ttf", "Montserrat-Regular.ttf", "Montserrat-Medium.ttf", "Montserrat-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF08090B; d.card = 0xFF0E1013; d.cardFilled = 0xFF16181B; d.cardTint = 0xFF2A2C2F; d.cardEdge = 0xFF2D2F32;
        d.text = 0xFFF5F7FA; d.text2 = 0xFFBEC5CF; d.text3 = 0xFF858E9B; d.album = 0xFF9DA4B0; d.artBg = 0xFF232528;
        d.pillEdge = 0xFF47494C; d.menuBg = 0xFF181A1D; d.menuEdge = 0xFF47494C; d.track = 0xFF35373A; d.ripple = 0x26F5F7FA;
        d.selected = 0xFF2D2F32; d.scrim = 0xA6040506; d.editVeil = 0x88050507; d.bright = 0xFFF5F7FA; d.accent = 0xFFE6EDF7; d.second = 0xFF9DB8D8;
        d.disc = new float[] { 0.08f, 0.09f, 0.10f }; d.ring = new float[] { 0.77f, 0.80f, 0.84f };
        Palette l = t.light;
        l.bg = 0xFFE9EBEE; l.card = 0xFFFBFBFC; l.cardFilled = 0xFFFDFDFD; l.cardTint = 0xFFDFE0E1; l.cardEdge = 0xFFDCDCDE;
        l.text = 0xFF14171C; l.text2 = 0xFF3F4752; l.text3 = 0xFF747D89; l.album = 0xFF646C77; l.artBg = 0xFFE6E6E8;
        l.pillEdge = 0xFFC2C3C5; l.menuBg = 0xFFFDFDFE; l.menuEdge = 0xFFC2C3C5; l.track = 0xFFD4D4D6; l.ripple = 0x1A14171C;
        l.selected = 0xFFDCDCDE; l.scrim = 0x5914171C; l.editVeil = 0x66FFFFFF; l.bright = 0xFF14171C; l.accent = 0xFF1D2733; l.second = 0xFF3A5A82;
        l.disc = new float[] { 0.96f, 0.96f, 0.96f }; l.ring = new float[] { 0.56f, 0.64f, 0.74f };
        return t;
    }

    /** Black and gold, corners cut at an angle, cells that light up as the engine turns faster. */
    private static Theme hexagone() {
        Theme t = new Theme("hexagone", "Hexagone") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                Pane p = l ? new Pane(0xE0FCFCFA, 0xD9EFEFEC, 0, 0, radius) : new Pane(0xC9141416, 0xD9080809, 0, 0, radius);
                return style == 1 ? p.trim(Pane.CUT, 0, 0) : p.trim(Pane.CUT, l ? 0xFFB98200 : 0xFFFFC21A, l ? 0x5917160F : 0x40FFFFFF);
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = CELLS;
        t.play = SLANT;
        t.icons = FLAT;
        t.glow = 0;
        t.style = Motion.SNAPPY;
        t.scenery = Backdrop.CELLS;
        t.gap = 10;
        t.radii = new int[] { 6, 16, 28 };
        t.pillRadius = 2;
        t.roundness = 0.15f;
        t.labelSpacing = 0.12f;
        t.figure = 1.12f;
        t.fonts = new String[] { "Rajdhani-Light.ttf", "Rajdhani-Light.ttf", "Rajdhani-Regular.ttf", "Rajdhani-Medium.ttf", "Rajdhani-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF0B0B0C; d.card = 0xFF111113; d.cardFilled = 0xFF19191B; d.cardTint = 0xFF2D2C2D; d.cardEdge = 0xFF303031;
        d.text = 0xFFF7F5EF; d.text2 = 0xFFBDB9AD; d.text3 = 0xFF6E6A61; d.album = 0xFFA4A095; d.artBg = 0xFF262627;
        d.pillEdge = 0xFF494949; d.menuBg = 0xFF1B1B1D; d.menuEdge = 0xFF494949; d.track = 0xFF383838; d.ripple = 0x26F7F5EF;
        d.selected = 0xFF303031; d.scrim = 0xA6060607; d.editVeil = 0x88070707; d.bright = 0xFFF7F5EF; d.accent = 0xFFFFC21A; d.second = 0xFFFF8A3A;
        d.disc = new float[] { 0.09f, 0.09f, 0.10f }; d.ring = new float[] { 1.00f, 0.76f, 0.10f };
        Palette l = t.light;
        l.bg = 0xFFE6E6E4; l.card = 0xFFF8F8F6; l.cardFilled = 0xFFFBFBFA; l.cardTint = 0xFFDDDDDB; l.cardEdge = 0xFFDAD9D7;
        l.text = 0xFF171613; l.text2 = 0xFF514E46; l.text3 = 0xFFA09D93; l.album = 0xFF6A675F; l.artBg = 0xFFE4E4E2;
        l.pillEdge = 0xFFC1C1BE; l.menuBg = 0xFFFCFCFB; l.menuEdge = 0xFFC1C1BE; l.track = 0xFFD2D2CF; l.ripple = 0x1A171613;
        l.selected = 0xFFDAD9D7; l.scrim = 0x59171613; l.editVeil = 0x66FFFFFF; l.bright = 0xFF171613; l.accent = 0xFF805700; l.second = 0xFF9E3D08;
        l.disc = new float[] { 0.95f, 0.95f, 0.94f }; l.ring = new float[] { 0.84f, 0.60f, 0.00f };
        return t;
    }

    /** The Earth from a station: the real sun, the towns lit at night over the user's own country; figures of a mission control. */
    private static Theme orbite() {
        Theme t = new Theme("orbite", "Orbite") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                int e = style == 1 ? 0 : l ? 0x2E0B5CAD : 0x2E9FD8FF;
                Pane p = l ? new Pane(0xD6FFFFFF, 0xCFF1F6FB, e, e, radius) : new Pane(0xA60A1220, 0xBF04070E, e, style == 1 ? 0 : 0x149FD8FF, radius);
                return style == 0 ? p.trim(Pane.TRACK, l ? 0xFF0B5CAD : 0xFF7FE0FF, l ? 0xFF0B5CAD : 0xFFFFFFFF) : p;
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = ORBIT;
        t.play = RING;
        t.glow = 0;
        t.style = Motion.CALM;
        t.scenery = Backdrop.ORBIT;
        t.gap = 12;
        t.radii = new int[] { 2, 14, 30 };
        t.labelSpacing = 0.14f;
        t.figure = 0.95f;
        t.fonts = new String[] { "Exo2-Light.ttf", "Exo2-Light.ttf", "Exo2-Regular.ttf", "Exo2-Medium.ttf", "Exo2-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF02040A; d.card = 0xFF0A101C; d.cardFilled = 0xFF121824; d.cardTint = 0xFF252B37; d.cardEdge = 0xFF282F3B;
        d.text = 0xFFEAF4FF; d.text2 = 0xFFA6BAD1; d.text3 = 0xFF5B6F89; d.album = 0xFF8EA2BA; d.artBg = 0xFF1E2530;
        d.pillEdge = 0xFF414854; d.menuBg = 0xFF141A26; d.menuEdge = 0xFF414854; d.track = 0xFF303743; d.ripple = 0x26EAF4FF;
        d.selected = 0xFF282F3B; d.scrim = 0xA6010206; d.editVeil = 0x88010206; d.bright = 0xFFEAF4FF; d.accent = 0xFF7FE0FF; d.second = 0xFFFFB95C;
        d.disc = new float[] { 0.07f, 0.09f, 0.14f }; d.ring = new float[] { 0.30f, 0.61f, 1.00f };
        Palette l = t.light;
        l.bg = 0xFFE3EDF7; l.card = 0xFFF7FAFD; l.cardFilled = 0xFFFAFCFE; l.cardTint = 0xFFDBDFE4; l.cardEdge = 0xFFD7DCE1;
        l.text = 0xFF0C1B2E; l.text2 = 0xFF40536A; l.text3 = 0xFF94A5B8; l.album = 0xFF5B6D83; l.artBg = 0xFFE2E6EA;
        l.pillEdge = 0xFFBDC3CA; l.menuBg = 0xFFFCFDFE; l.menuEdge = 0xFFBDC3CA; l.track = 0xFFCFD4DA; l.ripple = 0x1A0C1B2E;
        l.selected = 0xFFD7DCE1; l.scrim = 0x590C1B2E; l.editVeil = 0x66FFFFFF; l.bright = 0xFF0C1B2E; l.accent = 0xFF0B5CAD; l.second = 0xFF8F5400;
        l.disc = new float[] { 0.94f, 0.95f, 0.97f }; l.ring = new float[] { 0.56f, 0.76f, 0.95f };
        return t;
    }

    /** The shell of a console of the year 2000: bevelled plates of bluish metal, printed dots, amber keys, a disc that turns with the music. */
    private static Theme console() {
        Theme t = new Theme("console", "Console 2000") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                if (style == 1) return l ? new Pane(0xE8EEF3FF, 0xE0D8E1F6, 0, 0, radius) : new Pane(0xD6262F56, 0xE0151A34, 0, 0, radius);
                Pane p = l ? new Pane(0xE3EFF4FF, 0xDBD3DEF6, 0, 0, radius) : new Pane(0xD1252E55, 0xDE141932, 0, 0, radius);
                return p.trim(Pane.PLATE, l ? 0xFFFFFFFF : 0xFF8393CC, l ? 0xFF3D4F97 : 0xFF090C1C);
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = SLOT;
        t.play = SQUARE;
        t.icons = PLATED;
        t.knob = new int[] { 0xFFB9C6EE, 0xFF4A5A9C, 0xFFF4F7FF, 0xFF93A5DA, 0xFF141A33 };
        t.glow = 0;
        t.style = Motion.SPRINGY;
        t.scenery = Backdrop.PLATES;
        t.gap = 10;
        t.radii = new int[] { 4, 14, 28 };
        t.pillRadius = 12;
        t.roundness = 0.6f;
        t.labelCaps = false;
        t.labelSpacing = 0.02f;
        t.figure = 0.72f;
        t.fonts = new String[] { "NyxWide-Regular.ttf", "NyxWide-Regular.ttf", "Exo2-Regular.ttf", "Exo2-Medium.ttf", "Exo2-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF11152B; d.card = 0xFF1C2342; d.cardFilled = 0xFF232A49; d.cardTint = 0xFF353C59; d.cardEdge = 0xFF393F5C;
        d.text = 0xFFF0F4FF; d.text2 = 0xFFB6C0E2; d.text3 = 0xFF7480A8; d.album = 0xFFA1ACCF; d.artBg = 0xFF2F3653;
        d.pillEdge = 0xFF505670; d.menuBg = 0xFF262C4B; d.menuEdge = 0xFF505670; d.track = 0xFF404762; d.ripple = 0x26F0F4FF;
        d.selected = 0xFF393F5C; d.scrim = 0xA6090C18; d.editVeil = 0x880A0D1A; d.bright = 0xFFF0F4FF; d.accent = 0xFFFFB52E; d.second = 0xFF9DB2FF;
        d.disc = new float[] { 0.14f, 0.16f, 0.28f }; d.ring = new float[] { 0.68f, 0.75f, 0.90f };
        Palette l = t.light;
        l.bg = 0xFFC3CFEA; l.card = 0xFFE6ECFA; l.cardFilled = 0xFFF0F4FC; l.cardTint = 0xFFCDD3E2; l.cardEdge = 0xFFCAD0DF;
        l.text = 0xFF141A33; l.text2 = 0xFF3D476F; l.text3 = 0xFF8D98BD; l.album = 0xFF576188; l.artBg = 0xFFD3D9E8;
        l.pillEdge = 0xFFB3B9C9; l.menuBg = 0xFFF5F7FD; l.menuEdge = 0xFFB3B9C9; l.track = 0xFFC2C8D8; l.ripple = 0x1A141A33;
        l.selected = 0xFFCAD0DF; l.scrim = 0x59141A33; l.editVeil = 0x66FFFFFF; l.bright = 0xFF141A33; l.accent = 0xFF2F3F95; l.second = 0xFF7C4A00;
        l.disc = new float[] { 0.88f, 0.90f, 0.96f }; l.ring = new float[] { 0.24f, 0.31f, 0.59f };
        return t;
    }

    /** Five round instruments one behind the other, white marks, red needles, a rim of polished steel. */
    private static Theme cockpit() {
        Theme t = new Theme("cockpit", "Cockpit") {
            @Override Pane plate(boolean l, int style, float radius) {
                if (style == 2) return new Pane(0, 0, 0, 0, radius);
                int e = style == 1 ? 0 : l ? 0x2415171B : 0x24F7F8FB;
                Pane p = l ? new Pane(0xDEFFFFFF, 0xD6F2F3F5, e, e, radius) : new Pane(0xB815171B, 0xCC08090B, e, style == 1 ? 0 : 0x0FF7F8FB, radius);
                return style == 0 ? p.trim(Pane.ARC, l ? 0xFF8F959E : 0xFFE3E6EB, l ? 0xFFD5001C : 0xFFFF2A38) : p;
            }
        };
        t.landscape = t.wave = t.rail = true;
        t.motion = Motion.FULL;
        t.backdrop = Backdrop.MOVING;
        t.showy = true;
        t.trace = REVS;
        t.play = DISC;
        t.dials = true;
        t.glow = 0;
        t.style = Motion.SPRINGY;
        t.scenery = Backdrop.TACHO;
        t.gap = 12;
        t.radii = new int[] { 6, 28, 48 };
        t.labelSpacing = 0.07f;
        t.figure = 1.02f;
        t.fonts = new String[] { "SofiaSemi-Light.ttf", "SofiaSemi-Light.ttf", "SofiaSemi-Regular.ttf", "SofiaSemi-Medium.ttf", "SofiaSemi-SemiBold.ttf" };
        Palette d = t.dark;
        d.bg = 0xFF08090B; d.card = 0xFF101215; d.cardFilled = 0xFF181A1D; d.cardTint = 0xFF2C2E31; d.cardEdge = 0xFF2F3134;
        d.text = 0xFFF8F9FC; d.text2 = 0xFFB0B5BE; d.text3 = 0xFF626872; d.album = 0xFF979CA6; d.artBg = 0xFF25272A;
        d.pillEdge = 0xFF494B4E; d.menuBg = 0xFF1A1C1F; d.menuEdge = 0xFF494B4E; d.track = 0xFF37393C; d.ripple = 0x26F8F9FC;
        d.selected = 0xFF2F3134; d.scrim = 0xA6040506; d.editVeil = 0x88050507; d.bright = 0xFFF8F9FC; d.accent = 0xFFFF4A56; d.second = 0xFFFF9A7A;
        d.disc = new float[] { 0.09f, 0.10f, 0.11f }; d.ring = new float[] { 0.89f, 0.90f, 0.92f };
        Palette l = t.light;
        l.bg = 0xFFE6E7E9; l.card = 0xFFF9F9FA; l.cardFilled = 0xFFFBFBFC; l.cardTint = 0xFFDEDEDF; l.cardEdge = 0xFFDADADC;
        l.text = 0xFF15171B; l.text2 = 0xFF50555D; l.text3 = 0xFFA0A5AD; l.album = 0xFF6A6F77; l.artBg = 0xFFE4E5E6;
        l.pillEdge = 0xFFC1C2C3; l.menuBg = 0xFFFDFDFD; l.menuEdge = 0xFFC1C2C3; l.track = 0xFFD2D3D4; l.ripple = 0x1A15171B;
        l.selected = 0xFFDADADC; l.scrim = 0x5915171B; l.editVeil = 0x66FFFFFF; l.bright = 0xFF15171B; l.accent = 0xFFC4001A; l.second = 0xFF8A3A10;
        l.disc = new float[] { 0.95f, 0.95f, 0.95f }; l.ring = new float[] { 0.84f, 0.00f, 0.11f };
        return t;
    }

    /** The accent of this sky (Heaven), dark and light. */
    void sky(int[] dark, int[] light) {
        if (this.dark.accent == dark[0] && this.light.accent == light[0]) return;
        this.dark.accent = dark[0]; this.dark.second = dark[1];
        this.light.accent = light[0]; this.light.second = light[1];
        tonedWith = null;
    }

    // ------------------------------------------------------------------ the user's choice

    static final String PREF = "skin";      // "theme" is the older setting for dark, light, sun...

    /** The theme chosen; the first one when none is, or when it is gone. */
    static Theme chosen(SharedPreferences p) {
        String id = p.getString(PREF, NYX.id);
        for (Theme t : ALL) if (t.id.equals(id)) return t;
        return NYX;
    }

    /** Where a look setting of this theme is saved. Nyx keeps the names from before there were themes. */
    String key(String setting) { return this == NYX ? setting : setting + "@" + id; }

    static final String[] LOOK = { "number", "tone", "accent", "figures", "texts", "size", "caps", "cardStyle", "corners", "stroke", "veil", "gap", "buttons", "trace", "play", "icons", "dials", "motion", "motionStyle", "touch", "backdrop", "scenery", "backdropTint", "groundBlur", "groundKeep", "weatherLook", "glassBlur", "glassBend" };

    boolean customised(SharedPreferences p) {
        for (String k : LOOK) if (p.contains(key(k))) return true;
        return false;
    }

    void reset(SharedPreferences p) {
        SharedPreferences.Editor e = p.edit();
        for (String k : LOOK) e.remove(key(k));
        e.commit();
    }

    String accent(SharedPreferences p) { return p.getString(key("accent"), tone.grey && !"own".equals(accent) ? "white" : accent); }

    /** Accents offered: the theme's own colour first, when it has one; one's own last. */
    String[] accents() { return ends(Ui.ACCENTS, "own", Tone.FREE); }
    String[] accentNames() { return ends(Ui.ACCENT_NAMES, "Du thème", "Libre"); }

    private String[] ends(String[] all, String first, String last) {
        int n = "own".equals(accent) ? 1 : 0;
        String[] a = new String[all.length + n + 1];
        if (n == 1) a[0] = first;
        System.arraycopy(all, 0, a, n, all.length);
        a[a.length - 1] = last;
        return a;
    }

    int accentColour(String key, boolean lightOne) {
        return picked(key, palette(lightOne));
    }

    private int picked(String key, Palette p) {
        int c = plainly(key, p);
        // the ready-made ones were chosen for the black of Nyx: on another card, light or dark enough to be read
        if (this == NYX || "own".equals(key) || "white".equals(key) || key.startsWith(Tone.FREE)) return c;
        return Tone.readable(c, Landscape.mix(p.bg | 0xFF000000, p.card | 0xFF000000, (p.card >>> 24) / 255f));
    }

    private static int plainly(String key, Palette p) {
        if ("own".equals(key)) return p.accent;
        if ("white".equals(key)) return p.text;
        if (key.startsWith(Tone.FREE)) return Tone.accent(key);
        for (int i = 2; i < Ui.ACCENTS.length; i++) if (Ui.ACCENTS[i].equals(key)) return Ui.ACCENT_COLOURS[i - 2];
        return Ui.RED;
    }
}
