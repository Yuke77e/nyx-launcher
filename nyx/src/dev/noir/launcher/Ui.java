package dev.noir.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.TextView;

/** Shared look: sizes are given in "720p units" so the layout is the same whatever the density. */
final class Ui {
    static final int BLACK = 0xFF000000;
    static final int RED = 0xFFB3121F;
    static boolean isLight;
    static int BG, CARD, CARD_EDGE, TEXT, TEXT_2, TEXT_3, TEXT_ALBUM, ART_BG, PILL_EDGE, MENU_BG, MENU_EDGE,
            TRACK, RIPPLE, ACCENT, SECOND, ON_ACCENT, SELECTED, SCRIM, EDIT_VEIL, CARD_TINT, BRIGHT;
    static float[] DISC, RING;

    static Theme theme;
    private static Theme.Palette palette;

    /** Accent: a key of theme.accents() ("white" means monochrome: white on dark, near-black on light). */
    static void setTheme(Theme t, boolean lightTheme, String accent) {
        theme = t;
        isLight = lightTheme;
        Theme.Palette p = palette = t.palette(lightTheme);
        BG = p.bg; CARD = p.card; CARD_EDGE = p.cardEdge; TEXT = p.text; TEXT_2 = p.text2; TEXT_3 = p.text3;
        TEXT_ALBUM = p.album; ART_BG = p.artBg; PILL_EDGE = p.pillEdge; MENU_BG = p.menuBg; MENU_EDGE = p.menuEdge;
        TRACK = p.track; RIPPLE = p.ripple; SELECTED = p.selected; SCRIM = p.scrim; EDIT_VEIL = p.editVeil;
        CARD_TINT = p.cardTint; BRIGHT = p.bright; DISC = p.disc; RING = p.ring;
        ACCENT = t.accentColour(accent, lightTheme);
        SECOND = p.second;
        plainSelect = t.glass && "own".equals(accent);
        ON_ACCENT = plainSelect ? BG : ACCENT == TEXT ? BG : ACCENT == RED || "red".equals(accent) && Tone.contrast(ACCENT, 0xFFFFFFFF) > 3 || ("own".equals(accent) || accent.startsWith(Tone.FREE)) && dark(ACCENT) ? 0xFFFFFFFF : 0xFF000000;
    }

    private static boolean dark(int c) { return (c >> 16 & 255) * 0.30f + (c >> 8 & 255) * 0.59f + (c & 255) * 0.11f < 140; }

    /** The theme chosen, with the user's settings for it. */
    static void load(Context c, android.content.SharedPreferences p, boolean lightTheme) {
        Theme t = Theme.chosen(p);
        for (Theme x : Theme.ALL) x.wear(p);
        Living.load(p);
        Heaven.load(p);
        setTheme(t, lightTheme, t.accent(p));
        cardStyle = p.getInt(t.key("cardStyle"), t.cardStyle);
        corners = Math.max(0, Math.min(2, p.getInt(t.key("corners"), t.corners)));
        gap = p.getInt(t.key("gap"), t.gap);
        Motion.level = p.getInt(t.key("motion"), t.motion);
        Motion.style = Math.max(0, Math.min(Motion.STYLES.length - 1, p.getInt(t.key("motionStyle"), t.style)));
        Motion.relief = p.getInt(t.key("touch"), t.relief ? 1 : 0) == 1;
        backdrop = p.getInt(t.key("backdrop"), t.backdrop);
        wallpaper = backdrop != Backdrop.PLAIN;
        scenery = Math.max(0, Math.min(Backdrop.KINDS.length - 1, p.getInt(t.key("scenery"), t.scenery)));
        Backdrop.wear(p, t);
        if (!wallpaper || !t.lens || !Backdrop.bends(scenery)) Lens.behind(null);
        Lens.blur = Theme.BLUR_OF[Math.max(0, Math.min(3, p.getInt(t.key("glassBlur"), t.blur)))];
        Lens.bends = Theme.BEND_OF[Math.max(0, Math.min(3, p.getInt(t.key("glassBend"), 2)))];
        clear3d = p.getBoolean("clear3d", true);
        weatherLook = Vista.look(p, t);
        fonts(c);
    }

    static final String[] ACCENTS = { "red", "white", "amber", "blue", "green", "violet" };
    static final String[] ACCENT_NAMES = { "Rouge", "Blanc", "Ambre", "Bleu", "Vert", "Violet" };
    static final int[] ACCENT_COLOURS = { 0xFFE0A030, 0xFF4C8DDB, 0xFF4CAF78, 0xFF9C7BD8 };
    /** widget cards: 0 outline, 1 filled, 2 none; corners 0 sharp, 1 round, 2 very round; gap between widgets */
    static int cardStyle, corners = 1, gap = 18;

    static { setTheme(Theme.NYX, false, "red"); }

    /** the home screens have a picture behind them */
    static boolean wallpaper;
    static int backdrop = Backdrop.PLAIN, scenery;
    /** how the weather is drawn (Vista) */
    static int weatherLook = Vista.PLAIN;
    /** what is selected is white (black on light) rather than of the accent's colour */
    private static boolean plainSelect;

    static float scale = 1f;
    static Typeface thin, light, regular, medium, semibold;

    static void init(Context c) {
        android.util.DisplayMetrics dm = c.getResources().getDisplayMetrics();
        scale = Math.min(dm.widthPixels, dm.heightPixels) / 720f;
        if (thin == null) load(c, c.getSharedPreferences("noir", Context.MODE_PRIVATE), isLight);
    }

    private static void fonts(Context c) {
        thin = theme.font(c, Theme.THIN);
        light = theme.font(c, Theme.LIGHT);
        regular = theme.font(c, Theme.REGULAR);
        medium = theme.font(c, Theme.MEDIUM);
        semibold = theme.font(c, Theme.SEMIBOLD);
    }

    /** How much of this size a wide face may keep so that these words stay within so many units; 1: they do already. */
    static float room(String s, Typeface f, float size, float most) {
        android.graphics.Paint p = new android.graphics.Paint();
        p.setTypeface(f);
        p.setTextSize(100);
        return Math.min(1, most / Math.max(1, p.measureText(s) * size / 100));
    }

    static int u(float v) { return Math.round(v * scale); }

    /** A corner radius, as round as the theme wants. */
    static int r(float v) { return u(v * theme.roundness()); }

    static int cardRadius() { return u(theme.radii[corners]); }

    /** A line of this thickness, more or less as the user wants. */
    static int line(float v) { return Math.max(1, u(v * theme.stroke)); }

    /** The size of a text, as the user wants it. */
    static void size(TextView t, float size) { t.setTextSize(TypedValue.COMPLEX_UNIT_PX, u(size * theme.size)); }

    static TextView text(Context c, Typeface tf, float size, int color) {
        if (tf == light) size *= theme.figure();
        else if (tf == medium) size *= theme.body();
        TextView t = new Fit(c);
        // letters where they belong, not at the nearest pixel: small texts are better spaced and as wide as measured
        t.setPaintFlags(t.getPaintFlags() | Paint.SUBPIXEL_TEXT_FLAG);
        t.setTypeface(tf);
        size(t, size);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    /** Text on several lines no wider than its longest line, so that it can be centred as a block. */
    static TextView snug(Context c, Typeface tf, float size, int color) {
        TextView t = new TextView(c) {
            @Override protected void onMeasure(int ws, int hs) {
                super.onMeasure(ws, hs);
                android.text.Layout l = getLayout();
                if (l == null || l.getLineCount() < 2) return;
                float w = 0;
                for (int i = 0; i < l.getLineCount(); i++) w = Math.max(w, l.getLineWidth(i));
                setMeasuredDimension(Math.min(getMeasuredWidth(), (int) Math.ceil(w) + getPaddingLeft() + getPaddingRight()), getMeasuredHeight());
            }
        };
        t.setTypeface(tf);
        size(t, size);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    /** Small spaced caps label, used as card headers. */
    static TextView label(Context c, String s, int color) {
        TextView t = text(c, medium, 15, color);
        t.setText(s);
        t.setAllCaps(theme.labelCaps());
        t.setLetterSpacing(theme.labelSpacing());
        return t;
    }

    static Drawable card() {
        int radius = cardRadius();
        Drawable own = theme.card(isLight, cardStyle, radius);
        if (own != null) return pressable(own, radius);
        GradientDrawable g = new GradientDrawable();
        // no card over a wallpaper: let it show through
        int ground = cardStyle == 1 ? palette.cardFilled : cardStyle == 2 ? wallpaper ? 0 : BG : CARD;
        g.setColor(wallpaper ? theme.veiled(ground, BG) : ground);
        g.setCornerRadius(radius);
        if (cardStyle == 0) g.setStroke(line(1), CARD_EDGE);
        return pressable(g, radius);
    }

    /** The edge of a card alone, for a tile that a picture fills; null: cards have none. */
    static Drawable edge() {
        Pane own = theme.card(isLight, cardStyle, cardRadius());
        if (own != null) return own.bare();
        return cardStyle == 0 ? outline(line(1), CARD_EDGE) : null;
    }

    /** The frame of a tile that holds a picture; null: no theme draws it. */
    static Pane frame() { return theme.card(isLight, cardStyle, cardRadius()); }

    /** The picture of a tile, cut where the frame of the theme is; the tile has the card of the theme behind it. */
    static void framed(View v) {
        final Pane p = frame();
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline o) {
                int w = view.getWidth(), h = view.getHeight(), in = p == null ? 0 : (int) Math.ceil(p.hold(w, h));
                o.setRoundRect(in, in, w - in, h - in, p == null ? cardRadius() : p.held(in));
            }
        });
        v.setClipToOutline(true);
    }

    static Drawable outline(int width, int colour) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(cardRadius());
        g.setStroke(width, colour);
        return g;
    }

    static Drawable pressable(Drawable content, float radius) {
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(radius);
        return new RippleDrawable(ColorStateList.valueOf(RIPPLE), content, mask);
    }

    /** Something to press, which gives way under the finger when the interface moves. */
    private static Drawable button(Drawable content, float radius) {
        if (!Motion.on()) return pressable(content, radius);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(radius);
        return new Press(content, mask);
    }

    private static final class Press extends RippleDrawable {
        private boolean down;
        Press(Drawable content, Drawable mask) { super(ColorStateList.valueOf(RIPPLE), content, mask); }
        @Override protected boolean onStateChange(int[] state) {
            boolean changed = super.onStateChange(state), now = false;
            for (int s : state) if (s == android.R.attr.state_pressed) now = true;
            if (now != down) {
                down = now;
                View v = Lens.host(this);
                if (v != null) Motion.press(v, down);
            }
            return changed;
        }
    }

    /** the 3D car stands on the card as anything else does; false: on a plain colour, quicker to draw */
    static boolean clear3d = true;

    /** The colour behind the 3D car when its card is all of one colour; 0: the car is drawn over what the card shows. */
    static int ground3d() {
        if (wallpaper || theme.card(isLight, cardStyle, 0) != null) return clear3d ? 0 : CARD;
        return cardStyle == 1 ? palette.cardFilled : cardStyle == 2 ? BG : CARD;
    }

    /** A card which is a surface of one colour, or over something that must not show through. */
    static Drawable card3d() {
        if (theme.card(isLight, cardStyle, 0) == null) return card();
        int top = isLight ? 0xFFFFFFFF : 0x3DFFFFFF, bottom = isLight ? 0x1F101020 : 0x12FFFFFF;
        if (!theme.glass) top = bottom = isLight ? 0x24000000 : 0x2BFFFFFF;
        if (cardStyle != 0) top = bottom = 0;
        return pressable(new Pane(CARD, CARD, top, bottom, cardRadius()), cardRadius());
    }

    /** What stands behind a whole page. */
    static void page(View v) {
        if (theme.lens && wallpaper && Backdrop.bends(scenery)) v.setBackground(new Lens.Page(BG & 0xFFFFFF | (isLight ? 0x99000000 : 0xA8000000)));
        else if (theme.glass || theme.metal) v.setBackground(new Pane(Landscape.mix(BG, isLight ? 0xFFFFFFFF : theme.metal ? 0xFF343A40 : 0xFF2A2C3E, 0.55f), BG, 0, 0, 0).toned(theme.tone.lift == 0 ? theme.tone : Tone.NONE, isLight));
        else v.setBackgroundColor(BG);
    }

    static Drawable pill(int fill, int stroke) {
        if (theme.glass) {
            float r = u(theme.pillRadius());
            if (fill == ACCENT) {
                int f = plainSelect ? TEXT : ACCENT;
                return button(new Pane(Landscape.mix(f, 0xFFFFFFFF, isLight ? 0.10f : 0.25f), f, 0, 0, r), r);
            }
            if (fill == 0) return button((isLight ? new Pane(0x80FFFFFF, 0x40FFFFFF, 0x2A101020, 0x1C101020, r) : new Pane(0x1CFFFFFF, 0x0CFFFFFF, 0x40FFFFFF, 0x1AFFFFFF, r)).lines(theme.stroke), r);
        }
        if (theme.metal && fill == ACCENT) return button(new Metal(Landscape.mix(fill, 0xFFFFFFFF, isLight ? 0.18f : 0.34f), fill, true, true, u(theme.pillRadius())).lit(theme.tone), u(theme.pillRadius()));
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(u(theme.pillRadius()));
        if (stroke != 0) g.setStroke(line(1.5f), stroke);
        return button(g, u(theme.pillRadius()));
    }

    static void roundClip(View v, final float radius) {
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline o) {
                o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        v.setClipToOutline(true);
    }

    /** Transport and system glyphs drawn as paths, so they stay crisp and match the type. */
    static final class Glyph extends View {
        static final int PREV = 0, PLAY = 1, PAUSE = 2, NEXT = 3, GRID = 4, NOTE = 5, CAR = 6, MOON = 7, CAMERA = 8, GEAR = 9, SLIDERS = 10;
        private int kind;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private boolean circled;

        Glyph(Context c, int kind, int color, boolean circled) {
            super(c);
            this.kind = kind;
            this.circled = circled;
            p.setColor(color);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(Math.max(1.5f, u(1.6f)));
            ring.setColor(color);
            setBackground(button(null, u(100)));
        }

        private int tile;
        private float turned;
        /** the play button's own colour (0: that of the theme) and how square it is, from 0 to 1 */
        private int disc, shade;
        private float square;

        /** The gear turns by one tooth. */
        void spin() {
            if (!Motion.on()) return;
            android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0, 45);
            a.setDuration(Motion.time(420));
            a.setInterpolator(Motion.move());
            a.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(android.animation.ValueAnimator v) { turned = (Float) v.getAnimatedValue() % 45; invalidate(); } });
            a.start();
        }

        /** Sits on a small pane lit from below by this colour. */
        Glyph tile(int colour) { tile = theme.tone.vivid(colour); return this; }
        /** Takes this colour, little by little; 0: the theme's again. */
        void disc(int colour) {
            if (colour == disc) return;
            final int from = disc == 0 ? theme.play() == Theme.MORPH && circled ? ACCENT : CARD_TINT : disc, to = colour == 0 ? circled ? ACCENT : CARD_TINT : colour;
            disc = colour;
            shade = to;
            invalidate();
            if (!Motion.on() || !isShown()) return;
            android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0, 1);
            a.setDuration(700);
            a.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(android.animation.ValueAnimator v) { if (disc == 0 ? to != (circled ? ACCENT : CARD_TINT) : to != disc) return; shade = Landscape.mix(from, to, (Float) v.getAnimatedValue()); invalidate(); } });
            a.start();
        }

        /** What the play button sits on. */
        private void drawBase(Canvas c, float cx, float cy, float r) {
            if (theme.play() == Theme.RING) { c.drawCircle(cx, cy, r, ring); return; }
            int under = theme.play() == Theme.DISC ? p.getColor() : theme.play() == Theme.MORPH && shade != 0 ? shade : ACCENT, on = theme.play() == Theme.DISC ? isLight ? 0xFFFFFFFF : 0xFF101014 : ON_ACCENT;
            if (theme.play() == Theme.KNOB) {
                int[] own = theme.knob == null ? null : theme.knob.clone();
                boolean follows = false;
                for (int i = 0; own != null && i < 4; i++) { int to = theme.follow(own[i], isLight); follows |= to != own[i]; own[i] = to; }
                Metal k = own != null ? new Metal(own[isLight ? 2 : 0], own[isLight ? 3 : 1], true, isLight, r) : new Metal(isLight ? 0xFFFFFFFF : 0xFF4A525A, isLight ? 0xFFC9D0D6 : 0xFF1D2125, true, isLight, r);
                if (!follows) k.toned(theme.tone, isLight);
                k.setBounds(Math.round(cx - r), Math.round(cy - r), Math.round(cx + r), Math.round(cy + r));
                k.draw(c);
                if (own != null) p.setColor(follows ? ON_ACCENT : own[4]);
                return;
            }
            p.setColor(under);
            if (theme.play() == Theme.SLANT) {
                float a = r * 0.80f, lean = r * 0.26f, b = r * 1.02f;
                android.graphics.Path q = new android.graphics.Path();
                q.moveTo(cx - b + lean, cy - a); q.lineTo(cx + b + lean, cy - a); q.lineTo(cx + b - lean, cy + a); q.lineTo(cx - b - lean, cy + a); q.close();
                p.setPathEffect(new android.graphics.CornerPathEffect(r * 0.16f));
                c.drawPath(q, p);
                p.setPathEffect(null);
                p.setColor(on);
                return;
            }
            float side = theme.play() == Theme.SQUARE ? r * 0.86f : r, corner = theme.play() == Theme.SQUARE ? 0 : r * (1 - 0.58f * square);
            c.drawRoundRect(new RectF(cx - side, cy - side, cx + side, cy + side), corner, corner, p);
            p.setColor(on);
        }

        private void drawTile(Canvas c, float cx, float cy, float side) {
            Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
            if (theme.icons() != Theme.GLOWING) {
                Pane plate = theme.icons() == Theme.FLAT ? new Pane(shade == 0 ? CARD_TINT : shade, shade == 0 ? CARD_TINT : shade, 0, 0, side * 0.36f)
                        : new Metal(isLight ? 0xFFFDFDFE : 0xFF3C444B, isLight ? 0xFFCDD4D9 : 0xFF1B1F23, true, isLight, side * 0.5f).toned(theme.tone, isLight);
                plate.setBounds(Math.round(cx - side / 2), Math.round(cy - side / 2), Math.round(cx + side / 2), Math.round(cy + side / 2));
                plate.draw(c);
                return;
            }
            q.setShader(new android.graphics.RadialGradient(cx, cy + side * 0.01f, side * 0.65f, tile & 0xFFFFFF | (isLight ? 0x50000000 : 0x78000000), tile & 0xFFFFFF, android.graphics.Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy + side * 0.01f, side * 0.65f, q);
            Pane k = theme.lens ? new Lens(tile & 0xFFFFFF | (isLight ? 0x66000000 : 0x4D000000), tile & 0xFFFFFF | (isLight ? 0xA6000000 : 0xA0000000), isLight ? 0xFFFFFFFF : 0xE0FFFFFF, 0, side * 0.36f)
                    : isLight ? new Pane(0xFFFFFFFF, Landscape.mix(tile, 0xFFFFFFFF, 0.45f), 0xFFFFFFFF, tile & 0xFFFFFF | 0x60000000, side * 0.30f)
                    : new Pane(0xFF34343D, Landscape.mix(tile, 0xFF1A1A20, 0.28f), 0x66FFFFFF, tile & 0xFFFFFF | 0x90000000, side * 0.30f);
            if (!theme.lens) k.toned(theme.tone, isLight);
            k.setBounds(Math.round(cx - side / 2), Math.round(cy - side / 2), Math.round(cx + side / 2), Math.round(cy + side / 2));
            k.draw(c);
        }

        void setKind(int k) {
            if (k == kind) return;
            kind = k;
            invalidate();
            if (!circled || theme.play() != Theme.MORPH) return;
            // squared while it plays, round when it stops
            float to = k == PAUSE ? 1 : 0;
            if (!Motion.on() || !isShown()) { square = to; return; }
            android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(square, to);
            a.setDuration(Motion.time(360));
            a.setInterpolator(Motion.move());
            a.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(android.animation.ValueAnimator v) { square = Math.max(-0.1f, (Float) v.getAnimatedValue()); invalidate(); } });
            a.start();
        }
        void setColor(int color) { p.setColor(color); ring.setColor(color); invalidate(); }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f;
            float s = Math.min(w, h) * (circled ? 0.22f : 0.30f);
            if (tile != 0) { float side = Math.min(w, h) * 0.76f; drawTile(c, cx, cy, side); s *= 0.80f; }
            int was = p.getColor();
            if (circled && kind != PLAY && kind != PAUSE) c.drawCircle(cx, cy, Math.min(w, h) / 2f - ring.getStrokeWidth(), ring);
            else if (circled) drawBase(c, cx, cy, Math.min(w, h) / 2f - ring.getStrokeWidth());
            path.reset();
            path.setFillType(Path.FillType.WINDING);
            switch (kind) {
                case PLAY:
                    path.moveTo(cx - s * 0.7f, cy - s); path.lineTo(cx + s, cy); path.lineTo(cx - s * 0.7f, cy + s); path.close();
                    c.drawPath(path, p); break;
                case PAUSE: {
                    float bw = s * 0.42f;
                    c.drawRoundRect(new RectF(cx - s * 0.75f, cy - s, cx - s * 0.75f + bw, cy + s), bw / 3, bw / 3, p);
                    c.drawRoundRect(new RectF(cx + s * 0.75f - bw, cy - s, cx + s * 0.75f, cy + s), bw / 3, bw / 3, p);
                    break;
                }
                case PREV: case NEXT: {
                    float d = kind == NEXT ? 1 : -1, bw = s * 0.2f;
                    path.moveTo(cx - d * s * 0.8f, cy - s * 0.85f); path.lineTo(cx + d * s * 0.55f, cy); path.lineTo(cx - d * s * 0.8f, cy + s * 0.85f); path.close();
                    c.drawPath(path, p);
                    float bx = cx + d * s * 0.65f;
                    c.drawRoundRect(new RectF(Math.min(bx, bx + d * bw), cy - s * 0.85f, Math.max(bx, bx + d * bw), cy + s * 0.85f), bw / 2, bw / 2, p);
                    break;
                }
                case MOON: {
                    android.graphics.Path round = new android.graphics.Path(), bite = new android.graphics.Path();
                    round.addCircle(cx, cy, s * 0.95f, android.graphics.Path.Direction.CW);
                    bite.addCircle(cx + s * 0.55f, cy - s * 0.4f, s * 0.8f, android.graphics.Path.Direction.CW);
                    round.op(bite, android.graphics.Path.Op.DIFFERENCE);
                    c.drawPath(round, p);
                    break;
                }
                case CAMERA: {
                    float bw = s * 1.15f, bh = s * 0.75f;
                    path.addRoundRect(new RectF(cx - bw, cy - bh + s * 0.1f, cx + bw, cy + bh + s * 0.1f), s * 0.22f, s * 0.22f, Path.Direction.CW);
                    path.addRoundRect(new RectF(cx - s * 0.5f, cy - bh - s * 0.22f, cx + s * 0.5f, cy - bh + s * 0.3f), s * 0.12f, s * 0.12f, Path.Direction.CW);
                    Paint line = new Paint(ring);
                    line.setStrokeWidth(Math.max(1.5f, s * 0.14f));
                    c.drawPath(path, line);
                    c.drawCircle(cx, cy + s * 0.1f, s * 0.42f, line);
                    break;
                }
                case GRID: {
                    float r = s * 0.17f, g = s * 0.62f;
                    for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) c.drawCircle(cx + i * g, cy + j * g, r, p);
                    break;
                }
                case CAR: {
                    // seen from the front: roof and windscreen, body, two lamps, two wheels
                    float k = s * 1.12f;
                    path.setFillType(Path.FillType.EVEN_ODD);
                    path.moveTo(cx - k * 0.98f, cy + k * 0.62f);
                    path.lineTo(cx - k * 0.98f, cy + k * 0.02f);
                    path.quadTo(cx - k * 0.97f, cy - k * 0.12f, cx - k * 0.84f, cy - k * 0.20f);
                    path.lineTo(cx - k * 0.62f, cy - k * 0.72f);
                    path.quadTo(cx - k * 0.55f, cy - k * 0.86f, cx - k * 0.38f, cy - k * 0.87f);
                    path.quadTo(cx, cy - k * 0.92f, cx + k * 0.38f, cy - k * 0.87f);
                    path.quadTo(cx + k * 0.55f, cy - k * 0.86f, cx + k * 0.62f, cy - k * 0.72f);
                    path.lineTo(cx + k * 0.84f, cy - k * 0.20f);
                    path.quadTo(cx + k * 0.97f, cy - k * 0.12f, cx + k * 0.98f, cy + k * 0.02f);
                    path.lineTo(cx + k * 0.98f, cy + k * 0.62f);
                    path.close();
                    path.moveTo(cx - k * 0.62f, cy - k * 0.24f);
                    path.lineTo(cx - k * 0.46f, cy - k * 0.63f);
                    path.quadTo(cx, cy - k * 0.72f, cx + k * 0.46f, cy - k * 0.63f);
                    path.lineTo(cx + k * 0.62f, cy - k * 0.24f);
                    path.close();
                    path.addOval(new RectF(cx - k * 0.78f, cy + k * 0.04f, cx - k * 0.42f, cy + k * 0.30f), Path.Direction.CW);
                    path.addOval(new RectF(cx + k * 0.42f, cy + k * 0.04f, cx + k * 0.78f, cy + k * 0.30f), Path.Direction.CW);
                    c.drawPath(path, p);
                    c.drawRoundRect(new RectF(cx - k * 0.92f, cy + k * 0.5f, cx - k * 0.60f, cy + k * 0.88f), k * 0.09f, k * 0.09f, p);
                    c.drawRoundRect(new RectF(cx + k * 0.60f, cy + k * 0.5f, cx + k * 0.92f, cy + k * 0.88f), k * 0.09f, k * 0.09f, p);
                    break;
                }
                case GEAR: {
                    // eight soft teeth around a hole; turned by an eighth it looks the same
                    float out = s * 1.12f, in = s * 0.84f;
                    for (int i = 0; i < 8; i++) {
                        double a = Math.PI / 4 * i - Math.PI / 2;
                        double[] at = { a - 0.27, a - 0.17, a + 0.17, a + 0.27 };
                        for (int j = 0; j < 4; j++) {
                            float r = j == 1 || j == 2 ? out : in, x = cx + (float) Math.cos(at[j]) * r, y = cy + (float) Math.sin(at[j]) * r;
                            if (i == 0 && j == 0) path.moveTo(x, y); else path.lineTo(x, y);
                        }
                    }
                    path.close();
                    Paint q = new Paint(p);
                    q.setPathEffect(new android.graphics.CornerPathEffect(s * 0.16f));
                    Path hole = new Path();
                    hole.addCircle(cx, cy, s * 0.36f, Path.Direction.CW);
                    c.save();
                    c.rotate(turned, cx, cy);
                    c.clipPath(hole, android.graphics.Region.Op.DIFFERENCE);
                    c.drawPath(path, q);
                    c.restore();
                    break;
                }
                case SLIDERS: {
                    float t = s * 0.17f, knob = s * 0.27f;
                    for (int i = 0; i < 3; i++) {
                        float y = cy + (i - 1) * s * 0.72f, x = cx + s * (i == 1 ? -0.38f : 0.38f);
                        c.drawRoundRect(new RectF(cx - s, y - t / 2, x - knob * 1.45f, y + t / 2), t / 2, t / 2, p);
                        c.drawRoundRect(new RectF(x + knob * 1.45f, y - t / 2, cx + s, y + t / 2), t / 2, t / 2, p);
                        c.drawCircle(x, y, knob, p);
                    }
                    break;
                }
                case NOTE: {
                    ring.setStrokeWidth(Math.max(1.5f, s * 0.12f));
                    c.drawCircle(cx - s * 0.35f, cy + s * 0.55f, s * 0.32f, p);
                    c.drawRect(cx - s * 0.03f - s * 0.06f, cy - s * 0.9f, cx - s * 0.03f + s * 0.06f, cy + s * 0.55f, p);
                    path.moveTo(cx - s * 0.09f, cy - s * 0.9f); path.lineTo(cx + s * 0.6f, cy - s * 0.55f);
                    path.lineTo(cx + s * 0.6f, cy - s * 0.3f); path.lineTo(cx - s * 0.09f, cy - s * 0.62f); path.close();
                    c.drawPath(path, p);
                    break;
                }
            }
            p.setColor(was);
        }
    }

    /** Hairline progress bar. */
    static final class Progress extends View {
        private float value;
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        Progress(Context c) { super(c); track.setColor(TRACK); fill.setColor(TEXT); }
        void set(float v) { v = Math.max(0, Math.min(1, v)); if (v != value) { value = v; invalidate(); } }
        @Override protected void onDraw(Canvas c) {
            float h = getHeight(), r = h / 2f;
            c.drawRoundRect(new RectF(0, 0, getWidth(), h), r, r, track);
            if (value > 0) c.drawRoundRect(new RectF(0, 0, Math.max(h, getWidth() * value), h), r, r, fill);
        }
    }

    private Ui() {}
}
