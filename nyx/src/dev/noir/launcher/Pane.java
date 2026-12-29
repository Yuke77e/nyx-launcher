package dev.noir.launcher;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** A rounded pane with light on it: a gradient fill, a hairline brighter at the top, and maybe a glow of colour in a corner. */
class Pane extends Drawable {
    private int top, bottom, edgeTop, edgeBottom;
    final float radius;
    /** colour coming from the left (a cover, a state); 0: none */
    private int glow;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG), light = new Paint(Paint.ANTI_ALIAS_FLAG), mark = new Paint();
    final RectF box = new RectF();
    private final RectF in = new RectF();

    Pane(int top, int bottom, int edgeTop, int edgeBottom, float radius) {
        this.top = top; this.bottom = bottom; this.edgeTop = edgeTop; this.edgeBottom = edgeBottom; this.radius = radius;
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(Math.max(1, Ui.u(1.2f)));
    }

    /** colour of the four corners, marked as on a drawing; 0: none */
    private int marks;
    Pane corners(int colour) { marks = colour; return this; }

    /** a line or a mark of its own: a slanted tab on the upper edge, a second fine line inside, a row of stitches inside */
    static final int NONE = 0, TAB = 1, INNER = 2, STITCH = 3,
            /* a rim of chrome; lines that run past each other at the corners; the white line of a road sign; a tube of neon; four rivets; four brackets */
            CHROME = 4, CROSS = 5, SIGN = 6, NEON = 7, RIVETS = 8, BRACKETS = 9,
            /* bands and a race number; a line in three colours; three leaning strips; a frame of pixels; a scale with its red end; two axes; a thread of light */
            RACE = 10, SECTORS = 11, BANDS = 12, PIXEL = 13, GAUGE = 14, GRAPH = 15, GLOWLINE = 16,
            /* a chamfer turned in the metal; a printed line and four small keys; the railway track of a dial; two arcs at opposite corners; the shell of a shockproof watch */
            BEVEL = 17, SILK = 18, BEZEL = 19, ARC = 20, SHOCK = 21,
            /* a thread of light along the top; corners cut at an angle; a track and what runs along it; a pressed metal plate with its amber lamp; a coloured frame with a block of another colour */
            GLEAM = 22, CUT = 23, TRACK = 24, PLATE = 25, BLOCK = 26;
    private int trim, trimmed, trimmed2;
    private final Path path = new Path();
    Pane trim(int kind, int colour) { return trim(kind, colour, colour); }
    Pane trim(int kind, int colour, int second) { trim = kind; trimmed = colour; trimmed2 = second; return this; }

    /** only its edge is drawn, over a picture that fills the card */
    boolean bare;
    Pane bare() { bare = true; return this; }

    /** Tinted as its theme is; before it is shown. */
    Pane toned(Tone k, boolean light) {
        if (k.none) return this;
        top = k.ground(top, light); bottom = k.ground(bottom, light); edgeTop = k.on(edgeTop); edgeBottom = k.on(edgeBottom); marks = k.on(marks); trimmed = k.on(trimmed); trimmed2 = k.on(trimmed2);
        return this;
    }

    /** The same, and its lines and marks follow the accent the user chose. */
    Pane toned(Theme t, boolean light) {
        int[] was = { edgeTop, edgeBottom, marks, trimmed, trimmed2 }, is = new int[5];
        for (int i = 0; i < 5; i++) { is[i] = t.follow(was[i], light); if (is[i] == was[i]) is[i] = i < 3 ? t.tone.on(was[i]) : t.tone.mark(was[i]); }
        if (t.mine != null && t.tone.none) {
            if (t.wholeOne()) { top = t.sheet(top, light); bottom = t.sheet(bottom, light); }
            for (int i = 0; i < 5; i++) if (is[i] == was[i]) is[i] = t.sheet(was[i], light);
        }
        toned(t.tone, light);
        edgeTop = is[0]; edgeBottom = is[1]; marks = is[2]; trimmed = is[3]; trimmed2 = is[4];
        return this;
    }

    /** As the user wants the cards of this theme; before it is tinted. */
    Pane worn(Theme t, int under) {
        top = t.veiled(top, under); bottom = t.veiled(bottom, under);
        return lines(t.stroke);
    }

    /** Its edge, that many times as thick. */
    Pane lines(float k) { edge.setStrokeWidth(Math.max(1, Ui.u(1.2f * k))); return this; }

    Pane glow(int colour) { if (colour != glow) { glow = colour; shade(); invalidateSelf(); } return this; }

    @Override protected void onBoundsChange(Rect b) { shade(); }

    private void shade() {
        box.set(getBounds());
        if (box.isEmpty()) return;
        float s = edge.getStrokeWidth() / 2;
        in.set(box.left + s, box.top + s, box.right - s, box.bottom - s);
        // the light comes from above, slightly from the left
        fill.setShader(new LinearGradient(box.left, box.top, box.left + Math.min(box.width(), box.height()) * 0.35f, box.bottom, top, bottom, Shader.TileMode.CLAMP));
        edge.setShader(new LinearGradient(0, box.top, 0, box.bottom, edgeTop, edgeBottom, Shader.TileMode.CLAMP));
        float r = Math.max(box.width() * 0.75f, box.height());
        light.setShader(glow == 0 ? null : new RadialGradient(box.left + box.height() * 0.4f, box.centerY(), r, glow & 0xFFFFFF | Math.round(0x52 * Ui.theme.glow()) << 24, glow & 0xFFFFFF, Shader.TileMode.CLAMP));
    }

    @Override public void draw(Canvas c) {
        if (!bare) {
            if (trim == CROSS) { float q = cross(); c.drawRect(box.left + q, box.top + q, box.right - q, box.bottom - q, fill); }
            else if (trim == PIXEL) { fill.setAntiAlias(false); c.drawPath(cut(0), fill); }
            else if (trim == CUT) c.drawPath(chamfer(0), fill);
            else c.drawRoundRect(box, radius, radius, fill);
        }
        if (glow != 0 && !bare) { if (trim == CUT) c.drawPath(chamfer(0), light); else c.drawRoundRect(box, radius, radius, light); }
        if (edgeTop != 0 || edgeBottom != 0) c.drawRoundRect(in, radius, radius, edge);
        if (trim != NONE) trim(c);
        if (marks != 0 && radius < Ui.u(4)) {
            float w = Math.max(1, Ui.u(1.5f)), l = Math.min(Ui.u(9), Math.min(box.width(), box.height()) / 9);
            mark.setColor(marks);
            for (int i = 0; i < 4; i++) {
                float x = i % 2 == 0 ? box.left : box.right - w, y = i < 2 ? box.top : box.bottom - w;
                c.drawRect(i % 2 == 0 ? x : x + w - l, y, i % 2 == 0 ? x + l : x + w, y + w, mark);
                c.drawRect(x, i < 2 ? y : y + w - l, x + w, i < 2 ? y + l : y + w, mark);
            }
        }
    }

    /** How far from the border the frame of this theme stands, when it is drawn inside: a picture stops there too. 0: at the border. */
    float hold(float w, float h) {
        float small = Math.min(w, h);
        if (trim == CROSS) return Math.min(Ui.u(5), small * 0.08f);
        if (trim == SIGN) return Math.min(Ui.u(4.5f), small * 0.07f) + Math.max(1, Math.min(Ui.u(2.6f), small * 0.045f) * edge()) / 2;
        if (trim == SHOCK) return Math.min(Ui.u(8), small * 0.11f);
        if (trim == BLOCK) return Math.min(Ui.u(4), small * 0.06f);
        if (trim == PLATE) return Math.min(Ui.u(3), small * 0.05f);
        return trim == NEON ? Math.min(Ui.u(4), small * 0.06f) : 0;
    }
    float held(float in) { return trim == CROSS ? 0 : trim == CUT ? cutBy() * 0.62f : Math.max(0, radius - in); }

    private float cross() { return Math.min(Ui.u(5), Math.min(box.width(), box.height()) * 0.08f); }

    private float cutBy() { return Math.min(Math.max(Ui.u(4), radius), Math.min(box.width(), box.height()) * 0.30f); }

    /** The outline with its corners cut, this far inside: two of them wide, two of them small. */
    private Path chamfer(float in) {
        float q = cutBy(), z = q * 0.36f, k = in * 0.414f, l = box.left + in, t = box.top + in, r = box.right - in, b = box.bottom - in;
        q -= in - k; z -= in - k; q = Math.max(1, q); z = Math.max(1, z);
        path.reset();
        path.moveTo(l + q, t); path.lineTo(r - z, t); path.lineTo(r, t + z); path.lineTo(r, b - q); path.lineTo(r - q, b); path.lineTo(l + z, b); path.lineTo(l, b - z); path.lineTo(l, t + q);
        path.close();
        return path;
    }

    /** @return this trim is one of those, and is drawn */
    private boolean rim(Canvas c, float small) {
        float k = edge();
        switch (trim) {
            case CHROME: {
                // bright above and below, dark at the middle, as chrome shows the sky and the ground
                float t = Math.min(Ui.u(3.2f), small * 0.05f) * (0.6f + 0.4f * k), s = t / 2;
                mark.setStyle(Paint.Style.STROKE);
                mark.setStrokeWidth(t);
                mark.setShader(new LinearGradient(0, box.top, 0, box.bottom, new int[] { trimmed, Landscape.mix(trimmed, trimmed2, 0.65f), trimmed2, Landscape.mix(trimmed, trimmed2, 0.35f), trimmed }, new float[] { 0, 0.32f, 0.52f, 0.60f, 1 }, Shader.TileMode.CLAMP));
                rim.set(box.left + s, box.top + s, box.right - s, box.bottom - s);
                c.drawRoundRect(rim, Math.max(1, radius - s), Math.max(1, radius - s), mark);
                mark.setShader(null);
                mark.setStrokeWidth(Math.max(1, Ui.u(1.4f)));
                mark.setColor(0x73000000);
                rim.inset(s + mark.getStrokeWidth() / 2, s + mark.getStrokeWidth() / 2);
                c.drawRoundRect(rim, Math.max(1, radius - t), Math.max(1, radius - t), mark);
                break;
            }
            case CROSS: {
                float q = cross(), t = Math.max(1, Ui.u(1.3f * k));
                mark.setStyle(Paint.Style.FILL);
                mark.setColor(trimmed);
                c.drawRect(box.left, box.top + q, box.right, box.top + q + t, mark);
                c.drawRect(box.left, box.bottom - q - t, box.right, box.bottom - q, mark);
                c.drawRect(box.left + q, box.top, box.left + q + t, box.bottom, mark);
                c.drawRect(box.right - q - t, box.top, box.right - q, box.bottom, mark);
                break;
            }
            case SIGN: {
                float t = Math.max(1, Math.min(Ui.u(2.6f), small * 0.045f) * k), in = Math.min(Ui.u(4.5f), small * 0.07f) + t / 2, r = Math.max(1, radius - in);
                mark.setStyle(Paint.Style.STROKE);
                mark.setStrokeWidth(t);
                mark.setColor(trimmed);
                rim.set(box.left + in, box.top + in, box.right - in, box.bottom - in);
                c.drawRoundRect(rim, r, r, mark);
                break;
            }
            case NEON: {
                // the glass tube, its light on the wall, the gas burning in the middle
                float t = Math.max(1, Ui.u(2f * k)), in = Math.min(Ui.u(4), small * 0.06f), r = Math.max(1, radius - in);
                mark.setStyle(Paint.Style.STROKE);
                mark.setShader(new LinearGradient(box.left, box.top, box.right, box.bottom, trimmed, trimmed2, Shader.TileMode.CLAMP));
                rim.set(box.left + in, box.top + in, box.right - in, box.bottom - in);
                for (int i = 0; i < 4; i++) {
                    mark.setStrokeWidth(i == 3 ? t : t + in * 2 * (3 - i) / 3f);
                    mark.setAlpha(i == 3 ? 255 : Ui.isLight ? 16 : 26 + 10 * i);
                    c.drawRoundRect(rim, r, r, mark);
                }
                mark.setShader(null);
                mark.setAlpha(255);
                if (!Ui.isLight) { mark.setColor(0x73FFFFFF); mark.setStrokeWidth(Math.max(1, t * 0.35f)); c.drawRoundRect(rim, r, r, mark); }
                break;
            }
            case RIVETS: {
                if (small < Ui.u(90)) break;
                float r = Ui.u(3), in = Math.max(Ui.u(9), radius * 0.45f);
                mark.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 4; i++) {
                    float x = i % 2 == 0 ? box.left + in : box.right - in, y = i < 2 ? box.top + in : box.bottom - in;
                    mark.setColor(0x59000000);
                    c.drawCircle(x, y + r * 0.35f, r * 1.15f, mark);
                    mark.setShader(new LinearGradient(x - r, y - r, x + r, y + r, trimmed, trimmed2, Shader.TileMode.CLAMP));
                    mark.setColor(0xFFFFFFFF);
                    c.drawCircle(x, y, r, mark);
                    mark.setShader(null);
                    // the slot of its screw, never twice at the same angle
                    double a = 0.5 + i * 1.3;
                    float dx = r * 0.66f * (float) Math.cos(a), dy = r * 0.66f * (float) Math.sin(a);
                    mark.setColor(0x8C000000);
                    mark.setStrokeWidth(Math.max(1, r * 0.34f));
                    c.drawLine(x - dx, y - dy, x + dx, y + dy, mark);
                }
                break;
            }
            case BRACKETS: {
                float t = Math.max(1, Ui.u(1.8f * k)), l = Math.min(Ui.u(20), small * 0.18f), r = Math.min(radius, l * 0.7f), s = t / 2;
                mark.setStyle(Paint.Style.STROKE);
                mark.setStrokeWidth(t);
                mark.setColor(trimmed);
                for (int i = 0; i < 4; i++) {
                    float x = i % 2 == 0 ? box.left + s : box.right - s, y = i < 2 ? box.top + s : box.bottom - s, dx = i % 2 == 0 ? 1 : -1, dy = i < 2 ? 1 : -1;
                    path.reset();
                    path.moveTo(x, y + dy * l); path.lineTo(x, y + dy * r); path.quadTo(x, y, x + dx * r, y); path.lineTo(x + dx * l, y);
                    c.drawPath(path, mark);
                }
                break;
            }
            case RACE: {
                // two bands across the corner, the race number in its circle, hardly more than a watermark
                if (small < Ui.u(90)) break;
                mark.setStyle(Paint.Style.FILL);
                path.reset();
                path.addRoundRect(box, radius, radius, Path.Direction.CW);
                c.save();
                c.clipPath(path);
                float q = Math.min(small * 0.20f, Ui.u(34)), lean = box.height() * 0.55f, x = box.right - Math.min(box.width() * 0.30f, Ui.u(210));
                for (int i = 0; i < 2; i++) {
                    float a = x + (i == 0 ? 0 : q * 1.28f), b = a + (i == 0 ? q : q * 0.42f);
                    path.reset();
                    path.moveTo(a + lean, box.top); path.lineTo(b + lean, box.top); path.lineTo(b, box.bottom); path.lineTo(a, box.bottom); path.close();
                    mark.setColor(i == 0 ? trimmed : trimmed2);
                    mark.setAlpha(bare ? 0 : Ui.isLight ? 38 : 24);
                    c.drawPath(path, mark);
                    // full colour on the edge itself
                    mark.setAlpha(230);
                    float hi = Math.max(2, Ui.u(3.4f * k)), cut = lean * hi / box.height();
                    path.reset();
                    path.moveTo(a + cut, box.bottom - hi); path.lineTo(b + cut, box.bottom - hi); path.lineTo(b, box.bottom); path.lineTo(a, box.bottom); path.close();
                    c.drawPath(path, mark);
                }
                if (!bare && number.length() > 0 && small > Ui.u(170)) {
                    float r = Math.min(small * 0.34f, Ui.u(74)), cx = box.right - r * 0.86f, cy = box.bottom - r * 0.80f;
                    mark.setColor(Ui.isLight ? 0xFF0E1A26 : 0xFFFFFFFF);
                    mark.setAlpha(Ui.isLight ? 15 : 17);
                    mark.setTypeface(Ui.semibold);
                    mark.setTextAlign(Paint.Align.CENTER);
                    mark.setTextSize(r * (number.length() > 2 ? 0.92f : 1.24f));
                    path.reset();
                    path.addCircle(cx, cy, r, Path.Direction.CW);
                    Path n = new Path();
                    mark.getTextPath(number, 0, number.length(), cx - r * 0.04f, cy - (mark.ascent() + mark.descent()) / 2, n);
                    path.op(n, Path.Op.DIFFERENCE);
                    c.drawPath(path, mark);
                }
                mark.setAlpha(255);
                c.restore();
                break;
            }
            case SECTORS: {
                float in = Math.max(radius, Ui.u(16)), hi = Math.max(2, Ui.u(3 * k)), room = box.width() - 2 * in, gap = Ui.u(4), y = box.top;
                if (small < Ui.u(56) || room < Ui.u(60)) break;
                float[] of = { 0.30f, 0.42f, 0.28f };
                float x = box.left + in;
                mark.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 3; i++) { mark.setColor(i == 0 ? trimmed : i == 1 ? trimmed2 : Waveform.third()); float q = room * of[i]; c.drawRect(x, y, x + q - gap, y + hi, mark); x += q; }
                break;
            }
            case BANDS: {
                if (small < Ui.u(90)) break;
                // three strips on the lower edge, leaning as the figures do
                float hi = Math.max(3, Ui.u(5 * k)), lean = hi * 0.62f, wide = Ui.u(24), end = box.right - Math.max(radius, Ui.u(18));
                mark.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 3; i++) {
                    float a = end - (3 - i) * Ui.u(26);
                    mark.setColor(i == 0 ? trimmed : i == 1 ? Ui.isLight ? 0xFF15181B : 0xFFF4F5F6 : trimmed2);
                    path.reset();
                    path.moveTo(a + lean, box.bottom - hi); path.lineTo(a + lean + wide, box.bottom - hi); path.lineTo(a + wide, box.bottom); path.lineTo(a, box.bottom); path.close();
                    c.drawPath(path, mark);
                }
                break;
            }
            case PIXEL: {
                if (trimmed == 0) break;
                // a frame of whole pixels, lit from above
                float t = Math.max(2, Math.round(Ui.u(3 * k)));
                mark.setAntiAlias(false);
                mark.setStyle(Paint.Style.FILL);
                steps(c, 0, t, Landscape.mix(trimmed, 0xFFFFFFFF, Ui.isLight ? 0 : 0.22f), Landscape.mix(trimmed, trimmed2, 0.55f));
                mark.setAntiAlias(true);
                break;
            }
            case GAUGE: {
                // the scale of a gauge along the upper edge, its last part red
                float in = Math.max(radius, Ui.u(18)), room = box.width() - 2 * in, t = Math.max(1, Ui.u(1.4f * k)), hi = Ui.u(9);
                if (small < Ui.u(70) || room < Ui.u(80)) break;
                int n = Math.max(10, Math.round(room / Ui.u(9) / 5) * 5);
                mark.setStyle(Paint.Style.FILL);
                for (int i = 0; i <= n; i++) {
                    float x = box.left + in + (room - t) * i / n;
                    mark.setColor(i >= n * 0.84f ? trimmed2 : trimmed);
                    mark.setAlpha(i % 5 == 0 ? 220 : 120);
                    c.drawRect(x, box.top, x + (i % 5 == 0 ? t * 1.3f : t), box.top + hi * (i % 5 == 0 ? 1 : 0.55f), mark);
                }
                mark.setAlpha(255);
                break;
            }
            case GRAPH: {
                // two axes and their marks, on the left and at the foot
                if (small < Ui.u(70)) break;
                float t = Math.max(1, Ui.u(1.3f * k)), tick = Ui.u(6), s = t / 2, r = Math.max(1, radius);
                mark.setStyle(Paint.Style.STROKE);
                mark.setStrokeWidth(t);
                mark.setColor(trimmed);
                path.reset();
                path.moveTo(box.left + s, box.top + r * 0.4f); path.lineTo(box.left + s, box.bottom - r); path.quadTo(box.left + s, box.bottom - s, box.left + r, box.bottom - s); path.lineTo(box.right - r * 0.4f, box.bottom - s);
                c.drawPath(path, mark);
                mark.setStyle(Paint.Style.FILL);
                int nx = Math.max(4, Math.round(box.width() / Ui.u(44))), ny = Math.max(3, Math.round(box.height() / Ui.u(44)));
                for (int i = 1; i < nx; i++) { float x = box.left + box.width() * i / nx; if (x > box.left + r && x < box.right - r) c.drawRect(x - s, box.bottom - tick, x + s, box.bottom, mark); }
                for (int i = 1; i < ny; i++) { float y = box.top + box.height() * i / ny; if (y > box.top + r && y < box.bottom - r) c.drawRect(box.left, y - s, box.left + tick, y + s, mark); }
                mark.setColor(trimmed2);
                float q = Ui.u(5);
                path.reset();
                path.moveTo(box.left, box.top + r * 0.4f); path.lineTo(box.left + q, box.top + r * 0.4f + q * 1.6f); path.lineTo(box.left, box.top + r * 0.4f + q * 1.6f); path.close();
                c.drawPath(path, mark);
                break;
            }
            case GLOWLINE: {
                // a thread of light on the lower edge, gone before the corners, and what it throws on the glass
                float in = radius * 0.8f, t = Math.max(1, Ui.u(1.6f * k)), hi = Math.min(Ui.u(26), small * 0.22f);
                if (small < Ui.u(56)) break;
                mark.setStyle(Paint.Style.FILL);
                int[] of = { trimmed & 0xFFFFFF, trimmed, trimmed2, trimmed2 & 0xFFFFFF };
                float[] at = { 0, 0.30f, 0.70f, 1 };
                if (!bare) {
                    mark.setShader(new RadialGradient(box.centerX(), box.bottom, box.width() * 0.5f, trimmed & 0xFFFFFF | (Ui.isLight ? 0x24 : 0x2E) << 24, trimmed & 0xFFFFFF, Shader.TileMode.CLAMP));
                    c.save();
                    c.scale(1, hi / (box.width() * 0.5f), box.centerX(), box.bottom);
                    c.drawRect(box.left + in, box.bottom - box.width() * 0.5f, box.right - in, box.bottom, mark);
                    c.restore();
                }
                mark.setShader(new LinearGradient(box.left + in, 0, box.right - in, 0, of, at, Shader.TileMode.CLAMP));
                c.drawRect(box.left + in, box.bottom - t, box.right - in, box.bottom, mark);
                mark.setShader(null);
                break;
            }
            case BEVEL: {
                // light on the upper left of the chamfer, shade on the lower right, and the other way round inside
                float t = Math.max(1.5f, Math.min(Ui.u(2.8f), small * 0.045f) * (0.5f + 0.5f * k)), s = t / 2, d = Math.min(box.width(), box.height());
                int mid = Landscape.mix(trimmed, trimmed2, 0.60f);
                mark.setStyle(Paint.Style.STROKE);
                mark.setStrokeWidth(t);
                mark.setShader(new LinearGradient(box.left, box.top, box.left + d, box.top + d, new int[] { trimmed, mid, trimmed2, mid }, new float[] { 0, 0.30f, 0.62f, 1 }, Shader.TileMode.MIRROR));
                rim.set(box.left + s, box.top + s, box.right - s, box.bottom - s);
                c.drawRoundRect(rim, Math.max(1, radius - s), Math.max(1, radius - s), mark);
                float f = Math.max(1, Ui.u(1.1f));
                mark.setStrokeWidth(f);
                mark.setShader(new LinearGradient(0, box.top, 0, box.bottom, Ui.isLight ? 0x4D000000 : 0xB3000000, Ui.isLight ? 0xB3FFFFFF : 0x2EFFFFFF, Shader.TileMode.CLAMP));
                rim.inset(s + f / 2, s + f / 2);
                c.drawRoundRect(rim, Math.max(1, radius - t), Math.max(1, radius - t), mark);
                mark.setShader(null);
                break;
            }
            case SILK: {
                if (small < Ui.u(90)) break;
                float t = Math.max(1, Ui.u(1.4f * k)), q = Ui.u(5), hook = Ui.u(6), l = box.left + Math.max(radius, Ui.u(9)), r = box.right - Math.max(radius, Ui.u(9)), wide = Ui.u(16), hi = Ui.u(5), gap = Ui.u(4), y = box.bottom - hi;
                mark.setStyle(Paint.Style.FILL);
                if (!bare) {
                    // the bracket printed over a group of knobs
                    mark.setColor(trimmed);
                    c.drawRect(l, box.top + q, r, box.top + q + t, mark);
                    c.drawRect(l, box.top + q, l + t, box.top + q + hook, mark);
                    c.drawRect(r - t, box.top + q, r, box.top + q + hook, mark);
                }
                float x = r - 4 * wide - 3 * gap;
                if (box.width() < Ui.u(130)) break;
                for (int i = 0; i < 4; i++, x += wide + gap) {
                    int key = Waveform.key(i, trimmed);
                    mark.setColor(key);
                    rim.set(x, y, x + wide, box.bottom);
                    c.drawRoundRect(rim, Ui.u(1.5f), Ui.u(1.5f), mark);
                    mark.setColor(Landscape.mix(key, 0xFF000000, 0.30f));
                    c.drawRect(x, box.bottom - Math.max(1, Ui.u(1.5f)), x + wide, box.bottom, mark);
                }
                break;
            }
            case BEZEL: {
                // two fine lines, the minutes between them, a triangle at twelve
                float f = Math.max(1, Ui.u(1.1f * k)), out = f / 2, in = Math.min(Ui.u(5.5f), small * 0.06f), mid = (out + in) / 2, r = Math.max(1, radius - mid);
                mark.setStyle(Paint.Style.STROKE);
                mark.setColor(trimmed);
                mark.setStrokeWidth(f);
                mark.setAlpha(Ui.isLight ? 150 : 140);
                rim.set(box.left + out, box.top + out, box.right - out, box.bottom - out);
                c.drawRoundRect(rim, Math.max(1, radius - out), Math.max(1, radius - out), mark);
                if (small > Ui.u(64)) {
                    mark.setAlpha(Ui.isLight ? 90 : 80);
                    rim.set(box.left + in, box.top + in, box.right - in, box.bottom - in);
                    c.drawRoundRect(rim, Math.max(1, radius - in), Math.max(1, radius - in), mark);
                    rim.set(box.left + mid, box.top + mid, box.right - mid, box.bottom - mid);
                    // sixty, or a hundred and twenty: as many as leave them some air
                    float round = 2 * (rim.width() + rim.height()) - (8 - 2 * (float) Math.PI) * r, step = Ui.u(9);
                    int n = Math.max(6, Math.round(round / step / 5)) * 5;
                    step = round / n;
                    mark.setStrokeWidth(in - out);
                    mark.setAlpha(Ui.isLight ? 130 : 115);
                    mark.setPathEffect(new DashPathEffect(new float[] { f, step - f }, 0));
                    path.reset();
                    path.addRoundRect(rim, r, r, Path.Direction.CW);
                    c.drawPath(path, mark);
                    mark.setPathEffect(null);
                    mark.setStyle(Paint.Style.FILL);
                    mark.setColor(trimmed2);
                    float q = Math.min(Ui.u(7), small * 0.05f), x = box.centerX(), y = box.top;
                    path.reset();
                    path.moveTo(x - q, y); path.lineTo(x + q, y); path.lineTo(x, y + q * 1.35f); path.close();
                    c.drawPath(path, mark);
                }
                mark.setAlpha(255);
                break;
            }
            case ARC: {
                // polished steel at one corner, the red end of a scale at the other, both fading along the sides
                if (small < Ui.u(56)) break;
                float t = Math.max(2, Ui.u(2.8f * k)), s = t / 2, long_ = Math.min(Math.max(radius * 2.4f, Ui.u(54)), small * 0.62f), r = Math.max(1, radius - s);
                for (int i = 0; i < 2; i++) {
                    int col = i == 0 ? trimmed : trimmed2, d = i == 0 ? 1 : -1;
                    float x = i == 0 ? box.left : box.right, y = i == 0 ? box.top : box.bottom, bend = radius * 0.29f;
                    mark.setStyle(Paint.Style.STROKE);
                    mark.setStrokeWidth(t);
                    mark.setShader(new RadialGradient(x + d * bend, y + d * bend, long_, new int[] { col, col, col & 0xFFFFFF }, new float[] { 0, 0.45f, 1 }, Shader.TileMode.CLAMP));
                    path.reset();
                    path.moveTo(x + d * s, y + d * long_);
                    path.lineTo(x + d * s, y + d * (s + r));
                    float cx = x + d * (s + r), cy = y + d * (s + r);
                    rim.set(cx - r, cy - r, cx + r, cy + r);
                    path.arcTo(rim, i == 0 ? 180 : 0, 90);
                    path.lineTo(x + d * long_, y + d * s);
                    c.drawPath(path, mark);
                    mark.setShader(null);
                    // the marks of the scale in the bend
                    if (radius > Ui.u(12) && !bare) {
                        mark.setColor(col);
                        mark.setAlpha(170);
                        mark.setStrokeWidth(Math.max(1, Ui.u(1.3f)));
                        for (int j = 0; j <= 4; j++) {
                            double a = Math.PI * ((i == 0 ? 1 : 0) + j / 8.0);
                            float ax = (float) Math.cos(a), ay = (float) Math.sin(a), a0 = r - s - Ui.u(2), a1 = a0 - Ui.u(j % 2 == 0 ? 4.5f : 3);
                            c.drawLine(cx + ax * a0, cy + ay * a0, cx + ax * a1, cy + ay * a1, mark);
                        }
                        mark.setAlpha(255);
                    }
                }
                break;
            }
            case GLEAM: {
                float f = Math.max(1, Ui.u(1.2f * k)), h = f / 2, r = Math.max(1, radius - h);
                mark.setStyle(Paint.Style.STROKE);
                mark.setStrokeWidth(f);
                mark.setColor(trimmed2);
                rim.set(box.left + h, box.top + h, box.right - h, box.bottom - h);
                c.drawRoundRect(rim, r, r, mark);
                // the lamp of the studio in the upper edge, and what is left of it in the lower one
                for (int i = 0; i < 2; i++) {
                    float at = box.left + box.width() * (i == 0 ? 0.30f : 0.74f), reach = Math.min(box.width() * 0.5f, Ui.u(i == 0 ? 190 : 110));
                    mark.setStrokeWidth(f * (i == 0 ? 1.7f : 1.2f));
                    mark.setShader(new LinearGradient(at - reach, 0, at + reach, 0, new int[] { trimmed & 0xFFFFFF, i == 0 ? trimmed : Landscape.alpha(trimmed, 0.5f), trimmed & 0xFFFFFF }, null, Shader.TileMode.CLAMP));
                    c.save();
                    if (i == 0) c.clipRect(box.left, box.top, box.right, box.top + Math.max(f * 2, radius)); else c.clipRect(box.left, box.bottom - Math.max(f * 2, radius), box.right, box.bottom);
                    c.drawRoundRect(rim, r, r, mark);
                    c.restore();
                }
                mark.setShader(null);
                break;
            }
            case CUT: {
                if (trimmed == 0) break;
                float f = Math.max(1, Ui.u(1.3f * k)), q = cutBy();
                mark.setStyle(Paint.Style.STROKE);
                mark.setStrokeWidth(f);
                mark.setShader(new LinearGradient(box.left, box.top, box.right, box.bottom, new int[] { Landscape.alpha(trimmed, 0.95f), trimmed2, trimmed2, Landscape.alpha(trimmed, 0.75f) }, new float[] { 0, 0.30f, 0.72f, 1 }, Shader.TileMode.CLAMP));
                c.drawPath(chamfer(f / 2), mark);
                mark.setShader(null);
                if (small < Ui.u(64) || bare && small < Ui.u(120)) break;
                // three blades along the wide cut at the foot
                mark.setColor(trimmed);
                mark.setStrokeWidth(Math.max(1, Ui.u(2f * k)));
                for (int i = 1; i <= 3; i++) {
                    float d = Ui.u(3.8f) * i * 0.707f + f, e = q * (0.12f + 0.09f * i);
                    mark.setAlpha(230 - 60 * i);
                    c.drawLine(box.right - d - e, box.bottom - q - d + e, box.right - q - d + e, box.bottom - d - e, mark);
                }
                mark.setAlpha(255);
                break;
            }
            case TRACK: {
                // the part of the way already done is lit; what runs along it is a point with a ring
                if (small < Ui.u(56)) break;
                float f = Math.max(1, Ui.u(1.6f * k)), h = f / 2, r = Math.max(1, radius - h), from = box.top + Math.min(box.height() * 0.62f, Ui.u(120)), to = box.left + Math.max(radius + Ui.u(20), Math.min(box.width() * 0.46f, Ui.u(200)));
                mark.setStyle(Paint.Style.STROKE);
                mark.setStrokeWidth(f);
                path.reset();
                path.moveTo(box.left + h, from); path.lineTo(box.left + h, box.top + h + r);
                rim.set(box.left + h, box.top + h, box.left + h + 2 * r, box.top + h + 2 * r);
                path.arcTo(rim, 180, 90);
                path.lineTo(to, box.top + h);
                mark.setShader(new LinearGradient(box.left, from, to, box.top, trimmed & 0xFFFFFF, trimmed, Shader.TileMode.CLAMP));
                c.drawPath(path, mark);
                mark.setShader(null);
                mark.setStyle(Paint.Style.FILL);
                mark.setColor(trimmed2);
                c.drawCircle(to, box.top + h + Ui.u(0.6f), Ui.u(2.4f), mark);
                // the scale of the way still to go
                mark.setColor(trimmed);
                for (int i = 1; i < 14; i++) {
                    float x = to + Ui.u(9) * i;
                    if (x > box.right - Math.max(radius, Ui.u(12))) break;
                    mark.setAlpha(Math.max(20, 170 - 11 * i));
                    c.drawRect(x, box.top, x + Math.max(1, Ui.u(1)), box.top + Ui.u(i % 5 == 0 ? 6 : 3.5f), mark);
                }
                mark.setAlpha(255);
                break;
            }
            case PLATE: {
                // light on the upper edge, the dark foot of the plate, a fine line where the bevel ends
                float t = Math.max(1.5f, Math.min(Ui.u(3), small * 0.05f)) * (0.6f + 0.4f * k), h = t / 2, r = Math.max(1, radius - h);
                mark.setStyle(Paint.Style.STROKE);
                mark.setStrokeWidth(t);
                int mid = Landscape.mix(trimmed, trimmed2, 0.5f);
                mark.setShader(new LinearGradient(box.left, box.top, box.left + Math.min(box.width(), box.height()) * 0.30f, box.bottom, new int[] { trimmed, mid, mid, trimmed2 }, new float[] { 0, 0.22f, 0.74f, 1 }, Shader.TileMode.CLAMP));
                rim.set(box.left + h, box.top + h, box.right - h, box.bottom - h);
                c.drawRoundRect(rim, r, r, mark);
                mark.setShader(null);
                mark.setStrokeWidth(Math.max(1, Ui.u(1)));
                mark.setColor(Ui.isLight ? 0x403D4F97 : 0x59000000);
                rim.inset(h + mark.getStrokeWidth() / 2, h + mark.getStrokeWidth() / 2);
                c.drawRoundRect(rim, Math.max(1, radius - t), Math.max(1, radius - t), mark);
                if (small < Ui.u(84)) break;
                mark.setStyle(Paint.Style.FILL);
                if (!bare) {
                    // dots printed in the lower left corner, smaller as they go
                    float d = Ui.u(5.2f);
                    mark.setColor(Ui.isLight ? 0x2E3D4F97 : 0x33AEBFE6);
                    for (int i = 0; i < 9; i++) for (int j = 0; j + i < 9; j++) {
                        float q = Ui.u(1.7f) * (1 - (i + j) / 9f);
                        c.drawCircle(box.left + t + Ui.u(6) + radius * 0.22f + i * d + (j % 2) * d / 2, box.bottom - t - Ui.u(6) - radius * 0.22f - j * d, q, mark);
                    }
                }
                // its lamp, let into the upper edge
                float x = box.right - Math.max(radius, Ui.u(10)) - Ui.u(8), wide = Ui.u(11);
                int amber = Ui.theme.tone.grey ? Ui.TEXT : Ui.isLight ? Ui.theme.tone.on(0xFFE8930C) : Ui.ACCENT;
                mark.setColor(Landscape.alpha(amber, 0.25f));
                rim.set(x - wide - Ui.u(2), box.top - Ui.u(1), x + Ui.u(2), box.top + t + Ui.u(3));
                c.drawRoundRect(rim, Ui.u(3), Ui.u(3), mark);
                mark.setColor(amber);
                rim.set(x - wide, box.top + Ui.u(0.6f), x, box.top + Ui.u(0.6f) + Math.max(2, Ui.u(3)));
                c.drawRoundRect(rim, Ui.u(1.5f), Ui.u(1.5f), mark);
                break;
            }
            case BLOCK: {
                float t = hold(box.width(), box.height()) * (0.7f + 0.3f * k), h = t / 2, f = Math.max(1, Ui.u(1.5f * k));
                mark.setStyle(Paint.Style.STROKE);
                mark.setStrokeWidth(t);
                mark.setColor(trimmed2);
                rim.set(box.left + h, box.top + h, box.right - h, box.bottom - h);
                c.drawRoundRect(rim, Math.max(1, radius - h), Math.max(1, radius - h), mark);
                mark.setStrokeWidth(f);
                mark.setColor(trimmed);
                rim.set(box.left + t, box.top + t, box.right - t, box.bottom - t);
                c.drawRoundRect(rim, Math.max(1, radius - t), Math.max(1, radius - t), mark);
                if (small < Ui.u(64)) break;
                // the block of the other colour, struck across the frame
                mark.setStyle(Paint.Style.FILL);
                float l = box.left + Math.max(radius, Ui.u(8)) + Ui.u(4), wide = Math.min(Ui.u(46), box.width() * 0.22f), hi = t + f / 2, lean = hi * 0.6f, b = box.bottom - hi, r = box.right - Math.max(radius, Ui.u(8)) - Ui.u(4);
                path.reset();
                path.moveTo(l + lean, box.top); path.lineTo(l + wide + lean, box.top); path.lineTo(l + wide, box.top + hi); path.lineTo(l, box.top + hi); path.close();
                path.moveTo(r - wide * 0.45f, b); path.lineTo(r, b); path.lineTo(r - lean, box.bottom); path.lineTo(r - wide * 0.45f - lean, box.bottom); path.close();
                c.drawPath(path, mark);
                break;
            }
            case SHOCK: {
                // a thick shell with a rib on each side and a screw at each corner, the crystal in its line
                float in = hold(box.width(), box.height()), f = Math.max(1, Ui.u(1.3f * k)), s = in / 2, r = Math.max(1, radius - s);
                mark.setStyle(Paint.Style.STROKE);
                mark.setStrokeWidth(in);
                mark.setShader(new LinearGradient(0, box.top, 0, box.bottom, Landscape.mix(trimmed2, 0xFFFFFFFF, Ui.isLight ? 0.22f : 0.10f), Landscape.mix(trimmed2, 0xFF000000, 0.35f), Shader.TileMode.CLAMP));
                rim.set(box.left + s, box.top + s, box.right - s, box.bottom - s);
                c.drawRoundRect(rim, r, r, mark);
                mark.setShader(null);
                mark.setStrokeWidth(f);
                mark.setColor(trimmed);
                rim.set(box.left + in, box.top + in, box.right - in, box.bottom - in);
                c.drawRoundRect(rim, Math.max(1, radius - in), Math.max(1, radius - in), mark);
                mark.setStyle(Paint.Style.FILL);
                if (small < Ui.u(64)) break;
                float rib = Ui.u(3), wide = Math.max(1, Ui.u(1.6f));
                for (int i = -2; i <= 2; i++) {
                    mark.setColor(Ui.isLight ? 0x66FFFFFF : 0x4DFFFFFF);
                    float x = box.centerX() + i * rib * 2, y = box.centerY() + i * rib * 2;
                    if (box.width() > Ui.u(110)) { c.drawRect(x - wide / 2, box.top + in * 0.22f, x + wide / 2, box.top + in * 0.78f, mark); c.drawRect(x - wide / 2, box.bottom - in * 0.78f, x + wide / 2, box.bottom - in * 0.22f, mark); }
                    if (box.height() > Ui.u(110)) { c.drawRect(box.left + in * 0.22f, y - wide / 2, box.left + in * 0.78f, y + wide / 2, mark); c.drawRect(box.right - in * 0.78f, y - wide / 2, box.right - in * 0.22f, y + wide / 2, mark); }
                }
                for (int i = 0; i < 4; i++) {
                    float q = in * 0.52f + radius * 0.24f, x = i % 2 == 0 ? box.left + q : box.right - q, y = i < 2 ? box.top + q : box.bottom - q, e = in * 0.30f;
                    mark.setColor(0x80000000);
                    c.drawCircle(x, y, e * 1.25f, mark);
                    mark.setColor(Ui.isLight ? 0xFFB9C0B6 : 0xFF7E8B86);
                    c.drawCircle(x, y, e, mark);
                }
                break;
            }
            default: return false;
        }
        mark.setStyle(Paint.Style.FILL);
        return true;
    }

    /** the number on the panels of Endurance */
    private String number = "";
    Pane number(String n) { number = n; return this; }

    /** side of the pixels its corners are cut with */
    private float pixel() { return Math.max(1, Math.round(Math.min(Math.max(Ui.u(3), radius / 3), Math.min(box.width(), box.height()) / 8))); }

    /** Its outline, the corners in three steps; this far inside. */
    private Path cut(float in) {
        float q = pixel(), l = box.left + in, t = box.top + in, r = box.right - in, b = box.bottom - in;
        path.reset();
        if (radius < 1) { path.addRect(l, t, r, b, Path.Direction.CW); return path; }
        path.moveTo(l + 3 * q, t);
        path.lineTo(r - 3 * q, t); path.lineTo(r - 3 * q, t + q); path.lineTo(r - q, t + q); path.lineTo(r - q, t + 3 * q); path.lineTo(r, t + 3 * q);
        path.lineTo(r, b - 3 * q); path.lineTo(r - q, b - 3 * q); path.lineTo(r - q, b - q); path.lineTo(r - 3 * q, b - q); path.lineTo(r - 3 * q, b);
        path.lineTo(l + 3 * q, b); path.lineTo(l + 3 * q, b - q); path.lineTo(l + q, b - q); path.lineTo(l + q, b - 3 * q); path.lineTo(l, b - 3 * q);
        path.lineTo(l, t + 3 * q); path.lineTo(l + q, t + 3 * q); path.lineTo(l + q, t + q); path.lineTo(l + 3 * q, t + q);
        path.close();
        return path;
    }

    private void steps(Canvas c, float in, float t, int above, int below) {
        Path ring = new Path(cut(in));
        ring.op(cut(in + t), Path.Op.DIFFERENCE);
        mark.setShader(new LinearGradient(0, box.top, 0, box.bottom, above, below, Shader.TileMode.CLAMP));
        c.drawPath(ring, mark);
        mark.setShader(null);
    }
    private final RectF rim = new RectF();

    private void trim(Canvas c) {
        float small = Math.min(box.width(), box.height());
        mark.setAntiAlias(trim != CROSS);
        if (rim(c, small)) return;
        // stitches would run through the words written on a picture
        if (small < Ui.u(70) || bare && trim == STITCH) return;
        mark.setAntiAlias(true);
        mark.setColor(trimmed);
        if (trim == TAB) {
            float x = box.left + Math.max(radius, Ui.u(20)), y = box.top, w = Ui.u(46), hi = Math.max(2, Ui.u(4)), lean = hi * 0.8f;
            path.reset();
            path.moveTo(x, y); path.lineTo(x + w, y); path.lineTo(x + w - lean, y + hi); path.lineTo(x - lean, y + hi); path.close();
            for (int i = 0; i < 2; i++) { float q = w + Ui.u(5 + 9 * i); path.moveTo(x + q, y); path.lineTo(x + q + Ui.u(5), y); path.lineTo(x + q + Ui.u(5) - lean, y + hi); path.lineTo(x + q - lean, y + hi); path.close(); }
            c.drawPath(path, mark);
            return;
        }
        float in = Ui.u(trim == INNER ? 5 : 7);
        this.in.set(box.left + in, box.top + in, box.right - in, box.bottom - in);
        mark.setStyle(Paint.Style.STROKE);
        mark.setStrokeWidth(Math.max(1, Ui.u(trim == INNER ? 1 : 1.8f)));
        if (trim == STITCH) { mark.setStrokeCap(Paint.Cap.ROUND); mark.setPathEffect(new DashPathEffect(new float[] { Ui.u(7), Ui.u(6) }, 0)); }
        c.drawRoundRect(this.in, Math.max(1, radius - in), Math.max(1, radius - in), mark);
        mark.setPathEffect(null);
        mark.setStyle(Paint.Style.FILL);
        float s = edge.getStrokeWidth() / 2;
        this.in.set(box.left + s, box.top + s, box.right - s, box.bottom - s);
    }

    /** colours of its ground at the top and at the foot */
    int head() { return top; }
    int foot() { return bottom; }
    /** thickness of its edge, 1 as usual */
    float edge() { return edge.getStrokeWidth() / Math.max(1, Ui.u(1.2f)); }
    /** only the colour that comes from the left */
    void glowing(Canvas c) { if (glow != 0) c.drawRoundRect(box, radius, radius, light); }

    @Override public void setAlpha(int a) { fill.setAlpha(a); edge.setAlpha(a); light.setAlpha(a); }
    @Override public void setColorFilter(android.graphics.ColorFilter f) { fill.setColorFilter(f); edge.setColorFilter(f); light.setColorFilter(f); }
    @Override public int getOpacity() { return !bare && trim != CROSS && radius == 0 && (top & bottom) >>> 24 == 255 ? PixelFormat.OPAQUE : PixelFormat.TRANSLUCENT; }
}
